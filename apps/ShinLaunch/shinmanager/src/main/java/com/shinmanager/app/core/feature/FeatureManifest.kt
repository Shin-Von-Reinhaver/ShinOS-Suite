package com.shinmanager.app.core.feature

import androidx.annotation.StringRes
import com.shinmanager.app.R

enum class FeatureStatus(@StringRes val labelRes: Int) {
    PLANNED(R.string.status_planned),
    IN_PROGRESS(R.string.status_in_progress),
    DONE(R.string.status_done),
    BLOCKED(R.string.status_blocked),
    UNSUPPORTED(R.string.status_unsupported),
}

enum class FeatureMode { OFFLINE, ONLINE, PERMISSION }

/**
 * Satu baris manifest fitur. Aturan: status DONE hanya boleh dipakai bila [testRef] terisi
 * (nama test yang lulus). Placeholder tidak pernah dihitung selesai.
 */
data class Feature(
    val id: String,
    @StringRes val titleRes: Int,
    val status: FeatureStatus,
    val mode: FeatureMode,
    val testRef: String? = null,
)

/**
 * Sumber kebenaran status fitur untuk layar Beranda. Status DONE ditahan sampai build, unit test,
 * dan pemeriksaan UI/perangkat selesai; static review saja tidak cukup untuk menyatakan fitur terverifikasi.
 */
object FeatureManifest {
    val features: List<Feature> = listOf(
        Feature("infra.theme", R.string.feature_theme, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("infra.localization", R.string.feature_localization, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("infra.navigation", R.string.feature_navigation, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("infra.di", R.string.feature_di, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("infra.offline_flag", R.string.feature_offline_flag, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("files.permission", R.string.feature_files_permission, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.browse", R.string.feature_files_browse, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.operations", R.string.feature_files_operations, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.open_with", R.string.feature_files_open, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.properties", R.string.feature_files_properties, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.open_chooser", R.string.feature_open_chooser, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.viewer_text", R.string.feature_viewer_text, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.viewer_hex", R.string.feature_viewer_hex, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.editor_hex", R.string.feature_hex_editor, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.viewer_image", R.string.feature_viewer_image, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.viewer_pdf", R.string.feature_viewer_pdf, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.viewer_media", R.string.feature_viewer_media, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("files.viewer_database", R.string.feature_viewer_database, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("files.viewer_dex", R.string.feature_viewer_dex, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("files.search", R.string.feature_search, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.storage", R.string.feature_storage, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.duplicates", R.string.feature_duplicates, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.hashes", R.string.feature_file_hashes, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.compare", R.string.feature_compare, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.batch_rename", R.string.feature_batch_rename, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("apps.manager", R.string.feature_apps, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("apps.apk_cloning", R.string.feature_apk_clone, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("apps.apk_editing", R.string.feature_apk_edit, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("apps.apk_inspector", R.string.feature_apk_inspector, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("apps.apk_signing", R.string.feature_apk_signing, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("history.log", R.string.feature_history, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("backup.settings", R.string.feature_backup_settings, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("backup.files", R.string.feature_backup_files, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("privacy.overview", R.string.feature_privacy, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("files.tabs", R.string.feature_files_tabs, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.archive_zip", R.string.feature_files_archive, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.archive_other", R.string.feature_files_archive_other, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("files.trash", R.string.feature_files_trash, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.bookmarks", R.string.feature_files_bookmarks, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("files.sd_saf", R.string.feature_files_sd, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("screen.home", R.string.nav_home, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("screen.assistant", R.string.nav_assistant, FeatureStatus.PLANNED, FeatureMode.ONLINE),
        Feature("screen.organizer", R.string.nav_organizer, FeatureStatus.PLANNED, FeatureMode.OFFLINE),
        Feature("screen.files", R.string.nav_files, FeatureStatus.IN_PROGRESS, FeatureMode.PERMISSION),
        Feature("screen.documents", R.string.nav_documents, FeatureStatus.PLANNED, FeatureMode.OFFLINE),
        Feature("screen.converter", R.string.nav_converter, FeatureStatus.PLANNED, FeatureMode.OFFLINE),
        Feature("screen.cloud", R.string.nav_cloud, FeatureStatus.PLANNED, FeatureMode.ONLINE),
        Feature("screen.accounts", R.string.nav_accounts, FeatureStatus.PLANNED, FeatureMode.ONLINE),
        Feature("screen.automation", R.string.nav_automation, FeatureStatus.PLANNED, FeatureMode.OFFLINE),
        Feature("screen.backup", R.string.nav_backup, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("screen.history", R.string.nav_history, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("screen.privacy", R.string.nav_privacy, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
        Feature("screen.settings", R.string.nav_settings, FeatureStatus.IN_PROGRESS, FeatureMode.OFFLINE),
    )

    fun countsByStatus(list: List<Feature> = features): Map<FeatureStatus, Int> =
        FeatureStatus.entries.associateWith { status -> list.count { it.status == status } }
}
