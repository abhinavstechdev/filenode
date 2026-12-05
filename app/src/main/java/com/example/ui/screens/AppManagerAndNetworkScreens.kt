package com.example.ui.screens

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.InstalledAppInfo
import com.example.data.model.OperationStatus
import com.example.ui.FileNodeViewModel
import com.example.ui.components.DottedStorageRing
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.PureWhite
import com.example.util.FormatUtils

@Composable
fun AppManagerScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
    onOpenApkInspector: (String) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val apps by viewModel.installedApps.collectAsStateWithLifecycle()
    val apks by viewModel.downloadedApks.collectAsStateWithLifecycle()
    val loading by viewModel.appsLoading.collectAsStateWithLifecycle()

    var showApksTab by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var selectedApp by remember { mutableStateOf<InstalledAppInfo?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadAppsAndApks()
    }

    val filteredApps = remember(apps, search) {
        if (search.isBlank()) apps else apps.filter { it.appName.contains(search, true) || it.packageName.contains(search, true) }
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        SimpleToolTopBar("App Manager", onBack)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = !showApksTab, onClick = { showApksTab = false }, label = { Text("Installed (${apps.size})") })
            FilterChip(selected = showApksTab, onClick = { showApksTab = true }, label = { Text("APK Files (${apks.size})") })
        }
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search apps...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (loading) {
            LinearProgressIndicator(color = palette.accent, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!showApksTab) {
                items(filteredApps, key = { it.packageName }) { app ->
                    Surface(
                        color = palette.cardBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().clickable { selectedApp = app },
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIconBitmap(app.icon)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.appName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("v${app.versionName} · ${FormatUtils.formatBytes(app.apkSizeBytes)}", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                            }
                            IconButton(onClick = { viewModel.exportAppApk(app) }) {
                                Icon(Icons.Outlined.Download, "Export APK", tint = palette.primaryText)
                            }
                        }
                    }
                }
            } else {
                items(apks, key = { it.path }) { apk ->
                    Surface(
                        color = palette.cardBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().clickable { onOpenApkInspector(apk.path) },
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Android, null, tint = palette.primaryText)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(apk.name, style = MaterialTheme.typography.titleSmall)
                                Text("${FormatUtils.formatBytes(apk.sizeBytes)} · ${apk.parentPath}", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectedApp != null) {
        val app = selectedApp!!
        AlertDialog(
            onDismissRequest = { selectedApp = null },
            title = { Text(app.appName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Package: ${app.packageName}", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall)
                    Text("Version: ${app.versionName}", style = MaterialTheme.typography.bodySmall)
                    Text("APK Size: ${FormatUtils.formatBytes(app.apkSizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text("Installed: ${FormatUtils.formatFullDateTime(app.installedAt)}", style = MaterialTheme.typography.bodySmall)
                    Text("Permissions: ${app.permissions.size}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.exportAppApk(app)
                    selectedApp = null
                }) { Text("Export APK") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        viewModel.appNetEngine.openAppSystemSettings(app.packageName)
                        selectedApp = null
                    }) { Text("Settings") }
                    if (!app.isSystemApp) {
                        TextButton(onClick = {
                            viewModel.appNetEngine.requestUninstallApp(app.packageName)
                            selectedApp = null
                        }) { Text("Uninstall", color = palette.accent) }
                    }
                }
            },
        )
    }
}

@Composable
private fun AppIconBitmap(drawable: Drawable?) {
    val bmp = remember(drawable) {
        runCatching { drawable?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
    }
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = null, modifier = Modifier.size(38.dp))
    } else {
        Icon(Icons.Outlined.Android, null, modifier = Modifier.size(38.dp))
    }
}

