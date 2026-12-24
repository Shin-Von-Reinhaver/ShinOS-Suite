package com.shinmanager.app.ui.home

import android.os.StatFs
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shinmanager.app.feature.files.StorageAccess
import com.shinmanager.app.feature.files.domain.ActivityEntry
import com.shinmanager.app.feature.system.ActivityLogRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StorageUsage(val total: Long, val free: Long) {
    val used: Long get() = (total - free).coerceAtLeast(0)
    val usedFraction: Float get() = if (total <= 0) 0f else (used.toFloat() / total).coerceIn(0f, 1f)
}

data class HomeUiState(
    val storage: StorageUsage? = null,
    val recent: List<ActivityEntry> = emptyList(),
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val storageAccess: StorageAccess,
    private val log: ActivityLogRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    /** Kapasitas dibaca dengan StatFs (tanpa izin tambahan); aktivitas dari riwayat lokal. */
    fun refresh() {
        viewModelScope.launch {
            val newState = withContext(Dispatchers.IO) {
                val usage = try {
                    val stat = StatFs(storageAccess.rootDirectory().path)
                    StorageUsage(stat.totalBytes, stat.availableBytes)
                } catch (e: IllegalArgumentException) {
                    null
                }
                HomeUiState(storage = usage, recent = log.load().asReversed().take(RECENT_COUNT))
            }
            _state.value = newState
        }
    }

    private companion object {
        const val RECENT_COUNT = 5
    }
}
