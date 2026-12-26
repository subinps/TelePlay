package org.drinkless.tdlib

/**
 * Vendored, source shaped subset of the TDLib Java API (`org.drinkless.tdlib.TdApi`).
 *
 * Why this exists
 * ---------------
 * TDLib has no reliable official Maven Central artifact for Android native
 * libraries, so the project compiles against this hand written subset. Class
 * names, nesting and field names follow the official generated TdApi so
 * swapping in the real `TdApi.java` (plus the official `Client.java` and
 * native libraries) only requires deleting this stub package.
 *
 * Native libraries
 * ----------------
 * Build TDLib for Android and place the JNI enabled `libtdjson.so` per ABI:
 *
 *     app/src/main/jniLibs/arm64-v8a/libtdjson.so
 *     app/src/main/jniLibs/armeabi-v7a/libtdjson.so
 *     app/src/main/jniLibs/x86/libtdjson.so
 *     app/src/main/jniLibs/x86_64/libtdjson.so
 *
 * Without those libraries the app still installs and compiles; the serverless
 * session fails gracefully at runtime with a clear message.
 *
 * This stub is a compile time contract only. It performs no networking.
 */
open class TdApi {

    open class Object

    open class Function : Object()

    class Error(var code: Int = 0, var message: String = "") : Object()

    class Ok : Object()

    // ---------------------------------------------------------------------
    // Authorization
    // ---------------------------------------------------------------------

    abstract class AuthorizationState : Object()

    class AuthorizationStateWaitTdlibParameters : AuthorizationState()

    class AuthorizationStateWaitPhoneNumber : AuthorizationState()

    class AuthorizationStateWaitCode : AuthorizationState()

    class AuthorizationStateWaitPassword(
        var passwordHint: String = "",
        var hasRecoveryEmailAddress: Boolean = false,
        var recoveryEmailAddressPattern: String = ""
    ) : AuthorizationState()

    class AuthorizationStateWaitOtherDeviceConfirmation(
        var link: String = ""
    ) : AuthorizationState()

    class AuthorizationStateReady : AuthorizationState()

    class AuthorizationStateLoggingOut : AuthorizationState()

    class AuthorizationStateClosing : AuthorizationState()

    class AuthorizationStateClosed : AuthorizationState()

    class AuthenticationCodeInfo(
        var phoneNumberPrefix: String = "",
        var type: AuthenticationCodeType = AuthenticationCodeTypeTelegramMessage(),
        var nextType: AuthenticationCodeType? = null,
        var timeout: Int = 0
    ) : Object()

    abstract class AuthenticationCodeType : Object()

    class AuthenticationCodeTypeTelegramMessage(var length: Int = 0) : AuthenticationCodeType()

    class AuthenticationCodeTypeSms(var length: Int = 0) : AuthenticationCodeType()

    class AuthenticationCodeTypeCall(var length: Int = 0) : AuthenticationCodeType()

    class AuthenticationCodeTypeFlashCall(var pattern: String = "") : AuthenticationCodeType()

    // ---------------------------------------------------------------------
    // Users and chats
    // ---------------------------------------------------------------------

    class Usernames(var activeUsernames: Array<String> = emptyArray()) : Object()

    class User(
        var id: Long = 0L,
        var firstName: String = "",
        var lastName: String = "",
        var phoneNumber: String = "",
        var usernames: Usernames? = null
    ) : Object()

    abstract class ChatType : Object()

    class ChatTypePrivate(var userId: Long = 0L) : ChatType()

    class ChatTypeBasicGroup(var basicGroupId: Long = 0L) : ChatType()

    class ChatTypeSupergroup(var supergroupId: Long = 0L, var isChannel: Boolean = false) : ChatType()

    class ChatTypeSecret(var secretChatId: Int = 0, var userId: Long = 0L) : ChatType()

    class Chat(
        var id: Long = 0L,
        var type: ChatType = ChatTypePrivate(),
        var title: String = "",
        var unreadCount: Long = 0L,
        var lastMessage: Message? = null
    ) : Object()

    class Chats(
        var totalCount: Int = 0,
        var chatIds: LongArray = LongArray(0)
    ) : Object()

    // ---------------------------------------------------------------------
    // Messages
    // ---------------------------------------------------------------------

    class TextEntity(
        var offset: Int = 0,
        var length: Int = 0,
        var type: TextEntityType = TextEntityTypeBold()
    ) : Object()

    abstract class TextEntityType : Object()

    class TextEntityTypeBold : TextEntityType()

    class TextEntityTypeItalic : TextEntityType()

    class TextEntityTypeCode : TextEntityType()

    class TextEntityTypePre : TextEntityType()

    class TextEntityTypePreCode(var language: String = "") : TextEntityType()

