package com.yagay.xhongguo.ui

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** Shared standard-row geometry. Application policies own bindings, composite modes and callbacks. */
class CommonSettingsRow(theme:UiTheme,title:String,master:Boolean,compact:Boolean,nested:Boolean) {
    private val components=CommonUiComponents(theme)
    val stacked=theme.metricsStacked
    val row=components.listRow(compact,nested,true,stacked)
    val controls=if(stacked)theme.row().apply { gravity=Gravity.END or Gravity.CENTER_VERTICAL } else row
    val labels=components.labels(title,bold=master)
    val detail=theme.label("",theme.metrics.bodyText,theme.secondary)
    val status=components.settingValue().apply { if(!stacked)maxWidth=theme.dp(140) }
    init {
        labels.addView(detail)
        row.addView(labels,if(stacked)LinearLayout.LayoutParams(-1,-2) else LinearLayout.LayoutParams(0,-2,1f))
        if(stacked)row.addView(controls,LinearLayout.LayoutParams(-1,-2))
        controls.addView(status,LinearLayout.LayoutParams(-2,-2).apply { marginStart=theme.dp(5) })
    }
    fun detail(value:String){if(detail.text.toString()!=value)detail.text=value;detail.visibility=if(value.isBlank())View.GONE else View.VISIBLE}
    fun value(value:String){if(status.text.toString()!=value)status.text=value;status.visibility=if(value.isEmpty())View.GONE else View.VISIBLE}
}
