package com.yagay.common.smoke

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.os.Build
import android.os.Bundle
import com.yagay.common.CommonSettingSchema
import com.yagay.common.CommonSettingsStore
import com.yagay.hook.ApkInventory
import com.yagay.hook.log.YLogEngine

/** Runs without core library desugaring, LSPosed, or a host app. */
class Api29Instrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val result = Bundle()
        val outcome = runCatching {
            check(Build.VERSION.SDK_INT == 29)
            val ctx = targetContext
            val apk = ctx.applicationInfo
            val paths = ApkInventory.paths(apk.sourceDir, apk.splitSourceDirs)
            val inventory = ApkInventory.inspect(paths, "smoke-v1", ctx.packageName, 1, 0, "",
                128L * 1024 * 1024, 256L * 1024 * 1024, 128)
            check(inventory.dex().isNotEmpty())

            val prefs = ctx.getSharedPreferences("smoke", Context.MODE_PRIVATE)
            val schema = CommonSettingSchema(listOf(
                CommonSettingSchema.Spec("flag", CommonSettingSchema.Type.BOOLEAN, false)
            ))
            check(CommonSettingsStore.apply(prefs, schema, mapOf("flag" to true)))
            check(CommonSettingsStore.snapshot(prefs, schema)["flag"] == true)

            val root = ctx.cacheDir.resolve("api29-smoke").apply { deleteRecursively() }
            YLogEngine(root, "smoke", "main", android.os.Process.myPid()).use { log ->
                log.setBuildInfo("instrumentation", "ci", "test")
                log.lifecycle("smoke.checked")
                val snapshot = log.snapshot()
                check(snapshot.getValue("manifest.txt").contains("local_flush=true"))
                check(snapshot.getValue("timeline.txt").contains("smoke.checked"))
            }
        }
        result.putString("api29", if (outcome.isSuccess) "PASS" else "FAIL")
        outcome.exceptionOrNull()?.let { result.putString("error", android.util.Log.getStackTraceString(it)) }
        finish(if (outcome.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED, result)
    }
}
