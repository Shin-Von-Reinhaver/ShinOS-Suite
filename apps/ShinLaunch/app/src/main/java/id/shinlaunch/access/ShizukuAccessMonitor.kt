package id.shinlaunch.access

import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

/**
 * The only ShinOS boundary that talks to Shizuku.
 *
 * This monitor deliberately exposes connection/authorization state only. It does not
 * provide arbitrary shell execution or privileged file/system operations.
 */
class ShizukuAccessMonitor : AutoCloseable {
    data class Snapshot(
        val status: ShizukuStatus,
        val detail: String = ""
    )

    private val mutableState = MutableStateFlow(readSnapshot())
    val state: StateFlow<Snapshot> = mutableState.asStateFlow()

    private var started = false
    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refresh("Koneksi Shizuku tersedia.")
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        mutableState.value = Snapshot(
            ShinAccessPolicy.statusFor(binderAlive = false, serverSupported = false, permissionGranted = false),
            "Koneksi Shizuku terputus."
        )
    }
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == PERMISSION_REQUEST_CODE) {
            val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
            val supported = alive && !runCatching { Shizuku.isPreV11() }.getOrDefault(true)
            val granted = grantResult == PackageManager.PERMISSION_GRANTED
            val status = ShinAccessPolicy.statusFor(alive, supported, granted)
            val detail = when (status) {
                ShizukuStatus.AUTHORIZED -> "Izin Shizuku diberikan."
                ShizukuStatus.PERMISSION_REQUIRED -> "Permintaan izin ditolak."
                ShizukuStatus.DISCONNECTED -> "Server terputus saat permintaan izin diproses."
                ShizukuStatus.SERVER_OUTDATED -> "Server terlalu lama untuk memberikan izin."
            }
            mutableState.value = Snapshot(status, detail)
        }
    }

    fun start() {
        if (started) return
        started = true
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        refresh()
    }

    fun refresh() {
        refresh("")
    }

    private fun refresh(detail: String) {
        mutableState.value = readSnapshot(detail)
    }

    fun requestPermission(): Boolean {
        if (mutableState.value.status != ShizukuStatus.PERMISSION_REQUIRED) return false
        return runCatching {
            Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
            true
        }.getOrDefault(false).also { started ->
            if (!started) {
                mutableState.value = mutableState.value.copy(detail = "Permintaan izin gagal dimulai. Periksa koneksi Shizuku.")
            }
        }
    }

    override fun close() {
        if (!started) return
        started = false
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionListener)
    }

    private fun readSnapshot(detail: String = ""): Snapshot {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val supported = alive && !runCatching { Shizuku.isPreV11() }.getOrDefault(true)
        val granted = supported && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return Snapshot(ShinAccessPolicy.statusFor(alive, supported, granted), detail)
    }

    companion object {
        private const val PERMISSION_REQUEST_CODE = 7314
    }
}
