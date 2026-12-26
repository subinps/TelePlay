package com.telegramtv.serverless.library.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface ServerlessFileDao {

    @Query("SELECT * FROM serverless_files WHERE folderId IS :folderId ORDER BY addedAtEpochSeconds DESC, id DESC")
    suspend fun listInFolder(folderId: Long?): List<ServerlessFileEntity>

    @Query("SELECT * FROM serverless_files WHERE id = :localId LIMIT 1")
    suspend fun getById(localId: Long): ServerlessFileEntity?

    @Query("SELECT * FROM serverless_files WHERE chatId = :chatId AND messageId = :messageId LIMIT 1")
    suspend fun getByMessage(chatId: Long, messageId: Long): ServerlessFileEntity?

    @Query("SELECT * FROM serverless_files WHERE LOWER(fileName) LIKE '%' || LOWER(:query) || '%' ORDER BY addedAtEpochSeconds DESC, id DESC LIMIT :limit")
    suspend fun search(query: String, limit: Int): List<ServerlessFileEntity>

    @Query(
        "SELECT f.* FROM serverless_files f " +
            "INNER JOIN watch_progress p ON p.fileId = f.id " +
            "WHERE p.completed = 0 AND p.positionSeconds > 0 " +
            "ORDER BY p.updatedAtEpochSeconds DESC LIMIT :limit"
    )
    suspend fun continueWatching(limit: Int): List<ServerlessFileEntity>

    @Query("SELECT * FROM serverless_files ORDER BY addedAtEpochSeconds DESC, id DESC LIMIT :limit")
    suspend fun recentlyAdded(limit: Int): List<ServerlessFileEntity>

    @Query("SELECT * FROM serverless_files WHERE telegramFileId = :telegramFileId ORDER BY id ASC")
    suspend fun byTelegramFileId(telegramFileId: String): List<ServerlessFileEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ServerlessFileEntity): Long

    @Update
    suspend fun update(entity: ServerlessFileEntity)

    @Query("UPDATE serverless_files SET folderId = :folderId, fileName = :fileName, updatedAtEpochSeconds = :updatedAt WHERE id = :localId")
    suspend fun setFolderAndName(localId: Long, folderId: Long?, fileName: String, updatedAt: Long)

    @Query("UPDATE serverless_files SET telegramFileId = :telegramFileId, updatedAtEpochSeconds = :updatedAt WHERE id = :localId")
    suspend fun setTelegramFileId(localId: Long, telegramFileId: String, updatedAt: Long)

    @Query("DELETE FROM serverless_files WHERE id = :localId")
    suspend fun delete(localId: Long)

    @Query("DELETE FROM serverless_files")
    suspend fun clearAll()
}

@Dao
interface ServerlessFolderDao {

    @Query("SELECT * FROM serverless_folders WHERE parentId IS :parentId ORDER BY LOWER(name) ASC, id ASC")
    suspend fun listByParent(parentId: Long?): List<ServerlessFolderEntity>

    @Query("SELECT * FROM serverless_folders WHERE id = :folderId LIMIT 1")
    suspend fun getById(folderId: Long): ServerlessFolderEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ServerlessFolderEntity): Long

    @Query("DELETE FROM serverless_folders")
    suspend fun clearAll()
}

@Dao
interface WatchProgressDao {

    @Query("SELECT * FROM watch_progress WHERE fileId = :fileId LIMIT 1")
    suspend fun get(fileId: Long): WatchProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchProgressEntity)

    @Query("DELETE FROM watch_progress")
    suspend fun clearAll()
}

@Dao
interface SyncStateDao {

    @Query("SELECT value FROM sync_state WHERE `key` = :key LIMIT 1")
    suspend fun get(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: SyncStateEntity)

    @Query("DELETE FROM sync_state")
    suspend fun clearAll()
}
