package com.yagay.common.hosted

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.yagay.common.ui.CommonIcons
import com.yagay.common.ui.R

/** Media-card grid with selection mode, batch helpers, drag reorder, swipe actions and load-more. */
class YHostedRichGrid internal constructor(private val ui: YHostedUi, columns: Int = 2) : FrameLayout(ui.theme.context) {
    private val t = ui.theme
    private val recycler = RecyclerView(t.context).apply {
        layoutManager = GridLayoutManager(t.context, columns.coerceIn(1, 4))
        setBackgroundColor(t.page)
        clipToPadding = false
        setPadding(t.dp(6), t.dp(6), t.dp(6), t.dp(12))
    }
    private val emptyView: TextView = t.label("", t.metrics.bodyText, t.secondary).apply {
        gravity = Gravity.CENTER
        setPadding(t.dp(16), t.dp(32), t.dp(16), t.dp(32))
        visibility = View.GONE
    }
    private val adapter = GridAdapter()
    private var items: List<YHostedMediaItem> = emptyList()
    private var listener: YHostedGridListener? = null
    private var selectionObserver: java.util.function.Consumer<Set<String>>? = null
    private var selectionMode = false
    private var allowSelection = true
    private var allowDrag = false
    private var loadMore = false
    private val selected = LinkedHashSet<String>()
    private var emptyText = ""
    private var onSwipe: ((Int, YHostedMediaItem) -> Unit)? = null
    private var touchHelper: ItemTouchHelper? = null

    init {
        addView(recycler, LayoutParams(-1, -1))
        addView(emptyView, LayoutParams(-1, -2).apply { gravity = Gravity.CENTER })
        recycler.adapter = adapter
        applyTouchHelper()
    }

    fun setItems(items: List<YHostedMediaItem>) {
        this.items = items.toList()
        val ids = this.items.map { it.id }.toSet()
        selected.retainAll(ids)
        if (selected.isEmpty()) selectionMode = false
        refreshEmpty()
        adapter.notifyDataSetChanged()
    }
    fun items(): List<YHostedMediaItem> = items
    fun setColumns(columns: Int) {
        val count = columns.coerceIn(1, 4)
        (recycler.layoutManager as GridLayoutManager).spanCount = count
        adapter.notifyDataSetChanged()
    }
    fun columns(): Int = (recycler.layoutManager as GridLayoutManager).spanCount
    fun setEmptyText(text: String) { emptyText = text; refreshEmpty() }
    fun setListener(listener: YHostedGridListener?) { this.listener = listener }
    fun setSelectionObserver(observer: java.util.function.Consumer<Set<String>>?) { selectionObserver = observer }
    fun setOnGridListener(listener: YHostedGridListener?) = setListener(listener)
    fun setSelectionAllowed(enabled: Boolean) { allowSelection = enabled; if (!enabled) clearSelection() }
    fun setLoadMoreEnabled(enabled: Boolean) { loadMore = enabled; adapter.notifyDataSetChanged() }
    fun setDragEnabled(enabled: Boolean) { allowDrag = enabled; applyTouchHelper() }
    fun setSwipeAction(action: ((Int, YHostedMediaItem) -> Unit)?) { onSwipe = action; applyTouchHelper() }
    fun notifyChanged() { adapter.notifyDataSetChanged() }
    fun scrollToTop() { recycler.scrollToPosition(0) }
    fun scrollToPosition(position: Int) {
        val index = position.coerceIn(0, maxOf(0, items.size - 1))
        recycler.scrollToPosition(index)
    }
    fun recyclerView(): RecyclerView = recycler

    fun isSelectionMode(): Boolean = selectionMode
    fun selectedIds(): Set<String> = LinkedHashSet(selected)
    fun selectedCount(): Int = selected.size
    fun selectedItems(): List<YHostedMediaItem> = items.filter { it.id in selected }

