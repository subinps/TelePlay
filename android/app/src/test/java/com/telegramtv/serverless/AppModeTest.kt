package com.telegramtv.serverless

import com.telegramtv.serverless.auth.TelegramApiCredentials
import com.telegramtv.serverless.mode.AppMode
import com.telegramtv.serverless.settings.TelegramApiCredentialsValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppModeTest {

    @Test
    fun missingValueFallsBackToServer() {
        assertEquals(AppMode.SERVER, AppMode.fromStorage(null))
    }

    @Test
    fun unknownValueFallsBackToServer() {
        assertEquals(AppMode.SERVER, AppMode.fromStorage("something-else"))
    }

    @Test
    fun storedValuesRoundTrip() {
        assertEquals(AppMode.SERVER, AppMode.fromStorage(AppMode.SERVER.storageValue))
        assertEquals(AppMode.SERVERLESS, AppMode.fromStorage(AppMode.SERVERLESS.storageValue))
    }

    @Test
    fun credentialsNeedPositiveIdAnd32HexHash() {
        val good = TelegramApiCredentials(12345, "0123456789abcdef0123456789abcdef")
        assertTrue(good.isUsable)

        assertFalse(good.copy(apiId = 0).isUsable)
        assertFalse(good.copy(apiHash = "short").isUsable)
        assertFalse(good.copy(apiHash = "z".repeat(32)).isUsable)
    }

    @Test
    fun validatorAcceptsValidPairAndLowercasesHash() {
        val result = TelegramApiCredentialsValidator.validate(
            apiIdText = " 1234567 ",
            apiHashText = "ABCDEF0123456789ABCDEF0123456789"
        )
        assertTrue(result.isSuccess)
        val credentials = result.getOrThrow()
        assertEquals(1234567, credentials.apiId)
        assertEquals("abcdef0123456789abcdef0123456789", credentials.apiHash)
    }

    @Test
    fun validatorRejectsBadInputs() {
        assertTrue(TelegramApiCredentialsValidator.validate("", "a".repeat(32)).isFailure)
        assertTrue(TelegramApiCredentialsValidator.validate("abc", "a".repeat(32)).isFailure)
        assertTrue(TelegramApiCredentialsValidator.validate("0", "a".repeat(32)).isFailure)
        assertTrue(TelegramApiCredentialsValidator.validate("-5", "a".repeat(32)).isFailure)
        assertTrue(TelegramApiCredentialsValidator.validate("123", "a".repeat(31)).isFailure)
        assertTrue(TelegramApiCredentialsValidator.validate("123", "g".repeat(32)).isFailure)
    }
}
