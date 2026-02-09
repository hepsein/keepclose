package com.keepclose.api

import com.keepclose.api.dto.*
import com.keepclose.config.AppConfig
import com.keepclose.config.AuthContext
import com.keepclose.config.AuthContextKey
import com.keepclose.config.authenticate
import com.keepclose.config.respondUnauthorized
import com.keepclose.domain.MessageService
import com.keepclose.domain.model.MessageSource
import com.keepclose.domain.model.MessageStatus
import com.keepclose.domain.model.MessageType
import com.keepclose.infrastructure.contacts.ContactData
import com.keepclose.infrastructure.contacts.ICloudContactsClient
import com.keepclose.infrastructure.contacts.LabeledUrlData
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import org.koin.ktor.ext.inject

fun Application.configureRouting() {
    routing {
        healthRoutes()

        route("/api/v1") {
            // Public routes
            authRoutes()

            // Session-only routes
            apiKeyRoutes()
            whatsAppRoutes()
            statsRoutes()
            integrationRoutes()

            // Dual auth routes (session or API key)
            messageRoutes()
            contactRoutes()
        }

        // Internal routes (no auth, only accessible from localhost)
        internalRoutes()
    }
}

fun Route.healthRoutes() {
    val messageService by inject<MessageService>()

    get("/health") {
        try {
            val baileysStatus = messageService.checkBaileysStatus()
            call.respond(
                HttpStatusCode.OK,
                mapOf(
                    "status" to "ok",
                    "baileys" to baileysStatus
                )
            )
        } catch (e: Exception) {
            call.respond(
                HttpStatusCode.ServiceUnavailable,
                mapOf(
                    "status" to "error",
                    "error" to (e.message ?: "Unknown error")
                )
            )
        }
    }
}

fun Route.messageRoutes() {
    val messageService by inject<MessageService>()
    val config by inject<AppConfig>()

    route("/messages") {
        // POST /api/v1/messages — Send a message
        post {
            val auth = call.authenticate(config)
            if (auth == null) {
                return@post call.respondUnauthorized()
            }

            try {
                val request = call.receive<SendMessageRequest>()

                // Validation
                if (request.to.isBlank()) {
                    return@post call.respond(
                        HttpStatusCode.BadRequest,
                        errorResponse("VALIDATION_ERROR", "The 'to' field is required")
                    )
                }

                when (request.type) {
                    MessageType.TEXT -> {
                        if (request.text == null || request.text.body.isBlank()) {
                            return@post call.respond(
                                HttpStatusCode.BadRequest,
                                errorResponse("VALIDATION_ERROR", "Text payload with 'body' is required for TEXT messages")
                            )
                        }
                    }
                    MessageType.AUDIO -> {
                        if (request.audio == null) {
                            return@post call.respond(
                                HttpStatusCode.BadRequest,
                                errorResponse("VALIDATION_ERROR", "Audio payload is required for AUDIO messages")
                            )
                        }
                    }
                    MessageType.IMAGE -> {
                        if (request.image == null || request.image.url.isBlank()) {
                            return@post call.respond(
                                HttpStatusCode.BadRequest,
                                errorResponse("VALIDATION_ERROR", "Image payload with 'url' is required for IMAGE messages")
                            )
                        }
                    }
                    MessageType.DOCUMENT -> {
                        if (request.document == null || request.document.url.isBlank()) {
                            return@post call.respond(
                                HttpStatusCode.BadRequest,
                                errorResponse("VALIDATION_ERROR", "Document payload with 'url' is required for DOCUMENT messages")
                            )
                        }
                    }
                    MessageType.VIDEO -> {
                        if (request.video == null || request.video.url.isBlank()) {
                            return@post call.respond(
                                HttpStatusCode.BadRequest,
                                errorResponse("VALIDATION_ERROR", "Video payload with 'url' is required for VIDEO messages")
                            )
                        }
                    }
                }

                val result = messageService.sendMessage(request, auth)

                result.fold(
                    onSuccess = { messageId ->
                        call.respond(
                            HttpStatusCode.OK,
                            SendMessageResponse(
                                success = true,
                                messageId = messageId
                            )
                        )
                    },
                    onFailure = { error ->
                        call.respond(
                            HttpStatusCode.InternalServerError,
                            SendMessageResponse(
                                success = false,
                                error = error.message
                            )
                        )
                    }
                )
            } catch (e: Exception) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    errorResponse("BAD_REQUEST", e.message ?: "Invalid request")
                )
            }
        }

        // GET /api/v1/messages — List messages with pagination and filters
        get {
            val auth = call.authenticate(config)
            if (auth == null) {
                return@get call.respondUnauthorized()
            }

            val page = (call.request.queryParameters["page"]?.toIntOrNull() ?: 1).coerceAtLeast(1)
            val limit = (call.request.queryParameters["limit"]?.toIntOrNull() ?: 50).coerceIn(1, 100)
            val status = call.request.queryParameters["status"]?.let {
                try { MessageStatus.valueOf(it.uppercase()) } catch (e: Exception) { null }
            }
            val type = call.request.queryParameters["type"]?.let {
                try { MessageType.valueOf(it.uppercase()) } catch (e: Exception) { null }
            }
            val recipient = call.request.queryParameters["recipient"]
            val search = call.request.queryParameters["search"]
            val dateFrom = call.request.queryParameters["dateFrom"]?.let {
                try { java.time.LocalDate.parse(it) } catch (e: Exception) { null }
            }
            val dateTo = call.request.queryParameters["dateTo"]?.let {
                try { java.time.LocalDate.parse(it) } catch (e: Exception) { null }
            }
            val source = call.request.queryParameters["source"]?.let {
                try { MessageSource.valueOf(it.uppercase()) } catch (e: Exception) { null }
            }
            val sortBy = call.request.queryParameters["sortBy"] ?: "createdAt"
            val sortOrder = call.request.queryParameters["sortOrder"] ?: "desc"

            val result = messageService.getMessages(
                page, limit, status, type, recipient, search,
                dateFrom, dateTo, source, sortBy, sortOrder
            )

            call.respond(HttpStatusCode.OK, result)
        }

        // GET /api/v1/messages/:id — Message detail
        get("/{id}") {
            val auth = call.authenticate(config)
            if (auth == null) {
                return@get call.respondUnauthorized()
            }

            val id = call.parameters["id"] ?: return@get call.respond(
                HttpStatusCode.BadRequest,
                errorResponse("VALIDATION_ERROR", "Message ID is required")
            )

            val message = messageService.getMessage(id)
            if (message == null) {
                return@get call.respond(
                    HttpStatusCode.NotFound,
                    errorResponse("NOT_FOUND", "Message not found")
                )
            }

            call.respond(HttpStatusCode.OK, message)
        }

        // POST /api/v1/messages/:id/resend — Resend a message
        post("/{id}/resend") {
            val auth = call.authenticate(config)
            if (auth == null) {
                return@post call.respondUnauthorized()
            }

            val id = call.parameters["id"] ?: return@post call.respond(
                HttpStatusCode.BadRequest,
                errorResponse("VALIDATION_ERROR", "Message ID is required")
            )

            val result = messageService.resendMessage(id, auth)

            result.fold(
                onSuccess = { messageId ->
                    call.respond(
                        HttpStatusCode.OK,
                        SendMessageResponse(success = true, messageId = messageId)
                    )
                },
                onFailure = { error ->
                    call.respond(
                        HttpStatusCode.InternalServerError,
                        errorResponse("SEND_FAILED", error.message ?: "Failed to resend message")
                    )
                }
            )
        }
    }
}

