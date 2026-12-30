package com.yagay.common.hosted

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import com.yagay.common.ui.R
import java.util.Calendar
import java.util.Locale
import java.util.function.BiConsumer
import java.util.function.Consumer

data class YHostedPickerOption @JvmOverloads constructor(
    val id: String,
    val label: String,
    val summary: String = "",
    val group: String = "",
    val locked: Boolean = false,
    val history: Boolean = false
)

/** Calendar date picker. */
class YHostedDatePickerDialog internal constructor(
    private val ui: YHostedUi,
    initialMillis: Long,
    private val onPicked: Consumer<Long>
) {
    private val calendar = Calendar.getInstance().apply { timeInMillis = if (initialMillis > 0) initialMillis else System.currentTimeMillis() }
    private var dialog: DatePickerDialog? = null

    fun show(): DatePickerDialog {
        val picker = DatePickerDialog(ui.theme.dialogContext(), { _, year, month, day ->
            val result = Calendar.getInstance().apply {
                timeInMillis = calendar.timeInMillis
                set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            onPicked.accept(result.timeInMillis)
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH))
        dialog = picker
        picker.show()
        return picker
    }
    fun dismiss() { dialog?.dismiss() }
}

/** Clock time picker returning minutes since midnight in a Calendar. */
class YHostedTimePickerDialog internal constructor(
    private val ui: YHostedUi,
    initialMinutes: Int,
    private val onPicked: BiConsumer<Int, Int>
) {
    private var dialog: TimePickerDialog? = null
    private val hour = if (initialMinutes >= 0) initialMinutes / 60 else 0
    private val minute = if (initialMinutes >= 0) initialMinutes % 60 else 0

    fun show(): TimePickerDialog {
        val picker = TimePickerDialog(ui.theme.dialogContext(), { _, h, m -> onPicked.accept(h, m) }, hour, minute, true)
        dialog = picker
        picker.show()
        return picker
    }
    fun dismiss() { dialog?.dismiss() }
}

/** Sequential start/end date range picker. */
class YHostedDateRangePicker internal constructor(
    private val ui: YHostedUi,
    private val initialStart: Long,
    private val initialEnd: Long,
    private val onPicked: BiConsumer<Long, Long>
) {
    private var startValue = initialStart
    private var endValue = initialEnd
    private var active: DatePickerDialog? = null

    fun show(): DatePickerDialog {
        val picker = DatePickerDialog(ui.theme.dialogContext(), { _, year, month, day ->
            startValue = Calendar.getInstance().apply {
                set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            showEnd()
        }, yearOf(startValue), monthOf(startValue), dayOf(startValue))
        active = picker
        picker.show()
        return picker
    }

    private fun showEnd() {
        val picker = DatePickerDialog(ui.theme.dialogContext(), { _, year, month, day ->
            val end = Calendar.getInstance().apply {
                set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
            }.timeInMillis
            endValue = if (end < startValue) startValue else end
            onPicked.accept(startValue, endValue)
        }, yearOf(endValue), monthOf(endValue), dayOf(endValue))
        active = picker
        picker.show()
    }

    fun dismiss() { active?.dismiss() }
    private fun yearOf(value: Long): Int = Calendar.getInstance().apply { timeInMillis = value }.get(Calendar.YEAR)
    private fun monthOf(value: Long): Int = Calendar.getInstance().apply { timeInMillis = value }.get(Calendar.MONTH)
    private fun dayOf(value: Long): Int = Calendar.getInstance().apply { timeInMillis = value }.get(Calendar.DAY_OF_MONTH)
}

/** Color palette + hex input picker. */
class YHostedColorPickerDialog internal constructor(
    private val ui: YHostedUi,
    initialColor: Int,
    private val onPicked: Consumer<Int>
) : Dialog(ui.theme.dialogContext()) {
    private val t = ui.theme
    private var selected = initialColor
    private val preview = View(t.context).apply { setBackgroundColor(selected) }
    private val hex = EditText(t.context).apply {
        setText(String.format(Locale.US, "#%06X", selected and 0xFFFFFF))
        hint = "#RRGGBB"
        setSingleLine(true)
        setTextColor(t.text)
        setHintTextColor(t.secondary)
    }
    private val palette = intArrayOf(
        0xFF000000.toInt(), 0xFF424242.toInt(), 0xFF9E9E9E.toInt(), 0xFFFFFFFF.toInt(),
        0xFFE53935.toInt(), 0xFFD81B60.toInt(), 0xFF8E24AA.toInt(), 0xFF5E35B1.toInt(),
        0xFF3949AB.toInt(), 0xFF1E88E5.toInt(), 0xFF039BE5.toInt(), 0xFF00ACC1.toInt(),
        0xFF00897B.toInt(), 0xFF43A047.toInt(), 0xFF7CB342.toInt(), 0xFFFDD835.toInt(),
        0xFFFB8C00.toInt(), 0xFFF4511E.toInt(), 0xFF6D4C41.toInt(), 0xFF546E7A.toInt()
    )

    init {
        val root = LinearLayout(t.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(t.dp(16), t.dp(16), t.dp(16), t.dp(12))
            setBackgroundColor(t.surface)
        }
        root.addView(t.label(ui.hostedString(R.string.yc_hosted_palette), 16, t.text, true))
        val grid = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
        palette.toList().chunked(5).forEach { rowColors ->
            val row = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL }
            rowColors.forEach { color ->
                val swatch = View(t.context).apply {
                    setBackgroundColor(color)
                    background = t.shape(color, 50).apply { setStroke(t.dp(1), t.outline) }
                    setOnClickListener { selected = color; update(); hex.setText(String.format(Locale.US, "#%06X", color and 0xFFFFFF)) }
                }
                row.addView(swatch, LinearLayout.LayoutParams(0, t.dp(36), 1f).apply { setMargins(t.dp(3), t.dp(3), t.dp(3), t.dp(3)) })
            }
            grid.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
        root.addView(grid, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(8) })
        val previewRow = LinearLayout(t.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(preview, LinearLayout.LayoutParams(t.dp(44), t.dp(44)))
            addView(hex, LinearLayout.LayoutParams(0, t.dp(44), 1f).apply { marginStart = t.dp(10) })
        }
        root.addView(previewRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(8) })
        val actions = LinearLayout(t.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_cancel), t.secondary) { dismiss() })
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_apply), t.accent) {
                val parsed = parseColor(hex.text.toString())
                if (parsed != null) { onPicked.accept(parsed); dismiss() }
            })
        }
        root.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(6) })
        setContentView(root)
        update()
    }

    private fun update() {
        preview.background = t.shape(selected, 8).apply { setStroke(t.dp(1), t.outline) }
    }

    private fun parseColor(raw: String): Int? {
        val value = raw.trim().removePrefix("#")
        return try {
            when (value.length) {
                6 -> (0xFF000000.toInt() or value.toLong(16).toInt())
                8 -> value.toLong(16).toInt()
                else -> null
            }
        } catch (_: NumberFormatException) { null }
    }
}

