package com.telegramtv.serverless.mode

/**
 * How TelePlay reaches the user's media library.
 *
 * SERVER is the existing mode: the app talks to the TelePlay backend, which in
 * turn uses Telegram bot sessions. SERVERLESS embeds the Telegram client in the
 * app and needs no TelePlay server.
 *
 * The default is always SERVER so existing installs keep working.
 */
enum class AppMode(val storageValue: String, val displayName: String) {
    SERVER("server", "Server"),
    SERVERLESS("serverless", "Serverless");

    companion object {
        /**
         * Parse a value previously written by [SettingsRepository.setAppMode].
         * Unknown or missing values fall back to SERVER.
         */
        fun fromStorage(value: String?): AppMode {
            if (value == null) return SERVER
            return values().firstOrNull { it.storageValue == value } ?: SERVER
        }
    }
}
