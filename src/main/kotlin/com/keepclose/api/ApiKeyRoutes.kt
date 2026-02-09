package com.keepclose.api

import com.keepclose.api.dto.CreateApiKeyRequest
import com.keepclose.api.dto.errorResponse
import com.keepclose.config.AppConfig
import com.keepclose.config.authenticate
import com.keepclose.config.respondUnauthorized
import com.keepclose.domain.ApiKeyService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.ktor.ext.inject

fun Route.apiKeyRoutes() {
    val apiKeyService by inject<ApiKeyService>()
    val config by inject<AppConfig>()

    route("/api-keys") {
        // GET /api/v1/api-keys — List all API keys
        get {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@get call.respondUnauthorized()
            }

            val keys = apiKeyService.listApiKeys()
            call.respond(HttpStatusCode.OK, keys)
        }

        // POST /api/v1/api-keys — Create a new API key
        post {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@post call.respondUnauthorized()
            }

            try {
                val request = call.receive<CreateApiKeyRequest>()

                if (request.label.isBlank()) {
                    return@post call.respond(
                        HttpStatusCode.BadRequest,
                        errorResponse("VALIDATION_ERROR", "Label is required")
                    )
                }

                val result = apiKeyService.createApiKey(request.label)
                call.respond(HttpStatusCode.Created, result)
            } catch (e: Exception) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    errorResponse("BAD_REQUEST", e.message ?: "Invalid request")
                )
            }
        }

        // DELETE /api/v1/api-keys/:id — Revoke an API key
        delete("/{id}") {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@delete call.respondUnauthorized()
            }

            val id = call.parameters["id"]
            if (id.isNullOrBlank()) {
                return@delete call.respond(
                    HttpStatusCode.BadRequest,
                    errorResponse("VALIDATION_ERROR", "API key ID is required")
                )
            }

            val deleted = apiKeyService.deleteApiKey(id)
            if (deleted) {
                call.respond(HttpStatusCode.OK, mapOf("message" to "API key revoked"))
            } else {
                call.respond(
                    HttpStatusCode.NotFound,
                    errorResponse("NOT_FOUND", "API key not found")
                )
            }
        }
    }
}
