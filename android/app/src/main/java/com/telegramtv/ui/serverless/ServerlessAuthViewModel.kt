package com.telegramtv.ui.serverless

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.telegramtv.serverless.auth.QrLoginToken
import com.telegramtv.serverless.auth.TelegramApiCredentials
import com.telegramtv.serverless.auth.TelegramAuthState
import com.telegramtv.serverless.auth.TelegramSession
import com.telegramtv.serverless.auth.TelegramSessionException
import com.telegramtv.serverless.auth.userFacingMessage
import com.telegramtv.serverless.settings.ServerlessSettingsRepository
import com.telegramtv.serverless.settings.TelegramApiCredentialsValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update

/**
 * UI state for the serverless Telegram login flow (TV QR and mobile phone).
 */
data class ServerlessAuthUiState(
    val authState: TelegramAuthState = TelegramAuthState.WaitTdlibParameters,
    val isStarting: Boolean = true,
    val needsCredentials: Boolean = false,
    val apiIdInput: String = "",
    val apiHashInput: String = "",
    val apiHashVisible: Boolean = false,
    val isSavingCredentials: Boolean = false,
    val isBusy: Boolean = false,
    val error: String? = null,
    val phoneInput: String = "",
    val codeInput: String = "",
    val passwordInput: String = "",
    val tvUsePhoneFallback: Boolean = false
) {
    /** True once the session can play and browse the library. */
    val isReady: Boolean
        get() = authState is TelegramAuthState.Ready

    /** QR token currently shown on TV, or null. */
    val qrToken: QrLoginToken?
        get() = (authState as? TelegramAuthState.WaitOtherDeviceConfirmation)?.token

    /** True while the engine is starting or a request is in flight. */
    val showProgress: Boolean
        get() = isStarting || isBusy || authState is TelegramAuthState.WaitTdlibParameters
}

/**
 * Drives [TelegramSession] for both TV QR login and mobile phone login.
 *
 * Credentials always come from [ServerlessSettingsRepository]; nothing is
 * bundled in the app.
 */
