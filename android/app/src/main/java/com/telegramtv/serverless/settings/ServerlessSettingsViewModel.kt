package com.telegramtv.serverless.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.telegramtv.data.repository.SettingsRepository
import com.telegramtv.serverless.mode.AppMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * UI state for the serverless settings section.
 */
data class ServerlessSettingsUiState(
    val appMode: AppMode = AppMode.SERVER,
    val apiIdInput: String = "",
    val apiHashInput: String = "",
    val apiHashVisible: Boolean = false,
    val savedApiId: Int = 0,
    val hasSavedHash: Boolean = false,
    val hasUsableCredentials: Boolean = false,
    val storageChatId: Long = 0L,
    val storageChatTitle: String = "",
    val isSaving: Boolean = false,
    val isBusy: Boolean = false,
    val error: String? = null,
    val info: String? = null
) {
    /** True once a valid pair has been saved on this device. */
    val isConfigured: Boolean
        get() = hasUsableCredentials
}

/**
 * ViewModel behind the serverless settings section and the mode switch.
 *
 * It edits local serverless settings (API credentials, storage chat) and the
 * app mode. Login and library screens read the saved values through
 * [ServerlessSettingsRepository]; the TDLib session implementation is bound in
 * the Hilt graph alongside this ViewModel.
 */
@HiltViewModel
class ServerlessSettingsViewModel @Inject constructor(
    private val serverlessSettings: ServerlessSettingsRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ServerlessSettingsUiState())
    val uiState: StateFlow<ServerlessSettingsUiState> = _uiState.asStateFlow()

    init {
        observeSettings()
    }

    private fun observeSettings() {
        viewModelScope.launch {
            val savedCredentials = serverlessSettings.getCredentials()
            _uiState.value = _uiState.value.copy(
                apiIdInput = savedCredentials.apiId.takeIf { it > 0 }?.toString() ?: "",
                apiHashInput = savedCredentials.apiHash,
                savedApiId = savedCredentials.apiId,
                hasSavedHash = savedCredentials.apiHash.isNotBlank(),
                hasUsableCredentials = savedCredentials.isUsable
            )
        }
        viewModelScope.launch {
            settingsRepository.appMode.collect { mode ->
                _uiState.value = _uiState.value.copy(appMode = mode)
            }
        }
        viewModelScope.launch {
            serverlessSettings.storageChatId.collect { chatId ->
                _uiState.value = _uiState.value.copy(storageChatId = chatId)
            }
        }
        viewModelScope.launch {
            serverlessSettings.storageChatTitle.collect { title ->
                _uiState.value = _uiState.value.copy(storageChatTitle = title)
            }
        }
    }

    fun onApiIdChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(10)
        _uiState.value = _uiState.value.copy(apiIdInput = digitsOnly, error = null, info = null)
    }

    fun onApiHashChange(value: String) {
        val cleaned = value.trim().filter { it in "0123456789abcdefABCDEF" }.take(32)
        _uiState.value = _uiState.value.copy(apiHashInput = cleaned, error = null, info = null)
    }

    fun toggleApiHashVisibility() {
        _uiState.value = _uiState.value.copy(apiHashVisible = !_uiState.value.apiHashVisible)
    }

    /** Validate and save the API ID and hash. */
    fun saveCredentials() {
        val current = _uiState.value
        if (current.isSaving) return
        _uiState.value = current.copy(isSaving = true, error = null, info = null)
        viewModelScope.launch {
            val validation = TelegramApiCredentialsValidator.validate(current.apiIdInput, current.apiHashInput)
            validation.fold(
                onSuccess = { credentials ->
                    serverlessSettings.saveCredentials(current.apiIdInput, current.apiHashInput)
                    _uiState.value = _uiState.value.copy(
                        isSaving = false,
                        savedApiId = credentials.apiId,
                        hasSavedHash = true,
                        hasUsableCredentials = true,
                        apiHashInput = credentials.apiHash,
                        info = "API credentials saved on this device"
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isSaving = false,
                        error = error.message ?: "Invalid Telegram API credentials"
                    )
                }
            )
        }
    }

    /** Switch between server mode and serverless mode. */
    fun selectAppMode(mode: AppMode) {
        if (_uiState.value.appMode == mode) return
        _uiState.value = _uiState.value.copy(appMode = mode, error = null, info = null)
        viewModelScope.launch {
            settingsRepository.setAppMode(mode)
            _uiState.value = _uiState.value.copy(
                info = when (mode) {
                    AppMode.SERVER -> "Server mode selected"
                    AppMode.SERVERLESS -> "Serverless mode selected. Opening Telegram login"
                }
            )
        }
    }

    /** Clear the storage chat selection so Saved Messages is used. */
    fun useSavedMessages() {
        viewModelScope.launch {
            serverlessSettings.setStorageChat(0L, "")
            _uiState.value = _uiState.value.copy(storageChatTitle = "", info = "Saved Messages will be used for storage")
        }
    }

    /** Remove all saved serverless credentials and storage selection. */
    fun clearServerlessSettings() {
        viewModelScope.launch {
            serverlessSettings.clear()
            _uiState.value = ServerlessSettingsUiState(
                appMode = settingsRepository.appMode.first()
            )
        }
    }
}
