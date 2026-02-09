package com.keepclose.config

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.keepclose.api.dto.errorResponse
import com.keepclose.infrastructure.database.AdminUsers
import com.keepclose.infrastructure.database.ApiKeys
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDateTime
import java.util.*

private val logger = LoggerFactory.getLogger("com.keepclose.config.Auth")

@Serializable
data class AuthContext(
    val userId: String? = null,
    val email: String? = null,
    val apiKeyId: String? = null,
    val apiKeyLabel: String? = null,
    val authType: String // "SESSION" or "API_KEY"
)

val AuthContextKey = io.ktor.util.AttributeKey<AuthContext>("AuthContext")

/**
 * Generate a JWT token for a user
 */
fun generateToken(userId: UUID, email: String, tokenVersion: Int, config: AppConfig): String {
    val secret = getJwtSecret(config)
    return JWT.create()
        .withIssuer(config.jwtIssuer)
        .withClaim("userId", userId.toString())
        .withClaim("email", email)
        .withClaim("tokenVersion", tokenVersion)
        .withExpiresAt(Date(System.currentTimeMillis() + config.jwtExpirationMs))
        .sign(Algorithm.HMAC256(secret))
}

/**
 * Validate a JWT token and return auth context
 */
fun validateJwtToken(token: String, config: AppConfig): AuthContext? {
    return try {
        val secret = getJwtSecret(config)
        val verifier = JWT.require(Algorithm.HMAC256(secret))
            .withIssuer(config.jwtIssuer)
            .build()

        val decoded = verifier.verify(token)
        val userId = decoded.getClaim("userId")?.asString() ?: return null
        val email = decoded.getClaim("email")?.asString() ?: return null
        val tokenVersion = decoded.getClaim("tokenVersion")?.asInt() ?: return null

        // Verify tokenVersion against DB
        val user = transaction {
            AdminUsers.select(AdminUsers.id eq UUID.fromString(userId))
                .firstOrNull()
        }

        if (user == null || user[AdminUsers.tokenVersion] != tokenVersion) {
            logger.debug("Token version mismatch or user not found for userId=$userId")
            return null
        }

        AuthContext(
            userId = userId,
            email = email,
            authType = "SESSION"
        )
    } catch (e: Exception) {
        logger.debug("JWT validation failed: ${e.message}")
        null
    }
}

/**
 * Validate an API key and return auth context
 */
fun validateApiKeyFromHeader(apiKey: String): AuthContext? {
    val keyHash = hashApiKey(apiKey)

    return transaction {
        val row = ApiKeys.select(ApiKeys.keyHash eq keyHash).firstOrNull()
            ?: return@transaction null

        // Update last_used_at
        ApiKeys.update({ ApiKeys.keyHash eq keyHash }) {
            it[lastUsedAt] = LocalDateTime.now()
        }

        AuthContext(
            apiKeyId = row[ApiKeys.id].toString(),
            apiKeyLabel = row[ApiKeys.label],
            authType = "API_KEY"
        )
    }
}

/**
 * Authenticate a request (supports both JWT and API key)
 */
suspend fun ApplicationCall.authenticate(config: AppConfig, requireSession: Boolean = false): AuthContext? {
    // 1. Try JWT from Authorization header
    val authHeader = request.headers["Authorization"]
    if (authHeader != null && authHeader.startsWith("Bearer ", ignoreCase = true)) {
        val token = authHeader.removePrefix("Bearer ").removePrefix("bearer ").trim()
        val context = validateJwtToken(token, config)
        if (context != null) {
            attributes.put(AuthContextKey, context)
            return context
        }
    }

    // 2. Try API key (unless session is required)
    if (!requireSession) {
        val apiKey = request.headers["X-API-Key"]
        if (apiKey != null) {
            val context = validateApiKeyFromHeader(apiKey)
            if (context != null) {
                attributes.put(AuthContextKey, context)
                return context
            }
        }
    }

    return null
}

/**
 * Respond with 401 Unauthorized
 */
suspend fun ApplicationCall.respondUnauthorized(message: String = "Authentication required") {
    respond(HttpStatusCode.Unauthorized, errorResponse("UNAUTHORIZED", message))
}

/**
 * Hash an API key using SHA-256
 */
fun hashApiKey(key: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val hashBytes = digest.digest(key.toByteArray())
    return hashBytes.joinToString("") { "%02x".format(it) }
}

/**
 * Generate a random API key
 */
fun generateApiKey(): String {
    val random = SecureRandom()
    val bytes = ByteArray(32)
    random.nextBytes(bytes)
    return "kc_" + bytes.joinToString("") { "%02x".format(it) }
}

/**
 * Get JWT secret, generating a random one if not configured
 */
private var cachedJwtSecret: String? = null

fun getJwtSecret(config: AppConfig): String {
    if (cachedJwtSecret != null) return cachedJwtSecret!!

    cachedJwtSecret = if (config.jwtSecret.isNotBlank()) {
        config.jwtSecret
    } else {
        val generated = UUID.randomUUID().toString() + UUID.randomUUID().toString()
        logger.warn("JWT_SECRET not configured! Using generated secret. Sessions will NOT persist across restarts.")
        generated
    }
    return cachedJwtSecret!!
}
