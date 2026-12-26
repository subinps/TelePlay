# TelePlay Serverless Architecture

Status: Phase 2 implementation. Phase 1 laid down the interfaces and streaming bridge; phase 2 adds the vendored TDLib API surface, the embedded session, Room library, serverless login and library UI, and the serverless player branch. This document describes the target serverless design and exactly what is implemented in this branch (`feat/serverless-tdlib`) versus what remains.

## 1. How the Android app works today

The current Android client is a thin REST client for the FastAPI backend in `backend/`. It has no direct Telegram access. Every feature below depends on the server being reachable.

| Area | Current implementation | Server dependency |
| :--- | :--- | :--- |
| Login (TV and phone) | `LoginViewModel` / `MobileLoginScreen` call `POST /api/auth/generate-code`, display a 6 digit code, then poll `POST /api/auth/verify-code` every 2 seconds for up to 5 minutes. | Backend creates the code and a Telegram bot confirms it via `/login <code>` or a deep link. |
| Session tokens | `AuthRepository` stores `access_token` and `refresh_token` in DataStore. `AuthInterceptor` adds `Authorization: Bearer ...` and refreshes on HTTP 401. | Backend issues and validates JWTs. |
| Library browse | `FilesRepository` and `FoldersRepository` call `/api/tv/browse`, `/api/files`, `/api/folders`, `/api/tv/search`. | Backend reads Postgres/SQLite rows and maps them to `FileItem`. |
| Streaming | `PlayerViewModel` builds `$serverUrl/api/stream/$fileId` with an auth header and hands it to ExoPlayer as `DefaultHttpDataSource`. Public playback uses `/api/stream/s/{hash}`. | Backend downloads chunks from Telegram via Pyrogram bot clients and re-serves them with HTTP Range support. |
| Watch progress | `FilesRepository.getWatchProgress` / `updateWatchProgress` call `/api/files/{id}/progress`. | Backend stores per-user progress. |
| Thumbnails | Coil loads `$serverUrl/api/stream/{id}/thumbnail`. | Backend extracts or serves a Telegram thumbnail. |
| Offline downloads | `FileDownloader` issues HTTP Range requests to the same stream URL and writes to public Downloads; `PlayerViewModel` prefers a matching local file in Downloads. | Backend stream endpoint again. |
| Upload | No in-app upload. Users send files to the Telegram bot, which forwards them to the storage channel and writes metadata. | Bot process with long polling and database writes. |
| Server selection | `SettingsRepository.serverUrl`, editable from the login screen and stored in DataStore. | Build default comes from `TELEGRAM_TV_SERVER_URL` in `local.properties`. |

Backend storage details that matter for the redesign:

- Files live in a private Telegram storage channel. Each `File` row stores `channel_message_id`, `file_id` (Telegram file id), size, mime type, duration, dimensions, thumbnail id.
- Folders are hierarchical rows (`parent_id`) and exist only in the server database.
- Streaming chunks are 1 MB aligned ranges fetched with `stream_media` from one or more bot sessions. Multiple helper bot tokens increase throughput but each bot needs its own access to the channel.

## 2. Target serverless architecture

No TelePlay server is required. The APK embeds TDLib (Telegram Database Library) and talks to Telegram directly using the user's own Telegram account. Credentials are never bundled: the user enters their own API ID and API hash from `my.telegram.org`, stored locally.

```
+------------------------------------------------------------------+
| TelePlay APK                                                     |
|                                                                  |
|  Compose UI (TV + phone)                                         |
|      |                                                           |
|      v                                                           |
|  AppMode switch (Server | Serverless)                            |
|      |                         |                                 |
|      | server                 | serverless                       |
|      v                         v                                 |
|  Retrofit + JWT        TelegramSession (TDLib)                   |
|  (existing backend)     |          |                            |
|                         |          +--> private storage channel |
|                         |          +--> Saved Messages          |
|                         v                                        |
|                    Local library DB (files, folders, progress)   |
|                         ^                                        |
|                         |                                        |
|  ExoPlayer <-- TelegramDataSource (byte range to TDLib chunks)   |
|  Coil <------- local thumbnail cache                             |
+------------------------------------------------------------------+
                              |
                              v
                     Telegram cloud (MTProto)
```

### 2.1 Embedded TDLib