    class TextEntityTypeTextUrl(var url: String = "") : TextEntityType()

    class TextEntityTypeUrl : TextEntityType()

    class TextEntityTypeMention : TextEntityType()

    class FormattedText(
        var text: String = "",
        var entities: Array<TextEntity>? = null
    ) : Object()

    abstract class MessageContent : Object()

    class MessageText(var text: FormattedText = FormattedText()) : MessageContent()

    class MessageDocument(
        var document: Document = Document(),
        var caption: FormattedText? = null
    ) : MessageContent()

    class MessageVideo(
        var video: Video = Video(),
        var caption: FormattedText? = null
    ) : MessageContent()

    class MessageAudio(
        var audio: Audio = Audio(),
        var caption: FormattedText? = null
    ) : MessageContent()

    class MessageAnimation(
        var animation: Animation = Animation(),
        var caption: FormattedText? = null
    ) : MessageContent()

    class MessagePhoto(
        var photo: Photo = Photo(),
        var caption: FormattedText? = null
    ) : MessageContent()

    abstract class MessageSender : Object()

    class MessageSenderUser(var userId: Long = 0L) : MessageSender()

    class MessageSenderChat(var chatId: Long = 0L) : MessageSender()

    class Message(
        var id: Long = 0L,
        var chatId: Long = 0L,
        var date: Int = 0,
        var content: MessageContent = MessageText(),
        var senderId: MessageSender? = null,
        var isOutgoing: Boolean = false,
        var isPinned: Boolean = false,
        var isChannelPost: Boolean = false,
        var canBeEdited: Boolean = false,
        var mediaAlbumId: Long = 0L,
        var editDate: Int = 0
    ) : Object()

    class Messages(
        var totalCount: Int = 0,
        var messages: Array<Message>? = null
    ) : Object()

    // ---------------------------------------------------------------------
    // Files and media
    // ---------------------------------------------------------------------

    class LocalFile(
        var path: String = "",
        var canBeDownloaded: Boolean = false,
        var isDownloadingActive: Boolean = false,
        var isDownloadingCompleted: Boolean = false,
        var downloadedPrefixSize: Long = 0L,
        var downloadedSize: Long = 0L
    ) : Object()

    class RemoteFile(
        var id: String = "",
        var uniqueId: String? = null,
        var isUploadingActive: Boolean = false,
        var isUploadingCompleted: Boolean = false,
        var uploadedSize: Long = 0L
    ) : Object()

    class File(
        var id: Int = 0,
        var size: Long = 0L,
        var expectedSize: Long = 0L,
        var local: LocalFile = LocalFile(),
        var remote: RemoteFile = RemoteFile()
    ) : Object()

    class Thumbnail(
        var file: File = File(),
        var width: Int = 0,
        var height: Int = 0
    ) : Object()

    class Document(
        var document: File = File(),
        var fileName: String = "",
        var mimeType: String = ""
    ) : Object()

    class Video(
        var video: File = File(),
        var duration: Int = 0,
        var width: Int = 0,
        var height: Int = 0,
        var fileName: String = "",
        var mimeType: String = "",
        var thumbnail: Thumbnail? = null
    ) : Object()

    class Audio(
        var audio: File = File(),
        var duration: Int = 0,
        var title: String = "",
        var performer: String = "",
        var fileName: String = "",
        var mimeType: String = ""
    ) : Object()

    class Animation(
        var animation: File = File(),
        var duration: Int = 0,
        var width: Int = 0,
        var height: Int = 0,
        var fileName: String = "",
        var mimeType: String = ""
    ) : Object()

    class PhotoSize(
        var photo: File = File(),
        var width: Int = 0,
        var height: Int = 0,
        var type: String = ""
    ) : Object()

    class Photo(var sizes: Array<PhotoSize>? = null) : Object()

    // ---------------------------------------------------------------------
    // Inputs
    // ---------------------------------------------------------------------

    abstract class InputFile : Object()

    class InputFileLocal(var path: String = "") : InputFile()

    class InputFileId(var id: Int = 0) : InputFile()

    class InputFileRemote(var id: String = "") : InputFile()

    abstract class InputMessageContent : Object()

    class InputMessageText(
        var text: FormattedText = FormattedText(),
        var disableWebPagePreview: Boolean = false,
        var clearDraft: Boolean = true
    ) : InputMessageContent()

    class InputMessageDocument(
        var document: InputFile = InputFileId(),
        var thumbnail: InputThumbnail? = null,
        var caption: FormattedText = FormattedText(),
        var disableContentTypeDetection: Boolean = true
    ) : InputMessageContent()

    class InputThumbnail(
        var thumbnail: InputFile = InputFileId(),
        var width: Int = 0,
        var height: Int = 0
    ) : Object()

