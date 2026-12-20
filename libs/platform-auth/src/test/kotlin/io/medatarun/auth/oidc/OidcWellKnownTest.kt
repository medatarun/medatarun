package io.medatarun.auth.oidc

import io.medatarun.auth.domain.ConfigProperties
import io.medatarun.auth.fixtures.AuthEnvTest
import io.medatarun.auth.internal.jwk.JwksAdapter
import io.medatarun.auth.internal.oidc.OidcServiceImpl.Companion.OIDC_WELL_KNOWN_OPEN_ID_CONFIGURATION
import io.medatarun.platform.db.testkit.EnableDatabaseTests
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URI
import kotlin.test.*

@EnableDatabaseTests
class OidcWellKnownTest {

    private fun requireStringField(source: JsonObject, key: String): String {
        val element = source[key]
        assertNotNull(element)
        assertIs<JsonPrimitive>(element)
        assertTrue(element.isString)
        return element.content
    }

    private fun requireStringArrayField(source: JsonObject, key: String): List<String> {
        val element = source[key]
        assertNotNull(element)
        assertIs<JsonArray>(element)
        val values = mutableListOf<String>()
        for (item in element) {
            assertIs<JsonPrimitive>(item)
            assertTrue(item.isString)
            values.add(item.content)
        }
        return values
    }

    @Test
    fun `wellknown uri is fixed`() {
        val env = AuthEnvTest()
        assertEquals(
            OIDC_WELL_KNOWN_OPEN_ID_CONFIGURATION,
            env.oidcService.oidcWellKnownOpenIdConfigurationUri()
        )
    }


    @Test
    fun `oidcWellKnownOpenIdConfiguration  correct`() {
        val env = AuthEnvTest()
        val publicBaseUrl = env.publicBaseUrl
        // Validate OIDC Discovery metadata required fields and advertised capabilities.
        val json = env.oidcService.oidcWellKnownOpenIdConfiguration()

        val issuer = requireStringField(json, "issuer")
        assertEquals(env.jwtConfig.issuer, issuer)

        val authorizationEndpoint = requireStringField(json, "authorization_endpoint")
        val tokenEndpoint = requireStringField(json, "token_endpoint")
        val userinfoEndpoint = requireStringField(json, "userinfo_endpoint")
        val jwksUri = requireStringField(json, "jwks_uri")

        assertEquals(publicBaseUrl.resolve("/auth/authorize").toString(), authorizationEndpoint)
        assertEquals(publicBaseUrl.resolve("/auth/token").toString(), tokenEndpoint)
        assertEquals(
            publicBaseUrl.resolve("/auth/register").toString(),
            requireStringField(json, "registration_endpoint")
        )
        assertEquals(publicBaseUrl.resolve("/auth/userinfo").toString(), userinfoEndpoint)
        assertEquals(publicBaseUrl.resolve(env.oidcService.oidcJwksUri()).toString(), jwksUri)

        // Ensure we have only "code"
        val responseTypesSupported = requireStringArrayField(json, "response_types_supported")
        assertEquals(1, responseTypesSupported.size)
        assertTrue(responseTypesSupported.contains("code"))

        // Ensure we have only "authorization_code" and "refresh_token"
        val grantTypesSupported = requireStringArrayField(json, "grant_types_supported")
        assertEquals(2, grantTypesSupported.size)
        assertTrue(grantTypesSupported.contains("authorization_code"))
        assertTrue(grantTypesSupported.contains("refresh_token"))

        // Ensure we have only "public"
        val subjectTypesSupported = requireStringArrayField(json, "subject_types_supported")
        assertEquals(1, subjectTypesSupported.size)
        assertTrue(subjectTypesSupported.contains("public"))

        val idTokenAlgs = requireStringArrayField(json, "id_token_signing_alg_values_supported")
        val expectedAlg = JwksAdapter.toJwks(env.jwtKeyMaterial.publicKey, env.jwtKeyMaterial.kid).keys[0].alg
        assertEquals(1, idTokenAlgs.size)
        assertTrue(idTokenAlgs.contains(expectedAlg))

        val scopesSupported = requireStringArrayField(json, "scopes_supported")
        assertTrue(scopesSupported.containsAll(listOf("openid", "profile", "email", "offline_access")))

        val claimsSupported = requireStringArrayField(json, "claims_supported")
        assertTrue(claimsSupported.containsAll(listOf("sub", "iss", "aud", "exp", "iat", "email", "roles")))

        val pkceMethods = requireStringArrayField(json, "code_challenge_methods_supported")
        assertEquals(1, pkceMethods.size)
        assertTrue(pkceMethods.contains("S256"))

        val tokenEndpointAuthMethods = requireStringArrayField(json, "token_endpoint_auth_methods_supported")
        assertEquals(1, tokenEndpointAuthMethods.size)
        assertTrue(tokenEndpointAuthMethods.contains("none"))
    }

