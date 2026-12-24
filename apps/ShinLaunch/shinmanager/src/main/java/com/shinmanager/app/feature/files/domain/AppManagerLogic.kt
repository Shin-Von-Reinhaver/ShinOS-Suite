package com.shinmanager.app.feature.files.domain

import java.io.File
import java.security.MessageDigest

data class AppEntry(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    val isSystem: Boolean,
    val installTime: Long,
    val updateTime: Long,
    val apkSize: Long,
    val enabled: Boolean,
)

data class AppPermission(val name: String, val granted: Boolean)

data class AppDetails(
    val entry: AppEntry,
    val minSdk: Int,
    val targetSdk: Int,
    val sourcePaths: List<String>,
    val permissions: List<AppPermission>,
    val certSha256: List<String>,
)

enum class AppFilter { USER, SYSTEM, ALL }
enum class AppSort { NAME, SIZE, INSTALLED, UPDATED }

object AppList {
    /** Menyaring (jenis + teks pada nama/paket) lalu mengurutkan. Nama selalu jadi pemutus seri. */
    fun apply(
        apps: List<AppEntry>,
        query: String,
        filter: AppFilter,
        sort: AppSort,
        ascending: Boolean,
    ): List<AppEntry> {
        val q = query.trim()
        val filtered = apps.filter { app ->
            val kindOk = when (filter) {
                AppFilter.USER -> !app.isSystem
                AppFilter.SYSTEM -> app.isSystem
                AppFilter.ALL -> true
            }
            kindOk && (q.isEmpty() || app.label.contains(q, ignoreCase = true) || app.packageName.contains(q, ignoreCase = true))
        }
        val byName: Comparator<AppEntry> = compareBy(String.CASE_INSENSITIVE_ORDER) { it.label }
        val base: Comparator<AppEntry> = when (sort) {
            AppSort.NAME -> byName
            AppSort.SIZE -> compareBy<AppEntry> { it.apkSize }.then(byName)
            AppSort.INSTALLED -> compareBy<AppEntry> { it.installTime }.then(byName)
            AppSort.UPDATED -> compareBy<AppEntry> { it.updateTime }.then(byName)
        }
        return filtered.sortedWith(if (ascending) base else base.reversed())
    }
}

/** Nama berkas ekspor APK: aman untuk filesystem dan unik untuk APK base + split. */
object ApkNaming {
    fun sanitize(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_").take(60).ifBlank { "app" }

    /** [sources] urutan pertama = APK base; sisanya split. */
    fun targetNames(packageName: String, versionName: String?, versionCode: Long, sources: List<File>): List<String> {
        val base = "${sanitize(packageName)}-${sanitize(versionName ?: versionCode.toString())}"
        val used = HashSet<String>()
        return sources.mapIndexed { index, file ->
            if (index == 0) {
                used += "$base.apk"
                "$base.apk"
            } else {
                var candidate = "$base-${sanitize(file.nameWithoutExtension)}.apk"
                var n = 2
                while (!used.add(candidate)) candidate = "$base-${sanitize(file.nameWithoutExtension)}-${n++}.apk"
                candidate
            }
        }
    }
}

object ApkExport {
    /** Menyalin APK ke [destDir] (tidak menimpa). Sumber hanya dibaca. */
    fun export(sources: List<File>, destDir: File, names: List<String>): OpReport {
        var ok = 0
        val failures = mutableListOf<OpFailure>()
        sources.forEachIndexed { i, src ->
            when (val r = FileOperations.copyAs(src, destDir, names[i])) {
                is OpResult.Ok -> ok++
                is OpResult.Failed -> failures += OpFailure(src.path, r.reason)
            }
        }
        return OpReport(ok, 0, failures)
    }
}

object Fingerprint {
    /** SHA-256 dalam format "AA:BB:CC:..." seperti yang ditampilkan keytool/apksigner. */
    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString(":") { "%02X".format(it.toInt() and 0xff) }
}
