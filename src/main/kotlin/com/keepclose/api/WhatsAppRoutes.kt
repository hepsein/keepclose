package com.keepclose.api

import com.keepclose.api.dto.QrEvent
import com.keepclose.api.dto.WhatsAppStatus
import com.keepclose.api.dto.errorResponse
import com.keepclose.config.AppConfig
import com.keepclose.config.authenticate
import com.keepclose.config.respondUnauthorized
import com.keepclose.infrastructure.whatsapp.BaileysClient
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.delay
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.ktor.ext.inject

fun Route.whatsAppRoutes() {
    val baileysClient by inject<BaileysClient>()
    val config by inject<AppConfig>()
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    route("/whatsapp") {
        // GET /api/v1/whatsapp/status
        get("/status") {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@get call.respondUnauthorized()
            }

            try {
                val detailedStatus = baileysClient.getDetailedStatus().getOrNull()

                if (detailedStatus != null) {
                    val frontendStatus = when (detailedStatus.status) {
                        "connected" -> "connected"
                        "qr_pending" -> "waiting_for_qr"
                        else -> "disconnected"
                    }

                    call.respond(
                        HttpStatusCode.OK,
                        WhatsAppStatus(
                            status = frontendStatus,
                            phoneNumber = detailedStatus.phoneNumber,
                            profileName = detailedStatus.profileName,
                            profilePicture = detailedStatus.profilePicture
                        )
                    )
                } else {
                    call.respond(
                        HttpStatusCode.OK,
                        WhatsAppStatus(status = "disconnected")
                    )
                }
            } catch (e: Exception) {
                call.respond(
                    HttpStatusCode.InternalServerError,
                    errorResponse("WHATSAPP_ERROR", e.message ?: "Failed to get WhatsApp status")
                )
            }
        }

        // GET /api/v1/whatsapp/qr — SSE stream for QR code updates
        get("/qr") {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@get call.respondUnauthorized()
            }

            call.response.header(HttpHeaders.CacheControl, "no-cache")
            call.response.header(HttpHeaders.Connection, "keep-alive")
            call.response.header("X-Accel-Buffering", "no")

            call.respondTextWriter(contentType = ContentType.Text.EventStream) {
                var lastQr: String? = null
                var lastStatus: String? = null
                var iterations = 0
                val maxIterations = 150 // 5 minutes at 2s intervals

                while (iterations < maxIterations) {
                    try {
                        val statusResult = baileysClient.getStatus().getOrNull() ?: "disconnected"
                        val frontendStatus = when (statusResult) {
                            "connected" -> "connected"
                            "qr_pending" -> "waiting_for_qr"
                            else -> "disconnected"
                        }

                        val qr = if (statusResult == "qr_pending") {
                            baileysClient.getQrCode().getOrNull()
                        } else null

                        // Send update if something changed
                        if (qr != lastQr || frontendStatus != lastStatus) {
                            lastQr = qr
                            lastStatus = frontendStatus

                            when (frontendStatus) {
                                "connected" -> {
                                    val event = json.encodeToString(
                                        QrEvent(type = "connected", status = WhatsAppStatus(status = "connected"))
                                    )
                                    write("data: $event\n\n")
                                    flush()
                                    return@respondTextWriter // Connection successful, end stream
                                }
                                "waiting_for_qr" -> {
                                    val event = json.encodeToString(
                                        QrEvent(type = "qr", qr = qr)
                                    )
                                    write("data: $event\n\n")
                                    flush()
                                }
                                else -> {
                                    val event = json.encodeToString(
                                        QrEvent(type = "disconnected")
                                    )
                                    write("data: $event\n\n")
                                    flush()
                                }
                            }
                        }
                    } catch (e: Exception) {
                        // Ignore errors during polling, connection might be closing
                    }

                    iterations++
                    delay(2000) // Poll every 2 seconds
                }

                // Timeout
                val event = json.encodeToString(QrEvent(type = "timeout"))
                write("data: $event\n\n")
                flush()
            }
        }

        // POST /api/v1/whatsapp/logout
        post("/logout") {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@post call.respondUnauthorized()
            }

            val result = baileysClient.logout()

            result.fold(
                onSuccess = {
                    call.respond(HttpStatusCode.OK, mapOf("message" to "WhatsApp disconnected"))
                },
                onFailure = { error ->
                    call.respond(
                        HttpStatusCode.InternalServerError,
                        errorResponse("WHATSAPP_ERROR", error.message ?: "Failed to logout from WhatsApp")
                    )
                }
            )
        }
    }
}
