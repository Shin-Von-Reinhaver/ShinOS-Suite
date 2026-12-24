package com.shinmanager.app.feature.files

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Status akses penyimpanan bersama.
 * - Android 11+ (API 30): All files access (MANAGE_EXTERNAL_STORAGE), diaktifkan pengguna lewat Settings.
 * - Android 8-10 (API 26-29): izin runtime READ/WRITE_EXTERNAL_STORAGE.
 * Android/data, Android/obb, dan folder privat aplikasi lain tetap dibatasi OS walau izin ini aktif.
 */
@Singleton
class StorageAccess @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun hasAllFilesAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            granted(Manifest.permission.READ_EXTERNAL_STORAGE) &&
                granted(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }

    @Suppress("DEPRECATION")
    fun rootDirectory(): File = Environment.getExternalStorageDirectory()

    /**
     * Sampah internal disimpan di folder khusus aplikasi pada volume yang sama dengan penyimpanan bersama
     * (rename cepat). Ikut terhapus bila aplikasi dicopot. Cadangan: penyimpanan internal aplikasi.
     */
    fun trashDirectory(): File =
        (context.getExternalFilesDir("trash") ?: File(context.filesDir, "trash")).also { it.mkdirs() }

    /** Folder privat untuk kunci penanda tangan klon APK (tidak keluar dari perangkat). */
    fun cloneKeyDirectory(): File = File(context.filesDir, "clone-keys")

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
