package com.yagay.common.services.hosted.host

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject

/** Optional transparent share/view capture surface. Declare it in the host manifest and optionally set
 * the activity meta-data com.yagay.common.hosted.HOST_ACTIVITY to the host activity class to open. */
class YHostedCaptureActivity : Activity() {
    companion object {
        const val PREFS = "ycommon_hosted_capture"
        const val KEY_PENDING = "pending"
        const val META_HOST_ACTIVITY = "com.yagay.common.hosted.HOST_ACTIVITY"
        const val PENDING_TTL_MS = 24L * 60 * 60 * 1000
        const val MAX_PENDING = 32
        private val URL = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)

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

        fun clearExpired(context: Context): Int {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val cutoff = System.currentTimeMillis() - PENDING_TTL_MS
            val remaining = JSONArray()
            var removed = 0
            try {
                val array = JSONArray(prefs.getString(KEY_PENDING, "[]") ?: "[]")
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    if (item.optLong("ts", 0L) >= cutoff) remaining.put(item) else removed++
                }
            } catch (_: Exception) { }
            if (removed > 0) prefs.edit().putString(KEY_PENDING, remaining.toString()).commit()
            return removed
        }

        fun consume(context: Context, url: String): Boolean {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val remaining = JSONArray()
            val cutoff = System.currentTimeMillis() - PENDING_TTL_MS
            var removed = false
            try {
                val array = JSONArray(prefs.getString(KEY_PENDING, "[]") ?: "[]")
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    if (item.optLong("ts", 0L) < cutoff) continue
                    if (!removed && item.optString("url") == url) removed = true else remaining.put(item)
                }
            } catch (_: Exception) { }
            if (removed) prefs.edit().putString(KEY_PENDING, remaining.toString()).commit()
            return removed
        }
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val captured = LinkedHashSet<String>()
        val incoming = intent
        if (incoming != null) {
            when (incoming.action) {
                Intent.ACTION_VIEW -> {
                    val data = incoming.data?.toString()
                    if (data != null && URL.matches(data)) captured.add(data)
                }
                Intent.ACTION_SEND -> {
                    val text = incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                    if (text != null) URL.findAll(text).forEach { captured.add(it.value.take(4096)) }
                    val uri = incoming.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                    if (uri != null && URL.matches(uri.toString())) captured.add(uri.toString())
                }
                Intent.ACTION_SEND_MULTIPLE -> {
                    val uris = incoming.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                    for (uri in uris) if (URL.matches(uri.toString())) captured.add(uri.toString())
                    val text = incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                    if (text != null) URL.findAll(text).forEach { captured.add(it.value.take(4096)) }
                }
            }
        }
        if (captured.isNotEmpty()) {
            val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val pending = try { JSONArray(prefs.getString(KEY_PENDING, "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
            val cutoff = System.currentTimeMillis() - PENDING_TTL_MS
            val next = JSONArray()
            for (i in 0 until pending.length()) {
                if (next.length() >= MAX_PENDING - 8) break
                val item = pending.optJSONObject(i) ?: continue
                if (item.optLong("ts", 0L) >= cutoff) next.put(item)
            }
            for (url in captured.take(8)) {
                next.put(JSONObject().put("url", url).put("ts", System.currentTimeMillis()))
            }
            prefs.edit().putString(KEY_PENDING, next.toString()).commit()
        }
        launchHost()
        finish()
    }

    private fun launchHost() {
        val explicit = hostActivityClass()
        val target = if (explicit != null) {
            Intent().setClassName(packageName, explicit)
        } else {
            packageManager.getLaunchIntentForPackage(packageName)
        } ?: return
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        target.putExtra("page", "capture")
        target.putExtra("source", "hosted_capture")
        runCatching { startActivity(target) }
    }

    private fun hostActivityClass(): String? {
        val configured = try {
            val info = packageManager.getActivityInfo(componentName, android.content.pm.PackageManager.GET_META_DATA)
            info.metaData?.getString(META_HOST_ACTIVITY)
                ?: applicationInfo.metaData?.getString(META_HOST_ACTIVITY)
        } catch (_: Exception) { null }
        return configured?.takeIf {
            it.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)+")) &&
                !it.startsWith("android.") && !it.startsWith("java.")
        }
    }
}
