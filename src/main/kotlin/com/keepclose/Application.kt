package com.keepclose

import com.keepclose.api.configureRouting
import com.keepclose.api.dto.errorResponse
import com.keepclose.config.AppConfig
import com.keepclose.config.configureCors
import com.keepclose.config.configureKoin
import com.keepclose.domain.ApiKeyService
import com.keepclose.domain.AuthService
import com.keepclose.infrastructure.database.DatabaseFactory
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.callloging.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import kotlinx.serialization.json.Json
import org.koin.ktor.ext.inject
import org.slf4j.event.Level

fun main() {
    embeddedServer(
        Netty,
        port = System.getenv("PORT")?.toIntOrNull() ?: 8080,
        host = "0.0.0.0",
        module = Application::module
    ).start(wait = true)
}

fun Application.module() {
    val config = AppConfig()

    // Initialize database
    DatabaseFactory.init(config)

    configureKoin()
    configureSerialization()
    configureCors()
    configureMonitoring()
    configureErrorHandling()
    configureRouting()

    // Post-startup tasks
    val authService by inject<AuthService>()
    val apiKeyService by inject<ApiKeyService>()

    authService.seedAdminIfNeeded()
    apiKeyService.seedLegacyKeyIfNeeded(config.legacyApiKey)
}

fun Application.configureSerialization() {
    install(ContentNegotiation) {
        json(Json {
            prettyPrint = true
            isLenient = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        })
    }
}

fun Application.configureMonitoring() {
    install(CallLogging) {
        level = Level.INFO
        filter { call -> call.request.local.uri.startsWith("/api") || call.request.local.uri.startsWith("/internal") }
        format { call ->
            val status = call.response.status()
            val method = call.request.local.method.value
            val uri = call.request.local.uri
            val duration = call.processingTimeMillis()
            "$method $uri -> $status (${duration}ms)"
        }
    }
}

fun Application.configureErrorHandling() {
    install(StatusPages) {
        exception<kotlinx.serialization.SerializationException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                errorResponse("VALIDATION_ERROR", cause.message ?: "Invalid request body")
            )
        }

        exception<IllegalArgumentException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                errorResponse("VALIDATION_ERROR", cause.message ?: "Invalid argument")
            )
        }

        exception<Throwable> { call, cause ->
            call.application.environment.log.error("Unhandled exception", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                errorResponse("INTERNAL_ERROR", cause.message ?: "Internal server error")
            )
        }

        status(HttpStatusCode.NotFound) { call, _ ->
            call.respond(
                HttpStatusCode.NotFound,
                errorResponse("NOT_FOUND", "Resource not found")
            )
        }

        status(HttpStatusCode.TooManyRequests) { call, _ ->
            call.respond(
                HttpStatusCode.TooManyRequests,
                errorResponse("RATE_LIMITED", "Too many requests")
            )
        }
    }
}
