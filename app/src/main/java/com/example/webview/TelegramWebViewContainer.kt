package com.example.webview

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.SelectedMessageItem
import com.example.data.TeleWebCommand
import kotlinx.coroutines.flow.SharedFlow
import org.json.JSONObject

class WebViewController {
  internal var webView: WebView? = null

  fun canGoBack(): Boolean = webView?.canGoBack() == true

  fun goBack(): Boolean {
    val wv = webView ?: return false
    return if (wv.canGoBack()) {
      wv.goBack()
      true
    } else {
      false
    }
  }

  fun clearCacheOnly() {
    webView?.clearCache(true)
  }

  fun resetSessionAndLoad(url: String) {
    val wv = webView ?: return
    wv.stopLoading()
    wv.clearCache(true)
    wv.clearFormData()
    wv.clearHistory()
    WebStorage.getInstance().deleteAllData()
    val cookieManager = CookieManager.getInstance()
    cookieManager.removeAllCookies {
      cookieManager.flush()
      wv.post { wv.loadUrl(url) }
    }
  }
}

private class CollectorJsBridge(
  private val mainHandler: Handler,
  private val onItemsCaptured: (activeCount: Int, items: List<SelectedMessageItem>) -> Unit,
) {
  @JavascriptInterface
  fun onItemsCaptured(json: String?) {
    if (json.isNullOrBlank()) return
    try {
      val obj = JSONObject(json)
      val activeCount = obj.optInt("activeCount", 0)
      val arr = obj.optJSONArray("items")
      val items = mutableListOf<SelectedMessageItem>()
      if (arr != null) {
        for (i in 0 until arr.length()) {
          val itObj = arr.optJSONObject(i) ?: continue
          items.add(
            SelectedMessageItem(
              messageId = itObj.optString("mid"),
              text = itObj.optString("text"),
            )
          )
        }
      }
      mainHandler.post {
        onItemsCaptured(activeCount, items)
      }
    } catch (_: Exception) {
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TelegramWebViewContainer(
  initialUrl: String,
  currentEngineUrl: String,
  desktopMode: Boolean,
  textZoomPercent: Int,
  useDarkTheme: Boolean,
  useSmoothCss: Boolean,
  commands: SharedFlow<TeleWebCommand>,
  controller: WebViewController,
  onProgressChanged: (Int) -> Unit,
  onPageStarted: (String?) -> Unit,
  onPageFinished: (url: String?, title: String?, canGoBack: Boolean) -> Unit,
  onCanGoBackChanged: (Boolean) -> Unit,
  onPageError: (String?) -> Unit,
  onItemsCaptured: (activeCount: Int, items: List<SelectedMessageItem>) -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val mainHandler = remember { Handler(Looper.getMainLooper()) }

  val latestEngineUrl by rememberUpdatedState(currentEngineUrl)
  val latestDesktopMode by rememberUpdatedState(desktopMode)
  val latestTextZoom by rememberUpdatedState(textZoomPercent)
  val latestUseDarkTheme by rememberUpdatedState(useDarkTheme)
  val latestUseSmoothCss by rememberUpdatedState(useSmoothCss)
  val latestOnShowMessage by rememberUpdatedState(onShowMessage)
  val latestOnItemsCaptured by rememberUpdatedState(onItemsCaptured)

  var lastAppliedDesktopMode by remember { mutableStateOf(desktopMode) }
  var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
  var pendingWebPermissionRequest by remember { mutableStateOf<PermissionRequest?>(null) }

  val fileChooserLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { result ->
    val callback = pendingFileCallback ?: return@rememberLauncherForActivityResult
    pendingFileCallback = null
    if (result.resultCode != Activity.RESULT_OK || result.data == null) {
      callback.onReceiveValue(null)
      return@rememberLauncherForActivityResult
    }
    val data = result.data
    val uris = mutableListOf<Uri>()
    data?.clipData?.let { clip ->
      for (i in 0 until clip.itemCount) {
        clip.getItemAt(i)?.uri?.let(uris::add)
      }
    }
    if (uris.isEmpty()) {
      data?.data?.let(uris::add)
    }
    callback.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
  }

  val mediaPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions()
  ) { results ->
    val request = pendingWebPermissionRequest ?: return@rememberLauncherForActivityResult
    pendingWebPermissionRequest = null
    val allGranted = results.values.isNotEmpty() && results.values.all { it }
    if (allGranted) {
      request.grant(request.resources)
    } else {
      request.deny()
      latestOnShowMessage(context.getString(R.string.msg_permission_denied))
    }
  }

  val webView = remember {
    WebView(context).apply {
      layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
      )
      val defaultUa = settings.userAgentString.orEmpty()
      tag = defaultUa

      TelegramWebConfig.configureWebView(
        webView = this,
        defaultUserAgent = defaultUa,
        desktopMode = desktopMode,
        textZoomPercent = textZoomPercent,
        useDarkTheme = useDarkTheme,
        smoothBoost = useSmoothCss,
      )

      addJavascriptInterface(
        BlobDownloadBridge(
          context = context,
          onSaved = { fileName ->
            mainHandler.post {
              latestOnShowMessage(context.getString(R.string.msg_download_saved, fileName))
            }
          },
          onFailed = {
            mainHandler.post {
              latestOnShowMessage(context.getString(R.string.msg_download_failed))
            }
          },
        ),
        TelegramWebConfig.BLOB_BRIDGE_NAME,
      )

      addJavascriptInterface(
        CollectorJsBridge(
          mainHandler = mainHandler,
          onItemsCaptured = { activeCount, items ->
            latestOnItemsCaptured(activeCount, items)
          },
        ),
        TelegramWebConfig.SELECTION_BRIDGE_NAME,
      )

      setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
        if (url.startsWith("blob:") || url.startsWith("data:")) {
          val js = """
            (function() {
              fetch(${escapeJsString(url)})
                .then(function(r) { return r.blob(); })
                .then(function(blob) {
                  var reader = new FileReader();
                  reader.onloadend = function() {
                    window.${TelegramWebConfig.BLOB_BRIDGE_NAME}.saveBase64(
                      reader.result,
                      'telegram_' + Date.now(),
                      blob.type || ${escapeJsString(mimeType ?: "application/octet-stream")}
                    );
                  };
                  reader.readAsDataURL(blob);
                })
                .catch(function() {});
            })();
          """.trimIndent()
          evaluateJavascript(js, null)
        } else {
          BlobDownloadBridge.enqueueHttpDownload(
            context = context,
            url = url,
            userAgent = userAgent,
            contentDisposition = contentDisposition,
            mimeType = mimeType,
            onStarted = { fileName ->
              mainHandler.post {
                latestOnShowMessage(context.getString(R.string.msg_download_started, fileName))
              }
            },
            onFailed = {
              mainHandler.post {
                latestOnShowMessage(context.getString(R.string.msg_download_failed))
              }
            },
          )
        }
      }

      webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
          val uri = request?.url ?: return false
          val scheme = uri.scheme?.lowercase() ?: return false
          if (scheme == "http" || scheme == "https") {
            if (TelegramWebConfig.isTelegramHost(uri)) {
              return false
            }
            openExternalUrl(context, uri) {
              latestOnShowMessage(context.getString(R.string.msg_no_browser))
            }
            return true
          }
          openExternalUrl(context, uri) {
            latestOnShowMessage(context.getString(R.string.msg_no_browser))
          }
          return true
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
          super.onPageStarted(view, url, favicon)
          onPageStarted(url)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
          super.onPageFinished(view, url)
          CookieManager.getInstance().flush()
          view?.evaluateJavascript(TelegramWebConfig.blobHookScript(), null)
          view?.evaluateJavascript(TelegramWebConfig.smoothBoostCssScript(latestUseSmoothCss), null)
          view?.evaluateJavascript(TelegramSelectionTracker.script(), null)
          onPageFinished(url, view?.title, view?.canGoBack() == true)
        }

        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
          super.doUpdateVisitedHistory(view, url, isReload)
          onCanGoBackChanged(view?.canGoBack() == true)
        }

        override fun onReceivedError(
          view: WebView?,
          request: WebResourceRequest?,
          error: WebResourceError?,
        ) {
          super.onReceivedError(view, request, error)
          if (request?.isForMainFrame == true) {
            onPageError(error?.description?.toString())
          }
        }
      }

      webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
          super.onProgressChanged(view, newProgress)
          onProgressChanged(newProgress)
        }

        override fun onShowFileChooser(
          webView: WebView?,
          filePathCallback: ValueCallback<Array<Uri>>?,
          fileChooserParams: FileChooserParams?,
        ): Boolean {
          pendingFileCallback?.onReceiveValue(null)
          pendingFileCallback = filePathCallback
          return try {
            val allowMultiple = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
              addCategory(Intent.CATEGORY_OPENABLE)
              type = "*/*"
              val acceptTypes = fileChooserParams?.acceptTypes
                ?.filter { !it.isNullOrBlank() }
                ?.takeIf { it.isNotEmpty() }
              if (acceptTypes != null && acceptTypes.size == 1) {
                type = acceptTypes.first()
              } else if (acceptTypes != null && acceptTypes.size > 1) {
                putExtra(Intent.EXTRA_MIME_TYPES, acceptTypes.toTypedArray())
              }
              if (allowMultiple) {
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
              }
            }
            fileChooserLauncher.launch(Intent.createChooser(intent, context.getString(R.string.app_name)))
            true
          } catch (_: Exception) {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            latestOnShowMessage(context.getString(R.string.msg_file_picker_failed))
            false
          }
        }

        override fun onPermissionRequest(request: PermissionRequest?) {
          if (request == null) return
          val neededAndroidPermissions = mutableListOf<String>()
          if (request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
              != PackageManager.PERMISSION_GRANTED
            ) {
              neededAndroidPermissions.add(Manifest.permission.CAMERA)
            }
          }
          if (request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
              != PackageManager.PERMISSION_GRANTED
            ) {
              neededAndroidPermissions.add(Manifest.permission.RECORD_AUDIO)
            }
          }

          if (neededAndroidPermissions.isEmpty()) {
            request.grant(request.resources)
          } else {
            pendingWebPermissionRequest?.deny()
            pendingWebPermissionRequest = request
            mediaPermissionLauncher.launch(neededAndroidPermissions.toTypedArray())
          }
        }
      }

      loadUrl(initialUrl)
    }
  }

  DisposableEffect(controller, webView) {
    controller.webView = webView
    onDispose {
      if (controller.webView === webView) {
        controller.webView = null
      }
    }
  }

  LaunchedEffect(latestDesktopMode, latestTextZoom, latestUseDarkTheme, latestUseSmoothCss) {
    val defaultUa = (webView.tag as? String).orEmpty()
    val desktopModeChanged = lastAppliedDesktopMode != latestDesktopMode
    lastAppliedDesktopMode = latestDesktopMode
    TelegramWebConfig.configureWebView(
      webView = webView,
      defaultUserAgent = defaultUa,
      desktopMode = latestDesktopMode,
      textZoomPercent = latestTextZoom,
      useDarkTheme = latestUseDarkTheme,
      smoothBoost = latestUseSmoothCss,
    )
    webView.evaluateJavascript(TelegramWebConfig.smoothBoostCssScript(latestUseSmoothCss), null)
    if (desktopModeChanged) {
      webView.reload()
    }
  }

  LaunchedEffect(commands, webView) {
    commands.collect { command ->
      when (command) {
        TeleWebCommand.Reload -> webView.reload()
        is TeleWebCommand.LoadUrl -> webView.loadUrl(command.url)
        TeleWebCommand.ClearCache -> {
          controller.clearCacheOnly()
          latestOnShowMessage(context.getString(R.string.msg_cache_cleared))
        }
        TeleWebCommand.ResetSession -> {
          controller.resetSessionAndLoad(latestEngineUrl)
          latestOnShowMessage(context.getString(R.string.msg_session_reset))
        }
        TeleWebCommand.ClearCollectedInWeb -> {
          webView.evaluateJavascript("if(window.__twClearCollected){window.__twClearCollected();}", null)
        }
      }
    }
  }

  DisposableEffect(lifecycleOwner, webView) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> webView.onResume()
        Lifecycle.Event.ON_PAUSE -> {
          CookieManager.getInstance().flush()
          webView.onPause()
        }
        Lifecycle.Event.ON_DESTROY -> {
          pendingFileCallback?.onReceiveValue(null)
          pendingFileCallback = null
          pendingWebPermissionRequest?.deny()
          pendingWebPermissionRequest = null
          webView.stopLoading()
          webView.destroy()
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  AndroidView(
    factory = { webView },
    modifier = modifier,
  )
}

private fun openExternalUrl(
  context: Context,
  uri: Uri,
  onUnavailable: () -> Unit,
) {
  try {
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
  } catch (_: ActivityNotFoundException) {
    onUnavailable()
  } catch (_: Exception) {
    onUnavailable()
  }
}

private fun escapeJsString(value: String): String {
  val escaped = value
    .replace("\\", "\\\\")
    .replace("'", "\\'")
    .replace("\n", "\\n")
    .replace("\r", "\\r")
  return "'$escaped'"
}
