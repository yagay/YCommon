package com.yagay.common

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakePrefs : SharedPreferences {
    private val values = linkedMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = LinkedHashMap(values)
    override fun getString(key: String, defValue: String?): String? = values[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? =
        (values[key] as? Set<String>)?.toMutableSet() ?: defValues
    override fun getInt(key: String, defValue: Int): Int = values[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
    override fun contains(key: String): Boolean = values.containsKey(key)
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = linkedMapOf<String, Any?>()
        private val removed = linkedSetOf<String>()
        private var clear = false
        override fun putString(key: String, value: String?): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor =
            apply { pending[key] = values?.toSet() }
        override fun putInt(key: String, value: Int): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putLong(key: String, value: Long): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = apply { pending[key] = value }
        override fun remove(key: String): SharedPreferences.Editor = apply { removed += key }
        override fun clear(): SharedPreferences.Editor = apply { clear = true }
        override fun commit(): Boolean {
            if (clear) values.clear()
            removed.forEach { values.remove(it) }
            pending.forEach { (key, value) ->
                if (value == null) values.remove(key) else values[key] = value
            }
            return true
        }
        override fun apply() { commit() }
    }
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
}

class YCommonPanelPreferencesTest {
    @Test fun defaultsMatchHistoricalPanel() {
        val prefs = FakePrefs()
        val local = FakePrefs()
        val keys = YCommonPanelKeys()
        assertEquals(90, YCommonPanelPreferences.defaultHeight(prefs, keys))
        assertTrue(YCommonPanelPreferences.rememberHeight(prefs, keys))
        assertEquals(90, YCommonPanelPreferences.heightPercent(prefs, local, keys))
        assertEquals(YCommonPanelPreferences.MODE_BOTTOM, YCommonPanelPreferences.mode(prefs, keys))
        assertTrue(YCommonPanelPreferences.outsideDismiss(prefs, keys))
        assertEquals(40, YCommonPanelPreferences.dimPercent(prefs, keys))
        assertTrue(YCommonPanelPreferences.dragEnabled(prefs, keys))
    }

    @Test fun rememberedHeightTracksDefaultHeight() {
        val prefs = FakePrefs()
        val local = FakePrefs()
        val keys = YCommonPanelKeys(height = "h", remember = "r", mode = "m", outside = "o", dim = "d", drag = "g")
        prefs.edit().putInt("h", 60).putBoolean("r", true).apply()
        YCommonPanelPreferences.saveDraggedHeight(local, 60, 75)
        assertEquals(75, YCommonPanelPreferences.heightPercent(prefs, local, keys))
        prefs.edit().putInt("h", 70).apply()
        assertEquals(70, YCommonPanelPreferences.heightPercent(prefs, local, keys))
    }

    @Test fun remembersResetsWhenDisabledOrCleared() {
        val prefs = FakePrefs()
        val local = FakePrefs()
        prefs.edit().putInt("panel_height", 55).putBoolean("panel_remember_height", false).apply()
        YCommonPanelPreferences.saveDraggedHeight(local, 55, 80)
        assertEquals(55, YCommonPanelPreferences.heightPercent(prefs, local))
        prefs.edit().putBoolean("panel_remember_height", true).apply()
        assertEquals(80, YCommonPanelPreferences.heightPercent(prefs, local))
        YCommonPanelPreferences.clearRemembered(local)
        assertEquals(55, YCommonPanelPreferences.heightPercent(prefs, local))
    }

    @Test fun valuesAreClamped() {
        val prefs = FakePrefs()
        val local = FakePrefs()
        prefs.edit()
            .putInt("panel_height", 5)
            .putInt("panel_mode", 99)
            .putInt("panel_dim", 500)
            .putInt("panel_outside_dismiss", 0)
            .apply()
        assertEquals(30, YCommonPanelPreferences.heightPercent(prefs, local))
        assertEquals(100, YCommonPanelPreferences.defaultHeight(FakePrefs().apply { edit().putInt("panel_height", 500).apply() }))
        assertEquals(YCommonPanelPreferences.MODE_FULL, YCommonPanelPreferences.mode(prefs))
        assertEquals(80, YCommonPanelPreferences.dimPercent(prefs))
        YCommonPanelPreferences.saveDraggedHeight(local, 90, 1)
        assertTrue(local.getInt("last_height", -1) == 30)
        YCommonPanelPreferences.saveDraggedHeight(local, 90, 200)
        assertTrue(local.getInt("last_height", -1) == 100)
    }

    @Test fun fullHeightIncludesFullModeAndIme() {
        assertTrue(YCommonPanelPreferences.fullHeight(YCommonPanelPreferences.MODE_FULL, false))
        assertTrue(YCommonPanelPreferences.fullHeight(YCommonPanelPreferences.MODE_BOTTOM, true))
        assertFalse(YCommonPanelPreferences.fullHeight(YCommonPanelPreferences.MODE_CENTER, false))
    }

    @Test fun keysMatchOnlyOwnedPreferences() {
        val keys = YCommonPanelKeys()
        assertTrue(keys.matches(null))
        assertTrue(keys.matches("panel_height"))
        assertTrue(keys.matches("panel_remember_height"))
        assertTrue(keys.matches("panel_mode"))
        assertTrue(keys.matches("panel_outside_dismiss"))
        assertTrue(keys.matches("panel_dim"))
        assertTrue(keys.matches("panel_drag"))
        assertFalse(keys.matches("unrelated"))
    }
}
