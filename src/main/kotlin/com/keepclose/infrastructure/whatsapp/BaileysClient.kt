package com.keepclose.infrastructure.whatsapp

import com.keepclose.config.AppConfig
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

class BaileysClient(
    private val httpClient: HttpClient,
    private val config: AppConfig
) {
    private val logger = LoggerFactory.getLogger(BaileysClient::class.java)
    private val baseUrl = config.baileysUrl

    suspend fun sendText(to: String, text: String): Result<String> {
        return try {
            logger.debug("Sending text to Baileys sidecar: to=$to")

            val response: HttpResponse = httpClient.post("$baseUrl/send/text") {
                contentType(ContentType.Application.Json)
                setBody(SendTextRequest(to = formatPhoneNumber(to), text = text))
            }

            if (response.status.isSuccess()) {
                val result = response.body<BaileysResponse>()
                logger.info("Text message sent successfully: messageId=${result.messageId}")
                Result.success(result.messageId ?: "unknown")
            } else {
                val error = "Baileys error: ${response.status}"
                logger.error(error)
                Result.failure(Exception(error))
            }
        } catch (e: Exception) {
            logger.error("Failed to send text message", e)
            Result.failure(e)
        }
    }

    suspend fun sendAudio(to: String, audioPath: String): Result<String> {
        return try {
            logger.debug("Sending audio to Baileys sidecar: to=$to, audioPath=$audioPath")

            val response: HttpResponse = httpClient.post("$baseUrl/send/audio") {
                contentType(ContentType.Application.Json)
                setBody(SendAudioRequest(to = formatPhoneNumber(to), audioPath = audioPath))
            }

            if (response.status.isSuccess()) {
                val result = response.body<BaileysResponse>()
                logger.info("Audio message sent successfully: messageId=${result.messageId}")
                Result.success(result.messageId ?: "unknown")
            } else {
                val error = "Baileys error: ${response.status}"
                logger.error(error)
                Result.failure(Exception(error))
            }
        } catch (e: Exception) {
            logger.error("Failed to send audio message", e)
            Result.failure(e)
        }
    }

    suspend fun sendImage(to: String, filePath: String, mimetype: String?, caption: String?): Result<String> {
        return try {
            logger.debug("Sending image to Baileys sidecar: to=$to, filePath=$filePath")

            val response: HttpResponse = httpClient.post("$baseUrl/send/image") {
                contentType(ContentType.Application.Json)
                setBody(SendMediaRequest(
                    to = formatPhoneNumber(to),
                    filePath = filePath,
                    mimetype = mimetype,
                    caption = caption
                ))
            }

            if (response.status.isSuccess()) {
                val result = response.body<BaileysResponse>()
                logger.info("Image message sent successfully: messageId=${result.messageId}")
                Result.success(result.messageId ?: "unknown")
            } else {
                val error = "Baileys error: ${response.status} - ${response.bodyAsText()}"
                logger.error(error)
                Result.failure(Exception(error))
            }
        } catch (e: Exception) {
            logger.error("Failed to send image message", e)
            Result.failure(e)
        }
    }

    suspend fun sendDocument(to: String, filePath: String, mimetype: String?, filename: String?, caption: String?): Result<String> {
        return try {
            logger.debug("Sending document to Baileys sidecar: to=$to, filePath=$filePath")

            val response: HttpResponse = httpClient.post("$baseUrl/send/document") {
                contentType(ContentType.Application.Json)
                setBody(SendDocumentRequest(
                    to = formatPhoneNumber(to),
                    filePath = filePath,
                    mimetype = mimetype,
                    filename = filename,
                    caption = caption
                ))
            }

            if (response.status.isSuccess()) {
                val result = response.body<BaileysResponse>()
                logger.info("Document message sent successfully: messageId=${result.messageId}")
                Result.success(result.messageId ?: "unknown")
            } else {
                val error = "Baileys error: ${response.status} - ${response.bodyAsText()}"
                logger.error(error)
                Result.failure(Exception(error))
            }
        } catch (e: Exception) {
            logger.error("Failed to send document message", e)
            Result.failure(e)
        }
    }

    suspend fun sendVideo(to: String, filePath: String, mimetype: String?, caption: String?): Result<String> {
        return try {
            logger.debug("Sending video to Baileys sidecar: to=$to, filePath=$filePath")

            val response: HttpResponse = httpClient.post("$baseUrl/send/video") {
                contentType(ContentType.Application.Json)
                setBody(SendMediaRequest(
                    to = formatPhoneNumber(to),
                    filePath = filePath,
                    mimetype = mimetype,
                    caption = caption
                ))
            }

            if (response.status.isSuccess()) {
                val result = response.body<BaileysResponse>()
                logger.info("Video message sent successfully: messageId=${result.messageId}")
                Result.success(result.messageId ?: "unknown")
            } else {
                val error = "Baileys error: ${response.status} - ${response.bodyAsText()}"
                logger.error(error)
                Result.failure(Exception(error))
            }
        } catch (e: Exception) {
            logger.error("Failed to send video message", e)
            Result.failure(e)
        }
    }

    suspend fun getStatus(): Result<String> {
        return try {
            val response: HttpResponse = httpClient.get("$baseUrl/status")

            if (response.status.isSuccess()) {
                val result = response.body<StatusResponse>()
                Result.success(result.status)
            } else {
                Result.failure(Exception("Failed to get status: ${response.status}"))
            }
        } catch (e: Exception) {
            logger.error("Failed to get Baileys status", e)
            Result.failure(e)
        }
    }

    suspend fun getDetailedStatus(): Result<DetailedStatusResponse> {
        return try {
            val response: HttpResponse = httpClient.get("$baseUrl/status/detailed")

            if (response.status.isSuccess()) {
                val result = response.body<DetailedStatusResponse>()
                Result.success(result)
            } else {
                // Fallback to basic status
                val basicResponse: HttpResponse = httpClient.get("$baseUrl/status")
                if (basicResponse.status.isSuccess()) {
                    val basic = basicResponse.body<StatusResponse>()
                    Result.success(DetailedStatusResponse(status = basic.status))
                } else {
                    Result.failure(Exception("Failed to get status: ${response.status}"))
                }
            }
        } catch (e: Exception) {
            logger.error("Failed to get detailed Baileys status", e)
            Result.failure(e)
        }
    }

    suspend fun getQrCode(): Result<String> {
        return try {
            val response: HttpResponse = httpClient.get("$baseUrl/qr")

            if (response.status.isSuccess()) {
                val result = response.body<QrResponse>()
                Result.success(result.qr ?: "No QR available")
            } else {
                Result.failure(Exception("Failed to get QR: ${response.status}"))
            }
        } catch (e: Exception) {
            logger.error("Failed to get QR code", e)
            Result.failure(e)
        }
    }

    suspend fun logout(): Result<Unit> {
        return try {
            logger.info("Requesting WhatsApp logout...")
            val response: HttpResponse = httpClient.post("$baseUrl/logout")

            if (response.status.isSuccess()) {
                logger.info("WhatsApp logout successful")
                Result.success(Unit)
            } else {
                val error = "Baileys logout error: ${response.status}"
                logger.error(error)
                Result.failure(Exception(error))
            }
        } catch (e: Exception) {
            logger.error("Failed to logout from WhatsApp", e)
            Result.failure(e)
        }
    }

    fun formatPhoneNumber(number: String): String {
        // Remove all non-digit characters
        val digits = number.replace(Regex("[^0-9]"), "")

        // Remove leading 0 after European country codes
        return digits.replace(Regex("^(3[0-9]|4[0-9])0(\\d+)$")) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}"
        }
    }
}

@Serializable
private data class SendTextRequest(
    val to: String,
    val text: String
)

@Serializable
private data class SendAudioRequest(
    val to: String,
    val audioPath: String
)

@Serializable
private data class SendMediaRequest(
    val to: String,
    val filePath: String,
    val mimetype: String? = null,
    val caption: String? = null
)

@Serializable
private data class SendDocumentRequest(
    val to: String,
    val filePath: String,
    val mimetype: String? = null,
    val filename: String? = null,
    val caption: String? = null
)

@Serializable
private data class BaileysResponse(
    val success: Boolean,
    val messageId: String? = null,
    val error: String? = null
)

@Serializable
private data class StatusResponse(
    val status: String
)

@Serializable
data class DetailedStatusResponse(
    val status: String,
    val phoneNumber: String? = null,
    val profileName: String? = null,
    val profilePicture: String? = null
)

@Serializable
private data class QrResponse(
    val qr: String? = null
)
