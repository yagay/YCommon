package com.yagay.common.hosted

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YHostedModelsTest {
    @Test fun formatsBytes() {
        assertEquals("0 B", YHostedFormat.humanBytes(0))
        assertEquals("512 B", YHostedFormat.humanBytes(512))
        assertEquals("1.0 KiB", YHostedFormat.humanBytes(1024))
        assertEquals("1.5 MiB", YHostedFormat.humanBytes(1572864))
        assertEquals("0 B", YHostedFormat.humanBytes(-10))
    }

    @Test fun formatsDuration() {
        assertEquals("00:00", YHostedFormat.humanDuration(0))
        assertEquals("01:01", YHostedFormat.humanDuration(61000))
        assertEquals("1:01:01", YHostedFormat.humanDuration(3661000))
        assertEquals("1d 01:01:01", YHostedFormat.humanDuration(90061000))
    }

    @Test fun formatsPercent() {
        assertEquals("12.3%", YHostedFormat.percent(12.345f))
        assertEquals("50%", YHostedFormat.percent(50f, 0))
    }

    @Test fun dumpsHexWithAsciiAndTruncation() {
        val bytes = ByteArray(20) { it.toByte() }
        val full = YHostedFormat.hexDump(bytes, 20)
        assertTrue(full.contains("00000000"))
        assertTrue(full.contains("00000010"))
        assertTrue(full.contains("|................|"))
        val dump = YHostedFormat.hexDump(bytes, 16)
        assertTrue(dump.contains("00000000"))
        assertFalse(dump.contains("00000010"))
        assertTrue(dump.contains("4 bytes omitted"))
    }

    @Test fun buildsListItems() {
        val item = YHostedListItem.of("Title")
            .summary("Summary").value("42").badge("OK", YHostedTone.SUCCESS)
            .icon("check").chevron().enabled(false).build()
        assertEquals("Title", item.title)
        assertEquals("Summary", item.summary)
        assertEquals("42", item.value)
        assertEquals("OK", item.badge)
        assertEquals(YHostedTone.SUCCESS, item.badgeTone)
        assertEquals("check", item.icon)
        assertTrue(item.showChevron)
        assertFalse(item.enabled)
    }

    @Test fun formFieldsExposeDefaults() {
        val field = YHostedFormField("package", "Package")
        assertEquals("", field.initial)
        assertEquals("", field.hint)
        assertFalse(field.multiline)
        assertFalse(field.numeric)
        assertFalse(field.secret)
    }
}
