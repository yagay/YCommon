package com.yagay.common.services.hosted.host

import android.app.job.JobParameters
import android.app.job.JobService
import android.content.Context
import com.yagay.common.sdk.YCommonAndroid
import com.yagay.common.services.hosted.YHostedServices
import org.json.JSONArray
import org.json.JSONObject

/** Optional host JobService for scheduled plugin triggers. Declare it in the host manifest. */
class YHostedJobService : JobService() {
    companion object {
        const val PREFS = "ycommon_hosted_jobs"
        const val KEY_PENDING = "pending"
        const val TOPIC = "ycommon.job"
        const val EXTRA_PLUGIN = "plugin_id"
        const val EXTRA_ACTION = "action"
        const val EXTRA_TASK = "task_id"
        private const val SOURCE = "host"
        private const val MAX_PENDING = 32
        private const val PENDING_TTL_MS = 24L * 60 * 60 * 1000
        private val PLUGIN = Regex("[a-z][a-z0-9_.-]{0,63}")
        private val ACTION = Regex("[a-z][a-z0-9_.-]{0,40}")

        fun readPending(context: Context, pluginId: String): List<JSONObject> {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val out = ArrayList<JSONObject>()
            try {
                val array = JSONArray(prefs.getString(KEY_PENDING, "[]") ?: "[]")
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    if (item.optString("plugin") == pluginId) out.add(item)
                }
            } catch (_: Exception) { }
            return out
        }
    }

    override fun onStartJob(params: JobParameters): Boolean {
        val pluginId = params.extras.getString(EXTRA_PLUGIN)?.takeIf { PLUGIN.matches(it) }
        val action = params.extras.getString(EXTRA_ACTION)?.takeIf { ACTION.matches(it) } ?: "trigger"
        val taskId = params.extras.getString(EXTRA_TASK).orEmpty().take(80)
        if (pluginId != null) {
            val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
            val pending = try { JSONArray(prefs.getString(KEY_PENDING, "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
            val cutoff = System.currentTimeMillis() - PENDING_TTL_MS
            val next = JSONArray()
            for (i in 0 until pending.length()) {
                if (next.length() >= MAX_PENDING - 1) break
                val item = pending.optJSONObject(i) ?: continue
                if (item.optLong("ts", 0L) >= cutoff) next.put(item)
            }
            next.put(JSONObject().put("plugin", pluginId).put("action", action)
                .put("taskId", taskId).put("ts", System.currentTimeMillis()))
            prefs.edit().putString(KEY_PENDING, next.toString()).commit()
            val code = "$pluginId.$action".take(80)
            runCatching {
                YCommonAndroid.get().services().require(YHostedServices::class.java).events().publish(SOURCE, TOPIC, code)
            }
        }
        jobFinished(params, false)
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false
}
