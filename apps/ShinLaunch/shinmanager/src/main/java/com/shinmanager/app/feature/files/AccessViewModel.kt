package com.shinmanager.app.feature.files

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Status izin akses semua file untuk dialog pertama kali dibuka; diperiksa ulang saat aplikasi dilanjutkan. */
@HiltViewModel
class AccessViewModel @Inject constructor(
    private val storage: StorageAccess,
) : ViewModel() {
    private val _granted = MutableStateFlow(storage.hasAllFilesAccess())
    val granted: StateFlow<Boolean> = _granted.asStateFlow()

    fun refresh() {
        _granted.value = storage.hasAllFilesAccess()
    }
}
