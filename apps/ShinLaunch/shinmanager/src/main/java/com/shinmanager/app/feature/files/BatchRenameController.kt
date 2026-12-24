package com.shinmanager.app.feature.files

import com.shinmanager.app.R
import com.shinmanager.app.feature.files.domain.ActivityType
import com.shinmanager.app.feature.files.domain.AppliedRename
import com.shinmanager.app.feature.files.domain.BatchRename
import com.shinmanager.app.feature.files.domain.RenameSpec
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ganti nama massal: pratinjau, terapkan, urungkan. */
internal class BatchRenameController(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<FilesUiState>,
    private val selectedFiles: () -> List<File>,
    private val runOp: (() -> UiMessage) -> Unit,
    private val record: (ActivityType, Boolean, Int, String) -> Unit,
    private val reloadAll: () -> Unit,
) {

    private var replanJob: Job? = null

    fun openBatchRename() {
        val files = selectedFiles()
        if (files.isEmpty()) return
        _state.update { it.copy(rename = RenameUiState(files)) }
        replan(files, RenameSpec())
    }

    fun updateRenameSpec(transform: (RenameSpec) -> RenameSpec) {
        val r = _state.value.rename ?: return
        val spec = transform(r.spec)
        _state.update { it.copy(rename = r.copy(spec = spec)) }
        replan(r.files, spec)
    }

    fun closeBatchRename() {
        replanJob?.cancel()
        _state.update { it.copy(rename = null) }
    }

    fun applyBatchRename() {
        val r = _state.value.rename ?: return
        if (r.plan.any { it.problem != null } || r.plan.none { it.changed }) return
        scope.launch {
            val result = withContext(Dispatchers.IO) { BatchRename.apply(r.plan) }
            record(ActivityType.RENAME, result.failures.isEmpty(), result.applied.size, "")
            val message = if (result.failures.isEmpty()) {
                UiMessage(R.string.msg_renamed, listOf(result.applied.size), undoRenames = result.applied)
            } else {
                UiMessage(R.string.msg_failed, detail = result.failures.first().reason)
            }
            _state.update { it.copy(rename = null, message = message) }
            reloadAll()
        }
    }

    fun undoRename(applied: List<AppliedRename>) {
        runOp {
            val result = BatchRename.undo(applied)
            if (result.failures.isEmpty()) {
                UiMessage(R.string.msg_rename_undone, listOf(result.applied.size))
            } else {
                UiMessage(R.string.msg_failed, detail = result.failures.first().reason)
            }
        }
    }

    private fun replan(files: List<File>, spec: RenameSpec) {
        replanJob?.cancel()
        replanJob = scope.launch {
            val plan = withContext(Dispatchers.IO) { BatchRename.plan(files, spec) }
            _state.update { s ->
                val cur = s.rename
                if (cur != null && cur.spec == spec) s.copy(rename = cur.copy(plan = plan)) else s
            }
        }
    }
}
