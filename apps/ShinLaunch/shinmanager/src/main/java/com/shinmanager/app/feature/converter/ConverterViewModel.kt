package com.shinmanager.app.feature.converter

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shinmanager.app.feature.common.defaultFolder
import com.shinmanager.app.feature.common.visibleFolders
import com.shinmanager.app.feature.files.StorageAccess
import com.shinmanager.app.feature.files.domain.ImageConvert
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class ConverterState(
    val hasAccess: Boolean = false,
    val root: String = "",
    val folder: File? = null,
    val subfolders: List<File> = emptyList(),
    val images: List<File> = emptyList(),
    val selected: Set<String> = emptySet(),
    val format: OutputFormat = OutputFormat.JPEG,
    val busy: Boolean = false,
    /** Berhasil ke total dari konversi terakhir. */
    val result: Pair<Int, Int>? = null,
)

@HiltViewModel
class ConverterViewModel @Inject constructor(private val storage: StorageAccess) : ViewModel() {
    private val _state = MutableStateFlow(ConverterState())
    val state = _state.asStateFlow()

    fun refresh() {
        val access = storage.hasAllFilesAccess()
        val root = storage.rootDirectory()
        _state.update { it.copy(hasAccess = access, root = root.absolutePath) }
        if (access) open(_state.value.folder ?: defaultFolder(root))
    }

    fun open(folder: File) {
        if (_state.value.busy) return
        viewModelScope.launch {
            val (subs, images) = withContext(Dispatchers.IO) {
                visibleFolders(folder) to folder.listFiles().orEmpty()
                    .filter { it.isFile && !it.name.startsWith(".") && ImageConvert.isInput(it.name) }
                    .sortedBy { it.name.lowercase() }
            }
            _state.update {
                val same = it.folder == folder
                it.copy(
                    folder = folder,
                    subfolders = subs,
                    images = images,
                    selected = if (same) it.selected else emptySet(),
                    result = if (same) it.result else null,
                )
            }
        }
    }

    fun toggle(path: String) = _state.update {
        it.copy(selected = if (path in it.selected) it.selected - path else it.selected + path, result = null)
    }

    fun setFormat(format: OutputFormat) = _state.update { it.copy(format = format, result = null) }

    fun convert() {
        val s = _state.value
        val folder = s.folder ?: return
        val sources = s.images.filter { it.path in s.selected }
        if (s.busy || sources.isEmpty()) return
        _state.update { it.copy(busy = true, result = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                if (s.format == OutputFormat.PDF) {
                    (if (ImageConverter.toPdf(sources)) sources.size else 0) to sources.size
                } else {
                    ImageConverter.convert(sources, s.format) to sources.size
                }
            }
            _state.update { it.copy(busy = false, selected = emptySet(), result = result) }
            open(folder)
        }
    }
}