- TDLib is added as native `.so` libraries plus a thin JNI wrapper (or an existing maintained Kotlin/Java binding). It is initialized with the user supplied `api_id` and `api_hash` and a local database directory inside app private storage.
- The session database directory is encrypted with a TDLib database encryption key that the app stores in Android Keystore backed encrypted preferences, not in plain DataStore.
- One TDLib client handles login, library sync, upload and download/streaming. TDLib multiplexes requests over one connection; download requests can be parallelized at the request level without multiple bots.
- TDLib parameters: set `connection_retry_delay`, `use_pfile`, and a dedicated download directory for temporary chunks. Streaming should use `download_file` with `offset` and `limit`, or `readFile` local chunks after a `download_file` prefix is available. Both paths are wrapped behind `TelegramChunkReader`.

### 2.2 Login flows

Phone (mobile and optionally TV with a remote friendly keyboard):

1. User opens Serverless mode and enters API ID and API hash. Validation requires a positive integer ID and a 32 character hexadecimal hash.
2. `TelegramSession.submitPhoneNumber` triggers TDLib `setAuthenticationPhoneNumber`.
3. TDLib moves to `authorizationStateWaitCode`. User enters the code received in Telegram or SMS. `submitCode` answers with `checkAuthenticationCode`.
4. If two step verification is enabled, TDLib moves to `authorizationStateWaitPassword`. `submitPassword` answers with `checkAuthenticationPassword`.
5. Reaching `authorizationStateReady` exposes the user profile and the library sync starts.

TV QR login:

1. TV calls `requestQrLogin` which maps to TDLib `requestQrCodeAuthentication`.
2. TDLib returns `authenticationStateWaitOtherDeviceConfirmation` with a `tg://login?token=...` link. The app renders that link as a QR code and shows the fallback link text.
3. The user scans the QR with the Telegram app on their phone and confirms.
4. The app polls the auth state flow until `Ready`.
5. QR tokens expire; the session requests a fresh token and updates the flow.

Security notes for login:

- Logging a TV into the user's personal Telegram account grants the APK that account's full API access. UI copy must say so before login. A future stronger model is a dedicated Telegram account that only owns the storage channel, but that is still an account login.
- Logout must call TDLib `logOut` and then `destroy` and delete the local session directory and encrypted preferences.
- Never hardcode an API ID, API hash, bot token or phone number in source. The repository only ships blank fields and tests use fake values.

### 2.3 Storage channel as the library

Two supported storage layouts, selected in settings later:

- Saved Messages (own user chat): simplest, works immediately with the user's account. Chat id is the user's own id. Metadata mapping is positional per message.
- Private storage channel owned by the user's account: better for a large library and for export/import between devices. The user creates a channel and the app stores its chat id locally. This mirrors the current backend's storage channel without a bot.

Library indexing:

- `syncFromTelegram` walks history of the storage chat in pages using TDLib `getChatHistory` from the newest message backward.
- Every media or document message becomes or updates a row in the local library. The local primary key is a local `Long` id; the Telegram identity is `TelegramFileRef(chatId, messageId, telegramFileId, sizeBytes, fileName, mimeType, durationSeconds)`.
- File captions can carry lightweight metadata, for example a JSON line with folder path, so a new device can rebuild the folder tree from the channel alone. Plain file names remain the fallback.
- Folders, renames and moves live in the local database first. When the user opts in to sync, the app writes a metadata message to a designated metadata topic or Saved Messages so another device can replay it. Without that sync, a reinstall rebuilds a flat library from the channel history.
- Deduplication key is `(telegramFileId, sizeBytes)` or message identity. Updated files replace stale rows.

Local database tables (Room or SQLDelight, not added yet):

- `serverless_files`: local id, chat id, message id, telegram file id, name, size, mime, type, duration, width, height, thumbnail file id, folder id, added and updated timestamps.
- `serverless_folders`: local id, parent id, name, timestamps.
- `watch_progress`: file id, position seconds, duration seconds, completed, updated timestamp.
- `sync_state`: storage chat id, last scanned message id, last sync timestamp.

### 2.4 Streaming with ExoPlayer and Telegram chunks

ExoPlayer already supports custom `DataSource` implementations. The serverless path replaces `DefaultHttpDataSource` with `TelegramDataSource`:

