package com.yagay.common.services.hosted.host

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yagay.common.sdk.YCommonAndroid
import com.yagay.common.services.hosted.YHostedServices
import org.json.JSONArray
import org.json.JSONObject

/** Optional host receiver for boot, package and user lifecycle events. Declare it in the host manifest. */
class YHostedSystemReceiver : BroadcastReceiver() {
    companion object {
        const val PREFS = "ycommon_hosted_system"
        const val KEY_PENDING = "pending"
        const val TOPIC = "ycommon.system"
        private const val SOURCE = "host"
        private const val MAX_PENDING = 32
        private const val PENDING_TTL_MS = 24L * 60 * 60 * 1000

        fun readPending(context: Context): List<JSONObject> {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val out = ArrayList<JSONObject>()
            val cutoff = System.currentTimeMillis() - PENDING_TTL_MS
            try {
                val array = JSONArray(prefs.getString(KEY_PENDING, "[]") ?: "[]")
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    if (item.optLong("ts", 0L) >= cutoff) out.add(item)
                }
            } catch (_: Exception) { }
            return out
        }
    }

    private fun eventFor(action: String?): String? = when (action) {
        Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> "boot"
        Intent.ACTION_USER_PRESENT -> "user_present"
        Intent.ACTION_PACKAGE_ADDED -> "package_added"
        Intent.ACTION_PACKAGE_REPLACED -> "package_replaced"
        Intent.ACTION_PACKAGE_REMOVED, Intent.ACTION_PACKAGE_FULLY_REMOVED -> "package_removed"
        else -> null
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val event = eventFor(intent?.action) ?: return
        val pkg = intent?.data?.schemeSpecificPart
            ?.takeIf { it.matches(Regex("[A-Za-z0-9_][A-Za-z0-9_.-]{0,126}")) }.orEmpty()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val pending = try { JSONArray(prefs.getString(KEY_PENDING, "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        val cutoff = System.currentTimeMillis() - PENDING_TTL_MS
        val next = JSONArray()
        for (i in 0 until pending.length()) {
            if (next.length() >= MAX_PENDING - 1) break
            val item = pending.optJSONObject(i) ?: continue
            if (item.optLong("ts", 0L) >= cutoff) next.put(item)
        }
        next.put(JSONObject().put("event", event).put("pkg", pkg).put("ts", System.currentTimeMillis()))
        prefs.edit().putString(KEY_PENDING, next.toString()).commit()
        runCatching {
            YCommonAndroid.get().services().require(YHostedServices::class.java).events().publish(SOURCE, TOPIC, event)
        }
    }
}
