package com.yagay.common.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YHostedNavigatorStateTest {
    @Test fun startsEmptyWithoutInitialRoute() {
        val state = YHostedNavigatorState()
        assertEquals(0, state.depth)
        assertNull(state.current)
        assertNull(state.currentId)
        assertEquals("", state.currentTitle)
        assertFalse(state.canGoBack)
        assertFalse(state.pop())
        assertFalse(state.clearToRoot())
    }

    @Test fun pushesPopsAndKeepsRoot() {
        val state = YHostedNavigatorState(YHostedRoute("home", "Home"))
        assertEquals("home", state.currentId)
        assertFalse(state.canGoBack)
        state.push(YHostedRoute("settings", "Settings"))
        assertEquals(2, state.depth)
        assertTrue(state.canGoBack)
        assertEquals("settings", state.currentId)
        assertEquals("Settings", state.currentTitle)
        assertTrue(state.pop())
        assertEquals("home", state.currentId)
        assertFalse(state.onBack())
    }

    @Test fun replaceAndClearToRoot() {
        val state = YHostedNavigatorState(YHostedRoute("home"))
        state.push(YHostedRoute("a"))
        state.push(YHostedRoute("b"))
        state.replace(YHostedRoute("c", "C"))
        assertEquals(listOf("home", "a", "c"), state.routes.map { it.id })
        assertTrue(state.clearToRoot())
        assertEquals(listOf("home"), state.routes.map { it.id })
        state.setRoot(YHostedRoute("root", "Root"))
        assertEquals("root", state.currentId)
        assertEquals("Root", state.currentTitle)
    }

    @Test fun replaceOnEmptyBecomesRoot() {
        val state = YHostedNavigatorState()
        state.replace(YHostedRoute("x"))
        assertEquals(1, state.depth)
        assertEquals("x", state.currentId)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBlankRouteId() {
        YHostedRoute(" ")
    }
}
