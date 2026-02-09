package com.keepclose.api.dto

import com.keepclose.domain.model.MessageSource
import com.keepclose.domain.model.MessageStatus
import com.keepclose.domain.model.MessageType
import kotlinx.serialization.Serializable

@Serializable
data class MessageDetail(
    val id: String,
    val recipientPhone: String,
    val recipientName: String? = null,
    val type: MessageType,
    val contentText: String? = null,
    val mediaUrl: String? = null,
    val mediaLocalPath: String? = null,
    val ttsConfig: String? = null,
    val status: MessageStatus,
    val errorMessage: String? = null,
    val apiKeyId: String? = null,
    val apiKeyLabel: String? = null,
    val source: MessageSource,
    val broadcastId: String? = null,
    val scheduledId: String? = null,
    val whatsappMessageId: String? = null,
    val queuedAt: String,
    val sentAt: String? = null,
    val deliveredAt: String? = null,
    val readAt: String? = null,
    val failedAt: String? = null,
    val createdAt: String
)

@Serializable
data class PaginatedMessages(
    val data: List<MessageDetail>,
    val pagination: PaginationInfo
)

@Serializable
data class PaginationInfo(
    val page: Int,
    val limit: Int,
    val total: Long,
    val totalPages: Int
)
