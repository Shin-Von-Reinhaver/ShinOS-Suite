package com.shinmanager.app.feature.files

import com.shinmanager.app.R
import com.shinmanager.app.feature.files.domain.ActivityType
import com.shinmanager.app.feature.files.domain.ApkCloner
import com.shinmanager.app.feature.files.domain.AppDetails
import com.shinmanager.app.feature.files.domain.CloneKeyStore
import com.shinmanager.app.feature.files.domain.CloneProblem
import com.shinmanager.app.feature.files.domain.CloneRequest
import com.shinmanager.app.feature.files.domain.CloneResult
import com.shinmanager.app.feature.files.domain.PackageNames
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Kloning APK offline. */
internal class CloneController(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<FilesUiState>,
    private val storage: StorageAccess,
    private val selectedFiles: () -> List<File>,
    private val activePane: () -> PaneState?,
    private val record: (ActivityType, Boolean, Int, String) -> Unit,
    private val reloadAll: () -> Unit,
) {

    fun openCloneForSelectedApk() {
        val file = selectedFiles().singleOrNull()?.takeIf { it.extension.equals("apk", ignoreCase = true) } ?: return
        val outDir = activePane()?.path ?: return
        startClone(file, outDir, null)
    }

    fun openCloneForInstalled(details: AppDetails) {
        if (details.sourcePaths.size != 1) {
            _state.update { it.copy(message = UiMessage(R.string.clone_split_unsupported)) }
            return
        }
        val outDir = _state.value.tools?.root ?: activePane()?.path ?: return
        startClone(File(details.sourcePaths.first()), outDir, details.entry.label)
    }

    fun updateClone(transform: (CloneUiState) -> CloneUiState) {
        _state.update { s -> s.clone?.let { s.copy(clone = transform(it)) } ?: s }
    }

    fun closeClone() {
        _state.update { it.copy(clone = null) }
    }

    fun runClone() {
        val c = _state.value.clone ?: return
        if (c.running || !PackageNames.isValid(c.newPackage) || c.newPackage == c.oldPackage) return
        updateClone { it.copy(running = true) }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val key = CloneKeyStore(storage.cloneKeyDirectory()).loadOrCreate()
                    ApkCloner.clone(CloneRequest(c.source, c.outDir, c.newPackage, c.label), key)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    CloneResult.Failed(
                        CloneProblem.IO_ERROR,
                        error.message ?: error.javaClass.simpleName,
                    )
                }
            }
            record(ActivityType.APK_CLONE, result is CloneResult.Ok, if (result is CloneResult.Ok) 1 else 0, c.newPackage)
            val message = when (result) {
                is CloneResult.Ok -> UiMessage(R.string.msg_clone_done, listOf(result.file.name), installPath = result.file.absolutePath)
                is CloneResult.Failed -> UiMessage(R.string.msg_clone_failed, cloneProblem = result.problem)
            }
            _state.update { it.copy(clone = null, message = message) }
            reloadAll()
        }
    }

    private fun startClone(source: File, outDir: File, labelHint: String?) {
        scope.launch {
            val info = withContext(Dispatchers.IO) { ApkCloner.inspect(source) }
            when {
                info == null -> _state.update { it.copy(message = UiMessage(R.string.clone_not_apk)) }
                info.isSplit -> _state.update { it.copy(message = UiMessage(R.string.msg_clone_failed, cloneProblem = CloneProblem.SPLIT_APK)) }
                else -> {
                    val label = (labelHint ?: info.packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }) + " Clone"
                    _state.update {
                        it.copy(clone = CloneUiState(source, outDir, info.packageName, "${info.packageName}.clone", label))
                    }
                }
            }
        }
    }
}
