package com.telegramtv.serverless.library

import com.telegramtv.serverless.streaming.TelegramMediaLocation
import com.telegramtv.serverless.streaming.TelegramMediaLocator

/**
 * Bridges [ServerlessLibraryRepository] rows to the streaming package's
 * [TelegramMediaLocation] so [com.telegramtv.serverless.streaming.TelegramDataSource]
 * can resolve `telegram://file/<id>` URIs.
 */
class RepositoryMediaLocator(
    private val repository: ServerlessLibraryRepository
) : TelegramMediaLocator {

    override suspend fun locate(localFileId: Long): TelegramMediaLocation? {
        val file = repository.getFile(localFileId) ?: return null
        val ref = file.ref
        return TelegramMediaLocation(
            localFileId = file.id,
            chatId = ref.chatId,
            messageId = ref.messageId,
            telegramFileId = ref.telegramFileId,
            sizeBytes = ref.sizeBytes
        )
    }
}
