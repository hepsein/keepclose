package com.keepclose.api.dto

import kotlinx.serialization.Serializable

@Serializable
data class IntegrationsStatus(
    val elevenlabs: ElevenLabsStatus,
    val icloud: ICloudStatus
)

@Serializable
data class ElevenLabsStatus(
    val connected: Boolean,
    val voice: VoiceInfo? = null,
    val remainingCharacters: Int? = null,
    val characterLimit: Int? = null
)

@Serializable
data class VoiceInfo(
    val id: String,
    val name: String
)

@Serializable
data class ICloudStatus(
    val connected: Boolean,
    val contactCount: Int? = null
)
