package com.yagay.common.web

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import java.util.concurrent.CopyOnWriteArrayList
import org.json.JSONObject

data class YWebViewConfig @JvmOverloads constructor(
    val javaScript: Boolean = true,
    val domStorage: Boolean = true,
    val database: Boolean = true,
    val allowFileAccess: Boolean = false,
    val allowContentAccess: Boolean = true,
    val mixedContent: Int = WebSettings.MIXED_CONTENT_NEVER_ALLOW,
    val safeBrowsing: Boolean = true,
    val mediaPlaybackRequiresGesture: Boolean = true,
    val acceptCookies: Boolean = true,
    val userAgent: String? = null,
    val textZoom: Int = 100,
    val darkMode: Boolean = false,
    val incognito: Boolean = false,
    val builtInZoom: Boolean = true,
    val displayZoomControls: Boolean = false,
    val profileName: String = "default",
    val javaBridge: Boolean = false,
    val bridgeName: String = "YCommonBridge",
    val clearDataOnClose: Boolean = false
)

data class YWebDownload(
    val url: String,
    val userAgent: String,
    val contentDisposition: String,
    val mimeType: String,
    val contentLength: Long,
    val suggestedName: String
)

data class YWebUserScript(
    val name: String,
    val urlPattern: Regex = Regex(".*"),
    val code: String
)

data class YWebPageState(
    val url: String = "about:blank",
    val title: String = "",
    val progress: Int = 0,
    val loading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val errorCode: Int = 0,
    val errorDescription: String = ""
)

interface YWebViewListener {
    fun onStateChanged(state: YWebPageState) {}
    fun onDownload(download: YWebDownload) {}
    fun onJsMessage(message: String) {}
    fun onNewWindow(url: String, headers: Map<String, String>): Boolean = false
    fun onPermissionRequest(request: PermissionRequest) { request.deny() }
    fun onFileChooserRequest(params: WebChromeClient.FileChooserParams, callback: ValueCallback<Array<Uri>>) { callback.onReceiveValue(null) }
    fun onSslError(handler: SslErrorHandler, error: SslError): Boolean = false
    fun onConsoleMessage(message: String, line: Int, source: String) {}
    /** Return true when the host explicitly handled a non-http(s) URL; default blocks it. */
    fun onExternalScheme(url: String): Boolean = false
}

