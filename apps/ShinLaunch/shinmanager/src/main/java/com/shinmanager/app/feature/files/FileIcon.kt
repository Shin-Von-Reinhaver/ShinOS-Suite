package com.shinmanager.app.feature.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import com.shinmanager.app.feature.files.domain.FileEntry
import com.shinmanager.app.feature.files.domain.IconCategory
import com.shinmanager.app.feature.files.domain.ImageSampling
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Kotak ikon berwarna per jenis file; untuk gambar menampilkan thumbnail yang dimuat malas. */
@Composable
internal fun FileIcon(entry: FileEntry) {
    val category = IconCategory.of(entry.name, entry.isDirectory)
    val key = "${entry.path}:${entry.size}:${entry.lastModified}"
    val thumbnail by produceState<Bitmap?>(initialValue = Thumbnails.cached(key), key) {
        value = Thumbnails.cached(key)
        if (value == null && category == IconCategory.IMAGE) {
            value = withContext(Dispatchers.IO) { Thumbnails.load(key, entry.file) }
        }
    }
    val (icon, color) = when (category) {
        IconCategory.FOLDER -> Icons.Filled.Folder to Color(0xFFF2A93B)
        IconCategory.IMAGE -> Icons.Filled.Image to Color(0xFF26A69A)
        IconCategory.VIDEO -> Icons.Filled.Movie to Color(0xFFEF5350)
        IconCategory.AUDIO -> Icons.Filled.MusicNote to Color(0xFFAB47BC)
        IconCategory.ARCHIVE -> Icons.Filled.Archive to Color(0xFF8D6E63)
        IconCategory.APK -> Icons.Filled.Android to Color(0xFF66BB6A)
        IconCategory.PDF -> Icons.Filled.PictureAsPdf to Color(0xFFE53935)
        IconCategory.DOCUMENT -> Icons.Filled.Description to Color(0xFF42A5F5)
        IconCategory.CODE -> Icons.Filled.Code to Color(0xFF7E57C2)
        IconCategory.OTHER -> Icons.Filled.InsertDriveFile to Color(0xFF90A4AE)
    }
    Box(
        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = thumbnail
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(26.dp))
        }
    }
}

private object Thumbnails {
    private const val MAX_PIXELS = 160 * 160

    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun cached(key: String): Bitmap? = cache.get(key)

    /** Gagal membaca atau memori kurang berarti kembali ke ikon biasa. */
    fun load(key: String, file: File): Bitmap? = try {
        val path = file.absolutePath
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = ImageSampling.sampleSize(bounds.outWidth, bounds.outHeight, MAX_PIXELS)
        }
        BitmapFactory.decodeFile(path, options)?.let { rotate(it, path) }?.also { cache.put(key, it) }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    private fun rotate(bitmap: Bitmap, path: String): Bitmap {
        val degrees = try {
            ExifInterface(path).rotationDegrees
        } catch (e: Exception) {
            0
        }
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
