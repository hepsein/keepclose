package com.keepclose.domain

import com.keepclose.api.dto.ApiKeyInfo
import com.keepclose.api.dto.CreateApiKeyResponse
import com.keepclose.config.generateApiKey
import com.keepclose.config.hashApiKey
import com.keepclose.infrastructure.database.ApiKeys
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory
import java.time.LocalDateTime
import java.util.*

class ApiKeyService {
    private val logger = LoggerFactory.getLogger(ApiKeyService::class.java)

    /**
     * Create a new API key. Returns the plain-text key only once.
     */
    fun createApiKey(label: String): CreateApiKeyResponse {
        val plainKey = generateApiKey()
        val keyHash = hashApiKey(plainKey)
        val lastFour = plainKey.takeLast(4)

        val id = transaction {
            ApiKeys.insert {
                it[ApiKeys.label] = label
                it[ApiKeys.keyHash] = keyHash
                it[ApiKeys.keyLastFour] = lastFour
                it[createdAt] = LocalDateTime.now()
            } get ApiKeys.id
        }

        logger.info("API key created: label=$label, id=$id")

        return CreateApiKeyResponse(
            id = id.toString(),
            label = label,
            key = plainKey
        )
    }

    /**
     * List all API keys (without the actual key values)
     */
    fun listApiKeys(): List<ApiKeyInfo> {
        return transaction {
            ApiKeys.selectAll()
                .orderBy(ApiKeys.createdAt)
                .map { row ->
                    ApiKeyInfo(
                        id = row[ApiKeys.id].toString(),
                        label = row[ApiKeys.label],
                        lastFour = row[ApiKeys.keyLastFour],
                        createdAt = row[ApiKeys.createdAt].toString(),
                        lastUsedAt = row[ApiKeys.lastUsedAt]?.toString()
                    )
                }
        }
    }

    /**
     * Revoke (delete) an API key
     */
    fun deleteApiKey(id: String): Boolean {
        val uuid = try {
            UUID.fromString(id)
        } catch (e: IllegalArgumentException) {
            return false
        }

        val deleted = transaction {
            ApiKeys.deleteWhere { ApiKeys.id eq uuid }
        }

        if (deleted > 0) {
            logger.info("API key revoked: $id")
        }

        return deleted > 0
    }

    /**
     * Seed a legacy API key from env var if no keys exist
     */
    fun seedLegacyKeyIfNeeded(legacyKey: String) {
        if (legacyKey.isBlank()) return

        val count = transaction { ApiKeys.selectAll().count() }
        if (count > 0) return

        val keyHash = hashApiKey(legacyKey)
        val lastFour = legacyKey.takeLast(4)

        transaction {
            ApiKeys.insert {
                it[label] = "Legacy API Key (migrated)"
                it[ApiKeys.keyHash] = keyHash
                it[keyLastFour] = lastFour
                it[createdAt] = LocalDateTime.now()
            }
        }

        logger.info("Legacy API key migrated to database")
    }
}
