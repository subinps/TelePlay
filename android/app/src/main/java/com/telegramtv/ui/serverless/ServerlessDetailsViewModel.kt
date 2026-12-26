package com.telegramtv.ui.serverless

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.telegramtv.serverless.auth.TelegramAuthState
import com.telegramtv.serverless.auth.TelegramSession
import com.telegramtv.serverless.library.LocalWatchProgress
import com.telegramtv.serverless.library.ServerlessFile
import com.telegramtv.serverless.library.ServerlessLibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ServerlessDetailsUiState(
    val isLoading: Boolean = true,
    val file: ServerlessFile? = null,
    val progress: LocalWatchProgress? = null,
    val error: String? = null
) {
    val canPlay: Boolean
        get() = file?.isPlayable == true
}

/** Loads one serverless library item and its local watch progress. */
@HiltViewModel
class ServerlessDetailsViewModel @Inject constructor(
    private val repository: ServerlessLibraryRepository,
    private val session: TelegramSession,
    savedStateHandle: androidx.lifecycle.SavedStateHandle
) : ViewModel() {

    private val localFileId: Long = savedStateHandle.get<Long>("localFileId") ?: 0L

    private val _uiState = MutableStateFlow(ServerlessDetailsUiState())
    val uiState: StateFlow<ServerlessDetailsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val file = repository.getFile(localFileId)
            if (file == null) {
                _uiState.update {
                    it.copy(isLoading = false, error = "This file is no longer in your local library")
                }
                return@launch
            }
            val progress = repository.getProgress(localFileId)
            _uiState.update { it.copy(isLoading = false, file = file, progress = progress) }
        }
    }

    /** Resume position in milliseconds, or 0 when the item is new or finished. */
    fun resumePositionMs(): Long {
        val progress = _uiState.value.progress ?: return 0L
        if (progress.completed) return 0L
        return progress.positionSeconds.coerceAtLeast(0).toLong() * 1000L
    }

    /** True when the session can currently stream bytes. */
    fun isAuthorized(): Boolean = session.authState.value is TelegramAuthState.Ready

    /** Remove only the local row; the Telegram message stays in the chat. */
    fun forget() {
        viewModelScope.launch {
            repository.forgetFile(localFileId)
            _uiState.update { it.copy(error = "Removed from this device") }
        }
    }

    /** Placeholder for a future share sheet; returns null when unsupported. */
    fun shareUri(): Uri? = null
}
