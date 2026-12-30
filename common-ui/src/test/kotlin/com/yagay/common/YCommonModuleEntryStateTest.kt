package com.yagay.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YCommonModuleEntryStateTest {
    @Test fun grantEnablesOnlyPendingRequest() {
        val state = YCommonNotificationPermissionState()
        assertFalse(state.result(true))
        state.request()
        assertTrue(state.pending)
        assertTrue(state.result(true))
        assertFalse(state.pending)
        assertFalse(state.result(true))
    }

    @Test fun denialClearsPendingRequest() {
        val state = YCommonNotificationPermissionState()
        state.request()
        assertFalse(state.result(false))
        assertFalse(state.pending)
        assertFalse(state.result(true))
    }

    @Test fun disableCancelsStaleGrant() {
        val state = YCommonNotificationPermissionState()
        state.request()
        state.cancel()
        assertFalse(state.result(true))
        assertFalse(state.pending)
    }
}
