package com.shinmanager.app.feature.files

import com.shinmanager.app.feature.files.domain.FileHashCalculator
import com.shinmanager.app.feature.files.domain.FileHashResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal class FileHashController(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<FilesUiState>,
) {
    private var calculation: Job? = null
    private var generation = 0L

    fun open(file: File) {
        calculation?.cancel()
        val requestGeneration = ++generation
        state.update { it.copy(fileHashes = FileHashUiState(file)) }
        calculation = scope.launch {
            val result = withContext(Dispatchers.IO) {
                val job = currentCoroutineContext()[Job]
                FileHashCalculator.calculate(file) { job?.isActive != false }
            }
            state.update { current ->
                val currentHash = current.fileHashes
                if (generation == requestGeneration && currentHash != null && currentHash.source == file) {
                    when (result) {
                        is FileHashResult.Ok ->
                            current.copy(
                                fileHashes = currentHash.copy(
                                    hashes = result.hashes,
                                    bytesRead = result.bytesRead,
                                    loading = false,
                                ),
                            )
                        is FileHashResult.Failed ->
                            current.copy(fileHashes = currentHash.copy(loading = false, failed = true))
                    }
                } else current
            }
        }
    }

    fun close() {
        generation++
        calculation?.cancel()
        calculation = null
        state.update { it.copy(fileHashes = null) }
    }
}
