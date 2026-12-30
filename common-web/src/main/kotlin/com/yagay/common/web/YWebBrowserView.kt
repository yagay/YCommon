package com.yagay.common.web

import android.content.Context
import android.net.Uri
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.yagay.common.YAppearancePreferences
import com.yagay.common.ui.UiIcon
import com.yagay.common.ui.UiTheme
import java.util.UUID

data class YWebTab(
    val id: String = UUID.randomUUID().toString(),
    var url: String = "about:blank",
    var title: String = "",
    var progress: Int = 0,
    var loading: Boolean = false
)

/** Multi-tab WebView container. Each tab owns a [YWebViewHost] and retains its own history. */
class YWebBrowserView @JvmOverloads constructor(
    context: Context,
    private val config: YWebViewConfig = YWebViewConfig(),
    listener: YWebViewListener? = null
) : FrameLayout(context) {
    private val hosts = LinkedHashMap<String, YWebViewHost>()
    private val tabModels = LinkedHashMap<String, YWebTab>()
    private val content = FrameLayout(context)
    private var activeId: String? = null
    private var listener: YWebViewListener? = listener
    var onTabsChanged: (() -> Unit)? = null

    init {
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun setListener(listener: YWebViewListener?) {
        this.listener = listener
    }

    fun newTab(url: String = "about:blank", activate: Boolean = true): YWebTab {
        val tab = YWebTab(url = url)
        val host = YWebViewHost(context, config, ForwardingListener(tab.id))
        hosts[tab.id] = host
        tabModels[tab.id] = tab
        if (url != "about:blank") host.loadUrl(url)
        if (activate || activeId == null) selectTab(tab.id)
        onTabsChanged?.invoke()
        return tab
    }

    fun selectTab(id: String): Boolean {
        val host = hosts[id] ?: return false
        activeId = id
        content.removeAllViews()
        (host.parent as? android.view.ViewGroup)?.removeView(host)
        content.addView(host, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        syncTab(id)
        onTabsChanged?.invoke()
        return true
    }

    fun closeTab(id: String): Boolean {
        val host = hosts.remove(id) ?: return false
        tabModels.remove(id)
        content.removeView(host)
        host.destroyHost()
        if (activeId == id) {
            activeId = tabModels.keys.lastOrNull()
            activeId?.let { selectTab(it) } ?: run { content.removeAllViews() }
        }
        onTabsChanged?.invoke()
        return true
    }

    fun closeAll() {
        val ids = hosts.keys.toList()
        ids.forEach { closeTab(it) }
    }

    fun clearBrowsingData() {
        hosts.values.forEach { it.clearBrowsingData() }
        YWebViewHost.clearSharedBrowsingData(context)
    }

    fun tabs(): List<YWebTab> = tabModels.values.toList()
    fun activeTab(): YWebTab? = activeId?.let { tabModels[it] }
    fun activeHost(): YWebViewHost? = activeId?.let { hosts[it] }
    fun tabCount(): Int = tabModels.size

    fun loadUrl(url: String) {
        val host = activeHost()
        if (host == null) newTab(url) else host.loadUrl(url)
    }

    fun goBack(): Boolean = activeHost()?.goBack() ?: false
    fun goForward(): Boolean = activeHost()?.goForward() ?: false
    fun reload() { activeHost()?.reload() }
    fun stopLoading() { activeHost()?.stopLoading() }

    private fun syncTab(id: String) {
        val host = hosts[id] ?: return
        val tab = tabModels[id] ?: return
        val state = host.state()
        tab.url = state.url
        tab.title = state.title
        tab.progress = state.progress
        tab.loading = state.loading
    }

    private inner class ForwardingListener(private val tabId: String) : YWebViewListener {
        override fun onStateChanged(state: YWebPageState) {
            val tab = tabModels[tabId] ?: return
            tab.url = state.url
            tab.title = state.title
            tab.progress = state.progress
            tab.loading = state.loading
            if (tabId == activeId) listener?.onStateChanged(state)
        }
        override fun onDownload(download: YWebDownload) { listener?.onDownload(download) }
        override fun onJsMessage(message: String) { listener?.onJsMessage(message) }
        override fun onNewWindow(url: String, headers: Map<String, String>): Boolean {
            if (listener?.onNewWindow(url, headers) == true) return true
            newTab(url, true)
            return true
        }
        override fun onPermissionRequest(request: android.webkit.PermissionRequest) {
            val current = listener
            if (current == null) request.deny() else current.onPermissionRequest(request)
        }
        override fun onFileChooserRequest(params: android.webkit.WebChromeClient.FileChooserParams, callback: android.webkit.ValueCallback<Array<Uri>>) {
            val current = listener
            if (current == null) callback.onReceiveValue(null) else current.onFileChooserRequest(params, callback)
        }
        override fun onSslError(handler: android.webkit.SslErrorHandler, error: android.net.http.SslError): Boolean =
            listener?.onSslError(handler, error) ?: false
        override fun onConsoleMessage(message: String, line: Int, source: String) {
            listener?.onConsoleMessage(message, line, source)
        }
        override fun onExternalScheme(url: String): Boolean = listener?.onExternalScheme(url) ?: false
    }
}

/** Browser chrome: back/forward/address/refresh/tabs/progress above a [YWebBrowserView]. */
open class YWebChromeView @JvmOverloads constructor(
    context: Context,
    private val theme: UiTheme = YAppearancePreferences.theme(context),
    config: YWebViewConfig = YWebViewConfig(),
    listener: YWebViewListener? = null,
    searchUrlTemplate: String = "https://www.google.com/search?q=%s"
) : LinearLayout(context) {
    val browser: YWebBrowserView = YWebBrowserView(context, config, listener)
    private val address: EditText
    private val progress: ProgressBar
    private val titleView: TextView
    private val tabButton: TextView
    private val tabStrip: LinearLayout
    private val backButton: android.view.View
    private val forwardButton: android.view.View
    private var updatingAddress = false
    var searchUrlTemplate: String = searchUrlTemplate

    init {
        orientation = VERTICAL
        setBackgroundColor(theme.page)
        val toolbar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(theme.dp(4), theme.dp(4), theme.dp(4), theme.dp(4))
            setBackgroundColor(theme.surface)
        }
        backButton = UiIcon(context, "chevron-right", theme.secondary, 22).apply {
            rotation = 180f
            setOnClickListener { browser.goBack() }
        }
        forwardButton = UiIcon(context, "chevron-right", theme.secondary, 22).apply {
            setOnClickListener { browser.goForward() }
        }
        toolbar.addView(backButton, LayoutParams(theme.dp(38), theme.dp(38)))
        toolbar.addView(forwardButton, LayoutParams(theme.dp(38), theme.dp(38)))
        address = EditText(context).apply {
            hint = "https://"
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            textSize = 14f
            setTextColor(theme.text)
            setHintTextColor(theme.secondary)
            setBackgroundColor(theme.muted)
            setPadding(theme.dp(10), theme.dp(6), theme.dp(10), theme.dp(6))
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    navigate(address.text.toString())
                    true
                } else false
            }
        }
        toolbar.addView(address, LayoutParams(0, theme.dp(38), 1f).apply { marginStart = theme.dp(4); marginEnd = theme.dp(4) })
        val refresh = UiIcon(context, "refresh", theme.secondary, 22).apply { setOnClickListener { browser.reload() } }
        toolbar.addView(refresh, LayoutParams(theme.dp(38), theme.dp(38)))
        tabButton = theme.label("1", 12, theme.text, true).apply {
            gravity = Gravity.CENTER
            setOnClickListener { browser.newTab("about:blank", true) }
        }
        toolbar.addView(tabButton, LayoutParams(theme.dp(34), theme.dp(34)))
        addView(toolbar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        tabStrip = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(theme.dp(4), theme.dp(2), theme.dp(4), theme.dp(2))
            setBackgroundColor(theme.muted)
        }
        val tabScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(tabStrip, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        addView(tabScroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(theme.accent)
            visibility = GONE
        }
        addView(progress, LayoutParams(LayoutParams.MATCH_PARENT, theme.dp(3)))
        titleView = theme.label("", 12, theme.secondary).apply {
            maxLines = 1
            setPadding(theme.dp(10), theme.dp(3), theme.dp(10), theme.dp(3))
        }
        addView(titleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(browser, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        browser.onTabsChanged = { updateChrome() }
        val original = listener
        browser.setListener(object : YWebViewListener by (original ?: object : YWebViewListener {}) {
            override fun onStateChanged(state: YWebPageState) {
                updateChrome(state)
                original?.onStateChanged(state)
            }
            override fun onDownload(download: YWebDownload) { original?.onDownload(download) }
            override fun onJsMessage(message: String) { original?.onJsMessage(message) }
            override fun onNewWindow(url: String, headers: Map<String, String>): Boolean {
                if (original?.onNewWindow(url, headers) == true) return true
                browser.newTab(url, true)
                return true
            }
            override fun onPermissionRequest(request: android.webkit.PermissionRequest) {
                if (original == null) request.deny() else original.onPermissionRequest(request)
            }
            override fun onFileChooserRequest(params: android.webkit.WebChromeClient.FileChooserParams, callback: android.webkit.ValueCallback<Array<Uri>>) {
                if (original == null) callback.onReceiveValue(null) else original.onFileChooserRequest(params, callback)
            }
            override fun onSslError(handler: android.webkit.SslErrorHandler, error: android.net.http.SslError): Boolean =
                original?.onSslError(handler, error) ?: false
            override fun onConsoleMessage(message: String, line: Int, source: String) {
                original?.onConsoleMessage(message, line, source)
            }
            override fun onExternalScheme(url: String): Boolean = original?.onExternalScheme(url) ?: false
        })
    }

    fun open(url: String) {
        if (browser.tabCount() == 0) browser.newTab(url, true) else browser.loadUrl(url)
    }

    private fun navigate(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        val url = when {
            text.startsWith("http://") || text.startsWith("https://") || text.startsWith("file://") || text.startsWith("about:") -> text
            text.contains(".") && !text.contains(" ") -> "https://$text"
            else -> if (searchUrlTemplate.contains("%s")) String.format(searchUrlTemplate, Uri.encode(text)) else searchUrlTemplate + Uri.encode(text)
        }
        browser.loadUrl(url)
    }

    private fun updateTabStrip() {
        tabStrip.removeAllViews()
        val active = browser.activeTab()
        browser.tabs().forEachIndexed { index, tab ->
            val chip = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(theme.dp(8), theme.dp(3), theme.dp(4), theme.dp(3))
                setBackgroundColor(if (tab.id == active?.id) theme.surface else theme.muted)
            }
            val label = theme.label(tab.title.ifBlank { tab.url.ifBlank { context.getString(com.yagay.common.ui.R.string.yc_hosted_tab) + " ${index + 1}" } }, 11, if (tab.id == active?.id) theme.accent else theme.text).apply {
                maxLines = 1
                maxWidth = theme.dp(150)
                setOnClickListener { browser.selectTab(tab.id) }
            }
            chip.addView(label, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            val close = theme.label("×", 14, theme.secondary, true).apply {
                setPadding(theme.dp(6), 0, theme.dp(6), 0)
                setOnClickListener { browser.closeTab(tab.id) }
            }
            chip.addView(close, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            tabStrip.addView(chip, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = theme.dp(4) })
        }
        val add = theme.label("+", 15, theme.accent, true).apply {
            setPadding(theme.dp(10), theme.dp(3), theme.dp(10), theme.dp(3))
            setOnClickListener { browser.newTab("about:blank", true) }
        }
        tabStrip.addView(add, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    private fun updateChrome(state: YWebPageState? = browser.activeHost()?.state()) {
        val current = state ?: YWebPageState()
        tabButton.text = browser.tabCount().coerceAtLeast(1).toString()
        updateTabStrip()
        titleView.text = current.title.ifBlank { current.url }
        progress.progress = current.progress
        progress.visibility = if (current.loading) VISIBLE else GONE
        if (!updatingAddress) {
            updatingAddress = true
            if (!address.hasFocus()) address.setText(current.url.takeIf { it != "about:blank" } ?: "")
            updatingAddress = false
        }
        backButton.alpha = if (current.canGoBack) 1f else 0.35f
        forwardButton.alpha = if (current.canGoForward) 1f else 0.35f
    }
}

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

/** Hosted-facing alias for the browser chrome template. */
class YHostedBrowserChrome @JvmOverloads constructor(
    context: Context,
    theme: UiTheme = YAppearancePreferences.theme(context),
    config: YWebViewConfig = YWebViewConfig(),
    listener: YWebViewListener? = null,
    searchUrlTemplate: String = "https://www.google.com/search?q=%s"
) : YWebChromeView(context, theme, config, listener, searchUrlTemplate)

/** Enqueue a WebView download into the shared transfer queue with a sanitized filename. */
fun YWebDownload.enqueue(queue: com.yagay.common.services.hosted.YHostedTransferQueue, directory: java.io.File): String {
    if (!directory.isDirectory) directory.mkdirs()
    val safe = suggestedName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "download.bin" }
    return queue.enqueue(url, java.io.File(directory, safe), suggestedName)
}
