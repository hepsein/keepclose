package com.keepclose.infrastructure.storage

import com.keepclose.config.AppConfig
import org.slf4j.LoggerFactory
import java.io.File
import java.net.URL
import java.time.LocalDate
import java.util.*

class MediaStorage(private val config: AppConfig) {
    private val logger = LoggerFactory.getLogger(MediaStorage::class.java)
    private val mediaBasePath = config.mediaStoragePath
    private val tempPath = "$mediaBasePath/temp"

    init {
        File(mediaBasePath).mkdirs()
        File(tempPath).mkdirs()
        File("$mediaBasePath/archive").mkdirs()
        logger.info("MediaStorage initialized: basePath=$mediaBasePath")
    }

    /**
     * Download a media file from a URL to a temp location
     * @return Pair of (temp file path, detected mimetype)
     */
    fun downloadMedia(url: String): Result<Pair<String, String>> {
        return try {
            val connection = URL(url).openConnection()
            connection.connectTimeout = 30000
            connection.readTimeout = 60000

            val contentType = connection.contentType ?: guessMimeType(url)
            val extension = mimeToExtension(contentType)
            val tempFileName = "${UUID.randomUUID()}.$extension"
            val tempFile = File("$tempPath/$tempFileName")

            connection.getInputStream().use { input ->
                tempFile.outputStream().use { output ->
                    val copied = input.copyTo(output)
                    logger.debug("Downloaded media: $url -> ${tempFile.absolutePath} ($copied bytes)")
                }
            }

            // Check file size limits
            val fileSize = tempFile.length()
            val maxSize = if (contentType.startsWith("application/") || contentType.contains("document")) {
                100 * 1024 * 1024L // 100MB for documents
            } else {
                16 * 1024 * 1024L // 16MB for images/videos/audio
            }

            if (fileSize > maxSize) {
                tempFile.delete()
                return Result.failure(IllegalArgumentException("File too large: ${fileSize / 1024 / 1024}MB (max: ${maxSize / 1024 / 1024}MB)"))
            }

            Result.success(Pair(tempFile.absolutePath, contentType))
        } catch (e: Exception) {
            logger.error("Failed to download media from $url", e)
            Result.failure(e)
        }
    }

    /**
     * Archive a media file from temp to permanent storage
     * @return The archive path
     */
    fun archiveMedia(tempPath: String, originalUrl: String): String {
        val tempFile = File(tempPath)
        if (!tempFile.exists()) return tempPath

        val date = LocalDate.now().toString()
        val archiveDir = "$mediaBasePath/archive/$date"
        File(archiveDir).mkdirs()

        val archiveFile = File("$archiveDir/${tempFile.name}")
        tempFile.copyTo(archiveFile, overwrite = true)
        tempFile.delete()

        logger.debug("Archived media: ${archiveFile.absolutePath}")
        return archiveFile.absolutePath
    }

    /**
     * Clean up temp files older than 1 hour
     */
    fun cleanupTemp(olderThanMs: Long = 3600000) {
        val tempDir = File(tempPath)
        if (!tempDir.exists()) return

        val now = System.currentTimeMillis()
        var count = 0

        tempDir.listFiles()?.forEach { file ->
            if (file.isFile && (now - file.lastModified()) > olderThanMs) {
                if (file.delete()) count++
            }
        }

        if (count > 0) {
            logger.info("Cleaned up $count temporary media files")
        }
    }

    private fun guessMimeType(url: String): String {
        val path = url.lowercase().split("?").first()
        return when {
            path.endsWith(".jpg") || path.endsWith(".jpeg") -> "image/jpeg"
            path.endsWith(".png") -> "image/png"
            path.endsWith(".gif") -> "image/gif"
            path.endsWith(".webp") -> "image/webp"
            path.endsWith(".mp4") -> "video/mp4"
            path.endsWith(".avi") -> "video/avi"
            path.endsWith(".mov") -> "video/quicktime"
            path.endsWith(".pdf") -> "application/pdf"
            path.endsWith(".doc") -> "application/msword"
            path.endsWith(".docx") -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            path.endsWith(".xls") -> "application/vnd.ms-excel"
            path.endsWith(".xlsx") -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            path.endsWith(".ogg") -> "audio/ogg"
            path.endsWith(".mp3") -> "audio/mpeg"
            else -> "application/octet-stream"
        }
    }

    private fun mimeToExtension(mimeType: String): String {
        return when {
            mimeType.contains("jpeg") -> "jpg"
            mimeType.contains("png") -> "png"
            mimeType.contains("gif") -> "gif"
            mimeType.contains("webp") -> "webp"
            mimeType.contains("mp4") -> "mp4"
            mimeType.contains("quicktime") -> "mov"
            mimeType.contains("avi") -> "avi"
            mimeType.contains("pdf") -> "pdf"
            mimeType.contains("msword") || mimeType.contains("wordprocessing") -> "doc"
            mimeType.contains("spreadsheet") || mimeType.contains("excel") -> "xls"
            mimeType.contains("ogg") -> "ogg"
            mimeType.contains("mpeg") -> "mp3"
            else -> "bin"
        }
    }
}
