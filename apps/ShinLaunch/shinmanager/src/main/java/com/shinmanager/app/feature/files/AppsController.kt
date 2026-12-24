package com.shinmanager.app.feature.files

import com.shinmanager.app.R
import com.shinmanager.app.feature.files.domain.ActivityType
import com.shinmanager.app.feature.files.domain.ApkExport
import com.shinmanager.app.feature.files.domain.ApkNaming
import com.shinmanager.app.feature.files.domain.FailureReason
import com.shinmanager.app.feature.files.domain.OpReport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pengelola aplikasi: daftar, detail, ekspor APK. */
internal class AppsController(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<FilesUiState>,
    private val appRepository: AppRepository,
    private val reportMessage: (OpReport, ActivityType, String) -> UiMessage,
) {

    fun ensureAppsLoaded() {
        val t = _state.value.tools ?: return
        if (t.apps != null || t.appsLoading) return
        updateTools { it.copy(appsLoading = true) }
        scope.launch {
            val apps = withContext(Dispatchers.IO) { appRepository.loadInstalled() }
            updateTools { it.copy(apps = apps, appsLoading = false) }
        }
    }

    fun showAppDetails(packageName: String) {
        scope.launch {
            val details = withContext(Dispatchers.IO) { appRepository.loadDetails(packageName) }
            updateTools { it.copy(appDetails = details) }
        }
    }

    fun closeAppDetails() {
        updateTools { it.copy(appDetails = null) }
    }

    /** Menyalin APK (base + split) ke folder yang sedang dibuka. Aplikasi sumber tidak diubah. */
    fun exportApk(packageName: String) {
        val t = _state.value.tools ?: return
        val destination = t.root
        scope.launch {
            val message = withContext(Dispatchers.IO) {
                val sources = appRepository.sourceFiles(packageName)
                val version = appRepository.versionOf(packageName)
                if (sources.isEmpty() || version == null) {
                    UiMessage(R.string.msg_failed, detail = FailureReason.NOT_FOUND)
                } else {
                    val names = ApkNaming.targetNames(packageName, version.first, version.second, sources)
                    reportMessage(ApkExport.export(sources, destination, names), ActivityType.APK_EXPORT, packageName)
                }
            }
            _state.update { it.copy(message = message) }
        }
    }

    private fun updateTools(transform: (ToolsUiState) -> ToolsUiState) {
        _state.update { s -> s.tools?.let { s.copy(tools = transform(it)) } ?: s }
    }
}
