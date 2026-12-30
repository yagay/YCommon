package com.yagay.common.web

import android.webkit.WebSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YWebViewConfigTest {
    @Test fun secureDefaultsBlockMixedContentAndJavaBridge() {
        val config = YWebViewConfig()
        assertEquals(WebSettings.MIXED_CONTENT_NEVER_ALLOW, config.mixedContent)
        assertFalse(config.javaBridge)
        assertEquals("YCommonBridge", config.bridgeName)
        assertFalse(config.allowFileAccess)
        assertFalse(config.clearDataOnClose)
    }

    @Test fun optionsRemainConfigurable() {
        val config = YWebViewConfig(javaBridge = true, allowFileAccess = true, mixedContent = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW, clearDataOnClose = true)
        assertTrue(config.javaBridge)
        assertTrue(config.allowFileAccess)
        assertEquals(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW, config.mixedContent)
        assertTrue(config.clearDataOnClose)
    }
}
