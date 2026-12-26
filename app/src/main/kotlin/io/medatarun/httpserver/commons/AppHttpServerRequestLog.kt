package io.medatarun.httpserver.commons

import io.ktor.server.application.*
import io.ktor.server.application.hooks.*
import io.ktor.server.request.*
import io.ktor.util.*
import io.opentelemetry.context.Context
import org.slf4j.LoggerFactory
import kotlin.time.TimeSource

private val logger = LoggerFactory.getLogger("HTTP")

private class RequestStart(val time: TimeSource.Monotonic.ValueTimeMark, val traceContext: Context)

private val REQUEST_START = AttributeKey<RequestStart>("HttpRequestStart")

/**
 * Logs one `http.completed` line per HTTP request.
 *
 * Must be installed before plugins that may answer the request themselves (CORS), otherwise
 * the requests they answer are not logged.
 */
val AppHttpServerRequestLog = createApplicationPlugin("AppHttpServerRequestLog") {
    onCall { call ->
        // Put a marker REQUEST_START to mark a fresh request. It helps distinguish them from StatusPages internal redirections.
        // REQUEST_START also keeps the OpenTelemetry context, otherwise logs of requests that throw an exception will have no trace_id.
        call.attributes.put(REQUEST_START, RequestStart(TimeSource.Monotonic.markNow(), Context.current()))
    }
    on(ResponseSent) { call ->
        // Only log when the REQUEST_START marker is present, otherwise logs will be doubled
        // for status pages and internal redirections.
        // Ktor calls this hook twice when StatusPages replaces a response: only the first call logs
        val start = call.attributes.getOrNull(REQUEST_START)
        if (start != null) {
            call.attributes.remove(REQUEST_START)
            start.traceContext.makeCurrent().use {
                logger.atInfo()
                    .addKeyValue("http.request.method", call.request.httpMethod.value)
                    .addKeyValue("url.path", call.request.path())
                    .addKeyValue("http.response.status_code", call.response.status()?.value)
                    .addKeyValue("duration_ms", start.time.elapsedNow().inWholeMilliseconds)
                    .addKeyValue("user_agent.original", call.request.userAgent())
                    .addKeyValue("network.peer.address", call.request.local.remoteAddress)
                    .addKeyValue("http.request.header.x-forwarded-for", call.request.header("X-Forwarded-For"))
                    .log("http.completed")
            }
        }
    }
}
