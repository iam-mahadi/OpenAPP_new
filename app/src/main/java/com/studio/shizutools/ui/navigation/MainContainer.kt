package com.studio.shizutools.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.studio.shizutools.ui.apps.AppsScreen
import com.studio.shizutools.ui.apps.AppsViewModel
import com.studio.shizutools.ui.home.HomeScreen
import com.studio.shizutools.ui.home.HomeViewModel
import com.studio.shizutools.ui.settings.SettingsScreen
import com.studio.shizutools.ui.settings.SettingsViewModel
import kotlinx.coroutines.launch

object NavRoutes {
    const val HOME = "home"
    const val APPS = "apps"
    const val SETTINGS = "settings"
}

@Composable
fun MainContainer(
    homeViewModel: HomeViewModel,
    appsViewModel: AppsViewModel,
    settingsViewModel: SettingsViewModel
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    val coroutineScope = rememberCoroutineScope()
    var isSettingsOpen by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!isSettingsOpen) {
                NavigationBar {
                    NavigationBarItem(
                        selected = pagerState.currentPage == 0,
                        onClick = {
                            coroutineScope.launch { pagerState.animateScrollToPage(0) }
                        },
                        icon = {
                            Icon(
                                imageVector = if (pagerState.currentPage == 0) Icons.Filled.Home else Icons.Outlined.Home,
                                contentDescription = "Home"
                            )
                        },
                        label = { Text("Dashboard") },
                        modifier = Modifier.testTag("nav_item_home")
                    )

                    NavigationBarItem(
                        selected = pagerState.currentPage == 1,
                        onClick = {
                            coroutineScope.launch { pagerState.animateScrollToPage(1) }
                        },
                        icon = {
                            Icon(
                                imageVector = if (pagerState.currentPage == 1) Icons.Filled.Apps else Icons.Outlined.Apps,
                                contentDescription = "Apps"
                            )
                        },
                        label = { Text("App Manager") },
                        modifier = Modifier.testTag("nav_item_apps")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            if (isSettingsOpen) {
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onNavigateBack = { isSettingsOpen = false }
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = true,
                    beyondViewportPageCount = 0,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        0 -> HomeScreen(
                            viewModel = homeViewModel,
                            onNavigateToApps = {
                                coroutineScope.launch { pagerState.animateScrollToPage(1) }
                            },
                            onNavigateToSettings = { isSettingsOpen = true }
                        )
                        1 -> AppsScreen(
                            viewModel = appsViewModel
                        )
                    }
                }
            }
        }
    }
}
