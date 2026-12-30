package com.yagay.common.compose

import com.yagay.common.settings.YSettingDescriptor
import com.yagay.common.settings.YSettingStatus
import com.yagay.common.settings.YSettingsCatalog
import com.yagay.common.settings.YSettingsCategory
import com.yagay.common.settings.YSettingsSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YCommonSettingsSelectionTest {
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
                            YSettingDescriptor(key = "enabled", title = "Enabled"),
                            YSettingDescriptor(key = "dependent", title = "Dependent", dependencies = listOf("enabled")),
                            YSettingDescriptor(key = "unavailable", title = "Unavailable", status = YSettingStatus.UNAVAILABLE),
                            YSettingDescriptor(key = "disabled", title = "Disabled", enabled = false)
                        )
                    )
                )
            )
        )
    )

    @Test fun selectableKeysExcludeUnavailableDependencyAndDisabledRows() {
        val catalog = catalog()
        val values = mapOf("enabled" to "false")
        assertEquals(setOf("enabled"), YCommonSettingsSelection.selectableKeys(catalog, values))
        val enabledValues = mapOf("enabled" to "true")
        assertEquals(setOf("enabled", "dependent"), YCommonSettingsSelection.selectableKeys(catalog, enabledValues))
    }

    @Test fun actionableFiltersStaleSelection() {
        val catalog = catalog()
        val values = mapOf("enabled" to "true")
        val selected = setOf("enabled", "dependent", "unavailable", "disabled", "missing")
        assertEquals(setOf("enabled", "dependent"), YCommonSettingsSelection.actionable(selected, catalog, values))
        assertTrue(YCommonSettingsSelection.isUnavailable(catalog.byKey("unavailable")!!, values))
        assertFalse(YCommonSettingsSelection.isUnavailable(catalog.byKey("dependent")!!, values))
        assertTrue(YCommonSettingsSelection.isUnavailable(catalog.byKey("dependent")!!, mapOf("enabled" to "false")))
    }
}
