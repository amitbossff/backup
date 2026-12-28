package com.example.webview

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView

object TelegramWebConfig {
  const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

  const val BLOB_BRIDGE_NAME = "TeleWebBlobDownloader"
  const val SELECTION_BRIDGE_NAME = "TeleWebSelectionBridge"

  private val ALLOWED_INTERNAL_HOSTS = setOf(
    "web.telegram.org",
    "telegram.org",
    "www.telegram.org",
    "t.me",
    "oauth.telegram.org",
    "fragment.com",
    "comments.app",
  )

  fun isTelegramHost(uri: Uri?): Boolean {
    val host = uri?.host?.lowercase() ?: return false
    return host in ALLOWED_INTERNAL_HOSTS || host.endsWith(".telegram.org")
  }

  fun buildMobileUserAgent(defaultUserAgent: String): String {
    // Strip the "; wv" token so Telegram Web enables full modern Chrome capabilities
    return defaultUserAgent
      .replace("; wv", "")
      .replace(Regex("Version/\\d+\\.\\d+\\s+"), "")
      .trim()
  }

  @SuppressLint("SetJavaScriptEnabled")
  fun configureWebView(
    webView: WebView,
    defaultUserAgent: String,
    desktopMode: Boolean,
    textZoomPercent: Int,
    useDarkTheme: Boolean,
    smoothBoost: Boolean,
  ) {
    val settings = webView.settings
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    @Suppress("DEPRECATION")
    settings.databaseEnabled = true
    settings.javaScriptCanOpenWindowsAutomatically = false
    settings.setSupportMultipleWindows(false)
    settings.mediaPlaybackRequiresUserGesture = false
    settings.cacheMode = WebSettings.LOAD_DEFAULT
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    settings.allowFileAccess = false
    settings.allowContentAccess = true
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      settings.safeBrowsingEnabled = true
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      settings.offscreenPreRaster = smoothBoost
    }

    // Smooth scrolling and rendering
    settings.loadsImagesAutomatically = true
    settings.textZoom = textZoomPercent.coerceIn(80, 130)

    if (desktopMode) {
      settings.userAgentString = DESKTOP_USER_AGENT
      settings.useWideViewPort = true
      settings.loadWithOverviewMode = true
      settings.setSupportZoom(true)
      settings.builtInZoomControls = true
      settings.displayZoomControls = false
    } else {
      settings.userAgentString = buildMobileUserAgent(defaultUserAgent)
      settings.useWideViewPort = true
      settings.loadWithOverviewMode = false
      settings.setSupportZoom(false)
      settings.builtInZoomControls = false
      settings.displayZoomControls = false
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      settings.isAlgorithmicDarkeningAllowed = useDarkTheme
    }

    // Persistent login cookies
    val cookieManager = CookieManager.getInstance()
    cookieManager.setAcceptCookie(true)
    cookieManager.setAcceptThirdPartyCookies(webView, true)

    // Use LAYER_TYPE_NONE so Chromium renders straight to the hardware-accelerated window
    // without an extra offscreen texture pass that caps refresh rate / causes scroll jank.
    webView.isVerticalScrollBarEnabled = false
    webView.isHorizontalScrollBarEnabled = false
    webView.setLayerType(WebView.LAYER_TYPE_NONE, null)
    webView.isScrollbarFadingEnabled = true
  }

  /**
   * Injects or removes lightweight GPU-friendly CSS that eliminates expensive backdrop-filter
   * blur passes in Telegram Web A/K (which frequently throttle Android WebView to 30–60 FPS).
   */
  fun smoothBoostCssScript(enabled: Boolean): String {
    return if (enabled) {
      """
      (function() {
        var id = '__teleweb_smooth_boost_style';
        if (document.getElementById(id)) return;
        var style = document.createElement('style');
        style.id = id;
        style.textContent =
          '*, *::before, *::after { backdrop-filter: none !important; -webkit-backdrop-filter: none !important; }' +
          '.Message, .bubble { contain: layout style; }' +
          '.MessageList, .bubbles-inner { -webkit-overflow-scrolling: touch; overscroll-behavior-y: contain; }' +
          '.Transition, .MiddleHeader, .SelectionHeader, .selection-wrapper { will-change: transform; }';
        (document.head || document.documentElement).appendChild(style);
      })();
      """.trimIndent()
    } else {
      """
      (function() {
        var el = document.getElementById('__teleweb_smooth_boost_style');
        if (el && el.parentNode) el.parentNode.removeChild(el);
      })();
      """.trimIndent()
    }
  }

  /**
   * Hooks blob anchor clicks inside Telegram Web so photos/videos/documents downloaded
   * from blob: URLs are streamed to Android Downloads via the JS bridge.
   */
  fun blobHookScript(): String = """
    (function() {
      if (window.__telewebBlobHooked) return;
      window.__telewebBlobHooked = true;

      document.addEventListener('click', function(e) {
        var anchor = e.target && e.target.closest ? e.target.closest('a[href^="blob:"], a[download]') : null;
        if (!anchor) return;
        var href = anchor.getAttribute('href') || '';
        if (!href.startsWith('blob:') && !href.startsWith('data:')) return;
        var filename = anchor.getAttribute('download') || ('telegram_' + Date.now());
        if (window.$BLOB_BRIDGE_NAME) {
          e.preventDefault();
          fetch(href)
            .then(function(r) { return r.blob(); })
            .then(function(blob) {
              var reader = new FileReader();
              reader.onloadend = function() {
                window.$BLOB_BRIDGE_NAME.saveBase64(reader.result, filename, blob.type || 'application/octet-stream');
              };
              reader.readAsDataURL(blob);
            })
            .catch(function() {});
        }
      }, true);
    })();
  """.trimIndent()
}
