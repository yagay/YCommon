package com.yagay.xhongguo.ui

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout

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

    data class Bar(val view:LinearLayout,val input:EditText)
    @JvmStatic fun bar(theme:UiTheme,hint:String,value:String,back:()->Unit,close:(()->Unit)?):Bar {
        val components=CommonUiComponents(theme)
        val row=theme.row().apply {
            setPadding(theme.dp(theme.pagePadding),theme.dp(4),theme.dp(theme.pagePadding),theme.dp(4))
        }
        val target=theme.dp(theme.metrics.touchTarget)
        row.addView(components.iconButton("chevron-right","返回",back).apply{rotation=180f},
            LinearLayout.LayoutParams(target,target))
        val input=create(theme,hint,value)
        row.addView(input,LinearLayout.LayoutParams(0,target,1f).apply{marginStart=theme.dp(6);marginEnd=theme.dp(6)})
        row.addView(components.iconButton("close","清除搜索"){input.setText("")},LinearLayout.LayoutParams(target,target))
        if(close!=null)row.addView(components.iconButton("close","关闭设置",close),LinearLayout.LayoutParams(target,target))
        return Bar(row,input)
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