    fun enterSelectionMode() {
        if (!allowSelection || items.isEmpty()) return
        selectionMode = true
        adapter.notifyDataSetChanged()
        notifySelection()
    }
    fun exitSelectionMode() {
        selectionMode = false
        selected.clear()
        adapter.notifyDataSetChanged()
        notifySelection()
    }
    fun toggleSelection(id: String) {
        if (!allowSelection) return
        if (id in selected) selected.remove(id) else selected.add(id)
        if (selected.isEmpty()) selectionMode = false else selectionMode = true
        adapter.notifyDataSetChanged()
        notifySelection()
    }
    fun selectAll() {
        if (!allowSelection) return
        selected.clear()
        items.filter { it.enabled }.forEach { selected.add(it.id) }
        selectionMode = selected.isNotEmpty()
        adapter.notifyDataSetChanged()
        notifySelection()
    }
    fun clearSelection() {
        selected.clear()
        selectionMode = false
        adapter.notifyDataSetChanged()
        notifySelection()
    }
    fun invertSelection() {
        if (!allowSelection) return
        val next = LinkedHashSet<String>()
        items.filter { it.enabled && it.id !in selected }.forEach { next.add(it.id) }
        selected.clear()
        selected.addAll(next)
        selectionMode = selected.isNotEmpty()
        adapter.notifyDataSetChanged()
        notifySelection()
    }

    private fun notifySelection() {
        val ids = selectedIds()
        listener?.onSelectionChanged(ids)
        selectionObserver?.accept(ids)
    }

    private fun refreshEmpty() {
        val empty = items.isEmpty()
        emptyView.text = emptyText.ifBlank { ui.hostedString(R.string.yc_hosted_empty) }
        emptyView.visibility = if (empty) View.VISIBLE else View.GONE
        recycler.visibility = if (empty) View.GONE else View.VISIBLE
    }

