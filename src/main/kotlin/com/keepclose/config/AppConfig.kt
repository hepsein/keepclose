package com.keepclose.config

data class AppConfig(
    val port: Int = System.getenv("PORT")?.toIntOrNull() ?: 8080,
    val baileysUrl: String = System.getenv("BAILEYS_URL") ?: "http://localhost:3001",
    val baileysAuthPath: String = System.getenv("BAILEYS_AUTH_PATH") ?: "./data/auth_info",
    val elevenLabsApiKey: String = System.getenv("ELEVENLABS_API_KEY") ?: "",
    val elevenLabsDefaultVoiceId: String = System.getenv("ELEVENLABS_DEFAULT_VOICE_ID") ?: "",
    val audioStoragePath: String = System.getenv("AUDIO_STORAGE_PATH") ?: "./data/audio",
    val mediaStoragePath: String = System.getenv("MEDIA_STORAGE_PATH") ?: "./data/media",

    // iCloud CardDAV configuration
    val icloudEmail: String = System.getenv("ICLOUD_EMAIL") ?: "",
    val icloudAppPassword: String = System.getenv("ICLOUD_APP_PASSWORD") ?: "",

    // Database
    val databasePath: String = System.getenv("DATABASE_PATH") ?: "./data/keepclose.db",

    // JWT
    val jwtSecret: String = System.getenv("JWT_SECRET") ?: "",
    val jwtIssuer: String = System.getenv("JWT_ISSUER") ?: "keepclose",
    val jwtExpirationMs: Long = System.getenv("JWT_EXPIRATION_HOURS")?.toLongOrNull()?.let { it * 3600000 } ?: 86400000, // 24h default

    // Admin seed (optional, used on first startup)
    val adminEmail: String = System.getenv("ADMIN_EMAIL") ?: "",
    val adminPassword: String = System.getenv("ADMIN_PASSWORD") ?: "",

    // CORS
    val corsOrigin: String = System.getenv("CORS_ORIGIN") ?: "*",

    // Legacy API key (for migration)
    val legacyApiKey: String = System.getenv("API_KEY") ?: ""
) {
    fun isICloudConfigured(): Boolean = icloudEmail.isNotBlank() && icloudAppPassword.isNotBlank()
    fun isElevenLabsConfigured(): Boolean = elevenLabsApiKey.isNotBlank()
    fun isAdminSeedConfigured(): Boolean = adminEmail.isNotBlank() && adminPassword.isNotBlank()
}
