package com.yagay.common

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.Editable
import android.text.TextWatcher
import android.widget.*
import com.yagay.xhongguo.ui.UiTheme
import com.yagay.xhongguo.ui.UiDialogs
import java.util.concurrent.Executors
import java.util.function.BooleanSupplier
import java.util.function.Supplier

/** Shared diagnostic UI, independent of hook AAR. Consumer supplies an authorized snapshot/clear
 * port and handles the Storage Access Framework result. All file work runs off UI thread. */
object CommonDiagnosticPanel {
    @JvmStatic fun createExportIntent(): Intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "application/zip"
        putExtra(Intent.EXTRA_TITLE, "YCommon-diagnostic-${java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))}.zip")
    }

    /** Call on a worker after the user selects a destination; propagates failure to caller. */
    @JvmStatic fun writeExport(context: Context, uri: Uri, snapshot: Supplier<Map<String,String>>) {
        require(uri.scheme == "content") { "Storage Access Framework content URI required" }
        val sections = snapshot.get()
        require(sections.isNotEmpty()) { "Empty diagnostic snapshot" }
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot open export destination")
        stream.use { ReportZip.writeTree(it, sections) }
    }

    /** Optional streaming export for an engine's full-history writer. */
    @JvmStatic fun writeFullExport(context:Context,uri:Uri,writer:java.util.function.Consumer<java.io.OutputStream>){
        require(uri.scheme=="content")
        val stream=context.contentResolver.openOutputStream(uri,"wt")?:error("Cannot open export destination")
        stream.use{writer.accept(it)}
    }
    /** Launch on main thread. Export callback launches createExportIntent; caller reports write result. */
    @JvmStatic fun show(theme: UiTheme, snapshot: Supplier<Map<String,String>>, clear: BooleanSupplier,
                        export: Runnable): AlertDialog {
        val ctx = theme.context
        val body = UiDialogs.content(theme)
        val search = EditText(ctx).apply { hint = "搜索日志"; isSingleLine = true; setTextColor(theme.text) }
        val severity = Spinner(ctx)
        val levels = listOf("全部级别","DEBUG","INFO","WARN","ERROR")
        severity.adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, levels)
        val source = Spinner(ctx)
        val status = TextView(ctx).apply { setTextColor(theme.secondary); text = "正在加载诊断记录…" }
        val records = TextView(ctx).apply { setTextColor(theme.text); textSize = 12f; setTextIsSelectable(true) }
        val scroll = ScrollView(ctx).apply {
            isFillViewport = false
            addView(records)
        }
        val refresh = Button(ctx).apply { text = "刷新" }
        val clearButton = Button(ctx).apply { text = "清理日志" }
        body.addView(search)
        body.addView(severity)
        body.addView(source)
        body.addView(status)
        body.addView(scroll, LinearLayout.LayoutParams(-1, theme.dp(300)))
        body.addView(refresh)
        body.addView(clearButton)
        val executor = Executors.newSingleThreadExecutor()
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var active = true
        var data: Map<String,String> = emptyMap()
        var names: List<String> = emptyList()
        fun render() {
            val selected = names.getOrNull(source.selectedItemPosition)
            val raw = selected?.let { data[it] } ?: ""
            val level = levels.getOrElse(severity.selectedItemPosition) { levels[0] }
            val query = search.text.toString().trim()
            val rows = raw.lineSequence().filter {
                (level == levels[0] || it.contains("level=$level ")) &&
                    (query.isEmpty() || it.contains(query, ignoreCase = true))
            }.toList()
            val shown = rows.takeLast(600).joinToString("\n")
            records.text = if (shown.isEmpty()) "没有符合条件的记录" else shown.takeLast(96 * 1024)
            status.text = "匹配 ${rows.size} 行 · 最多显示末尾 600 行 / 96 KB"
        }
        fun load() {
            if (!active) return
            refresh.isEnabled = false; clearButton.isEnabled = false
            status.text = "正在加载诊断记录…"
            executor.execute {
                val loaded = runCatching { snapshot.get() }
                handler.post {
                    if (!active) return@post
                    refresh.isEnabled = true; clearButton.isEnabled = true
                    loaded.onSuccess { next ->
                        data = next
                        val old = names.getOrNull(source.selectedItemPosition)
                        names = next.keys.sortedWith(compareBy<String> { if (it == "timeline.txt") 0 else if (it == "manifest.txt") 1 else 2 }.thenBy { it })
                        source.adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, names)
                        source.setSelection((old?.let { names.indexOf(it) } ?: 0).coerceAtLeast(0))
                        render()
                    }.onFailure { status.text = "读取失败：${it.javaClass.simpleName}" }
                }
            }
        }
        val selectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) = render()
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }
        severity.onItemSelectedListener = selectedListener
        source.onItemSelectedListener = selectedListener
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = render()
            override fun afterTextChanged(s: Editable?) {}
        })
        refresh.setOnClickListener { load() }
        clearButton.setOnClickListener {
            UiDialogs.show(AlertDialog.Builder(ctx).setTitle("清理诊断日志？")
                .setMessage("删除已有日志文件，其他进程正在产生的新日志仍可能出现。")
                .setNegativeButton("取消", null).setPositiveButton("清理") { _, _ ->
                    if (active) {
                        refresh.isEnabled = false; clearButton.isEnabled = false
                        executor.execute {
                            val ok = runCatching { clear.getAsBoolean() }.getOrDefault(false)
                            handler.post {
                                if (!active) return@post
                                Toast.makeText(ctx, if (ok) "已有日志已清理" else "部分日志未清理", Toast.LENGTH_SHORT).show()
                                load()
                            }
                        }
                    }
                }, theme)
        }
        val dialog = UiDialogs.show(AlertDialog.Builder(ctx)
            .setTitle("诊断日志").setView(body).setNegativeButton("关闭", null)
            .setPositiveButton("导出 ZIP", null), theme)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { export.run() }
        dialog.setOnDismissListener { active = false; executor.shutdownNow() }
        load()
        return dialog
    }
}
