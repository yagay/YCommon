package com.yagay.common

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YModuleSettingsTest {
    private class MapStorage(initial: Map<String, Any> = emptyMap()) : YSettingsStorage {
        val values = LinkedHashMap<String, Any>(initial)
        var failWrites = false
        var failReads = false
        override fun read(): Map<String, Any?> {
            if (failReads) throw IllegalStateException("read failed")
            return LinkedHashMap(values)
        }
        override fun write(values: Map<String, Any>): Boolean {
            if (failWrites) return false
            this.values.putAll(values)
            return true
        }
    }

    private val schema = CommonSettingSchema(listOf(
        CommonSettingSchema.Spec("enabled", CommonSettingSchema.Type.BOOLEAN, false),
        CommonSettingSchema.Spec("count", CommonSettingSchema.Type.INTEGER, 1, { it in 0..10 }),
        CommonSettingSchema.Spec("name", CommonSettingSchema.Type.STRING, "default")
    ))

    @Test
    fun bindsTypedValuesAndPersistsOnlyChanges() {
        val storage = MapStorage()
        var notifications = 0
        val settings = YModuleSettings(schema, storage, "demo", onChanged = { notifications++ })
        assertEquals(mapOf("enabled" to false, "count" to 1, "name" to "default"), settings.snapshot())
        assertEquals("false", settings.stringValues()["enabled"])

        assertEquals(YModuleSettings.SaveResult.SAVED, settings.setString("enabled", "true"))
        assertEquals(YModuleSettings.SaveResult.SAVED, settings.setString("count", "5"))
        assertEquals(YModuleSettings.SaveResult.SAVED, settings.setString("name", "alice"))
        assertEquals(true, storage.values["enabled"])
        assertEquals(5, storage.values["count"])
        assertEquals("alice", storage.values["name"])
        assertEquals(3L, settings.revision)
        assertEquals(3, notifications)
        assertEquals(YModuleSettings.SaveResult.UNCHANGED, settings.set("enabled", true))
        assertEquals(YModuleSettings.SaveResult.INVALID, settings.setString("count", "99"))
        assertEquals(5, settings.snapshot()["count"])
        assertTrue(settings.lastError.orEmpty().contains("count"))
        assertEquals(YModuleSettings.SaveResult.INVALID, settings.setString("missing", "1"))
        assertEquals(YModuleSettings.SaveResult.INVALID, settings.setString("enabled", "maybe"))
    }

    @Test
    fun failedWriteKeepsMemorySnapshotAndReportsError() {
        val storage = MapStorage()
        val settings = YModuleSettings(schema, storage, "demo")
        storage.failWrites = true
        assertEquals(YModuleSettings.SaveResult.WRITE_FAILED, settings.set("enabled", true))
        assertEquals(false, settings.snapshot()["enabled"])
        assertEquals("settings write failed", settings.lastError)
        assertEquals(0L, settings.revision)
        storage.failWrites = false
        assertEquals(YModuleSettings.SaveResult.SAVED, settings.set("enabled", true))
        assertNull(settings.lastError)
        storage.failReads = true
        assertEquals(true, settings.reload()["enabled"])
        assertEquals("settings read failed", settings.lastError)
        storage.failReads = false
        settings.reload()
        assertNull(settings.lastError)
    }

    @Test
    fun reloadResetAndBulkSet() {
        val storage = MapStorage(mapOf("enabled" to true, "count" to 4))
        val settings = YModuleSettings(schema, storage, "demo")
        assertEquals(true, settings.snapshot()["enabled"])
        assertEquals(4, settings.snapshot()["count"])
        storage.values["count"] = 6
        settings.reload()
        assertEquals(6, settings.snapshot()["count"])
        assertEquals(YModuleSettings.SaveResult.INVALID, settings.bulkSet(setOf("enabled", "count"), "false"))
        assertEquals(YModuleSettings.SaveResult.SAVED, settings.bulkSet(setOf("enabled"), "false"))
        assertEquals(false, settings.snapshot()["enabled"])
        assertEquals(YModuleSettings.SaveResult.SAVED, settings.bulkSet(setOf("enabled"), "true"))
        assertEquals(true, settings.snapshot()["enabled"])
        assertEquals(YModuleSettings.SaveResult.INVALID, settings.bulkSet(setOf("name"), "true"))
        assertEquals(YModuleSettings.SaveResult.SAVED, settings.reset())
        assertEquals(false, settings.snapshot()["enabled"])
        assertEquals(1, settings.snapshot()["count"])
    }

    @Test
    fun backupRoundTripPreviewAndRestore() {
        val storage = MapStorage()
        val settings = YModuleSettings(schema, storage, "demo")
        settings.set("enabled", true)
        settings.set("count", 8)
        val backup = settings.exportBackup(exportedAt = 1000L)
        val preview = settings.previewBackup(backup)
        assertEquals(0, preview.changedCount)

        val targetStorage = MapStorage()
        val target = YModuleSettings(schema, targetStorage, "demo")
        assertEquals(YModuleSettings.SaveResult.SAVED, target.restoreBackup(backup))
        assertEquals(true, target.snapshot()["enabled"])
        assertEquals(8, target.snapshot()["count"])
        assertEquals("default", target.snapshot()["name"])

        val wrongOwner = YModuleSettings(schema, MapStorage(), "other")
        assertEquals(YModuleSettings.SaveResult.INVALID, wrongOwner.restoreBackup(backup))
        assertTrue(wrongOwner.lastError.orEmpty().contains("owner"))

        val changed = JSONObject(backup).apply {
            getJSONObject("payload").put("count", 9)
        }.toString()
        assertEquals(YModuleSettings.SaveResult.INVALID, target.restoreBackup(changed))
        assertTrue(target.lastError.orEmpty().contains("checksum"))
    }

    @Test
    fun reloadNotifiesChangesAndRestoreRemovesUnknownKeys() {
        val storage = MapStorage(mapOf("enabled" to false, "name" to "before"))
        var notifications = 0
        val settings = YModuleSettings(schema, storage, "demo", onChanged = { notifications++ })
        storage.values["enabled"] = true
        settings.reload()
        assertEquals(true, settings.snapshot()["enabled"])
        assertEquals(1, notifications)
        settings.reload()
        assertEquals(1, notifications)

        val backup = settings.exportBackup(exportedAt = 42L)
        val targetStorage = MapStorage(mapOf("enabled" to false, "count" to 9, "name" to "custom"))
        val target = YModuleSettings(schema, targetStorage, "demo")
        assertEquals(YModuleSettings.SaveResult.SAVED, target.restoreBackup(backup))
        assertEquals(true, target.snapshot()["enabled"])
        assertEquals(1, target.snapshot()["count"])
        assertEquals("before", target.snapshot()["name"])

        val wrongSchema = YModuleSettings(schema, MapStorage(), "demo", schemaVersion = 2)
        assertEquals(YModuleSettings.SaveResult.INVALID, wrongSchema.restoreBackup(backup))
        assertTrue(wrongSchema.lastError.orEmpty().contains("schema"))
    }

    @Test
    fun sharedPreferencesAdapterUsesCommonStore() {
        val prefs = FakeSharedPreferences()
        val settings = YModuleSettings.sharedPreferences(schema, prefs, "demo")
        assertEquals(YModuleSettings.SaveResult.SAVED, settings.set("enabled", true))
        val reloaded = YModuleSettings.sharedPreferences(schema, prefs, "demo")
        assertEquals(true, reloaded.snapshot()["enabled"])
        assertFalse(reloaded.snapshot()["enabled"] == false)
    }
}
