package id.shinlaunch.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

internal class ToolsWebOcrBridge(
    private val token: String,
    private val webView: WebView,
) : AutoCloseable {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val closed = AtomicBoolean(false)
    private val processing = AtomicBoolean(false)

    @JavascriptInterface
    fun recognize(requestToken: String, requestId: String, dataUrl: String) {
        if (closed.get() || requestToken != token) return
        if (!ToolsWebOcrPayloadValidator.isValidRequestId(requestId)) return
        if (!processing.compareAndSet(false, true)) {
            respond(requestId, text = "", error = "OCR sedang memproses gambar lain.")
            return
        }

        val bytes = ToolsWebOcrPayloadValidator.parse(
            requestToken = requestToken,
            expectedToken = token,
            requestId = requestId,
            dataUrl = dataUrl,
        )
        if (bytes == null) {
            processing.set(false)
            respond(requestId, text = "", error = "Data gambar tidak valid atau terlalu besar.")
            return
        }

        val bitmap = runCatching { decodeBoundedBitmap(bytes) }.getOrNull()
        if (bitmap == null) {
            processing.set(false)
            respond(requestId, text = "", error = "Format gambar tidak didukung atau resolusinya terlalu besar.")
            return
        }

        runCatching {
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { result ->
                    respond(requestId, text = result.text, error = null)
                }
                .addOnFailureListener { failure ->
                    respond(requestId, text = "", error = failure.localizedMessage ?: "OCR gagal membaca gambar.")
                }
                .addOnCompleteListener {
                    bitmap.recycle()
                    processing.set(false)
                }
        }.onFailure { failure ->
            bitmap.recycle()
            processing.set(false)
            respond(requestId, text = "", error = failure.localizedMessage ?: "OCR tidak dapat dimulai.")
        }
    }

    private fun decodeBoundedBitmap(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null

        val sourcePixels = width.toLong() * height.toLong()
        if (sourcePixels > MAX_SOURCE_PIXELS || maxOf(width, height) > MAX_SOURCE_DIMENSION) return null

        var sampleSize = 1
        while (sourcePixels / (sampleSize.toLong() * sampleSize) > MAX_DECODED_PIXELS) {
            sampleSize *= 2
        }
        return BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        )
    }

    private fun respond(requestId: String, text: String, error: String?) {
        if (closed.get()) return
        val safeId = JSONObject.quote(requestId)
        val safeText = JSONObject.quote(text)
        val safeError = error?.let { JSONObject.quote(it) } ?: "null"
        webView.post {
            if (!closed.get()) {
                webView.evaluateJavascript(
                    "window.__shinOcrResolve && window.__shinOcrResolve($safeId, $safeText, $safeError);",
                    null,
                )
            }
        }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) recognizer.close()
    }

    private companion object {
        const val MAX_SOURCE_PIXELS = 50_000_000L
        const val MAX_DECODED_PIXELS = 12_000_000L
        const val MAX_SOURCE_DIMENSION = 16_000
    }
}
