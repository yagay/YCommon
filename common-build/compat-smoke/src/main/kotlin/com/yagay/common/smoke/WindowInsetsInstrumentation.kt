package com.yagay.common.smoke

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Insets
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.widget.FrameLayout
import com.yagay.common.sdk.window.YSafeActivity
import com.yagay.common.sdk.window.YWindowInsets
import com.yagay.xhongguo.ui.CommonUiComponents
import com.yagay.xhongguo.ui.UiTheme

class SafeSmokeActivity : YSafeActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(FrameLayout(this))
    }
}

class WindowInsetsInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) { super.onCreate(arguments); start() }
    override fun onStart() {
        val result=Bundle()
        val outcome=runCatching {
            val policy=com.yagay.common.sdk.plugin.YAndroidPluginPolicy.read(targetContext)
            check(policy.hosts().isEmpty() && policy.peers().isEmpty() && !policy.localeHost())
            val activity=startActivitySync(Intent(targetContext,SafeSmokeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            try {
                waitForIdleSync()
                var assertions: Result<Unit>? = null
                runOnMainSync { assertions=runCatching {
                    val content=activity.findViewById<FrameLayout>(android.R.id.content)
                    val root=FrameLayout(activity)
                    root.setPadding(2,3,4,5)
                    YWindowInsets.bind(root)
                    fun dispatch(bottom:Int,keyboard:Int=0) {
                        val builder=WindowInsets.Builder()
                        if(Build.VERSION.SDK_INT>=30){
                            builder.setInsets(WindowInsets.Type.statusBars(),Insets.of(0,24,0,0))
                            builder.setInsets(WindowInsets.Type.navigationBars(),Insets.of(0,0,0,bottom))
                            builder.setInsets(WindowInsets.Type.ime(),Insets.of(0,0,0,keyboard))
                            builder.setVisible(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars(),true)
                            builder.setVisible(WindowInsets.Type.ime(),keyboard>0)
                        }else{
                            @Suppress("DEPRECATION")
                            builder.setSystemWindowInsets(Insets.of(0,24,0,maxOf(bottom,keyboard)))
                        }
                        root.dispatchApplyWindowInsets(builder.build())
                    }
                    dispatch(48)
                    check(root.paddingTop==27 && root.paddingBottom==53)
                    // Rebinding must never capture already applied insets as initial padding.
                    YWindowInsets.bind(root)
                    dispatch(48)
                    check(root.paddingTop==27 && root.paddingBottom==53)
                    dispatch(48,250)
                    check(root.paddingBottom==255)
                    dispatch(20)
                    check(root.paddingBottom==25)
                    YWindowInsets.bind(root,com.yagay.common.sdk.window.YInsetPolicy.Sides(false,true,false,false))
                    dispatch(48)
                    check(root.paddingTop==27 && root.paddingBottom==5)
                    YWindowInsets.unbind(root)
                    check(root.paddingLeft==2 && root.paddingTop==3 && root.paddingRight==4 && root.paddingBottom==5)
                    // Actual base Activity receives real system bar insets.
                    val actual=content.rootWindowInsets ?: error("Window is not attached")
                    if(Build.VERSION.SDK_INT>=30){
                        val bars=actual.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                        check(content.paddingTop>=bars.top && content.paddingBottom>=bars.bottom)
                    }
                    checkSharedCardSpacing(activity)
                    Unit
                } }
                checkNotNull(assertions).getOrThrow()
            } finally { runOnMainSync { activity.finish() } }
        }
        result.putString("windowInsets",if(outcome.isSuccess)"PASS" else "FAIL")
        outcome.exceptionOrNull()?.let{result.putString("error",android.util.Log.getStackTraceString(it))}
        finish(if(outcome.isSuccess)Activity.RESULT_OK else Activity.RESULT_CANCELED,result)
    }

    private fun checkSharedCardSpacing(activity: Activity) {
        val theme = UiTheme(activity, null)
        val components = CommonUiComponents(theme)
        val page = theme.column()
        val note = theme.pageSummary("Card note")
        val standalonePadding = note.paddingStart
        val bottom = note.paddingBottom
        val textSize = note.textSize
        val lineSpacing = note.lineSpacingExtra
        val card = components.card(page)
        val row = components.listRow()
        card.addView(note)
        check(note.paddingStart == row.paddingStart && note.paddingEnd == row.paddingEnd)
        check(note.paddingTop == theme.dp(6))
        card.addView(row, 0)
        check(note.paddingTop == 0)
        check(note.paddingBottom == bottom && note.textSize == textSize && note.lineSpacingExtra == lineSpacing)
        card.removeView(row)
        check(note.paddingTop == theme.dp(6))
        card.removeView(note)
        check(note.paddingTop == 0 && note.paddingStart == standalonePadding && note.paddingEnd == standalonePadding)
        note.setPaddingRelative(17, 19, 21, bottom)
        card.addView(note)
        check(note.paddingStart == 17 && note.paddingTop == 19 && note.paddingEnd == 21)
        card.removeAllViews()
        check(note.paddingStart == 17 && note.paddingTop == 19 && note.paddingEnd == 21)
    }
}
