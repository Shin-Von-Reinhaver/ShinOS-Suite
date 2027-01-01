package com.shinmanager.app.feature.system

import android.os.Build
import android.os.Environment
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shinmanager.app.R
import com.shinmanager.app.core.datastore.SettingsRepository
import com.shinmanager.app.feature.files.StorageAccess
import com.shinmanager.app.feature.files.domain.ActivityEntry
import com.shinmanager.app.feature.files.domain.BackupDecode
import com.shinmanager.app.feature.files.domain.BackupProblem
import com.shinmanager.app.feature.files.domain.CloneKeyStore
import com.shinmanager.app.feature.files.domain.FolderStatsCalculator
import com.shinmanager.app.feature.files.domain.SettingsBackupCodec
import com.shinmanager.app.feature.files.domain.SettingsSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.io.Reader
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ============================================================ riwayat

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val log: ActivityLogRepository,
) : ViewModel() {
    private val _entries = MutableStateFlow<List<ActivityEntry>>(emptyList())
    val entries: StateFlow<List<ActivityEntry>> = _entries.asStateFlow()

    fun refresh() {
        viewModelScope.launch { _entries.value = withContext(Dispatchers.IO) { log.load().asReversed() } }
    }

    fun clear() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { log.clear() }
            _entries.value = emptyList()
        }
    }
}

// ============================================================ cadangan

data class BackupUiState(
    @StringRes val message: Int? = null,
    val messageArgs: List<Any> = emptyList(),
    val pending: SettingsSnapshot? = null,
    val busy: Boolean = false,
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backup: BackupRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    fun export(uri: Uri) {
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val text = backup.createBackupText()
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
                } catch (e: IOException) {
                    false
                } catch (e: SecurityException) {
                    false
                }
            }
            _state.update {
                it.copy(busy = false, message = if (ok) R.string.backup_exported else R.string.backup_export_failed)
            }
        }
    }

    fun prepareRestore(uri: Uri) {
        _state.update { it.copy(busy = true, message = null, pending = null) }
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { readLimited(it) }
                } catch (e: IOException) {
                    null
                } catch (e: SecurityException) {
                    null
                }
            }
            if (text == null) {
                _state.update { it.copy(busy = false, message = R.string.backup_read_failed) }
                return@launch
            }
            when (val decoded = SettingsBackupCodec.decode(text)) {
                is BackupDecode.Ok -> _state.update { it.copy(busy = false, pending = decoded.snapshot) }
                is BackupDecode.Invalid -> _state.update { it.copy(busy = false, message = problemRes(decoded.problem)) }
            }
        }
    }

    fun confirmRestore() {
        val snapshot = _state.value.pending ?: return
        _state.update { it.copy(busy = true, pending = null) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { backup.restore(snapshot) }
            _state.update {
                it.copy(busy = false, message = R.string.backup_restored, messageArgs = listOf(snapshot.bookmarks.size))
            }
        }
    }

    fun cancelRestore() {
        _state.update { it.copy(pending = null) }
    }

    /** Membaca paling banyak batas cadangan + 1 karakter, supaya file raksasa tidak menghabiskan memori. */
    private fun readLimited(reader: Reader): String {
        val buffer = CharArray(SettingsBackupCodec.MAX_CHARS + 1)
        var total = 0
        while (total < buffer.size) {
            val n = reader.read(buffer, total, buffer.size - total)
            if (n < 0) break
            total += n
        }
        return String(buffer, 0, total)
    }

    @StringRes
    private fun problemRes(problem: BackupProblem): Int = when (problem) {
        BackupProblem.NOT_A_BACKUP -> R.string.backup_p_not
        BackupProblem.UNSUPPORTED_VERSION -> R.string.backup_p_version
        BackupProblem.CORRUPT -> R.string.backup_p_corrupt
        BackupProblem.TOO_LARGE -> R.string.backup_p_large
    }
}

// ============================================================ privasi

data class PermissionRow(val name: String, val granted: Boolean)

data class PrivacyUiState(
    val permissions: List<PermissionRow> = emptyList(),
    val hasInternet: Boolean = false,
    val trashBytes: Long = 0,
    val cloneKeyExists: Boolean = false,
    val historyCount: Int = 0,
    val historyNames: Boolean = false,
    val loaded: Boolean = false,
)

@HiltViewModel
class PrivacyViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val storage: StorageAccess,
    private val log: ActivityLogRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(PrivacyUiState())
    val state: StateFlow<PrivacyUiState> = _state.asStateFlow()

    /** Semua nilai dibaca langsung dari sistem/penyimpanan, bukan teks statis. */
    @Suppress("DEPRECATION")
    fun refresh() {
        viewModelScope.launch {
            val newState = withContext(Dispatchers.IO) {
                val info = try {
                    context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
                } catch (e: PackageManager.NameNotFoundException) {
                    null
                }
                val names = info?.requestedPermissions?.toList().orEmpty()
                val flags = info?.requestedPermissionsFlags
                val rows = names.mapIndexed { i, name ->
                    // Izin khusus (app-op) tidak tercermin di flag paket; tanyakan ke API-nya.
                    val granted = when {
                        name == "android.permission.MANAGE_EXTERNAL_STORAGE" &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Environment.isExternalStorageManager()
                        name == "android.permission.REQUEST_INSTALL_PACKAGES" ->
                            context.packageManager.canRequestPackageInstalls()
                        else -> ((flags?.getOrNull(i) ?: 0) and
                            android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                    }
                    PermissionRow(name, granted)
                }.filterNot { it.name.startsWith(context.packageName) }.sortedBy { it.name }
                PrivacyUiState(
                    permissions = rows,
                    hasInternet = names.contains("android.permission.INTERNET"),
                    trashBytes = FolderStatsCalculator.compute(storage.trashDirectory())?.totalBytes ?: 0L,
                    cloneKeyExists = CloneKeyStore(storage.cloneKeyDirectory()).hasStoredKey(),
                    historyCount = log.load().size,
                    historyNames = settings.historyNames.first(),
                    loaded = true,
                )
            }
            _state.value = newState
        }
    }

    fun setHistoryNames(enabled: Boolean) {
        _state.update { it.copy(historyNames = enabled) }
        viewModelScope.launch { settings.setHistoryNames(enabled) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { log.clear() }
            _state.update { it.copy(historyCount = 0) }
        }
    }
}
