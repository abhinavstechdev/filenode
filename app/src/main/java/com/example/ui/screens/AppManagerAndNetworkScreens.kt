package com.example.ui.screens

import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.InstalledAppInfo
import com.example.data.model.OperationStatus
import com.example.ui.FileNodeViewModel
import com.example.ui.components.ContextAwareFabMenu
import com.example.ui.components.DottedStorageRing
import com.example.ui.components.FabMenuAction
import com.example.ui.components.FileNodeAnimatedChip
import com.example.ui.components.FileNodeEmptyState
import com.example.ui.components.LiveSignalDot
import com.example.ui.components.NineDotLoadingIndicator
import com.example.ui.components.PickerFilterSpec
import com.example.ui.components.PickerSelectionMode
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.ToolPickerConfig
import com.example.ui.components.UniversalFilePickerSheet
import com.example.ui.components.pressScale
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.PureWhite
import com.example.ui.theme.fileNodeSharedBounds
import com.example.util.FormatUtils

@Composable
fun AppManagerScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
    onOpenApkInspector: (String) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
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
    val filteredApks = remember(apks, search) {
        if (search.isBlank()) apks else apks.filter { it.name.contains(search, true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .fileNodeSharedBounds("tool_container_app_manager", cornerRadius = 0.dp)
            .background(palette.primaryBg),
    ) {
        SimpleToolTopBar("App Manager", onBack, sharedKey = "app_manager")
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = !showApksTab,
                onClick = { showApksTab = false },
                label = { Text("Installed (${apps.size})") },
                modifier = Modifier.pressScale(),
            )
            FilterChip(
                selected = showApksTab,
                onClick = { showApksTab = true },
                label = { Text("APK Files (${apks.size})") },
                modifier = Modifier.pressScale(),
            )
        }
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search apps...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        AnimatedVisibility(
            visible = loading,
            enter = fadeIn(motion.fastTween(140)),
            exit = fadeOut(motion.fastTween(100)),
        ) {
            NineDotLoadingIndicator(
                size = 24.dp,
                label = "Loading apps & APKs...",
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        }
        AnimatedContent(
            targetState = showApksTab,
            transitionSpec = {
                if (motion.effectivelyReduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn(motion.fastTween(160)) togetherWith fadeOut(motion.fastTween(110))
                }
            },
            label = "appManagerTabContent",
            modifier = Modifier.weight(1f),
        ) { apksTab ->
            if (!apksTab) {
                if (!loading && filteredApps.isEmpty()) {
                    FileNodeEmptyState(
                        icon = Icons.Outlined.Android,
                        title = "No apps matched",
                        subtitle = "Adjust your search filter to see installed packages.",
                    )
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            Surface(
                                color = palette.cardBg,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem()
                                    .pressScale()
                                    .clickable { selectedApp = app },
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AppIconBitmap(app.icon)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.appName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("v${app.versionName} · ${FormatUtils.formatBytes(app.apkSizeBytes)}", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                                    }
                                    IconButton(onClick = { viewModel.exportAppApk(app) }, modifier = Modifier.pressScale()) {
                                        Icon(Icons.Outlined.Download, "Export APK", tint = palette.primaryText)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (!loading && filteredApks.isEmpty()) {
                    FileNodeEmptyState(
                        icon = Icons.Outlined.Android,
                        title = "No APK files found",
                        subtitle = "Downloaded or exported APK installers appear here.",
                    )
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredApks, key = { it.path }) { apk ->
                            Surface(
                                color = palette.cardBg,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem()
                                    .pressScale()
                                    .clickable { onOpenApkInspector(apk.path) },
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
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val shareStatus by viewModel.shareStatus.collectAsStateWithLifecycle()
    val volumes by viewModel.storageVolumes.collectAsStateWithLifecycle()
    var dirToShare by remember { mutableStateOf(viewModel.defaultAccessibleRoot()) }
    var fabExpanded by remember { mutableStateOf(false) }
    var showSendPicker by remember { mutableStateOf(false) }
    var showAddConnectionDialog by remember { mutableStateOf(false) }
    var connectionName by remember { mutableStateOf("") }
    var connectionUrl by remember { mutableStateOf("http://192.168.1.") }
    var savedConnections by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    BackHandler(enabled = fabExpanded) {
        fabExpanded = false
    }

    val quickFolders = remember(volumes) {
        com.example.ui.components.buildAvailableDeviceFolders(viewModel)
    }

    val wifiIconColor by animateColorAsState(
        targetValue = if (shareStatus.isRunning) palette.accent else palette.onDarkSurface,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(180),
        label = "netShareWifiColor",
    )
    val ctaContainer by animateColorAsState(
        targetValue = if (shareStatus.isRunning) palette.accent else palette.onDarkSurface,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(180),
        label = "netShareBtnBg",
    )
    val ctaContent by animateColorAsState(
        targetValue = if (shareStatus.isRunning) PureWhite else palette.darkSurface,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(180),
        label = "netShareBtnFg",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .fileNodeSharedBounds("tool_container_network_share", cornerRadius = 0.dp)
            .background(palette.primaryBg),
    ) {
    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        SimpleToolTopBar("Network & Wireless Share", onBack, sharedKey = "network_share")
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Surface(color = palette.darkSurface, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Wifi, null, tint = wifiIconColor, modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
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
                            if (shareStatus.isRunning) {
                                LiveSignalDot(active = true, color = palette.accent)
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleNetworkShare(dirToShare)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ctaContainer,
                                contentColor = ctaContent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressScale(),
                        ) {
                            Text(if (shareStatus.isRunning) "Stop Server" else "Start HTTP Share")
                        }
                    }
                }
            }
            item {
                com.example.ui.components.SourceSelectionCard(
                    title = "Shared Device Folder",
                    emptyText = "Choose folder to share over Wi-Fi",
                    selectedPaths = listOf(dirToShare),
                    config = com.example.ui.components.ToolPickerPresets.networkShare(),
                    viewModel = viewModel,
                    icon = Icons.Outlined.Wifi,
                    enabled = !shareStatus.isRunning,
                    cardTestTag = "network_share_folder_card",
                    onPathsChanged = { chosen ->
                        chosen.firstOrNull()?.let { dirToShare = it }
                    },
                )
            }
            item {
                AnimatedVisibility(
                    visible = !shareStatus.isRunning && quickFolders.isNotEmpty(),
                    enter = expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(150)),
                    exit = shrinkVertically(motion.fastTween(140)) + fadeOut(motion.fastTween(100)),
                ) {
                    Column {
                        SectionHeaderLabel("Available Device Paths")
                        Spacer(modifier = Modifier.height(6.dp))
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(quickFolders) { folder ->
                                FileNodeAnimatedChip(
                                    label = folder.label,
                                    selected = dirToShare == folder.path,
                                    onClick = { dirToShare = folder.path },
                                )
                            }
                        }
                    }
                }
            }
            if (savedConnections.isNotEmpty()) {
                item {
                    SectionHeaderLabel("Saved Connections (${savedConnections.size})")
                }
                items(savedConnections) { (peerName, peerUrl) ->
                    Surface(
                        color = palette.cardBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(peerUrl)))
                                }.onFailure {
                                    viewModel.showMessage("Unable to open $peerUrl")
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Wifi, null, tint = palette.primaryText, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peerName, style = MaterialTheme.typography.titleSmall, color = palette.primaryText)
                                Text(peerUrl, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                            }
                            Icon(Icons.Outlined.OpenInNew, "Open", tint = palette.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            item {
                SectionHeaderLabel("Transfer Activity (${shareStatus.servedFilesCount} served)")
            }
            items(shareStatus.transferLogs) { log ->
                Text(
                    log,
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }

    val networkFabActions = remember(shareStatus.isRunning, dirToShare) {
        listOf(
            FabMenuAction(
                id = "network_send_files",
                label = "Send Files",
                icon = Icons.Outlined.FileUpload,
                testTag = "network_fab_send",
                onClick = { showSendPicker = true },
            ),
            FabMenuAction(
                id = "network_receive_files",
                label = "Receive Files",
                icon = Icons.Outlined.Download,
                testTag = "network_fab_receive",
                onClick = {
                    if (!shareStatus.isRunning) {
                        viewModel.toggleNetworkShare(dirToShare)
                    } else {
                        viewModel.showMessage("Upload files to ${shareStatus.url}")
                    }
                },
            ),
            FabMenuAction(
                id = "network_add_connection",
                label = "Add Connection",
                icon = Icons.Outlined.AddLink,
                testTag = "network_fab_add_connection",
                onClick = {
                    connectionName = ""
                    connectionUrl = "http://192.168.1."
                    showAddConnectionDialog = true
                },
            ),
        )
    }

    ContextAwareFabMenu(
        actions = networkFabActions,
        expanded = fabExpanded,
        onExpandedChange = { fabExpanded = it },
        fabTestTag = "network_fab_button",
        fabContentDescription = "Network Share Actions",
    )
    }

    if (showSendPicker) {
        UniversalFilePickerSheet(
            viewModel = viewModel,
            config = ToolPickerConfig(
                toolId = "network_send",
                title = "Select Folder or Files to Send",
                selectionMode = PickerSelectionMode.MIXED_FILES_AND_FOLDERS,
                filterSpec = PickerFilterSpec(allowFiles = true, allowFolders = true),
                confirmButtonVerb = "Share over Wi-Fi",
                emptySelectionHint = "Select a folder or file to share",
            ),
            initialDirectory = dirToShare,
            onDismiss = { showSendPicker = false },
            onConfirmSelection = { chosen ->
                showSendPicker = false
                chosen.firstOrNull()?.let { picked ->
                    val f = java.io.File(picked)
                    val targetDir = if (f.isDirectory) f.absolutePath else (f.parent ?: dirToShare)
                    dirToShare = targetDir
                    if (!shareStatus.isRunning) {
                        viewModel.toggleNetworkShare(targetDir)
                    } else {
                        viewModel.toggleNetworkShare(targetDir)
                        viewModel.toggleNetworkShare(targetDir)
                    }
                }
            },
        )
    }

    if (showAddConnectionDialog) {
        AlertDialog(
            onDismissRequest = { showAddConnectionDialog = false },
            title = { Text("Add Connection") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = connectionName,
                        onValueChange = { connectionName = it },
                        label = { Text("Device / Share Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = connectionUrl,
                        onValueChange = { connectionUrl = it },
                        label = { Text("LAN URL (e.g. http://192.168.1.42:8088)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = connectionUrl.isNotBlank(),
                    onClick = {
                        val label = connectionName.trim().ifEmpty { connectionUrl.trim() }
                        savedConnections = savedConnections + (label to connectionUrl.trim())
                        showAddConnectionDialog = false
                        viewModel.showMessage("Added connection '$label'")
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddConnectionDialog = false }) { Text("Cancel") }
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
    val motion = LocalMotionConfig.current
    val ops by viewModel.operations.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.pressScale()) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
            }
            Text("Operation Queue", style = MaterialTheme.typography.headlineMedium, color = palette.primaryText, modifier = Modifier.weight(1f))
            AnimatedVisibility(
                visible = ops.any { it.status != OperationStatus.RUNNING && it.status != OperationStatus.PAUSED },
                enter = fadeIn(motion.fastTween(140)),
                exit = fadeOut(motion.fastTween(100)),
            ) {
                TextButton(onClick = { viewModel.clearCompletedTasks() }, modifier = Modifier.pressScale()) {
                    Text("Clear Done")
                }
            }
        }
        AnimatedContent(
            targetState = ops.isEmpty(),
            transitionSpec = {
                if (motion.effectivelyReduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn(motion.fastTween(160)) togetherWith fadeOut(motion.fastTween(110))
                }
            },
            label = "opsQueueEmptyState",
            modifier = Modifier.weight(1f),
        ) { isEmpty ->
            if (isEmpty) {
                FileNodeEmptyState(
                    icon = Icons.Outlined.Sync,
                    title = "No active file operations",
                    subtitle = "Copy, move, compress, or extract operations appear here in real time.",
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(ops, key = { it.id }) { op ->
                        Surface(
                            color = palette.cardBg,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(),
                        ) {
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
                                        IconButton(onClick = { viewModel.togglePauseTask(op.id) }, modifier = Modifier.pressScale()) {
                                            Icon(if (op.status == OperationStatus.PAUSED) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, "Pause/Resume")
                                        }
                                    }
                                    if (op.canCancel) {
                                        IconButton(onClick = { viewModel.cancelTask(op.id) }, modifier = Modifier.pressScale()) {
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
}