/** Captures the next hardware key event; back is consumed while capturing. */
class YHostedKeyCaptureDialog internal constructor(
    private val ui: YHostedUi,
    private val onCaptured: BiConsumer<Int, String>,
    private val onCancel: Runnable? = null
) : Dialog(ui.theme.dialogContext()) {
    private val t = ui.theme
    private var captured = false
    private val prompt = t.label(ui.hostedString(R.string.yc_hosted_key_capture), 15, t.text).apply { gravity = Gravity.CENTER }

    init {
        val root = LinearLayout(t.context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(t.dp(20), t.dp(24), t.dp(20), t.dp(16))
            setBackgroundColor(t.surface)
            addView(prompt, LinearLayout.LayoutParams(-1, -2))
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_cancel), t.secondary) { cancel() },
                LinearLayout.LayoutParams(-2, -2).apply { topMargin = t.dp(12); gravity = Gravity.CENTER })
        }
        setContentView(root)
        setOnShowListener { window?.decorView?.requestFocus() }
        setOnDismissListener { if (!captured) onCancel?.run() }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                cancelCapture()
                return true
            }
            if (!captured) {
                captured = true
                onCaptured.accept(event.keyCode, KeyEvent.keyCodeToString(event.keyCode))
                dismiss()
            }
        }
        return true
    }

    private fun cancelCapture() {
        if (captured) return
        captured = true
        onCancel?.run()
        dismiss()
    }
}

