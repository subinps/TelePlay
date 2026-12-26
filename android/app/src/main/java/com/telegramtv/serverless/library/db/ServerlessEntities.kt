package com.telegramtv.serverless.library.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One media file indexed from a Telegram storage chat.
 *
 * [id] is the local primary key used in `telegram://file/<id>` URIs.
 * [chatId] and [messageId] identify the Telegram message; [telegramFileId] is
 * the TDLib file identifier needed for downloads and can be refreshed with
 * [TelegramSession.resolveFileId].
 */
@Entity(
    tableName = "serverless_files",
    indices = [
        Index(value = ["chatId", "messageId"], unique = true),
        Index(value = ["folderId"]),
        Index(value = ["telegramFileId", "sizeBytes"])
    ]
)
data class ServerlessFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val chatId: Long,
    val messageId: Long,
    val telegramFileId: String,
    val sizeBytes: Long,
    val fileName: String,
    val mimeType: String?,
    val durationSeconds: Int?,
    val width: Int?,
    val height: Int?,
    val thumbnailFileId: String?,
    val caption: String?,
    val folderId: Long?,
    val addedAtEpochSeconds: Long,
    val updatedAtEpochSeconds: Long
)

/**
 * Folder in the local library tree. Folders are local metadata and are not
 * Telegram folders.
 */
@Entity(
    tableName = "serverless_folders",
    foreignKeys = [
        ForeignKey(
            entity = ServerlessFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["parentId"])]
)
data class ServerlessFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val parentId: Long?,
    val addedAtEpochSeconds: Long
)

/**
 * Watch progress for a library file. [fileId] references
 * [ServerlessFileEntity.id]; the foreign key cascades on file removal.
 */
@Entity(
    tableName = "watch_progress",
    foreignKeys = [
        ForeignKey(
            entity = ServerlessFileEntity::class,
            parentColumns = ["id"],
            childColumns = ["fileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["fileId"], unique = true)]
)
data class WatchProgressEntity(
    @PrimaryKey val fileId: Long,
    val positionSeconds: Int,
    val durationSeconds: Int?,
    val completed: Boolean,
    val updatedAtEpochSeconds: Long
)

/**
 * Small key value store for sync bookkeeping such as the last scanned message
 * per storage chat.
 */
@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val key: String,
    val value: String
)
