package io.medatarun.auth.ports.needs

import io.medatarun.lang.strings.trimToNull
import java.net.URI

/**
 * External OIDC provider that signs users in instead of the built-in one.
 *
 * [scopes] are the scopes announced as supported in the OAuth Protected
 * Resource Metadata (RFC 9728).
 */
class OidcProviderConfig(val authority: URI, val clientId: String, val scopes: List<String>) {
    companion object {

        /**
         * Scopes announced when the administrator configured an external
         * provider without listing scopes. They are the standard OpenID Connect
         * scopes that carry the claims we read in tokens (name,
         * preferred_username, email). `offline_access` is left out because
         * providers do not all accept it for every client.
         */
        val DEFAULT_SCOPES = listOf("openid", "profile", "email")

        /**
         * Builds the configuration from raw configuration properties.
         *
         * Returns null when authority or client id is missing, meaning the
         * built-in provider is used. [scopesStr] is a comma separated list;
         * when it is missing or blank, [DEFAULT_SCOPES] applies.
         */
        fun valueOf(authorityStr: String?, clientIdStr: String?, scopesStr: String?): OidcProviderConfig? {
            val authority = authorityStr?.trimToNull()?.let { URI(it) }
            val clientId = clientIdStr?.trimToNull()
            if (authority == null || clientId == null) return null
            val configuredScopes = (scopesStr ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val scopes = configuredScopes.ifEmpty { DEFAULT_SCOPES }
            return OidcProviderConfig(authority, clientId, scopes)
        }
    }
}
