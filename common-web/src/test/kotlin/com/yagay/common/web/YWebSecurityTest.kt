package com.yagay.common.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class YWebSecurityTest {
    @Test fun hostBlockerMatchesSubdomainsAndAllowsRulesFirst() {
        val blocker = YWebContentBlocker.blockHosts(setOf("ads.example.com", "tracker.test"))
        assertTrue(blocker.isBlocked("https://ads.example.com/banner.js"))
        assertTrue(blocker.isBlocked("https://sub.ads.example.com/banner.js"))
        assertFalse(blocker.isBlocked("https://example.com/page"))
        assertFalse(blocker.isBlocked("about:blank"))
        val allowOnly = YWebContentBlocker.allowOnly(setOf("example.com"))
        assertFalse(allowOnly.isBlocked("https://docs.example.com/page"))
        assertTrue(allowOnly.isBlocked("https://other.test/page"))
        val patterns = YWebContentBlocker.fromPatterns(listOf("/ads/"), listOf("/allowed/"))
        assertTrue(patterns.isBlocked("https://cdn.test/ads/a.png"))
        assertFalse(patterns.isBlocked("https://cdn.test/allowed/ads/a.png"))
        assertThrows(IllegalArgumentException::class.java) { YWebContentBlocker.blockHosts(setOf("bad host")) }
    }

    @Test fun sitePolicyValidatesHostAndDownloadNameIsSanitized() {
        val policy = YWebSitePolicy("example.com", allowJavaScript = false, allowCookies = false)
        assertFalse(policy.allowJavaScript)
        assertFalse(policy.allowCookies)
        assertThrows(IllegalArgumentException::class.java) { YWebSitePolicy("Bad Host") }
        assertEquals("file_name_.txt", sanitizeWebDownloadName("file/name?.txt"))
        assertEquals("___", sanitizeWebDownloadName("???"))
        assertEquals("short.bin", sanitizeWebDownloadName("short.bin"))
        assertEquals("download.bin", sanitizeWebDownloadName(".."))
        assertEquals("download.bin", sanitizeWebDownloadName("."))
        assertEquals("hidden.txt", sanitizeWebDownloadName(".hidden.txt"))
        assertEquals("file", sanitizeWebDownloadName("file..."))
    }

    @Test fun webDownloadDataKeepsMetadata() {
        val download = YWebDownload("https://example.test/file.zip", "UA", "attachment", "application/zip", 12, "file.zip")
        assertEquals("file.zip", sanitizeWebDownloadName(download.suggestedName))
        assertEquals(12, download.contentLength)
    }
}
