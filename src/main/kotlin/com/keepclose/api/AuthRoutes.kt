package com.keepclose.api

import com.keepclose.api.dto.*
import com.keepclose.config.AppConfig
import com.keepclose.config.AuthContextKey
import com.keepclose.config.authenticate
import com.keepclose.config.respondUnauthorized
import com.keepclose.domain.AuthService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.ktor.ext.inject

fun Route.authRoutes() {
    val authService by inject<AuthService>()
    val config by inject<AppConfig>()

    route("/auth") {
        // POST /api/v1/auth/login
        post("/login") {
            try {
                val request = call.receive<LoginRequest>()

                if (request.email.isBlank() || request.password.isBlank()) {
                    return@post call.respond(
                        HttpStatusCode.BadRequest,
                        errorResponse("VALIDATION_ERROR", "Email and password are required")
                    )
                }

                val result = authService.login(request.email, request.password)

                if (result == null) {
                    return@post call.respond(
                        HttpStatusCode.Unauthorized,
                        errorResponse("INVALID_CREDENTIALS", "Invalid email or password")
                    )
                }

                call.respond(
                    HttpStatusCode.OK,
                    LoginResponse(
                        token = result.token,
                        user = UserInfo(
                            id = result.userId,
                            email = result.email
                        )
                    )
                )
            } catch (e: Exception) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    errorResponse("BAD_REQUEST", e.message ?: "Invalid request")
                )
            }
        }

        // POST /api/v1/auth/logout
        post("/logout") {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@post call.respondUnauthorized()
            }

            auth.userId?.let { authService.logout(it) }

            call.respond(HttpStatusCode.OK, mapOf("message" to "Logged out successfully"))
        }

        // GET /api/v1/auth/me
        get("/me") {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@get call.respondUnauthorized()
            }

            call.respond(
                HttpStatusCode.OK,
                UserInfo(
                    id = auth.userId ?: "",
                    email = auth.email ?: ""
                )
            )
        }
    }
}