/** Owns one WebView with sensible defaults, JS bridge, downloads, user scripts and state callbacks. */
@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION")
class YWebViewHost @JvmOverloads constructor(
    context: Context,
    val config: YWebViewConfig = YWebViewConfig(),
    listener: YWebViewListener? = null
) : FrameLayout(context) {
    private val main = Handler(Looper.getMainLooper())
    private var listener: YWebViewListener? = listener
    private val scripts = mutableListOf<YWebUserScript>()
    private val interceptors = CopyOnWriteArrayList<YWebRequestInterceptor>()
    private var sitePolicyStore: YWebSitePolicyStore? = null
    private var lastErrorCode = 0
    private var lastErrorDescription = ""
    private var lastTitle = ""
    private var lastProgress = 0
    private var lastLoading = false
    private var currentUrl = "about:blank"

    val webView: WebView = WebView(context).also { view ->
        view.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        addView(view)
        view.settings.apply {
            javaScriptEnabled = config.javaScript
            domStorageEnabled = config.domStorage
            databaseEnabled = config.database
            allowFileAccess = config.allowFileAccess
            allowContentAccess = config.allowContentAccess
            mixedContentMode = config.mixedContent
            if (android.os.Build.VERSION.SDK_INT >= 26) safeBrowsingEnabled = config.safeBrowsing
            mediaPlaybackRequiresUserGesture = config.mediaPlaybackRequiresGesture
            builtInZoomControls = config.builtInZoom
            displayZoomControls = config.displayZoomControls
            textZoom = config.textZoom
            if (config.userAgent != null) userAgentString = config.userAgent
            cacheMode = if (config.incognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                setAlgorithmicDarkeningAllowed(config.darkMode)
            } else if (config.darkMode) {
                @Suppress("DEPRECATION")
                forceDark = WebSettings.FORCE_DARK_ON
            }
        }
        CookieManager.getInstance().setAcceptCookie(config.acceptCookies)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, config.acceptCookies && !config.incognito)
        if (config.javaBridge && config.javaScript) view.addJavascriptInterface(Bridge(), config.bridgeName)
        view.webViewClient = Client()
        view.webChromeClient = Chrome()
        view.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
            val policy = sitePolicyStore?.policyFor(url)
            if (policy != null && !policy.allowDownloads) return@DownloadListener
            val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
            listener?.onDownload(YWebDownload(url, userAgent, contentDisposition, mimeType, contentLength, name))
        })
    }

    fun setListener(listener: YWebViewListener?) { this.listener = listener }

    fun setSitePolicyStore(store: YWebSitePolicyStore?) { sitePolicyStore = store }
    fun sitePolicyStore(): YWebSitePolicyStore? = sitePolicyStore

    fun addRequestInterceptor(interceptor: YWebRequestInterceptor) { interceptors.addIfAbsent(interceptor) }
    fun removeRequestInterceptor(interceptor: YWebRequestInterceptor) { interceptors.remove(interceptor) }
    fun setRequestInterceptor(interceptor: YWebRequestInterceptor?) {
        interceptors.clear()
        if (interceptor != null) interceptors.add(interceptor)
    }
    fun requestInterceptors(): List<YWebRequestInterceptor> = interceptors.toList()

    private fun applyPolicy(javaScript: Boolean, domStorage: Boolean, cookies: Boolean) {
        webView.settings.javaScriptEnabled = javaScript
        webView.settings.domStorageEnabled = domStorage
        try {
            CookieManager.getInstance().setAcceptCookie(cookies)
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, cookies && !config.incognito)
        } catch (_: RuntimeException) {}
    }

    private fun applySitePolicy(url: String) {
        val policy = sitePolicyStore?.policyFor(url)
        if (policy == null) {
            applyPolicy(config.javaScript, config.domStorage, config.acceptCookies)
            return
        }
        applyPolicy(policy.allowJavaScript, policy.allowDomStorage, policy.allowCookies)
    }

    fun loadUrl(url: String, headers: Map<String, String>? = null) {
        currentUrl = url
        applySitePolicy(url)
        if (headers.isNullOrEmpty()) webView.loadUrl(url) else webView.loadUrl(url, headers)
    }

    fun loadHtml(html: String, baseUrl: String? = null) {
        applySitePolicy(baseUrl.orEmpty())
        webView.loadDataWithBaseURL(baseUrl, html, "text/html", "UTF-8", null)
    }

    fun reload() { webView.reload() }
    fun stopLoading() { webView.stopLoading() }
    fun goBack(): Boolean = if (webView.canGoBack()) { webView.goBack(); true } else false
    fun goForward(): Boolean = if (webView.canGoForward()) { webView.goForward(); true } else false
    fun canGoBack(): Boolean = webView.canGoBack()
    fun canGoForward(): Boolean = webView.canGoForward()
    fun clearHistory() { webView.clearHistory() }
    fun clearCache(includeDisk: Boolean = true) { webView.clearCache(includeDisk) }
    fun clearCookies() { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush() }
    /** Clears WebView cookies/storage/form data. On Android WebView this is process-wide, not per profile. */
    fun clearBrowsingData() {
        clearCache(true)
        clearHistory()
        clearCookies()
        try { android.webkit.WebStorage.getInstance().deleteAllData() } catch (_: RuntimeException) {}
        try { android.webkit.WebViewDatabase.getInstance(context).clearFormData() } catch (_: RuntimeException) {}
        try { android.webkit.WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword() } catch (_: RuntimeException) {}
    }
    fun setTextZoom(percent: Int) { webView.settings.textZoom = percent.coerceIn(50, 250) }
    fun setDarkMode(enabled: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= 33) webView.settings.setAlgorithmicDarkeningAllowed(enabled)
        else {
            @Suppress("DEPRECATION")
            webView.settings.forceDark = if (enabled) WebSettings.FORCE_DARK_ON else WebSettings.FORCE_DARK_OFF
        }
    }
    fun url(): String = webView.url ?: currentUrl
    fun title(): String = webView.title ?: lastTitle
    fun state(): YWebPageState = YWebPageState(url(), title(), lastProgress, lastLoading,
        canGoBack(), canGoForward(), lastErrorCode, lastErrorDescription)

    fun evaluateJavascript(script: String, callback: ((String?) -> Unit)? = null) {
        webView.evaluateJavascript(script) { value -> callback?.invoke(value) }
    }

    fun cookiesFor(url: String): String = CookieManager.getInstance().getCookie(url) ?: ""
    fun setCookie(url: String, value: String) {
        CookieManager.getInstance().setCookie(url, value)
        CookieManager.getInstance().flush()
    }

    fun addUserScript(script: YWebUserScript) {
        scripts.add(script)
        injectScripts(url())
    }

    fun removeUserScript(name: String) { scripts.removeAll { it.name == name } }
    fun userScripts(): List<YWebUserScript> = scripts.toList()

    fun injectReadingMode() {
        evaluateJavascript("""(function(){var s=document.createElement('style');s.id='ycommon-reading';s.textContent='body{max-width:760px!important;margin:0 auto!important;padding:20px!important;line-height:1.65!important;font-size:18px!important;background:#fff!important;color:#111!important}img,video{max-width:100%!important;height:auto!important}aside,nav,footer,header,.ad,.ads,[role=navigation]{display:none!important}';document.head.appendChild(s);})();""")
    }

    fun exitReadingMode() {
        evaluateJavascript("(function(){var s=document.getElementById('ycommon-reading');if(s)s.remove();})();")
    }

    private fun injectScripts(url: String) {
        for (script in scripts) {
            if (!script.urlPattern.matches(url)) continue
            val encoded = JSONObject.quote(script.code)
            evaluateJavascript("(function(){try{var s=document.createElement('script');s.textContent=$encoded;document.documentElement.appendChild(s);}catch(e){}})();")
        }
    }

    private fun notifyState() {
        listener?.onStateChanged(state())
    }

    inner class Bridge {
        @JavascriptInterface
        fun postMessage(message: String) {
            main.post { listener?.onJsMessage(message ?: "") }
        }

        @JavascriptInterface
        fun getPlatform(): String = "android"
    }

    private inner class Client : WebViewClient() {
        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            currentUrl = url ?: currentUrl
            applySitePolicy(currentUrl)
            lastLoading = true
            lastErrorCode = 0
            lastErrorDescription = ""
            notifyState()
        }

        override fun onPageFinished(view: WebView, url: String?) {
            currentUrl = url ?: currentUrl
            lastLoading = false
            lastTitle = view.title ?: ""
            lastProgress = 100
            injectScripts(currentUrl)
            notifyState()
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url.toString()
            val scheme = request.url.scheme?.lowercase() ?: ""
            if (scheme == "http" || scheme == "https" || scheme == "about") return false
            if (scheme == "file" && config.allowFileAccess) return false
            listener?.onExternalScheme(url)
            return true
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            lastErrorCode = error.errorCode
            lastErrorDescription = error.description?.toString() ?: ""
            lastLoading = false
            notifyState()
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            if (listener?.onSslError(handler, error) == true) return
            handler.cancel()
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): android.webkit.WebResourceResponse? {
            for (interceptor in interceptors) {
                try {
                    val response = interceptor.intercept(request)
                    if (response != null) return response
                } catch (_: RuntimeException) { }
            }
            return null
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            currentUrl = url ?: currentUrl
            notifyState()
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            lastProgress = newProgress
            notifyState()
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            lastTitle = title ?: ""
            notifyState()
        }

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message): Boolean {
            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
            val probe = WebView(context).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
            }
            var destroyed = false
            fun cleanup() { if (!destroyed) { destroyed = true; probe.destroy() } }
            probe.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url.toString()
                    val handled = listener?.onNewWindow(url, emptyMap()) ?: false
                    cleanup()
                    return handled
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    cleanup()
                }
            }
            transport.webView = probe
            resultMsg.sendToTarget()
            return true
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            val policy = sitePolicyStore?.policyFor(request.origin.toString())
            if (policy != null) {
                val allowed = request.resources.filter { resource ->
                    when (resource) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> policy.allowVideoCapture
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> policy.allowAudioCapture
                        PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> policy.allowProtectedMedia
                        else -> false
                    }
                }
                if (allowed.isEmpty()) request.deny() else request.grant(allowed.toTypedArray())
                return
            }
            val current = listener
            if (current == null) request.deny() else current.onPermissionRequest(request)
        }

        override fun onShowFileChooser(webView: WebView, filePathCallback: ValueCallback<Array<Uri>>, fileChooserParams: FileChooserParams): Boolean {
            val policy = sitePolicyStore?.policyFor(webView.url ?: currentUrl)
            if (policy != null && !policy.allowFileChooser) {
                filePathCallback.onReceiveValue(null)
                return true
            }
            val current = listener
            if (current == null) { filePathCallback.onReceiveValue(null); return true }
            current.onFileChooserRequest(fileChooserParams, filePathCallback)
            return true
        }

        override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage): Boolean {
            listener?.onConsoleMessage(consoleMessage.message() ?: "", consoleMessage.lineNumber(), consoleMessage.sourceId() ?: "")
            return true
        }
    }

    fun destroyHost() {
        if (config.incognito || config.clearDataOnClose) clearBrowsingData()
        removeAllViews()
        webView.stopLoading()
        webView.destroy()
    }

    companion object {
        /** Clears process-wide WebView cookies/storage; Android WebView does not isolate storage per profile. */
        @JvmStatic
        fun clearSharedBrowsingData(context: Context) {
            try { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush() } catch (_: RuntimeException) {}
            try { android.webkit.WebStorage.getInstance().deleteAllData() } catch (_: RuntimeException) {}
            try { android.webkit.WebViewDatabase.getInstance(context).clearFormData() } catch (_: RuntimeException) {}
            try { android.webkit.WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword() } catch (_: RuntimeException) {}
        }
    }
}

class YWebJsBridge(private val onMessage: (String) -> Unit) {
    @JavascriptInterface
    fun postMessage(message: String) { onMessage(message) }
}
