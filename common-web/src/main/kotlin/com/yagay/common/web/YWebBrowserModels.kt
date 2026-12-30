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

/** Enqueue a WebView download into the shared transfer queue with a sanitized filename. */
fun YWebDownload.enqueue(queue: com.yagay.common.services.hosted.YHostedTransferQueue, directory: java.io.File): String {
    if (!directory.isDirectory) directory.mkdirs()
    val safe = suggestedName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "download.bin" }
    return queue.enqueue(url, java.io.File(directory, safe), suggestedName)
}
