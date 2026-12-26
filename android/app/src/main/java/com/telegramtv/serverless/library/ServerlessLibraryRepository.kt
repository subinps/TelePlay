package com.telegramtv.serverless.library

/**
 * Identity of a media file inside the Telegram storage chat.
 *
 * The local database row keeps this alongside its own local id. [telegramFileId]
 * is what TDLib needs to download bytes; [chatId] and [messageId] are what the
 * app needs to re-resolve that file id when Telegram invalidates it.
 */
data class TelegramFileRef(
    val chatId: Long,
    val messageId: Long,
    val telegramFileId: String,
    val sizeBytes: Long,
    val fileName: String,
    val mimeType: String? = null,
    val durationSeconds: Int? = null
)

/**
 * A media item known to the serverless library.
 *
 * [id] is the local database primary key and the value used in
 * `telegram://file/<id>` streaming URIs. [folderId] is a local folder id or
 * null for the library root.
 */
data class ServerlessFile(
    val id: Long,
    val ref: TelegramFileRef,
    val folderId: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val thumbnailFileId: String? = null,
    val addedAtEpochSeconds: Long = 0L,
    val updatedAtEpochSeconds: Long = 0L
) {
    val isVideo: Boolean
        get() = ref.mimeType?.startsWith("video/") == true ||
            ref.fileName.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS

    val isAudio: Boolean
        get() = ref.mimeType?.startsWith("audio/") == true ||
            ref.fileName.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS

    val isPlayable: Boolean
        get() = isVideo || isAudio

    companion object {
        private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "m2ts", "3gp")
        private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav")
    }
}

/**
 * A folder in the local library tree. Folders are local metadata; they are not
 * Telegram folders.
 */
data class ServerlessFolder(
    val id: Long,
    val name: String,
    val parentId: Long? = null,
    val addedAtEpochSeconds: Long = 0L
)

/**
 * Watch progress stored on the device for a serverless file.
 */
data class LocalWatchProgress(
    val fileId: Long,
    val positionSeconds: Int,
    val durationSeconds: Int?,
    val completed: Boolean,
    val updatedAtEpochSeconds: Long
)

/**
 * Result of scanning history from the storage chat.
 */
data class LibrarySyncResult(
    val chatId: Long,
    val scannedMessages: Int,
    val addedFiles: Int,
    val updatedFiles: Int,
    val skippedMessages: Int,
    val lastScannedMessageId: Long?
)

/**
 * Result of uploading one file into Telegram.
 */
sealed class UploadResult {
    data class Success(val file: ServerlessFile) : UploadResult()
    data class Failure(val message: String, val cause: Throwable? = null) : UploadResult()
}

/**
 * Local library repository used by serverless mode.
 *
 * Implementations own the local database (Room or SQLDelight) and talk to
 * Telegram only through the session passed to sync and upload calls. Queries
 * return data sorted for the existing UI: recent first, continue watching by
 * progress update time, folders by name.
 */
interface ServerlessLibraryRepository {

    /** Files at the library root or inside [folderId], newest first. */
    suspend fun listFiles(folderId: Long? = null): List<ServerlessFile>

    /** All subfolders of [parentId], or root folders when null. */
    suspend fun listFolders(parentId: Long? = null): List<ServerlessFolder>

    /** A single file by local id. */
    suspend fun getFile(localId: Long): ServerlessFile?

    /** Case insensitive search over file names. */
    suspend fun searchFiles(query: String, limit: Int = 50): List<ServerlessFile>

    /** Files with progress below completion, most recently watched first. */
    suspend fun continueWatching(limit: Int = 20): List<ServerlessFile>

    /** Files added most recently, used by the home screen. */
    suspend fun recentlyAdded(limit: Int = 20): List<ServerlessFile>

    /** Read stored progress for a file, or null when never watched. */
    suspend fun getProgress(localId: Long): LocalWatchProgress?

    /** Create or replace progress for a file. */
    suspend fun saveProgress(progress: LocalWatchProgress)

    /** Create a folder and return it with its assigned local id. */
    suspend fun createFolder(name: String, parentId: Long?): ServerlessFolder

    /** Rename or move a file locally. */
    suspend fun moveFile(localId: Long, folderId: Long?, newName: String? = null): ServerlessFile?

    /** Delete the local row only; the Telegram message is left untouched. */
    suspend fun forgetFile(localId: Long)

    /**
     * Delete every local library row (files, folders, progress, sync state).
     * Called after Telegram logout so the next account starts clean; Telegram
     * messages themselves are untouched.
     */
    suspend fun wipeLocalLibrary() {}

    /**
     * Scan [chatId] history from [fromMessageId] (exclusive, newest first) and
     * reconcile it into the local database. Pass 0 to start from the newest
     * message. Returns counts for UI feedback.
     */
    suspend fun syncFromTelegram(
        chatId: Long,
        fromMessageId: Long = 0L,
        pageSize: Int = 100
    ): Result<LibrarySyncResult>

    /**
     * Upload [localFilePath] into [chatId] as a document or video, then insert
     * the resulting library row. [caption] is sent with the message so another
     * device can rebuild metadata from the chat alone.
     */
    suspend fun uploadFile(
        chatId: Long,
        localFilePath: String,
        fileName: String,
        mimeType: String?,
        caption: String? = null
    ): UploadResult
}
