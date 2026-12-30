package com.yagay.common.web

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.yagay.common.YCommonUiTokens
import com.yagay.common.compose.YIcon
import com.yagay.common.ui.R as UiR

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
            override fun onFileChooserRequest(params: android.webkit.WebChromeClient.FileChooserParams, callback: android.webkit.ValueCallback<Array<Uri>>) {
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

/** Compose-owned multi-tab browser state. Each tab owns a [YWebViewHost] and retains its own history. */
class YWebBrowserState(
    private val context: Context,
    private val config: YWebViewConfig = YWebViewConfig()
) {
    private val hosts = LinkedHashMap<String, YWebViewHost>()
    private val tabState = mutableStateListOf<YWebTab>()
    var activeId by mutableStateOf<String?>(null)
        private set
    var listener: YWebViewListener? = null

    val tabs: List<YWebTab> get() = tabState

    fun newTab(url: String = "about:blank", activate: Boolean = true): YWebTab {
        val tab = YWebTab(url = url)
        tabState.add(tab)
        val host = YWebViewHost(context, config, ForwardingListener(tab.id))
        hosts[tab.id] = host
        if (url != "about:blank") host.loadUrl(url)
        if (activate || activeId == null) selectTab(tab.id)
        return tab
    }

    fun selectTab(id: String): Boolean {
        if (id !in hosts) return false
        activeId = id
        syncTab(id)
        return true
    }

    fun closeTab(id: String): Boolean {
        val host = hosts.remove(id) ?: return false
        val index = tabState.indexOfFirst { it.id == id }
        if (index >= 0) tabState.removeAt(index)
        host.destroyHost()
        if (activeId == id) {
            activeId = tabState.lastOrNull()?.id
            activeId?.let(::syncTab)
        }
        return true
    }

    fun closeAll() {
        tabState.map { it.id }.forEach { closeTab(it) }
    }

    fun dispose() {
        hosts.values.forEach { it.destroyHost() }
        hosts.clear()
        tabState.clear()
        activeId = null
    }

    fun clearBrowsingData() {
        hosts.values.forEach { it.clearBrowsingData() }
        YWebViewHost.clearSharedBrowsingData(context)
    }

    fun activeTab(): YWebTab? = activeId?.let { id -> tabState.firstOrNull { it.id == id } }
    fun activeHost(): YWebViewHost? = activeId?.let { hosts[it] }
    fun tabCount(): Int = tabState.size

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
        val state = host.state()
        updateTab(id) {
            it.copy(
                url = state.url,
                title = state.title,
                progress = state.progress,
                loading = state.loading,
                canGoBack = state.canGoBack,
                canGoForward = state.canGoForward
            )
        }
    }

    private fun updateTab(id: String, transform: (YWebTab) -> YWebTab) {
        val index = tabState.indexOfFirst { it.id == id }
        if (index >= 0) tabState[index] = transform(tabState[index])
    }

    private inner class ForwardingListener(private val tabId: String) : YWebViewListener {
        override fun onStateChanged(state: YWebPageState) {
            updateTab(tabId) {
                it.copy(
                    url = state.url,
                    title = state.title,
                    progress = state.progress,
                    loading = state.loading,
                    canGoBack = state.canGoBack,
                    canGoForward = state.canGoForward
                )
            }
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

@Composable
fun rememberYWebBrowserState(config: YWebViewConfig = YWebViewConfig()): YWebBrowserState {
    val context = LocalContext.current
    return remember(context, config) { YWebBrowserState(context, config) }
}

/** Compose browser screen with address bar, tab strip and multi-tab WebView content. */
@Composable
fun YWebBrowserScreen(
    initialUrl: String = "about:blank",
    modifier: Modifier = Modifier,
    config: YWebViewConfig = YWebViewConfig(),
    listener: YWebViewListener? = null,
    searchUrlTemplate: String = "https://www.google.com/search?q=%s"
) {
    val state = rememberYWebBrowserState(config)
    SideEffect { state.listener = listener }
    DisposableEffect(state) { onDispose { state.dispose() } }
    LaunchedEffect(initialUrl, state) {
        if (state.tabCount() == 0) state.newTab(initialUrl, true)
        else if (initialUrl != "about:blank" && state.activeTab()?.url != initialUrl) state.loadUrl(initialUrl)
    }
    val tabs = state.tabs
    val activeId = state.activeId
    val active = state.activeTab()
    val host = state.activeHost()
    var address by remember { mutableStateOf(active?.url?.takeIf { it != "about:blank" }.orEmpty()) }
    var addressFocused by remember { mutableStateOf(false) }
    LaunchedEffect(activeId, active?.url) {
        if (!addressFocused) address = active?.url?.takeIf { it != "about:blank" }.orEmpty()
    }
    val focusManager = LocalFocusManager.current
    fun navigate(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        val url = when {
            text.startsWith("http://") || text.startsWith("https://") || text.startsWith("file://") || text.startsWith("about:") -> text
            text.contains(".") && !text.contains(" ") -> "https://$text"
            else -> if (searchUrlTemplate.contains("%s")) String.format(searchUrlTemplate, Uri.encode(text)) else searchUrlTemplate + Uri.encode(text)
        }
        state.loadUrl(url)
        focusManager.clearFocus()
    }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = YCommonUiTokens.LabelGap.dp, vertical = YCommonUiTokens.LabelGap.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { state.goBack() }, enabled = active?.canGoBack == true) {
                    val tint = if (active?.canGoBack == true) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .35f)
                    YIcon("chevron-right", Modifier.rotate(180f), tint)
                }
                IconButton(onClick = { state.goForward() }, enabled = active?.canGoForward == true) {
                    val tint = if (active?.canGoForward == true) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .35f)
                    YIcon("chevron-right", tint = tint)
                }
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    modifier = Modifier.weight(1f).onFocusChanged { addressFocused = it.isFocused },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    placeholder = { Text("https://") },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { navigate(address) })
                )
                IconButton(onClick = { state.reload() }) { YIcon("refresh") }
                TextButton(onClick = { state.newTab() }) { Text(tabs.size.coerceAtLeast(1).toString()) }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = YCommonUiTokens.LabelGap.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(YCommonUiTokens.LabelGap.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, tab ->
                    val isActive = tab.id == activeId
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { state.selectTab(tab.id) }
                    ) {
                        Row(
                            Modifier.padding(start = YCommonUiTokens.ControlGap.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                tab.title.ifBlank { tab.url.takeIf { it != "about:blank" }.orEmpty().ifBlank { stringResource(UiR.string.yc_hosted_tab) + " ${index + 1}" } },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 150.dp)
                            )
                            IconButton(onClick = { state.closeTab(tab.id) }, modifier = Modifier.size(28.dp)) {
                                YIcon("close", Modifier.size(14.dp))
                            }
                        }
                    }
                }
                TextButton(onClick = { state.newTab() }, modifier = Modifier.height(32.dp)) { Text("+") }
            }
        }
        if (active?.loading == true) {
            LinearProgressIndicator(
                progress = { active.progress.coerceIn(0, 100) / 100f },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
        val title = active?.title?.ifBlank { active.url }?.takeIf { it != "about:blank" }.orEmpty()
        if (title.isNotBlank()) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(
                    horizontal = YCommonUiTokens.CardPaddingH.dp,
                    vertical = YCommonUiTokens.LabelGap.dp
                )
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (host != null && activeId != null) {
                key(activeId) { AndroidView(factory = { host }, modifier = Modifier.fillMaxSize()) }
            }
        }
    }
}

/** Hosted template alias for the Compose browser screen. */
@Composable
fun YHostedBrowserChrome(
    initialUrl: String = "about:blank",
    modifier: Modifier = Modifier,
    config: YWebViewConfig = YWebViewConfig(),
    listener: YWebViewListener? = null,
    searchUrlTemplate: String = "https://www.google.com/search?q=%s"
) {
    YWebBrowserScreen(initialUrl, modifier, config, listener, searchUrlTemplate)
}
