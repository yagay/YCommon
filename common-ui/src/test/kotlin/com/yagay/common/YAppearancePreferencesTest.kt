package com.yagay.common

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YAppearancePreferencesTest {
    @Test fun importValidatesAndStoresAppearanceKeys() {
        val prefs = FakeSharedPreferences()
        val json = """{"ui_theme":2,"ui_density_level":2,"ui_page_padding":24,"ui_card_gap":12,
            "ui_font_scale":120,"ui_card_radius":20,"unknown":"ignored"}"""
        assertTrue(YAppearancePreferences.importJson(prefs, json))
        assertEquals(2, prefs.getInt("ui_theme", -1))
        assertEquals(2, prefs.getInt("ui_density_level", -1))
        assertEquals(24, prefs.getInt("ui_page_padding", -1))
        assertEquals(12, prefs.getInt("ui_card_gap", -1))
        assertEquals(120, prefs.getInt("ui_font_scale", -1))
        assertEquals(20, prefs.getInt("ui_card_radius", -1))
        assertEquals(0, prefs.getInt("ui_density", -1))
        assertFalse(prefs.contains("unknown"))
    }

    @Test fun importSynchronizesLegacyDensityFlag() {
        val prefs = FakeSharedPreferences()
        assertTrue(YAppearancePreferences.importJson(prefs, """{"ui_density_level":0}"""))
        assertEquals(1, prefs.getInt("ui_density", -1))
    }

    @Test fun invalidImportLeavesExistingPreferencesUntouched() {
        val prefs = FakeSharedPreferences()
        assertTrue(YAppearancePreferences.importJson(prefs, """{"ui_theme":2,"ui_page_padding":20}"""))
        val invalid = listOf(
            "not json",
            "[]",
            """{"ui_theme":9}""",
            """{"ui_theme":"2"}""",
            """{"ui_font_scale":100.5}""",
            """{"ui_page_padding":100}""",
            """{"ui_density_level":3}""",
            """{"ui_custom_rgb":-1}""",
            """{"ui_theme":true}"""
        )
        invalid.forEach { json ->
            assertFalse("accepted $json", YAppearancePreferences.importJson(prefs, json))
            assertEquals(2, prefs.getInt("ui_theme", -1))
            assertEquals(20, prefs.getInt("ui_page_padding", -1))
        }
    }

    @Test fun exportOnlyIncludesKnownKeys() {
        val prefs = FakeSharedPreferences()
        prefs.edit().putInt("ui_theme", 1).putInt("ui_font_scale", 90).putString("unrelated", "x").apply()
        val obj = JSONObject(YAppearancePreferences.exportJson(prefs))
        assertEquals(1, obj.getInt("ui_theme"))
        assertEquals(90, obj.getInt("ui_font_scale"))
        assertFalse(obj.has("unrelated"))
        assertFalse(obj.has("ui_page_padding"))
    }
}
