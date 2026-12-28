package com.shinmanager.app.feature.files

import com.shinmanager.app.feature.files.domain.FileHashCalculator
import com.shinmanager.app.feature.files.domain.FileHashes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal class FileHashController(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<FilesUiState>,
) {
    fun open(file: File) {
        state.update { it.copy(fileHashes = FileHashUiState(file)) }
        scope.launch {
            val result = withContext(Dispatchers.IO) { FileHashCalculator.calculate(file) }
            state.update { current ->
                val currentHash = current.fileHashes
                if (currentHash?.source == file) {
                    when (result) {
                        is com.shinmanager.app.feature.files.domain.FileHashResult.Ok ->
                            current.copy(fileHashes = currentHash.copy(hashes = result.hashes, bytesRead = result.bytesRead, loading = false))
                        is com.shinmanager.app.feature.files.domain.FileHashResult.Failed ->
                            current.copy(fileHashes = currentHash.copy(loading = false, failed = true))
                    }
                } else current
            }
        }
    }

    fun close() {
        state.update { it.copy(fileHashes = null) }
    }
}
