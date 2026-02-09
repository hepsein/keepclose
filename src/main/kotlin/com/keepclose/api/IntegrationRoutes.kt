package com.keepclose.api

import com.keepclose.api.dto.*
import com.keepclose.config.AppConfig
import com.keepclose.config.authenticate
import com.keepclose.config.respondUnauthorized
import com.keepclose.infrastructure.contacts.ICloudContactsClient
import com.keepclose.infrastructure.tts.ElevenLabsClient
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.ktor.ext.inject

fun Route.integrationRoutes() {
    val config by inject<AppConfig>()
    val elevenLabsClient by inject<ElevenLabsClient>()
    val icloudClient by inject<ICloudContactsClient>()

    route("/integrations") {
        // GET /api/v1/integrations/status
        get("/status") {
            val auth = call.authenticate(config, requireSession = true)
            if (auth == null) {
                return@get call.respondUnauthorized()
            }

            val elevenLabsStatus = try {
                if (config.isElevenLabsConfigured()) {
                    val userInfo = elevenLabsClient.getUserInfo()
                    val defaultVoice = elevenLabsClient.getVoiceInfo(config.elevenLabsDefaultVoiceId)

                    ElevenLabsStatus(
                        connected = userInfo != null,
                        voice = defaultVoice?.let { VoiceInfo(id = it.first, name = it.second) },
                        remainingCharacters = userInfo?.remainingCharacters,
                        characterLimit = userInfo?.characterLimit
                    )
                } else {
                    ElevenLabsStatus(connected = false)
                }
            } catch (e: Exception) {
                ElevenLabsStatus(connected = false)
            }

            val icloudStatus = try {
                if (config.isICloudConfigured()) {
                    val contactCount = icloudClient.getContactCount()
                    ICloudStatus(
                        connected = true,
                        contactCount = contactCount
                    )
                } else {
                    ICloudStatus(connected = false)
                }
            } catch (e: Exception) {
                ICloudStatus(connected = false)
            }

            call.respond(
                HttpStatusCode.OK,
                IntegrationsStatus(
                    elevenlabs = elevenLabsStatus,
                    icloud = icloudStatus
                )
            )
        }
    }
}
