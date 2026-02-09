package com.keepclose.api.dto

import kotlinx.serialization.Serializable

@Serializable
data class CreateApiKeyRequest(
    val label: String
)

@Serializable
data class CreateApiKeyResponse(
    val id: String,
    val label: String,
    val key: String // Plain text, shown only once
)

@Serializable
data class ApiKeyInfo(
    val id: String,
    val label: String,
    val lastFour: String,
    val createdAt: String,
    val lastUsedAt: String? = null
)
