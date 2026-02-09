package com.keepclose.api

import com.keepclose.config.AppConfig
import com.keepclose.config.authenticate
import com.keepclose.config.respondUnauthorized
import com.keepclose.domain.StatsService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.ktor.ext.inject
import java.time.LocalDate
import java.time.format.DateTimeParseException

fun Route.statsRoutes() {
    val statsService by inject<StatsService>()
    val config by inject<AppConfig>()

    route("/stats") {
        // GET /api/v1/stats/overview
        get("/overview") {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@get call.respondUnauthorized()
            }

            val overview = statsService.getOverview()
            call.respond(HttpStatusCode.OK, overview)
        }

        // GET /api/v1/stats/messages
        get("/messages") {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@get call.respondUnauthorized()
            }

            val granularity = call.request.queryParameters["granularity"] ?: "day"
            val dateFrom = call.request.queryParameters["dateFrom"]?.tryParseDate()
            val dateTo = call.request.queryParameters["dateTo"]?.tryParseDate()

            val result = statsService.getMessagesByPeriod(granularity, dateFrom, dateTo)
            call.respond(HttpStatusCode.OK, result)
        }

        // GET /api/v1/stats/types
        get("/types") {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@get call.respondUnauthorized()
            }

            val dateFrom = call.request.queryParameters["dateFrom"]?.tryParseDate()
            val dateTo = call.request.queryParameters["dateTo"]?.tryParseDate()

            val result = statsService.getMessagesByType(dateFrom, dateTo)
            call.respond(HttpStatusCode.OK, result)
        }

        // GET /api/v1/stats/delivery
        get("/delivery") {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@get call.respondUnauthorized()
            }

            val granularity = call.request.queryParameters["granularity"] ?: "day"
            val dateFrom = call.request.queryParameters["dateFrom"]?.tryParseDate()
            val dateTo = call.request.queryParameters["dateTo"]?.tryParseDate()

            val result = statsService.getDeliveryStats(granularity, dateFrom, dateTo)
            call.respond(HttpStatusCode.OK, result)
        }
    }
}

private fun String.tryParseDate(): LocalDate? {
    return try {
        LocalDate.parse(this)
    } catch (e: DateTimeParseException) {
        null
    }
}
