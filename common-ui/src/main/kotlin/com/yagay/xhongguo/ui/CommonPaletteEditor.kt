package com.yagay.xhongguo.ui

import android.app.AlertDialog
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout

/** Palette presentation and validated preview. Storage and save completion remain host-owned. */
object CommonPaletteEditor {
    @JvmStatic fun choose(theme:UiTheme,title:String,selectedId:Int,apply:(Int)->Unit):AlertDialog {
        val box=UiDialogs.content(theme)
        val dialog=AlertDialog.Builder(theme.dialogContext()).setTitle(title)
            .setView(UiDialogs.scrollable(theme,box)).setNegativeButton("取消",null).create()
        for(choice in UiPalette.choices){
            val selected=choice.id==selectedId
            val row=theme.row().apply{
                minimumHeight=theme.dp(48)
                background=theme.clickBackground(if(selected)theme.accentSoft else theme.surface)
                setPadding(theme.dp(8),theme.dp(4),theme.dp(8),theme.dp(4))
                val rgb=if(choice.id==UiPalette.CUSTOM)theme.customRgb else if(theme.dark)choice.dark else choice.light
                addView(View(theme.context).apply {
                    background=theme.shape(0xFF000000.toInt() or UiPalette.readable(rgb,theme.dark),50)
                },LinearLayout.LayoutParams(theme.dp(28),theme.dp(28)).apply{marginEnd=theme.dp(12)})
                addView(theme.label(choice.name,15,if(selected)theme.accent else theme.text,selected),LinearLayout.LayoutParams(0,-2,1f))
                if(selected)addView(theme.label("✓",18,theme.accent,true))
                isFocusable=true
                setOnClickListener{dialog.dismiss();apply(choice.id)}
            }
            box.addView(row)
        }
        dialog.show();UiDialogs.style(dialog,theme)
        return dialog
    }
    @JvmStatic fun custom(theme:UiTheme,initial:Int,apply:(Int,Runnable)->Unit):AlertDialog {
        val box=UiDialogs.content(theme)
        val input=EditText(theme.dialogContext()).apply{
            setSingleLine(true);setText("#%06X".format(initial and 0xFFFFFF))
            setTextColor(theme.text);hint="#287C68";selectAll()
        }
        box.addView(theme.label("输入六位 HEX 色值，自动适配浅色及深色对比度。",12,theme.secondary))
        box.addView(input)
        val preview=theme.label("颜色预览",14,theme.onAccent,true).apply{
            gravity=Gravity.CENTER;minimumHeight=theme.dp(48)
        }
        box.addView(preview)
        fun update(){
            val rgb=UiPalette.parse(input.text.toString())
            if(rgb==null){preview.alpha=.5f;return}
            preview.alpha=1f
            val c=UiPalette.readable(rgb,theme.dark)
            preview.background=theme.shape(0xFF000000.toInt() or c,theme.controlRadius)
            preview.setTextColor(0xFF000000.toInt() or UiPalette.foreground(c))
        }
        input.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){update()}
            override fun afterTextChanged(s:Editable?){}
        })
        update()
        val dialog=AlertDialog.Builder(theme.dialogContext()).setTitle("自定义主题颜色")
            .setView(UiDialogs.scrollable(theme,box)).setNegativeButton("取消",null).setPositiveButton("保存",null).create()
        dialog.show();UiDialogs.style(dialog,theme)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val rgb=UiPalette.parse(input.text.toString())
            if(rgb==null){input.error="请输入六位 HEX 色值";return@setOnClickListener}
            apply(rgb,Runnable{if(dialog.isShowing)dialog.dismiss()})
        }
        return dialog
    }
}

/** Shared row wrapper with the same divider policy for ordinary cards and subsections. */
class CommonRowContainer(theme:UiTheme,parent:LinearLayout,tag:Any?,master:Boolean) {
    val container=theme.column().apply{this.tag=tag}
    val divider=View(theme.context).apply{
        setBackgroundColor(if(parent is SettingsSectionRenderer.Body)parent.lineColor
            else if((parent.background as? ColorDrawable)?.color==theme.expandedBodyColor)theme.expandedDividerColor else theme.outline)
    }
    private val host=parent
    private val isMaster=master
    init{
        container.addView(divider,LinearLayout.LayoutParams(-1,theme.dp(1)).apply{marginStart=theme.dp(12);marginEnd=theme.dp(12)})
        divider.visibility=View.GONE
    }
    fun attach(row:View){
        container.addView(row);host.addView(container)
    }
    fun visibility(show:Boolean,previousMaster:(View)->Boolean){
        container.visibility=if(show)View.VISIBLE else View.GONE
        val index=host.indexOfChild(container)
        val previous=(index-1 downTo 0).map {host.getChildAt(it)}.firstOrNull{it.visibility==View.VISIBLE}
        divider.visibility=if(show&&previous!=null&&(host !is SettingsSectionRenderer.Body||isMaster||previousMaster(previous)))View.VISIBLE else View.GONE
    }
}

/** Common explanation dialog; status text is supplied by the host, not inferred. */
object CommonSettingsExplanation {
    @JvmStatic fun show(theme:UiTheme,title:String,description:String):AlertDialog =
        AlertDialog.Builder(theme.dialogContext()).setTitle(title).setMessage(description)
            .setPositiveButton("关闭",null).showStyled(theme)
}
