package com.yagay.common.web

import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.net.URI
import java.util.Locale

/** Request interceptor invoked from WebViewClient.shouldInterceptRequest. Return null to continue
 * normal WebView loading, or a WebResourceResponse to replace/block the request. */
fun interface YWebRequestInterceptor {
    fun intercept(request: WebResourceRequest): WebResourceResponse?
}

/** Bounded URL content blocker for WebView requests (not a Chromium/headless proxy). Rules are
 * checked in order: allow rules win, then block rules, then the default policy. */
class YWebContentBlocker private constructor(
    private val allowHosts: List<String>,
    private val blockHosts: List<String>,
    private val allowPatterns: List<Regex>,
    private val blockPatterns: List<Regex>,
    private val defaultBlocked: Boolean
) : YWebRequestInterceptor {
    override fun intercept(request: WebResourceRequest): WebResourceResponse? {
        return if (isBlocked(request.url?.toString().orEmpty())) blockedResponse() else null
    }

    fun isBlocked(url: String): Boolean {
        if (url.isBlank()) return defaultBlocked
        val lower = url.lowercase(Locale.ROOT)
        if (lower.startsWith("about:") || lower.startsWith("data:") || lower.startsWith("blob:") || lower.startsWith("javascript:"))
            return false
        val host = hostOf(url)
        if (host != null) {
            if (allowHosts.any { hostMatches(host, it) }) return false
            if (blockHosts.any { hostMatches(host, it) }) return true
        }
        if (allowPatterns.any { it.containsMatchIn(url) }) return false
        if (blockPatterns.any { it.containsMatchIn(url) }) return true
        return defaultBlocked
    }

    fun blockedResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap<String, String>(), ByteArrayInputStream(ByteArray(0)))

    companion object {
        private const val MAX_RULES = 64
        private const val MAX_PATTERN_CHARS = 512

        fun allowOnly(hosts: Set<String>): YWebContentBlocker =
            YWebContentBlocker(validateHosts(hosts), emptyList(), emptyList(), emptyList(), true)

        fun blockHosts(hosts: Set<String>): YWebContentBlocker =
            YWebContentBlocker(emptyList(), validateHosts(hosts), emptyList(), emptyList(), false)

        fun fromPatterns(blockPatterns: Collection<String>, allowPatterns: Collection<String> = emptySet(),
                         defaultBlocked: Boolean = false): YWebContentBlocker {
            require(blockPatterns.size + allowPatterns.size <= MAX_RULES) { "rule limit" }
            return YWebContentBlocker(emptyList(), emptyList(), compileAll(allowPatterns), compileAll(blockPatterns), defaultBlocked)
        }

        private fun compileAll(patterns: Collection<String>): List<Regex> = patterns.map { raw ->
            require(raw.isNotEmpty() && raw.length <= MAX_PATTERN_CHARS) { "pattern limit" }
            Regex(raw)
        }

        private fun validateHosts(hosts: Set<String>): List<String> {
            require(hosts.size <= MAX_RULES) { "host limit" }
            return hosts.map { raw ->
                val host = raw.trim().lowercase(Locale.ROOT).removePrefix("*.")
                require(host.matches(Regex("[a-z0-9](?:[a-z0-9.-]{0,251}[a-z0-9])?")) && !host.contains("..")) { "host" }
                host
            }.distinct()
        }

        internal fun hostOf(url: String): String? {
            return try {
                val uri = URI(url)
                val host = uri.host ?: return null
                host.lowercase(Locale.ROOT).trimEnd('.')
            } catch (_: Exception) {
                null
            }
        }

        internal fun hostMatches(host: String, rule: String): Boolean =
            host == rule || host.endsWith("." + rule)
    }
}

/** Per-origin WebView preferences. Android WebView shares one cookie/storage process, so cookie
 * and storage settings are applied as best-effort process-wide switches when a site is loaded. */
data class YWebSitePolicy(
    val host: String,
    val allowJavaScript: Boolean = true,
    val allowDomStorage: Boolean = true,
    val allowCookies: Boolean = true,
    val allowVideoCapture: Boolean = false,
    val allowAudioCapture: Boolean = false,
    val allowProtectedMedia: Boolean = false,
    val allowFileChooser: Boolean = true,
    val allowDownloads: Boolean = true
) {
    init {
        require(host.matches(Regex("[a-z0-9](?:[a-z0-9.-]{0,251}[a-z0-9])?")) && !host.contains("..")) { "host" }
    }
}

class YWebSitePolicyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ycommon_web_site_policy", Context.MODE_PRIVATE)

    fun policyFor(url: String): YWebSitePolicy? {
        val host = YWebContentBlocker.hostOf(url) ?: return null
        var best: String? = null
        for (stored in hosts()) {
            if (host == stored || host.endsWith(".$stored")) {
                if (best == null || stored.length > best.length) best = stored
            }
        }
        return best?.let { policy(it) }
    }

    fun policy(host: String): YWebSitePolicy? {
        val normalized = host.lowercase(Locale.ROOT)
        if (normalized !in hosts()) return null
        return YWebSitePolicy(
            host = normalized,
            allowJavaScript = prefs.getBoolean("$normalized.js", true),
            allowDomStorage = prefs.getBoolean("$normalized.dom", true),
            allowCookies = prefs.getBoolean("$normalized.cookies", true),
            allowVideoCapture = prefs.getBoolean("$normalized.video", false),
            allowAudioCapture = prefs.getBoolean("$normalized.audio", false),
            allowProtectedMedia = prefs.getBoolean("$normalized.protected", false),
            allowFileChooser = prefs.getBoolean("$normalized.fileChooser", true),
            allowDownloads = prefs.getBoolean("$normalized.downloads", true)
        )
    }

    fun save(policy: YWebSitePolicy) {
        val names = hosts().toMutableSet()
        require(names.size <= 256 || policy.host in names) { "site policy limit" }
        names.add(policy.host)
        prefs.edit()
            .putStringSet("hosts", HashSet(names))
            .putBoolean("${policy.host}.js", policy.allowJavaScript)
            .putBoolean("${policy.host}.dom", policy.allowDomStorage)
            .putBoolean("${policy.host}.cookies", policy.allowCookies)
            .putBoolean("${policy.host}.video", policy.allowVideoCapture)
            .putBoolean("${policy.host}.audio", policy.allowAudioCapture)
            .putBoolean("${policy.host}.protected", policy.allowProtectedMedia)
            .putBoolean("${policy.host}.fileChooser", policy.allowFileChooser)
            .putBoolean("${policy.host}.downloads", policy.allowDownloads)
            .apply()
    }

    fun delete(host: String) {
        val normalized = host.lowercase(Locale.ROOT)
        val names = hosts().toMutableSet()
        if (!names.remove(normalized)) return
        prefs.edit().putStringSet("hosts", names)
            .remove("$normalized.js").remove("$normalized.dom").remove("$normalized.cookies")
            .remove("$normalized.video").remove("$normalized.audio").remove("$normalized.protected")
            .remove("$normalized.fileChooser").remove("$normalized.downloads").apply()
    }

    fun clear() { prefs.edit().clear().apply() }

    fun all(): List<YWebSitePolicy> = hosts().sorted().mapNotNull { policy(it) }

    private fun hosts(): Set<String> = prefs.getStringSet("hosts", emptySet()).orEmpty()
}
