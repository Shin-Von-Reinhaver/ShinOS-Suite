package com.shinmanager.app.feature.files

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.shinmanager.app.feature.files.domain.AppDetails
import com.shinmanager.app.feature.files.domain.AppEntry
import com.shinmanager.app.feature.files.domain.AppPermission
import com.shinmanager.app.feature.files.domain.Fingerprint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Membaca daftar aplikasi terpasang lewat PackageManager (butuh QUERY_ALL_PACKAGES agar semua terlihat
 * di Android 11+; izin ini dibatasi Google Play, jadi build ini ditujukan untuk pemasangan manual).
 * Hanya membaca metadata; tidak mengubah aplikasi apa pun.
 */
@Singleton
class AppRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val pm: PackageManager get() = context.packageManager

    @Suppress("DEPRECATION")
    fun loadInstalled(): List<AppEntry> = pm.getInstalledPackages(0).mapNotNull { toEntry(it) }

    @Suppress("DEPRECATION")
    fun loadDetails(packageName: String): AppDetails? {
        val flags = PackageManager.GET_PERMISSIONS or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            })
        val info = try {
            pm.getPackageInfo(packageName, flags)
        } catch (e: PackageManager.NameNotFoundException) {
            return null
        }
        val appInfo = info.applicationInfo ?: return null
        val entry = toEntry(info) ?: return null

        val requested = info.requestedPermissions
        val permFlags = info.requestedPermissionsFlags
        val permissions = requested?.mapIndexed { i, name ->
            val granted = ((permFlags?.getOrNull(i) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
            AppPermission(name, granted)
        }.orEmpty().sortedBy { it.name }

        val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        }

        return AppDetails(
            entry = entry,
            minSdk = appInfo.minSdkVersion,
            targetSdk = appInfo.targetSdkVersion,
            sourcePaths = sourcePaths(appInfo),
            permissions = permissions,
            certSha256 = signatures.orEmpty().map { Fingerprint.sha256(it.toByteArray()) },
        )
    }

    /** APK base lebih dulu, lalu split. Kosong bila paket tidak ditemukan. */
    fun sourceFiles(packageName: String): List<File> {
        val appInfo = try {
            pm.getApplicationInfo(packageName, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            return emptyList()
        }
        return sourcePaths(appInfo).map { File(it) }
    }

    @Suppress("DEPRECATION")
    fun versionOf(packageName: String): Pair<String?, Long>? {
        val info = try {
            pm.getPackageInfo(packageName, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            return null
        }
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            info.versionCode.toLong()
        }
        return info.versionName to versionCode
    }

    // ---- internal ----

    private fun sourcePaths(appInfo: ApplicationInfo): List<String> =
        listOfNotNull(appInfo.sourceDir) + (appInfo.splitSourceDirs?.toList() ?: emptyList())

    @Suppress("DEPRECATION")
    private fun toEntry(info: PackageInfo): AppEntry? {
        val appInfo = info.applicationInfo ?: return null
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            info.versionCode.toLong()
        }
        return AppEntry(
            packageName = info.packageName,
            label = pm.getApplicationLabel(appInfo).toString(),
            versionName = info.versionName,
            versionCode = versionCode,
            isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            installTime = info.firstInstallTime,
            updateTime = info.lastUpdateTime,
            apkSize = sourcePaths(appInfo).sumOf { File(it).length() },
            enabled = appInfo.enabled,
        )
    }
}
