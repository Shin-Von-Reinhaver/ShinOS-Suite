package com.shinmanager.app.feature.files

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import kotlin.math.sqrt

data class PdfPage(val bitmap: Bitmap, val pageCount: Int)

/** Renderer PDF bawaan Android (offline, baca saja). PDF berkata sandi atau rusak menghasilkan null. */
object PdfPageLoader {
    private const val MAX_PIXELS = 4_000_000f
    private const val TARGET_WIDTH = 1600f

    fun load(file: File, index: Int): PdfPage? = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                renderer.openPage(index).use { page ->
                    val byWidth = TARGET_WIDTH / page.width
                    val byArea = sqrt(MAX_PIXELS / (page.width.toFloat() * page.height))
                    val scale = minOf(byWidth, byArea)
                    val bitmap = Bitmap.createBitmap(
                        (page.width * scale).toInt().coerceAtLeast(1),
                        (page.height * scale).toInt().coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888,
                    )
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    PdfPage(bitmap, renderer.pageCount)
                }
            }
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }
}
