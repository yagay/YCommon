package com.yagay.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YCommonModuleUpdaterEntryTest {
    private val sha = "a".repeat(64)
    private val signer = "b".repeat(64)

    private fun validJson(overrides: String = ""): String =
        """{"versionName":"1.2.3","versionCode":10203,"tag":"v1.2.3","size":1048576,
            "sha256":"$sha","signerSha256":"$signer","packageName":"com.example.module",
            "channel":"release","notes":"Release notes"$overrides}"""

    @Test fun parsesValidManifest() {
        val entry = YCommonModuleUpdater.Entry.parse(validJson(), "com.example.module")
        assertEquals("1.2.3", entry.name)
        assertEquals(10203L, entry.code)
        assertEquals("v1.2.3", entry.tag)
        assertEquals(1048576L, entry.size)
        assertEquals(sha, entry.sha256)
        assertEquals(signer, entry.signerSha256)
        assertEquals("com.example.module", entry.packageName)
        assertEquals("release", entry.channel)
        assertEquals("Release notes", entry.notes)
        assertTrue(entry.valid("com.example.module"))
        assertFalse(entry.valid("com.example.other"))
    }

    @Test fun notesAreOptional() {
        val json = validJson().replace(""","notes":"Release notes"""", "")
        val entry = YCommonModuleUpdater.Entry.parse(json, "com.example.module")
        assertEquals("", entry.notes)
    }

    @Test fun rejectsWrongPackageOrChannelOrTag() {
        assertInvalid(validJson().replace("com.example.module", "com.example.other"))
        assertInvalid(validJson().replace(""""channel":"release"""", """"channel":"beta""""))
        assertInvalid(validJson().replace(""""tag":"v1.2.3"""", """"tag":"1.2.3""""))
        assertInvalid(validJson().replace(""""versionName":"1.2.3"""", """"versionName":"../evil""""))
    }

    @Test fun rejectsInvalidVersionSizeOrDigest() {
        assertInvalid(validJson().replace(""""versionCode":10203""", """"versionCode":0"""))
        assertInvalid(validJson().replace(""""size":1048576""", """"size":0"""))
        assertInvalid(validJson().replace(""""size":1048576""", """"size":${64L * 1024 * 1024 + 1}"""))
        assertInvalid(validJson().replace(sha, "z".repeat(64)))
        assertInvalid(validJson().replace(signer, "c".repeat(63)))
        assertInvalid(validJson().replace(signer, "C".repeat(64)))
    }

    @Test fun rejectsMissingOrMalformedJson() {
        assertInvalid("")
        assertInvalid("not json")
        assertInvalid("""{"versionName":"1.2.3"}""")
        assertInvalid(validJson().replace(""","notes":"Release notes"""", ""","notes":"Release notes", "sha256":null"""))
    }

    @Test fun validMatchesExactExpectedPackage() {
        val entry = YCommonModuleUpdater.Entry(
            name = "1.0.0", code = 1, tag = "v1.0.0", size = 1024,
            sha256 = sha, signerSha256 = signer, packageName = "com.example.module",
            channel = "release", notes = ""
        )
        assertTrue(entry.valid("com.example.module"))
        assertFalse(entry.valid("com.example.module2"))
    }

    private fun assertInvalid(json: String) {
        try {
            YCommonModuleUpdater.Entry.parse(json, "com.example.module")
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("Accepted invalid manifest: $json")
    }
}
