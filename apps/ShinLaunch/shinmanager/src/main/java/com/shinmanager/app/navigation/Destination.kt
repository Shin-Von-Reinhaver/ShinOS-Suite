package com.shinmanager.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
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
    Assistant("assistant", R.string.nav_assistant, Icons.Filled.Face),
    Organizer("organizer", R.string.nav_organizer, Icons.Filled.List),
    Files("files", R.string.nav_files, Icons.Filled.Place, implemented = true),
    Documents("documents", R.string.nav_documents, Icons.Filled.Create),
    Converter("converter", R.string.nav_converter, Icons.Filled.Refresh),
    Cloud("cloud", R.string.nav_cloud, Icons.Filled.Share),
    Accounts("accounts", R.string.nav_accounts, Icons.Filled.AccountCircle),
    Automation("automation", R.string.nav_automation, Icons.Filled.PlayArrow),
    Backup("backup", R.string.nav_backup, Icons.Filled.CheckCircle, implemented = true),
    History("history", R.string.nav_history, Icons.Filled.DateRange, implemented = true),
    Privacy("privacy", R.string.nav_privacy, Icons.Filled.Lock, implemented = true),
    Settings("settings", R.string.nav_settings, Icons.Filled.Settings, implemented = true),
}
