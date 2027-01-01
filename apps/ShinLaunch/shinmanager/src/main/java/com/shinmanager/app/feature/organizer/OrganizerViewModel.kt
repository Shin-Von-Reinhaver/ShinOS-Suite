package com.shinmanager.app.feature.organizer

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shinmanager.app.R
import com.shinmanager.app.feature.common.defaultFolder
import com.shinmanager.app.feature.common.visibleFolders
import com.shinmanager.app.feature.files.StorageAccess
import com.shinmanager.app.feature.files.domain.ActivityEntry
import com.shinmanager.app.feature.files.domain.ActivityType
import com.shinmanager.app.feature.files.domain.FileCategory
import com.shinmanager.app.feature.files.domain.OrganizeGroup
import com.shinmanager.app.feature.files.domain.OrganizeResult
import com.shinmanager.app.feature.files.domain.Organizer
import com.shinmanager.app.feature.system.ActivityLogRepository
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

data class OrganizerState(
    val hasAccess: Boolean = false,
    val root: String = "",
    val folder: File? = null,
    val subfolders: List<File> = emptyList(),
    val plan: List<OrganizeGroup> = emptyList(),
    val busy: Boolean = false,
    val done: OrganizeResult? = null,
    val undoFailed: Int = 0,
)

@StringRes
fun folderNameRes(category: FileCategory): Int = when (category) {
    FileCategory.IMAGES -> R.string.category_images
    FileCategory.VIDEO -> R.string.category_video
    FileCategory.AUDIO -> R.string.category_audio
    FileCategory.DOCUMENTS -> R.string.category_documents
    FileCategory.ARCHIVES -> R.string.category_archives
    FileCategory.APPS -> R.string.category_apps
    FileCategory.OTHER -> R.string.category_other
}

@HiltViewModel
class OrganizerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val storage: StorageAccess,
    private val log: ActivityLogRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(OrganizerState())
    val state = _state.asStateFlow()

    fun refresh() {
        val access = storage.hasAllFilesAccess()
        val root = storage.rootDirectory()
        _state.update { it.copy(hasAccess = access, root = root.absolutePath) }
        if (access) open(_state.value.folder ?: defaultFolder(root), keepResult = true)
    }

    fun open(folder: File, keepResult: Boolean = false, undoFailed: Int = 0) {
        if (_state.value.busy) return
        viewModelScope.launch {
            val (subs, plan) = withContext(Dispatchers.IO) { visibleFolders(folder) to Organizer.plan(folder) }
            _state.update {
                it.copy(
                    folder = folder,
                    subfolders = subs,
                    plan = plan,
                    done = if (keepResult) it.done else null,
                    undoFailed = undoFailed,
                )
            }
        }
    }

    fun organize() {
        val s = _state.value
        val folder = s.folder ?: return
        if (s.busy || s.plan.isEmpty()) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val r = Organizer.apply(folder, s.plan) { context.getString(folderNameRes(it)) }
                log.record(ActivityEntry(System.currentTimeMillis(), ActivityType.MOVE, r.failed == 0, r.moves.size, ""))
                r
            }
            _state.update { it.copy(busy = false, done = result) }
            open(folder, keepResult = true)
        }
    }

    fun undo() {
        val s = _state.value
        val result = s.done ?: return
        val folder = s.folder ?: return
        if (s.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val failed = withContext(Dispatchers.IO) { Organizer.undo(result) }
            _state.update { it.copy(busy = false, done = null) }
            open(folder, undoFailed = failed)
        }
    }
}