1. A library item is addressed with `telegram://file/<localId>`.
2. `TelegramDataSource.open(dataSpec)` resolves the local id to a `TelegramMediaLocation` (`telegramFileId`, `sizeBytes`) and records the requested byte position and length. A Range request from ExoPlayer is just `dataSpec.position` plus `dataSpec.length`.
3. `read(buffer, offset, length)` copies bytes out of a cache of aligned 1 MiB chunks. Missing chunks are fetched with `TelegramChunkReader.readChunk(telegramFileId, alignedOffset, 1 MiB)`.
4. Chunk offsets are aligned to 4096 bytes as TDLib requires. The data source trims the leading bytes of the first chunk when playback starts mid chunk.
5. Seeking is simply a new `dataSpec.position`. ExoPlayer resolves the container index and requests the needed byte range. For MP4 with `moov` at the end, ExoPlayer seeks near the tail; for Matroska it reads cues, which may be at the end of large files.
6. `TelegramChunkCache` keeps a small LRU of chunks. Sequential playback benefits from readahead prefetch of the next chunk in a later phase.
7. Reads run on ExoPlayer's loader thread and bridge to suspend TDLib calls with `runBlocking(Dispatchers.IO)`. Failures are surfaced as `IOException` so ExoPlayer's retry logic applies.

Known limits of chunk streaming:

- Each chunk request is a Telegram network round trip and is subject to FloodWait and per account download limits. A cache miss on seek is visibly slower than a local file.
- TDLib file ids can be reissued. If streaming or upload fails with a stale file reference, the implementation must refresh the message and update the stored file id.
- Very large MKV files (multi GB with cues at the end) need multiple random reads before first frame. The cache and readahead must be sized per device memory.

### 2.5 Upload from the app

- User picks a file with the system picker. The app copies or streams it to a temporary path in app cache so it has a stable name and mime type.
- `TelegramSession` exposes upload through TDLib `sendDocument` or `sendVideo` to the storage chat, using `InputFile` with a local path. TDLib emits update events for upload progress.
- The local database row is inserted after Telegram returns the sent message, capturing chat id, message id, file id, size and dimensions. Optionally a metadata caption is attached for cross device rebuilds.
- Android 13+ uses `READ_MEDIA_VIDEO` / `READ_MEDIA_AUDIO` or the Storage Access Framework; the manifest already declares media permissions. The upload screen should copy to app cache and release the content URI early.

### 2.6 Sync via private channel or Saved Messages

- Telegram is the durable store; the local database is a rebuildable cache.
- Sync pulls channel history and reconciles rows. Sync pushes small metadata messages (JSON in a caption or document) for folder changes, renames, moves, deletes and watch progress markers.
- Two devices logged into the same account converge by replaying metadata messages in message id order, or by a last writer wins rule using timestamps.
- Using Saved Messages keeps sync private. Using a shared private channel lets multiple accounts share a library later, but each account still needs access to the channel.

## 3. What is lost compared with server mode

| Existing capability | Serverless impact |
| :--- | :--- |
| Telegram bot flow and bot commands | Gone. No `/login`, `/file`, `/folders`, bot uploads or inline buttons. All operations happen in the app. |
| Multi-user isolation | Gone as a built in feature. One Telegram account per device session. Multiple people can use the same TV by logging into their own account, but there is no server side user table. |
| Public links `/api/stream/s/{hash}` | Not available. Sharing requires forwarding the Telegram message or sharing the file manually. A local share intent can send a file but not a public URL. |
| Multi-bot parallel download | Replaced by a single TDLib account fetching parallel ranges. Throughput may be lower than several helper bots and is bounded by Telegram account limits. |
| Web app | Not usable without the backend. Server mode keeps it. |
| Central watch progress | Only local. Cross device sync requires the metadata message mechanism above. |
| Server side thumbnail endpoint | Replaced by local thumbnail extraction (`MediaMetadataRetriever`) or Telegram thumbnail files cached on disk. |
| `AUTH_USERS` whitelist and JWT auth | No shared secret. Access control is the Telegram login itself. |
| Simple server URL configuration | Replaced by Telegram API credentials, phone or QR login and optional storage chat setup. |

## 4. Risks and mitigations

