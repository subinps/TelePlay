package com.telegramtv.serverless.tdlib

/**
 * Reports whether the native TDLib libraries are packaged in this build.
 *
 * The app compiles without native libraries. When they are absent the session
 * reports a clear message instead of crashing with UnsatisfiedLinkError.
 *
 * Placement for real binaries (per ABI split):
 *
 *     app/src/main/jniLibs/arm64-v8a/libtdjson.so
 *     app/src/main/jniLibs/armeabi-v7a/libtdjson.so
 *     app/src/main/jniLibs/x86/libtdjson.so
 *     app/src/main/jniLibs/x86_64/libtdjson.so
 */
object TdlibNative {

    private const val LIBRARY_NAME = "tdjson"

    @Volatile
    private var loaded: Boolean = false

    @Volatile
    private var loadError: String? = null

    /** True when the native library could be loaded on this device. */
    @Synchronized
    fun ensureLoaded(): Boolean {
        if (loaded) return true
        if (loadError != null) return false
        return try {
            System.loadLibrary(LIBRARY_NAME)
            loaded = true
            true
        } catch (error: Throwable) {
            loadError = error.message ?: error.javaClass.simpleName
            false
        }
    }

    /** True once [ensureLoaded] succeeded. */
    val isAvailable: Boolean
        get() = loaded

    /** User readable explanation shown when the engine cannot start. */
    fun unavailableMessage(): String {
        return "Telegram engine is not available in this build. " +
            "Native TDLib libraries (libtdjson.so) are missing for this device. " +
            "See docs/SERVERLESS.md for how to add them under app/src/main/jniLibs/. " +
            "Loader detail: ${loadError ?: "library was not loaded"}"
    }
}
