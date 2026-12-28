package com.example.webview

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import java.io.File
import java.io.FileOutputStream

class BlobDownloadBridge(
  private val context: Context,
  private val onSaved: (fileName: String) -> Unit,
  private val onFailed: () -> Unit,
) {
  @JavascriptInterface
  fun saveBase64(dataUrl: String?, suggestedName: String?, mimeType: String?) {
    if (dataUrl.isNullOrBlank()) {
      onFailed()
      return
    }
    try {
      val commaIndex = dataUrl.indexOf(',')
      val rawBase64 = if (commaIndex >= 0) dataUrl.substring(commaIndex + 1) else dataUrl
      val bytes = Base64.decode(rawBase64, Base64.DEFAULT)
      val safeMime = mimeType?.takeIf { it.isNotBlank() } ?: extractMime(dataUrl) ?: "application/octet-stream"
      val safeName = ensureExtension(sanitizeFileName(suggestedName), safeMime)

      val saved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        saveWithMediaStore(bytes, safeName, safeMime)
      } else {
        saveLegacyDownloads(bytes, safeName)
      }

      if (saved) {
        onSaved(safeName)
      } else {
        onFailed()
      }
    } catch (_: Exception) {
      onFailed()
    }
  }

  private fun saveWithMediaStore(bytes: ByteArray, fileName: String, mimeType: String): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    val resolver = context.contentResolver
    val values = ContentValues().apply {
      put(MediaStore.Downloads.DISPLAY_NAME, fileName)
      put(MediaStore.Downloads.MIME_TYPE, mimeType)
      put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/TeleWeb")
      put(MediaStore.Downloads.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
    return try {
      resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return false
      values.clear()
      values.put(MediaStore.Downloads.IS_PENDING, 0)
      resolver.update(uri, values, null, null)
      true
    } catch (_: Exception) {
      resolver.delete(uri, null, null)
      false
    }
  }

  @Suppress("DEPRECATION")
  private fun saveLegacyDownloads(bytes: ByteArray, fileName: String): Boolean {
    val dir = File(
      Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
      "TeleWeb",
    )
    if (!dir.exists() && !dir.mkdirs()) return false
    val target = File(dir, fileName)
    return FileOutputStream(target).use { out ->
      out.write(bytes)
      true
    }
  }

  private fun extractMime(dataUrl: String): String? {
    val semicolon = dataUrl.indexOf(';')
    return if (dataUrl.startsWith("data:") && semicolon > 5) {
      dataUrl.substring(5, semicolon)
    } else {
      null
    }
  }

  companion object {
    fun sanitizeFileName(raw: String?): String {
      val fallback = "telegram_${System.currentTimeMillis()}"
      val cleaned = raw
        ?.substringAfterLast('/')
        ?.replace(Regex("[^a-zA-Z0-9._\\-() ]"), "_")
        ?.trim()
        .orEmpty()
      return cleaned.ifBlank { fallback }.take(120)
    }

    fun ensureExtension(name: String, mimeType: String): String {
      if (name.contains('.') && name.substringAfterLast('.').length in 1..6) {
        return name
      }
      val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
      return if (!ext.isNullOrBlank()) "$name.$ext" else name
    }

    fun enqueueHttpDownload(
      context: Context,
      url: String,
      userAgent: String,
      contentDisposition: String?,
      mimeType: String?,
      onStarted: (fileName: String) -> Unit,
      onFailed: () -> Unit,
    ) {
      try {
        val uri = Uri.parse(url)
        if (uri.scheme != "https" && uri.scheme != "http") {
          onFailed()
          return
        }
        val fileName = sanitizeFileName(URLUtil.guessFileName(url, contentDisposition, mimeType))
        val request = DownloadManager.Request(uri).apply {
          setTitle(fileName)
          setMimeType(mimeType)
          addRequestHeader("User-Agent", userAgent)
          CookieManager.getInstance().getCookie(url)?.let { cookie ->
            addRequestHeader("Cookie", cookie)
          }
          setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
          setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "TeleWeb/$fileName")
        }
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        manager.enqueue(request)
        onStarted(fileName)
      } catch (_: Exception) {
        onFailed()
      }
    }
  }
}
