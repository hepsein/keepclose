package com.keepclose.api.dto

import com.keepclose.domain.model.AudioSource
import com.keepclose.domain.model.MessageType
import kotlinx.serialization.Serializable

@Serializable
data class SendMessageRequest(
    val to: String,
    val type: MessageType,
    // Text message
    val text: TextPayload? = null,
    // Audio message (legacy field for backward compat)
    val audio: AudioPayload? = null,
    // Image message
    val image: ImagePayload? = null,
    // Document message
    val document: DocumentPayload? = null,
    // Video message
    val video: VideoPayload? = null
)

@Serializable
data class TextPayload(
    val body: String
)

@Serializable
data class AudioPayload(
    val source: AudioSource,
    val preRecordedId: String? = null,
    val tts: TtsPayload? = null
)

@Serializable
data class TtsPayload(
    val text: String,
    val voiceId: String? = null,
    val modelId: String? = null,
    val speed: Double? = null,
    val stability: Double? = null,
    val similarityBoost: Double? = null,
    val style: Double? = null,
    val speakerBoost: Boolean? = null
)

@Serializable
data class ImagePayload(
    val url: String,
    val caption: String? = null
)

@Serializable
data class DocumentPayload(
    val url: String,
    val filename: String? = null,
    val caption: String? = null
)

@Serializable
data class VideoPayload(
    val url: String,
    val caption: String? = null
)
