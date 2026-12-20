package io.medatarun.httpserver.oauth

import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.medatarun.auth.ports.exposed.OidcService

fun Routing.installOAuth(oidcService: OidcService) {

    // [RFC 9728] OAuth Protected Resource Metadata, defines this URL for
    // OAuth configuration discovery
    get("/.well-known/oauth-protected-resource") {
        call.respond(oidcService.oauthProtectedResourceMetadata())
    }

    // [RFC 8414] OAuth 2.0 Authorization Server Metadata defines this URL as
    // a mecanism for discovering features of our authorization server
    // The content of the JSON can be the same as the one of
    // our OIDC Configuration in /.well-known/openid-configuration
    // as OIDC just adds more information.
    // Note that for [RFC 7591] Dynamic client registration, the returned
    // document contains the "registration_endpoint".
    get("/.well-known/oauth-authorization-server") {
        call.respond(oidcService.oidcWellKnownOpenIdConfiguration())
    }

    // We may later consider dividing resources but not sure for now
    // get("/.well-known/oauth-protected-resource/mcp") {
            // do quite the same thing
    // }
}