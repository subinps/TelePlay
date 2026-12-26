package com.telegramtv.serverless.streaming

import android.net.Uri

/**
 * URI scheme and helpers for serverless playback items.
 *
 * A serverless media item is addressed by its local library id:
 * `telegram://file/42`. The id is resolved to a Telegram file through
 * [TelegramMediaLocator] when the data source opens the item.
 */
object TelegramUris {
    const val SCHEME = "telegram"
    const val HOST_FILE = "file"
    private const val PREFIX = "$SCHEME://$HOST_FILE/"

    /** Build the playback URI for a local library id. */
    fun forFile(localFileId: Long): Uri = Uri.parse(uriString(localFileId))

    /** Build the string form for a local library id. */
    fun uriString(localFileId: Long): String {
        require(localFileId > 0L) { "localFileId must be positive" }
        return "$PREFIX$localFileId"
    }

    /** True when [uri] is a `telegram://file/<id>` playback URI. */
    fun matches(uri: Uri): Boolean = parseLocalFileId(uri) != null

    /**
     * Extract the local library id from a URI, or null when [uri] is not a
     * serverless file URI or the id is not a positive long.
     */
    fun parseLocalFileId(uri: Uri): Long? = parseLocalFileIdString(uri.toString())

    /**
     * Pure string variant of [parseLocalFileId], kept free of Android types so
     * it can be unit tested on the JVM.
     *
     * Accepts only `telegram://file/<digits>` with an optional trailing slash
     * or query, for example `telegram://file/42?foo=bar`.
     */
    fun parseLocalFileIdString(uri: String): Long? {
        val prefix = PREFIX
        if (!uri.startsWith(prefix, ignoreCase = true)) return null
        val rest = uri.substring(prefix.length)
        val end = rest.indexOfFirst { c -> !c.isDigit() }
        val digits = if (end == -1) rest else rest.substring(0, end)
        if (digits.isEmpty()) return null
        if (end != -1) {
            val next = rest[end]
            if (next != '/' && next != '?' && next != '#') return null
        }
        return digits.toLongOrNull()?.takeIf { it > 0L }
    }
}
