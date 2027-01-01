package com.shinmanager.app.feature.documents

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shinmanager.app.feature.common.defaultFolder
import com.shinmanager.app.feature.common.visibleFolders
import com.shinmanager.app.feature.files.StorageAccess
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class DocumentsState(
    val hasAccess: Boolean = false,
    val root: String = "",
    val folder: File? = null,
    val subfolders: List<File> = emptyList(),
    val pdfs: List<File> = emptyList(),
    /** Urutan pilihan menentukan urutan penggabungan. */
    val selected: List<String> = emptyList(),
    val busy: Boolean = false,
    val outcome: PdfOutcome? = null,
)

@HiltViewModel
class DocumentsViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val storage: StorageAccess,
) : ViewModel() {
    private val _state = MutableStateFlow(DocumentsState())
    val state = _state.asStateFlow()

    init {
        PDFBoxResourceLoader.init(context)
    }

    fun refresh() {
        val access = storage.hasAllFilesAccess()
        val root = storage.rootDirectory()
        _state.update { it.copy(hasAccess = access, root = root.absolutePath) }
        if (access) open(_state.value.folder ?: defaultFolder(root))
    }

    fun open(folder: File) {
        if (_state.value.busy) return
        viewModelScope.launch {
            val (subs, pdfs) = withContext(Dispatchers.IO) {
                visibleFolders(folder) to folder.listFiles().orEmpty()
                    .filter { it.isFile && !it.name.startsWith(".") && it.extension.equals("pdf", ignoreCase = true) }
                    .sortedBy { it.name.lowercase() }
            }
            _state.update {
                val same = it.folder == folder
                val names = pdfs.map { file -> file.path }.toSet()
                it.copy(
                    folder = folder,
                    subfolders = subs,
                    pdfs = pdfs,
                    selected = it.selected.filter { path -> path in names },
                    outcome = if (same) it.outcome else null,
                )
            }
        }
    }

    fun toggle(path: String) = _state.update {
        it.copy(selected = if (path in it.selected) it.selected - path else it.selected + path, outcome = null)
    }

    fun merge() = run { PdfTools.merge(it) }

    fun extract(range: String) = run { PdfTools.extract(it.single(), range) }

    fun rotate() = run { PdfTools.rotate(it.single()) }

    private fun run(operation: (List<File>) -> PdfOutcome) {
        val s = _state.value
        val folder = s.folder ?: return
        if (s.busy || s.selected.isEmpty()) return
        _state.update { it.copy(busy = true, outcome = null) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { operation(s.selected.map(::File)) }
            _state.update {
                it.copy(busy = false, outcome = outcome, selected = if (outcome == PdfOutcome.OK) emptyList() else it.selected)
            }
            open(folder)
        }
    }
}
