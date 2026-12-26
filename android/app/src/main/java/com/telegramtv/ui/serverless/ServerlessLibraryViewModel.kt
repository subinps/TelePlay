package com.telegramtv.ui.serverless

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.telegramtv.serverless.auth.TelegramSession
import com.telegramtv.serverless.auth.TelegramSessionException
import com.telegramtv.serverless.auth.TelegramSessionException.FloodWait
import com.telegramtv.serverless.auth.userFacingMessage
import com.telegramtv.serverless.library.LocalWatchProgress
import com.telegramtv.serverless.library.ServerlessFile
import com.telegramtv.serverless.library.ServerlessFolder
import com.telegramtv.serverless.library.ServerlessLibraryEvents
import com.telegramtv.serverless.library.ServerlessLibraryRepository
import com.telegramtv.serverless.library.UploadResult
import com.telegramtv.serverless.settings.ServerlessSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * UI state for the serverless library (TV home and mobile home).
 */
data class ServerlessLibraryUiState(
    val isLoading: Boolean = true,
    val isSyncing: Boolean = false,
    val recentlyAdded: List<ServerlessFile> = emptyList(),
    val continueWatching: List<ServerlessFile> = emptyList(),
    val folders: List<ServerlessFolder> = emptyList(),
    val files: List<ServerlessFile> = emptyList(),
    val progressByFileId: Map<Long, LocalWatchProgress> = emptyMap(),
    val storageChatId: Long = 0L,
    val storageChatTitle: String = "",
    val syncSummary: String? = null,
    val uploadProgress: UploadProgress? = null,
    val error: String? = null,
    val lastSyncAtEpochSeconds: Long? = null
) {
    val isEmpty: Boolean
        get() = !isLoading && recentlyAdded.isEmpty() && continueWatching.isEmpty() &&
            folders.isEmpty() && files.isEmpty()
}

data class UploadProgress(val fileName: String, val isCopying: Boolean = true)

/**
 * Backs the serverless library screens.
 *
 * Reads folders, files and progress from [ServerlessLibraryRepository]. Pulls
 * new messages with [syncFromTelegram] and uploads picked documents into the
 * configured storage chat (Saved Messages when no channel is chosen).
 */
