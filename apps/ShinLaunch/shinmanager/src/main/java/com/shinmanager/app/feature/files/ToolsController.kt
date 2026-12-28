package com.shinmanager.app.feature.files

import com.shinmanager.app.R
import com.shinmanager.app.feature.files.domain.ActivityType
import com.shinmanager.app.feature.files.domain.DuplicateFinder
import com.shinmanager.app.feature.files.domain.DuplicateSelection
import com.shinmanager.app.feature.files.domain.FileSearch
import com.shinmanager.app.feature.files.domain.FolderCompare
import com.shinmanager.app.feature.files.domain.SearchQuery
import com.shinmanager.app.feature.files.domain.StorageAnalyzer
import com.shinmanager.app.feature.files.domain.TrashStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Alat: cari, analisis penyimpanan, duplikat, dan perbandingan folder. */
internal class ToolsController(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<FilesUiState>,
    private val trashStore: () -> TrashStore,
    private val activePane: () -> PaneState?,
    private val openDirectory: (Int, File) -> Unit,
    private val record: (ActivityType, Boolean, Int, String) -> Unit,
    private val reloadAll: () -> Unit,
) {

    private var toolJob: Job? = null
    private var generation = 0L

    fun openTools() {
        toolJob?.cancel()
        generation++
        val s = _state.value
        val root = activePane()?.path ?: return
        val left = s.panes.getOrNull(0)?.path ?: root
        val right = s.panes.getOrNull(1)?.path ?: left
        _state.update { it.copy(tools = ToolsUiState(root = root, compareLeft = left, compareRight = right)) }
    }

    /** Perbandingan baca-saja antara pane kiri dan kanan. */
    fun runCompare() {
        val t = _state.value.tools ?: return
        if (t.running) return
        val requestGeneration = ++generation
        updateTools { it.copy(running = true, compare = null) }
        toolJob = scope.launch {
            val report = withContext(Dispatchers.IO) {
                FolderCompare.compare(t.compareLeft, t.compareRight, t.compareContent) { isActive }
            }
            updateToolsIfCurrent(requestGeneration) { it.copy(running = false, compare = report) }
        }
    }

    fun closeTools() {
        generation++
        toolJob?.cancel()
        toolJob = null
        _state.update { it.copy(tools = null) }
        reloadAll()
    }

    fun updateTools(transform: (ToolsUiState) -> ToolsUiState) {
        _state.update { s -> s.tools?.let { s.copy(tools = transform(it)) } ?: s }
    }

    private fun updateToolsIfCurrent(
        requestGeneration: Long,
        transform: (ToolsUiState) -> ToolsUiState,
    ) {
        if (generation != requestGeneration) return
        updateTools(transform)
    }

    fun cancelTool() {
        generation++
        toolJob?.cancel()
        toolJob = null
        updateTools { it.copy(running = false) }
    }

    fun runSearch() {
        val t = _state.value.tools ?: return
        if (t.running) return
        val query = SearchQuery(
            root = t.root,
            name = t.name.trim(),
            regex = t.regex,
            caseSensitive = t.caseSensitive,
            extensions = t.extensions.split(',', ' ', ';')
                .map { it.trim().trimStart('.').lowercase() }
                .filter { it.isNotEmpty() }
                .toSet(),
            content = t.content,
        )
        val requestGeneration = ++generation
        updateTools { it.copy(running = true, search = null) }
        toolJob = scope.launch {
            val outcome = withContext(Dispatchers.IO) { FileSearch.search(query) { isActive } }
            updateToolsIfCurrent(requestGeneration) { it.copy(running = false, search = outcome) }
        }
    }

    fun runStorageAnalysis() {
        val t = _state.value.tools ?: return
        if (t.running) return
        val requestGeneration = ++generation
        updateTools { it.copy(running = true, storage = null) }
        toolJob = scope.launch {
            val report = withContext(Dispatchers.IO) { StorageAnalyzer.analyze(t.root) { isActive } }
            updateToolsIfCurrent(requestGeneration) { it.copy(running = false, storage = report) }
        }
    }

    fun runDuplicateScan() {
        val t = _state.value.tools ?: return
        if (t.running) return
        val requestGeneration = ++generation
        updateTools { it.copy(running = true, duplicates = null, dupSelection = emptySet()) }
        toolJob = scope.launch {
            val report = withContext(Dispatchers.IO) { DuplicateFinder.find(t.root) { isActive } }
            updateToolsIfCurrent(requestGeneration) {
                it.copy(running = false, duplicates = report)
            }
        }
    }

    fun toggleDuplicate(path: String) {
        updateTools {
            it.copy(dupSelection = DuplicateSelection.toggle(it.duplicates?.groups.orEmpty(), it.dupSelection, path))
        }
    }

    fun selectDuplicateExtras() {
        updateTools { it.copy(dupSelection = DuplicateSelection.selectExtras(it.duplicates?.groups.orEmpty())) }
    }

    fun clearDuplicateSelection() {
        updateTools { it.copy(dupSelection = emptySet()) }
    }

    /** Duplikat terpilih dipindah ke sampah (bisa dipulihkan), bukan dihapus permanen. */
    fun trashSelectedDuplicates() {
        val t = _state.value.tools ?: return
        val files = t.dupSelection.map { File(it) }
        if (files.isEmpty()) return
        val requestGeneration = generation
        scope.launch {
            val result = withContext(Dispatchers.IO) { trashStore().moveToTrash(files) }
            val ids = result.trashed.map { it.id }
            val gone = result.trashed.map { it.originalPath }.toSet()
            record(ActivityType.TRASH, result.failures.isEmpty(), result.trashed.size, "")
            val message = if (result.failures.isEmpty()) {
                UiMessage(R.string.msg_trashed, listOf(result.trashed.size), undoIds = ids)
            } else {
                UiMessage(
                    R.string.msg_trash_summary,
                    listOf(result.trashed.size, result.failures.size),
                    result.failures.first().reason,
                    undoIds = ids,
                )
            }
            if (generation != requestGeneration) return@launch
            _state.update { s ->
                s.copy(
                    message = message,
                    tools = s.tools?.let { tt ->
                        val groups = tt.duplicates?.groups.orEmpty()
                            .map { g -> g.copy(files = g.files.filter { it.absolutePath !in gone }) }
                            .filter { it.files.size >= 2 }
                        tt.copy(duplicates = tt.duplicates?.copy(groups = groups), dupSelection = tt.dupSelection - gone)
                    },
                )
            }
        }
    }

    /** Menutup alat dan membuka folder hasil di pane aktif. */
    fun revealInPane(file: File) {
        val dir = if (file.isDirectory) file else file.parentFile ?: return
        generation++
        toolJob?.cancel()
        toolJob = null
        _state.update { it.copy(tools = null) }
        openDirectory(_state.value.activePane, dir)
    }
}
