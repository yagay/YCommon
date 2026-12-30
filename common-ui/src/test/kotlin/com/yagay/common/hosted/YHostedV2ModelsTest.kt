package com.yagay.common.hosted

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YHostedV2ModelsTest {
    @Test fun mediaItemKeepsIdentityAndDefaults() {
        val item = YHostedMediaItem("cover-1", "Title")
        assertEquals("cover-1", item.id)
        assertEquals("Title", item.title)
        assertTrue(item.enabled)
        assertEquals(-1, item.progress)
    }

    @Test fun formValuesAreMutableAndCopyable() {
        val values = YHostedFormValues(mapOf("mode" to "auto"))
        values.put("url", "https://example.test").put("retries", "3")
        assertEquals("auto", values.get("mode"))
        assertEquals("3", values.get("retries"))
        assertTrue(values.contains("url"))
        val snapshot = values.asMap()
        values.remove("url")
        assertTrue(snapshot.containsKey("url"))
        assertFalse(values.contains("url"))
    }

    @Test fun pagingAdvancesAndResets() {
        val paging = YHostedPagingState(pageSize = 25)
        assertEquals(0, paging.offset)
        assertEquals(1, paging.next())
        assertEquals(25, paging.offset)
        paging.reset()
        assertEquals(0, paging.page)
        assertEquals(0, paging.offset)
    }

    @Test fun schemaFieldCarriesValidationAndVisibility() {
        val field = YHostedSchemaField(
            id = "port",
            label = "Port",
            type = YHostedFieldType.NUMBER,
            defaultValue = "8080",
            required = true,
            min = 1,
            max = 65535,
            visibleWhenField = "enabled",
            visibleWhenValue = "true",
            validator = { raw -> if (raw.toIntOrNull() in 1..65535) null else "range" }
        )
        assertEquals(8080, field.defaultValue.toInt())
        assertEquals("enabled", field.visibleWhenField)
        assertEquals(null, field.validator?.invoke("443"))
        assertEquals("range", field.validator?.invoke("99999"))
    }

    @Test fun filterChipAndGridListenerAdapterExposeCallbacks() {
        val chip = YHostedFilterChip("all", "All", selected = true, count = 4)
        assertTrue(chip.selected)
        assertEquals(4, chip.count)
        var clicked = -1
        var selected: Set<String> = emptySet()
        val adapter = YHostedGridListenerAdapter(
            click = java.util.function.Consumer { clicked = it },
            selection = java.util.function.Consumer { selected = it }
        )
        val item = YHostedMediaItem("id", "Title")
        adapter.onItemClick(2, item)
        adapter.onSelectionChanged(setOf("id"))
        assertEquals(2, clicked)
        assertEquals(setOf("id"), selected)
    }

    @Test fun chartAndLogModelsHoldValues() {
        val series = YHostedChartSeries("cpu", listOf(0.2f, 0.5f))
        assertEquals(2, series.values.size)
        val entry = YHostedLogEntry("12:00:00", YHostedLogLevel.WARN, "net", "slow")
        assertEquals(YHostedLogLevel.WARN, entry.level)
        val diff = YHostedDiffItem("title", "old", "new")
        assertTrue(diff.changed)
        assertEquals(YHostedTone.WARNING, diff.tone)
    }
}
