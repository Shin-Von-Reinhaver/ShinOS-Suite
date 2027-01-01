package com.shinmanager.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.ui.graphics.vector.ImageVector
import com.shinmanager.app.R

/** Destinasi navigasi ShinManager. Rute yang belum tersedia memakai PlannedScreen secara eksplisit. */
enum class Destination(
    val route: String,
    @StringRes val titleRes: Int,
    val icon: ImageVector,
    val implemented: Boolean = false,
) {
    Home("home", R.string.nav_home, Icons.Filled.Home, implemented = true),
    Assistant("assistant", R.string.nav_assistant, Icons.Filled.AutoAwesome),
    Organizer("organizer", R.string.nav_organizer, Icons.Filled.AutoFixHigh, implemented = true),
    Files("files", R.string.nav_files, Icons.Filled.Folder, implemented = true),
    Documents("documents", R.string.nav_documents, Icons.Filled.Description, implemented = true),
    Converter("converter", R.string.nav_converter, Icons.Filled.Transform, implemented = true),
    Cloud("cloud", R.string.nav_cloud, Icons.Filled.Cloud),
    Accounts("accounts", R.string.nav_accounts, Icons.Filled.AccountCircle),
    Automation("automation", R.string.nav_automation, Icons.Filled.Schedule),
    Backup("backup", R.string.nav_backup, Icons.Filled.Backup, implemented = true),
    History("history", R.string.nav_history, Icons.Filled.History, implemented = true),
    Privacy("privacy", R.string.nav_privacy, Icons.Filled.Lock, implemented = true),
    Settings("settings", R.string.nav_settings, Icons.Filled.Settings, implemented = true),
}
