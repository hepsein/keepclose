package com.keepclose.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class MessageType {
    TEXT, AUDIO, IMAGE, DOCUMENT, VIDEO
}

@Serializable
enum class AudioSource {
    PRE_RECORDED, TTS
}

@Serializable
enum class MessageStatus {
    QUEUED, SENT, DELIVERED, READ, FAILED
}

@Serializable
enum class MessageSource {
    API, BROADCAST, SCHEDULED
}