    private fun applyTouchHelper() {
        touchHelper?.attachToRecyclerView(null)
        if (!allowDrag && onSwipe == null) { touchHelper = null; return }
        val callback = object : ItemTouchHelper.SimpleCallback(
            if (allowDrag) ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.START or ItemTouchHelper.END else 0,
            if (onSwipe != null) ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT else 0
        ) {
            override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from < 0 || to < 0 || from >= items.size || to >= items.size) return false
                val mutable = items.toMutableList()
                val moved = mutable.removeAt(from)
                mutable.add(to, moved)
                items = mutable
                adapter.notifyItemMoved(from, to)
                return true
            }
            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.bindingAdapterPosition
                val item = items.getOrNull(position) ?: return
                adapter.notifyItemChanged(position)
                onSwipe?.invoke(position, item)
            }
            override fun isLongPressDragEnabled(): Boolean = allowDrag
            override fun isItemViewSwipeEnabled(): Boolean = onSwipe != null
        }
        touchHelper = ItemTouchHelper(callback).also { it.attachToRecyclerView(recycler) }
    }

    private inner class GridAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount(): Int = items.size + if (loadMore && items.isNotEmpty()) 1 else 0
        override fun getItemViewType(position: Int): Int = if (position >= items.size) TYPE_FOOTER else TYPE_ITEM

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            return if (viewType == TYPE_FOOTER) FooterHolder(LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(t.dp(8), t.dp(8), t.dp(8), t.dp(8))
            }.also { row ->
                row.addView(t.textAction(ui.hostedString(R.string.yc_hosted_load_more), t.accent) { listener?.onLoadMore() })
            })
            else ItemHolder(CardView())
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is ItemHolder) holder.bind(items[position])
        }
    }

    private class FooterHolder(view: View) : RecyclerView.ViewHolder(view)

    private inner class CardView : LinearLayout(t.context) {
        private val image = YHostedImageView(t.context, 16f, 10f).apply {
            layoutParams = LayoutParams(-1, t.dp(108))
            cornerRadiusDp = 10
            setBackgroundColor(t.muted)
        }
        private val iconView = View(t.context)
        private val badgeView = t.pill("")
        private val checkView = android.widget.CheckBox(t.context)
        private val titleView = t.label("", 14, t.text, true).apply { maxLines = 2 }
        private val subtitleView = t.label("", 12, t.secondary).apply { maxLines = 2 }
        private val metaView = t.label("", 11, t.secondary).apply { maxLines = 1 }
        private val progress = android.widget.ProgressBar(t.context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(t.accent)
        }
        private val imageHolder = FrameLayout(t.context)
        private val actionButton = ui.iconButton("tune", ui.hostedString(R.string.yc_hosted_more)) {}
        private var current: YHostedMediaItem? = null

        init {
            orientation = VERTICAL
            setPadding(t.dp(8), t.dp(8), t.dp(8), t.dp(8))
            background = t.card()
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                val gap = t.dp(5)
                setMargins(gap, gap, gap, gap)
            }
            imageHolder.addView(image, FrameLayout.LayoutParams(-1, t.dp(108)))
            imageHolder.addView(iconView, FrameLayout.LayoutParams(t.dp(40), t.dp(40), Gravity.CENTER).apply { })
            imageHolder.addView(badgeView, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
                leftMargin = t.dp(6); topMargin = t.dp(6)
            })
            imageHolder.addView(checkView, FrameLayout.LayoutParams(t.dp(32), t.dp(32), Gravity.TOP or Gravity.END).apply {
                rightMargin = t.dp(4); topMargin = t.dp(4)
            })
            addView(imageHolder, LayoutParams(-1, t.dp(108)))
            val titleRow = LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(titleView, LayoutParams(0, -2, 1f))
                addView(actionButton, LayoutParams(t.dp(30), t.dp(30)))
            }
            addView(titleRow, LayoutParams(-1, -2).apply { topMargin = t.dp(6) })
            addView(subtitleView, LayoutParams(-1, -2).apply { topMargin = t.dp(2) })
            addView(metaView, LayoutParams(-1, -2).apply { topMargin = t.dp(2) })
            addView(progress, LayoutParams(-1, t.dp(5)).apply { topMargin = t.dp(4) })
        }

        fun bind(item: YHostedMediaItem) {
            current = item
            titleView.text = item.title
            titleView.setTextColor(if (item.enabled) t.text else t.secondary)
            subtitleView.text = item.subtitle
            subtitleView.visibility = if (item.subtitle.isBlank()) View.GONE else View.VISIBLE
            metaView.text = item.meta
            metaView.visibility = if (item.meta.isBlank()) View.GONE else View.VISIBLE
            badgeView.text = item.badge
            badgeView.visibility = if (item.badge.isBlank()) View.GONE else View.VISIBLE
            badgeView.setTextColor(ui.toneColor(item.badgeTone))
            badgeView.background = t.shape(Color.rgb(
                (Color.red(t.surface) * 0.85f + Color.red(ui.toneColor(item.badgeTone)) * 0.15f).toInt(),
                (Color.green(t.surface) * 0.85f + Color.green(ui.toneColor(item.badgeTone)) * 0.15f).toInt(),
                (Color.blue(t.surface) * 0.85f + Color.blue(ui.toneColor(item.badgeTone)) * 0.15f).toInt()
            ), 50)
            val hasUrl = item.imageUrl.isNotBlank()
            val hasPackage = item.packageName.isNotBlank()
            if (hasUrl) {
                iconView.visibility = View.GONE
                image.visibility = View.VISIBLE
                image.setImageUrl(item.imageUrl)
            } else if (hasPackage) {
                image.visibility = View.VISIBLE
                image.setImageDrawable(null)
                iconView.visibility = View.GONE
                YAppIconLoader.load(image, item.packageName, 128, "grid")
            } else {
                image.visibility = View.GONE
                iconView.visibility = View.VISIBLE
                iconView.background = CommonIcons.drawable(item.icon ?: "file", t.secondary)
            }
            progress.visibility = if (item.progress in 0..100) View.VISIBLE else View.GONE
            progress.progress = item.progress.coerceIn(0, 100)
            checkView.visibility = if (selectionMode || selected.contains(item.id)) View.VISIBLE else View.GONE
            checkView.isChecked = selected.contains(item.id)
            checkView.isEnabled = item.enabled
            alpha = if (item.enabled) 1f else 0.5f
            setOnClickListener {
                if (!item.enabled) return@setOnClickListener
                if (selectionMode) toggleSelection(item.id) else listener?.onItemClick(adapterPositionOf(item), item)
            }
            setOnLongClickListener {
                if (!allowSelection || !item.enabled) return@setOnLongClickListener false
                val consumed = listener?.onItemLongClick(adapterPositionOf(item), item) ?: false
                if (!consumed) toggleSelection(item.id)
                true
            }
            actionButton.setOnClickListener { listener?.onItemAction(adapterPositionOf(item), item, "menu") }
        }

        private fun adapterPositionOf(item: YHostedMediaItem): Int = items.indexOfFirst { it.id == item.id }
    }

    private inner class ItemHolder(val card: CardView) : RecyclerView.ViewHolder(card) {
        fun bind(item: YHostedMediaItem) = card.bind(item)
    }

    companion object {
        private const val TYPE_ITEM = 0
        private const val TYPE_FOOTER = 1
    }
}
