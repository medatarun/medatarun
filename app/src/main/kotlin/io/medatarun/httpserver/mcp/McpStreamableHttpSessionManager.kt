package io.medatarun.httpserver.mcp

import io.medatarun.lang.uuid.UuidUtils
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.Method
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates the lifecycle of [McpStreamableHttpSession] sessions so the HTTP endpoints, SSE transport and
 * underlying MCP server all agree on the same state machine.
 */
internal class McpStreamableHttpSessionManager {
    // Multi-endpoint access means we need a thread-safe map shared between POST and SSE handlers.
    private val sessions = ConcurrentHashMap<String, McpStreamableHttpSession>()

    /**
     * Creates a session for a new MCP Communication channel
     */
    suspend fun createSession(mcpServerFactory:()->Server): McpStreamableHttpSession {
        val sessionId = UuidUtils.generateV4String()
        val transport = McpStreamableHttpTransport(sessionId)
        val server = mcpServerFactory()
        val serverSession = server.createSession(transport)
        // The SDK always answers `server/discover`, which tells clients that they can use the protocol without
        // sessions (2026-07-28). This transport needs sessions: without an answer, clients use `initialize`.
        serverSession.removeRequestHandler(Method.Defined.ServerDiscover)

        // We eagerly wire back-pressure callbacks so stale sessions are culled if either side
        // closes unexpectedly (common when clients lose their SSE connection).
        val session = McpStreamableHttpSession(sessionId, server, transport)
        transport.onClose { removeSession(sessionId) }
        server.onClose { removeSession(sessionId) }

        sessions[sessionId] = session
        return session
    }

    fun getSession(id: String): McpStreamableHttpSession? = sessions[id]

    suspend fun closeSession(id: String): Boolean {
        val removed = removeSession(id)
        // Tear down both the MCP server and transport to avoid leaking coroutine scopes.
        removed?.close()
        return removed != null
    }

    /**
     * Closing a session calls this method several times (explicit close, then server and transport callbacks):
     * only the call that really removes the session logs.
     */
    private fun removeSession(id: String): McpStreamableHttpSession? {
        val removed = sessions.remove(id)
        if (removed != null) {
            logger.atInfo()
                .addKeyValue(McpStreamableHttpBridge.SESSION_ID_LOG_KEY, id)
                .log("mcp.session.closed")
        }
        return removed
    }

    companion object {
        private val logger = LoggerFactory.getLogger(McpStreamableHttpSessionManager::class.java)
    }
}