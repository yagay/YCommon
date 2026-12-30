package com.yagay.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class YCommonUpdateErrorTest {
    private val sha = "a".repeat(64)
    private val signer = "b".repeat(64)

    @Test fun normalizesKnownCodesAndDropsPlatformMessages() {
        assertEquals(YCommonUpdateError.DIGEST_MISMATCH, YCommonUpdateError.normalize("digest_mismatch", YCommonUpdateError.DOWNLOAD_FAILED))
        assertEquals(YCommonUpdateError.DOWNLOAD_FAILED, YCommonUpdateError.normalize("文件大小不匹配", YCommonUpdateError.DOWNLOAD_FAILED))
        assertEquals(YCommonUpdateError.CHECK_FAILED, YCommonUpdateError.normalize(null, YCommonUpdateError.CHECK_FAILED))
        assertTrue(YCommonUpdateError.isKnown(YCommonUpdateError.HTTP_ERROR))
        assertFalse(YCommonUpdateError.isKnown("raw_error"))
    }

    @Test fun validatesRepositoryAndAssetNames() {
        assertTrue(CommonReleaseValidation.validRepository("owner/repo"))
        assertTrue(CommonReleaseValidation.validRepository("Owner_1/repo.name"))
        assertFalse(CommonReleaseValidation.validRepository("owner/../repo"))
        assertFalse(CommonReleaseValidation.validRepository("./repo"))
        assertFalse(CommonReleaseValidation.validRepository("owner/repo/extra"))
        assertFalse(CommonReleaseValidation.validRepository("owner\\repo"))
        assertTrue(CommonReleaseValidation.validAssetName("app-release.apk", "apk"))
        assertTrue(CommonReleaseValidation.validAssetName("update.json", "json"))
        assertFalse(CommonReleaseValidation.validAssetName(".apk", "apk"))
        assertFalse(CommonReleaseValidation.validAssetName("..apk", "apk"))
        assertFalse(CommonReleaseValidation.validAssetName("app..apk", "apk"))
        assertFalse(CommonReleaseValidation.validAssetName("app-release.apk", "json"))
        assertFalse(CommonReleaseValidation.validAssetName("dir/app.apk", "apk"))
    }

    @Test fun automaticCheckIntervalIsPersistedPolicy() {
        val now = 10_000_000_000L
        assertTrue(YCommonModuleUpdater.autoCheckDue(-1L, now))
        assertFalse(YCommonModuleUpdater.autoCheckDue(now - 1000L, now))
        assertFalse(YCommonModuleUpdater.autoCheckDue(now, now + 1000L))
        assertTrue(YCommonModuleUpdater.autoCheckDue(now - YCommonModuleUpdater.AUTO_CHECK_INTERVAL_MS, now))
        assertTrue(YCommonModuleUpdater.autoCheckDue(now + 5000L, now))
    }

    @Test fun actionErrorKeepsCurrentPhaseAndUpdateCard() {
        val entry = YCommonModuleUpdater.Entry(
            name = "1.2.3", code = 10203, tag = "v1.2.3", size = 1024,
            sha256 = sha, signerSha256 = signer, packageName = "com.example.module",
            channel = "release", notes = ""
        )
        val available = YCommonModuleUpdater.State(
            phase = YCommonModuleUpdater.Phase.AVAILABLE,
            entry = entry,
            installedVersionCode = 10000,
            signatureMatches = true
        )
        val failed = available.withActionError(YCommonUpdateError.RELEASE_PAGE_FAILED)
        assertEquals(YCommonModuleUpdater.Phase.AVAILABLE, failed.phase)
        assertTrue(failed.updateAvailable)
        assertEquals(YCommonUpdateError.RELEASE_PAGE_FAILED, failed.actionError)
        assertEquals("", failed.error)
    }

    @Test fun digestFailuresUseStableCodes() {
        val file = File.createTempFile("ycommon-digest-", ".bin")
        try {
            file.writeBytes(byteArrayOf(1, 2, 3))
            try {
                CommonUpdateTransport.verifyDigest(file, 3, "0".repeat(64))
                throw AssertionError("Expected digest failure")
            } catch (error: IOException) {
                assertEquals(YCommonUpdateError.DIGEST_MISMATCH, error.message)
            }
            try {
                CommonUpdateTransport.verifyDigest(file, 4, sha)
                throw AssertionError("Expected size failure")
            } catch (error: IOException) {
                assertEquals(YCommonUpdateError.SIZE_MISMATCH, error.message)
            }
        } finally {
            file.delete()
        }
    }
}
