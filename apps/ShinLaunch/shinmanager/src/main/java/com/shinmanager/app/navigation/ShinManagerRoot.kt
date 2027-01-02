package com.shinmanager.app.navigation

import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import com.shinmanager.app.feature.converter.ConverterScreen
import com.shinmanager.app.feature.documents.DocumentsScreen
import com.shinmanager.app.feature.organizer.OrganizerScreen
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.shinmanager.app.R
import com.shinmanager.app.ui.home.Accents
import com.shinmanager.app.ui.home.Dashboard
import com.shinmanager.app.ui.home.UiPrefs
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.shinmanager.app.core.designsystem.ShinManagerTheme
import com.shinmanager.app.feature.files.FilesScreen
import com.shinmanager.app.feature.system.BackupScreen
import com.shinmanager.app.feature.system.HistoryScreen
import com.shinmanager.app.feature.system.PrivacyScreen
import com.shinmanager.app.ui.planned.PlannedScreen
import com.shinmanager.app.ui.settings.SettingsScreen
import com.shinmanager.app.ui.settings.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShinManagerRoot(settingsViewModel: SettingsViewModel = hiltViewModel()) {
    val themeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()

    ShinManagerTheme(mode = themeMode) {
        val context = LocalContext.current
        var prefs by remember { mutableStateOf(UiPrefs.load(context)) }
        val base = MaterialTheme.colorScheme
        val scheme = Accents[prefs.accent]?.let { base.copy(primary = it, onPrimary = Color.White) } ?: base
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = Shapes(
            small = RoundedCornerShape((prefs.corner / 2).dp),
            medium = RoundedCornerShape(prefs.corner.dp),
            large = RoundedCornerShape(prefs.corner.dp),
        )) {
        // Izin penyimpanan tidak diminta saat workspace dibuka.
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        val currentTitle = Destination.entries.firstOrNull { it.route == currentRoute }?.titleRes
            ?: R.string.app_name

        fun navigateTo(destination: Destination) {
            navController.navigate(destination.route) {
                popUpTo(Destination.Home.route) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = { TopAppBar(title = { Text(stringResource(currentTitle)) }) },
            bottomBar = {
                NavigationBar {
                    listOf(Destination.Home, Destination.Files, Destination.History, Destination.Settings).forEach { d ->
                        NavigationBarItem(
                            selected = currentRoute == d.route,
                            onClick = { navigateTo(d) },
                            icon = { Icon(d.icon, contentDescription = stringResource(d.titleRes)) },
                            label = if (prefs.labels) ({ Text(stringResource(d.titleRes), maxLines = 1) }) else null,
                        )
                    }
                }
            },
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = Destination.Home.route,
                modifier = Modifier.padding(padding),
            ) {
                Destination.entries.forEach { destination ->
                    composable(destination.route) {
                        when (destination) {
                            Destination.Home -> Dashboard(
                                prefs = prefs,
                                onPrefs = { prefs = it; it.save(context) },
                                onNavigate = ::navigateTo,
                            )
                            Destination.Files -> FilesScreen()
                            Destination.Organizer -> OrganizerScreen()
                            Destination.Documents -> DocumentsScreen()
                            Destination.Converter -> ConverterScreen()
                            Destination.History -> HistoryScreen()
                            Destination.Backup -> BackupScreen()
                            Destination.Privacy -> PrivacyScreen()
                            Destination.Settings -> SettingsScreen()
                            else -> PlannedScreen(titleRes = destination.titleRes)
                        }
                    }
                }
            }
        }
    }
        }
}
