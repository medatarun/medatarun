package io.medatarun.httpserver.commons

import io.ktor.server.application.*
import io.ktor.server.application.hooks.*
import io.ktor.server.request.*
import io.ktor.util.*
import io.medatarun.security.AppPrincipal
import io.opentelemetry.context.Context
import kotlinx.coroutines.slf4j.MDCContext
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import kotlin.time.TimeSource

object AppHttpServerRequestLog {
    private val logger = LoggerFactory.getLogger(AppHttpServerRequestLog::class.java)

    private class RequestStart(
        val time: TimeSource.Monotonic.ValueTimeMark,
        val traceContext: Context,
        val mdc: Map<String, String>
    )

    private val REQUEST_START = AttributeKey<RequestStart>("HttpRequestStart")

    /** User who sent the request, kept until the end of the request so that `http.completed` can name the user */
    val REQUEST_PRINCIPAL = AttributeKey<AppPrincipal>("HttpRequestPrincipal")

    /**
     * Adds the IP addresses, the HTTP method and the path to all logs written during an HTTP request,
     * and logs one `http.completed` line per HTTP request.
     */
    val plugin = createApplicationPlugin("AppHttpServerRequestLog") {
        application.intercept(ApplicationCallPipeline.Setup) {
            val mdc = createRequestMdc(call.request)
            // Put a marker REQUEST_START to mark a fresh request. It helps distinguish them from StatusPages internal redirections.
            // REQUEST_START also keeps the OpenTelemetry context, otherwise logs of requests that throw an exception will have no trace_id.
            call.attributes.put(REQUEST_START, RequestStart(TimeSource.Monotonic.markNow(), Context.current(), mdc))
            // MDCContext keeps the MDC when Ktor changes thread during the request
            withContext(MDCContext(mdc)) { proceed() }
        }
        on(ResponseSent) { call ->
            // Only log when the REQUEST_START marker is present, otherwise logs will be doubled
            // for status pages and internal redirections.
            // Ktor calls this hook twice when StatusPages replaces a response: only the first call logs
            val start = call.attributes.getOrNull(REQUEST_START)
            if (start != null) {
                call.attributes.remove(REQUEST_START)
                val principal = call.attributes.getOrNull(REQUEST_PRINCIPAL)
                val previousMdc = MDC.getCopyOfContextMap()
                // The MDC is empty here for requests that throw an exception, so set it again
                MDC.setContextMap(start.mdc + createUserMdc(principal))
                try {
                    start.traceContext.makeCurrent().use {
                        logger.atInfo()
                            .addKeyValue("http.response.status_code", call.response.status()?.value)
                            .addKeyValue("duration_ms", start.time.elapsedNow().inWholeMilliseconds)
                            .addKeyValue("user_agent.original", call.request.userAgent())
                            .log("http.completed")
                    }
                } finally {
                    if (previousMdc == null) MDC.clear() else MDC.setContextMap(previousMdc)
                }
            }
        }
    }

    /** Adds the user to all logs written by [block]. Without principal, logs have no user. */
    suspend fun withUserInLogs(principal: AppPrincipal?, block: suspend () -> Unit) {
        val mdc = MDC.getCopyOfContextMap().orEmpty() + createUserMdc(principal)
        withContext(MDCContext(mdc)) { block() }
    }

    private fun createUserMdc(principal: AppPrincipal?): Map<String, String> {
        if (principal == null) return emptyMap()
        return mapOf("user.id" to principal.id.asString(), "user.name" to principal.fullname)
    }

    private fun createRequestMdc(request: ApplicationRequest): Map<String, String> {
        val mdc = mutableMapOf(
            "http.request.method" to request.httpMethod.value,
            "url.path" to request.path(),
            "network.peer.address" to request.local.remoteAddress
        )
        val forwardedFor = request.header("X-Forwarded-For")
        if (forwardedFor != null) mdc["http.request.header.x-forwarded-for"] = forwardedFor
        return mdc
    }
}
