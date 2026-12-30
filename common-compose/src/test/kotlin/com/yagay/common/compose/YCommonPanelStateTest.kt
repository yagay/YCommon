package com.yagay.common.compose

import android.content.SharedPreferences
import com.yagay.common.YCommonPanelKeys
import com.yagay.common.YCommonPanelPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class PanelFakePrefs : SharedPreferences {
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
            pending.forEach { (key, value) -> if (value == null) values.remove(key) else values[key] = value }
            return true
        }
        override fun apply() { commit() }
    }
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
}

class YCommonPanelStateTest {
    @Test fun reloadReadsUpdatedPanelPreferences() {
        val module = PanelFakePrefs()
        val local = PanelFakePrefs()
        val keys = YCommonPanelKeys()
        val state = YCommonPanelState(module, local, keys)
        assertEquals(90, state.heightPercent)
        assertEquals(YCommonPanelPreferences.MODE_BOTTOM, state.mode)
        assertTrue(state.outsideDismiss)
        assertEquals(40, state.dimPercent)
        assertTrue(state.dragEnabled)

        module.edit()
            .putInt(keys.height, 65)
            .putInt(keys.mode, YCommonPanelPreferences.MODE_CENTER)
            .putBoolean(keys.outside, false)
            .putInt(keys.dim, 70)
            .putBoolean(keys.drag, false)
            .apply()
        state.reload()
        assertEquals(65, state.heightPercent)
        assertEquals(YCommonPanelPreferences.MODE_CENTER, state.mode)
        assertFalse(state.outsideDismiss)
        assertEquals(70, state.dimPercent)
        assertFalse(state.dragEnabled)
    }

    @Test fun reloadResetsRememberedHeightWhenDefaultChanges() {
        val module = PanelFakePrefs()
        val local = PanelFakePrefs()
        val keys = YCommonPanelKeys()
        val state = YCommonPanelState(module, local, keys)
        state.updateHeightPercent(70)
        state.persistHeight()
        module.edit().putInt(keys.height, 60).apply()
        state.reload()
        assertEquals(60, state.heightPercent)
        assertEquals(60, state.defaultHeight)
        assertEquals(-1, local.getInt("last_default", -1))
    }
}
