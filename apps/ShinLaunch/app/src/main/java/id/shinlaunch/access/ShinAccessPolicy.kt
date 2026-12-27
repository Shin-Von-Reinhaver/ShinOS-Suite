package id.shinlaunch.access

/** Shizuku authorization states shared by the UI and access boundary. */
enum class ShizukuStatus(val label: String) {
    DISCONNECTED("Server Shizuku/Sui belum terhubung."),
    SERVER_OUTDATED("Server Shizuku terlalu lama; perbarui server."),
    PERMISSION_REQUIRED("Server terhubung, tetapi izin ShinOS belum diberikan."),
    AUTHORIZED("Server terhubung dan izin ShinOS tersedia.")
}

/** Pure policy: a stale permission flag can never override a dead/unsupported server. */
object ShinAccessPolicy {
    fun statusFor(
        binderAlive: Boolean,
        serverSupported: Boolean,
        permissionGranted: Boolean
    ): ShizukuStatus = when {
        !binderAlive -> ShizukuStatus.DISCONNECTED
        !serverSupported -> ShizukuStatus.SERVER_OUTDATED
        permissionGranted -> ShizukuStatus.AUTHORIZED
        else -> ShizukuStatus.PERMISSION_REQUIRED
    }
}
