package com.keepclose.domain

import com.keepclose.api.dto.*
import com.keepclose.config.AuthContext
import com.keepclose.domain.model.MessageSource
import com.keepclose.domain.model.MessageStatus
import com.keepclose.domain.model.MessageType
import com.keepclose.infrastructure.database.Messages
import com.keepclose.infrastructure.storage.AudioStorage
import com.keepclose.infrastructure.storage.MediaStorage
import com.keepclose.infrastructure.tts.ElevenLabsClient
import com.keepclose.infrastructure.whatsapp.BaileysClient
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greaterEq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.lessEq
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.*

class MessageService(
    private val baileysClient: BaileysClient,
    private val elevenLabsClient: ElevenLabsClient,
    private val audioStorage: AudioStorage,
    private val mediaStorage: MediaStorage
) {
    private val logger = LoggerFactory.getLogger(MessageService::class.java)
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Send a message with persistence
     */
    suspend fun sendMessage(
        request: SendMessageRequest,
        authContext: AuthContext?,
        source: MessageSource = MessageSource.API
    ): Result<String> {
        return try {
            logger.info("Processing message request: type=${request.type}, to=${request.to}")

            // Determine content text and media url for persistence
            val contentText = when (request.type) {
                MessageType.TEXT -> request.text?.body
                MessageType.AUDIO -> request.audio?.tts?.text
                MessageType.IMAGE -> request.image?.caption
                MessageType.DOCUMENT -> request.document?.caption
                MessageType.VIDEO -> request.video?.caption
            }

            val mediaUrl = when (request.type) {
                MessageType.IMAGE -> request.image?.url
                MessageType.DOCUMENT -> request.document?.url
                MessageType.VIDEO -> request.video?.url
                else -> null
            }

            val ttsConfig = if (request.type == MessageType.AUDIO && request.audio?.tts != null) {
                json.encodeToString(request.audio.tts)
            } else null

            // Create message in DB with QUEUED status
            val messageId = transaction {
                Messages.insert {
                    it[recipientPhone] = request.to
                    it[type] = request.type
                    it[Messages.contentText] = contentText
                    it[Messages.mediaUrl] = mediaUrl
                    it[Messages.ttsConfig] = ttsConfig
                    it[status] = MessageStatus.QUEUED
                    it[Messages.messageSource] = source
                    it[queuedAt] = LocalDateTime.now()
                    it[createdAt] = LocalDateTime.now()

                    if (authContext?.authType == "API_KEY") {
                        it[apiKeyId] = authContext.apiKeyId?.let { id -> UUID.fromString(id) }
                        it[apiKeyLabel] = authContext.apiKeyLabel
                    }
                } get Messages.id
            }

            // Send the message
            val sendResult = when (request.type) {
                MessageType.TEXT -> sendTextMessage(request)
                MessageType.AUDIO -> sendAudioMessage(request)
                MessageType.IMAGE -> sendImageMessage(request)
                MessageType.DOCUMENT -> sendDocumentMessage(request)
                MessageType.VIDEO -> sendVideoMessage(request)
            }

            sendResult.fold(
                onSuccess = { whatsappMsgId ->
                    // Update message status to SENT
                    transaction {
                        Messages.update({ Messages.id eq messageId }) {
                            it[status] = MessageStatus.SENT
                            it[whatsappMessageId] = whatsappMsgId
                            it[sentAt] = LocalDateTime.now()
                        }
                    }
                    logger.info("Message sent successfully: id=$messageId, waId=$whatsappMsgId")
                    Result.success(messageId.toString())
                },
                onFailure = { error ->
                    // Update message status to FAILED
                    transaction {
                        Messages.update({ Messages.id eq messageId }) {
                            it[status] = MessageStatus.FAILED
                            it[errorMessage] = error.message ?: "Unknown error"
                            it[failedAt] = LocalDateTime.now()
                        }
                    }
                    logger.error("Message failed: id=$messageId, error=${error.message}")
                    Result.failure(error)
                }
            )
        } catch (e: Exception) {
            logger.error("Failed to send message", e)
            Result.failure(e)
        }
    }

    private suspend fun sendTextMessage(request: SendMessageRequest): Result<String> {
        val text = request.text?.body
            ?: return Result.failure(IllegalArgumentException("Text payload with 'body' is required for TEXT messages"))

        logger.debug("Sending text message to ${request.to}")
        return baileysClient.sendText(request.to, text)
    }

    private suspend fun sendAudioMessage(request: SendMessageRequest): Result<String> {
        val audioPayload = request.audio
            ?: return Result.failure(IllegalArgumentException("Audio payload is required for AUDIO messages"))

        val audioPath = when (audioPayload.source) {
            com.keepclose.domain.model.AudioSource.PRE_RECORDED -> {
                val preRecordedId = audioPayload.preRecordedId
                    ?: return Result.failure(IllegalArgumentException("preRecordedId is required for PRE_RECORDED audio"))

                logger.debug("Using pre-recorded audio: $preRecordedId")
                audioStorage.getAudioPath(preRecordedId)
                    ?: return Result.failure(IllegalArgumentException("Pre-recorded audio not found: $preRecordedId"))
            }

            com.keepclose.domain.model.AudioSource.TTS -> {
                val ttsPayload = audioPayload.tts
                    ?: return Result.failure(IllegalArgumentException("TTS payload is required for TTS audio"))

                logger.debug("Generating TTS audio for text: ${ttsPayload.text.take(50)}...")

                val audioBytes = elevenLabsClient.generateAudio(
                    text = ttsPayload.text,
                    voiceId = ttsPayload.voiceId,
                    modelId = ttsPayload.modelId,
                    speed = ttsPayload.speed,
                    stability = ttsPayload.stability,
                    similarityBoost = ttsPayload.similarityBoost,
                    style = ttsPayload.style,
                    speakerBoost = ttsPayload.speakerBoost
                ).getOrElse { error ->
                    logger.error("Failed to generate TTS audio", error)
                    return Result.failure(error)
                }

                val tempFileName = "tts_${UUID.randomUUID()}.ogg"
                audioStorage.saveTempAudio(tempFileName, audioBytes)
                    .getOrElse { error ->
                        logger.error("Failed to save TTS audio", error)
                        return Result.failure(error)
                    }
            }
        }

        logger.debug("Sending audio message to ${request.to}, path: $audioPath")
        return baileysClient.sendAudio(request.to, audioPath)
    }

    private suspend fun sendImageMessage(request: SendMessageRequest): Result<String> {
        val imagePayload = request.image
            ?: return Result.failure(IllegalArgumentException("Image payload is required for IMAGE messages"))

        val (filePath, mimetype) = mediaStorage.downloadMedia(imagePayload.url).getOrElse {
            return Result.failure(it)
        }

        val result = baileysClient.sendImage(request.to, filePath, mimetype, imagePayload.caption)

        // Archive on success
        result.onSuccess {
            mediaStorage.archiveMedia(filePath, imagePayload.url)
        }

        return result
    }

    private suspend fun sendDocumentMessage(request: SendMessageRequest): Result<String> {
        val docPayload = request.document
            ?: return Result.failure(IllegalArgumentException("Document payload is required for DOCUMENT messages"))

        val (filePath, mimetype) = mediaStorage.downloadMedia(docPayload.url).getOrElse {
            return Result.failure(it)
        }

        val result = baileysClient.sendDocument(
            request.to, filePath, mimetype,
            docPayload.filename ?: "document",
            docPayload.caption
        )

        result.onSuccess {
            mediaStorage.archiveMedia(filePath, docPayload.url)
        }

        return result
    }

    private suspend fun sendVideoMessage(request: SendMessageRequest): Result<String> {
        val videoPayload = request.video
            ?: return Result.failure(IllegalArgumentException("Video payload is required for VIDEO messages"))

        val (filePath, mimetype) = mediaStorage.downloadMedia(videoPayload.url).getOrElse {
            return Result.failure(it)
        }

        val result = baileysClient.sendVideo(request.to, filePath, mimetype, videoPayload.caption)

        result.onSuccess {
            mediaStorage.archiveMedia(filePath, videoPayload.url)
        }

        return result
    }

    /**
     * Update delivery status from Baileys webhook
     */
    fun updateDeliveryStatus(whatsappMessageId: String, baileysStatus: Int) {
        val (newStatus, timestampField) = when (baileysStatus) {
            2 -> MessageStatus.SENT to Messages.sentAt
            3 -> MessageStatus.DELIVERED to Messages.deliveredAt
            4 -> MessageStatus.READ to Messages.readAt
            else -> return
        }

        transaction {
            val message = Messages.selectAll().where { Messages.whatsappMessageId eq whatsappMessageId }
                .firstOrNull() ?: return@transaction

            // Only update if new status is "higher" than current
            val currentStatus = message[Messages.status]
            val statusOrder = mapOf(
                MessageStatus.QUEUED to 0,
                MessageStatus.SENT to 1,
                MessageStatus.DELIVERED to 2,
                MessageStatus.READ to 3,
                MessageStatus.FAILED to -1
            )

            if ((statusOrder[newStatus] ?: 0) > (statusOrder[currentStatus] ?: 0)) {
                Messages.update({ Messages.whatsappMessageId eq whatsappMessageId }) {
                    it[status] = newStatus
                    it[timestampField] = LocalDateTime.now()
                }
                logger.debug("Delivery status updated: waId=$whatsappMessageId, status=$newStatus")
            }
        }
    }

    /**
     * Get paginated list of messages with filters
     */
    fun getMessages(
        page: Int,
        limit: Int,
        status: MessageStatus?,
        type: MessageType?,
        recipient: String?,
        search: String?,
        dateFrom: LocalDate?,
        dateTo: LocalDate?,
        source: MessageSource?,
        sortBy: String,
        sortOrder: String
    ): PaginatedMessages {
        return transaction {
            var query = Messages.selectAll()

            // Apply filters
            if (status != null) {
                query = query.andWhere { Messages.status eq status }
            }
            if (type != null) {
                query = query.andWhere { Messages.type eq type }
            }
            if (recipient != null) {
                query = query.andWhere { Messages.recipientPhone like "%$recipient%" }
            }
            if (search != null) {
                query = query.andWhere {
                    (Messages.contentText like "%$search%") or
                            (Messages.recipientPhone like "%$search%") or
                            (Messages.recipientName like "%$search%")
                }
            }
            if (dateFrom != null) {
                query = query.andWhere { Messages.createdAt greaterEq dateFrom.atStartOfDay() }
            }
            if (dateTo != null) {
                query = query.andWhere { Messages.createdAt lessEq dateTo.atTime(LocalTime.MAX) }
            }
            if (source != null) {
                query = query.andWhere { Messages.messageSource eq source }
            }

            val total = query.count()
            val totalPages = ((total + limit - 1) / limit).toInt()

            // Sorting
            val sortColumn = when (sortBy) {
                "status" -> Messages.status
                "type" -> Messages.type
                "recipientPhone" -> Messages.recipientPhone
                "sentAt" -> Messages.sentAt
                "queuedAt" -> Messages.queuedAt
                else -> Messages.createdAt
            }

            val order = if (sortOrder.equals("asc", ignoreCase = true)) SortOrder.ASC else SortOrder.DESC

            val offset = ((page - 1) * limit).toLong()
            val messages = query
                .orderBy(sortColumn to order)
                .limit(limit, offset)
                .map { row -> rowToMessageDetail(row) }

            PaginatedMessages(
                data = messages,
                pagination = PaginationInfo(
                    page = page,
                    limit = limit,
                    total = total,
                    totalPages = totalPages
                )
            )
        }
    }

    /**
     * Get a single message by ID
     */
    fun getMessage(id: String): MessageDetail? {
        val uuid = try {
            UUID.fromString(id)
        } catch (e: IllegalArgumentException) {
            return null
        }

        return transaction {
            Messages.selectAll().where { Messages.id eq uuid }
                .firstOrNull()
                ?.let { rowToMessageDetail(it) }
        }
    }

    /**
     * Resend a message by ID
     */
    suspend fun resendMessage(id: String, authContext: AuthContext?): Result<String> {
        val original = getMessage(id) ?: return Result.failure(IllegalArgumentException("Message not found: $id"))

        // Rebuild the send request from the original message
        val request = when (original.type) {
            MessageType.TEXT -> SendMessageRequest(
                to = original.recipientPhone,
                type = MessageType.TEXT,
                text = original.contentText?.let { TextPayload(body = it) }
            )
            MessageType.AUDIO -> {
                val ttsPayload = original.ttsConfig?.let {
                    try { json.decodeFromString<TtsPayload>(it) } catch (e: Exception) { null }
                }
                SendMessageRequest(
                    to = original.recipientPhone,
                    type = MessageType.AUDIO,
                    audio = if (ttsPayload != null) {
                        AudioPayload(source = com.keepclose.domain.model.AudioSource.TTS, tts = ttsPayload)
                    } else null
                )
            }
            MessageType.IMAGE -> SendMessageRequest(
                to = original.recipientPhone,
                type = MessageType.IMAGE,
                image = original.mediaUrl?.let { ImagePayload(url = it, caption = original.contentText) }
            )
            MessageType.DOCUMENT -> SendMessageRequest(
                to = original.recipientPhone,
                type = MessageType.DOCUMENT,
                document = original.mediaUrl?.let { DocumentPayload(url = it, caption = original.contentText) }
            )
            MessageType.VIDEO -> SendMessageRequest(
                to = original.recipientPhone,
                type = MessageType.VIDEO,
                video = original.mediaUrl?.let { VideoPayload(url = it, caption = original.contentText) }
            )
        }

        return sendMessage(request, authContext)
    }

    suspend fun checkBaileysStatus(): String {
        return baileysClient.getStatus().getOrElse { "error" }
    }

    private fun rowToMessageDetail(row: ResultRow): MessageDetail {
        return MessageDetail(
            id = row[Messages.id].toString(),
            recipientPhone = row[Messages.recipientPhone],
            recipientName = row[Messages.recipientName],
            type = row[Messages.type],
            contentText = row[Messages.contentText],
            mediaUrl = row[Messages.mediaUrl],
            mediaLocalPath = row[Messages.mediaLocalPath],
            ttsConfig = row[Messages.ttsConfig],
            status = row[Messages.status],
            errorMessage = row[Messages.errorMessage],
            apiKeyId = row[Messages.apiKeyId]?.toString(),
            apiKeyLabel = row[Messages.apiKeyLabel],
            source = row[Messages.messageSource],
            broadcastId = row[Messages.broadcastId]?.toString(),
            scheduledId = row[Messages.scheduledId]?.toString(),
            whatsappMessageId = row[Messages.whatsappMessageId],
            queuedAt = row[Messages.queuedAt].toString(),
            sentAt = row[Messages.sentAt]?.toString(),
            deliveredAt = row[Messages.deliveredAt]?.toString(),
            readAt = row[Messages.readAt]?.toString(),
            failedAt = row[Messages.failedAt]?.toString(),
            createdAt = row[Messages.createdAt].toString()
        )
    }
}
