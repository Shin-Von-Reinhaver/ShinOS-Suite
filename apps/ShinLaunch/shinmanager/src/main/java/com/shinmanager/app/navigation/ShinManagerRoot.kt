package com.shinmanager.app.navigation

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import com.shinmanager.app.feature.converter.ConverterScreen
import com.shinmanager.app.feature.documents.DocumentsScreen
import com.shinmanager.app.feature.organizer.OrganizerScreen
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.shinmanager.app.R
import com.shinmanager.app.core.designsystem.ShinManagerTheme
import com.shinmanager.app.feature.files.FilesScreen
import com.shinmanager.app.feature.system.BackupScreen
import com.shinmanager.app.feature.system.HistoryScreen
import com.shinmanager.app.feature.system.PrivacyScreen
import com.shinmanager.app.ui.home.HomeScreen
import com.shinmanager.app.ui.planned.PlannedScreen
import com.shinmanager.app.ui.settings.SettingsScreen
import com.shinmanager.app.ui.settings.SettingsViewModel
import kotlinx.coroutines.launch

private val DrawerGroups = listOf(
    R.string.nav_group_main to
        listOf(Destination.Home, Destination.Files, Destination.Organizer, Destination.Documents, Destination.Converter),
    R.string.nav_group_data to
        listOf(Destination.Backup, Destination.History, Destination.Privacy, Destination.Settings),
    R.string.nav_group_soon to Destination.entries.filterNot { it.implemented },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShinManagerRoot(settingsViewModel: SettingsViewModel = hiltViewModel()) {
    val themeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()

    ShinManagerTheme(mode = themeMode) {
        // Izin penyimpanan tidak diminta saat workspace dibuka; fitur lain tetap dapat digunakan.
        val navController = rememberNavController()
        val drawerState = rememberDrawerState(DrawerValue.Closed)
        val scope = rememberCoroutineScope()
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

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
                        )
                        DrawerGroups.forEach { (title, destinations) ->
                            Text(
                                stringResource(title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 28.dp, top = 16.dp, bottom = 4.dp),
                            )
                            destinations.forEach { destination ->
                                NavigationDrawerItem(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    label = { Text(stringResource(destination.titleRes)) },
                                    icon = { Icon(destination.icon, contentDescription = null) },
                                    selected = currentRoute == destination.route,
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        navController.navigate(destination.route) {
                                            popUpTo(Destination.Home.route)
                                            launchSingleTop = true
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            },
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                stringResource(currentTitle),
                                style = MaterialTheme.typography.titleLarge,
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(
                                    Icons.Filled.Menu,
                                    contentDescription = stringResource(R.string.drawer_open),
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    )
                },
                bottomBar = {
                    NavigationBar(
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                        ),
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp,
                    ) {
                        listOf(
                            Destination.Home,
                            Destination.Files,
                            Destination.Backup,
                            Destination.History,
                            Destination.Settings,
                        ).forEach { destination ->
                            NavigationBarItem(
                                selected = currentRoute == destination.route,
                                onClick = { navigateTo(destination) },
                                icon = { Icon(destination.icon, contentDescription = null) },
                                label = {
                                    Text(
                                        stringResource(destination.titleRes),
                                        maxLines = 1,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                ),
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
                                Destination.Home -> HomeScreen(onNavigate = ::navigateTo)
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