/** Searchable single/multi picker with groups, history labels and locked options. */
class YHostedMultiPickerDialog internal constructor(
    private val ui: YHostedUi,
    title: String,
    private val options: List<YHostedPickerOption>,
    selectedIds: Set<String>,
    private val single: Boolean,
    private val onApply: Consumer<Set<String>>
) : Dialog(ui.theme.dialogContext()) {
    private val t = ui.theme
    private val selected = LinkedHashSet(selectedIds)
    private val list = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
    private val search: EditText = ui.search(ui.hostedString(R.string.yc_hosted_search))
    private val countLabel = t.label("", 12, t.secondary)
    private var visible: List<YHostedPickerOption> = options

    init {
        val root = LinearLayout(t.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(t.dp(14), t.dp(14), t.dp(14), t.dp(10))
            setBackgroundColor(t.surface)
            addView(t.label(title, 17, t.text, true))
            addView(search, LinearLayout.LayoutParams(-1, t.dp(42)).apply { topMargin = t.dp(8) })
            addView(countLabel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(4) })
            val scroll = ScrollView(t.context).apply { addView(list, ViewGroup.LayoutParams(-1, -2)) }
            addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = t.dp(6) })
            val actions = LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                addView(t.textAction(ui.hostedString(R.string.yc_hosted_select_all), t.accent) {
                    visible.filterNot { it.locked }.forEach { if (single) selected.clear(); selected.add(it.id) }
                    render()
                })
                addView(t.textAction(ui.hostedString(R.string.yc_hosted_clear_selection), t.secondary) { selected.clear(); render() })
                addView(t.textAction(ui.hostedString(R.string.yc_hosted_cancel), t.secondary) { dismiss() })
                addView(t.textAction(ui.hostedString(R.string.yc_hosted_apply), t.accent) {
                    onApply.accept(LinkedHashSet(selected)); dismiss()
                })
            }
            addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(4) })
        }
        setContentView(root)
        window?.setLayout((context.resources.displayMetrics.widthPixels * 0.94f).toInt(), (context.resources.displayMetrics.heightPixels * 0.78f).toInt())
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { render(s?.toString().orEmpty()) }
        })
        render("")
    }

    private fun render(query: String = search.text?.toString().orEmpty()) {
        val needle = query.trim().lowercase(Locale.ROOT)
        visible = options.filter {
            needle.isEmpty() || it.label.lowercase(Locale.ROOT).contains(needle) || it.id.lowercase(Locale.ROOT).contains(needle) || it.summary.lowercase(Locale.ROOT).contains(needle)
        }
        countLabel.text = "${ui.hostedString(R.string.yc_hosted_selected)} ${selected.size}"
        list.removeAllViews()
        var lastGroup = "\u0000"
        visible.forEach { option ->
            if (option.group != lastGroup) {
                lastGroup = option.group
                if (option.group.isNotBlank()) list.addView(t.sectionHint(option.group).apply { setPadding(t.dp(4), t.dp(8), t.dp(4), t.dp(2)) })
            }
            val row = LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = t.dp(46)
                setPadding(t.dp(4), t.dp(4), t.dp(4), t.dp(4))
                addView(t.label(if (option.history) "★ ${option.label}" else option.label, 14, if (option.locked) t.secondary else t.text), LinearLayout.LayoutParams(0, -2, 1f))
                if (option.summary.isNotBlank()) addView(t.label(option.summary, 11, t.secondary), LinearLayout.LayoutParams(-2, -2).apply { marginEnd = t.dp(6) })
                if (option.locked) addView(t.pill("🔒", t.secondary), LinearLayout.LayoutParams(-2, -2).apply { marginEnd = t.dp(4) })
                val check = CheckBox(t.context).apply {
                    isChecked = option.id in selected
                    isEnabled = !option.locked
                    setOnCheckedChangeListener { _, checked ->
                        if (option.locked) return@setOnCheckedChangeListener
                        if (single) {
                            if (checked) { selected.clear(); selected.add(option.id) }
                        } else if (checked) selected.add(option.id) else selected.remove(option.id)
                        countLabel.text = "${ui.hostedString(R.string.yc_hosted_selected)} ${selected.size}"
                    }
                }
                addView(check, LinearLayout.LayoutParams(t.dp(36), t.dp(36)))
                setOnClickListener { if (!option.locked) check.isChecked = !check.isChecked }
            }
            list.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
        if (visible.isEmpty()) list.addView(t.label(ui.hostedString(R.string.yc_hosted_no_results), t.metrics.bodyText, t.secondary).apply { setPadding(t.dp(8), t.dp(20), t.dp(8), t.dp(20)) })
    }
}

