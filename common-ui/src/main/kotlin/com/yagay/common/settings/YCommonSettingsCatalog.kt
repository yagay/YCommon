package com.yagay.common.settings

/** UI-agnostic settings metadata. Consumer keys, defaults, validators and persistence remain app-owned. */
enum class YSettingType { SWITCH, CHOICE, SLIDER, TEXT, ACTION, INFO }

enum class YSettingStatus { NORMAL, EXPERIMENTAL, CONFLICT, UNAVAILABLE }

data class YSettingChoice(val id: String, val label: String)

data class YSettingDescriptor(
    val key: String,
    val title: String,
    val summary: String = "",
    val description: String = "",
    val category: String = "",
    val section: String = "",
    val icon: String = "",
    val keywords: String = "",
    val type: YSettingType = YSettingType.SWITCH,
    val value: String = "",
    val defaultValue: String = "",
    val choices: List<YSettingChoice> = emptyList(),
    val min: Int = 0,
    val max: Int = 100,
    val step: Int = 1,
    val unit: String = "",
    val enabled: Boolean = true,
    val status: YSettingStatus = YSettingStatus.NORMAL,
    val statusText: String = "",
    val favorite: Boolean = false,
    val pinned: Boolean = false,
    val moduleOverride: Boolean = false,
    val dependencies: List<String> = emptyList(),
    val notice: String = ""
) {
    init {
        require(key.isNotBlank()) { "Setting key required" }
        require(type != YSettingType.CHOICE || choices.isNotEmpty()) { "Choice setting requires choices: $key" }
        require(type != YSettingType.SLIDER || max > min) { "Slider range invalid: $key" }
        require(step > 0) { "Step must be positive: $key" }
    }
}

data class YSettingsSection(
    val id: String,
    val title: String,
    val icon: String = "",
    val settings: List<YSettingDescriptor>
)

data class YSettingsCategory(
    val id: String,
    val title: String,
    val icon: String = "",
    val summary: String = "",
    val sections: List<YSettingsSection>
)

class YSettingsCatalog(categories: List<YSettingsCategory>) {
    val categories: List<YSettingsCategory> = categories.toList()

    init {
        val keys = all().map { it.key }
        require(keys.size == keys.toSet().size) { "Duplicate setting key in catalog" }
    }

    fun all(): List<YSettingDescriptor> = categories.flatMap { category ->
        category.sections.flatMap { it.settings }
    }

    fun byKey(key: String): YSettingDescriptor? = all().firstOrNull { it.key == key }

    fun search(query: String): List<YSettingDescriptor> {
        val q = query.trim()
        if (q.isEmpty()) return all()
        return all().filter { item ->
            listOf(
                item.key, item.title, item.summary, item.description, item.keywords, item.category, item.section,
                item.choices.joinToString(" ") { "${it.id} ${it.label}" }
            ).any { it.contains(q, ignoreCase = true) }
        }
    }

    fun categoriesFor(query: String): List<YSettingsCategory> {
        val matches = search(query).map { it.key }.toSet()
        if (matches.isEmpty()) return emptyList()
        return categories.mapNotNull { category ->
            val sections = category.sections.mapNotNull { section ->
                val settings = section.settings.filter { it.key in matches }
                if (settings.isEmpty()) null else section.copy(settings = settings)
            }
            if (sections.isEmpty()) null else category.copy(sections = sections)
        }
    }
}