- APK size: TDLib native libraries add tens of MB. The current Gradle config already splits by ABI. Recommended: ship `arm64-v8a` and `armeabi-v7a` split APKs for phones and TV, keep x86 only for debug emulators, and use an App Bundle for Play distribution. Measure the release APK after adding TDLib before committing to a universal APK.
- ARM TV builds: most Android TV boxes and TVs are `arm64-v8a` or `armeabi-v7a`. Some cheap devices are 32 bit only. TDLib must be compiled for both, and release CI must build both splits. Test on a real ARM TV, not only an emulator.
- Large MKV seeking: cues at the end and long GOPs can make the first seek slow because each miss is a network round trip. Mitigate with a larger chunk cache, prefetch of adjacent chunks, and honest buffering UI. Do not claim instant seeking until measured on real files.
- Telegram account limits: FloodWait, file size caps (2 GB standard, up to 4 GB for Premium accounts), active session limits and download rate limits. Implement retry with backoff from `TelegramSession` exceptions and surface cooldowns. Avoid background scraping loops that could risk account restrictions.
- Session security: the TDLib session can control the user's Telegram account. Store the database key in Android Keystore backed storage, never log auth codes, passwords or hashes, and wipe on logout.
- Migration from server mode: users with an existing backend library need the server running once to export metadata, or the app must index the storage channel directly if the same account has access. Document this clearly.
- Build complexity: adding TDLib requires NDK compatible prebuilt binaries or a maintained wrapper artifact, which is a larger binary and supply chain decision. Pin versions and checksums.

## 4.1 Phase 2 implementation in this branch

Added on top of phase 1:

- TDLib Java API surface in `app/src/main/java/org/drinkless/tdlib/` (`TdApi.kt`, `Client.kt`). No reliable official Maven artifact was available for Android native binaries, so the shape of the official generated Java API is vendored as a compile time contract. `TdlibNative` checks `System.loadLibrary("tdjson")`; when the native library is absent the session moves to `TelegramAuthState.Failed` with a clear message instead of crashing.
- `com.telegramtv.serverless.tdlib.TdlibTelegramSession`: `TelegramSession` implementation with `initialize`, phone, code, password, QR request and refresh, `readFileRange` (4096 aligned `DownloadFile` plus local prefix read), `fetchHistory`, `sendDocument`, `resolveFileId`, `logout` and `destroy`. FloodWait, code, password, file reference and auth errors map to `TelegramSessionException` subtypes. The TDLib database key lives in `EncryptedSharedPreferences` through `TdlibKeyStore` (private prefs fallback below Android 6).
- Room schema in `com.telegramtv.serverless.library.db`: `serverless_files`, `serverless_folders`, `watch_progress`, `sync_state` with DAOs and `TelePlayServerlessDatabase`.
- `RoomServerlessLibraryRepository`: list, search, continue watching, recently added, progress, folders, forget, paged `syncFromTelegram` with `tp-folder:` caption hints, and `uploadFile` through `sendDocument`.
- Hilt wiring: `ServerlessModule` binds session, repository, chunk reader (`TdlibChunkReader`) and media locator (`RepositoryMediaLocator`); `ServerlessCacheModule` provides one shared `TelegramChunkCache`.
- TV UI in `com.telegramtv.ui.serverless`: `ServerlessLoginScreen` (QR primary with phone plus code fallback, API credentials step), `ServerlessHomeScreen` (sync, upload via document picker, continue watching, folders, files), `ServerlessDetailsScreen`, `ServerlessSettingsScreen`, `TelegramQrCode` (ZXing core).
- Mobile UI: `ServerlessMobileLoginScreen` (phone number, OTP, two step password and QR alternative), `ServerlessMobileHomeScreen` (continue watching, recent, folders, upload FAB), with `MobileStartViewModel` choosing the route from `AppMode`.
- Navigation branches on `AppMode`: TV `NavGraph` starts at serverless login when the mode is SERVERLESS and recreates on a mode switch; mobile `MobileScaffold` resolves the start route through `MobileStartViewModel`; server mode routes are unchanged.
- `PlayerViewModel` branches on `AppMode`: serverless resolves the local Room row, keeps the Downloads preference and otherwise streams `telegram://file/<id>` through `TelegramDataSource.Factory`; progress is stored in Room instead of the backend.
- Dependencies added to `app/build.gradle.kts`: Room 2.6.1 (runtime, ktx, compiler kapt), ZXing core 3.5.3.

