package com.yagay.xhongguo.ui

import android.view.Gravity
import android.view.View
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.TextView

/** Shared standard-row geometry. Application policies own bindings, composite modes and callbacks. */
class CommonSettingsRow(private val theme:UiTheme,title:String,master:Boolean,compact:Boolean,nested:Boolean) {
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
    /** Hosts supply eligibility and values; shared UI owns control geometry and binding. */
    fun booleanControl(checkbox:Boolean,title:String):CompoundButton {
        val button:CompoundButton=if(checkbox)theme.checkBox() else theme.toggle()
        button.contentDescription=title
        button.minimumHeight=theme.dp(theme.metrics.touchTarget)
        controls.addView(button,LinearLayout.LayoutParams(-2,-2))
        return button
    }
    fun infoButton(title:String,click:()->Unit) {
        controls.addView(components.iconButton("info",title,click),
            LinearLayout.LayoutParams(theme.dp(theme.metrics.touchTarget),theme.dp(theme.metrics.touchTarget)))
    }
    fun bindState(description:String,valueText:String,ready:Boolean,interactive:Boolean,accentValue:Boolean,
                  stateDescription:String?,button:CompoundButton?,checked:Boolean) {
        detail(description);value(valueText)
        status.background=null
        val color=if(accentValue&&ready)theme.accent else theme.secondary
        if(status.currentTextColor!=color)status.setTextColor(color)
        val alpha=if(ready)1f else .85f
        if(labels.alpha!=alpha)labels.alpha=alpha
        if(row.isClickable!=interactive)row.isClickable=interactive
        row.stateDescription=stateDescription
        if(button!=null){
            if(button.isEnabled!=interactive)button.isEnabled=interactive
            if(button.isChecked!=checked)button.isChecked=checked
        }
    }
    fun detail(value:String){if(detail.text.toString()!=value)detail.text=value;detail.visibility=if(value.isBlank())View.GONE else View.VISIBLE}
    fun value(value:String){if(status.text.toString()!=value)status.text=value;status.visibility=if(value.isEmpty())View.GONE else View.VISIBLE}
}
