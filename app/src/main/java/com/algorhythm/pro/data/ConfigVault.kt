package com.algorhythm.pro.data

import android.content.Context
import androidx.core.content.edit
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.algorhythm.pro.BuildConfig
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object ConfigVault {

    private const val PREFS_NAME = "config_vault_prefs"
    private const val KEYSTORE = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "algorhythm_config_master_key"
    private const val ENCRYPTION_PREFIX = "enc1:"
    private const val GCM_TAG_BITS = 128
    private const val TAG = "AlgoRhythm_Vault"

    private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    private const val KEY_ACOUSTID_CLIENT_KEY = "acoustid_client_key"
    private const val KEY_TELEGRAM_BOT_TOKEN = "telegram_bot_token"
    private const val KEY_TELEGRAM_CHAT_ID = "telegram_chat_id"
    private const val KEY_VAULT_LOCK_ENABLED = "vault_lock_enabled"
    private const val KEY_BACKUP_PASSPHRASE = "backup_passphrase"
    private const val KEY_AUTO_LISTEN_ENABLED = "auto_listen_enabled"

    private val context: Context get() = com.algorhythm.pro.AlgoApplication.instance

    fun getGeminiApiKey(): String =
        readValue(KEY_GEMINI_API_KEY, BuildConfig.GEMINI_API_KEY)

    fun getAcoustidClientKey(): String =
        readValue(KEY_ACOUSTID_CLIENT_KEY, BuildConfig.ACOUSTID_CLIENT_KEY)

    fun getTelegramBotToken(): String =
        readValue(KEY_TELEGRAM_BOT_TOKEN, BuildConfig.TELEGRAM_BOT_TOKEN)

    fun getTelegramChatId(): String =
        readValue(KEY_TELEGRAM_CHAT_ID, BuildConfig.TELEGRAM_CHAT_ID)

    fun isVaultLockEnabled(): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_VAULT_LOCK_ENABLED, true)

    fun setVaultLockEnabled(enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_VAULT_LOCK_ENABLED, enabled)
        }
    }

    fun getBackupPassphrase(): String =
        readValue(KEY_BACKUP_PASSPHRASE, "")

    fun saveBackupPassphrase(passphrase: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putStoredValue(KEY_BACKUP_PASSPHRASE, passphrase.trim())
        }
    }

    fun hasBackupPassphrase(): Boolean = getBackupPassphrase().isNotBlank()

    fun getAutoListenEnabled(): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_LISTEN_ENABLED, false)

    fun saveAutoListenEnabled(enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_AUTO_LISTEN_ENABLED, enabled)
        }
    }

    fun saveTelegramChatId(chatId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putStoredValue(KEY_TELEGRAM_CHAT_ID, chatId.trim())
        }
    }

    fun isTelegramConfigured(): Boolean = !getTelegramBotToken().isPlaceholderOrBlank() &&
        !getTelegramChatId().isPlaceholderOrBlank()

    fun isAcoustidConfigured(): Boolean = !getAcoustidClientKey().isPlaceholderOrBlank()

    fun isGeminiConfigured(): Boolean = !getGeminiApiKey().isPlaceholderOrBlank()

    fun saveCredentials(
        geminiKey: String,
        acoustidKey: String,
        botToken: String,
        chatId: String
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit {
            putStoredValue(KEY_GEMINI_API_KEY, geminiKey.trim())
            putStoredValue(KEY_ACOUSTID_CLIENT_KEY, acoustidKey.trim())
            putStoredValue(KEY_TELEGRAM_BOT_TOKEN, botToken.trim())
            putStoredValue(KEY_TELEGRAM_CHAT_ID, chatId.trim())
        }
    }

    private fun android.content.SharedPreferences.Editor.putStoredValue(key: String, value: String) {
        if (value.isBlank()) {
            putString(key, "")
        } else {
            encryptIfPossible(value)?.let { putString(key, it) }
        }
    }

    private fun String.isPlaceholderOrBlank(): Boolean =
        isBlank() || startsWith("MY_") || contains("placeholder", ignoreCase = true)

    private fun readValue(key: String, fallback: String): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(key, null)
        if (stored.isNullOrBlank()) {
            return fallback.takeIf { !it.isPlaceholderOrBlank() } ?: ""
        }
        if (stored.startsWith(ENCRYPTION_PREFIX)) {
            return decrypt(stored.removePrefix(ENCRYPTION_PREFIX))
        }
        return stored
    }

    private fun encryptIfPossible(plainText: String): String? {
        if (plainText.isBlank()) return ""
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, obtainKey())
            val iv = cipher.iv
            val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val payload = ByteArray(iv.size + cipherText.size)
            iv.copyInto(payload)
            cipherText.copyInto(payload, iv.size)
            ENCRYPTION_PREFIX + Base64.encodeToString(payload, Base64.NO_WRAP)
        } catch (e: Exception) {
            android.util.Log.w(TAG, "Secure storage unavailable; value not saved")
            null
        }
    }

    private fun decrypt(encoded: String): String {
        return try {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            val iv = payload.copyOfRange(0, 12)
            val cipherText = payload.copyOfRange(12, payload.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, obtainKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
    }

    private fun obtainKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                MASTER_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}