    class MessageSendOptions(
        var disableNotification: Boolean = false,
        var fromBackground: Boolean = false,
        var protectContent: Boolean = false
    ) : Object()

    // ---------------------------------------------------------------------
    // Options and connection state
    // ---------------------------------------------------------------------

    abstract class OptionValue : Object()

    class OptionValueBoolean(var value: Boolean = false) : OptionValue()

    class OptionValueInteger(var value: Int = 0) : OptionValue()

    class OptionValueString(var value: String = "") : OptionValue()

    abstract class ConnectionState : Object()

    class ConnectionStateWaitingForNetwork : ConnectionState()

    class ConnectionStateConnecting : ConnectionState()

    class ConnectionStateConnectingToProxy : ConnectionState()

    class ConnectionStateUpdating : ConnectionState()

    class ConnectionStateReady : ConnectionState()

    // ---------------------------------------------------------------------
    // Updates
    // ---------------------------------------------------------------------

    abstract class Update : Object()

    class UpdateAuthorizationState(
        var authorizationState: AuthorizationState = AuthorizationStateClosed()
    ) : Update() {
        companion object {
            const val CONSTRUCTOR: Int = 0x1F2
        }
    }

    class UpdateNewMessage(
        var message: Message = Message()
    ) : Update() {
        companion object {
            const val CONSTRUCTOR: Int = 0x1F3
        }
    }

    class UpdateFile(
        var file: File = File()
    ) : Update() {
        companion object {
            const val CONSTRUCTOR: Int = 0x1F4
        }
    }

    class UpdateConnectionState(
        var state: ConnectionState = ConnectionStateConnecting()
    ) : Update() {
        companion object {
            const val CONSTRUCTOR: Int = 0x1F5
        }
    }

    // ---------------------------------------------------------------------
    // Parameters and requests
    // ---------------------------------------------------------------------

    class TdlibParameters(
        var databaseDirectory: String = "",
        var filesDirectory: String = "",
        var databaseEncryptionKey: ByteArray = ByteArray(0),
        var useFileDatabase: Boolean = true,
        var useChatInfoDatabase: Boolean = true,
        var useMessageDatabase: Boolean = true,
        var useSecretChats: Boolean = false,
        var apiId: Int = 0,
        var apiHash: String = "",
        var systemLanguageCode: String = "en",
        var deviceModel: String = "",
        var systemVersion: String = "",
        var applicationVersion: String = "",
        var enableStorageOptimizer: Boolean = false,
        var ignoreFileNames: Boolean = false
    ) : Object()

    class PhoneNumberAuthenticationSettings(
        var allowFlashCall: Boolean = false,
        var isCurrentPhoneNumber: Boolean = false,
        var allowSmsRetrieverApi: Boolean = false
    ) : Object()

    class GetAuthorizationState : Function()

    class SetTdlibParameters(var parameters: TdlibParameters = TdlibParameters()) : Function()

    class SetAuthenticationPhoneNumber(
        var phoneNumber: String = "",
        var settings: PhoneNumberAuthenticationSettings? = null
    ) : Function()

    class CheckAuthenticationCode(var code: String = "") : Function()

    class CheckAuthenticationPassword(var password: String = "") : Function()

    class RequestQrCodeAuthentication(var otherUserIds: LongArray? = null) : Function()

    class LogOut : Function()

    class Close : Function()

    class GetMe : Function()

    class GetChat(var chatId: Long = 0L) : Function()

    class GetChatHistory(
        var chatId: Long = 0L,
        var fromMessageId: Long = 0L,
        var offset: Int = 0,
        var limit: Int = 0,
        var onlyLocal: Boolean = false
    ) : Function()

    class GetMessage(var chatId: Long = 0L, var messageId: Long = 0L) : Function()

    class DownloadFile(
        var fileId: Int = 0,
        var offset: Int = 0,
        var limit: Int = 0,
        var synchronous: Boolean = false,
        var priority: Int = 1
    ) : Function()

    class CancelDownloadFile(
        var fileId: Int = 0,
        var onlyIfPending: Boolean = false
    ) : Function()

    class SendMessage(
        var chatId: Long = 0L,
        var inputMessageContent: InputMessageContent = InputMessageText()
    ) : Function()

    class SendDocument(
        var chatId: Long = 0L,
        var document: InputFile = InputFileId(),
        var thumbnail: InputThumbnail? = null,
        var caption: FormattedText = FormattedText(),
        var disableContentTypeDetection: Boolean = true,
        var options: MessageSendOptions? = null
    ) : Function()

    class SetOption(
        var name: String = "",
        var value: OptionValue = OptionValueBoolean()
    ) : Function()
}
