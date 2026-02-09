package com.keepclose.api.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class ErrorResponse(
    val error: ErrorDetail
)

@Serializable
data class ErrorDetail(
    val code: String,
    val message: String,
    val details: JsonObject? = null
)

fun errorResponse(code: String, message: String, details: JsonObject? = null): ErrorResponse {
    return ErrorResponse(error = ErrorDetail(code = code, message = message, details = details))
}
