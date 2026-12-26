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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.morad.housekeepermini.BuildConfig
import com.morad.housekeepermini.R
import com.morad.housekeepermini.engine.AppsAndPrivacyEngine
import com.morad.housekeepermini.engine.CloudflareVpnEngine
import com.morad.housekeepermini.engine.StorageScannerEngine
import com.morad.housekeepermini.model.StorageItem
import com.morad.housekeepermini.model.NavTab
import com.morad.housekeepermini.model.RouteVerdict
import com.morad.housekeepermini.model.TrackedRepoApp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.morad.housekeepermini.model.SurfsharkPortMode
import com.morad.housekeepermini.model.SurfsharkRegion
import com.morad.housekeepermini.model.UpdateState
import com.morad.housekeepermini.model.formatBytes
import com.morad.housekeepermini.model.formatLastUsed
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.log10

@Composable
private fun PagerBar(
    page: Int,
    totalPages: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (totalPages <= 1) return
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = { onPageChange((page - 1).coerceAtLeast(0)) },
            enabled = page > 0,
            modifier = Modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
        ) { Text("Prev") }
        Text(
            text = "${page + 1} / $totalPages",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
            onClick = { onPageChange((page + 1).coerceAtMost(totalPages - 1)) },
            enabled = page < totalPages - 1,
            modifier = Modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
        ) { Text("Next") }
    }
}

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

    if (showReview) {
        AlertDialog(
            onDismissRequest = { showReview = false },
            title = { Text("Device Checkup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(DeviceReview.storage(v.freeStorageBytes, v.totalStorageBytes))
                    if (v.totalRamBytes > 0) {
                        Text(DeviceReview.permissions(state.hasFullStorageAccess, state.hasUsageAccess))
                        if (!state.isScanningApps && state.apps.isNotEmpty()) {
                            Text("Apps flagged for permission review: ${state.privacyFindings.size}. A permission alone does not mean an app is harmful.")
                        }
                        val model = DeviceReview.model(v.totalRamBytes, v.freeStorageBytes)
                        if (model != null) {
                            Text("Optional local chat in a separate GGUF app: $model, Q4_K_M.")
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
            },
            confirmButton = {
                Button(onClick = {
                    showReview = false
                    onNavigate(NavTab.PRIVACY)
                }) { Text("Review Permissions") }
            },
            dismissButton = {
                TextButton(onClick = { showReview = false }) { Text("Close") }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.mascot_octopus),
                        contentDescription = "Housekeeper Octopus",
                        modifier = Modifier
                            .size(46.dp)
                            .graphicsLayer(
                                scaleX = mascotScale,
                                scaleY = mascotScale,
                                rotationZ = if (mascotTapped) -5f else 0f
                            )
                            .clickable { mascotTapped = !mascotTapped }
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = v.deviceName.ifBlank { "Android Device" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(v.androidVersion)
                                if (v.isQuestOrVr) append(" • Quest")
                                append(" • ${v.cpuAbi}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(onClick = onRefresh, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                }
            }
        }

        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Memory, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Memory (RAM)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(progress = { animatedRamProgress }, modifier = Modifier.fillMaxWidth().height(8.dp))
                Spacer(modifier = Modifier.height(4.dp))
                Text("${formatBytes(context, v.availRamBytes)} free of ${formatBytes(context, v.totalRamBytes)}", style = MaterialTheme.typography.bodyMedium)
            }
        }

        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Storage, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Internal Storage", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(progress = { animatedStorageProgress }, modifier = Modifier.fillMaxWidth().height(8.dp))
                Spacer(modifier = Modifier.height(4.dp))
                Text("${formatBytes(context, v.freeStorageBytes)} free of ${formatBytes(context, v.totalStorageBytes)}", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = { onNavigate(NavTab.STORAGE) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.CleaningServices, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (state.hasScannedStorage) "Review files (${state.storageItems.size})" else "Review storage")
                }
            }
        }

        Card {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Battery & Thermal", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val batText = if (v.batteryPercent >= 0) {
                        "${v.batteryPercent}%${if (v.isCharging) " • Charging" else ""} • ${v.batteryTempC}°C • ${v.thermalLabel}"
                    } else {
                        "Thermal: ${v.thermalLabel}"
                    }
                    Text(batText, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(modifier = Modifier.weight(1f).height(46.dp), onClick = { onNavigate(NavTab.APPS) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text("Apps (${state.apps.size})", maxLines = 1)
            }
            FilledTonalButton(modifier = Modifier.weight(1f).height(46.dp), onClick = { onNavigate(NavTab.PRIVACY) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text("Privacy (${state.privacyFindings.size})", maxLines = 1)
            }
            FilledTonalButton(modifier = Modifier.weight(1f).height(46.dp), onClick = { onNavigate(NavTab.NETWORK) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text("Network", maxLines = 1)
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        FilledTonalButton(
            onClick = { showReview = true },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) { Text("Check my device") }
    }
}

@Composable
fun StorageScreen(
    state: HousekeeperUiState,
    onScan: () -> Unit,
    onTogglePath: (String) -> Unit,
    onSelectSafe: () -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSelected: (List<StorageItem>) -> Unit
) {
    val context = LocalContext.current
    var review by remember { mutableStateOf<List<StorageItem>?>(null) }
    var page by remember { mutableIntStateOf(0) }
    val perPage = 3
    val totalPages = ceil(state.storageItems.size / perPage.toDouble()).toInt().coerceAtLeast(1)
    val safePage = page.coerceIn(0, totalPages - 1)
    val slice = state.storageItems.drop(safePage * perPage).take(perPage)

    review?.let { approved ->
        val selectedBytes = approved.sumOf { it.sizeBytes }
        AlertDialog(
            onDismissRequest = { review = null },
            title = { Text("Move ${approved.size} file(s) to recovery?") },
            text = {
                Text("${formatBytes(context, selectedBytes)} will move into Internal storage/${StorageScannerEngine.REVIEW_FOLDER}. Files keep their names and folders. In Files, move them back to restore, or delete them there to free space.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        review = null
                        onDeleteSelected(approved)
                    }
                ) { Text("Move files") }
            },
            dismissButton = {
                TextButton(onClick = { review = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!state.hasFullStorageAccess) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Grant Storage Access to scan clutter.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { StorageScannerEngine.openStoragePermissionSettings(context) }) {
                        Text("Allow")
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Free: ${formatBytes(context, state.vitals.freeStorageBytes)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val totalAppCache = state.apps.sumOf { it.cacheBytes }
                    if (totalAppCache > 0L) {
                        Text("App caches: ${formatBytes(context, totalAppCache)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                FilledTonalButton(onClick = { StorageScannerEngine.openSystemStorageManager(context) }) {
                    Text("Caches")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(onClick = onScan, enabled = !state.isScanningStorage) {
                Icon(Icons.Outlined.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (state.isScanningStorage) "Scanning…" else "Scan")
            }
            OutlinedButton(onClick = onSelectSafe, enabled = state.storageItems.isNotEmpty() && !state.isScanningStorage) {
                Text("Select copies")
            }
            if (state.selectedPaths.isNotEmpty()) {
                TextButton(onClick = onClearSelection) { Text("Clear") }
            }
        }

        if (state.selectedPaths.isNotEmpty()) {
            val totalSelected = state.storageItems
                .filter { it.path in state.selectedPaths }
                .sumOf { it.sizeBytes }
            Button(
                modifier = Modifier.fillMaxWidth().height(46.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                onClick = { review = state.storageItems.filter { it.path in state.selectedPaths } }
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Move ${state.selectedPaths.size} (${formatBytes(context, totalSelected)})")
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.isScanningStorage) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (state.storageItems.isEmpty()) {
                Card {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(when { !state.hasFullStorageAccess -> "Storage access is off"; !state.hasScannedStorage -> "Storage hasn’t been scanned"; else -> "No matching files listed" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(when { !state.hasFullStorageAccess -> "Allow file access, then tap Scan."; !state.hasScannedStorage -> "Tap Scan to look for files to review."; else -> "Shared folders only. Some folders or duplicates may not have been checked." })
                    }
                }
            } else {
                slice.forEach { item ->
                    val checked = item.path in state.selectedPaths
                    Card(onClick = { onTogglePath(item.path) }, enabled = item.stamp != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, enabled = item.stamp != null, onCheckedChange = { onTogglePath(item.path) })
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${item.category.title} • ${formatBytes(context, item.sizeBytes)} • ${item.detail}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        PagerBar(page = safePage, totalPages = totalPages, onPageChange = { page = it })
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
    var page by remember { mutableIntStateOf(0) }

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
    val perPage = 3
    val totalPages = ceil(filteredApps.size / perPage.toDouble()).toInt().coerceAtLeast(1)
    val safePage = page.coerceIn(0, totalPages - 1)
    val slice = filteredApps.drop(safePage * perPage).take(perPage)

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Installed Apps (${filteredApps.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            FilledTonalButton(onClick = onRefresh, enabled = !state.isScanningApps, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
            }
        }

        if (!state.hasUsageAccess) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Usage Access for sizes.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { AppsAndPrivacyEngine.openUsageAccessSettings(context) }) { Text("Enable") }
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = {
                searchQuery = it
                page = 0
            },
            label = { Text("Search apps") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (state.hasUsageAccess) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !unusedOnly, onClick = { unusedOnly = false; page = 0 }, label = { Text("All") })
                FilterChip(selected = unusedOnly, onClick = { unusedOnly = true; page = 0 }, label = { Text("Unused 30d+") })
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            slice.forEach { app ->
                Card {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(app.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${formatBytes(context, app.totalBytes)} • ${formatLastUsed(app.lastUsedMs)} • v${app.versionName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(
                                onClick = { AppsAndPrivacyEngine.openAppDetails(context, app.packageName) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) { Text("Storage") }
                            OutlinedButton(
                                onClick = { onBackupApk(app) },
                                enabled = !app.isSplitInstall,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (app.isSplitInstall) "Split APK" else "Back up")
                            }
                            Button(
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = androidx.compose.ui.graphics.Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                onClick = {
                                    if (!AppsAndPrivacyEngine.requestUninstall(context, app)) {
                                        android.widget.Toast.makeText(context, "Could not open removal for this version. Refresh the app list.", android.widget.Toast.LENGTH_LONG).show()
                                    }
                                }
                            ) { Text("Remove") }
                        }
                        if (app.isSplitInstall) Text("This app has several APKs, so a single-file backup is unavailable.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        PagerBar(page = safePage, totalPages = totalPages, onPageChange = { page = it })
    }
}

@Composable
fun PrivacyScreen(
    state: HousekeeperUiState,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    var page by remember { mutableIntStateOf(0) }
    val perPage = 4
    val totalPages = ceil(state.privacyFindings.size / perPage.toDouble()).toInt().coerceAtLeast(1)
    val safePage = page.coerceIn(0, totalPages - 1)
    val slice = state.privacyFindings.drop(safePage * perPage).take(perPage)

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Privacy Doctor", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Apps holding Camera, Mic, Location, or Install rights.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(onClick = onRefresh) {
                Icon(Icons.Outlined.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Audit")
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.privacyFindings.isEmpty()) {
                Card {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Icon(Icons.Outlined.Security, contentDescription = null)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("No user apps hold sensitive permissions right now.")
                    }
                }
            } else {
                slice.forEach { finding ->
                    Card {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(finding.appLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(finding.summary, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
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

        PagerBar(page = safePage, totalPages = totalPages, onPageChange = { page = it })
    }
}

@Composable
fun NetworkScreen(
    state: HousekeeperUiState,
    onRunSpeedTest: () -> Unit,
    onCustomHostChange: (String) -> Unit,
    onRunSweep: () -> Unit,
    onSurfsharkRegionChange: (SurfsharkRegion) -> Unit,
    onSurfsharkPortModeChange: (SurfsharkPortMode) -> Unit,
    onRunSurfsharkSweep: () -> Unit,
    onCancelSurfsharkSweep: () -> Unit,
    onRefreshSurfsharkClusters: () -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: (TrackedRepoApp) -> Unit,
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
    var netSubTab by remember { mutableIntStateOf(0) } // 0=VPN, 1=Speed, 2=Routes, 3=Updates
    var cfSubTab by remember { mutableIntStateOf(0) } // 0=WARP, 1=Token & Clean IPs
    var routesPage by remember { mutableIntStateOf(0) }
    var updatesPage by remember { mutableIntStateOf(0) }
    var showAddRepoDialog by remember { mutableStateOf(false) }
    var showMoreAppsDialog by remember { mutableStateOf(false) }
    var showRouteOptionsDialog by remember { mutableStateOf(false) }
    var showQuickResults by remember { mutableStateOf(false) }
    var repoInput by remember { mutableStateOf("") }
    var packageInput by remember { mutableStateOf("") }

    if (showAddRepoDialog) {
        AlertDialog(
            onDismissRequest = { showAddRepoDialog = false },
            title = { Text("Add GitHub App") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Paste a GitHub repo that publishes APK releases and checksums. Enter its Android package ID to enable installation; adding the same repo again can update the ID.", style = MaterialTheme.typography.bodySmall)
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
                        label = { Text("Package ID (required to install)") },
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
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddRepoDialog = false }) { Text("Cancel") } }
        )
    }

    if (showRouteOptionsDialog) {
        AlertDialog(
            onDismissRequest = { showRouteOptionsDialog = false },
            title = { Text("Route Check Options") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${state.networkSummary.transportLabel} • IP: ${state.networkSummary.localIp}\nDNS: ${state.networkSummary.dnsServers}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = state.customLanHost,
                        onValueChange = onCustomHostChange,
                        label = { Text("Optional LAN Host") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            showQuickResults = true
                            onRunSweep()
                            showRouteOptionsDialog = false
                        },
                        enabled = !state.isProbingRoutes,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text(if (state.isProbingRoutes) "Checking…" else "Run Quick Connectivity Check") }
                    OutlinedButton(
                        onClick = {
                            onRefreshSurfsharkClusters()
                            showRouteOptionsDialog = false
                        },
                        enabled = !state.isRefreshingClusters,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(
                            if (state.isRefreshingClusters) "Refreshing…"
                            else "Refresh Server List (${state.surfsharkClusterCount})"
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showRouteOptionsDialog = false }) { Text("Close") } }
        )
    }

    if (showMoreAppsDialog) {
        val otherApps = remember {
            listOf(
                "Housekeeper — macOS" to "https://github.com/aghamorad/Housekeeper",
                "Bookbind — macOS & Web" to "https://github.com/aghamorad/bookbind",
                "RouteSweep — macOS" to "https://github.com/aghamorad/routesweep",
                "MediaDock9 — macOS" to "https://github.com/aghamorad/MediaDock9",
                "Virastar — Web, macOS & iOS" to "https://github.com/aghamorad/virastar",
                "Jeopardy (Iranian Edition)" to "https://github.com/aghamorad/jeopardy-iranian-edition"
            )
        }
        AlertDialog(
            onDismissRequest = { showMoreAppsDialog = false },
            title = { Text("More Apps by Morad") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((label, url) in otherApps) {
                        TextButton(
                            onClick = { runCatching { uriHandler.openUri(url) } },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) { Text(label) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMoreAppsDialog = false }) { Text("Close") } }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("VPN", "Speed", "Routes", "Updates").forEachIndexed { idx, label ->
                FilterChip(
                    selected = netSubTab == idx,
                    onClick = { netSubTab = idx },
                    label = { Text(label, maxLines = 1) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                )
            }
        }

        when (netSubTab) {
            0 -> Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Security, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Cloudflare Clean VPN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = cfSubTab == 0, onClick = { cfSubTab = 0 }, label = { Text("WARP (Free)") })
                        FilterChip(selected = cfSubTab == 1, onClick = { cfSubTab = 1 }, label = { Text("Token & IPs") })
                    }
                    AnimatedContent(
                        targetState = cfSubTab,
                        transitionSpec = { fadeIn(tween(150)).togetherWith(fadeOut(tween(110))) },
                        label = "CfVpnModeTransition"
                    ) { activeTab ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (activeTab == 0) {
                                Text(
                                    "Free AmneziaWG WARP config with fresh Curve25519 keys — no Cloudflare account needed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = !state.warpHeavyJunk, onClick = { onWarpHeavyJunkChange(false) }, label = { Text("Light") })
                                    FilterChip(selected = state.warpHeavyJunk, onClick = { onWarpHeavyJunkChange(true) }, label = { Text("Heavy") })
                                    OutlinedButton(onClick = {
                                        val list = CloudflareVpnEngine.warpEndpoints
                                        val nextIdx = (list.indexOf(state.warpEndpoint) + 1) % list.size
                                        onWarpEndpointChange(list[nextIdx])
                                    }) { Text("Next IP") }
                                }
                                Text("Endpoint: ${state.warpEndpoint}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Button(onClick = onGenerateWarp, enabled = !state.warpIsGenerating, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (state.warpIsGenerating) "Generating…" else "Generate WARP Config")
                                }
                                if (state.warpStatus.isNotBlank()) Text(state.warpStatus, style = MaterialTheme.typography.bodySmall)
                                if (state.warpConfigText.isNotBlank()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                CloudflareVpnEngine.copyToClipboard(context, "AmneziaWG WARP", state.warpConfigText)
                                                onNotify("Copied AmneziaWG WARP config.")
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Copy") }
                                        FilledTonalButton(
                                            onClick = { CloudflareVpnEngine.shareText(context, "AmneziaWG WARP Config", state.warpConfigText) },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Share") }
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = state.cfTokenInput,
                                    onValueChange = onCfTokenChange,
                                    label = { Text("Cloudflare API Token (optional)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { uriHandler.openUri("https://dash.cloudflare.com/profile/api-tokens") }) { Text("Token Page") }
                                    Button(onClick = onVerifyCfToken, enabled = !state.cfIsVerifying) { Text(if (state.cfIsVerifying) "Checking…" else "Verify") }
                                    if (state.cfHasSavedToken || state.cfIsVerifying) TextButton(onClick = onForgetCfToken) { Text("Forget", color = MaterialTheme.colorScheme.error) }
                                }
                                OutlinedTextField(
                                    value = state.cfWorkerHost,
                                    onValueChange = onCfWorkerHostChange,
                                    label = { Text("Worker / Pages Hostname") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("UUID: ${state.cfWorkerUuid.take(14)}…", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                    OutlinedButton(onClick = onRegenerateCfUuid) { Text("New") }
                                }
                                Button(onClick = onScanCleanIps, enabled = !state.cfIsScanningIps, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (state.cfIsScanningIps) "Scanning…" else "Test TCP reachability")
                                }
                                if (state.cfCleanIps.isNotEmpty()) {
                                    val best = state.cfCleanIps.first()
                                    val hasHost = state.cfWorkerHost.isNotBlank()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${best.ip} • ${best.latencyMs} ms", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        FilledTonalButton(onClick = {
                                            if (hasHost) {
                                                val link = CloudflareVpnEngine.buildVlessLink(state.cfWorkerHost, state.cfWorkerUuid, best.ip, 443, "HK-${best.ip}-${best.latencyMs}ms")
                                                CloudflareVpnEngine.copyToClipboard(context, "VLESS", link)
                                                onNotify("Copied VLESS link for ${best.ip}.")
                                            } else {
                                                CloudflareVpnEngine.copyToClipboard(context, "Clean IP", best.ip)
                                                onNotify("Copied clean IP ${best.ip}.")
                                            }
                                        }) { Text(if (hasHost) "Copy VLESS" else "Copy IP") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                val gaugeMbps = state.liveDownloadMbps ?: state.latestSpeedTest?.downloadMbps ?: 0.0
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Speed, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Speed Test", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(state.speedTestPhase, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Button(onClick = onRunSpeedTest, enabled = !state.isRunningSpeedTest) {
                                Text(if (state.isRunningSpeedTest) "Testing…" else "Run")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            SpeedArcGauge(mbps = gaugeMbps, modifier = Modifier.size(120.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("↓ Download: ${formatMbps(state.liveDownloadMbps ?: state.latestSpeedTest?.downloadMbps)}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                Text("↑ Upload: ${formatMbps(state.liveUploadMbps ?: state.latestSpeedTest?.uploadMbps)}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                val pingVal = state.livePingMs ?: state.latestSpeedTest?.pingMs
                                val jitterVal = state.liveJitterMs ?: state.latestSpeedTest?.jitterMs
                                Text(
                                    "Ping: ${pingVal?.let { String.format(Locale.US, "%.0f ms", it) } ?: "—"}" +
                                        (jitterVal?.let { String.format(Locale.US, " • Jitter: %.1f ms", it) } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        state.latestSpeedTest?.takeIf { !state.isRunningSpeedTest }?.let { latest ->
                            Text(
                                latest.verdictTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (latest.error == null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                            )
                            Text(latest.verdictDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            2 -> {
                val activeListSize = if (!state.isSweepingSurfshark && !showQuickResults && state.surfsharkResults.isNotEmpty()) {
                        Text(state.surfsharkStatus, style = MaterialTheme.typography.bodySmall)
                    }
                    if (showQuickResults && state.routeResults.isNotEmpty()) {
                    state.routeResults.size
                } else {
                    state.surfsharkResults.size
                }
                val perPage = 4
                val totalPages = ceil(activeListSize / perPage.toDouble()).toInt().coerceAtLeast(1)
                val safePage = routesPage.coerceIn(0, totalPages - 1)
                val reachableCount = state.surfsharkResults.count { it.medianMs >= 0L }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Surfshark Sweep (${state.networkSummary.transportLabel})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { showRouteOptionsDialog = true },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Options") }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SurfsharkRegion.entries.forEach { region ->
                                FilterChip(
                                    selected = state.surfsharkRegion == region,
                                    enabled = !state.isSweepingSurfshark,
                                    onClick = {
                                        showQuickResults = false
                                        routesPage = 0
                                        onSurfsharkRegionChange(region)
                                    },
                                    label = { Text(region.label, maxLines = 1) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SurfsharkPortMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = state.surfsharkPortMode == mode,
                                    enabled = !state.isSweepingSurfshark,
                                    onClick = { onSurfsharkPortModeChange(mode) },
                                    label = { Text(mode.label, maxLines = 1) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                )
                            }
                        }
                        if (state.isSweepingSurfshark) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Testing ${state.surfsharkDone}/${state.surfsharkTotal} • $reachableCount open",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = onCancelSurfsharkSweep,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("Stop") }
                            }
                        } else {
                            Button(
                                onClick = {
                                    showQuickResults = false
                                    routesPage = 0
                                    onRunSurfsharkSweep()
                                },
                                enabled = !state.isRefreshingClusters,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Sweep ${state.surfsharkRegion.label} (Keeps Active VPN)")
                            }
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!state.isSweepingSurfshark && !showQuickResults && state.surfsharkResults.isNotEmpty()) {
                        Text(state.surfsharkStatus, style = MaterialTheme.typography.bodySmall)
                    }
                    if (showQuickResults && state.routeResults.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Quick connectivity results", style = MaterialTheme.typography.labelMedium)
                            TextButton(
                                onClick = { showQuickResults = false; routesPage = 0 },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Back to Surfshark") }
                        }
                        state.routeResults.drop(safePage * perPage).take(perPage).forEach { probe ->
                            Card {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(probe.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(probe.target, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(
                                        if (probe.reachable) probe.detail else "No response",
                                        color = if (probe.reachable) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    } else if (state.surfsharkResults.isEmpty() && !state.isSweepingSurfshark) {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    state.surfsharkStatus,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Tests TCP connection reachability (not VPN login, protocol support, or internet access through that server). Your current VPN stays connected. Tap a result to copy its hostname.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        state.surfsharkResults.drop(safePage * perPage).take(perPage).forEach { item ->
                            val isOk = item.verdict != RouteVerdict.FAILED
                            val verdictColor = when (item.verdict) {
                                RouteVerdict.EXCELLENT, RouteVerdict.GOOD -> MaterialTheme.colorScheme.secondary
                                RouteVerdict.USABLE -> MaterialTheme.colorScheme.tertiary
                                RouteVerdict.POOR, RouteVerdict.FAILED -> MaterialTheme.colorScheme.error
                            }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        CloudflareVpnEngine.copyToClipboard(context, "Surfshark server", item.cluster.host)
                                        onNotify("Copied ${item.cluster.displayName} (${item.cluster.host}). Pick it in Surfshark.")
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            item.cluster.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            if (isOk) {
                                                "${item.medianMs} ms • jitter ${String.format(Locale.US, "%.0f", item.jitterMs)} • loss ${item.lossPercent}% • :${item.portUsed}"
                                            } else {
                                                "${item.cluster.host} • :${item.portUsed}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        item.verdict.label,
                                        color = verdictColor,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
                PagerBar(page = safePage, totalPages = totalPages, onPageChange = { routesPage = it })
            }

            else -> {
                val perPage = 3
                val totalPages = ceil(state.trackedApps.size / perPage.toDouble()).toInt().coerceAtLeast(1)
                val safePage = updatesPage.coerceIn(0, totalPages - 1)
                val slice = state.trackedApps.drop(safePage * perPage).take(perPage)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.SystemUpdate, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Self-Updater", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { showAddRepoDialog = true }, enabled = !updateBusy(state), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("+ Add") }
                                FilledTonalButton(onClick = onCheckAllTrackedApps, enabled = !updateBusy(state), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                                    Text(if (state.isCheckingTrackedApps) "…" else "Check")
                                }
                            }
                        }
                        when (val u = state.updateState) {
                            is UpdateState.Downloading -> {
                                LinearProgressIndicator(progress = { u.progress / 100f }, modifier = Modifier.fillMaxWidth())
                                Text("Downloading APK… ${u.progress}%", style = MaterialTheme.typography.bodySmall)
                            }
                            is UpdateState.Error -> Text(u.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            else -> Text("Housekeeper Mini v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    slice.forEach { app ->
                        Card {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(app.statusText, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (canInstallTracked(state.trackedApps, app)) {
                                        Button(
                                            onClick = { onInstallUpdate(app) },
                                            enabled = !updateBusy(state),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) { Text(if (app.hasUpdate) "Update" else "Install") }
                                    }
                                    if (!app.isBuiltIn) {
                                        TextButton(onClick = { onRemoveTrackedApp(app.repo) }, enabled = !updateBusy(state)) {
                                            Text("Del", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                PagerBar(page = safePage, totalPages = totalPages, onPageChange = { updatesPage = it })
                TextButton(onClick = { showMoreAppsDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("More Apps by Morad")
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
    val maxScale = 200.0
    val rawFraction = if (mbps <= 0.0) 0f else (log10(mbps + 1.0) / log10(maxScale + 1.0)).toFloat().coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessVeryLow),
        label = "SpeedArcFraction"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeColor = MaterialTheme.colorScheme.primary

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val stroke = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                style = stroke
            )
            if (animatedFraction > 0f) {
                drawArc(
                    color = activeColor,
                    startAngle = 140f,
                    sweepAngle = 260f * animatedFraction,
                    useCenter = false,
                    style = stroke
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (mbps >= 100.0) String.format(Locale.US, "%.0f", mbps) else String.format(Locale.US, "%.1f", mbps),
                style = MaterialTheme.typography.headlineSmall,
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
