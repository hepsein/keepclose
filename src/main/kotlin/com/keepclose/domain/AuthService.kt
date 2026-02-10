package com.keepclose.domain

import at.favre.lib.crypto.bcrypt.BCrypt
import com.keepclose.config.AppConfig
import com.keepclose.config.generateToken
import com.keepclose.infrastructure.database.AdminUsers
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory
import java.time.LocalDateTime
import java.util.*

data class LoginResult(
    val token: String,
    val userId: String,
    val email: String
)

class AuthService(private val config: AppConfig) {
    private val logger = LoggerFactory.getLogger(AuthService::class.java)

    /**
     * Login with email and password
     */
    fun login(email: String, password: String): LoginResult? {
        val user = transaction {
            AdminUsers.selectAll().where { AdminUsers.email eq email }.firstOrNull()
        } ?: run {
            logger.warn("Login attempt for non-existent email: $email")
            return null
        }

        val passwordHash = user[AdminUsers.passwordHash]
        val verifyResult = BCrypt.verifyer().verify(password.toCharArray(), passwordHash.toCharArray())

        if (!verifyResult.verified) {
            logger.warn("Invalid password for email: $email")
            return null
        }

        val userId = user[AdminUsers.id]
        val tokenVersion = user[AdminUsers.tokenVersion]

        val token = generateToken(userId, email, tokenVersion, config)

        logger.info("Successful login for: $email")
        return LoginResult(
            token = token,
            userId = userId.toString(),
            email = email
        )
    }

    /**
     * Logout: increment token version to invalidate all tokens
     */
    fun logout(userId: String) {
        transaction {
            val uuid = UUID.fromString(userId)
            val currentVersion = AdminUsers.selectAll()
                .where { AdminUsers.id eq uuid }
                .firstOrNull()
                ?.get(AdminUsers.tokenVersion) ?: return@transaction

            AdminUsers.update({ AdminUsers.id eq uuid }) {
                it[tokenVersion] = currentVersion + 1
            }
        }
        logger.info("User logged out: $userId")
    }

    /**
     * Seed admin account on first startup if configured
     */
    fun seedAdminIfNeeded() {
        if (!config.isAdminSeedConfigured()) {
            val count = transaction { AdminUsers.selectAll().count() }
            if (count == 0L) {
                logger.warn("No admin account exists and ADMIN_EMAIL/ADMIN_PASSWORD not configured. Set them to create an admin account.")
            }
            return
        }

        val exists = transaction {
            AdminUsers.selectAll().count() > 0
        }

        if (exists) {
            logger.debug("Admin account already exists, skipping seed")
            return
        }

        val passwordHash = BCrypt.withDefaults().hashToString(12, config.adminPassword.toCharArray())

        transaction {
            AdminUsers.insert {
                it[email] = config.adminEmail
                it[AdminUsers.passwordHash] = passwordHash
                it[tokenVersion] = 0
                it[createdAt] = LocalDateTime.now()
            }
        }

        logger.info("Admin account created: ${config.adminEmail}")
    }
}