@HiltViewModel
class ServerlessAuthViewModel @Inject constructor(
    private val session: TelegramSession,
    private val serverlessSettings: ServerlessSettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ServerlessAuthUiState())
    val uiState: StateFlow<ServerlessAuthUiState> = _uiState.asStateFlow()

    private var started = false
    private var qrRefreshJob: Job? = null

    init {
        observeAuthState()
    }

    private fun observeAuthState() {
        viewModelScope.launch {
            session.authState.collect { state ->
                _uiState.update { it.copy(authState = state, error = null) }
                if (state is TelegramAuthState.Ready) {
                    qrRefreshJob?.cancel()
                }
                if (state is TelegramAuthState.WaitOtherDeviceConfirmation) {
                    scheduleQrRefresh(state.token)
                }
            }
        }
    }

    /**
     * Load stored credentials and start the TDLib client. Safe to call from
     * every login screen entry; only the first call starts the session.
     */
    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            _uiState.update { it.copy(isStarting = true, error = null) }
            val credentials = serverlessSettings.getCredentials()
            if (!credentials.isUsable) {
                _uiState.update {
                    it.copy(
                        isStarting = false,
                        needsCredentials = true,
                        apiIdInput = credentials.apiId.takeIf { id -> id > 0 }?.toString() ?: "",
                        apiHashInput = credentials.apiHash
                    )
                }
                return@launch
            }
            try {
                session.initialize(credentials)
            } catch (error: TelegramSessionException) {
                _uiState.update { it.copy(error = error.userFacingMessage()) }
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(error = error.message ?: "Could not start the Telegram session")
                }
            } finally {
                _uiState.update { it.copy(isStarting = false) }
            }
        }
    }

    // ---- Credentials -----------------------------------------------------

    fun onApiIdChange(value: String) {
        val digits = value.filter { it.isDigit() }.take(10)
        _uiState.update { it.copy(apiIdInput = digits, error = null) }
    }

    fun onApiHashChange(value: String) {
        val cleaned = value.trim().filter { it in HEX_CHARS }.take(32)
        _uiState.update { it.copy(apiHashInput = cleaned, error = null) }
    }

    fun toggleApiHashVisibility() {
        _uiState.update { it.copy(apiHashVisible = !it.apiHashVisible) }
    }

    /** Validate, persist and immediately connect with the new credentials. */
    fun saveCredentialsAndConnect() {
        val current = _uiState.value
        if (current.isSavingCredentials) return
        val parsed = TelegramApiCredentialsValidator.validate(current.apiIdInput, current.apiHashInput)
        val credentials: TelegramApiCredentials = parsed.getOrElse { error ->
            _uiState.update { it.copy(error = error.message ?: "Invalid Telegram API credentials") }
            return
        }
        _uiState.update { it.copy(isSavingCredentials = true, error = null) }
        viewModelScope.launch {
            try {
                val saveError = serverlessSettings.saveCredentials(
                    current.apiIdInput,
                    current.apiHashInput
                )
                if (saveError != null) {
                    _uiState.update { it.copy(isSavingCredentials = false, error = saveError) }
                    return@launch
                }
                _uiState.update { it.copy(isSavingCredentials = false, needsCredentials = false) }
                session.initialize(credentials)
            } catch (error: TelegramSessionException) {
                _uiState.update { it.copy(isSavingCredentials = false, error = error.userFacingMessage()) }
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(isSavingCredentials = false, error = error.message ?: "Could not save credentials")
                }
            }
        }
    }

    fun editCredentials() {
        qrRefreshJob?.cancel()
        _uiState.update { it.copy(needsCredentials = true, error = null) }
    }

    /** Retry starting the session after a failure. */
    fun retry() {
        started = false
        _uiState.update { it.copy(authState = TelegramAuthState.WaitTdlibParameters, error = null) }
        start()
    }

    /**
     * Leave the QR waiting state and restart the client so the phone number
     * step is available again. The local session key and library stay intact.
     */
    fun switchToPhone() {
        qrRefreshJob?.cancel()
        _uiState.update { it.copy(tvUsePhoneFallback = true, error = null) }
        viewModelScope.launch {
            try {
                session.destroy()
            } catch (_: Throwable) {
            }
            started = false
            start()
        }
    }

    // ---- TV QR flow ------------------------------------------------------

    fun requestQrLogin() {
        runBusy {
            session.requestQrLogin()
        }
    }

    fun refreshQrToken() {
        runBusy {
            session.refreshQrLogin()
        }
    }

    private fun scheduleQrRefresh(token: QrLoginToken) {
        qrRefreshJob?.cancel()
        val waitMs = token.expiresAtEpochSeconds * 1000L - System.currentTimeMillis()
        qrRefreshJob = viewModelScope.launch {
            delay(waitMs.coerceAtLeast(1_000L))
            val stillWaiting = session.authState.value is TelegramAuthState.WaitOtherDeviceConfirmation
            if (stillWaiting) {
                try {
                    session.refreshQrLogin()
                } catch (_: Throwable) {
                    // The screen still offers a manual refresh button.
                }
            }
        }
    }

    fun setTvUsePhoneFallback(enabled: Boolean) {
        _uiState.update {
            it.copy(
                tvUsePhoneFallback = enabled,
                error = null,
                codeInput = "",
                passwordInput = ""
            )
        }
    }

    // ---- Phone and code flow ---------------------------------------------

    fun onPhoneChange(value: String) {
        val cleaned = value.filter { it == '+' || it.isDigit() }.take(16)
        _uiState.update { it.copy(phoneInput = cleaned, error = null) }
    }

    fun onCodeChange(value: String) {
        val cleaned = value.filter { it.isDigit() }.take(6)
        _uiState.update { it.copy(codeInput = cleaned, error = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(passwordInput = value, error = null) }
    }

    fun submitPhone() {
        val phone = _uiState.value.phoneInput.trim()
        if (phone.length < 7) {
            _uiState.update { it.copy(error = "Enter the phone number in international format, for example +15551234567") }
            return
        }
        runBusy { session.submitPhoneNumber(phone) }
    }

    fun submitCode() {
        val code = _uiState.value.codeInput.trim()
        if (code.isEmpty()) {
            _uiState.update { it.copy(error = "Enter the login code Telegram sent you") }
            return
        }
        runBusy { session.submitCode(code) }
    }

    fun submitPassword() {
        val password = _uiState.value.passwordInput
        if (password.isEmpty()) {
            _uiState.update { it.copy(error = "Enter your two step verification password") }
            return
        }
        runBusy { session.submitPassword(password) }
    }

    // ---- Session exit ----------------------------------------------------

    fun logout() {
        qrRefreshJob?.cancel()
        viewModelScope.launch {
            try {
                session.logout()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Log out of Telegram and invoke [onLoggedOut] once the local session is
     * wiped. Used by flows that navigate right after the logout completes.
     */
    fun logout(onLoggedOut: () -> Unit) {
        qrRefreshJob?.cancel()
        viewModelScope.launch {
            try {
                session.logout()
            } catch (_: Throwable) {
            }
            onLoggedOut()
        }
    }

    private fun runBusy(block: suspend () -> Unit) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (error: TelegramSessionException) {
                _uiState.update { it.copy(error = error.userFacingMessage()) }
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(error = error.message ?: "Telegram request failed")
                }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    private companion object {
        const val HEX_CHARS = "0123456789abcdefABCDEF"
    }
}
