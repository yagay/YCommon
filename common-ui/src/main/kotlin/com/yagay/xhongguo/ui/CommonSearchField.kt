package com.yagay.xhongguo.ui

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText

/** Shared search presentation; each caller owns the query, catalog and results. */
object CommonSearchField {
    @JvmStatic fun create(theme: UiTheme, hint: String, value: String): EditText =
        EditText(theme.dialogContext()).apply {
            this.hint = hint
            setSingleLine(true)
            textSize = 16f
            setText(value)
            setSelection(text.length)
            setTextColor(theme.text)
            setHintTextColor(theme.secondary)
            background = theme.outlinedClick(theme.surface, theme.controlOutline, theme.controlRadius)
            setPadding(theme.dp(12), 0, theme.dp(12), 0)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }

    @JvmStatic fun observe(input: EditText, changed: (String) -> Unit) {
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                changed(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    @JvmStatic fun onSubmit(input: EditText, action: () -> Unit) {
        input.setOnEditorActionListener { _, id, _ ->
            if (id != EditorInfo.IME_ACTION_SEARCH) false else {
                action()
                (input.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                    ?.hideSoftInputFromWindow(input.windowToken, 0)
                true
            }
        }
    }
}
