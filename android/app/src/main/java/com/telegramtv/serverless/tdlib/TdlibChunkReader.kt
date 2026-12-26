package com.telegramtv.serverless.tdlib

import com.telegramtv.serverless.auth.TelegramSession
import com.telegramtv.serverless.streaming.TelegramChunkReader
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adapts [TelegramSession] to the streaming package's [TelegramChunkReader].
 *
 * [TelegramDataSource] calls this from ExoPlayer's loader thread inside a
 * blocking bridge, so plain delegation to the suspending session is enough.
 */
@Singleton
class TdlibChunkReader @Inject constructor(
    private val session: TelegramSession
) : TelegramChunkReader {

    override suspend fun readChunk(telegramFileId: String, offset: Long, length: Int): ByteArray {
        return session.readFileRange(telegramFileId, offset, length)
    }
}
