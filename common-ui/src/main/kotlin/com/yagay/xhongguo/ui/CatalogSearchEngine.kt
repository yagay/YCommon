package com.yagay.xhongguo.ui

import com.yagay.common.SettingsTools

/**
 * Encapsulates catalog search indexing, query matching, and text filtering logic.
 * Keeps memory overhead minimal by maintaining lightweight text entries only.
 */
class CatalogSearchEngine {
    private val index = CatalogSearchIndex()
    private var dirty = true

    fun markDirty() { dirty = true }
    fun isDirty(): Boolean = dirty

    fun updateIndex(entries: Map<String, String>) {
        index.replace(entries)
        dirty = false
    }

    fun match(query: String): Set<String> {
        if (query.isBlank()) return emptySet()
        return index.matching(query)
    }

    fun matches(query: String, text: String): Boolean {
        return SettingsTools.matches(query, text)
    }

    fun clear() {
        index.clear()
        dirty = true
    }
}
