package com.shinmanager.app.feature.files

import com.shinmanager.app.R
import com.shinmanager.app.feature.files.domain.ApkManifestEditRequest
import com.shinmanager.app.feature.files.domain.ApkManifestEditResult
import com.shinmanager.app.feature.files.domain.ApkManifestEditor
import com.shinmanager.app.feature.files.domain.CloneKeyStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Controls the offline APK manifest editor. */
internal class ApkEditorController(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<FilesUiState>,
    private val storage: StorageAccess,
    private val reloadAll: () -> Unit,
) {
    fun open(file: java.io.File, outDir: java.io.File) {
        scope.launch {
            val info = withContext(Dispatchers.IO) { ApkManifestEditor.inspect(file) }
            if (info == null) {
                state.update { it.copy(message = UiMessage(R.string.apk_edit_unreadable)) }
                return@launch
            }
            state.update {
                it.copy(
                    apkEdit = ApkManifestEditUiState(
                        source = file,
                        outDir = outDir,
                        packageName = info.packageName,
                        appLabel = info.appLabel.orEmpty(),
                        versionName = info.versionName.orEmpty(),
                        debuggable = info.debuggable ?: false,
                        allowBackup = info.allowBackup ?: true,
                        usesCleartextTraffic = info.usesCleartextTraffic ?: false,
                    ),
                )
            }
        }
    }

    fun update(transform: (ApkManifestEditUiState) -> ApkManifestEditUiState) {
        state.update { current -> current.apkEdit?.let { current.copy(apkEdit = transform(it)) } ?: current }
    }

    fun close() {
        state.update { it.copy(apkEdit = null) }
    }

    fun save() {
        val edit = state.value.apkEdit ?: return
        if (edit.running) return
        update { it.copy(running = true) }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val key = CloneKeyStore(storage.cloneKeyDirectory()).loadOrCreate()
                    ApkManifestEditor.edit(
                        ApkManifestEditRequest(
                            source = edit.source,
                            outDir = edit.outDir,
                            appLabel = edit.appLabel.takeIf(String::isNotBlank),
                            versionName = edit.versionName.takeIf(String::isNotBlank),
                            debuggable = edit.debuggable,
                            allowBackup = edit.allowBackup,
                            usesCleartextTraffic = edit.usesCleartextTraffic,
                        ),
                        key,
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    ApkManifestEditResult.Failed(
                        com.shinmanager.app.feature.files.domain.ApkManifestEditProblem.IO_ERROR,
                        error.message ?: error.javaClass.simpleName,
                    )
                }
            }
            val message = when (result) {
                is ApkManifestEditResult.Ok -> UiMessage(
                    R.string.apk_edit_done,
                    listOf(result.file.name),
                    installPath = result.file.absolutePath,
                )
                is ApkManifestEditResult.Failed -> UiMessage(R.string.apk_edit_failed)
            }
            state.update { it.copy(apkEdit = null, message = message) }
            reloadAll()
        }
    }
}
