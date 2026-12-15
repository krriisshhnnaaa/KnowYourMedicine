package com.example.knowyourmedicine.gemini

import android.content.Context
import com.example.knowyourmedicine.BuildConfig

/**
 * Stores and retrieves the Gemini API key, preferring a user-entered key in
 * [android.content.SharedPreferences] and falling back to [BuildConfig.GEMINI_API_KEY].
 */
class ApiKeyStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getApiKey(): String {
        val saved = prefs.getString(KEY_GEMINI_API, "")?.trim().orEmpty()
        return saved.ifBlank { BuildConfig.GEMINI_API_KEY.trim() }
    }

    fun saveApiKey(apiKey: String) {
        prefs.edit().putString(KEY_GEMINI_API, apiKey.trim()).apply()
    }

    fun hasCustomKey(): Boolean =
        !prefs.getString(KEY_GEMINI_API, "").isNullOrBlank()

    companion object {
        private const val PREFS_NAME = "know_your_medicine_settings"
        private const val KEY_GEMINI_API = "gemini_api_key"
    }
}
