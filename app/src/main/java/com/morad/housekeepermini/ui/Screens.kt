package com.morad.housekeepermini.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.morad.housekeepermini.BuildConfig
import com.morad.housekeepermini.R
import com.morad.housekeepermini.engine.AppsAndPrivacyEngine
import com.morad.housekeepermini.engine.CloudflareVpnEngine
import com.morad.housekeepermini.engine.StorageScannerEngine
import com.morad.housekeepermini.model.NavTab
import com.morad.housekeepermini.model.StorageCategory
import com.morad.housekeepermini.model.UpdateState
import com.morad.housekeepermini.model.formatBytes
import com.morad.housekeepermini.model.formatLastUsed
import java.util.Locale
import kotlin.math.log10

@Composable
fun OverviewScreen(
    state: HousekeeperUiState,
    onRefresh: () -> Unit,
    onNavigate: (NavTab) -> Unit
) {
    val context = LocalContext.current
    val v = state.vitals
    var showReview by remember { mutableStateOf(false) }
    var mascotTapped by remember { mutableStateOf(false) }
    val mascotScale by animateFloatAsState(
        targetValue = if (mascotTapped) 1.09f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "MascotScale"
    )
    val animatedRamProgress by animateFloatAsState(
        targetValue = v.ramProgress,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "RamProgress"
    )
    val animatedStorageProgress by animateFloatAsState(
        targetValue = v.storageProgress,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "StorageProgress"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.mascot_octopus),
                            contentDescription = "Housekeeper Octopus",
                            modifier = Modifier
                                .size(54.dp)
                                .graphicsLayer(
                                    scaleX = mascotScale,
                                    scaleY = mascotScale,
                                    rotationZ = if (mascotTapped) -5f else 0f
                                )
                                .clickable { mascotTapped = !mascotTapped }
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = v.deviceName.ifBlank { "Android Device" },
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = buildString {
                                    append(v.androidVersion)
                                    if (v.isQuestOrVr) append(" • Meta Quest Mode")
                                    append(" • ${v.cpuAbi}")
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        FilledTonalButton(onClick = onRefresh) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Refresh")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Housekeeper Mini v${BuildConfig.VERSION_NAME} • Made by Morad",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = { showReview = !showReview },
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) { Text(if (showReview) "Hide checkup" else "Check my device") }
                androidx.compose.animation.AnimatedVisibility(visible = showReview) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(DeviceReview.storage(v.freeStorageBytes, v.totalStorageBytes))
                        if (v.totalRamBytes > 0) {
                            Text(DeviceReview.permissions(state.hasFullStorageAccess, state.hasUsageAccess))
                            if (!state.isScanningApps && state.apps.isNotEmpty()) {
                                Text("Apps flagged for permission review: ${state.privacyFindings.size}. A permission alone does not mean an app is harmful.")
                            }
                            OutlinedButton(onClick = { onNavigate(NavTab.PRIVACY) }) { Text("Review permissions") }
                            val model = DeviceReview.model(v.totalRamBytes, v.freeStorageBytes)
                            if (model != null) {
                                Text("Optional local chat in a separate GGUF app: $model, Q4_K_M. Mini cannot run this model itself.")
                                var failed by remember { mutableStateOf(false) }
                                OutlinedButton(onClick = {
                                    val page = android.net.Uri.parse("https://huggingface.co/bartowski/$model-GGUF/tree/main")
                                    failed = runCatching {
                                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, page))
                                    }.isFailure
                                }) { Text("See model downloads") }
                                if (failed) Text("No browser could open the download page.")
                            }
                        }
                    }
                }
            }
        }

        item {
            Card {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Memory, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Memory (RAM)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { animatedRamProgress },
                        modifier = Modifier.fillMaxWidth().height(10.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${formatBytes(context, v.availRamBytes)} free of ${formatBytes(context, v.totalRamBytes)}",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }

        item {
            Card {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Storage, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Internal Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { animatedStorageProgress },
                        modifier = Modifier.fillMaxWidth().height(10.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${formatBytes(context, v.freeStorageBytes)} free of ${formatBytes(context, v.totalStorageBytes)}",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { onNavigate(NavTab.STORAGE) }) {
                        Icon(Icons.Outlined.CleaningServices, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Review Clutter (${state.storageItems.size} found)")
                    }
                }
            }
        }

        item {
            Card {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Battery & Temperature", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val batText = if (v.batteryPercent >= 0) {
                        "${v.batteryPercent}%${if (v.isCharging) " (Charging)" else ""} • ${v.batteryTempC}°C • ${v.thermalLabel}"
                    } else {
                        "Thermal: ${v.thermalLabel}"
                    }
                    Text(batText, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalButton(
                    modifier = Modifier.weight(1f).height(52.dp),
                    onClick = { onNavigate(NavTab.APPS) }
                ) {
                    Text("Apps (${state.apps.size})")
                }
                FilledTonalButton(
                    modifier = Modifier.weight(1f).height(52.dp),
                    onClick = { onNavigate(NavTab.PRIVACY) }
                ) {
                    Text("Privacy (${state.privacyFindings.size})")
                }
                FilledTonalButton(
                    modifier = Modifier.weight(1f).height(52.dp),
                    onClick = { onNavigate(NavTab.NETWORK) }
                ) {
                    Text("Speed Test")
                }
            }
        }
    }
}

@Composable
fun StorageScreen(
    state: HousekeeperUiState,
    onScan: () -> Unit,
    onTogglePath: (String) -> Unit,
    onSelectSafe: () -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    val context = LocalContext.current
    var showConfirm by remember { mutableStateOf(false) }

    if (showConfirm) {
        val selectedBytes = state.storageItems
            .filter { it.path in state.selectedPaths }
            .sumOf { it.sizeBytes }
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Remove ${state.selectedPaths.size} file(s)?") },
            text = {
                Text("This will permanently remove ${formatBytes(context, selectedBytes)} of selected files. Everything else is left alone.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showConfirm = false
                        onDeleteSelected()
                    }
                ) {
                    Text("Remove Selected")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!state.hasFullStorageAccess) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Allow Storage Access to see all Downloads, APKs, and duplicates.",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { StorageScannerEngine.openStoragePermissionSettings(context) }) {
                            Text("Grant Storage Access")
                        }
                    }
                }
            }
        }

        item {
            val totalAppCache = state.apps.sumOf { it.cacheBytes }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Purgeable & Cached Storage",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append("Free now: ${formatBytes(context, state.vitals.freeStorageBytes)}")
                            if (totalAppCache > 0L) {
                                append(" • App caches: ${formatBytes(context, totalAppCache)}")
                            }
                            append(". Android & Meta Quest hold purgeable system and app caches safely managed by Storage Manager.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = { StorageScannerEngine.openSystemStorageManager(context) }
                    ) {
                        Text("Open Android Storage Manager")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(onClick = onScan, enabled = !state.isScanningStorage) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (state.isScanningStorage) "Scanning…" else "Scan")
                }
                OutlinedButton(onClick = onSelectSafe, enabled = state.storageItems.isNotEmpty()) {
                    Text("Select Safe")
                }
                if (state.selectedPaths.isNotEmpty()) {
                    TextButton(onClick = onClearSelection) { Text("Clear") }
                }
            }
        }

        if (state.selectedPaths.isNotEmpty()) {
            item {
                val totalSelected = state.storageItems
                    .filter { it.path in state.selectedPaths }
                    .sumOf { it.sizeBytes }
                Button(
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = { showConfirm = true }
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Remove ${state.selectedPaths.size} item(s) • ${formatBytes(context, totalSelected)}")
                }
            }
        }

        if (state.isScanningStorage) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        } else if (state.storageItems.isEmpty()) {
            item {
                Card {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Storage looks tidy!", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("No leftover APKs, duplicates, or oversized clutter were found.")
                    }
                }
            }
        } else {
            for (category in StorageCategory.entries) {
                val group = state.storageItems.filter { it.category == category }
                if (group.isEmpty()) continue
                item {
                    Text(
                        text = "${category.title} (${group.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    Text(
                        text = category.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(group, key = { it.path }) { item ->
                    val checked = item.path in state.selectedPaths
                    Card(onClick = { onTogglePath(item.path) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { onTogglePath(item.path) })
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text(
                                    "${formatBytes(context, item.sizeBytes)} • ${item.detail}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppsScreen(
    state: HousekeeperUiState,
    onRefresh: () -> Unit,
    onBackupApk: (com.morad.housekeepermini.model.AppEntry) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var unusedOnly by remember { mutableStateOf(false) }

    val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
    val now = remember(state.apps) { System.currentTimeMillis() }
    val filteredApps = remember(state.apps, searchQuery, unusedOnly) {
        state.apps.filter { app ->
            val matchesQuery = searchQuery.isBlank() ||
                app.label.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true)
            val matchesUnused = !unusedOnly ||
                (app.lastUsedMs > 0L && (now - app.lastUsedMs) >= thirtyDaysMs)
            matchesQuery && matchesUnused
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!state.hasUsageAccess) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Grant Usage Access to see app cache sizes and last-used dates.",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { AppsAndPrivacyEngine.openUsageAccessSettings(context) }) {
                            Text("Enable Usage Access")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Installed Apps (${filteredApps.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalButton(onClick = onRefresh, enabled = !state.isScanningApps) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Refresh")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search apps") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (state.hasUsageAccess) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !unusedOnly,
                        onClick = { unusedOnly = false },
                        label = { Text("All") }
                    )
                    FilterChip(
                        selected = unusedOnly,
                        onClick = { unusedOnly = true },
                        label = { Text("Unused 30d+") }
                    )
                }
            }
        }

        items(filteredApps, key = { it.packageName }) { app ->
            Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${formatBytes(context, app.totalBytes)} total" +
                                    if (app.cacheBytes > 0) " (${formatBytes(context, app.cacheBytes)} cache)" else "",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "${formatLastUsed(app.lastUsedMs)} • v${app.versionName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { AppsAndPrivacyEngine.openAppDetails(context, app.packageName) }) {
                            Text("Storage")
                        }
                        OutlinedButton(onClick = { onBackupApk(app) }) {
                            Icon(Icons.Outlined.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Backup")
                        }
                        Button(
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = androidx.compose.ui.graphics.Color.White
                            ),
                            onClick = { AppsAndPrivacyEngine.requestUninstall(context, app.packageName) }
                        ) {
                            Text("Uninstall")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacyScreen(
    state: HousekeeperUiState,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Privacy Doctor", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "Apps holding sensitive permissions (Camera, Mic, Location, Installs).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = onRefresh) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Audit")
                }
            }
        }

        if (state.privacyFindings.isEmpty()) {
            item {
                Card {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Icon(Icons.Outlined.Security, contentDescription = null)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No user apps hold sensitive permissions right now.")
                    }
                }
            }
        } else {
            items(state.privacyFindings, key = { it.packageName }) { finding ->
                Card {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(finding.appLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(finding.summary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(onClick = { AppsAndPrivacyEngine.openAppDetails(context, finding.packageName) }) {
                            Text("Review")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NetworkScreen(
    state: HousekeeperUiState,
    onRunSpeedTest: () -> Unit,
    onCustomHostChange: (String) -> Unit,
    onRunSweep: () -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: (String) -> Unit,
    onAddTrackedApp: (String, String) -> Unit,
    onRemoveTrackedApp: (String) -> Unit,
    onCheckAllTrackedApps: () -> Unit,
    onCfTokenChange: (String) -> Unit,
    onVerifyCfToken: () -> Unit,
    onForgetCfToken: () -> Unit,
    onDeleteCfWorker: (String) -> Unit,
    onCfWorkerHostChange: (String) -> Unit,
    onRegenerateCfUuid: () -> Unit,
    onScanCleanIps: () -> Unit,
    onWarpEndpointChange: (String) -> Unit,
    onWarpHeavyJunkChange: (Boolean) -> Unit,
    onGenerateWarp: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var cfSubTab by remember { mutableStateOf(0) } // 0 = AmneziaWG WARP, 1 = Token & Clean IPs
    var showAddRepoDialog by remember { mutableStateOf(false) }
    var repoInput by remember { mutableStateOf("") }
    var packageInput by remember { mutableStateOf("") }

    if (showAddRepoDialog) {
        AlertDialog(
            onDismissRequest = { showAddRepoDialog = false },
            title = { Text("Add GitHub App") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Paste any GitHub repo that publishes APK releases (Obtainium-style).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        label = { Text("GitHub URL or owner/repo") },
                        placeholder = { Text("ImranR98/Obtainium") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = packageInput,
                        onValueChange = { packageInput = it },
                        label = { Text("Package ID (optional, for version check)") },
                        placeholder = { Text("dev.imranr.obtainium") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddTrackedApp(repoInput, packageInput)
                    repoInput = ""
                    packageInput = ""
                    showAddRepoDialog = false
                }) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddRepoDialog = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Security, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Cloudflare Clean VPN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Free AmneziaWG WARP configs or Clean Cloudflare IP VLESS scanner",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = cfSubTab == 0,
                            onClick = { cfSubTab = 0 },
                            label = { Text("AmneziaWG WARP (Free)") }
                        )
                        FilterChip(
                            selected = cfSubTab == 1,
                            onClick = { cfSubTab = 1 },
                            label = { Text("Token & Clean IPs") }
                        )
                    }

                    AnimatedContent(
                        targetState = cfSubTab,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(180)).togetherWith(fadeOut(animationSpec = tween(130)))
                        },
                        label = "CfVpnModeTransition"
                    ) { activeTab ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (activeTab == 0) {
                        Text(
                            "No Cloudflare account or token needed — zero Worker abuse-flag risk. Generates fresh Curve25519 keys, registers with WARP, and adds AmneziaWG junk packets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !state.warpHeavyJunk,
                                onClick = { onWarpHeavyJunkChange(false) },
                                label = { Text("Light Junk") }
                            )
                            FilterChip(
                                selected = state.warpHeavyJunk,
                                onClick = { onWarpHeavyJunkChange(true) },
                                label = { Text("Heavy Junk") }
                            )
                            OutlinedButton(onClick = {
                                val list = CloudflareVpnEngine.warpEndpoints
                                val nextIdx = (list.indexOf(state.warpEndpoint) + 1) % list.size
                                onWarpEndpointChange(list[nextIdx])
                            }) {
                                Text("Next IP")
                            }
                        }
                        Text(
                            "Endpoint: ${state.warpEndpoint}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onGenerateWarp,
                            enabled = !state.warpIsGenerating,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (state.warpIsGenerating) "Generating & Registering…" else "Generate Fresh WARP Config")
                        }
                        if (state.warpStatus.isNotBlank()) {
                            Text(state.warpStatus, style = MaterialTheme.typography.bodySmall)
                        }
                        if (state.warpConfigText.isNotBlank()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        CloudflareVpnEngine.copyToClipboard(context, "AmneziaWG WARP", state.warpConfigText)
                                        onNotify("Copied AmneziaWG WARP config. Paste into AmneziaVPN.")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Copy Config")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        CloudflareVpnEngine.shareText(context, "AmneziaWG WARP Config", state.warpConfigText)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Share to VPN App")
                                }
                            }
                        }
                    } else {
                        Text(
                            "1. Tap Open Token Page → Create Token → 'Edit Cloudflare Workers' template.\n2. Paste token below and tap Verify.\n3. Turn VPN off and scan Clean IPs on your mobile data or Wi-Fi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = state.cfTokenInput,
                            onValueChange = onCfTokenChange,
                            label = { Text("Cloudflare API Token (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { uriHandler.openUri("https://dash.cloudflare.com/profile/api-tokens") }) {
                                Text("Open Token Page")
                            }
                            Button(
                                onClick = onVerifyCfToken,
                                enabled = !state.cfIsVerifying
                            ) {
                                Text(if (state.cfIsVerifying) "Checking…" else "Verify")
                            }
                            if (state.cfHasSavedToken) {
                                TextButton(onClick = onForgetCfToken) {
                                    Text("Forget", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }

                        state.cfAccount?.let { acc ->
                            Text(
                                "Connected: ${acc.accountName}" + (acc.subdomain?.let { " ($it.workers.dev)" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            acc.workers.take(5).forEach { w ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(w, style = MaterialTheme.typography.bodySmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (!acc.subdomain.isNullOrBlank()) {
                                            TextButton(onClick = { onCfWorkerHostChange("$w.${acc.subdomain}.workers.dev") }) {
                                                Text("Use")
                                            }
                                        }
                                        TextButton(onClick = { onDeleteCfWorker(w) }) {
                                            Text("Delete", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = state.cfWorkerHost,
                            onValueChange = onCfWorkerHostChange,
                            label = { Text("Worker / Pages Hostname") },
                            placeholder = { Text("my-notes-42.example.workers.dev") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "UUID: ${state.cfWorkerUuid.take(18)}…",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = onRegenerateCfUuid) {
                                Text("New UUID")
                            }
                        }

                        Button(
                            onClick = onScanCleanIps,
                            enabled = !state.cfIsScanningIps,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (state.cfIsScanningIps) "Scanning Clean IPs…" else "Scan Clean Cloudflare IPs (VPN Off)")
                        }

                        if (state.cfScanStatus.isNotBlank()) {
                            Text(state.cfScanStatus, style = MaterialTheme.typography.bodySmall)
                        }

                        if (state.cfCleanIps.isNotEmpty()) {
                            val hasHost = state.cfWorkerHost.isNotBlank()
                            state.cfCleanIps.take(8).forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.ip, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${item.latencyMs} ms • ${item.qualityLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilledTonalButton(onClick = {
                                            if (hasHost) {
                                                val link = CloudflareVpnEngine.buildVlessLink(
                                                    state.cfWorkerHost, state.cfWorkerUuid, item.ip, 443, "HK-${item.ip}-${item.latencyMs}ms"
                                                )
                                                CloudflareVpnEngine.copyToClipboard(context, "VLESS", link)
                                                onNotify("Copied VLESS link for ${item.ip}.")
                                            } else {
                                                CloudflareVpnEngine.copyToClipboard(context, "Clean IP", item.ip)
                                                onNotify("Copied clean IP ${item.ip}.")
                                            }
                                        }) {
                                            Text(if (hasHost) "Copy VLESS" else "Copy IP")
                                        }
                                        if (hasHost) {
                                            OutlinedButton(onClick = {
                                                val link = CloudflareVpnEngine.buildVlessLink(
                                                    state.cfWorkerHost, state.cfWorkerUuid, item.ip, 443, "HK-${item.ip}-${item.latencyMs}ms"
                                                )
                                                CloudflareVpnEngine.shareText(context, "VLESS Config (${item.ip})", link)
                                            }) {
                                                Text("Share")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                    }
                }
            }
        }

        item {
            val gaugeMbps = state.liveDownloadMbps ?: state.latestSpeedTest?.downloadMbps ?: 0.0
            Card {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Speed, contentDescription = null)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Speed Test", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    state.speedTestPhase,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = onRunSpeedTest,
                            enabled = !state.isRunningSpeedTest
                        ) {
                            Text(if (state.isRunningSpeedTest) "Testing…" else "Run Speed Test")
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        SpeedArcGauge(
                            mbps = gaugeMbps,
                            modifier = Modifier.size(128.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "↓ Download: ${formatMbps(state.liveDownloadMbps ?: state.latestSpeedTest?.downloadMbps)}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "↑ Upload: ${formatMbps(state.liveUploadMbps ?: state.latestSpeedTest?.uploadMbps)}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            val pingVal = state.livePingMs ?: state.latestSpeedTest?.pingMs
                            val jitterVal = state.liveJitterMs ?: state.latestSpeedTest?.jitterMs
                            Text(
                                text = "Ping: ${pingVal?.let { String.format(Locale.US, "%.0f ms", it) } ?: "—"}" +
                                    (jitterVal?.let { String.format(Locale.US, " • Jitter: %.1f ms", it) } ?: ""),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val latest = state.latestSpeedTest
                    if (latest != null && !state.isRunningSpeedTest) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = latest.verdictTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (latest.error == null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = latest.verdictDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            Card {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.NetworkCheck, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Connection & Route Check", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Tests DNS, web access, and nearby Surfshark servers without touching your active VPN.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Network: ${state.networkSummary.transportLabel} • IP: ${state.networkSummary.localIp}")
                    Text("DNS: ${state.networkSummary.dnsServers}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val installedVpns = state.detectedVpnClients.filter { it.installed }
                    if (installedVpns.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Detected VPNs: " + installedVpns.joinToString(" · ") {
                                if (it.versionName.isNotBlank()) "${it.displayName} v${it.versionName}" else it.displayName
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.customLanHost,
                        onValueChange = onCustomHostChange,
                        label = { Text("Optional LAN Host (e.g. PS5 or Mac MLX)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onRunSweep,
                        enabled = !state.isProbingRoutes,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(if (state.isProbingRoutes) "Checking Routes…" else "Run Route Check")
                    }
                }
            }
        }

        items(state.routeResults, key = { it.name + it.target }) { probe ->
            Card {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(probe.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(probe.target, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = if (probe.reachable) probe.detail else "Blocked / Offline",
                        color = if (probe.reachable) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.SystemUpdate, contentDescription = null)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("App & Self-Updater", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Housekeeper Mini v${BuildConfig.VERSION_NAME} • Made by Morad",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { showAddRepoDialog = true }) {
                                Text("+ Add")
                            }
                            FilledTonalButton(onClick = onCheckAllTrackedApps, enabled = !state.isCheckingTrackedApps) {
                                Text(if (state.isCheckingTrackedApps) "Checking…" else "Check All")
                            }
                        }
                    }

                    when (val u = state.updateState) {
                        is UpdateState.Downloading -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(progress = { u.progress / 100f }, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Downloading APK… ${u.progress}%", style = MaterialTheme.typography.bodySmall)
                        }
                        is UpdateState.Error -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(u.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        else -> Unit
                    }
                }
            }
        }

        items(state.trackedApps, key = { it.repo }) { app ->
            Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(app.repo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(app.statusText, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (app.apkUrl.isNotEmpty() || !app.isBuiltIn) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (app.apkUrl.isNotEmpty()) {
                                Button(onClick = { onInstallUpdate(app.apkUrl) }) {
                                    Text(if (app.hasUpdate) "Update v${app.latestVersion}" else "Install v${app.latestVersion}")
                                }
                            }
                            if (!app.isBuiltIn) {
                                TextButton(onClick = { onRemoveTrackedApp(app.repo) }) {
                                    Text("Remove", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            val uriHandler = LocalUriHandler.current
            val otherApps = remember {
                listOf(
                    "Housekeeper — macOS" to "https://github.com/aghamorad/Housekeeper",
                    "Bookbind — macOS & Web" to "https://github.com/aghamorad/bookbind",
                    "RouteSweep — macOS" to "https://github.com/aghamorad/routesweep",
                    "MediaDock9 — macOS" to "https://github.com/aghamorad/MediaDock9",
                    "Virastar — Web, macOS & iOS" to "https://github.com/aghamorad/virastar",
                    "Jeopardy (Iranian Edition) — Web, macOS, iOS & Android" to "https://github.com/aghamorad/jeopardy-iranian-edition"
                )
            }
            Card {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("More Apps by Morad", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Explore our other open-source apps on GitHub.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    for ((label, url) in otherApps) {
                        TextButton(
                            onClick = {
                                try {
                                    uriHandler.openUri(url)
                                } catch (_: Exception) {
                                    // Safe on devices without a browser intent handler
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(label)
                        }
                    }
                }
            }
        }
    }
}

private fun formatMbps(value: Double?): String {
    if (value == null) return "—"
    return if (value >= 100.0) {
        String.format(Locale.US, "%.0f Mbps", value)
    } else {
        String.format(Locale.US, "%.1f Mbps", value)
    }
}

@Composable
private fun SpeedArcGauge(
    mbps: Double,
    modifier: Modifier = Modifier
) {
    val targetFraction = if (mbps <= 0.0) {
        0f
    } else {
        val capped = mbps.coerceAtMost(1000.0)
        (log10(1.0 + capped) / log10(1001.0)).toFloat().coerceIn(0f, 1f)
    }
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "SpeedGaugeSweep"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeColor = MaterialTheme.colorScheme.primary

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val stroke = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                style = stroke
            )
            drawArc(
                color = activeColor,
                startAngle = 140f,
                sweepAngle = 260f * animatedFraction,
                useCenter = false,
                style = stroke
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (mbps > 0.0) {
                    if (mbps >= 100.0) String.format(Locale.US, "%.0f", mbps)
                    else String.format(Locale.US, "%.1f", mbps)
                } else "—",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Mbps",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