### Native TDLib libraries

The app compiles and installs without native TDLib. For a working embedded session, build TDLib for Android with JNI enabled and place the libraries per ABI:

```
app/src/main/jniLibs/arm64-v8a/libtdjson.so
app/src/main/jniLibs/armeabi-v7a/libtdjson.so
app/src/main/jniLibs/x86/libtdjson.so
app/src/main/jniLibs/x86_64/libtdjson.so
```

The vendored `Client.kt` declares `nativeClientCreate`, `nativeClientSend`, `nativeClientExecute`, `nativeClientDestroy` and `nativeClientReceive` as JNI entry points on `libtdjson.so`. A stock TDLib build does not export these JNI symbols (it exposes a C JSON API and a separate Java JNI wrapper with different class layout), so a real build needs either a matching JNI shim or swapping the vendored package for the official generated `Client.java` and `TdApi.java` and adapting `TdlibTelegramSession` to `Client.create(updateHandler, defaultHandler, eventIds)` and the polling loop. Until then the serverless login surfaces the missing-library message from `TdlibNative.unavailableMessage()`.

## 5. Phase 1 implementation in this branch

Phase 1 status (all still present):

- `com.telegramtv.serverless.mode.AppMode`: explicit `SERVER` and `SERVERLESS` values. `SettingsRepository` persists the mode; `SettingsViewModel` and `SettingsScreen` expose a mode selector. Default stays `SERVER`, so existing behavior is unchanged.
- `com.telegramtv.serverless.auth`: `TelegramSession` interface, auth state model and user profile. No TDLib dependency yet.
- `com.telegramtv.serverless.library`: `ServerlessLibraryRepository` interface plus local models (`ServerlessFile`, `ServerlessFolder`, `TelegramFileRef`, `LocalWatchProgress`, upload and sync result types).
- `com.telegramtv.serverless.streaming`: `TelegramChunkReader`, `TelegramMediaLocator`, `TelegramChunkCache`, `TelegramDataSource` (Media3 `BaseDataSource`), `TelegramDataSourceFactory`, and the `telegram://file/<localId>` URI builder. This is the real range to chunk bridge and is unit testable with a fake reader.
- `com.telegramtv.serverless.settings`: `ServerlessSettingsRepository` (DataStore backed, no default credentials), `TelegramApiCredentialsValidator` (API ID and 32 hex hash validation) and `ServerlessSettingsViewModel` for the API ID and hash entry UI in `SettingsScreen`.

Not implemented yet (explicitly out of phase 1):

- No TDLib binary or JNI wrapper dependency, so `TelegramSession` has no working implementation.
- No Room or SQLDelight schema and no local database implementation of `ServerlessLibraryRepository`.
- No storage channel sync, upload, thumbnail or serverless login screen. Login still uses the backend; the serverless credential fields only save validated values locally.
- No serverless player wiring. `PlayerViewModel` still streams from the configured server URL.

## 6. Remaining gaps and next steps to a testable APK

1. Native TDLib is not bundled. The vendored API stub compiles, but a real build must either add `libtdjson.so` per ABI with a JNI shim matching `Client.kt` or replace the stub package with the official generated `Client.java`, `TdApi.java` and native libraries. Verify `arm64-v8a` and `armeabi-v7a` splits and measure the release APK size.
2. No Gradle, JDK or Android SDK was available in the authoring environment, so the code has not been compiled or run. Run `./gradlew :app:assembleDebug` and `./gradlew :app:testDebugUnitTest` first.
3. Storage chat selection: only Saved Messages (the user's own id) and an explicit `storageChatId` value are supported. There is no chat picker yet.
4. Thumbnails are not fetched from `thumbnailFileId`; the library cards use type icons.
5. Folder placement survives sync only through the `tp-folder:` caption convention; uploads do not write a `tp-folder:` caption yet.
6. `readFileRange` uses TDLib `DownloadFile` offsets capped at `Int.MAX_VALUE` (2 GB). Files at or above that boundary need chunked range handling.
7. Cross device progress and metadata sync beyond the caption hint are not implemented. Test on a physical TV and phone with a small MP4, a large MKV and a 2 GB file, and measure cold start, seek latency and memory.
