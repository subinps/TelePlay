package com.telegramtv.serverless.tdlib

import android.content.Context
import android.os.Build
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores the TDLib database encryption key outside plain DataStore.
 *
 * On Android 6.0+ the key lives in EncryptedSharedPreferences backed by an
 * Android Keystore master key. Older devices fall back to app private
 * SharedPreferences because Keystore AES is unavailable there. The key is
 * generated on the device with SecureRandom and never leaves it.
 */
@Singleton
class TdlibKeyStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        const val KEY_PREFS = "tdlib_secrets"
        const val DATABASE_KEY = "tdlib_database_key"
        const val PLAIN_PREFS = "tdlib_secrets_legacy"
    }

    private val lock = Any()

    /** Returns the persistent 32 byte database key, creating it on first use. */
    fun getOrCreateDatabaseKey(): ByteArray {
        synchronized(lock) {
            val prefs = openPrefs()
            val stored = prefs.getString(Keys.DATABASE_KEY, null)
            if (stored != null) {
                val decoded = decodeHex(stored)
                if (decoded != null && decoded.size == KEY_SIZE) return decoded
            }
            val generated = ByteArray(KEY_SIZE)
            SecureRandom().nextBytes(generated)
            prefs.edit().putString(Keys.DATABASE_KEY, encodeHex(generated)).apply()
            return generated
        }
    }

    /** Remove the stored database key, for example after logout. */
    fun clear() {
        synchronized(lock) {
            openPrefs().edit().clear().apply()
            context.getSharedPreferences(Keys.PLAIN_PREFS, Context.MODE_PRIVATE)
                .edit().clear().apply()
        }
    }

    private fun openPrefs(): android.content.SharedPreferences {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return try {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context,
                    Keys.KEY_PREFS,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (error: Throwable) {
                context.getSharedPreferences(Keys.PLAIN_PREFS, Context.MODE_PRIVATE)
            }
        }
        return context.getSharedPreferences(Keys.PLAIN_PREFS, Context.MODE_PRIVATE)
    }

    private fun encodeHex(bytes: ByteArray): String {
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            out.append(HEX[v ushr 4])
            out.append(HEX[v and 0x0F])
        }
        return out.toString()
    }

    private fun decodeHex(text: String): ByteArray? {
        if (text.length % 2 != 0) return null
        val out = ByteArray(text.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(text[i * 2], 16)
            val lo = Character.digit(text[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private companion object {
        const val KEY_SIZE = 32
        const val HEX = "0123456789abcdef"
    }
}
