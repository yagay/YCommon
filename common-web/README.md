# common-web

Compose browser UI and WebView platform host.

- `YWebViewHost`: owns one Android WebView with safe defaults (no mixed content, file access off,
  JS bridge off by default, explicit external-scheme handling), downloads, user scripts, profiles
  and browsing-data cleanup.
- `YWebView`: Compose wrapper that mounts `YWebViewHost` via `AndroidView` and destroys it on dispose.
- `YWebBrowserState` / `rememberYWebBrowserState`: Compose state holder for multiple tabs, each with
  its own `YWebViewHost`; forwards listener callbacks and exposes `newTab`, `selectTab`, `closeTab`,
  `closeAll`, `loadUrl`, `goBack`, `goForward`, `reload`, `stopLoading`, `clearBrowsingData`.
- `YWebBrowserScreen` / `YHostedBrowserChrome`: Compose address bar, back/forward/refresh, tab strip
  with close/add, loading progress and title, mounting the active tab's `YWebViewHost`.
- `YWebBrowserModels.kt`: `YWebTab`, `YWebProfile`, `YWebProfileStore`, and `YWebDownload.enqueue`.

The native `YWebBrowserView` / `YWebChromeView` / `YHostedBrowserChrome` View classes were removed
in rc.17. `common-web` depends on `common-compose` for shared `YIcon` and UI tokens.
