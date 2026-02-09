package com.keepclose.config

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.plugins.cors.routing.*

fun Application.configureCors() {
    val config = AppConfig()

    install(CORS) {
        if (config.corsOrigin == "*") {
            anyHost()
        } else {
            config.corsOrigin.split(",").forEach { origin ->
                allowHost(origin.trim().removePrefix("http://").removePrefix("https://"),
                    schemes = listOf("http", "https"))
            }
        }

        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Delete)
        allowMethod(HttpMethod.Options)

        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowHeader("X-API-Key")

        allowCredentials = true
        maxAgeInSeconds = 3600
    }
}
