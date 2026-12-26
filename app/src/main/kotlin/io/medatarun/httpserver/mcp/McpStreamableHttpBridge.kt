package io.medatarun.httpserver.mcp

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.sse.*
import io.ktor.util.AttributeKey
import io.modelcontextprotocol.kotlin.sdk.JSONRPCMessage
import io.modelcontextprotocol.kotlin.sdk.JSONRPCRequest
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.shared.McpJson
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.slf4j.MDCContext
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.slf4j.LoggerFactory
import org.slf4j.MDC

/**
 * Temporary bridge that exposes MCP over the [McpStreamableHttpTransport] transport while Ktor's native
 * module is still JSON-RPC SSE only. We keep the same surface as the future official module so
 * swapping back becomes trivial once upstream gains StreamableHttp support.
 */
class McpStreamableHttpBridge {

    private val streamableSessions = McpStreamableHttpSessionManager()

    /**
     * Handles the SSE leg of a StreamableHTTP session: resumes delivery
     * of buffered events (honouring `Last-Event-ID` for replays), and hands control to the transport
     * so it can stream MCP notifications back to the client until the SSE disconnects.
     */
    suspend fun handleStreamableSse(session: ServerSSESession) {

        val streamSession = session.call.attributes.get(MCP_SESSION_ATTR)

        val lastEventId = session.call.request.headers[LAST_EVENT_ID_HEADER]?.toLongOrNull()

        // We let the transport handle SSE attachments so it can restore inflight messages if
        // the client presented a Last-Event-ID during a reconnect (important for long streams).
        runCatching {
            streamSession.mcpTransport.attachSse(session, lastEventId)
        }.onFailure { throwable ->
            logger.warn("SSE stream failure for session ${streamSession.id}", throwable)
        }
    }


    /**
     * Handles the POST leg of StreamableHTTP: parses the JSON-RPC envelope, creates or resumes the
     * associated session, forwards the message to the transport, and returns either the immediate
     * JSON response or HTTP 202 when the answer will arrive asynchronously via SSE.
     */
    suspend fun handleStreamablePost(call: ApplicationCall, serverFactory: () -> Server) {
        // The POST leg bootstraps or continues the MCP conversation, so we do strict parsing
        // here to control error responses instead of delegating to Ktor's built-in pipeline.
        val rawBody = runCatching { call.receiveText() }.getOrElse { throwable ->
            logRejected("unreadable_body", throwable)
            call.respond(HttpStatusCode.BadRequest, "Invalid request body")
            return
        }

        if (rawBody.isBlank()) {
            logRejected("empty_body", null)
            call.respond(HttpStatusCode.BadRequest, "Empty request body")
            return
        }

        val message = runCatching { McpJson.decodeFromString<JSONRPCMessage>(rawBody) }.getOrElse { throwable ->
            logRejected("invalid_payload", throwable)
            call.respond(HttpStatusCode.BadRequest, "Invalid MCP payload")
            return
        }

        val sessionIdHeader = call.request.headers[MCP_SESSION_ID_HEADER]
        val session = if (sessionIdHeader.isNullOrBlank()) {
            if (message !is JSONRPCRequest) {
                logRejected("missing_session", null)
                call.respond(HttpStatusCode.BadRequest, "New sessions must start with a JSON-RPC request")
                return
            }

            // No session id means the client is negotiating a brand new MCP session over HTTP.
            // We mint one eagerly because StreamableHttp requires both REST and SSE legs to
            // agree on the same identifier.
            streamableSessions.createSession(serverFactory).also {
                call.response.headers.append(MCP_SESSION_ID_HEADER, it.id)
                logSessionOpened(it.id, message)
            }
        } else {
            val existing = streamableSessions.getSession(sessionIdHeader)
            if (existing == null) {
                logRejected("unknown_session", null)
                call.respond(HttpStatusCode.Gone, "Unknown MCP session")
                return
            }
            call.response.headers.append(MCP_SESSION_ID_HEADER, existing.id)
            existing
        }

        // Adds the session to all logs written while the message is processed, including action logs
        val mdc = MDC.getCopyOfContextMap().orEmpty() + (SESSION_ID_LOG_KEY to session.id)
        when (val outcome = runCatching {
            withContext(MDCContext(mdc)) { session.mcpTransport.processMessage(message) }
        }.getOrElse { throwable ->
            if (throwable is TimeoutCancellationException) {
                call.respond(HttpStatusCode.RequestTimeout, "MCP request timed out")
            } else {
                logger.error("Error handling MCP request for session ${session.id}", throwable)
                call.respond(HttpStatusCode.InternalServerError, "MCP handling error")
            }
            return
        }) {
            is StreamableHttpResponse.Json -> {
                val payload = McpJson.encodeToString(outcome.message)
                call.respondText(payload, ContentType.Application.Json)
            }

            StreamableHttpResponse.Accepted -> {
                // Indicates the server deferred the response and will stream data through SSE.
                call.respond(HttpStatusCode.Accepted)
            }
        }
    }

