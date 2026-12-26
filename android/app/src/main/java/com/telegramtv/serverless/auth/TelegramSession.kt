package com.telegramtv.serverless.auth

import kotlinx.coroutines.flow.StateFlow

/**
 * Lifecycle of the embedded Telegram session.
 *
 * The states mirror TDLib's authorization states so that a TDLib implementation
 * can map them one to one later.
 */
sealed class TelegramAuthState {
    /** Client created, waiting for API credentials and phone number. */
    object WaitTdlibParameters : TelegramAuthState()

    /** API ID and hash accepted, waiting for the phone number. */
    object ReadyToSubmitPhone : TelegramAuthState()

    /** Phone number sent, waiting for the login code. */
    object WaitCode : TelegramAuthState()

    /** Code accepted, the account has two step verification enabled. */
    object WaitPassword : TelegramAuthState()

    /** TV login: show [QrLoginToken] and wait for the phone to confirm. */
    data class WaitOtherDeviceConfirmation(val token: QrLoginToken) : TelegramAuthState()

    /** Fully authorized. The library can be read and media streamed. */
    data class Ready(val profile: TelegramUserProfile) : TelegramAuthState()

    /** Session closed or logged out. */
    object Closed : TelegramAuthState()

    /** Recoverable or fatal failure with a user readable message. */
    data class Failed(val message: String) : TelegramAuthState()
}

/**
 * Credentials the user creates at my.telegram.org.
 *
 * These values are supplied by the user at runtime and stored only on the
 * device. The app never ships real values.
 */
data class TelegramApiCredentials(
    val apiId: Int,
    val apiHash: String
) {
    /** True when both values pass basic shape checks. */
    val isUsable: Boolean
        get() = apiId > 0 && apiHash.length == 32 && apiHash.all { it in "0123456789abcdefABCDEF" }
}

/**
 * A one time QR login token for TV login.
 *
 * [url] is the `tg://login?token=...` link that must be encoded into the QR
 * image. [expiresAtEpochSeconds] is when Telegram stops accepting this token
 * and a fresh one must be requested.
 */
data class QrLoginToken(
    val url: String,
    val expiresAtEpochSeconds: Long
)

/**
 * Minimal profile of the logged in Telegram account.
 */
data class TelegramUserProfile(
    val telegramUserId: Long,
    val firstName: String,
    val lastName: String? = null,
    val username: String? = null,
    val phoneNumber: String? = null
) {
    val displayName: String
        get() = listOfNotNull(firstName.takeIf { it.isNotBlank() }, lastName?.takeIf { it.isNotBlank() })
            .joinToString(" ")
            .ifBlank { username?.let { "@$it" } ?: telegramUserId.toString() }
}

/**
 * Errors that callers of [TelegramSession] must handle.
 *
 * [FloodWait] carries the number of seconds Telegram asked the client to wait.
 * [StaleFileReference] means a stored Telegram file id must be refreshed from
 * its message before retrying.
 */
sealed class TelegramSessionException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidCredentials(message: String) : TelegramSessionException(message)
    class InvalidPhoneNumber(message: String) : TelegramSessionException(message)
    class InvalidCode(message: String) : TelegramSessionException(message)
    class InvalidPassword(message: String) : TelegramSessionException(message)
    class QrExpired(message: String) : TelegramSessionException(message)
    class NotAuthorized(message: String) : TelegramSessionException(message)
    class FloodWait(val retryAfterSeconds: Int) : TelegramSessionException("Telegram asked to wait $retryAfterSeconds seconds")
    class StaleFileReference(message: String) : TelegramSessionException(message)
    class StorageUnavailable(message: String, cause: Throwable? = null) : TelegramSessionException(message, cause)
}

/**
 * One media file discovered in a Telegram chat, independent of TDLib types.
 *
 * [fileId] is the Telegram file identifier as a string (TDLib uses a 32 bit
 * integer). [caption] is the message caption, used for optional metadata.
 */