@HiltViewModel
class ServerlessLibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: ServerlessLibraryRepository,
    private val session: TelegramSession,
    private val settings: ServerlessSettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ServerlessLibraryUiState())
    val uiState: StateFlow<ServerlessLibraryUiState> = _uiState.asStateFlow()

    private var currentFolderId: Long? = null

    init {
        viewModelScope.launch {
            ServerlessLibraryEvents.revision.collect { reload() }
        }
        refresh()
    }

    suspend fun resolveStorageChatId(): Long {
        val stored = settings.storageChatId.first()
        if (stored != 0L) return stored
        val state = session.authState.value
        val profile = (state as? com.telegramtv.serverless.auth.TelegramAuthState.Ready)?.profile
        return profile?.telegramUserId ?: 0L
    }

    /** Reload everything for the root view. */
    fun refresh() {
        currentFolderId = null
        viewModelScope.launch { reload() }
    }

    fun openFolder(folderId: Long?) {
        currentFolderId = folderId
        viewModelScope.launch { reload() }
    }

    /**
     * Open a folder directly by id, resolving its parent and name from the
     * local cache. No-op when the folder is not known.
     */
    fun navigateToFolder(folderId: Long) {
        if (folderId <= 0L) {
            refresh()
            return
        }
        openFolder(folderId)
    }

    private suspend fun reload() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        try {
            val chatId = resolveStorageChatId()
            val title = settings.storageChatTitle.first()
            val fresh = repository.recentlyAdded(20)
            val continueWatching = repository.continueWatching(20)
            val folders = repository.listFolders(currentFolderId)
            val files = repository.listFiles(currentFolderId)
            val progress = (fresh + continueWatching + files).distinctBy { it.id }.mapNotNull { file ->
                repository.getProgress(file.id)?.let { file.id to it }
            }.toMap()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    recentlyAdded = fresh,
                    continueWatching = continueWatching,
                    folders = folders,
                    files = files,
                    progressByFileId = progress,
                    storageChatId = chatId,
                    storageChatTitle = title
                )
            }
        } catch (error: Throwable) {
            _uiState.update {
                it.copy(isLoading = false, error = error.message ?: "Could not read the local library")
            }
        }
    }

    /** Pull history from the storage chat and reconcile it into Room. */
    fun syncNow() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, error = null, syncSummary = null) }
            val chatId = resolveStorageChatId()
            if (chatId == 0L) {
                _uiState.update {
                    it.copy(isSyncing = false, error = "Telegram session is not ready. Sign in again")
                }
                return@launch
            }
            repository.syncFromTelegram(chatId, fromMessageId = 0L)
                .onSuccess { result ->
                    ServerlessLibraryEvents.notifyChanged()
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            syncSummary = "Scanned ${result.scannedMessages} messages, " +
                                "added ${result.addedFiles}, updated ${result.updatedFiles}",
                            lastSyncAtEpochSeconds = System.currentTimeMillis() / 1000L
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(isSyncing = false, error = error.message ?: "Sync failed")
                    }
                }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(error = null, syncSummary = null) }
    }

    override fun onCleared() {
        super.onCleared()
        // ViewModel scoped cleanup is handled by coroutine cancellation.
    }

    /**
     * Copy a picked content URI into app cache and upload it to the storage
     * chat. The temporary copy is deleted afterwards.
     */
    fun uploadFromUri(uri: Uri) {
        if (_uiState.value.uploadProgress != null) return
        viewModelScope.launch {
            val (name, size) = queryDisplayName(uri)
            val safeName = name ?: "upload_${System.currentTimeMillis()}"
            _uiState.update {
                it.copy(uploadProgress = UploadProgress(safeName, isCopying = true), error = null)
            }
            val tempDir = File(context.cacheDir, "serverless_upload").apply { mkdirs() }
            val tempFile = File(tempDir, safeName.replace('/', '_'))
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        tempFile.outputStream().use { output ->
                            input.copyTo(output, DEFAULT_BUFFER_SIZE)
                        }
                    } ?: throw IllegalStateException("Could not open the selected file")
                }
                _uiState.update {
                    it.copy(uploadProgress = UploadProgress(safeName, isCopying = false))
                }
                val chatId = resolveStorageChatId()
                if (chatId == 0L) {
                    _uiState.update {
                        it.copy(uploadProgress = null, error = "Telegram session is not ready. Sign in again")
                    }
                    return@launch
                }
                val mime = context.contentResolver.getType(uri)
                when (val result = repository.uploadFile(chatId, tempFile.absolutePath, safeName, mime, null)) {
                    is UploadResult.Success -> {
                        ServerlessLibraryEvents.notifyChanged()
                        _uiState.update {
                            it.copy(
                                uploadProgress = null,
                                syncSummary = "Uploaded ${result.file.ref.fileName} (${formatSize(size)})"
                            )
                        }
                    }
                    is UploadResult.Failure -> {
                        _uiState.update {
                            it.copy(uploadProgress = null, error = result.message)
                        }
                    }
                }
            } catch (error: TelegramSessionException) {
                _uiState.update {
                    it.copy(uploadProgress = null, error = error.userFacingMessage())
                }
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(uploadProgress = null, error = error.message ?: "Upload failed")
                }
            } finally {
                withContext(Dispatchers.IO) {
                    try {
                        tempFile.delete()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    fun forgetFile(localId: Long) {
        viewModelScope.launch {
            repository.forgetFile(localId)
            ServerlessLibraryEvents.notifyChanged()
        }
    }

    /**
     * Log out of Telegram, wipe the embedded session and then invoke
     * [onLoggedOut] so the host can navigate back to the login screen.
     */
    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            try {
                session.logout()
            } catch (_: Throwable) {
            }
            try {
                wipeLocalLibrary()
            } catch (_: Throwable) {
            }
            _uiState.value = ServerlessLibraryUiState()
            ServerlessLibraryEvents.notifyChanged()
            onLoggedOut()
        }
    }

    /** Remove local rows after logout so the next login starts clean. */
    private suspend fun wipeLocalLibrary() {
        repository.wipeLocalLibrary()
    }

    private fun queryDisplayName(uri: Uri): Pair<String?, Long> {
        var name: String? = null
        var size = -1L
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0) name = cursor.getString(nameIndex)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0) size = cursor.getLong(sizeIndex)
                }
            }
        } catch (_: Throwable) {
        }
        return name to size
    }

    private fun formatSize(bytes: Long): String {
        if (bytes <= 0) return "unknown size"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024.0 && index < units.lastIndex) {
            value /= 1024.0
            index++
        }
        return String.format("%.1f %s", value, units[index])
    }
}

/** Small helper for FloodWait friendly messages in screens. */
fun TelegramSessionException.describeForUser(): String = when (this) {
    is FloodWait -> "Telegram asked to wait ${retryAfterSeconds}s before the next request"
    else -> userFacingMessage()
}
