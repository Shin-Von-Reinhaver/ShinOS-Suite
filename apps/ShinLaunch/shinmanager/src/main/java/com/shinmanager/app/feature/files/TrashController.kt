package com.shinmanager.app.feature.files

import com.shinmanager.app.feature.files.domain.ActivityType
import com.shinmanager.app.feature.files.domain.OpReport
import com.shinmanager.app.feature.files.domain.TrashStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Panel sampah: daftar, pulihkan, hapus permanen, kosongkan. */
internal class TrashController(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<FilesUiState>,
    private val store: () -> TrashStore,
    private val reportMessage: (OpReport, ActivityType) -> UiMessage,
    private val reloadAll: () -> Unit,
) {

    fun openTrash() {
        _state.update { it.copy(trash = TrashUiState()) }
        loadTrash()
    }

    fun closeTrash() {
        _state.update { it.copy(trash = null) }
        reloadAll()
    }

    fun restoreFromTrash(ids: List<String>) = trashOp(ActivityType.RESTORE) { store().restore(ids) }

    fun purgeFromTrash(ids: List<String>) = trashOp(ActivityType.DELETE) { store().purge(ids) }

    fun emptyTrash() = trashOp(ActivityType.DELETE) { store().empty() }

    private fun trashOp(type: ActivityType, block: () -> OpReport) {
        scope.launch {
            val report = withContext(Dispatchers.IO) { block() }
            _state.update { it.copy(message = reportMessage(report, type)) }
            loadTrash()
            reloadAll()
        }
    }

    private fun loadTrash() {
        scope.launch {
            val items = withContext(Dispatchers.IO) { store().list() }
            _state.update { s -> if (s.trash != null) s.copy(trash = TrashUiState(items, loading = false)) else s }
        }
    }
}
