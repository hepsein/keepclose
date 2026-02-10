package com.keepclose.infrastructure.database

import com.keepclose.config.AppConfig
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory
import java.io.File
import java.sql.DriverManager

object DatabaseFactory {
    private val logger = LoggerFactory.getLogger(DatabaseFactory::class.java)

    fun init(config: AppConfig) {
        val dbPath = config.databasePath
        logger.info("Initializing SQLite database at: $dbPath")

        // Ensure parent directory exists
        val dbFile = File(dbPath)
        val parentDir = dbFile.parentFile
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs()
            logger.info("Created database directory: ${parentDir.absolutePath}")
        }

        val jdbcUrl = "jdbc:sqlite:$dbPath"

        // Set WAL mode outside of Exposed transaction (SQLite requires this outside a transaction)
        DriverManager.getConnection(jdbcUrl).use { conn ->
            conn.createStatement().use { stmt ->
                stmt.execute("PRAGMA journal_mode=WAL;")
                stmt.execute("PRAGMA foreign_keys=ON;")
            }
        }
        logger.info("SQLite PRAGMAs configured (WAL mode, foreign keys)")

        Database.connect(
            url = jdbcUrl,
            driver = "org.sqlite.JDBC"
        )

        transaction {
            SchemaUtils.create(
                AdminUsers,
                ApiKeys,
                Messages
            )

            logger.info("Database schema initialized successfully")
        }
    }
}
