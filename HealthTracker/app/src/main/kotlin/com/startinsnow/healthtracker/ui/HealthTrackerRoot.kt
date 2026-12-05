package com.startinsnow.healthtracker.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.startinsnow.healthtracker.cloud.CloudSync
import com.startinsnow.healthtracker.data.prefs.UserSettingsRepository
import com.startinsnow.healthtracker.data.repository.HealthRecordRepository
import com.startinsnow.healthtracker.update.UpdateNav

private const val ROUTE_OVERVIEW = "overview"
private const val ROUTE_RECORDS = "records"
private const val ROUTE_SETTINGS = "settings"

private data class NavTab(val route: String, val label: String, val selectedIcon: ImageVector, val unselectedIcon: ImageVector)

@Composable
fun HealthTrackerRoot(records: HealthRecordRepository, settings: UserSettingsRepository, cloud: CloudSync) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination

    // 從「新版本已下載」的通知進來：切到設定頁（設定頁會再切到「關於」）
    LaunchedEffect(UpdateNav.openUpdate) {
        if (UpdateNav.openUpdate) {
            nav.navigate(ROUTE_SETTINGS) {
                launchSingleTop = true
                restoreState = true
                popUpTo(ROUTE_OVERVIEW) { saveState = true }
            }
        }
    }

    val tabs = listOf(
        NavTab(ROUTE_OVERVIEW, "總覽", Icons.Filled.Home, Icons.Outlined.Home),
        NavTab(ROUTE_RECORDS, "紀錄", Icons.AutoMirrored.Filled.List, Icons.AutoMirrored.Outlined.List),
        NavTab(ROUTE_SETTINGS, "設定", Icons.Filled.Settings, Icons.Outlined.Settings),
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    tabs.forEach { tab ->
                        val selected = current?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                nav.navigate(tab.route) {
                                    launchSingleTop = true
                                    restoreState = true
                                    popUpTo(ROUTE_OVERVIEW) { saveState = true }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = ROUTE_OVERVIEW,
            modifier = Modifier.padding(padding),
            enterTransition = { fadeIn(animationSpec = tween(180)) },
            exitTransition = { fadeOut(animationSpec = tween(140)) },
        ) {
            composable(ROUTE_OVERVIEW) {
                OverviewScreen(records, cloud, settings, onSeeAll = {
                    nav.navigate(ROUTE_RECORDS) {
                        launchSingleTop = true
                        restoreState = true
                        popUpTo(ROUTE_OVERVIEW) { saveState = true }
                    }
                })
            }
            composable(ROUTE_RECORDS) { RecordsScreen(records, settings) }
            composable(ROUTE_SETTINGS) { SettingsScreen(settings, records, cloud) }
        }
    }
}