    @Test
    fun `oauthProtectedResourceMetadata with built-in provider`() {
        /*
         * Goal: Announce this server as the resource, the built-in provider as authorization server
         *       and the scopes of the built-in provider.
         * Why: Without an external provider, users log in on this server, and the built-in provider
         *      needs offline_access to issue a refresh token.
         * How: Build a service without OIDC provider configuration and verify the three fields.
         */
        val env = AuthEnvTest()

        val json = env.oidcService.oauthProtectedResourceMetadata()

        assertEquals(env.publicBaseUrl.toString(), requireStringField(json, "resource"))
        assertEquals(listOf(env.publicBaseUrl.toString()), requireStringArrayField(json, "authorization_servers"))
        assertEquals(
            listOf("openid", "profile", "email", "offline_access"),
            requireStringArrayField(json, "scopes_supported")
        )
    }

    @Test
    fun `oauthProtectedResourceMetadata with external provider uses default scopes`() {
        /*
         * Goal: Announce the external provider as authorization server with the default scopes.
         * Why: Users log in on the external provider. When no scope list is configured, we announce
         *      openid, profile and email, without offline_access that the provider may not grant.
         * How: Configure authority and client id only, then verify the three fields.
         */
        val authority = URI("https://issuer.example.test")
        val env = AuthEnvTest(
            extraProps = mapOf(
                ConfigProperties.UIOidcAuthority.key to authority.toString(),
                ConfigProperties.UiOidcClientId.key to "client-oidc"
            ),
            publicBaseUrl = URI("https://public.example.test")
        )

        val json = env.oidcService.oauthProtectedResourceMetadata()

        assertEquals("https://public.example.test", requireStringField(json, "resource"))
        assertEquals(listOf(authority.toString()), requireStringArrayField(json, "authorization_servers"))
        assertEquals(listOf("openid", "profile", "email"), requireStringArrayField(json, "scopes_supported"))
    }

    @Test
    fun `oauthProtectedResourceMetadata with external provider uses configured scopes`() {
        /*
         * Goal: Announce the scope list configured for the external provider.
         * Why: The administrator knows which scopes the external provider grants.
         * How: Configure authority, client id and a comma separated scope list containing a space,
         *      then verify the announced scopes are the configured ones, trimmed.
         */
        val env = AuthEnvTest(
            extraProps = mapOf(
                ConfigProperties.UIOidcAuthority.key to "https://issuer.example.test",
                ConfigProperties.UiOidcClientId.key to "client-oidc",
                ConfigProperties.UiOidcScopes.key to "openid, profile,email,offline_access"
            ),
            publicBaseUrl = URI("https://public.example.test")
        )

        val json = env.oidcService.oauthProtectedResourceMetadata()

        assertEquals(
            listOf("openid", "profile", "email", "offline_access"),
            requireStringArrayField(json, "scopes_supported")
        )
    }

}
