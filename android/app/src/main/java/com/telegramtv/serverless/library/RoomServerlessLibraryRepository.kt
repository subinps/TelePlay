package com.telegramtv.serverless.library

import com.telegramtv.serverless.auth.TelegramSession
import com.telegramtv.serverless.auth.TelegramSessionException
import com.telegramtv.serverless.auth.TelegramStoredFile
import com.telegramtv.serverless.auth.userFacingMessage
import com.telegramtv.serverless.library.db.ServerlessFileEntity
import com.telegramtv.serverless.library.db.ServerlessFolderEntity
import com.telegramtv.serverless.library.db.SyncStateEntity
import com.telegramtv.serverless.library.db.TelePlayServerlessDatabase
import com.telegramtv.serverless.library.db.WatchProgressEntity
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room backed [ServerlessLibraryRepository].
 *
 * The local database is a rebuildable cache of what lives in the Telegram
 * storage chat; [syncFromTelegram] and [uploadFile] are the only methods that
 * talk to Telegram and go through [TelegramSession].
 */
@Singleton
class RoomServerlessLibraryRepository @Inject constructor(
    private val database: TelePlayServerlessDatabase,
    private val session: TelegramSession
) : ServerlessLibraryRepository {

    private val fileDao = database.serverlessFileDao()
    private val folderDao = database.serverlessFolderDao()
    private val progressDao = database.watchProgressDao()
    private val syncStateDao = database.syncStateDao()

    override suspend fun listFiles(folderId: Long?): List<ServerlessFile> {
        return fileDao.listInFolder(folderId).map { it.toDomain() }
    }

    override suspend fun listFolders(parentId: Long?): List<ServerlessFolder> {
        return folderDao.listByParent(parentId).map { it.toDomain() }
    }

    override suspend fun getFile(localId: Long): ServerlessFile? {
        return fileDao.getById(localId)?.toDomain()
    }

    override suspend fun searchFiles(query: String, limit: Int): List<ServerlessFile> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return fileDao.search(trimmed, limit.coerceIn(1, 200)).map { it.toDomain() }
    }

    override suspend fun continueWatching(limit: Int): List<ServerlessFile> {
        return fileDao.continueWatching(limit.coerceIn(1, 100)).map { it.toDomain() }
    }

    override suspend fun recentlyAdded(limit: Int): List<ServerlessFile> {
        return fileDao.recentlyAdded(limit.coerceIn(1, 100)).map { it.toDomain() }
    }

    override suspend fun getProgress(localId: Long): LocalWatchProgress? {
        return progressDao.get(localId)?.toDomain()
    }

    override suspend fun saveProgress(progress: LocalWatchProgress) {
        progressDao.upsert(
            WatchProgressEntity(
                fileId = progress.fileId,
                positionSeconds = progress.positionSeconds,
                durationSeconds = progress.durationSeconds,
                completed = progress.completed,
                updatedAtEpochSeconds = progress.updatedAtEpochSeconds
            )
        )
    }

    override suspend fun createFolder(name: String, parentId: Long?): ServerlessFolder {
        val cleaned = name.trim()
        require(cleaned.isNotEmpty()) { "Folder name is required" }
        val now = nowSeconds()
        if (parentId != null && folderDao.getById(parentId) == null) {
            throw IllegalArgumentException("Parent folder $parentId does not exist")
        }
        val existing = folderDao.listByParent(parentId).firstOrNull { it.name.equals(cleaned, ignoreCase = true) }
        if (existing != null) return existing.toDomain()
        val id = folderDao.insert(
            ServerlessFolderEntity(name = cleaned, parentId = parentId, addedAtEpochSeconds = now)
        )
        return ServerlessFolder(id = id, name = cleaned, parentId = parentId, addedAtEpochSeconds = now)
    }

    override suspend fun moveFile(localId: Long, folderId: Long?, newName: String?): ServerlessFile? {
        val existing = fileDao.getById(localId) ?: return null
        if (folderId != null && folderDao.getById(folderId) == null) {
            throw IllegalArgumentException("Target folder $folderId does not exist")
        }
        val cleaned = newName?.trim()?.takeIf { it.isNotEmpty() }
        if (cleaned != null && cleaned.any { it == '/' || it == '\\' }) {
            throw IllegalArgumentException("File name cannot contain path separators")
        }
        val updated = existing.copy(
            folderId = folderId,
            fileName = cleaned ?: existing.fileName,
            updatedAtEpochSeconds = nowSeconds()
        )
        fileDao.update(updated)
        return updated.toDomain()
    }

    override suspend fun forgetFile(localId: Long) {
        fileDao.delete(localId)
    }

    override suspend fun wipeLocalLibrary() {
        progressDao.clearAll()
        fileDao.clearAll()
        folderDao.clearAll()
        syncStateDao.clearAll()
    }

    /**
     * Walk [chatId] history newest first and reconcile every file message into
     * Room. Duplicate rows for the same `(chatId, messageId)` are updated in
     * place so local ids (and therefore playback URIs and progress) survive.
     *
     * If a stored file id changed and no other row still references the old
     * value, the old number is rewritten to the new file id too, because
     * progress rows key on the local id, not the Telegram file id.
     */
    override suspend fun syncFromTelegram(
        chatId: Long,
        fromMessageId: Long,
        pageSize: Int
    ): Result<LibrarySyncResult> {
        return try {
            val size = pageSize.coerceIn(1, MAX_SYNC_PAGE_SIZE)
            val cursor = if (fromMessageId > 0L) {
                fromMessageId
            } else {
                0L
            }
            var scanned = 0
            var added = 0
            var updated = 0
            var skipped = 0
            var lastScanned: Long? = null
            var nextFrom = cursor
            var pages = 0

            while (pages < MAX_SYNC_PAGES) {
                val page = session.fetchHistory(chatId, nextFrom, size)
                if (page.isEmpty()) break
                scanned += page.size
                for (stored in page) {
                    val outcome = upsertFromTelegram(stored)
                    if (outcome == UpsertOutcome.ADDED) added++
                    if (outcome == UpsertOutcome.UPDATED) updated++
                    if (lastScanned == null || stored.messageId < lastScanned) lastScanned = stored.messageId
                }
                if (page.size < size) break
                val oldest = page.minOf { it.messageId }
                if (nextFrom != 0L && oldest >= nextFrom) break
                nextFrom = oldest
                pages++
            }

            val finalLast = lastScanned ?: cursor.takeIf { it > 0L }
            finalLast?.let { saveLastScanned(chatId, it) }
            Result.success(
                LibrarySyncResult(
                    chatId = chatId,
                    scannedMessages = scanned,
                    addedFiles = added,
                    updatedFiles = updated,
                    skippedMessages = skipped,
                    lastScannedMessageId = finalLast
                )
            )
        } catch (error: TelegramSessionException) {
            Result.failure(Exception(error.userFacingMessage(), error))
        } catch (error: Throwable) {
            Result.failure(Exception(error.message ?: "Library sync failed", error))
        }
    }

    private enum class UpsertOutcome { ADDED, UPDATED, UNCHANGED }

    private suspend fun upsertFromTelegram(stored: TelegramStoredFile): UpsertOutcome {
        val existing = fileDao.getByMessage(stored.chatId, stored.messageId)
        val now = nowSeconds()
        if (existing == null) {
            val entity = ServerlessFileEntity(
                chatId = stored.chatId,
                messageId = stored.messageId,
                telegramFileId = stored.fileId,
                sizeBytes = stored.sizeBytes,
                fileName = stored.fileName,
                mimeType = stored.mimeType,
                durationSeconds = stored.durationSeconds,
                width = stored.width,
                height = stored.height,
                thumbnailFileId = stored.thumbnailFileId,
                caption = stored.caption,
                folderId = null,
                addedAtEpochSeconds = stored.dateEpochSeconds.takeIf { it > 0L } ?: now,
                updatedAtEpochSeconds = now
            )
            val id = fileDao.insert(entity)
            // Keep folder placement stable when the message carries a folder hint.
            val folderHint = FolderCaptionMetadata.parseFolderPath(stored.caption)
            if (folderHint != null) {
                val folder = findOrCreateFolderPath(folderHint)
                if (folder != null && id > 0L) {
                    fileDao.setFolderAndName(id, folder.id, entity.fileName, now)
                }
            }
            return UpsertOutcome.ADDED
        }

        val merged = existing.copy(
            telegramFileId = stored.fileId.takeIf { it.isNotBlank() } ?: existing.telegramFileId,
            sizeBytes = stored.sizeBytes.takeIf { it > 0L } ?: existing.sizeBytes,
            fileName = stored.fileName.takeIf { it.isNotBlank() } ?: existing.fileName,
            mimeType = stored.mimeType ?: existing.mimeType,
            durationSeconds = stored.durationSeconds ?: existing.durationSeconds,
            width = stored.width ?: existing.width,
            height = stored.height ?: existing.height,
            thumbnailFileId = stored.thumbnailFileId ?: existing.thumbnailFileId,
            caption = stored.caption ?: existing.caption,
            updatedAtEpochSeconds = now
        )
        if (merged == existing) return UpsertOutcome.UNCHANGED
        fileDao.update(merged)
        return UpsertOutcome.UPDATED
    }

    private suspend fun findOrCreateFolderPath(segments: List<String>): ServerlessFolderEntity? {
        var parentId: Long? = null
        var current: ServerlessFolderEntity? = null
        for (segment in segments) {
            val siblings = folderDao.listByParent(parentId)
            val match = siblings.firstOrNull { it.name.equals(segment, ignoreCase = true) }
            current = if (match != null) {
                match
            } else {
                val now = nowSeconds()
                val id = folderDao.insert(
                    ServerlessFolderEntity(name = segment, parentId = parentId, addedAtEpochSeconds = now)
                )
                ServerlessFolderEntity(id = id, name = segment, parentId = parentId, addedAtEpochSeconds = now)
            }
            parentId = current.id
        }
        return current
    }

    override suspend fun uploadFile(
        chatId: Long,
        localFilePath: String,
        fileName: String,
        mimeType: String?,
        caption: String?
    ): UploadResult {
        val cleanedName = fileName.trim().ifEmpty { localFilePath.substringAfterLast('/') }
        if (cleanedName.isBlank()) return UploadResult.Failure("File name is required")
        return try {
            val stored = session.sendDocument(chatId, localFilePath, cleanedName, caption)
            val normalized = if (stored.mimeType.isNullOrBlank() && !mimeType.isNullOrBlank()) {
                stored.copy(mimeType = mimeType)
            } else {
                stored
            }
            val outcome = upsertFromTelegram(normalized)
            if (outcome == UpsertOutcome.ADDED) {
                // Nothing else to do; the row was created.
            }
            val row = fileDao.getByMessage(normalized.chatId, normalized.messageId)
                ?: return UploadResult.Failure("Uploaded file was not saved to the local library")
            UploadResult.Success(row.toDomain())
        } catch (error: TelegramSessionException) {
            UploadResult.Failure(error.userFacingMessage(), error)
        } catch (error: Throwable) {
            UploadResult.Failure(error.message ?: "Upload failed", error)
        }
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private fun ServerlessFileEntity.toDomain(): ServerlessFile {
        return ServerlessFile(
            id = id,
            ref = TelegramFileRef(
                chatId = chatId,
                messageId = messageId,
                telegramFileId = telegramFileId,
                sizeBytes = sizeBytes,
                fileName = fileName,
                mimeType = mimeType,
                durationSeconds = durationSeconds
            ),
            folderId = folderId,
            width = width,
            height = height,
            thumbnailFileId = thumbnailFileId,
            addedAtEpochSeconds = addedAtEpochSeconds,
            updatedAtEpochSeconds = updatedAtEpochSeconds
        )
    }

    private fun ServerlessFolderEntity.toDomain(): ServerlessFolder {
        return ServerlessFolder(
            id = id,
            name = name,
            parentId = parentId,
            addedAtEpochSeconds = addedAtEpochSeconds
        )
    }

    private fun WatchProgressEntity.toDomain(): LocalWatchProgress {
        return LocalWatchProgress(
            fileId = fileId,
            positionSeconds = positionSeconds,
            durationSeconds = durationSeconds,
            completed = completed,
            updatedAtEpochSeconds = updatedAtEpochSeconds
        )
    }

    private suspend fun saveLastScanned(chatId: Long, messageId: Long) {
        syncStateDao.put(SyncStateEntity(key = lastScannedKey(chatId), value = messageId.toString()))
    }

    suspend fun lastScannedMessageId(chatId: Long): Long? {
        return syncStateDao.get(lastScannedKey(chatId))?.toLongOrNull()
    }

    private fun lastScannedKey(chatId: Long): String = "last_scanned_$chatId"

    private fun nowSeconds(): Long = System.currentTimeMillis() / 1000L

    /** Stable storage chat key helper used by the app for Saved Messages. */
    fun savedMessagesChatId(telegramUserId: Long): Long {
        // TDLib exposes Saved Messages with the same id as the user's own id.
        return telegramUserId
    }

    companion object {
        const val FOLDER_HINT_PREFIX = FolderCaptionMetadata.PREFIX
        private const val MAX_SYNC_PAGE_SIZE = 100
        private const val MAX_SYNC_PAGES = 10

        /** UUID is only referenced to keep imports stable for future device ids. */
        @Suppress("unused")
        private fun newDeviceId(): String = UUID.randomUUID().toString()
    }
}
