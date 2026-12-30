package com.yagay.common

import android.content.SharedPreferences

/** Consumer-owned panel preference keys; defaults match the historical settings panel. */
data class YCommonPanelKeys @JvmOverloads constructor(
    val height: String = "panel_height",
    val remember: String = "panel_remember_height",
    val mode: String = "panel_mode",
    val outside: String = "panel_outside_dismiss",
    val dim: String = "panel_dim",
    val drag: String = "panel_drag"
) {
    fun matches(key: String?): Boolean =
        key == null || key == height || key == remember || key == mode ||
            key == outside || key == dim || key == drag
}

/** Pure panel preference policy shared by Compose panels and host settings. */
object YCommonPanelPreferences {
    const val MIN_PERCENT = 30
    const val MAX_PERCENT = 100
    const val DEFAULT_PERCENT = 90
    const val DEFAULT_DIM = 40
    const val MAX_DIM = 80
    const val MODE_BOTTOM = 0
    const val MODE_CENTER = 1
    const val MODE_FULL = 2

    private fun safeInt(prefs: SharedPreferences, key: String, fallback: Int): Int =
        runCatching { prefs.getInt(key, fallback) }.getOrDefault(fallback)

    private fun safeBoolean(prefs: SharedPreferences, key: String, fallback: Boolean): Boolean =
        runCatching { prefs.getBoolean(key, fallback) }.getOrDefault(fallback)

    @JvmStatic
    fun defaultHeight(modulePrefs: SharedPreferences, keys: YCommonPanelKeys = YCommonPanelKeys()): Int =
        safeInt(modulePrefs, keys.height, DEFAULT_PERCENT).coerceIn(MIN_PERCENT, MAX_PERCENT)

    @JvmStatic
    fun rememberHeight(modulePrefs: SharedPreferences, keys: YCommonPanelKeys = YCommonPanelKeys()): Boolean =
        safeBoolean(modulePrefs, keys.remember, true)

    @JvmStatic
    fun heightPercent(modulePrefs: SharedPreferences, localPrefs: SharedPreferences, keys: YCommonPanelKeys = YCommonPanelKeys()): Int {
        val defaultHeight = defaultHeight(modulePrefs, keys)
        val remembered = rememberHeight(modulePrefs, keys) && safeInt(localPrefs, "last_default", -1) == defaultHeight
        return if (remembered) safeInt(localPrefs, "last_height", defaultHeight).coerceIn(MIN_PERCENT, MAX_PERCENT)
        else defaultHeight
    }

    @JvmStatic
    fun mode(modulePrefs: SharedPreferences, keys: YCommonPanelKeys = YCommonPanelKeys()): Int =
        safeInt(modulePrefs, keys.mode, MODE_BOTTOM).coerceIn(MODE_BOTTOM, MODE_FULL)

    @JvmStatic
    fun outsideDismiss(modulePrefs: SharedPreferences, keys: YCommonPanelKeys = YCommonPanelKeys()): Boolean =
        safeBoolean(modulePrefs, keys.outside, true)

    @JvmStatic
    fun dimPercent(modulePrefs: SharedPreferences, keys: YCommonPanelKeys = YCommonPanelKeys()): Int =
        safeInt(modulePrefs, keys.dim, DEFAULT_DIM).coerceIn(0, MAX_DIM)

    @JvmStatic
    fun dragEnabled(modulePrefs: SharedPreferences, keys: YCommonPanelKeys = YCommonPanelKeys()): Boolean =
        safeBoolean(modulePrefs, keys.drag, true)

    @JvmStatic
    fun fullHeight(mode: Int, imeVisible: Boolean): Boolean = mode == MODE_FULL || imeVisible

    @JvmStatic
    fun saveDraggedHeight(localPrefs: SharedPreferences, defaultHeight: Int, percent: Int) {
        localPrefs.edit()
            .putInt("last_height", percent.coerceIn(MIN_PERCENT, MAX_PERCENT))
            .putInt("last_default", defaultHeight)
            .apply()
    }

    @JvmStatic
    fun clearRemembered(localPrefs: SharedPreferences) {
        localPrefs.edit().remove("last_height").remove("last_default").apply()
    }
}
