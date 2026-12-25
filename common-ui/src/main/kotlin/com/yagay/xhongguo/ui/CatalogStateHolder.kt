package com.yagay.xhongguo.ui

import com.yagay.common.SettingsPosition
import com.yagay.common.CommonSettingsTransactions

/**
 * Manages UI state, positions, committed setting values, and draft transactions for catalog views.
 */
class CatalogStateHolder {
    val positions = SettingsPosition()
    val transactions = CommonSettingsTransactions()

    private val committed = LinkedHashMap<String, Any>()
    private val typedDraft = LinkedHashMap<String, Any>()
    private var dirty = false
    private var editRevision = 0L

    fun commitAll(values: Map<String, Any>) {
        committed.clear()
        committed.putAll(values)
        typedDraft.clear()
        typedDraft.putAll(values)
        dirty = false
    }

    fun putDraft(key: String, value: Any) {
        typedDraft[key] = value
        dirty = true
        editRevision++
    }

    fun getDraft(key: String): Any? = typedDraft[key]
    fun getCommitted(key: String): Any? = committed[key]

    fun draftMap(): Map<String, Any> = typedDraft.toMap()
    fun committedMap(): Map<String, Any> = committed.toMap()

    fun isDirty(): Boolean = dirty
    fun editRevision(): Long = editRevision

    fun markClean() {
        dirty = false
    }

    fun clear() {
        committed.clear()
        typedDraft.clear()
        dirty = false
    }
}