data class TelegramStoredFile(
    val chatId: Long,
    val messageId: Long,
    val fileId: String,
    val sizeBytes: Long,
    val fileName: String,
    val mimeType: String? = null,
    val durationSeconds: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val thumbnailFileId: String? = null,
    val dateEpochSeconds: Long = 0L,
    val caption: String? = null
)

/**
 * The single entry point to Telegram for serverless mode.
 *
 * Implementations are expected to be backed by TDLib, hold one TDLib client per
 * app process, and expose session state as [authState]. Nothing in this
 * interface depends on TDLib types so the rest of the app can compile and be
 * tested independently from the native library.
 */
interface TelegramSession {

    /** Current authorization state, updated from TDLib updates. */
    val authState: StateFlow<TelegramAuthState>

    /**
     * Create or reuse the embedded client with the given API credentials.
     * Calling this while already authorized keeps the existing session.
     */
    suspend fun initialize(credentials: TelegramApiCredentials)

    /**
     * Send the phone number in international format, for example +15551234567.
     * Moves the session to [TelegramAuthState.WaitCode] on success.
     */
    suspend fun submitPhoneNumber(phoneNumber: String)

    /** Answer the login code step. */
    suspend fun submitCode(code: String)

    /** Answer the two step verification password step. */
    suspend fun submitPassword(password: String)

    /**
     * Start TV QR login. Moves the session to
     * [TelegramAuthState.WaitOtherDeviceConfirmation] and returns the token
     * to render as a QR code.
     */
    suspend fun requestQrLogin(): QrLoginToken

    /** Request a fresh QR token after the previous one expired. */
    suspend fun refreshQrLogin(): QrLoginToken

    /** Log out on Telegram servers and remove all local session data. */
    suspend fun logout()

    /** Close the client without logging out. */
    suspend fun destroy()

    /**
     * Read a byte range of a Telegram file.
     *
     * [offset] must be aligned to the chunk alignment used by the streaming
     * package (4096 bytes, a TDLib requirement). The returned array may be
     * shorter than [length] near the end of the file. Implementations must
     * translate FloodWait and stale file references into the matching
     * [TelegramSessionException] subclasses.
     */
    suspend fun readFileRange(fileId: String, offset: Long, length: Int): ByteArray

    /**
     * Returns a fresh Telegram file id for the given stored message location,
     * or null when the message is no longer available.
     */
    suspend fun resolveFileId(chatId: Long, messageId: Long): String?

    /**
     * Fetch a page of chat history and return the messages that carry a file
     * (document, video, audio or animation). [fromMessageId] is exclusive when
     * greater than zero; pass 0 to start from the newest message. Messages are
     * returned newest first.
     */
    suspend fun fetchHistory(
        chatId: Long,
        fromMessageId: Long,
        limit: Int
    ): List<TelegramStoredFile>

    /**
     * Send a local file to [chatId] as a document with an optional caption.
     * Returns the stored file metadata extracted from the sent message.
     */
    suspend fun sendDocument(
        chatId: Long,
        localFilePath: String,
        fileName: String,
        caption: String?
    ): TelegramStoredFile
}

/** User readable text for a [TelegramSessionException]. */
fun TelegramSessionException.userFacingMessage(): String = when (this) {
    is TelegramSessionException.InvalidCredentials ->
        message ?: "Telegram API credentials are invalid"
    is TelegramSessionException.InvalidPhoneNumber ->
        message ?: "Telegram rejected this phone number"
    is TelegramSessionException.InvalidCode ->
        message ?: "The login code is incorrect or expired"
    is TelegramSessionException.InvalidPassword ->
        message ?: "The two step verification password is incorrect"
    is TelegramSessionException.QrExpired ->
        message ?: "The QR code expired. Request a new one"
    is TelegramSessionException.NotAuthorized ->
        message ?: "Not signed in to Telegram"
    is TelegramSessionException.FloodWait ->
        "Telegram asked to wait $retryAfterSeconds seconds. Try again after that"
    is TelegramSessionException.StaleFileReference ->
        "This Telegram file reference expired. Run Sync to refresh the library"
    is TelegramSessionException.StorageUnavailable ->
        message ?: "Telegram storage is unavailable"
}
