package com.shinmanager.app.feature.files

import com.shinmanager.app.feature.files.domain.AppDetails
import com.shinmanager.app.feature.files.domain.AppEntry
import com.shinmanager.app.feature.files.domain.AppFilter
import com.shinmanager.app.feature.files.domain.AppSort
import com.shinmanager.app.feature.files.domain.CompareReport
import com.shinmanager.app.feature.files.domain.DuplicateReport
import com.shinmanager.app.feature.files.domain.SearchOutcome
import com.shinmanager.app.feature.files.domain.StorageReport
import java.io.File

enum class ToolTab { SEARCH, STORAGE, DUPLICATES, COMPARE, APPS }

/** Panel alat (cari, analisis penyimpanan, duplikat) untuk folder di pane aktif saat panel dibuka. */
data class ToolsUiState(
    val root: File,
    val tab: ToolTab = ToolTab.SEARCH,
    val name: String = "",
    val regex: Boolean = false,
    val caseSensitive: Boolean = false,
    val extensions: String = "",
    val content: String = "",
    val running: Boolean = false,
    val search: SearchOutcome? = null,
    val storage: StorageReport? = null,
    val duplicates: DuplicateReport? = null,
    val dupSelection: Set<String> = emptySet(),
    val compareLeft: File = root,
    val compareRight: File = root,
    val compareContent: Boolean = true,
    val compareShowSame: Boolean = false,
    val compare: CompareReport? = null,
    val apps: List<AppEntry>? = null,
    val appsLoading: Boolean = false,
    val appQuery: String = "",
    val appFilter: AppFilter = AppFilter.USER,
    val appSort: AppSort = AppSort.NAME,
    val appAscending: Boolean = true,
    val appDetails: AppDetails? = null,
)
