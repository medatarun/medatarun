package io.medatarun.httpserver.commons

import com.auth0.jwt.interfaces.DecodedJWT
import com.auth0.jwt.interfaces.JWTVerifier
import io.ktor.http.*
import io.ktor.http.auth.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.response.*
import io.medatarun.auth.ports.exposed.OidcService
import io.medatarun.httpserver.commons.AppHttpServerJwtSecurity.AUTH_MEDATARUN_JWT
import io.medatarun.lang.exceptions.MedatarunException
import io.medatarun.lang.exceptions.MedatarunUserException
import io.medatarun.lang.http.StatusCode
import org.slf4j.LoggerFactory

object AppHttpServerJwtSecurity {
    /**
     * Name of the security plugin that provides Jwt checks
     */
    const val AUTH_MEDATARUN_JWT = "medatarun-jwt"

    private val logger = LoggerFactory.getLogger(AppHttpServerJwtSecurity::class.java)

    /**
     * Finds the verifier of [token]. Logs why the token is refused, either here (unknown issuer for example)
     * or later when Ktor calls the verifier (expired token for example).
     *
     * Ktor only gives the reason in its debug logs: the `challenge` block doesn't receive it.
     */
    fun resolveVerifier(oidcService: OidcService, token: String): JWTVerifier {
        val verifier = logRefusal { oidcService.jwtVerifierResolver().resolve(token) }
        return object : JWTVerifier {
            override fun verify(token: String): DecodedJWT = logRefusal { verifier.verify(token) }
            override fun verify(jwt: DecodedJWT): DecodedJWT = logRefusal { verifier.verify(jwt) }
        }
    }

    private fun <T> logRefusal(block: () -> T): T {
        try {
            return block()
        } catch (e: Exception) {
            logger.atInfo()
                .addKeyValue("reason", "invalid_token")
                .addKeyValue("error.type", e::class.simpleName)
                .addKeyValue("error.message", e.message)
                .log("auth.rejected")
            throw e
        }
    }
}

/**
 * Note that there is NO endpoint to get OAuth tokens; this is done with
 * `https://<medatarun>/api/auth/token` which is an Action as all other actions.
 *
 * Only OIDC has specific endpoints
 */
fun Application.installJwtSecurity(oidcService: OidcService) {
    install(Authentication) {
        jwt(AUTH_MEDATARUN_JWT) {
            skipWhen { call ->
                // Skip authentication if there is no authorization header.
                // Be careful, authorization header can be mixed lowercase (ChatGPT Codex) sometimes
                // If skipped, then principal will be null (or another mechanism will relay)
                call.request.headers.names().none{ it.equals(HttpHeaders.Authorization, ignoreCase = true) }
            }
            verifier { header ->
                // Extract the bearer token and call our resolver that can mix
                // multiple JWT issuers
                val token = extractBearerToken(header) ?: return@verifier null
                AppHttpServerJwtSecurity.resolveVerifier(oidcService, token)
            }
            validate { cred ->
                // Build a principal
                JWTPrincipal(cred.payload)
            }
            challenge { _, _ ->
                // In case of errors
                call.respond(HttpStatusCode.Unauthorized, "invalid or missing token")
            }
        }
    }
}

private fun extractBearerToken(header: HttpAuthHeader): String? {
    // Ktor exposes a single parsed Authorization header, not the raw list. If multiple Authorization headers
    // are sent, they may be merged or only the first retained depending on the server. Returning null keeps
    // this path as an auth failure (401 via "challenge" method) instead of throwing and risking a 500. Detecting
    // multiple headers requires inspecting raw headers earlier in the pipeline.
    if (header !is HttpAuthHeader.Single) {
        return null
    }
    if (!header.authScheme.equals("Bearer", ignoreCase = true)) {
        return null
    }
    return header.blob
}

class JwtInvalidTokenException : MedatarunUserException("Invalid Jwt token, must contain iss and sub.", StatusCode.UNAUTHORIZED)
