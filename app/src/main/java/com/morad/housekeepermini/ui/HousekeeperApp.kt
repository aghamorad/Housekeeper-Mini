package com.morad.housekeepermini.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.morad.housekeepermini.R
import com.morad.housekeepermini.model.NavTab
import com.morad.housekeepermini.model.UpdateState

@Composable
fun HousekeeperApp(vm: HousekeeperViewModel = viewModel()) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var dismissedUpdateVersion by remember { mutableStateOf<String?>(null) }

    val availableUpdate = state.updateState as? UpdateState.Available
    if (availableUpdate != null && dismissedUpdateVersion != availableUpdate.version) {
        AlertDialog(
            onDismissRequest = { dismissedUpdateVersion = availableUpdate.version },
            title = { Text("Update Available (${availableUpdate.version})") },
            text = {
                Text(
                    availableUpdate.notes.ifBlank {
                        "A newer version of Housekeeper Mini is ready to download and install."
                    }.take(360)
                )
            },
            confirmButton = {
                Button(enabled = !updateBusy(state), onClick = {
                    dismissedUpdateVersion = availableUpdate.version
                    vm.installSelfUpdate(availableUpdate)
                }) {
                    Text("Update Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { dismissedUpdateVersion = availableUpdate.version }) {
                    Text("Later")
                }
            }
        )
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshVitals()
    }

    LaunchedEffect(state.statusBanner) {
        val msg = state.statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearBanner()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        NavTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = state.selectedTab == tab,
                                onClick = { vm.selectTab(tab) },
                                icon = { Icon(iconFor(tab), contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        Spacer(modifier = Modifier.padding(top = 12.dp))
                        Image(
                            painter = painterResource(id = R.drawable.mascot_octopus),
                            contentDescription = "Housekeeper Octopus",
                            modifier = Modifier
                                .size(40.dp)
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 8.dp)
                        )
                        NavTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = state.selectedTab == tab,
                                onClick = { vm.selectTab(tab) },
                                icon = { Icon(iconFor(tab), contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(horizontal = 6.dp, vertical = 10.dp)
                                .alpha(0.30f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.benign_monster_octopus),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(width = 10.dp, height = 9.dp)
                            )
                            Text(
                                text = "Made by Morad",
                                fontSize = 7.5.sp,
                                lineHeight = 9.sp,
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = state.selectedTab,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(210)) +
                                slideInVertically(animationSpec = tween(210)) { it / 28 })
                                .togetherWith(fadeOut(animationSpec = tween(150)))
                        },
                        label = "HousekeeperTabTransition"
                    ) { tab ->
                        when (tab) {
                            NavTab.OVERVIEW -> OverviewScreen(
                                state = state,
                                onRefresh = vm::refreshVitals,
                                onNavigate = vm::selectTab
                            )
                            NavTab.STORAGE -> StorageScreen(
                                state = state,
                                onScan = vm::scanStorage,
                                onTogglePath = vm::togglePathSelection,
                                onSelectSafe = vm::selectSafeLeftovers,
                                onClearSelection = vm::clearStorageSelection,
                                onDeleteSelected = vm::deleteSelectedStorageItems
                            )
                            NavTab.APPS -> AppsScreen(
                                state = state,
                                onRefresh = vm::scanApps,
                                onBackupApk = vm::backupApk
                            )
                            NavTab.PRIVACY -> PrivacyScreen(
                                state = state,
                                onRefresh = vm::scanApps
                            )
                            NavTab.NETWORK -> NetworkScreen(
                                state = state,
                                onRunSpeedTest = vm::runSpeedTest,
                                onCustomHostChange = vm::setCustomLanHost,
                                onRunSweep = vm::runRouteSweep,
                                onSurfsharkRegionChange = vm::setSurfsharkRegion,
                                onSurfsharkPortModeChange = vm::setSurfsharkPortMode,
                                onRunSurfsharkSweep = vm::runSurfsharkSweep,
                                onCancelSurfsharkSweep = vm::cancelSurfsharkSweep,
                                onRefreshSurfsharkClusters = vm::refreshSurfsharkClusters,
                                onCheckUpdates = vm::checkForUpdates,
                                onInstallUpdate = vm::installTrackedUpdate,
                                onAddTrackedApp = vm::addTrackedApp,
                                onRemoveTrackedApp = vm::removeTrackedApp,
                                onCheckAllTrackedApps = vm::checkAllTrackedApps,
                                onCfTokenChange = vm::setCfToken,
                                onVerifyCfToken = vm::verifyCfToken,
                                onForgetCfToken = vm::forgetCfToken,
                                onDeleteCfWorker = vm::deleteCfWorker,
                                onCfWorkerHostChange = vm::setCfWorkerHost,
                                onRegenerateCfUuid = vm::regenerateCfUuid,
                                onScanCleanIps = vm::scanCleanIps,
                                onWarpEndpointChange = vm::setWarpEndpoint,
                                onWarpHeavyJunkChange = vm::setWarpHeavyJunk,
                                onGenerateWarp = vm::generateWarpConfig,
                                onNotify = vm::showBanner
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun iconFor(tab: NavTab): ImageVector = when (tab) {
    NavTab.OVERVIEW -> Icons.Outlined.Home
    NavTab.STORAGE -> Icons.Outlined.Storage
    NavTab.APPS -> Icons.Outlined.Apps
    NavTab.PRIVACY -> Icons.Outlined.Security
    NavTab.NETWORK -> Icons.Outlined.NetworkCheck
}
