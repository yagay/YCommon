package com.yagay.common

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YBackupDocumentTest {
    private val schema = CommonSettingSchema(listOf(
        CommonSettingSchema.Spec("flag", CommonSettingSchema.Type.BOOLEAN, false),
        CommonSettingSchema.Spec("count", CommonSettingSchema.Type.INTEGER, 1, { it in 0..100 }),
        CommonSettingSchema.Spec("total", CommonSettingSchema.Type.LONG, 1L),
        CommonSettingSchema.Spec("ratio", CommonSettingSchema.Type.FLOAT, 0.5f),
        CommonSettingSchema.Spec("name", CommonSettingSchema.Type.STRING, "default")
    ))

    private fun document(payload: Map<String, Any>) = YBackupDocument(
        format = "demo.settings",
        ownerId = "demo",
        schema = 1,
        version = 1,
        exportedAt = 1234L,
        payload = payload
    )

    @Test
    fun roundTripWithSchemaCoercion() {
        val encoded = YBackupCodec.encode(document(mapOf(
            "flag" to true, "count" to 7, "total" to 9_000_000_000L, "ratio" to 1.25f, "name" to "hello"
        )))
        val decoded = YBackupCodec.decode(
            encoded, "demo.settings", "demo", 1..1, schema = schema
        )
        assertEquals(true, decoded.payload["flag"])
        assertEquals(7, decoded.payload["count"])
        assertEquals(9_000_000_000L, decoded.payload["total"])
        assertEquals(1.25f, decoded.payload["ratio"])
        assertEquals("hello", decoded.payload["name"])
        assertEquals("demo", decoded.ownerId)
        assertEquals(1234L, decoded.exportedAt)
    }

    @Test
    fun rejectsTamperingAndWrongIdentity() {
        val encoded = YBackupCodec.encode(document(mapOf("flag" to true)))
        val tampered = JSONObject(encoded).apply {
            getJSONObject("payload").put("flag", false)
        }.toString()
        assertFails("checksum") {
            YBackupCodec.decode(tampered, "demo.settings", "demo", schema = schema)
        }
        assertFails("format") {
            YBackupCodec.decode(encoded, "other.settings", "demo", schema = schema)
        }
        assertFails("owner") {
            YBackupCodec.decode(encoded, "demo.settings", "other", schema = schema)
        }
        assertFails("version") {
            YBackupCodec.decode(encoded, "demo.settings", "demo", 2..2, schema = schema)
        }
    }

    @Test
    fun allowlistUnknownKeysAndCoerceKnownTypes() {
        val encoded = YBackupCodec.encode(document(mapOf("flag" to true, "extra" to "ignored")))
        val decoded = YBackupCodec.decode(encoded, "demo.settings", "demo", schema = schema)
        assertEquals(setOf("flag"), decoded.payload.keys)
        assertEquals(true, decoded.payload["flag"])
    }

    @Test
    fun appliesMigrationBeforeSchemaValidation() {
        val encoded = YBackupCodec.encode(document(mapOf("legacy_flag" to true)))
        val decoded = YBackupCodec.decode(
            encoded, "demo.settings", "demo", 1..2, schema = schema,
            migrate = { version, payload ->
                assertEquals(1, version)
                mapOf("flag" to (payload["legacy_flag"] == true))
            }
        )
        assertEquals(true, decoded.payload["flag"])
        assertEquals(setOf("flag"), decoded.payload.keys)
    }

    @Test
    fun roundTripsGenericDoubleValuesConsistently() {
        val encoded = YBackupCodec.encode(document(mapOf("ratio" to 1.5, "whole" to 2.0)))
        val decoded = YBackupCodec.decode(encoded, "demo.settings", "demo", 1..1)
        assertEquals(1.5, (decoded.payload["ratio"] as Number).toDouble(), 0.0)
        assertEquals(2.0, (decoded.payload["whole"] as Number).toDouble(), 0.0)
        assertFails("invalid backup value") {
            YBackupCodec.encode(document(mapOf("bad" to Double.NaN)))
        }
    }

    @Test
    fun previewCountsChanges() {
        val preview = YBackupCodec.preview(
            mapOf("a" to 1, "b" to 2, "old" to 3),
            mapOf("a" to 1, "b" to 9, "new" to 4)
        )
        assertEquals(1, preview.added)
        assertEquals(1, preview.changed)
        assertEquals(1, preview.unchanged)
        assertEquals(1, preview.removed)
        assertEquals(3, preview.changedCount)
    }

    @Test
    fun rejectsOversizedAndInvalidPayloads() {
        assertFails("too large") {
            YBackupCodec.encode(document(mapOf("name" to "x".repeat(400))), maxChars = 256)
        }
        assertFails("invalid backup key") {
            YBackupCodec.encode(document(mapOf("bad key" to true)))
        }
        assertFails("unsupported backup value") {
            YBackupCodec.encode(document(mapOf("nested" to mapOf("a" to 1))))
        }
        assertFails("invalid setting") {
            val encoded = YBackupCodec.encode(document(mapOf("count" to 999)))
            YBackupCodec.decode(encoded, "demo.settings", "demo", schema = schema)
        }
        assertFalse(YBackupCodec.encode(document(mapOf("flag" to true))).isBlank())
    }

    @Test
    fun enforcesSchemaVersionAndLongValueBounds() {
        val encoded = YBackupCodec.encode(document(mapOf("name" to "x".repeat(65_536))))
        assertTrue(YBackupCodec.decode(encoded, "demo.settings", "demo", schema = schema).payload["name"] == "x".repeat(65_536))
        assertFails("too large") {
            YBackupCodec.encode(document(mapOf("name" to "x".repeat(65_537))))
        }
        val longEncoded = YBackupCodec.encode(document(mapOf("name" to "ok")))
        assertFails("schema version") {
            YBackupCodec.decode(longEncoded, "demo.settings", "demo", schema = schema, expectedSchemaVersion = 2)
        }
    }

    private fun assertFails(fragment: String, block: () -> Unit) {
        try {
            block()
            throw AssertionError("expected YBackupException containing $fragment")
        } catch (error: YBackupException) {
            assertTrue("expected '$fragment' in '${error.message}'", error.message.orEmpty().contains(fragment))
        }
    }
}
