package com.yagay.common.web

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** Compose wrapper for [YWebViewHost]; lifecycle is released on dispose. */
@Composable
fun YWebView(
    url: String,
    modifier: Modifier = Modifier,
    config: YWebViewConfig = YWebViewConfig(),
    listener: YWebViewListener? = null,
    onCreated: ((YWebViewHost) -> Unit)? = null
) {
    val context = LocalContext.current
    val currentListener = rememberUpdatedState(listener)
    val proxy = remember {
        object : YWebViewListener {
            override fun onStateChanged(state: YWebPageState) { currentListener.value?.onStateChanged(state) }
            override fun onDownload(download: YWebDownload) { currentListener.value?.onDownload(download) }
            override fun onJsMessage(message: String) { currentListener.value?.onJsMessage(message) }
            override fun onNewWindow(url: String, headers: Map<String, String>): Boolean =
                currentListener.value?.onNewWindow(url, headers) ?: false
            override fun onPermissionRequest(request: android.webkit.PermissionRequest) {
                val target = currentListener.value
                if (target == null) request.deny() else target.onPermissionRequest(request)
            }
            override fun onFileChooserRequest(params: android.webkit.WebChromeClient.FileChooserParams, callback: android.webkit.ValueCallback<Array<android.net.Uri>>) {
                val target = currentListener.value
                if (target == null) callback.onReceiveValue(null) else target.onFileChooserRequest(params, callback)
            }
            override fun onSslError(handler: android.webkit.SslErrorHandler, error: android.net.http.SslError): Boolean =
                currentListener.value?.onSslError(handler, error) ?: false
            override fun onConsoleMessage(message: String, line: Int, source: String) {
                currentListener.value?.onConsoleMessage(message, line, source)
            }
            override fun onExternalScheme(url: String): Boolean = currentListener.value?.onExternalScheme(url) ?: false
        }
    }
    val host = remember(config) { YWebViewHost(context, config, proxy) }
    DisposableEffect(host) {
        onCreated?.invoke(host)
        onDispose { host.destroyHost() }
    }
    LaunchedEffect(url, host) {
        if (host.url() != url) host.loadUrl(url)
    }
    AndroidView(factory = { host }, modifier = modifier.fillMaxSize())
}

/** Compose browser screen with a compact title strip and multi-tab WebView content. */
@Composable
fun YWebBrowserScreen(
    initialUrl: String = "about:blank",
    modifier: Modifier = Modifier,
    config: YWebViewConfig = YWebViewConfig(),
    listener: YWebViewListener? = null
) {
    val context = LocalContext.current
    val currentListener = rememberUpdatedState(listener)
    var title by remember { mutableStateOf("") }
    val browser = remember {
        val proxy = object : YWebViewListener {
            override fun onStateChanged(state: YWebPageState) {
                title = state.title.ifBlank { state.url }
                currentListener.value?.onStateChanged(state)
            }
            override fun onDownload(download: YWebDownload) { currentListener.value?.onDownload(download) }
            override fun onJsMessage(message: String) { currentListener.value?.onJsMessage(message) }
            override fun onNewWindow(url: String, headers: Map<String, String>): Boolean =
                currentListener.value?.onNewWindow(url, headers) ?: false
            override fun onPermissionRequest(request: android.webkit.PermissionRequest) {
                val target = currentListener.value
                if (target == null) request.deny() else target.onPermissionRequest(request)
            }
            override fun onFileChooserRequest(params: android.webkit.WebChromeClient.FileChooserParams, callback: android.webkit.ValueCallback<Array<android.net.Uri>>) {
                val target = currentListener.value
                if (target == null) callback.onReceiveValue(null) else target.onFileChooserRequest(params, callback)
            }
            override fun onSslError(handler: android.webkit.SslErrorHandler, error: android.net.http.SslError): Boolean =
                currentListener.value?.onSslError(handler, error) ?: false
            override fun onConsoleMessage(message: String, line: Int, source: String) {
                currentListener.value?.onConsoleMessage(message, line, source)
            }
            override fun onExternalScheme(url: String): Boolean = currentListener.value?.onExternalScheme(url) ?: false
        }
        YWebBrowserView(context, config, proxy)
    }
    fun refreshTitle() {
        val tab = browser.activeTab()
        title = tab?.title?.ifBlank { tab.url }.orEmpty()
    }
    DisposableEffect(browser) {
        browser.onTabsChanged = { refreshTitle() }
        onDispose { browser.closeAll() }
    }
    LaunchedEffect(initialUrl, browser) {
        if (browser.tabCount() == 0) browser.newTab(initialUrl, true)
        else if (initialUrl != "about:blank") browser.loadUrl(initialUrl)
        refreshTitle()
    }
    Column(modifier.fillMaxSize()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
        )
        AndroidView(factory = { browser }, modifier = Modifier.weight(1f).fillMaxWidth())
    }
}

/** Hosted template alias for the Compose browser screen. */
@Composable
fun YHostedBrowserChrome(
    initialUrl: String = "about:blank",
    modifier: Modifier = Modifier,
    config: YWebViewConfig = YWebViewConfig(),
    listener: YWebViewListener? = null
) {
    YWebBrowserScreen(initialUrl, modifier, config, listener)
}
