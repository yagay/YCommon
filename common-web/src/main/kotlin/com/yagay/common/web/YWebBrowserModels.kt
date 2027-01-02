package com.yagay.common.web

import android.content.Context
import java.util.UUID

data class YWebTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "about:blank",
    val title: String = "",
    val progress: Int = 0,
    val loading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false
)

data class YWebProfile(
    val name: String,
    val userAgent: String? = null,
    val javaScript: Boolean = true,
    val domStorage: Boolean = true,
    val acceptCookies: Boolean = true,
    val darkMode: Boolean = false,
    val incognito: Boolean = false
)

/** Named browser profile preferences persisted in app-private SharedPreferences. */
class YWebProfileStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ycommon_web_profiles", Context.MODE_PRIVATE)

    fun profiles(): List<YWebProfile> {
        val names = prefs.getStringSet("names", emptySet())?.toList()?.sorted() ?: emptyList()
        return names.map { name ->
            YWebProfile(
                name = name,
                userAgent = prefs.getString("$name.ua", null),
                javaScript = prefs.getBoolean("$name.js", true),
                domStorage = prefs.getBoolean("$name.dom", true),
                acceptCookies = prefs.getBoolean("$name.cookies", true),
                darkMode = prefs.getBoolean("$name.dark", false),
                incognito = prefs.getBoolean("$name.incognito", false)
            )
        }
    }

    fun save(profile: YWebProfile) {
        val names = prefs.getStringSet("names", emptySet()).orEmpty().toMutableSet()
        names.add(profile.name)
        prefs.edit()
            .putStringSet("names", names)
            .putString("${profile.name}.ua", profile.userAgent)
            .putBoolean("${profile.name}.js", profile.javaScript)
            .putBoolean("${profile.name}.dom", profile.domStorage)
            .putBoolean("${profile.name}.cookies", profile.acceptCookies)
            .putBoolean("${profile.name}.dark", profile.darkMode)
            .putBoolean("${profile.name}.incognito", profile.incognito)
            .apply()
    }

    fun delete(name: String) {
        val names = prefs.getStringSet("names", emptySet()).orEmpty().toMutableSet()
        names.remove(name)
        prefs.edit().putStringSet("names", names)
            .remove("$name.ua").remove("$name.js").remove("$name.dom")
            .remove("$name.cookies").remove("$name.dark").remove("$name.incognito").apply()
    }

    fun config(profile: YWebProfile): YWebViewConfig = YWebViewConfig(
        javaScript = profile.javaScript,
        domStorage = profile.domStorage,
        acceptCookies = profile.acceptCookies,
        userAgent = profile.userAgent,
        darkMode = profile.darkMode,
        incognito = profile.incognito,
        profileName = profile.name,
        clearDataOnClose = profile.incognito
    )

    /**
     * Clears cookies, WebStorage, form data and HTTP auth for the WebView process.
     * Android WebView shares one cookie/storage store per process, so named profiles are
     * preference presets unless the host isolates them in separate processes.
     */
    fun clearData(context: Context) {
        YWebViewHost.clearSharedBrowsingData(context)
    }
}

/** Sanitize a WebView-suggested filename into a single safe path component. */
fun sanitizeWebDownloadName(name: String): String {
    val cleaned = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        .trimStart('.')
        .take(120)
        .trimEnd('.')
    return cleaned.ifBlank { "download.bin" }
}

/** Enqueue a WebView download into the app-level transfer queue with a sanitized filename and
 * optional request headers (for example User-Agent). Caller owns foreground notification and
 * destination permission (SAF or app-private directory). */
@JvmOverloads
fun YWebDownload.enqueue(
    queue: com.yagay.common.services.YTransferQueue,
    directory: java.io.File,
    headers: Map<String, String> = emptyMap()
): String {
    if (!directory.isDirectory && !directory.mkdirs()) throw IllegalStateException("download directory unavailable")
    val safe = sanitizeWebDownloadName(suggestedName)
    val requestHeaders = LinkedHashMap<String, String>()
    if (userAgent.isNotBlank()) requestHeaders["User-Agent"] = userAgent
    requestHeaders.putAll(headers)
    return queue.enqueue(url, java.io.File(directory, safe), suggestedName, requestHeaders, "", 1, 0, 0, null, null)
}

/** Hosted compatibility overload. */
fun YWebDownload.enqueue(queue: com.yagay.common.services.hosted.YHostedTransferQueue, directory: java.io.File): String {
    if (!directory.isDirectory && !directory.mkdirs()) throw IllegalStateException("download directory unavailable")
    val safe = sanitizeWebDownloadName(suggestedName)
    return queue.enqueue(url, java.io.File(directory, safe), suggestedName)
}
