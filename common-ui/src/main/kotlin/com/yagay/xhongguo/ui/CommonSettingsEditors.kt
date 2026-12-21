package com.yagay.xhongguo.ui

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.text.InputType
import android.widget.EditText
import android.widget.SeekBar

/** UI only: callers own parsing, transactions and persistent settings. */
object CommonSettingsEditors {
    @JvmStatic fun choices(theme: UiTheme, title: String, labels: Array<String>, selected: Int,
                           apply: (Int) -> Unit): AlertDialog {
        require(labels.isNotEmpty())
        val checked = selected.takeIf { it in labels.indices } ?: -1
        return AlertDialog.Builder(theme.dialogContext()).setTitle(title)
            .setSingleChoiceItems(labels, checked) { dialog, index ->
                if (index in labels.indices) { dialog.dismiss(); apply(index) }
            }.setNegativeButton("取消", null).showStyled(theme)
    }

    @JvmStatic fun percent(theme: UiTheme, title: String, minimum: Int, maximum: Int,
                           initial: Int, fallback: Int?, apply: (Int) -> Unit): AlertDialog {
        require(minimum in 0..100 && maximum in minimum..100)
        val body = UiDialogs.content(theme)
        val start = initial.coerceIn(minimum, maximum)
        val value = theme.label("$start%", 18, theme.text, true)
        val slider = SeekBar(theme.dialogContext()).apply {
            max = maximum - minimum
            progress = start - minimum
            progressTintList = ColorStateList.valueOf(theme.accent)
            thumbTintList = ColorStateList.valueOf(theme.accent)
            contentDescription = title
        }
        body.addView(value)
        body.addView(slider)
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                value.text = "${progress + minimum}%"
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
        val builder = AlertDialog.Builder(theme.dialogContext()).setTitle(title).setView(body)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ -> apply(slider.progress + minimum) }
        if (fallback != null) builder.setNeutralButton("恢复默认") { _, _ ->
            apply(fallback.coerceIn(minimum, maximum))
        }
        return builder.showStyled(theme)
    }

    @JvmStatic fun input(theme: UiTheme, initial: String, hint: String, numeric: Boolean): EditText =
        EditText(theme.dialogContext()).apply {
            setText(initial)
            this.hint = hint
            setTextColor(theme.text)
            setHintTextColor(theme.secondary)
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER
                else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            if (numeric) setSingleLine(true) else minLines = 2
        }

    @JvmStatic fun <T> edit(theme: UiTheme, title: String, initial: String, hint: String,
                           numeric: Boolean, parse: (String) -> T, apply: (T) -> Unit): AlertDialog {
        val field = input(theme, initial, hint, numeric)
        val body = UiDialogs.content(theme)
        body.addView(field)
        val dialog = AlertDialog.Builder(theme.dialogContext()).setTitle(title).setView(body)
            .setNegativeButton("取消", null).setPositiveButton("保存", null).create()
        dialog.show()
        UiDialogs.style(dialog, theme)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val parsed = try { parse(field.text.toString()) }
                catch (failure: IllegalArgumentException) {
                    field.error = failure.message ?: "输入无效"
                    return@setOnClickListener
                }
            dialog.dismiss()
            apply(parsed)
        }
        return dialog
    }
}
