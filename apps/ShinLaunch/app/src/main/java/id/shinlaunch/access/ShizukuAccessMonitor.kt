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
    enum class Status(val label: String) {
        DISCONNECTED("Server Shizuku/Sui belum terhubung."),
        SERVER_OUTDATED("Server Shizuku terlalu lama; perbarui server."),
        PERMISSION_REQUIRED("Server terhubung, tetapi izin ShinOS belum diberikan."),
        AUTHORIZED("Server terhubung dan izin ShinOS tersedia.")
    }

    data class Snapshot(
        val status: Status,
        val detail: String = ""
    )

    private val mutableState = MutableStateFlow(readSnapshot())
    val state: StateFlow<Snapshot> = mutableState.asStateFlow()

    private var started = false
    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refresh("Koneksi Shizuku tersedia.")
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        mutableState.value = Snapshot(Status.DISCONNECTED, "Koneksi Shizuku terputus.")
    }
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == PERMISSION_REQUEST_CODE) {
            mutableState.value = if (grantResult == PackageManager.PERMISSION_GRANTED) {
                Snapshot(Status.AUTHORIZED, "Izin Shizuku diberikan.")
            } else {
                Snapshot(Status.PERMISSION_REQUIRED, "Permintaan izin ditolak.")
            }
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
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) {
            mutableState.value = Snapshot(Status.DISCONNECTED, detail)
            return
        }

        val outdated = runCatching { Shizuku.isPreV11() }.getOrDefault(true)
        if (outdated) {
            mutableState.value = Snapshot(Status.SERVER_OUTDATED, detail)
            return
        }

        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        mutableState.value = Snapshot(
            if (granted) Status.AUTHORIZED else Status.PERMISSION_REQUIRED,
            detail
        )
    }

    fun requestPermission(): Boolean {
        if (mutableState.value.status != Status.PERMISSION_REQUIRED) return false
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

    private fun readSnapshot(): Snapshot {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) return Snapshot(Status.DISCONNECTED)
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(true)) {
            return Snapshot(Status.SERVER_OUTDATED)
        }
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return Snapshot(if (granted) Status.AUTHORIZED else Status.PERMISSION_REQUIRED)
    }

    companion object {
        private const val PERMISSION_REQUEST_CODE = 7314

        /** Pure state mapping, kept visible for unit tests and future access providers. */
        fun statusFor(binderAlive: Boolean, serverSupported: Boolean, permissionGranted: Boolean): Status =
            when {
                !binderAlive -> Status.DISCONNECTED
                !serverSupported -> Status.SERVER_OUTDATED
                permissionGranted -> Status.AUTHORIZED
                else -> Status.PERMISSION_REQUIRED
            }
    }
}
