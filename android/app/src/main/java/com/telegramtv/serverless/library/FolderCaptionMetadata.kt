package com.telegramtv.serverless.library

/**
 * Tiny metadata convention carried in Telegram message captions so a new
 * device can rebuild folder placement from the storage chat alone.
 *
 * A caption whose first line is `tp-folder:Movies/2024` places the message's
 * file in the folder path `Movies` then `2024`, creating folders as needed.
 * Any other caption is ignored. Kept free of Android types for unit tests.
 */
object FolderCaptionMetadata {
    const val PREFIX = "tp-folder:"

    /** Folder path segments from [caption], or null when it carries no hint. */
    fun parseFolderPath(caption: String?): List<String>? {
        if (caption == null) return null
        val firstLine = caption.lineSequence().firstOrNull()?.trim() ?: return null
        if (!firstLine.startsWith(PREFIX, ignoreCase = true)) return null
        val segments = firstLine.substring(PREFIX.length)
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return segments.takeIf { it.isNotEmpty() }
    }

    /** Build a caption line for [segments], for example `tp-folder:Movies/2024`. */
    fun encodeFolderPath(segments: List<String>): String? {
        val cleaned = segments.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return null
        return PREFIX + cleaned.joinToString("/")
    }
}
