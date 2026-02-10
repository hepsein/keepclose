package com.keepclose.infrastructure.database

import com.keepclose.domain.model.MessageSource
import com.keepclose.domain.model.MessageStatus
import com.keepclose.domain.model.MessageType
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime
import java.time.LocalDateTime

object AdminUsers : Table("admin_users") {
    val id = uuid("id").autoGenerate()
    val email = varchar("email", 255).uniqueIndex()
    val passwordHash = varchar("password_hash", 255)
    val tokenVersion = integer("token_version").default(0)
    val createdAt = datetime("created_at").clientDefault { LocalDateTime.now() }

    override val primaryKey = PrimaryKey(id)
}

object ApiKeys : Table("api_keys") {
    val id = uuid("id").autoGenerate()
    val label = varchar("label", 255)
    val keyHash = varchar("key_hash", 255).uniqueIndex()
    val keyLastFour = varchar("key_last_four", 4)
    val createdAt = datetime("created_at").clientDefault { LocalDateTime.now() }
    val lastUsedAt = datetime("last_used_at").nullable()

    override val primaryKey = PrimaryKey(id)
}

object Messages : Table("messages") {
    val id = uuid("id").autoGenerate()
    val recipientPhone = varchar("recipient_phone", 50).index()
    val recipientName = varchar("recipient_name", 255).nullable()
    val type = enumerationByName<MessageType>("type", 20).index()
    val contentText = text("content_text").nullable()
    val mediaUrl = text("media_url").nullable()
    val mediaLocalPath = text("media_local_path").nullable()
    val ttsConfig = text("tts_config").nullable()
    val status = enumerationByName<MessageStatus>("status", 20).index()
    val errorMessage = text("error_message").nullable()
    val apiKeyId = uuid("api_key_id").references(ApiKeys.id).nullable()
    val apiKeyLabel = varchar("api_key_label", 255).nullable()
    val messageSource = enumerationByName<MessageSource>("source", 20)
    val broadcastId = uuid("broadcast_id").nullable()
    val scheduledId = uuid("scheduled_id").nullable()
    val whatsappMessageId = varchar("whatsapp_message_id", 255).nullable().index()
    val queuedAt = datetime("queued_at").clientDefault { LocalDateTime.now() }
    val sentAt = datetime("sent_at").nullable()
    val deliveredAt = datetime("delivered_at").nullable()
    val readAt = datetime("read_at").nullable()
    val failedAt = datetime("failed_at").nullable()
    val createdAt = datetime("created_at").clientDefault { LocalDateTime.now() }.index()

    override val primaryKey = PrimaryKey(id)
}
