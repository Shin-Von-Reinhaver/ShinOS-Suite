package com.shinmanager.app.feature.files

import com.shinmanager.app.feature.files.domain.ActivityType
import com.shinmanager.app.feature.files.domain.HexDump
import com.shinmanager.app.feature.files.domain.SaveResult
import com.shinmanager.app.feature.files.domain.SqliteInspector
import com.shinmanager.app.feature.files.domain.DexInspector
import com.shinmanager.app.feature.files.domain.TextEncoding
import com.shinmanager.app.feature.files.domain.TextFiles
import com.shinmanager.app.feature.files.domain.TextLoad
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Penampil teks, hex, dan gambar. */
internal class ViewerController(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<FilesUiState>,
    private val record: (ActivityType, Boolean, Int, String) -> Unit,
    private val reloadAll: () -> Unit,
) {

    fun openViewer(kind: ViewerKind, file: File) {
        when (kind) {
            ViewerKind.TEXT -> {
                _state.update { it.copy(viewer = ViewerState.Text(file)) }
                scope.launch {
                    val result = withContext(Dispatchers.IO) { TextFiles.load(file) }
                    updateViewer<ViewerState.Text>(file) { v ->
                        when (result) {
                            is TextLoad.Ok -> v.copy(loading = false, doc = result.doc, text = result.doc.text)
                            is TextLoad.Failed ->
                                v.copy(loading = false, problem = result.problem, problemSize = result.sizeBytes)
                        }
                    }
                }
            }
            ViewerKind.HEX -> {
                _state.update { it.copy(viewer = ViewerState.Hex(file)) }
                loadHexPage(file, 0L)
            }
            ViewerKind.PDF -> {
                _state.update { it.copy(viewer = PdfViewer(file)) }
                loadPdfPage(file, 0)
            }
            ViewerKind.IMAGE -> {
                _state.update { it.copy(viewer = ViewerState.Image(file)) }
                scope.launch {
                    val loaded = withContext(Dispatchers.IO) { ImageLoader.load(file) }
                    updateViewer<ViewerState.Image>(file) { v ->
                        v.copy(loading = false, bitmap = loaded?.bitmap, meta = loaded?.meta, failed = loaded == null)
                    }
                }
            }
            ViewerKind.AUDIO -> _state.update { it.copy(viewer = ViewerState.Media(file, isVideo = false)) }
            ViewerKind.VIDEO -> _state.update { it.copy(viewer = ViewerState.Media(file, isVideo = true)) }
            ViewerKind.DEX -> {
                _state.update { it.copy(viewer = ViewerState.Dex(file)) }
                scope.launch {
                    val metadata = withContext(Dispatchers.IO) { DexInspector.inspect(file) }
                    updateViewer<ViewerState.Dex>(file) {
                        it.copy(metadata = metadata, loading = false, failed = metadata == null)
                    }
                }
            }
            ViewerKind.DATABASE -> {
                _state.update { it.copy(viewer = ViewerState.Database(file)) }
                scope.launch {
                    val tables = withContext(Dispatchers.IO) { SqliteInspector.listTables(file) }
                    val first = tables.firstOrNull()
                    val preview = first?.let { withContext(Dispatchers.IO) { SqliteInspector.preview(file, it) } }
                    updateViewer<ViewerState.Database>(file) {
                        it.copy(tables = tables, selectedTable = first, preview = preview, loading = false, failed = tables.isEmpty())
                    }
                }
            }
        }
    }

    fun onDexSearchChange(value: String) {
        val current = _state.value.viewer as? ViewerState.Dex ?: return
        updateViewer<ViewerState.Dex>(current.file) { it.copy(search = value.take(256)) }
    }

    fun onDatabaseQueryChange(value: String) {
        val current = _state.value.viewer as? ViewerState.Database ?: return
        updateViewer<ViewerState.Database>(current.file) { it.copy(queryText = value.take(2048)) }
    }

    fun runDatabaseQuery() {
        val current = _state.value.viewer as? ViewerState.Database ?: return
        if (current.loading) return
        updateViewer<ViewerState.Database>(current.file) {
            it.copy(selectedTable = "SQL", preview = null, loading = true, failed = false)
        }
        scope.launch {
            val preview = withContext(Dispatchers.IO) { SqliteInspector.query(current.file, current.queryText) }
            updateViewer<ViewerState.Database>(current.file) {
                it.copy(preview = preview, loading = false, failed = preview == null)
            }
        }
    }

    fun selectDatabaseTable(tableName: String) {
        val current = _state.value.viewer as? ViewerState.Database ?: return
        if (tableName !in current.tables || current.loading) return
        updateViewer<ViewerState.Database>(current.file) {
            it.copy(selectedTable = tableName, preview = null, loading = true, failed = false)
        }
        scope.launch {
            val preview = withContext(Dispatchers.IO) { SqliteInspector.preview(current.file, tableName) }
            updateViewer<ViewerState.Database>(current.file) {
                it.copy(preview = preview, loading = false, failed = preview == null)
            }
        }
    }

    fun onTextChange(text: String) {
        val v = _state.value.viewer as? ViewerState.Text ?: return
        updateViewer<ViewerState.Text>(v.file) { it.copy(text = text, saved = false, saveProblem = null) }
    }

    fun saveText(force: Boolean = false) {
        val v = _state.value.viewer as? ViewerState.Text ?: return
        val doc = v.doc ?: return
        if (v.saving) return
        val text = v.text
        updateViewer<ViewerState.Text>(v.file) { it.copy(saving = true) }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                TextFiles.save(v.file, text, doc.encoding, doc.lineEnding, doc.loadedModified, doc.loadedSize, force)
            }
            if (result is SaveResult.Ok) record(ActivityType.TEXT_SAVE, true, 1, v.file.name)
            updateViewer<ViewerState.Text>(v.file) { cur ->
                when (result) {
                    is SaveResult.Ok -> cur.copy(saving = false, doc = result.doc, saved = true, saveProblem = null)
                    is SaveResult.Failed -> cur.copy(saving = false, saveProblem = result.problem)
                }
            }
        }
    }

    fun switchTextToUtf8() {
        val v = _state.value.viewer as? ViewerState.Text ?: return
        val doc = v.doc ?: return
        updateViewer<ViewerState.Text>(v.file) { it.copy(doc = doc.copy(encoding = TextEncoding.UTF8), saveProblem = null) }
    }

    fun hexPage(delta: Int) {
        val v = _state.value.viewer as? ViewerState.Hex ?: return
        val next = v.offset + delta.toLong() * HexDump.PAGE_BYTES
        if (next < 0 || next >= v.size) return
        loadHexPage(v.file, next)
    }

    fun pdfPage(delta: Int) {
        val v = _state.value.viewer as? PdfViewer ?: return
        val next = v.page + delta
        if (v.loading || next < 0 || next >= v.pageCount) return
        updateViewer<PdfViewer>(v.file) { it.copy(loading = true) }
        loadPdfPage(v.file, next)
    }

    private fun loadPdfPage(file: File, index: Int) {
        scope.launch {
            val page = withContext(Dispatchers.IO) { PdfPageLoader.load(file, index) }
            updateViewer<PdfViewer>(file) { v ->
                if (page == null) v.copy(loading = false, failed = true)
                else v.copy(loading = false, failed = false, page = index, pageCount = page.pageCount, bitmap = page.bitmap)
            }
        }
    }

    /** Menutup penampil; bila teks belum disimpan, minta konfirmasi dulu. */
    fun requestCloseViewer() {
        val v = _state.value.viewer
        if (v is ViewerState.Text && v.dirty) {
            updateViewer<ViewerState.Text>(v.file) { it.copy(confirmDiscard = true) }
        } else {
            closeViewer()
        }
    }

    fun dismissDiscard() {
        val v = _state.value.viewer as? ViewerState.Text ?: return
        updateViewer<ViewerState.Text>(v.file) { it.copy(confirmDiscard = false) }
    }

    fun closeViewer() {
        _state.update { it.copy(viewer = null) }
        reloadAll()
    }

    private fun loadHexPage(file: File, offset: Long) {
        scope.launch {
            val page = withContext(Dispatchers.IO) {
                val size = file.length()
                HexDump.readPage(file, offset)?.let { (buffer, count) ->
                    size to HexDump.format(buffer, count, offset)
                }
            }
            updateViewer<ViewerState.Hex>(file) { v ->
                if (page == null) {
                    v.copy(loading = false, failed = true)
                } else {
                    v.copy(loading = false, failed = false, offset = offset, size = page.first, lines = page.second)
                }
            }
        }
    }

    private inline fun <reified T : ViewerState> updateViewer(file: File, crossinline transform: (T) -> T) {
        _state.update { s ->
            val v = s.viewer
            if (v is T && v.file == file) s.copy(viewer = transform(v)) else s
        }
    }
}
