package com.keepclose.infrastructure.database

import com.keepclose.config.AppConfig
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory

object DatabaseFactory {
    private val logger = LoggerFactory.getLogger(DatabaseFactory::class.java)

    fun init(config: AppConfig) {
        val dbPath = config.databasePath
        logger.info("Initializing SQLite database at: $dbPath")

        Database.connect(
            url = "jdbc:sqlite:$dbPath",
            driver = "org.sqlite.JDBC"
        )

        transaction {
            // Enable WAL mode for better concurrent read/write performance
            exec("PRAGMA journal_mode=WAL;")
            exec("PRAGMA foreign_keys=ON;")

            SchemaUtils.create(
                AdminUsers,
                ApiKeys,
                Messages
            )

            logger.info("Database schema initialized successfully")
        }
    }
}
