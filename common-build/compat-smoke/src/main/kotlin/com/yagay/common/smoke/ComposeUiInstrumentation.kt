package com.yagay.common.smoke

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.yagay.common.YCommonAppearance
import com.yagay.common.YCommonUiTokens
import com.yagay.common.compose.YCommonAppTheme
import com.yagay.common.compose.YCommonDiagnosticPanelContent
import com.yagay.common.compose.YHostedAccordion
import com.yagay.common.compose.YHostedBanner
import com.yagay.common.compose.YHostedPageSpecContent
import com.yagay.common.compose.YHostedSearchBar
import com.yagay.common.compose.YIcon
import com.yagay.common.compose.YSwitchControl
import com.yagay.common.hosted.YAppIconLoader
import com.yagay.common.hosted.YHostedAccordionSection
import com.yagay.common.hosted.YImageLoader
import com.yagay.common.sdk.plugin.hosted.YHostedPageSpec
import com.yagay.common.ui.CommonIcons
import java.io.File
import java.io.FileOutputStream

class ComposeSmokeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val compose = ComposeView(this).apply {
            setContent {
                YCommonAppTheme {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            YIcon("home", Modifier.size(48.dp))
                            YIcon("status", Modifier.size(48.dp))
                            YIcon("unknown-icon", Modifier.size(48.dp))
                            YIcon("check", Modifier.size(24.dp))
                            YHostedBanner("Compose smoke", modifier = Modifier.size(240.dp, 48.dp))
                            YHostedSearchBar(
                                query = "",
                                onQueryChange = {},
                                sortOptions = listOf("name"),
                                selectedSort = "name"
                            )
                            YSwitchControl(text = "Smoke switch", checked = true, onCheckedChange = {})
                            YHostedAccordion(
                                sections = listOf(
                                    YHostedAccordionSection(id = "smoke", title = "Section", expanded = true)
                                )
                            )
                            Box(Modifier.size(320.dp, 160.dp)) {
                                YCommonDiagnosticPanelContent(
                                    snapshot = mapOf("timeline.txt" to "level=INFO smoke")
                                )
                            }
                            Box(Modifier.size(320.dp, 240.dp)) {
                                YHostedPageSpecContent(
                                    spec = YHostedPageSpec.builder("Smoke page")
                                        .section("General") { section ->
                                            section.action("refresh", "Refresh", "Reload", true)
                                            section.switchRow("enabled", "Enabled", true)
                                        }
                                        .build()
                                )
                            }
                        }
                    }
                }
            }
        }
        setContentView(compose)
    }
}

/** Exercises Compose icon paths, appearance tokens and a real ComposeView on device. */
class ComposeUiInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) { super.onCreate(arguments); start() }

    override fun onStart() {
        val result = Bundle()
        val outcome = runCatching {
            for (name in CommonIcons.ids()) {
                val path = CommonIcons.resolvedPath(name)
                check(path.isNotBlank()) { "empty icon path: $name" }
                PathParser().parsePathString(path).toPath()
            }
            check(CommonIcons.resolvedPath("unknown-icon") == CommonIcons.pathData("help"))
            val light = YCommonAppearance.from(targetContext, null, false)
            val dark = YCommonAppearance.from(targetContext, null, true)
            check(!light.dark && dark.dark)
            check(light.accent != 0 && dark.accent != 0)
            check(YCommonUiTokens.PagePadding > 0 && YCommonUiTokens.CardRadius > 0)
            YImageLoader.clearMemory()
            check(YImageLoader.cachedCount() >= 0)
            val iconBitmap = YAppIconLoader.loadBitmap(targetContext, targetContext.packageName, 48)
            check(iconBitmap != null && iconBitmap.width == 48 && iconBitmap.height == 48)
            val imageFile = File(targetContext.cacheDir, "compose-smoke.png")
            val source = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            FileOutputStream(imageFile).use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val loaded = YImageLoader.loadSync(targetContext, Uri.fromFile(imageFile).toString(), 64)
            check(loaded != null && loaded.width == 8 && loaded.height == 8)
            check(YImageLoader.cachedCount() >= 1)
            YImageLoader.clearDisk(targetContext)
            check(YImageLoader.cachedCount() == 0)
            imageFile.delete()

            val activity = startActivitySync(Intent(targetContext, ComposeSmokeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            try {
                waitForIdleSync()
                var assertions: Result<Unit>? = null
                runOnMainSync {
                    assertions = runCatching {
                        val root = activity.window.decorView
                        check(root.width > 0 && root.height > 0) { "Compose activity has no size" }
                        val compose = findComposeView(root) ?: error("ComposeView missing")
                        check(compose.childCount > 0) { "ComposeView did not create its child view" }
                        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                        root.draw(Canvas(bitmap))
                        val colors = HashSet<Int>()
                        var x = 0
                        while (x < root.width) {
                            var y = 0
                            while (y < root.height) {
                                colors.add(bitmap.getPixel(x, y))
                                y += 8
                            }
                            x += 8
                        }
                        check(colors.size > 1) { "Compose UI rendered only a single color" }
                    }
                }
                checkNotNull(assertions).getOrThrow()
            } finally {
                runOnMainSync { activity.finish() }
            }
        }
        result.putString("composeUi", if (outcome.isSuccess) "PASS" else "FAIL")
        outcome.exceptionOrNull()?.let { result.putString("error", android.util.Log.getStackTraceString(it)) }
        finish(if (outcome.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED, result)
    }

    private fun findComposeView(view: View): ComposeView? {
        if (view is ComposeView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findComposeView(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }
}
