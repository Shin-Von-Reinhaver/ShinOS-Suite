package com.shinmanager.app.feature.converter

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfDocument
import androidx.exifinterface.media.ExifInterface
import com.shinmanager.app.feature.files.domain.FileOperations
import com.shinmanager.app.feature.files.domain.ImageConvert
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files

enum class OutputFormat(val extension: String, val label: String) {
    JPEG("jpg", "JPEG"),
    PNG("png", "PNG"),
    WEBP("webp", "WebP"),
    PDF("pdf", "PDF"),
}

/** Konversi lokal. File sumber tidak diubah; hasil ditulis ke file sementara lalu diganti nama tanpa menimpa. */
object ImageConverter {
    /** Satu file hasil per gambar. Mengembalikan jumlah yang berhasil. */
    fun convert(sources: List<File>, format: OutputFormat): Int = sources.count { source ->
        val dir = source.parentFile ?: return@count false
        write(dir, ImageConvert.outputName(source.name, format.extension)) { out ->
            val bitmap = decode(source)
            try {
                val prepared = if (format == OutputFormat.JPEG) onWhite(bitmap) else bitmap
                @Suppress("DEPRECATION")
                val codec = when (format) {
                    OutputFormat.PNG -> Bitmap.CompressFormat.PNG
                    OutputFormat.WEBP -> Bitmap.CompressFormat.WEBP
                    else -> Bitmap.CompressFormat.JPEG
                }
                if (!prepared.compress(codec, 92, out)) throw IOException("compress")
                if (prepared !== bitmap) prepared.recycle()
            } finally {
                bitmap.recycle()
            }
        }
    }

    /** Semua gambar menjadi satu PDF, satu halaman per gambar. */
    fun toPdf(sources: List<File>): Boolean {
        val first = sources.firstOrNull() ?: return false
        val dir = first.parentFile ?: return false
        return write(dir, ImageConvert.outputName(first.name, "pdf")) { out ->
            val document = PdfDocument()
            try {
                sources.forEachIndexed { i, source ->
                    val bitmap = decode(source, ImageConvert.MAX_PDF_SIDE)
                    val page = document.startPage(PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, i + 1).create())
                    page.canvas.drawBitmap(bitmap, 0f, 0f, null)
                    document.finishPage(page)
                }
                document.writeTo(out)
            } finally {
                document.close()
            }
        }
    }

    private fun write(dir: File, name: String, body: (OutputStream) -> Unit): Boolean {
        var tmp: File? = null
        return try {
            val part = File.createTempFile(".convert-", ".part", dir).also { tmp = it }
            part.outputStream().use(body)
            val target = FileOperations.uniqueTarget(dir, name, false) ?: return false
            Files.move(part.toPath(), target.toPath())
            true
        } catch (e: IOException) {
            false
        } catch (e: SecurityException) {
            false
        } catch (e: OutOfMemoryError) {
            false
        } finally {
            tmp?.delete()
        }
    }

    private fun decode(file: File, maxSide: Int = ImageConvert.MAX_SIDE): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = ImageConvert.sampleSize(bounds.outWidth, bounds.outHeight, maxSide)
        }
        val bitmap = BitmapFactory.decodeFile(file.path, options) ?: throw IOException("decode")
        val exif = ExifInterface(file)
        val matrix = Matrix().apply {
            if (exif.isFlipped) postScale(-1f, 1f)
            postRotate(exif.rotationDegrees.toFloat())
        }
        if (matrix.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            .also { if (it !== bitmap) bitmap.recycle() }
    }

    /** JPEG tidak punya transparansi. */
    private fun onWhite(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        Canvas(result).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, 0f, 0f, null)
        }
        return result
    }
}
