package com.shinmanager.app.feature.files

import com.shinmanager.app.feature.files.domain.ApkMetadataInspector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal class ApkInfoController(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<FilesUiState>,
) {
    private var inspection: Job? = null
    private var generation = 0L

    fun open(file: File) {
        inspection?.cancel()
        val requestGeneration = ++generation
        state.update { it.copy(apkInfo = ApkInfoUiState(file)) }
        inspection = scope.launch {
            val metadata = withContext(Dispatchers.IO) { ApkMetadataInspector.inspect(file) }
            state.update { current ->
                val info = current.apkInfo
                if (generation == requestGeneration && info != null && info.source == file) {
                    current.copy(
                        apkInfo = info.copy(metadata = metadata, loading = false, failed = metadata == null),
                    )
                } else current
            }
        }
    }

    fun close() {
        generation++
        inspection?.cancel()
        inspection = null
        state.update { it.copy(apkInfo = null) }
    }
}