fun Route.contactRoutes() {
    val icloudClient by inject<ICloudContactsClient>()
    val config by inject<AppConfig>()

    route("/contacts") {
        post {
            val auth = call.authenticate(config)
            if (auth == null) {
                return@post call.respondUnauthorized()
            }

            try {
                val request = call.receive<CreateContactRequest>()

                if (request.userId.isBlank()) {
                    return@post call.respond(
                        HttpStatusCode.BadRequest,
                        CreateContactResponse(success = false, error = "userId is required")
                    )
                }

                if (request.phoneNumber.isBlank()) {
                    return@post call.respond(
                        HttpStatusCode.BadRequest,
                        CreateContactResponse(success = false, error = "phoneNumber is required")
                    )
                }

                val contactData = ContactData(
                    userId = request.userId,
                    phoneNumber = request.phoneNumber,
                    displayName = request.displayName,
                    email = request.email,
                    organization = request.organization,
                    title = request.title,
                    urls = request.urls?.map { LabeledUrlData(it.url, it.label) },
                    notes = request.notes
                )

                val result = icloudClient.createOrUpdateContact(contactData)

                result.fold(
                    onSuccess = { contactResult ->
                        call.respond(
                            if (contactResult.updated) HttpStatusCode.OK else HttpStatusCode.Created,
                            CreateContactResponse(
                                success = true,
                                contactId = contactResult.contactId,
                                updated = contactResult.updated
                            )
                        )
                    },
                    onFailure = { error ->
                        call.respond(
                            HttpStatusCode.InternalServerError,
                            CreateContactResponse(success = false, error = error.message)
                        )
                    }
                )
            } catch (e: Exception) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    CreateContactResponse(success = false, error = e.message ?: "Invalid request")
                )
            }
        }

        delete("/{contactId}") {
            val auth = call.authenticate(config)
            if (auth == null) {
                return@delete call.respondUnauthorized()
            }

            val contactId = call.parameters["contactId"]
            if (contactId.isNullOrBlank()) {
                return@delete call.respond(
                    HttpStatusCode.BadRequest,
                    CreateContactResponse(success = false, error = "contactId is required")
                )
            }

            val result = icloudClient.deleteContact(contactId)

            result.fold(
                onSuccess = {
                    call.respond(HttpStatusCode.OK, CreateContactResponse(success = true))
                },
                onFailure = { error ->
                    call.respond(
                        HttpStatusCode.InternalServerError,
                        CreateContactResponse(success = false, error = error.message)
                    )
                }
            )
        }
    }
}

/**
 * Internal routes for sidecar communication (no auth)
 */
fun Route.internalRoutes() {
    val messageService by inject<MessageService>()

    route("/internal") {
        // Delivery receipt webhook from Baileys sidecar
        post("/delivery-receipt") {
            try {
                val receipt = call.receive<DeliveryReceiptPayload>()

                if (receipt.messageId != null && receipt.status != null) {
                    messageService.updateDeliveryStatus(receipt.messageId, receipt.status)
                }

                call.respond(HttpStatusCode.OK, mapOf("received" to true))
            } catch (e: Exception) {
                call.respond(HttpStatusCode.OK, mapOf("received" to false))
            }
        }
    }
}

@Serializable
data class DeliveryReceiptPayload(
    val messageId: String? = null,
    val status: Int? = null,
    val remoteJid: String? = null
)
