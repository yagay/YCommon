package com.yagay.common.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YCommonSettingsCatalogTest {
    private fun catalog(): YSettingsCatalog = YSettingsCatalog(
        listOf(
            YSettingsCategory(
                id = "general",
                title = "General",
                sections = listOf(
                    YSettingsSection(
                        id = "main",
                        title = "Main",
                        settings = listOf(
                            YSettingDescriptor(
                                key = "enabled",
                                title = "Enable module",
                                summary = "Master switch",
                                keywords = "toggle master",
                                category = "general",
                                section = "main",
                                type = YSettingType.SWITCH,
                                defaultValue = "true",
                                pinned = true
                            ),
                            YSettingDescriptor(
                                key = "mode",
                                title = "Mode",
                                description = "Select behavior",
                                category = "general",
                                section = "main",
                                type = YSettingType.CHOICE,
                                choices = listOf(YSettingChoice("a", "Alpha"), YSettingChoice("b", "Beta"))
                            ),
                            YSettingDescriptor(
                                key = "limit",
                                title = "Limit",
                                category = "general",
                                section = "main",
                                type = YSettingType.SLIDER,
                                min = 0,
                                max = 100,
                                step = 5,
                                unit = "ms",
                                dependencies = listOf("enabled")
                            )
                        )
                    )
                )
            ),
            YSettingsCategory(
                id = "advanced",
                title = "Advanced",
                sections = listOf(
                    YSettingsSection(
                        id = "debug",
                        title = "Debug",
                        settings = listOf(
                            YSettingDescriptor(
                                key = "log",
                                title = "Verbose log",
                                keywords = "diagnostics trace",
                                category = "advanced",
                                section = "debug",
                                status = YSettingStatus.EXPERIMENTAL,
                                enabled = false
                            )
                        )
                    )
                )
            )
        )
    )

    @Test fun findsDescriptorsAndCategories() {
        val catalog = catalog()
        assertEquals(4, catalog.all().size)
        assertNotNull(catalog.byKey("mode"))
        assertNull(catalog.byKey("missing"))
        assertEquals(1, catalog.search("master").size)
        assertEquals("enabled", catalog.search("MASTER").single().key)
        assertEquals(1, catalog.search("trace").size)
        assertEquals(1, catalog.search("debug").size)
        assertEquals(1, catalog.search("advanced").size)
        assertTrue(catalog.search("  ").size == 4)
    }

    @Test fun categoriesForFiltersAndPreservesShape() {
        val catalog = catalog()
        val matches = catalog.categoriesFor("alpha")
        assertEquals(1, matches.size)
        assertEquals("general", matches.single().id)
        assertEquals(1, matches.single().sections.size)
        assertEquals("main", matches.single().sections.single().id)
        assertEquals(listOf("mode"), matches.single().sections.single().settings.map { it.key })
        assertTrue(catalog.categoriesFor("no-such-keyword").isEmpty())
        assertEquals(2, catalog.categoriesFor("").size)
    }

    @Test fun descriptorValidatesShape() {
        expectInvalid { YSettingDescriptor(key = " ", title = "x") }
        expectInvalid { YSettingDescriptor(key = "x", title = "x", type = YSettingType.CHOICE) }
        expectInvalid { YSettingDescriptor(key = "x", title = "x", type = YSettingType.SLIDER, min = 10, max = 10) }
        expectInvalid { YSettingDescriptor(key = "x", title = "x", type = YSettingType.SLIDER, step = 0) }
    }

    @Test fun catalogRejectsDuplicateKeys() {
        expectInvalid {
            YSettingsCatalog(
                listOf(
                    YSettingsCategory("a", "A", sections = listOf(YSettingsSection("s", "S", settings = listOf(YSettingDescriptor("k", "One"))))),
                    YSettingsCategory("b", "B", sections = listOf(YSettingsSection("s", "S", settings = listOf(YSettingDescriptor("k", "Two")))))
                )
            )
        }
    }

    @Test fun descriptorDefaultsAreStable() {
        val descriptor = YSettingDescriptor(key = "k", title = "Title")
        assertEquals(YSettingType.SWITCH, descriptor.type)
        assertEquals("", descriptor.value)
        assertEquals("", descriptor.defaultValue)
        assertTrue(descriptor.enabled)
        assertEquals(YSettingStatus.NORMAL, descriptor.status)
        assertFalse(descriptor.favorite)
        assertFalse(descriptor.pinned)
        assertFalse(descriptor.moduleOverride)
        assertTrue(descriptor.dependencies.isEmpty())
        assertEquals(0, descriptor.min)
        assertEquals(100, descriptor.max)
        assertEquals(1, descriptor.step)
    }

    private fun expectInvalid(action: () -> Unit) {
        try {
            action()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("Expected IllegalArgumentException")
    }
}
