package com.yagay.common.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YCommonDiagnosticFilterTest {
    @Test fun sourcesPreferTimelineThenManifestThenSorted() {
        val names = YCommonDiagnosticFilter.sources(
            mapOf("zeta.txt" to "", "manifest.txt" to "", "timeline.txt" to "", "alpha.txt" to "")
        )
        assertEquals(listOf("timeline.txt", "manifest.txt", "alpha.txt", "zeta.txt"), names)
        assertTrue(YCommonDiagnosticFilter.sources(emptyMap()).isEmpty())
    }

    @Test fun filtersByLevelAndCaseInsensitiveQuery() {
        val raw = listOf(
            "2026-01-01 level=DEBUG event=start",
            "2026-01-01 level=INFO event=hook",
            "2026-01-01 level=WARN event=slow Hook",
            "2026-01-01 level=ERROR event=crash"
        ).joinToString("\n")
        assertEquals(4, YCommonDiagnosticFilter.filter(raw, YCommonDiagnosticFilter.ALL, "").size)
        assertEquals(1, YCommonDiagnosticFilter.filter(raw, "INFO", "").size)
        assertEquals(1, YCommonDiagnosticFilter.filter(raw, "ERROR", "").size)
        assertEquals(2, YCommonDiagnosticFilter.filter(raw, YCommonDiagnosticFilter.ALL, "hook").size)
        assertEquals(1, YCommonDiagnosticFilter.filter(raw, "WARN", "hook").size)
        assertTrue(YCommonDiagnosticFilter.filter(raw, "INFO", "missing").isEmpty())
        // Level token boundaries prevent DEBUG from matching DEBUGGER and accept end-of-line/tab.
        assertTrue(YCommonDiagnosticFilter.filter("level=DEBUGGER x", "DEBUG", "").isEmpty())
        assertEquals(1, YCommonDiagnosticFilter.filter("2026 level=INFO", "INFO", "").size)
        assertEquals(1, YCommonDiagnosticFilter.filter("2026 level=WARN\tevent=slow", "WARN", "").size)
        assertEquals(1, YCommonDiagnosticFilter.filter("level=ERROR,event=crash", "ERROR", "").size)
    }

    @Test fun selectCountsAllMatchesAndKeepsBoundedTail() {
        val raw = (0 until 1000).joinToString("\n") { "line-$it level=INFO" }
        val selection = YCommonDiagnosticFilter.select(raw, "INFO", "")
        assertEquals(1000, selection.total)
        assertEquals(YCommonDiagnosticFilter.MAX_LINES, selection.rows.size)
        assertEquals("line-400 level=INFO", selection.rows.first())
        assertEquals("line-999 level=INFO", selection.rows.last())
        assertTrue(YCommonDiagnosticFilter.select(raw, "ERROR", "").rows.isEmpty())
    }

    @Test fun displayKeepsBoundedTail() {
        assertTrue(YCommonDiagnosticFilter.display(emptyList()).isEmpty())
        val lines = (0 until 1000).map { "line-$it" }
        val shown = YCommonDiagnosticFilter.display(lines).split("\n")
        assertEquals(YCommonDiagnosticFilter.MAX_LINES, shown.size)
        assertEquals("line-400", shown.first())
        assertEquals("line-999", shown.last())

        val longLines = (0 until 10).map { "x".repeat(20000) + it }
        val bounded = YCommonDiagnosticFilter.display(longLines)
        assertTrue(bounded.length <= YCommonDiagnosticFilter.MAX_CHARS)
        assertTrue(bounded.endsWith("9"))
    }

    @Test fun stateDefaultsAreSafe() {
        val state = YCommonDiagnosticState()
        assertFalse(state.loading)
        assertTrue(state.data.isEmpty())
        assertEquals("", state.source)
        assertEquals("", state.level)
        assertEquals("", state.query)
        assertEquals("", state.error)
        assertEquals("", state.status)
        assertFalse(state.clearing)
    }
}
