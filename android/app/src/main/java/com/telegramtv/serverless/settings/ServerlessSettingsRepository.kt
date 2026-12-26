package com.telegramtv.serverless.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.telegramtv.serverless.auth.TelegramApiCredentials
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.serverlessDataStore: DataStore<Preferences> by preferencesDataStore(name = "serverless_settings")

/**
 * Stores the user's Telegram API credentials and optional storage chat id.
 *
 * There are no built in credentials: both the API ID and the API hash start
 * empty and must be entered by the user from my.telegram.org. Values stay in
 * app private DataStore. The API hash is user supplied at runtime; the TDLib
 * database encryption key lives separately in Keystore backed storage through
 * `TdlibKeyStore`.
 */
@Singleton
class ServerlessSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val API_ID = intPreferencesKey("telegram_api_id")
        val API_HASH = stringPreferencesKey("telegram_api_hash")
        val STORAGE_CHAT_ID = stringPreferencesKey("storage_chat_id")
        val STORAGE_CHAT_TITLE = stringPreferencesKey("storage_chat_title")
    }

    val apiId: Flow<Int> = context.serverlessDataStore.data.map { it[Keys.API_ID] ?: 0 }

    val apiHash: Flow<String> = context.serverlessDataStore.data.map { it[Keys.API_HASH] ?: "" }

    val credentials: Flow<TelegramApiCredentials> = context.serverlessDataStore.data.map { prefs ->
        TelegramApiCredentials(
            apiId = prefs[Keys.API_ID] ?: 0,
            apiHash = prefs[Keys.API_HASH] ?: ""
        )
    }

    /** True when both values are stored and pass shape validation. */
    val hasUsableCredentials: Flow<Boolean> = credentials.map { it.isUsable }

    /**
     * Selected storage chat. 0 means "not chosen yet", which the app treats as
     * Saved Messages (the user's own chat).
     */
    val storageChatId: Flow<Long> = context.serverlessDataStore.data.map { prefs ->
        prefs[Keys.STORAGE_CHAT_ID]?.toLongOrNull() ?: 0L
    }

    val storageChatTitle: Flow<String> = context.serverlessDataStore.data.map { prefs ->
        prefs[Keys.STORAGE_CHAT_TITLE] ?: ""
    }

    suspend fun getCredentials(): TelegramApiCredentials {
        return credentials.first()
    }

    /**
     * Validate and persist credentials. Returns null on success or a user
     * facing message describing the invalid field.
     */
    suspend fun saveCredentials(apiIdText: String, apiHashText: String): String? {
        return TelegramApiCredentialsValidator.validate(apiIdText, apiHashText).fold(
            onSuccess = { credentials ->
                context.serverlessDataStore.edit { prefs ->
                    prefs[Keys.API_ID] = credentials.apiId
                    prefs[Keys.API_HASH] = credentials.apiHash
                }
                null
            },
            onFailure = { error -> error.message ?: "Invalid Telegram API credentials" }
        )
    }

    suspend fun setStorageChat(chatId: Long, title: String) {
        context.serverlessDataStore.edit { prefs ->
            if (chatId == 0L) {
                prefs.remove(Keys.STORAGE_CHAT_ID)
                prefs.remove(Keys.STORAGE_CHAT_TITLE)
            } else {
                prefs[Keys.STORAGE_CHAT_ID] = chatId.toString()
                prefs[Keys.STORAGE_CHAT_TITLE] = title
            }
        }
    }

    /** Remove credentials and storage chat selection, for example on full reset. */
    suspend fun clear() {
        context.serverlessDataStore.edit { prefs ->
            prefs.remove(Keys.API_ID)
            prefs.remove(Keys.API_HASH)
            prefs.remove(Keys.STORAGE_CHAT_ID)
            prefs.remove(Keys.STORAGE_CHAT_TITLE)
        }
    }
}