@Composable
fun NetworkShareScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val shareStatus by viewModel.shareStatus.collectAsStateWithLifecycle()
    val volumes by viewModel.storageVolumes.collectAsStateWithLifecycle()
    var dirToShare by remember { mutableStateOf(viewModel.defaultAccessibleRoot()) }
    var showFolderPicker by remember { mutableStateOf(false) }

    val quickFolders = remember(volumes) {
        com.example.ui.components.buildAvailableDeviceFolders(viewModel)
    }
    val selectedFolderName = remember(dirToShare, quickFolders) {
        quickFolders.firstOrNull { it.path == dirToShare }?.label
            ?: java.io.File(dirToShare).name.ifEmpty { dirToShare }
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        SimpleToolTopBar("Network & Wireless Share", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Surface(color = palette.darkSurface, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Wifi, null, tint = if (shareStatus.isRunning) palette.accent else palette.onDarkSurface, modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    if (shareStatus.isRunning) "LAN HTTP Share Active" else "Local Wi-Fi File Server",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.onDarkSurface,
                                )
                                Text(
                                    if (shareStatus.isRunning) shareStatus.url else "Serve folders & files over Wi-Fi with FileNode Web UI",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.onDarkSurfaceSecondary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = { viewModel.toggleNetworkShare(dirToShare) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (shareStatus.isRunning) palette.accent else palette.onDarkSurface,
                                contentColor = if (shareStatus.isRunning) PureWhite else palette.darkSurface,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (shareStatus.isRunning) "Stop Server" else "Start HTTP Share")
                        }
                    }
                }
            }
            item {
                SectionHeaderLabel("Shared Device Folder")
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = palette.cardBg,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !shareStatus.isRunning) { showFolderPicker = true },
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedFolderName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.primaryText,
                            )
                            Text(
                                text = dirToShare,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        OutlinedButton(
                            onClick = { showFolderPicker = true },
                            enabled = !shareStatus.isRunning,
                        ) {
                            Text("Browse")
                        }
                    }
                }
            }
            if (!shareStatus.isRunning && quickFolders.isNotEmpty()) {
                item {
                    SectionHeaderLabel("Available Device Paths")
                    Spacer(modifier = Modifier.height(6.dp))
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickFolders) { folder ->
                            FilterChip(
                                selected = dirToShare == folder.path,
                                onClick = { dirToShare = folder.path },
                                label = { Text(folder.label) },
                            )
                        }
                    }
                }
            }
            item {
                SectionHeaderLabel("Transfer Activity (${shareStatus.servedFilesCount} served)")
            }
            items(shareStatus.transferLogs) { log ->
                Text(log, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
            }
        }
    }

    if (showFolderPicker) {
        com.example.ui.components.DeviceFolderPickerDialog(
            viewModel = viewModel,
            initialPath = dirToShare,
            title = "Select Folder to Share",
            onDismiss = { showFolderPicker = false },
            onFolderSelected = { chosen ->
                dirToShare = chosen
                showFolderPicker = false
            },
        )
    }
}

@Composable
fun OperationsQueueScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val ops by viewModel.operations.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
            }
            Text("Operation Queue", style = MaterialTheme.typography.headlineMedium, color = palette.primaryText, modifier = Modifier.weight(1f))
            if (ops.any { it.status != OperationStatus.RUNNING && it.status != OperationStatus.PAUSED }) {
                TextButton(onClick = { viewModel.clearCompletedTasks() }) { Text("Clear Done") }
            }
        }
        if (ops.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("No active file operations", style = MaterialTheme.typography.titleMedium)
                Text("Copy, move, compress, or extract operations appear here in real time.", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ops, key = { it.id }) { op ->
                    Surface(color = palette.cardBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            DottedStorageRing(
                                usedFraction = op.progress,
                                size = 60.dp,
                                usedColor = if (op.status == OperationStatus.FAILED) palette.accent else palette.darkSurface,
                                freeColor = palette.divider,
                            ) {
                                Text("${(op.progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(op.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${op.status.name} · ${op.currentItem.ifEmpty { FormatUtils.formatFullDateTime(op.startedAt) }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (op.status == OperationStatus.FAILED) palette.accent else palette.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                op.errorMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = palette.accent) }
                            }
                            if (op.status == OperationStatus.RUNNING || op.status == OperationStatus.PAUSED) {
                                if (op.canPause) {
                                    IconButton(onClick = { viewModel.togglePauseTask(op.id) }) {
                                        Icon(if (op.status == OperationStatus.PAUSED) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, "Pause/Resume")
                                    }
                                }
                                if (op.canCancel) {
                                    IconButton(onClick = { viewModel.cancelTask(op.id) }) {
                                        Icon(Icons.Outlined.Close, "Cancel", tint = palette.accent)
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
