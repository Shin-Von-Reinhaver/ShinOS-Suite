package com.shinmanager.app.feature.files

import com.shinmanager.app.feature.files.domain.ApkMetadataInspector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal class ApkInfoController(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<FilesUiState>,
) {
    fun open(file: File) {
        state.update { it.copy(apkInfo = ApkInfoUiState(file)) }
        scope.launch {
            val metadata = withContext(Dispatchers.IO) { ApkMetadataInspector.inspect(file) }
            state.update { current ->
                val info = current.apkInfo
                if (info?.source == file) current.copy(
                    apkInfo = info.copy(metadata = metadata, loading = false, failed = metadata == null),
                ) else current
            }
        }
    }

    fun close() {
        state.update { it.copy(apkInfo = null) }
    }
}
