package com.keepclose.api.dto

import kotlinx.serialization.Serializable

@Serializable
data class WhatsAppStatus(
    val status: String, // "connected", "disconnected", "waiting_for_qr"
    val phoneNumber: String? = null,
    val profileName: String? = null,
    val profilePicture: String? = null
)

@Serializable
data class QrEvent(
    val type: String, // "qr", "connected", "disconnected"
    val qr: String? = null,
    val status: WhatsAppStatus? = null
)
