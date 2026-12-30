package com.yagay.common.compose

import com.yagay.common.settings.YSettingDescriptor
import com.yagay.common.settings.YSettingStatus
import com.yagay.common.settings.YSettingsCatalog

/** Pure bulk-selection policy shared by the settings screen and unit tests. */
internal object YCommonSettingsSelection {
    fun dependenciesSatisfied(descriptor: YSettingDescriptor, values: Map<String, String>): Boolean =
        descriptor.dependencies.all { values[it] == "true" || values[it] == "1" }

    fun isUnavailable(descriptor: YSettingDescriptor, values: Map<String, String>): Boolean =
        descriptor.status == YSettingStatus.UNAVAILABLE ||
            !dependenciesSatisfied(descriptor, values) ||
            !descriptor.enabled

    fun selectableKeys(catalog: YSettingsCatalog, values: Map<String, String>): Set<String> =
        catalog.all().filterTo(linkedSetOf()) { !isUnavailable(it, values) }.mapTo(linkedSetOf()) { it.key }

    fun actionable(selected: Set<String>, catalog: YSettingsCatalog, values: Map<String, String>): Set<String> =
        selected.filterTo(linkedSetOf()) { key ->
            catalog.byKey(key)?.let { !isUnavailable(it, values) } == true
        }
}
