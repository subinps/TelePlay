package com.telegramtv.serverless.settings

import com.telegramtv.serverless.auth.TelegramApiCredentials

/**
 * Pure validation of the Telegram API credentials a user enters.
 *
 * Kept free of Android types so it can be unit tested on the JVM.
 */
object TelegramApiCredentialsValidator {

    /** Maximum length accepted for the API ID input, a sanity bound. */
    private const val MAX_API_ID = 9_999_999_999L

    /**
     * Parse and validate the two text fields. Returns either the normalized
     * credentials (hash lowercased) or a user facing error message.
     */
    fun validate(apiIdText: String, apiHashText: String): Result<TelegramApiCredentials> {
        val idText = apiIdText.trim()
        val hashText = apiHashText.trim()

        if (idText.isEmpty()) {
            return Result.failure(IllegalArgumentException("API ID is required"))
        }
        val idValue = idText.toLongOrNull()
            ?: return Result.failure(IllegalArgumentException("API ID must be a number from my.telegram.org"))
        if (idValue <= 0) {
            return Result.failure(IllegalArgumentException("API ID must be a positive number"))
        }
        if (idValue > MAX_API_ID) {
            return Result.failure(IllegalArgumentException("API ID is too large"))
        }

        if (hashText.isEmpty()) {
            return Result.failure(IllegalArgumentException("API hash is required"))
        }
        if (hashText.length != 32) {
            return Result.failure(IllegalArgumentException("API hash must be 32 characters"))
        }
        if (!hashText.all { it in "0123456789abcdefABCDEF" }) {
            return Result.failure(IllegalArgumentException("API hash must contain only hexadecimal characters 0-9 and a-f"))
        }

        return Result.success(TelegramApiCredentials(idValue.toInt(), hashText.lowercase()))
    }
}