/** Application picker with icons, search, protected packages and multi-selection. */
class YHostedAppPickerDialog internal constructor(
    private val ui: YHostedUi,
    title: String,
    protectedPackages: Set<String>,
    selectedPackages: Set<String>,
    private val includeSystem: Boolean,
    private val onApply: Consumer<List<YHostedAppEntry>>
) : Dialog(ui.theme.dialogContext()) {
    private val t = ui.theme
    private val protectedSet = protectedPackages.toSet()
    private val selected = LinkedHashSet(selectedPackages)
    private val list = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
    private val search: EditText = ui.search(ui.hostedString(R.string.yc_hosted_search))
    private val countLabel = t.label("", 12, t.secondary)
    private var allApps: List<YHostedAppEntry> = emptyList()

    init {
        val root = LinearLayout(t.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(t.dp(14), t.dp(14), t.dp(14), t.dp(10))
            setBackgroundColor(t.surface)
            addView(t.label(title, 17, t.text, true))
            addView(search, LinearLayout.LayoutParams(-1, t.dp(42)).apply { topMargin = t.dp(8) })
            addView(countLabel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(4) })
            val scroll = ScrollView(t.context).apply { addView(list, ViewGroup.LayoutParams(-1, -2)) }
            addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = t.dp(6) })
            val actions = LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                addView(t.textAction(ui.hostedString(R.string.yc_hosted_cancel), t.secondary) { dismiss() })
                addView(t.textAction(ui.hostedString(R.string.yc_hosted_apply), t.accent) {
                    onApply.accept(allApps.filter { it.packageName in selected }); dismiss()
                })
            }
            addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(4) })
        }
        setContentView(root)
        window?.setLayout((context.resources.displayMetrics.widthPixels * 0.94f).toInt(), (context.resources.displayMetrics.heightPixels * 0.82f).toInt())
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { render(s?.toString().orEmpty()) }
        })
        countLabel.text = "${ui.hostedString(R.string.yc_hosted_selected)} ${selected.size}"
        Thread {
            val loaded = loadApps()
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                allApps = loaded
                render("")
            }
        }.start()
    }

    private fun loadApps(): List<YHostedAppEntry> {
        val pm = context.packageManager
        val result = LinkedHashMap<String, YHostedAppEntry>()
        try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(intent, 0)
            resolved.forEach { info ->
                val app = info.activityInfo.applicationInfo
                val pkg = app.packageName
                if (!includeSystem && (app.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) return@forEach
                val label = info.loadLabel(pm).toString()
                val version = try { pm.getPackageInfo(pkg, 0).versionName ?: "" } catch (_: Exception) { "" }
                result[pkg] = YHostedAppEntry(pkg, label, version, (app.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0, YAppIconLoader.loadBitmap(context, pkg, 64))
            }
            if (result.isEmpty()) {
                pm.getInstalledApplications(0).forEach { app ->
                    if (!includeSystem && (app.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) return@forEach
                    val version = try { pm.getPackageInfo(app.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
                    result[app.packageName] = YHostedAppEntry(app.packageName, pm.getApplicationLabel(app).toString(), version,
                        (app.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0, YAppIconLoader.loadBitmap(context, app.packageName, 64))
                }
            }
        } catch (_: RuntimeException) {}
        return result.values.sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    private fun render(query: String) {
        val needle = query.trim().lowercase(Locale.ROOT)
        val visible = allApps.filter { needle.isEmpty() || it.label.lowercase(Locale.ROOT).contains(needle) || it.packageName.lowercase(Locale.ROOT).contains(needle) }
        list.removeAllViews()
        visible.forEach { app ->
            val locked = app.packageName in protectedSet
            val row = LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = t.dp(52)
                setPadding(t.dp(4), t.dp(4), t.dp(4), t.dp(4))
                val icon = android.widget.ImageView(t.context).apply {
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    if (app.icon != null) setImageBitmap(app.icon) else setImageDrawable(com.yagay.common.ui.CommonIcons.drawable("grid", t.secondary))
                }
                addView(icon, LinearLayout.LayoutParams(t.dp(36), t.dp(36)).apply { marginEnd = t.dp(10) })
                val labels = LinearLayout(t.context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(t.label(app.label, 14, if (locked) t.secondary else t.text))
                    addView(t.label(app.packageName + if (app.version.isBlank()) "" else " · ${app.version}", 11, t.secondary))
                }
                addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
                val check = CheckBox(t.context).apply {
                    isChecked = app.packageName in selected
                    isEnabled = !locked
                    setOnCheckedChangeListener { _, checked ->
                        if (locked) return@setOnCheckedChangeListener
                        if (checked) selected.add(app.packageName) else selected.remove(app.packageName)
                        countLabel.text = "${ui.hostedString(R.string.yc_hosted_selected)} ${selected.size}"
                    }
                }
                addView(check, LinearLayout.LayoutParams(t.dp(36), t.dp(36)))
                setOnClickListener { if (!locked) check.isChecked = !check.isChecked }
            }
            list.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
        if (visible.isEmpty()) list.addView(t.label(ui.hostedString(R.string.yc_hosted_no_results), t.metrics.bodyText, t.secondary).apply { setPadding(t.dp(8), t.dp(20), t.dp(8), t.dp(20)) })
    }
}

/** Schema-driven form dialog with conditional visibility, advanced section, reset/test and validation. */
class YHostedSchemaFormDialog internal constructor(
    private val ui: YHostedUi,
    private val schema: YHostedFormSchema,
    initial: Map<String, String> = emptyMap(),
    private val onSave: Consumer<Map<String, String>>,
    private val onTest: Consumer<Map<String, String>>? = null
) : Dialog(ui.theme.dialogContext()) {
    private val t = ui.theme
    private val values = YHostedFormValues()
    private val fieldViews = LinkedHashMap<String, FieldBinding>()
    private val errorViews = LinkedHashMap<String, TextView>()
    private val body = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
    private var showAdvanced = false
    private lateinit var advancedToggle: TextView

    private class FieldBinding(val field: YHostedSchemaField, val view: View, val read: () -> String, val write: (String) -> Unit)

    init {
        schema.fields.forEach { field ->
            values.put(field.id, initial[field.id] ?: field.defaultValue)
        }
        val root = LinearLayout(t.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(t.dp(16), t.dp(14), t.dp(16), t.dp(10))
            setBackgroundColor(t.surface)
        }
        root.addView(t.label(schema.title, 18, t.text, true))
        if (schema.note.isNotBlank()) root.addView(t.label(schema.note, 12, t.secondary).apply { setPadding(0, t.dp(4), 0, t.dp(4)) })
        val scroll = ScrollView(t.context).apply { addView(body, ViewGroup.LayoutParams(-1, -2)) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = t.dp(6) })
        val hasAdvanced = schema.fields.any { it.advanced }
        advancedToggle = t.textAction(if (hasAdvanced) "▾ ${ui.hostedString(R.string.yc_hosted_advanced)}" else "", t.accent) {
            showAdvanced = !showAdvanced
            advancedToggle.text = (if (showAdvanced) "▴ " else "▾ ") + ui.hostedString(R.string.yc_hosted_advanced)
            rebuild()
        }
        if (hasAdvanced) root.addView(advancedToggle, LinearLayout.LayoutParams(-2, -2))
        val actions = LinearLayout(t.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_reset), t.secondary) { resetDefaults() })
            if (onTest != null) addView(t.textAction(ui.hostedString(R.string.yc_hosted_test), t.accent) { if (validate()) onTest.accept(values.asMap()) })
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_cancel), t.secondary) { dismiss() })
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_save), t.accent) { if (validate()) { onSave.accept(values.asMap()); dismiss() } })
        }
        root.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(4) })
        setContentView(root)
        window?.setLayout((context.resources.displayMetrics.widthPixels * 0.94f).toInt(), (context.resources.displayMetrics.heightPixels * 0.84f).toInt())
        rebuild()
    }

    fun values(): Map<String, String> = values.asMap()

    private fun rebuild() {
        body.removeAllViews()
        fieldViews.clear()
        errorViews.clear()
        schema.fields.forEach { field ->
            if (field.advanced && !showAdvanced) return@forEach
            if (field.type == YHostedFieldType.SECTION) {
                body.addView(t.sectionHint(field.label).apply { setPadding(t.dp(2), t.dp(12), t.dp(2), t.dp(4)) })
                return@forEach
            }
            val container = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL; setPadding(0, t.dp(5), 0, t.dp(5)) }
            if (field.label.isNotBlank()) {
                container.addView(t.label(field.label + if (field.required) " *" else "", 13, t.text, true))
                if (field.summary.isNotBlank()) container.addView(t.label(field.summary, 11, t.secondary))
            }
            val binding = createField(field)
            fieldViews[field.id] = binding
            container.addView(binding.view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(4) })
            val error = t.label("", 11, t.danger).apply { visibility = View.GONE }
            errorViews[field.id] = error
            container.addView(error, LinearLayout.LayoutParams(-1, -2))
            body.addView(container, LinearLayout.LayoutParams(-1, -2))
        }
        updateVisibility()
    }

    private fun createField(field: YHostedSchemaField): FieldBinding {
        val current = values.get(field.id)
        return when (field.type) {
            YHostedFieldType.SWITCH -> {
                val toggle = Switch(t.context).apply {
                    isChecked = current == "true" || current == "1" || current.equals("on", true)
                    setOnCheckedChangeListener { _, checked -> values.put(field.id, checked.toString()); updateVisibility() }
                }
                FieldBinding(field, toggle, { toggle.isChecked.toString() }, { toggle.isChecked = it == "true" || it == "1" })
            }
            YHostedFieldType.CHOICE -> {
                val spinner = Spinner(t.context).apply {
                    adapter = object : android.widget.ArrayAdapter<String>(t.context, android.R.layout.simple_spinner_item, field.options) {
                        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                            (convertView as? TextView ?: t.label("")).apply { text = getItem(position); setPadding(t.dp(8), t.dp(8), t.dp(8), t.dp(8)); setTextColor(t.text) }
                    }
                    setSelection(field.options.indexOf(current).coerceAtLeast(0))
                    onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                        override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                            values.put(field.id, field.options.getOrNull(position).orEmpty()); updateVisibility()
                        }
                        override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                    }
                }
                FieldBinding(field, spinner, { values.get(field.id) }, { value -> spinner.setSelection(field.options.indexOf(value).coerceAtLeast(0)) })
            }
            YHostedFieldType.MULTI_CHOICE -> {
                val column = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
                val selected = current.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
                field.options.forEach { option ->
                    val check = CheckBox(t.context).apply {
                        text = option
                        setTextColor(t.text)
                        isChecked = option in selected
                        setOnCheckedChangeListener { _, checked -> if (checked) selected.add(option) else selected.remove(option); values.put(field.id, selected.joinToString(",")); updateVisibility() }
                    }
                    column.addView(check, LinearLayout.LayoutParams(-1, -2))
                }
                FieldBinding(field, column, { selected.joinToString(",") }, { raw -> selected.clear(); selected.addAll(raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }) })
            }
            YHostedFieldType.SLIDER -> {
                val min = field.min; val max = field.max.coerceAtLeast(min + 1); val step = field.step.coerceAtLeast(1)
                val row = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val label = t.label(current, 13, t.accent, true)
                val bar = SeekBar(t.context).apply {
                    this.max = ((max - min) / step).coerceAtLeast(1)
                    progress = (((current.toIntOrNull() ?: min) - min) / step).coerceIn(0, this.max)
                    progressTintList = android.content.res.ColorStateList.valueOf(t.accent)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                            val value = (min + progress * step).coerceIn(min, max)
                            values.put(field.id, value.toString()); label.text = value.toString(); updateVisibility()
                        }
                        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                    })
                }
                row.addView(bar, LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(label, LinearLayout.LayoutParams(t.dp(54), -2))
                FieldBinding(field, row, { values.get(field.id) }, { raw ->
                    val value = (raw.toIntOrNull() ?: min).coerceIn(min, max)
                    bar.progress = ((value - min) / step).coerceIn(0, bar.max); label.text = value.toString()
                })
            }
            YHostedFieldType.DATE -> {
                var button: TextView? = null
                button = t.textAction(current.ifBlank { ui.hostedString(R.string.yc_hosted_add) }, t.accent) {
                    YHostedDatePickerDialog(ui, values.get(field.id).toLongOrNull() ?: 0L) { picked ->
                        values.put(field.id, picked.toString())
                        button?.text = java.text.DateFormat.getDateInstance().format(java.util.Date(picked))
                    }.show()
                }
                FieldBinding(field, button!!, { values.get(field.id) }, { })
            }
            YHostedFieldType.TIME -> {
                var button: TextView? = null
                button = t.textAction(current.ifBlank { ui.hostedString(R.string.yc_hosted_add) }, t.accent) {
                    YHostedTimePickerDialog(ui, -1) { hour, minute ->
                        val text = String.format(Locale.US, "%02d:%02d", hour, minute)
                        values.put(field.id, text); button?.text = text
                    }.show()
                }
                FieldBinding(field, button!!, { values.get(field.id) }, { })
            }
            YHostedFieldType.COLOR -> {
                val row = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val swatch = View(t.context)
                val label = t.label(current.ifBlank { "#000000" }, 13, t.text)
                row.addView(swatch, LinearLayout.LayoutParams(t.dp(32), t.dp(32)))
                row.addView(label, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = t.dp(8) })
                row.setOnClickListener {
                    val initial = parseHexColor(values.get(field.id)) ?: Color.BLACK
                    YHostedColorPickerDialog(ui, initial) { picked ->
                        val hex = String.format(Locale.US, "#%06X", picked and 0xFFFFFF)
                        values.put(field.id, hex); label.text = hex; swatch.background = t.shape(picked, 8)
                    }.show()
                }
                FieldBinding(field, row, { values.get(field.id) }, { })
            }
            YHostedFieldType.MULTILINE -> {
                val input = EditText(t.context).apply {
                    setText(current); hint = field.placeholder; setTextColor(t.text); setHintTextColor(t.secondary)
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    minLines = 3; gravity = Gravity.TOP or Gravity.START
                    addTextChangedListener(object : android.text.TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: android.text.Editable?) { values.put(field.id, s?.toString().orEmpty()); updateVisibility() }
                    })
                }
                FieldBinding(field, input, { input.text?.toString().orEmpty() }, { input.setText(it) })
            }
            else -> {
                val input = EditText(t.context).apply {
                    setText(current); hint = field.placeholder; setTextColor(t.text); setHintTextColor(t.secondary)
                    setSingleLine(field.type != YHostedFieldType.MULTILINE)
                    inputType = when (field.type) {
                        YHostedFieldType.NUMBER -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
                        YHostedFieldType.PASSWORD -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                        else -> InputType.TYPE_CLASS_TEXT
                    }
                    addTextChangedListener(object : android.text.TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: android.text.Editable?) { values.put(field.id, s?.toString().orEmpty()); updateVisibility() }
                    })
                }
                FieldBinding(field, input, { input.text?.toString().orEmpty() }, { input.setText(it) })
            }
        }
    }

    private fun updateVisibility() {
        fieldViews.forEach { (id, binding) ->
            val field = binding.field
            val container = binding.view.parent as? View ?: binding.view
            val visible = field.visibleWhenField.isBlank() || values.get(field.visibleWhenField) == field.visibleWhenValue
            container.visibility = if (visible) View.VISIBLE else View.GONE
        }
    }

    private fun resetDefaults() {
        schema.fields.forEach { field -> values.put(field.id, field.defaultValue) }
        rebuild()
    }

    private fun validate(): Boolean {
        var valid = true
        schema.fields.forEach { field ->
            val value = values.get(field.id)
            val error = errorViews[field.id]
            if (error == null) return@forEach
            if (field.visibleWhenField.isNotBlank() && values.get(field.visibleWhenField) != field.visibleWhenValue) return@forEach
            var message = ""
            if (field.required && value.trim().isEmpty() && field.type != YHostedFieldType.SWITCH) message = ui.hostedString(R.string.yc_hosted_required)
            if (message.isEmpty() && field.type == YHostedFieldType.NUMBER && value.trim().isNotEmpty() && value.trim().toDoubleOrNull() == null) message = ui.hostedString(R.string.yc_hosted_number_expected)
            if (message.isEmpty() && field.type == YHostedFieldType.NUMBER) {
                val number = value.trim().toDoubleOrNull()
                if (number != null && (number < field.min || number > field.max)) message = "${field.min} - ${field.max}"
            }
            if (message.isEmpty() && field.validator != null) message = field.validator.invoke(value) ?: ""
            error.text = message
            error.visibility = if (message.isEmpty()) View.GONE else View.VISIBLE
            if (message.isNotEmpty()) valid = false
        }
        return valid
    }

    private fun parseHexColor(raw: String): Int? {
        val value = raw.trim().removePrefix("#")
        return try { if (value.length == 6) 0xFF000000.toInt() or value.toLong(16).toInt() else null } catch (_: NumberFormatException) { null }
    }
}

