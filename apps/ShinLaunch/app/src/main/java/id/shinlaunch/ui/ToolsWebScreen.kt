package id.shinlaunch.ui

import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import java.io.ByteArrayInputStream

private data class ToolsWebDownload(
    val name: String,
    val mimeType: String,
    val base64: String,
)

private class ToolsWebDownloadBridge(
    private val onDownload: (String, String, String) -> Unit,
) {
    @JavascriptInterface
    fun saveFile(name: String, mimeType: String, base64: String) {
        onDownload(name, mimeType, base64)
    }
}

/**
 * Bundled ToolsWeb suite. All HTML is packaged in the APK and served from the
 * appassets HTTPS origin; network requests are blocked by default.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsWebScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var pendingChooser by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingDownload by remember { mutableStateOf<ToolsWebDownload?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingChooser?.onReceiveValue(uri?.let { arrayOf(it) } ?: emptyArray())
        pendingChooser = null
    }
    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val payload = pendingDownload
        pendingDownload = null
        if (uri != null && payload != null) {
            runCatching {
                val bytes = Base64.decode(payload.base64, Base64.DEFAULT)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: error("Tidak dapat membuka file tujuan.")
            }.onSuccess {
                Toast.makeText(context, "File berhasil disimpan.", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Gagal menyimpan file: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val currentWebView = rememberUpdatedState(webView)

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    BackHandler {
        val current = webView
        if (current?.canGoBack() == true) current.goBack() else onClose()
    }

    DisposableEffect(Unit) {
        onDispose {
            currentWebView.value?.apply {
                stopLoading()
                removeJavascriptInterface("ShinToolsBridge")
                destroy()
            }
            webView = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ToolsWeb • offline") },
                navigationIcon = {
                    IconButton(onClick = {
                        val current = webView
                        if (current?.canGoBack() == true) current.goBack() else onClose()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
            )
        },
    ) { padding ->
        AndroidView(
            modifier = Modifier.fillMaxSize().padding(padding),
            factory = {
                WebView(context).apply {
                    webView = this
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = true
                    settings.allowFileAccessFromFileURLs = false
                    settings.allowUniversalAccessFromFileURLs = false
                    settings.blockNetworkLoads = true
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.setSupportMultipleWindows(false)
                    settings.mediaPlaybackRequiresUserGesture = true
                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.safeBrowsingEnabled = true

                    addJavascriptInterface(
                        ToolsWebDownloadBridge { name, mime, base64 ->
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                // Keep a conservative cap because the JS bridge receives a base64 copy in memory.
                                if (base64.length > 45 * 1024 * 1024) {
                                    Toast.makeText(context, "File terlalu besar untuk disimpan melalui WebView (maks. sekitar 32 MiB).", Toast.LENGTH_LONG).show()
                                } else {
                                    val safeName = name.substringAfterLast('/').substringAfterLast('\\')
                                        .filter { it.isLetterOrDigit() || it in "._- " }
                                        .take(120)
                                        .ifBlank { "tools-export.bin" }
                                    pendingDownload = ToolsWebDownload(safeName, mime, base64)
                                    createDocument.launch(safeName)
                                }
                            }
                        },
                        "ShinToolsBridge",
                    )

                    webViewClient = object : WebViewClientCompat() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest,
                        ): android.webkit.WebResourceResponse? {
                            val local = assetLoader.shouldInterceptRequest(request.url)
                            if (local != null) return local
                            return android.webkit.WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                ByteArrayInputStream(ByteArray(0)),
                            )
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest,
                        ): Boolean {
                            val uri = request.url
                            if (uri.scheme == "https" &&
                                uri.host == "appassets.androidplatform.net" &&
                                uri.path.orEmpty().startsWith("/assets/toolsweb/")
                            ) return false

                            if (uri.scheme == "https" || uri.scheme == "http") {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                            }
                            return true
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            view?.evaluateJavascript(
                                """
                                (function() {
                                  if (window.__shinToolsDownloadHook) return;
                                  window.__shinToolsDownloadHook = true;
                                  document.addEventListener('click', function(event) {
                                    var anchor = event.target && event.target.closest ? event.target.closest('a[download]') : null;
                                    if (!anchor || !anchor.href || !anchor.href.startsWith('blob:')) return;
                                    event.preventDefault();
                                    event.stopImmediatePropagation();
                                    fetch(anchor.href).then(function(response) { return response.blob(); }).then(function(blob) {
                                      if (blob.size > 33554432) {
                                        alert('File terlalu besar untuk disimpan melalui aplikasi ini (maks. 32 MiB).');
                                        return;
                                      }
                                      var reader = new FileReader();
                                      reader.onload = function() {
                                        var data = String(reader.result).split(',')[1] || '';
                                        window.ShinToolsBridge.saveFile(anchor.download || 'tools-export.bin', blob.type || 'application/octet-stream', data);
                                      };
                                      reader.readAsDataURL(blob);
                                    }).catch(function() { alert('Gagal menyiapkan file untuk disimpan.'); });
                                  }, true);
                                })();
                                """.trimIndent(),
                                null,
                            )
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onShowFileChooser(
                            view: WebView?,
                            filePathCallback: ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?,
                        ): Boolean {
                            pendingChooser?.onReceiveValue(null)
                            pendingChooser = filePathCallback
                            filePicker.launch(arrayOf("*/*"))
                            return true
                        }

                        override fun onPermissionRequest(request: android.webkit.PermissionRequest?) {
                            // Camera/microphone capture is intentionally disabled in this first offline bundle.
                            // The QR tool still supports scanning from an image or pasted content.
                            request?.deny()
                        }
                    }

                    loadUrl("https://appassets.androidplatform.net/assets/toolsweb/index.html")
                }
            },
            update = {},
        )
    }
}
