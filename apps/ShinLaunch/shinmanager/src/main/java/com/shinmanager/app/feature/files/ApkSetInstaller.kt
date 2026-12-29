package com.shinmanager.app.feature.files

import com.shinmanager.app.R

import com.shinmanager.app.feature.files.domain.ApkSetInspection
import com.shinmanager.app.feature.files.domain.ApkSetInspector

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import java.io.File
import java.io.IOException

/** Installs a cloned base + split set in one PackageInstaller session. */
internal object ApkSetInstaller {
    fun install(context: Context, directory: File): Boolean {
        val files = directory.listFiles()
            ?.filter { it.isFile && it.extension.equals("apk", ignoreCase = true) }
            ?.sortedWith(compareBy<File> { it.name != "base.apk" }.thenBy { it.name })
            .orEmpty()
        if (files.isEmpty() || files.first().name != "base.apk") return false
        val fileSizes = files.map { it.length() }
        if (fileSizes.any { it <= 0L }) return false
        val totalSize = checkedApkSetSize(fileSizes) ?: return false
        if (ApkSetInspector.inspect(files) !is ApkSetInspection.Valid) return false

        val installer = context.packageManager.packageInstaller
        var sessionId = -1
        try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setSize(totalSize)
            sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                files.zip(fileSizes).forEach { (file, expectedSize) ->
                    file.inputStream().buffered().use { input ->
                        session.openWrite(file.name, 0, expectedSize).use { output ->
                            copyApkBytesExactly(input, output, expectedSize)
                            session.fsync(output)
                        }
                    }
                }
                val callback = Intent(context, ApkInstallStatusReceiver::class.java)
                    .setAction(ApkInstallStatusReceiver.ACTION_INSTALL_STATUS)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                val pending = PendingIntent.getBroadcast(context, sessionId, callback, flags)
                session.commit(pending.intentSender)
            }
            return true
        } catch (_: IOException) {
            if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
            return false
        } catch (_: SecurityException) {
            if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
            return false
        } catch (_: RuntimeException) {
            if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
            return false
        }
    }
}

/** Receives installer status and forwards the system confirmation UI when required. */
class ApkInstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS) return
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirmation?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (confirmation != null) runCatching { context.startActivity(confirmation) }
            }
            PackageInstaller.STATUS_SUCCESS -> Toast.makeText(context, R.string.clone_install_success, Toast.LENGTH_LONG).show()
            else -> {
                val detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                Toast.makeText(
                    context,
                    context.getString(R.string.clone_install_failed, detail),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.shinmanager.app.action.APK_SET_INSTALL_STATUS"
    }
}
