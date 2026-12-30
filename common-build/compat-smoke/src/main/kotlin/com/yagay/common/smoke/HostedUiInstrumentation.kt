package com.yagay.common.smoke

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.yagay.common.hosted.YHostedAction
import com.yagay.common.hosted.YHostedListItem
import com.yagay.common.hosted.YHostedTone
import com.yagay.common.hosted.YHostedUi
import com.yagay.common.sdk.window.YSafeActivity
import java.util.function.Supplier

class HostedSmokeActivity : YSafeActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(FrameLayout(this))
    }
}

/** Exercises the hosted page/component layer on a real Android runtime without a host plugin. */
class HostedUiInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) { super.onCreate(arguments); start() }

    override fun onStart() {
        val result = Bundle()
        val outcome = runCatching {
            val activity = startActivitySync(Intent(targetContext, HostedSmokeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            try {
                waitForIdleSync()
                var assertions: Result<Unit>? = null
                runOnMainSync { assertions = runCatching { checkHostedUi(activity) } }
                checkNotNull(assertions).getOrThrow()
            } finally {
                runOnMainSync { activity.finish() }
            }
        }
        result.putString("hostedUi", if (outcome.isSuccess) "PASS" else "FAIL")
        outcome.exceptionOrNull()?.let { result.putString("error", android.util.Log.getStackTraceString(it)) }
        finish(if (outcome.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED, result)
    }

    private fun checkHostedUi(activity: Activity) {
        val ui = YHostedUi(activity)
        val host = activity.findViewById<FrameLayout>(android.R.id.content)
        host.removeAllViews()

        val scaffold = ui.scaffold(
            "Hosted smoke",
            "subtitle",
            Runnable {},
            listOf(YHostedAction("Refresh", icon = "refresh", tone = YHostedTone.ACCENT, onClick = Runnable {}))
        )
        val page = ui.page()
        scaffold.setContent(ui.scroll(page))
        scaffold.setBusy(true)
        scaffold.setBusy(false)
        scaffold.setTitle("Updated")
        scaffold.setSubtitle("updated subtitle")
        val banner = scaffold.showBanner("notice", YHostedTone.WARNING, "open", Runnable {})
        check(scaffold.banner() === banner)
        banner.setText("updated notice")
        banner.setTone(YHostedTone.DANGER)
        scaffold.clearBanner()
        check(scaffold.banner() == null)
        host.addView(scaffold, FrameLayout.LayoutParams(-1, -1))
        host.measure(
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY)
        )
        host.layout(0, 0, 720, 1280)

        var switched: Boolean? = null
        val switchRow = ui.switchRow(page, "Switch", false, "summary") { switched = it }
        switchRow.toggle.performClick()
        check(switched == true && switchRow.isChecked())
        switchRow.setChecked(false)
        check(!switchRow.isChecked())

        var actionClicked = false
        val actionRow = ui.actionRow("Action", "summary", null, "", YHostedTone.NEUTRAL, true, null)
        actionRow.setClickAction(Runnable { actionClicked = true })
        actionRow.performClick()
        check(actionClicked)
        actionRow.setRowEnabled(false)
        actionClicked = false
        actionRow.performClick()
        check(!actionClicked)
        actionRow.setRowEnabled(true)

        val valueRow = ui.valueRow(page, "Version", "1.0", "summary", YHostedTone.SUCCESS)
        valueRow.setValue("1.1")
        valueRow.setSummary("updated")
        valueRow.setTone(YHostedTone.WARNING)
        val slider = ui.sliderRow(page, "Opacity", "40%-100%", 40, 100, 10, 40, null)
        slider.setValue(80)
        check(slider.value() == 80)
        ui.choiceRow(page, "Sort", "order", listOf("Name", "Time"), 0, null)
        ui.metricGrid(page, listOf(
            com.yagay.common.hosted.YHostedMetric("Count", "12", "items", YHostedTone.ACCENT),
            com.yagay.common.hosted.YHostedMetric("State", "OK", "", YHostedTone.SUCCESS)
        ))
        ui.banner(page, "inline notice", YHostedTone.INFO, "action", Runnable {})

        val list = ui.richList()
        list.setEmptyText("empty")
        list.setItems(listOf(
            YHostedListItem.of("One").summary("first").value("42").badge("OK", YHostedTone.SUCCESS)
                .icon("check").chevron().build(),
            YHostedListItem.of("Two").enabled(false).build()
        ))
        check(list.items().size == 2)
        list.notifyChanged()
        list.scrollToPosition(1)

        val stateHost = ui.stateHost()
        val content = ui.label("content")
        stateHost.setContent(content)
        check(stateHost.isShowingContent())
        stateHost.showLoading("loading")
        check(!stateHost.isShowingContent())
        stateHost.showEmpty("empty", "summary", "retry", Runnable {})
        stateHost.showError("error", "summary", "retry", Runnable {})
        stateHost.showContent()
        check(stateHost.isShowingContent())

        val spark = ui.sparkline(listOf(1f, 3f, 2f))
        spark.measure(
            View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY)
        )
        spark.layout(0, 0, 300, 100)
        val bitmap = Bitmap.createBitmap(300, 100, Bitmap.Config.ARGB_8888)
        spark.draw(Canvas(bitmap))
        spark.setValues(emptyList())
        val log = ui.logView("first")
        log.append("second")
        check(log.text().contains("second"))
        log.setMaxHeightDp(120)
        log.setAutoScroll(false)
        log.scrollToBottom()
        log.clear()
        check(log.text().isEmpty())
        val progress = ui.progressRow(page, "Progress", 50, 100)
        progress.setMax(200)
        progress.setProgress(150)
        progress.setTitle("Progress updated")

        val pager = ui.lazyPager(
            listOf("A", "B"),
            listOf(Supplier { ui.label("Page A") }, Supplier { ui.label("Page B") }),
            0
        )
        check(pager.selectedIndex == 0)
        check(pager.currentPage() != null)
        pager.select(1)
        check(pager.selectedIndex == 1)
        pager.setLabel(1, "B updated")
        check(pager.pageCount() == 2)
        val pagerHost = LinearLayout(activity)
        pagerHost.addView(pager, LinearLayout.LayoutParams(600, 400))
        pagerHost.measure(
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY)
        )
        pagerHost.layout(0, 0, 600, 400)

        val navigator = ui.navigator()
        navigator.setRoot(ui.page())
        check(navigator.depth() == 1 && !navigator.canGoBack())
        check(!navigator.onBackPressed())
        navigator.push("Next", ui.page(), "subtitle")
        check(navigator.depth() == 2 && navigator.canGoBack())
        check(navigator.onBackPressed())
        check(navigator.depth() == 1)
        check(!navigator.clearToRoot())

        val confirm = ui.confirm("Title", "Message", Runnable {})
        check(confirm.isShowing)
        confirm.dismiss()
        val prompt = ui.prompt("Prompt", "initial", "hint") {}
        check(prompt.isShowing)
        prompt.dismiss()
        val choose = ui.choose("Choose", listOf("A", "B"), 0) {}
        check(choose.isShowing)
        choose.dismiss()
        val multi = ui.multiChoose("Multi", listOf("A", "B"), setOf(0)) {}
        check(multi.isShowing)
        multi.dismiss()
        val search = ui.searchChoose("Search", listOf("A", "B")) {}
        check(search.isShowing)
        search.dismiss()
        val form = ui.form("Form").addField("key", "Label", "initial").show {}
        check(form.isShowing)
        form.dismiss()
    }
}
