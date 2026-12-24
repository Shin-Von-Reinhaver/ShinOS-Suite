package com.shinmanager.app.feature.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.shinmanager.app.feature.files.domain.ImageSampling
import java.io.File
import java.io.IOException

/** Ringkasan metadata. Koordinat lokasi sengaja tidak dibaca; hanya penanda bahwa data lokasi ada. */
data class ImageMeta(
    val width: Int,
    val height: Int,
    val camera: String?,
    val date: String?,
    val exposure: String?,
    val aperture: String?,
    val hasLocation: Boolean,
)

data class LoadedImage(val bitmap: Bitmap, val meta: ImageMeta)

object ImageLoader {
    private const val MAX_PIXELS = 4_000_000

    /** Mendekode dengan inSampleSize agar tidak kehabisan memori, lalu menerapkan orientasi EXIF. */
    fun load(file: File): LoadedImage? {
        val path = file.absolutePath
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sample = ImageSampling.sampleSize(bounds.outWidth, bounds.outHeight, MAX_PIXELS)
        val decoded = try {
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (e: OutOfMemoryError) {
            null
        } ?: return null

        var orientation = ExifInterface.ORIENTATION_NORMAL
        var camera: String? = null
        var date: String? = null
        var exposure: String? = null
        var aperture: String? = null
        var hasLocation = false
        try {
            val exif = ExifInterface(path)
            orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            camera = listOfNotNull(
                exif.getAttribute(ExifInterface.TAG_MAKE),
                exif.getAttribute(ExifInterface.TAG_MODEL),
            ).joinToString(" ").trim().ifEmpty { null }
            date = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
            exposure = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)
            aperture = exif.getAttribute(ExifInterface.TAG_F_NUMBER)
            hasLocation = exif.latLong != null
        } catch (e: IOException) {
            // Format tanpa EXIF atau tidak terbaca: gambar tetap ditampilkan tanpa metadata.
        }

        return LoadedImage(
            bitmap = applyOrientation(decoded, orientation),
            meta = ImageMeta(bounds.outWidth, bounds.outHeight, camera, date, exposure, aperture, hasLocation),
        )
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(-90f)
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (e: OutOfMemoryError) {
            bitmap
        }
    }
}