/** Full-size monospace code/multiline editor dialog. */
class YHostedCodeEditorDialog internal constructor(
    private val ui: YHostedUi,
    title: String,
    initial: String,
    private val onSave: Consumer<String>,
    private val readOnly: Boolean = false
) : Dialog(ui.theme.dialogContext()) {
    private val t = ui.theme
    private val editor = EditText(t.context).apply {
        setText(initial)
        typeface = android.graphics.Typeface.MONOSPACE
        textSize = 13f
        setTextColor(t.text)
        setBackgroundColor(t.muted)
        setPadding(t.dp(10), t.dp(10), t.dp(10), t.dp(10))
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        isEnabled = !readOnly
    }

    init {
        val root = LinearLayout(t.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(t.dp(14), t.dp(12), t.dp(14), t.dp(10))
            setBackgroundColor(t.surface)
            addView(t.label(title, 17, t.text, true))
            addView(editor, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = t.dp(8) })
            val actions = LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                addView(t.textAction(ui.hostedString(R.string.yc_hosted_cancel), t.secondary) { dismiss() })
                if (!readOnly) addView(t.textAction(ui.hostedString(R.string.yc_hosted_save), t.accent) { onSave.accept(editor.text?.toString().orEmpty()); dismiss() })
            }
            addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(4) })
        }
        setContentView(root)
        window?.setLayout((context.resources.displayMetrics.widthPixels * 0.95f).toInt(), (context.resources.displayMetrics.heightPixels * 0.85f).toInt())
    }

    fun text(): String = editor.text?.toString().orEmpty()
}
