package org.drinkless.tdlib

/**
 * Vendored minimal JNI bridge matching the shape of the official TDLib
 * `org.drinkless.tdlib.Client` class.
 *
 * The native methods below are the entry points exported by a JNI enabled
 * TDLib build (see `docs/SERVERLESS.md`, "Embedded TDLib"). They are only
 * linked when `libtdjson.so` (or the TDLib JNI library) is loaded at runtime.
 * Callers must check availability first; see
 * `com.telegramtv.serverless.tdlib.TdlibNative`.
 *
 * When official TDLib binaries are added, replace this file and [TdApi] with
 * the generated `Client.java` and `TdApi.java` from the TDLib repository at the
 * same version, then adapt `TdlibTelegramSession` to the official
 * `Client.create(updateHandler, defaultHandler, eventIds)` factory.
 */
class Client private constructor(
    private val updateHandler: ResultHandler?
) {
    private var nativeClientId: Long = nativeClientCreate()

    /** Send a request and get its response (or [TdApi.Error]) through [resultHandler]. */
    fun send(query: TdApi.Function, resultHandler: ResultHandler) {
        nativeClientSend(nativeClientId, query, resultHandler)
    }

    /** Execute a synchronous request. */
    fun execute(query: TdApi.Function): TdApi.Object = nativeClientExecute(query)

    /** Stop the client and release its native resources. */
    fun close() {
        if (nativeClientId != 0L) {
            nativeClientDestroy(nativeClientId)
            nativeClientId = 0L
        }
    }

    /** Deliver one update received from native code to the update handler. */
    fun dispatchUpdate(update: TdApi.Update) {
        updateHandler?.onResult(update)
    }

    fun interface ResultHandler {
        fun onResult(obj: TdApi.Object)
    }

    companion object {
        /** Create a client whose updates are delivered to [updateHandler]. */
        @JvmStatic
        fun create(updateHandler: ResultHandler?): Client = Client(updateHandler)

        /**
         * Receive one update or response, waiting up to [timeoutSeconds].
         * Notifications are dispatched to [dispatchUpdate] for the client.
         */
        @JvmStatic
        external fun nativeClientReceive(timeoutSeconds: Double): TdApi.Object?

        @JvmStatic
        private external fun nativeClientCreate(): Long

        @JvmStatic
        private external fun nativeClientSend(
            clientId: Long,
            function: TdApi.Function,
            resultHandler: ResultHandler
        )

        @JvmStatic
        private external fun nativeClientExecute(function: TdApi.Function): TdApi.Object

        @JvmStatic
        private external fun nativeClientDestroy(clientId: Long)
    }
}
