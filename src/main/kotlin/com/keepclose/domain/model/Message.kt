package com.keepclose.domain.model

data class Message(
    val to: String,
    val type: MessageType,
    val content: MessageContent
)

sealed class MessageContent {
    data class Text(val text: String) : MessageContent()
    data class Audio(val audioPath: String) : MessageContent()
    data class Image(val filePath: String, val caption: String? = null) : MessageContent()
    data class Document(val filePath: String, val filename: String, val caption: String? = null) : MessageContent()
    data class Video(val filePath: String, val caption: String? = null) : MessageContent()
}

data class AudioRequest(
    val source: AudioSource,
    val preRecordedId: String? = null,
    val ttsText: String? = null,
    val voiceId: String? = null
)
