package com.telegramtv.serverless.streaming

/**
 * Reads aligned byte ranges from a Telegram file.
 *
 * This is the streaming facing view of the embedded Telegram session. Keeping
 * it separate lets [TelegramDataSource] and [TelegramChunkCache] be unit tested
 * with a fake reader, without TDLib or a network.
 */
interface TelegramChunkReader {

    /**
     * Read up to [length] bytes starting at [offset] of the Telegram file
     * [telegramFileId]. [offset] is always a multiple of [CHUNK_ALIGNMENT].
     *
     * Returns fewer bytes than requested only at the end of the file. Throws
     * [TelegramSessionException] subtypes from the auth package for FloodWait,
     * stale file references and authorization failures.
     */
    suspend fun readChunk(telegramFileId: String, offset: Long, length: Int): ByteArray

    companion object {
        /** TDLib requires file offsets to be multiples of 4096 bytes. */
        const val CHUNK_ALIGNMENT: Long = 4096L

        /** Default chunk size requested per round trip. */
        const val CHUNK_SIZE: Int = 1024 * 1024
    }
}

/**
 * Resolves a local library id to the Telegram file it streams from.
 */
interface TelegramMediaLocator {
    suspend fun locate(localFileId: Long): TelegramMediaLocation?
}

/**
 * Everything the data source needs to stream one Telegram file.
 */
data class TelegramMediaLocation(
    val localFileId: Long,
    val chatId: Long,
    val messageId: Long,
    val telegramFileId: String,
    val sizeBytes: Long
) {
    val isPlayable: Boolean
        get() = telegramFileId.isNotBlank() && sizeBytes > 0L
}
