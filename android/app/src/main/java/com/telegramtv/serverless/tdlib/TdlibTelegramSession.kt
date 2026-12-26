package com.telegramtv.serverless.tdlib

import android.content.Context
import android.os.Build
import com.telegramtv.BuildConfig
import com.telegramtv.serverless.auth.QrLoginToken
import com.telegramtv.serverless.auth.TelegramApiCredentials
import com.telegramtv.serverless.auth.TelegramAuthState
import com.telegramtv.serverless.auth.TelegramSession
import com.telegramtv.serverless.auth.TelegramSessionException
import com.telegramtv.serverless.auth.TelegramStoredFile
import com.telegramtv.serverless.auth.TelegramUserProfile
import com.telegramtv.serverless.auth.userFacingMessage
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi

/**
 * Embedded TDLib implementation of [TelegramSession].
 *
 * One client per app process. All TDLib calls are suspending and run on the IO
 * dispatcher; responses are bridged with [suspendCancellableCoroutine].
 *
 * When the native TDLib libraries are not packaged the session moves to
 * [TelegramAuthState.Failed] with a clear message from [TdlibNative], and
 * every other call throws [TelegramSessionException.StorageUnavailable]. It
 * never crashes the process.
 */
@Singleton
class TdlibTelegramSession @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keyStore: TdlibKeyStore
) : TelegramSession {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _authState = MutableStateFlow<TelegramAuthState>(TelegramAuthState.WaitTdlibParameters)
    override val authState: StateFlow<TelegramAuthState> = _authState.asStateFlow()

    private val stateLock = Any()
    private var client: Client? = null
    private var pendingCredentials: TelegramApiCredentials? = null
    private val parametersSubmitted = AtomicBoolean(false)
    private val optionsApplied = AtomicBoolean(false)

    private val databaseDirectory: File
        get() = File(context.filesDir, "tdlib/database")

    private val filesDirectory: File
        get() = File(context.filesDir, "tdlib/files")

    // ---------------------------------------------------------------------
    // Session lifecycle
    // ---------------------------------------------------------------------

    override suspend fun initialize(credentials: TelegramApiCredentials) {
        withContext(Dispatchers.IO) {
            initializeOnIo(credentials)
        }
    }

    private suspend fun initializeOnIo(credentials: TelegramApiCredentials) {
        if (!credentials.isUsable) {
            _authState.value = TelegramAuthState.Failed(
                "Enter a valid API ID and API hash from my.telegram.org"
            )
            return
        }
        synchronized(stateLock) {
            pendingCredentials = credentials
            if (_authState.value is TelegramAuthState.Ready) return
            if (client == null) {
                if (!TdlibNative.ensureLoaded()) {
                    _authState.value = TelegramAuthState.Failed(TdlibNative.unavailableMessage())
                    return
                }
                try {
                    parametersSubmitted.set(false)
                    optionsApplied.set(false)
                    client = Client.create(Client.ResultHandler { update -> onUpdate(update) })
                } catch (error: Throwable) {
                    _authState.value = TelegramAuthState.Failed(
                        "Could not start the Telegram engine: ${error.message ?: error.javaClass.simpleName}"
                    )
                    return
                }
            }
        }

        try {
            val active = requireClient()
            val state = active.execute(TdApi.GetAuthorizationState())
            if (state is TdApi.Error) {
                throw mapError(state)
            }
            if (state is TdApi.AuthorizationState) {
                handleAuthState(state)
            }
        } catch (error: TelegramSessionException) {
            _authState.value = TelegramAuthState.Failed(error.userFacingMessage())
        } catch (error: Throwable) {
            _authState.value = TelegramAuthState.Failed(
                "Could not start the Telegram engine: ${error.message ?: error.javaClass.simpleName}"
            )
        }
    }

    override suspend fun submitPhoneNumber(phoneNumber: String) {
        val cleaned = phoneNumber.trim().filter { it == '+' || it.isDigit() }
        if (cleaned.length < 7) {
            throw TelegramSessionException.InvalidPhoneNumber("Enter the number in international format, for example +15551234567")
        }
        val result = sendRequest(
            TdApi.SetAuthenticationPhoneNumber(cleaned, null)
        )
        if (result is TdApi.Error) throw mapError(result)
    }

    override suspend fun submitCode(code: String) {
        val cleaned = code.trim()
        if (cleaned.isEmpty()) {
            throw TelegramSessionException.InvalidCode("Enter the login code Telegram sent you")
        }
        val result = sendRequest(TdApi.CheckAuthenticationCode(cleaned))
        if (result is TdApi.Error) throw mapError(result)
    }

    override suspend fun submitPassword(password: String) {
        if (password.isEmpty()) {
            throw TelegramSessionException.InvalidPassword("Enter your two step verification password")
        }
        // Guard against Log.d leaking the password: only the error path is reported.
        val result = sendRequest(TdApi.CheckAuthenticationPassword(password))
        if (result is TdApi.Error) throw mapError(result)
    }

    override suspend fun requestQrLogin(): QrLoginToken {
        val previous = (_authState.value as? TelegramAuthState.WaitOtherDeviceConfirmation)?.token?.url
        val result = sendRequest(TdApi.RequestQrCodeAuthentication(null))
        if (result is TdApi.Error) throw mapError(result)
        return awaitQrToken(previous)
    }

    override suspend fun refreshQrLogin(): QrLoginToken {
        val previous = (_authState.value as? TelegramAuthState.WaitOtherDeviceConfirmation)?.token?.url
        val result = sendRequest(TdApi.RequestQrCodeAuthentication(null))
        if (result is TdApi.Error) throw mapError(result)
        return awaitQrToken(previous)
    }

    private suspend fun awaitQrToken(previousUrl: String?): QrLoginToken {
        // RequestQrCodeAuthentication may answer before the matching
        // UpdateAuthorizationState arrives. If the current state already holds
        // a fresh link, return it; otherwise wait for the next waiting state.
        val current = _authState.value
        if (current is TelegramAuthState.WaitOtherDeviceConfirmation &&
            (previousUrl == null || current.token.url != previousUrl)
        ) {
            return current.token
        }
        val state = withTimeoutOrNull(QR_WAIT_TIMEOUT_MS) {
            authState.filter { current ->
                current is TelegramAuthState.WaitOtherDeviceConfirmation &&
                    (previousUrl == null || current.token.url != previousUrl)
            }.first()
        }
        val waiting = state as? TelegramAuthState.WaitOtherDeviceConfirmation
            ?: throw TelegramSessionException.QrExpired("Telegram did not issue a QR code in time. Try again")
        return waiting.token
    }

    override suspend fun logout() {
        val active = client
        if (active != null) {
            try {
                sendRequest(TdApi.LogOut())
            } catch (_: Throwable) {
                // Even when Telegram cannot be reached, local data must be wiped.
            }
            try {
                active.close()
            } catch (_: Throwable) {
            }
        }
        client = null
        parametersSubmitted.set(false)
        optionsApplied.set(false)
        _authState.value = TelegramAuthState.Closed
        wipeSessionData()
    }

    override suspend fun destroy() {
        val active = client
        client = null
        parametersSubmitted.set(false)
        if (active != null) {
            try {
                active.close()
            } catch (_: Throwable) {
            }
        }
        _authState.value = TelegramAuthState.Closed
    }

    private fun wipeSessionData() {
        try {
            databaseDirectory.deleteRecursively()
            filesDirectory.deleteRecursively()
        } catch (_: Throwable) {
        }
        try {
            keyStore.clear()
        } catch (_: Throwable) {
        }
    }

    // ---------------------------------------------------------------------
    // Updates and authorization state
    // ---------------------------------------------------------------------

    private fun onUpdate(obj: TdApi.Object) {
        when (obj) {
            is TdApi.UpdateAuthorizationState -> {
                val authState = obj.authorizationState
                scope.launch { handleAuthState(authState) }
            }
            is TdApi.UpdateFile -> {
                // Download progress events are observed in TdlibFileStore; nothing to do here.
            }
            is TdApi.UpdateConnectionState -> {
                // Connection changes are reflected by TDLib's own retry behaviour.
            }
        }
    }

    private suspend fun handleAuthState(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                _authState.value = TelegramAuthState.WaitTdlibParameters
                submitTdlibParameters()
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                applyConnectionOptionsOnce()
                _authState.value = TelegramAuthState.ReadyToSubmitPhone
            }
            is TdApi.AuthorizationStateWaitCode -> {
                _authState.value = TelegramAuthState.WaitCode
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                _authState.value = TelegramAuthState.WaitPassword
            }
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> {
                val link = state.link
                if (link.isBlank()) {
                    _authState.value = TelegramAuthState.Failed("Telegram returned an empty QR link")
                } else {
                    _authState.value = TelegramAuthState.WaitOtherDeviceConfirmation(
                        QrLoginToken(
                            url = link,
                            expiresAtEpochSeconds = System.currentTimeMillis() / 1000L + QR_TOKEN_TTL_SECONDS
                        )
                    )
                }
            }
            is TdApi.AuthorizationStateReady -> {
                loadProfile()
            }
            is TdApi.AuthorizationStateLoggingOut -> {
                // Wait for AuthorizationStateClosed after TDLib finishes logging out.
            }
            is TdApi.AuthorizationStateClosed -> {
                _authState.value = TelegramAuthState.Closed
            }
            else -> {
                // Closing or future states need no mapping.
            }
        }
    }

    private suspend fun submitTdlibParameters() {
        if (!parametersSubmitted.compareAndSet(false, true)) return
        val credentials = pendingCredentials
        if (credentials == null) {
            _authState.value = TelegramAuthState.Failed("Telegram API credentials are missing")
            return
        }
        try {
            databaseDirectory.mkdirs()
            filesDirectory.mkdirs()
            val parameters = TdApi.TdlibParameters(
                databaseDirectory = databaseDirectory.absolutePath,
                filesDirectory = filesDirectory.absolutePath,
                databaseEncryptionKey = keyStore.getOrCreateDatabaseKey(),
                useFileDatabase = true,
                useChatInfoDatabase = true,
                useMessageDatabase = true,
                useSecretChats = false,
                apiId = credentials.apiId,
                apiHash = credentials.apiHash,
                systemLanguageCode = "en",
                deviceModel = "TelePlay ${Build.MODEL ?: "Android"}",
                systemVersion = Build.VERSION.RELEASE ?: "Android",
                applicationVersion = BuildConfig.VERSION_NAME,
                enableStorageOptimizer = false,
                ignoreFileNames = false
            )
            val result = sendRequest(TdApi.SetTdlibParameters(parameters))
            if (result is TdApi.Error) {
                parametersSubmitted.set(false)
                throw mapError(result)
            }
            applyConnectionOptionsOnce()
        } catch (error: TelegramSessionException) {
            parametersSubmitted.set(false)
            _authState.value = TelegramAuthState.Failed(error.userFacingMessage())
        } catch (error: Throwable) {
            parametersSubmitted.set(false)
            _authState.value = TelegramAuthState.Failed(
                "Could not configure Telegram: ${error.message ?: error.javaClass.simpleName}"
            )
        }
    }

    private suspend fun applyConnectionOptionsOnce() {
        if (!optionsApplied.compareAndSet(false, true)) return
        try {
            sendRequest(TdApi.SetOption("connection_retry_delay", TdApi.OptionValueInteger(1)))
            sendRequest(TdApi.SetOption("use_pfile", TdApi.OptionValueBoolean(false)))
        } catch (_: Throwable) {
            // Options are best effort; older TDLib builds may not know every name.
        }
    }

    private suspend fun loadProfile() {
        try {
            val me = sendRequest(TdApi.GetMe())
            if (me is TdApi.Error) throw mapError(me)
            val user = me as? TdApi.User
            val profile = if (user != null) {
                TelegramUserProfile(
                    telegramUserId = user.id,
                    firstName = user.firstName,
                    lastName = user.lastName.takeIf { it.isNotBlank() },
                    username = user.usernames?.activeUsernames?.firstOrNull(),
                    phoneNumber = user.phoneNumber.takeIf { it.isNotBlank() }
                )
            } else {
                TelegramUserProfile(telegramUserId = 0L, firstName = "Telegram user")
            }
            _authState.value = TelegramAuthState.Ready(profile)
        } catch (error: TelegramSessionException) {
            _authState.value = TelegramAuthState.Failed(error.userFacingMessage())
        }
    }

    // ---------------------------------------------------------------------
    // Files and history
    // ---------------------------------------------------------------------

    override suspend fun readFileRange(fileId: String, offset: Long, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        if (offset < 0) throw TelegramSessionException.StorageUnavailable("Negative read offset")
        val fileInt = fileId.parseTdlibFileId()
            ?: throw TelegramSessionException.StaleFileReference("Stored Telegram file id is not valid")

        val alignment = FILE_OFFSET_ALIGNMENT
        val alignedOffset = offset - (offset % alignment)
        val leading = (offset - alignedOffset).toInt()
        val requestLength = length + leading
        if (alignedOffset > Int.MAX_VALUE - requestLength) {
            throw TelegramSessionException.StorageUnavailable(
                "Reading beyond 2 GB is not supported by this TDLib download API"
            )
        }

        val result = sendRequest(
            TdApi.DownloadFile(
                fileId = fileInt,
                offset = alignedOffset.toInt(),
                limit = requestLength,
                synchronous = true,
                priority = 32
            )
        )
        if (result is TdApi.Error) throw mapError(result)
        val file = result as? TdApi.File
            ?: throw TelegramSessionException.StorageUnavailable("Telegram returned no file for id $fileId")
        val local = file.local
        val path = local.path
        if (path.isBlank()) {
            throw TelegramSessionException.StorageUnavailable(
                "Telegram did not provide a local file for download"
            )
        }
        return withContext(Dispatchers.IO) {
            readLocalRange(path, alignedOffset, leading, requestLength, local.downloadedSize)
        }
    }

    private fun readLocalRange(
        path: String,
        alignedOffset: Long,
        leading: Int,
        requestLength: Int,
        downloadedSize: Long
    ): ByteArray {
        val disk = File(path)
        if (!disk.exists()) {
            throw TelegramSessionException.StorageUnavailable("Downloaded Telegram range is missing on disk")
        }
        val bound = minOf(downloadedSize.takeIf { it > 0 } ?: Long.MAX_VALUE, disk.length())
        val available = (bound - alignedOffset).coerceAtLeast(0L).coerceAtMost(requestLength.toLong())
        if (available <= 0L) return ByteArray(0)
        val raw = ByteArray(available.toInt())
        var read = 0
        try {
            RandomAccessFile(disk, "r").use { handle ->
                handle.seek(alignedOffset)
                while (read < raw.size) {
                    val count = handle.read(raw, read, raw.size - read)
                    if (count < 0) break
                    read += count
                }
            }
        } catch (error: Throwable) {
            throw TelegramSessionException.StorageUnavailable(
                "Could not read downloaded Telegram data: ${error.message ?: error.javaClass.simpleName}",
                error
            )
        }
        val filled = if (read == raw.size) raw else raw.copyOf(read)
        if (leading <= 0) return filled
        if (filled.size <= leading) return ByteArray(0)
        return filled.copyOfRange(leading, filled.size)
    }

    override suspend fun resolveFileId(chatId: Long, messageId: Long): String? {
        return try {
            val result = sendRequest(TdApi.GetMessage(chatId, messageId))
            if (result is TdApi.Error) return null
            val message = result as? TdApi.Message ?: return null
            toStoredFile(message)?.fileId
        } catch (_: TelegramSessionException) {
            null
        }
    }

    override suspend fun fetchHistory(
        chatId: Long,
        fromMessageId: Long,
        limit: Int
    ): List<TelegramStoredFile> {
        val pageSize = limit.coerceIn(1, 100)
        val result = sendRequest(
            TdApi.GetChatHistory(
                chatId = chatId,
                fromMessageId = fromMessageId,
                offset = 0,
                limit = pageSize,
                onlyLocal = false
            )
        )
        if (result is TdApi.Error) throw mapError(result)
        val messages = (result as? TdApi.Messages)?.messages ?: return emptyList()
        return messages.mapNotNull { toStoredFile(it) }.sortedByDescending { it.messageId }
    }

    override suspend fun sendDocument(
        chatId: Long,
        localFilePath: String,
        fileName: String,
        caption: String?
    ): TelegramStoredFile {
        val content = TdApi.InputMessageDocument(
            document = TdApi.InputFileLocal(localFilePath),
            thumbnail = null,
            caption = TdApi.FormattedText(caption ?: "", null),
            disableContentTypeDetection = true
        )
        val result = sendRequest(TdApi.SendMessage(chatId, content))
        if (result is TdApi.Error) throw mapError(result)
        val message = result as? TdApi.Message
            ?: throw TelegramSessionException.StorageUnavailable("Telegram returned no message for the upload")
        val stored = toStoredFile(message)
            ?: throw TelegramSessionException.StorageUnavailable("Telegram did not return file metadata for the upload")
        return if (stored.fileName.isBlank()) stored.copy(fileName = File(fileName).name) else stored
    }

    private fun toStoredFile(message: TdApi.Message): TelegramStoredFile? {
        val chatId = message.chatId
        val messageId = message.id
        val date = message.date.toLong().takeIf { it > 0 } ?: (System.currentTimeMillis() / 1000L)
        return when (val content = message.content) {
            is TdApi.MessageDocument -> {
                val doc = content.document
                TelegramStoredFile(
                    chatId = chatId,
                    messageId = messageId,
                    fileId = doc.document.id.toString(),
                    sizeBytes = doc.document.size,
                    fileName = doc.fileName.ifBlank { "document_$messageId" },
                    mimeType = doc.mimeType.takeIf { it.isNotBlank() },
                    dateEpochSeconds = date,
                    caption = content.caption?.text?.takeIf { it.isNotBlank() }
                )
            }
            is TdApi.MessageVideo -> {
                val video = content.video
                TelegramStoredFile(
                    chatId = chatId,
                    messageId = messageId,
                    fileId = video.video.id.toString(),
                    sizeBytes = video.video.size,
                    fileName = video.fileName.ifBlank { "video_$messageId.mp4" },
                    mimeType = video.mimeType.takeIf { it.isNotBlank() } ?: "video/mp4",
                    durationSeconds = video.duration.takeIf { it > 0 },
                    width = video.width.takeIf { it > 0 },
                    height = video.height.takeIf { it > 0 },
                    thumbnailFileId = video.thumbnail?.file?.id?.toString(),
                    dateEpochSeconds = date,
                    caption = content.caption?.text?.takeIf { it.isNotBlank() }
                )
            }
            is TdApi.MessageAudio -> {
                val audio = content.audio
                TelegramStoredFile(
                    chatId = chatId,
                    messageId = messageId,
                    fileId = audio.audio.id.toString(),
                    sizeBytes = audio.audio.size,
                    fileName = audio.fileName.ifBlank { audio.title.ifBlank { "audio_$messageId" } },
                    mimeType = audio.mimeType.takeIf { it.isNotBlank() } ?: "audio/mpeg",
                    durationSeconds = audio.duration.takeIf { it > 0 },
                    dateEpochSeconds = date,
                    caption = content.caption?.text?.takeIf { it.isNotBlank() }
                )
            }
            is TdApi.MessageAnimation -> {
                val animation = content.animation
                TelegramStoredFile(
                    chatId = chatId,
                    messageId = messageId,
                    fileId = animation.animation.id.toString(),
                    sizeBytes = animation.animation.size,
                    fileName = animation.fileName.ifBlank { "animation_$messageId.mp4" },
                    mimeType = animation.mimeType.takeIf { it.isNotBlank() },
                    durationSeconds = animation.duration.takeIf { it > 0 },
                    width = animation.width.takeIf { it > 0 },
                    height = animation.height.takeIf { it > 0 },
                    dateEpochSeconds = date,
                    caption = content.caption?.text?.takeIf { it.isNotBlank() }
                )
            }
            else -> null
        }
    }

    // ---------------------------------------------------------------------
    // Request bridge and error mapping
    // ---------------------------------------------------------------------

    private fun requireClient(): Client {
        return client ?: throw TelegramSessionException.NotAuthorized(
            if (!TdlibNative.isAvailable) TdlibNative.unavailableMessage()
            else "Telegram session is not initialized. Sign in first"
        )
    }

    private suspend fun sendRequest(function: TdApi.Function): TdApi.Object =
        withContext(Dispatchers.IO) {
            val active = requireClient()
            suspendCancellableCoroutine<TdApi.Object> { continuation ->
                try {
                    active.send(function) { result ->
                        if (continuation.isActive) continuation.resume(result)
                    }
                } catch (error: Throwable) {
                    if (continuation.isActive) {
                        continuation.resume(
                            TdApi.Error(520, "TDLIB_UNAVAILABLE: ${error.message ?: error.javaClass.simpleName}")
                        )
                    }
                }
            }
        }

    private fun mapError(error: TdApi.Error): TelegramSessionException {
        val code = error.code
        val message = error.message ?: ""
        val upper = message.uppercase()
        if (code == 420 || upper.startsWith("FLOOD_WAIT")) {
            val seconds = Regex("FLOOD_WAIT_(\\d+)").find(upper)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 30
            return TelegramSessionException.FloodWait(seconds)
        }
        return when {
            upper.contains("FILE_REFERENCE") ->
                TelegramSessionException.StaleFileReference("Telegram file reference is no longer valid")
            upper.contains("PHONE_CODE_") ->
                TelegramSessionException.InvalidCode("The login code is incorrect or expired")
            upper.contains("PHONE_NUMBER_") ->
                TelegramSessionException.InvalidPhoneNumber("Telegram rejected this phone number")
            upper.contains("API_ID_") ->
                TelegramSessionException.InvalidCredentials("Telegram rejected the API ID or API hash")
            code == 401 || upper.contains("AUTH_KEY") || upper.contains("USER_DEACTIVATED") ->
                TelegramSessionException.NotAuthorized("Not signed in to Telegram. Sign in again")
            upper.contains("TDLIB_UNAVAILABLE") ->
                TelegramSessionException.StorageUnavailable(TdlibNative.unavailableMessage())
            upper.contains("PASSWORD_") ->
                TelegramSessionException.InvalidPassword("The two step verification password is incorrect")
            else ->
                TelegramSessionException.StorageUnavailable(
                    if (message.isNotBlank()) "Telegram error: $message" else "Telegram request failed with code $code"
                )
        }
    }

    private fun String.parseTdlibFileId(): Int? {
        return trim().toIntOrNull()?.takeIf { it != 0 }
    }

    private companion object {
        const val QR_WAIT_TIMEOUT_MS = 20_000L
        const val QR_TOKEN_TTL_SECONDS = 30L
        const val FILE_OFFSET_ALIGNMENT = 4096L
    }
}
