package com.yagay.common.hosted

import android.app.AlertDialog
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import com.yagay.common.ui.R
import com.yagay.common.ui.UiDialogs
import java.util.LinkedHashMap
import java.util.function.Consumer
import java.util.function.Function

/** Field definition for [YHostedFormDialog]. */
data class YHostedFormField @JvmOverloads constructor(
    val key: String,
    val label: String,
    val initial: String = "",
    val hint: String = "",
    val multiline: Boolean = false,
    val numeric: Boolean = false,
    val secret: Boolean = false
)

/**
 * Reusable multi-field form dialog. Callers supply validation and persistence;
 * the dialog owns layout, field state, scrolling and error display.
 */
class YHostedFormDialog(private val ui: YHostedUi, private val title: String) {
    private val fields = ArrayList<YHostedFormField>()

    fun addField(field: YHostedFormField): YHostedFormDialog = apply { fields.add(field) }

    @JvmOverloads
    fun addField(
        key: String,
        label: String,
        initial: String = "",
        hint: String = "",
        multiline: Boolean = false,
        numeric: Boolean = false,
        secret: Boolean = false
    ): YHostedFormDialog = addField(YHostedFormField(key, label, initial, hint, multiline, numeric, secret))

    fun show(onSave: Consumer<Map<String, String>>): AlertDialog =
        show(null, ui.hostedString(R.string.yc_hosted_save), ui.hostedString(R.string.yc_hosted_cancel), onSave)

    @JvmOverloads
    fun show(
        validator: Function<Map<String, String>, String?>?,
        saveLabel: String = ui.hostedString(R.string.yc_hosted_save),
        cancelLabel: String = ui.hostedString(R.string.yc_hosted_cancel),
        onSave: Consumer<Map<String, String>>
    ): AlertDialog {
        val t = ui.theme
        val body = UiDialogs.content(t)
        val inputs = LinkedHashMap<String, EditText>()
        fields.forEach { field ->
            body.addView(t.label(field.label, t.metrics.bodyText, t.secondary).apply {
                setPadding(0, t.dp(6), 0, t.dp(3))
            })
            val input = ui.search(field.hint).apply {
                setText(field.initial)
                setSelection(text.length)
                if (field.multiline) {
                    setSingleLine(false)
                    minLines = 2
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                }
                if (field.numeric) inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
                if (field.secret) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                isSaveEnabled = false
            }
            body.addView(input, LinearLayout.LayoutParams(-1, -2))
            inputs[field.key] = input
        }
        val scroll = UiDialogs.scrollable(t, body)
        val dialog = AlertDialog.Builder(t.dialogContext()).setTitle(title).setView(scroll)
            .setNegativeButton(cancelLabel, null)
            .setPositiveButton(saveLabel, null)
            .create()
        dialog.show()
        UiDialogs.style(dialog, t)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val values = LinkedHashMap<String, String>()
            inputs.forEach { (key, input) -> values[key] = input.text.toString().trim() }
            val error = validator?.apply(values)
            if (error != null) {
                ui.toast(error)
                return@setOnClickListener
            }
            dialog.dismiss()
            onSave.accept(values)
        }
        return dialog
    }
}
