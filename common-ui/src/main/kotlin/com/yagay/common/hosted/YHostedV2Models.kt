package com.yagay.common.hosted

import android.content.Intent
import java.util.function.Consumer

/** Navigation destination for bottom bars, rails and tabs. */
data class YHostedNavItem @JvmOverloads constructor(
    val id: String,
    val title: String,
    val icon: String = "circle",
    val badge: String = ""
)

/** Media/cover card used by grids, carousels and rich lists. */
class YHostedMediaItem @JvmOverloads constructor(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val badge: String = "",
    val badgeTone: YHostedTone = YHostedTone.NEUTRAL,
    val imageUrl: String = "",
    val icon: String? = null,
    val packageName: String = "",
    val progress: Int = -1,
    val enabled: Boolean = true,
    val meta: String = ""
)

/** Filter chip model for search/filter bars. */
data class YHostedFilterChip @JvmOverloads constructor(
    val id: String,
    val label: String,
    val selected: Boolean = false,
    val count: Int = -1
)

enum class YHostedFieldType { TEXT, NUMBER, PASSWORD, MULTILINE, SWITCH, CHOICE, MULTI_CHOICE, SLIDER, DATE, TIME, COLOR, SECTION }

/** Schema-driven form field. */
data class YHostedSchemaField @JvmOverloads constructor(
    val id: String,
    val label: String,
    val type: YHostedFieldType = YHostedFieldType.TEXT,
    val summary: String = "",
    val placeholder: String = "",
    val defaultValue: String = "",
    val required: Boolean = false,
    val advanced: Boolean = false,
    val options: List<String> = emptyList(),
    val visibleWhenField: String = "",
    val visibleWhenValue: String = "",
    val min: Int = 0,
    val max: Int = 100,
    val step: Int = 1,
    val validator: ((String) -> String?)? = null
)

data class YHostedFormSchema @JvmOverloads constructor(
    val title: String,
    val fields: List<YHostedSchemaField>,
    val note: String = ""
)

/** Permission/capability status row. */
class YHostedPermissionItem @JvmOverloads constructor(
    val id: String,
    val title: String,
    val description: String = "",
    val granted: Boolean = false,
    val required: Boolean = false,
    val actionLabel: String = "",
    val onAction: Runnable? = null,
    val settings: Intent? = null
)

data class YHostedPermissionGroup constructor(
    val title: String,
    val items: List<YHostedPermissionItem>
)

data class YHostedChartSeries @JvmOverloads constructor(
    val name: String,
    val values: List<Float>,
    val color: Int? = null
)

enum class YHostedLogLevel { VERBOSE, DEBUG, INFO, WARN, ERROR }

data class YHostedLogEntry constructor(
    val timestamp: String,
    val level: YHostedLogLevel,
    val tag: String,
    val message: String
)

data class YHostedDiffItem @JvmOverloads constructor(
    val title: String,
    val before: String,
    val after: String,
    val changed: Boolean = before != after,
    val tone: YHostedTone = if (changed) YHostedTone.WARNING else YHostedTone.NEUTRAL
)

data class YHostedEvidenceItem @JvmOverloads constructor(
    val title: String,
    val detail: String,
    val group: String = "",
    val tone: YHostedTone = YHostedTone.NEUTRAL
)

data class YHostedAppEntry @JvmOverloads constructor(
    val packageName: String,
    val label: String,
    val version: String = "",
    val system: Boolean = false,
    val icon: android.graphics.Bitmap? = null
)

data class YHostedDownloadItem @JvmOverloads constructor(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val progress: Int = -1,
    val state: String = "",
    val tone: YHostedTone = YHostedTone.NEUTRAL,
    val paused: Boolean = false,
    val finished: Boolean = false,
    val failed: Boolean = false
)

data class YHostedFileEntry @JvmOverloads constructor(
    val id: String,
    val name: String,
    val path: String = "",
    val directory: Boolean = false,
    val bytes: Long = -1,
    val modified: Long = -1,
    val mime: String = "",
    val selected: Boolean = false
)

data class YHostedBackupStep @JvmOverloads constructor(
    val id: String,
    val title: String,
    val summary: String = "",
    val status: String = "",
    val tone: YHostedTone = YHostedTone.NEUTRAL,
    val enabled: Boolean = true
)

data class YHostedUpdateInfo @JvmOverloads constructor(
    val version: String,
    val notes: String = "",
    val publishedAt: String = "",
    val downloadUrl: String = "",
    val mandatory: Boolean = false,
    val currentVersion: String = ""
)

data class YHostedBreadcrumb constructor(
    val id: String,
    val label: String
)

data class YHostedAccordionSection @JvmOverloads constructor(
    val id: String,
    val title: String,
    val summary: String = "",
    val items: List<YHostedListItem> = emptyList(),
    val expanded: Boolean = false
)

/** Builder-friendly callback holder used by template views. */
class YHostedTemplateActions @JvmOverloads constructor(
    val onRefresh: Runnable? = null,
    val onPrimary: Runnable? = null,
    val onSecondary: Runnable? = null,
    val onExport: Runnable? = null,
    val onImport: Runnable? = null
)

/** Mutable schema form values backed by string keys. */
class YHostedFormValues @JvmOverloads constructor(initial: Map<String, String> = emptyMap()) {
    private val values = LinkedHashMap(initial)

    fun put(key: String, value: String): YHostedFormValues { values[key] = value; return this }
    fun get(key: String): String = values[key].orEmpty()
    fun remove(key: String): String? = values.remove(key)
    fun contains(key: String): Boolean = values.containsKey(key)
    fun asMap(): Map<String, String> = LinkedHashMap(values)
    fun clear() = values.clear()
}

/** Simple paging helper shared by grid/list templates. */
class YHostedPagingState @JvmOverloads constructor(
    var pageSize: Int = 40,
    var page: Int = 0
) {
    val offset: Int get() = page * pageSize
    fun next(): Int = ++page
    fun reset() { page = 0 }
}

/** Receives selection and action callbacks from hosted grid/list templates. */
interface YHostedGridListener {
    fun onItemClick(index: Int, item: YHostedMediaItem) {}
    fun onItemLongClick(index: Int, item: YHostedMediaItem): Boolean = false
    fun onItemAction(index: Int, item: YHostedMediaItem, actionId: String) {}
    fun onSelectionChanged(selectedIds: Set<String>) {}
    fun onLoadMore() {}
}

class YHostedGridListenerAdapter @JvmOverloads constructor(
    private val click: Consumer<Int>? = null,
    private val longClick: java.util.function.BiPredicate<Int, YHostedMediaItem>? = null,
    private val selection: Consumer<Set<String>>? = null,
    private val loadMore: Runnable? = null,
    private val action: ((Int, YHostedMediaItem, String) -> Unit)? = null
) : YHostedGridListener {
    override fun onItemClick(index: Int, item: YHostedMediaItem) { click?.accept(index) }
    override fun onItemLongClick(index: Int, item: YHostedMediaItem): Boolean = longClick?.test(index, item) ?: false
    override fun onItemAction(index: Int, item: YHostedMediaItem, actionId: String) { action?.invoke(index, item, actionId) }
    override fun onSelectionChanged(selectedIds: Set<String>) { selection?.accept(selectedIds) }
    override fun onLoadMore() { loadMore?.run() }
}
