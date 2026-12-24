package com.yagay.xhongguo.ui

import android.app.AlertDialog
import android.widget.LinearLayout

/** Host-owned rendering; remote rows supply data only. */
object CommonManagedPageView {
    data class Choice(val id: String, val label: String)
    data class Row(val id: String, val label: String, val value: String, val choices: List<Choice>)
    @JvmStatic fun render(
        parent: LinearLayout, theme: UiTheme, rows: List<Row>,
        onChoice: java.util.function.BiConsumer<String, String>,
    ) {
        val ui = CommonUiComponents(theme)
        val card = ui.card(parent)
        for (field in rows) {
            val choices = field.choices
            val selected = choices.indexOfFirst { it.id == field.value }
            val value = if (selected >= 0) choices[selected].label else field.value
            card.addView(ui.actionRow(field.label, value, click = if (choices.isEmpty()) null else ({
                AlertDialog.Builder(parent.context).setTitle(field.label)
                    .setSingleChoiceItems(choices.map { it.label }.toTypedArray(), selected) { dialog, index ->
                        dialog.dismiss()
                        val wanted = choices[index].id
                        if (wanted != field.value) onChoice.accept(field.id, wanted)
                    }
                    .setNegativeButton(android.R.string.cancel, null).show()
            })))
        }
    }
}