    /**
     * Handles explicit session teardown: validates the client-provided session id, closes the
     * transport + MCP server pair, and reports whether a matching session still existed.
     */
    suspend fun handleStreamableDelete(call: ApplicationCall) {
        val sessionId = call.request.headers[MCP_SESSION_ID_HEADER]
        if (sessionId.isNullOrBlank()) {
            logRejected("missing_session", null)
            call.respond(HttpStatusCode.BadRequest, "Missing MCP session header")
            return
        }

        val closed = streamableSessions.closeSession(sessionId)
        if (!closed) {
            logRejected("unknown_session", null)
            call.respond(HttpStatusCode.Gone, "Session already closed")
            return
        }

        call.respond(HttpStatusCode.NoContent)
    }

    /**
     * Route plugin that inspects presence of "mcp-session-id" header on GET requests (SSE).
     *
     * - If not found, then throws a BadRequest exception.
     * - If found, tries to retrieve the associated session from the manager.
     *   - If not found, then throws a Gone exception.
     *   - If found, attaches the session to the call attributes so it can be retrieved later.
     */
    fun createMcpSseGuard(): RouteScopedPlugin<Unit> {
        return createRouteScopedPlugin("McpSseGuard") {
            onCall { call ->
                if (call.request.httpMethod == HttpMethod.Get) {
                    val sessionId = call.request.headers[MCP_SESSION_ID_HEADER]
                    if (sessionId.isNullOrBlank()) {
                        logRejected("missing_session", null)
                        throw McpMissingSessionHeaderException()
                    }
                    val session = streamableSessions.getSession(sessionId)
                    if (session == null) {
                        logRejected("unknown_session", null)
                        throw McpUnknownSessionException()
                    }

                    call.attributes.put(MCP_SESSION_ATTR, session)
                }
            }
        }
    }

    private fun logRejected(reason: String, cause: Throwable?) {
        logger.atWarn()
            .addKeyValue("reason", reason)
            .setCause(cause)
            .log("mcp.message.rejected")
    }

    /**
     * Logs the client name and version as declared by the client in its first message.
     * They are missing when the client doesn't declare them.
     */
    private fun logSessionOpened(sessionId: String, message: JSONRPCRequest) {
        val clientInfo = (message.params as? JsonObject)?.get("clientInfo") as? JsonObject
        logger.atInfo()
            .addKeyValue(SESSION_ID_LOG_KEY, sessionId)
            .addKeyValue("mcp.client.name", (clientInfo?.get("name") as? JsonPrimitive)?.contentOrNull)
            .addKeyValue("mcp.client.version", (clientInfo?.get("version") as? JsonPrimitive)?.contentOrNull)
            .log("mcp.session.opened")
    }

    companion object {
        internal const val SESSION_ID_LOG_KEY = "mcp.session.id"
        private val logger = LoggerFactory.getLogger(McpStreamableHttpBridge::class.java)
        private const val MCP_SESSION_ID_HEADER = "mcp-session-id"
        private const val LAST_EVENT_ID_HEADER = "Last-Event-ID"
        private val MCP_SESSION_ATTR: AttributeKey<McpStreamableHttpSession> = AttributeKey("McpSession")
    }
}
