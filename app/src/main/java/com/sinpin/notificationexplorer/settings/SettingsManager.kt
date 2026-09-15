package com.sinpin.notificationexplorer.settings

import android.content.Context
import android.content.SharedPreferences

object SettingsManager {
    private const val PREFS_NAME = "notification_explorer_settings"
    
    private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
    private const val KEY_SMS_SYNC_ENABLED = "sms_sync_enabled"
    private const val KEY_CALL_LOG_SYNC_ENABLED = "call_log_sync_enabled"

    private const val KEY_FIRST_LAUNCH = "first_launch"
    private const val KEY_IMPORTANT_KEYWORDS = "important_keywords"
    private const val KEY_IMPORTANT_BG_COLOR = "important_bg_color"
    private const val KEY_THEME_MODE = "theme_mode"

    /** Hardcoded fallback defaults — mirrors default_settings.json */
    val DEFAULT_KEYWORDS: Set<String> = setOf("sina", "amishekari", "سینا", "امیرشکاری")

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isNotificationCaptureEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_NOTIFICATIONS_ENABLED, true)
    }

    fun setNotificationCaptureEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply()
    }

    fun isSmsSyncEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_SMS_SYNC_ENABLED, true)
    }

    fun setSmsSyncEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_SMS_SYNC_ENABLED, enabled).apply()
    }

    fun isCallLogSyncEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_CALL_LOG_SYNC_ENABLED, true)
    }

    fun setCallLogSyncEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_CALL_LOG_SYNC_ENABLED, enabled).apply()
    }

    fun isFirstLaunch(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_FIRST_LAUNCH, true)
    }

    fun setFirstLaunchComplete(context: Context) {
        getPrefs(context).edit().putBoolean(KEY_FIRST_LAUNCH, false).apply()
    }

    fun getImportantKeywords(context: Context): Set<String> {
        val stored = getPrefs(context).getStringSet(KEY_IMPORTANT_KEYWORDS, null)
        // If nothing has ever been saved, return hardcoded defaults so the
        // app works correctly even if the first-launch seeding was skipped.
        return if (stored.isNullOrEmpty()) DEFAULT_KEYWORDS else stored
    }

    /**
     * Ensures default keywords are persisted to SharedPreferences if none
     * have been saved yet. Safe to call on every startup.
     */
    fun ensureDefaultKeywords(context: Context) {
        val stored = getPrefs(context).getStringSet(KEY_IMPORTANT_KEYWORDS, null)
        if (stored.isNullOrEmpty()) {
            setImportantKeywords(context, DEFAULT_KEYWORDS)
        }
    }

    fun setImportantKeywords(context: Context, keywords: Set<String>) {
        getPrefs(context).edit().putStringSet(KEY_IMPORTANT_KEYWORDS, keywords).apply()
    }

    fun getImportantBgColor(context: Context): String {
        return getPrefs(context).getString(KEY_IMPORTANT_BG_COLOR, "#FFF9C4") ?: "#FFF9C4"
    }

    fun setImportantBgColor(context: Context, colorHex: String) {
        getPrefs(context).edit().putString(KEY_IMPORTANT_BG_COLOR, colorHex).apply()
    }

    // 0 = System, 1 = Light, 2 = Dark
    fun getThemeMode(context: Context): Int {
        return getPrefs(context).getInt(KEY_THEME_MODE, 0)
    }

    fun setThemeMode(context: Context, mode: Int) {
        getPrefs(context).edit().putInt(KEY_THEME_MODE, mode).apply()
    }

    // --- Backup & Restore Helpers ---

    fun getAllSettingsAsMap(context: Context): Map<String, Any?> {
        return getPrefs(context).all
    }

    fun restoreSettingsFromMap(context: Context, map: Map<String, Any?>) {
        val editor = getPrefs(context).edit()
        for ((key, value) in map) {
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Float -> editor.putFloat(key, value)
                is Long -> editor.putLong(key, value)
                is String -> editor.putString(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                is List<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        editor.apply()
    }

    fun clearAllSettings(context: Context) {
        getPrefs(context).edit().clear().apply()
    }
}
