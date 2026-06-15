package com.example.data

import android.content.Context
import com.example.AlgoApplication
import com.example.BuildConfig

object ConfigVault {
    private const val PREFS_NAME = "config_vault_prefs"
    private const val KEY_GEMINI_API_KEY = "gemini_api_key_vault"
    private const val KEY_TELEGRAM_BOT_TOKEN = "telegram_bot_token_vault"
    private const val KEY_TELEGRAM_CHAT_ID = "telegram_chat_id_vault"
    private const val KEY_TELEGRAM_API_ID = "telegram_api_id_vault"
    private const val KEY_TELEGRAM_API_HASH = "telegram_api_hash_vault"

    private val context: Context
        get() = AlgoApplication.instance

    fun getGeminiApiKey(): String {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_GEMINI_API_KEY, null)
        return if (!saved.isNullOrBlank()) saved else BuildConfig.GEMINI_API_KEY
    }

    fun getTelegramBotToken(): String {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TELEGRAM_BOT_TOKEN, null)
        return if (!saved.isNullOrBlank()) saved else BuildConfig.TELEGRAM_BOT_TOKEN
    }

    fun getTelegramChatId(): String {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TELEGRAM_CHAT_ID, null)
        return if (!saved.isNullOrBlank()) saved else BuildConfig.TELEGRAM_CHAT_ID
    }

    fun getTelegramApiId(): String {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TELEGRAM_API_ID, null)
        return if (!saved.isNullOrBlank()) saved else BuildConfig.TELEGRAM_API_ID
    }

    fun getTelegramApiHash(): String {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TELEGRAM_API_HASH, null)
        return if (!saved.isNullOrBlank()) saved else BuildConfig.TELEGRAM_API_HASH
    }

    fun saveCredentials(
        geminiKey: String,
        botToken: String,
        chatId: String,
        apiId: String,
        apiHash: String
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_GEMINI_API_KEY, geminiKey.trim())
            .putString(KEY_TELEGRAM_BOT_TOKEN, botToken.trim())
            .putString(KEY_TELEGRAM_CHAT_ID, chatId.trim())
            .putString(KEY_TELEGRAM_API_ID, apiId.trim())
            .putString(KEY_TELEGRAM_API_HASH, apiHash.trim())
            .apply()
    }
}
