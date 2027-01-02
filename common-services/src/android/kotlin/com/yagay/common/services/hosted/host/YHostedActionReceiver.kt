package com.yagay.common.services.hosted.host

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yagay.common.sdk.YCommonAndroid
import com.yagay.common.services.hosted.YHostedServices
import org.json.JSONArray
import org.json.JSONObject

/** Optional host receiver for explicit notification action PendingIntents. Declare it in the host manifest. */
class YHostedActionReceiver : BroadcastReceiver() {
    companion object {
        const val PREFS = "ycommon_hosted_actions"
        const val KEY_PENDING = "pending"
        const val TOPIC = "ycommon.action"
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
            val cutoff = System.currentTimeMillis() - PENDING_TTL_MS
            try {
                val array = JSONArray(prefs.getString(KEY_PENDING, "[]") ?: "[]")
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    if (item.optLong("ts", 0L) < cutoff) continue
                    if (item.optString("plugin") == pluginId) out.add(item)
                }
            } catch (_: Exception) { }
            return out
        }

        fun consume(context: Context, pluginId: String, action: String, taskId: String): Boolean {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val remaining = JSONArray()
            val cutoff = System.currentTimeMillis() - PENDING_TTL_MS
            var removed = false
            try {
                val array = JSONArray(prefs.getString(KEY_PENDING, "[]") ?: "[]")
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    if (item.optLong("ts", 0L) < cutoff) continue
                    if (!removed && item.optString("plugin") == pluginId && item.optString("action") == action
                        && item.optString("taskId") == taskId) {
                        removed = true
                    } else remaining.put(item)
                }
            } catch (_: Exception) { }
            if (removed) prefs.edit().putString(KEY_PENDING, remaining.toString()).commit()
            return removed
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val pluginId = intent?.getStringExtra(EXTRA_PLUGIN)?.takeIf { PLUGIN.matches(it) } ?: return
        val action = intent.getStringExtra(EXTRA_ACTION)?.takeIf { ACTION.matches(it) } ?: return
        val taskId = intent.getStringExtra(EXTRA_TASK).orEmpty().take(80)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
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
}
