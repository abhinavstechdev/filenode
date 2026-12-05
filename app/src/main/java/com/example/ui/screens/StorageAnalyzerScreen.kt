package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.FileNodeItem
import com.example.data.model.RiskLevel
import com.example.data.model.ScanLifecycleState
import com.example.data.model.ScanMode
import com.example.ui.FileNodeViewModel
import com.example.ui.components.DottedCategoryChart
import com.example.ui.components.NineDotLoadingIndicator
import com.example.ui.components.RingSegment
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.pressScale
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.PureWhite
import com.example.ui.theme.fileNodeSharedBounds
import com.example.ui.theme.fileNodeSharedElement
import com.example.util.FormatUtils
import kotlinx.coroutines.delay
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageAnalyzerScreen(
    viewModel: FileNodeViewModel,
    initialFocusSection: String? = null,
    onBack: () -> Unit,
    onOpenFileViewer: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val breakdown by viewModel.storageBreakdown.collectAsStateWithLifecycle()
    val findings by viewModel.analyzerFindings.collectAsStateWithLifecycle()
    val analysisStatus by viewModel.analysisStatusLabel.collectAsStateWithLifecycle()
    val cleanupCandidates by viewModel.cleanupCandidates.collectAsStateWithLifecycle()
    val xRayPath by viewModel.xRayPath.collectAsStateWithLifecycle()
    val xRayNodes by viewModel.xRayNodes.collectAsStateWithLifecycle()
    val scopeRoots by viewModel.analyzerScopeRoots.collectAsStateWithLifecycle()
    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    var xRayMode by remember { mutableStateOf(initialFocusSection == "xray") }
    var highlightedCategory by remember { mutableStateOf<String?>(null) }
    var activeFindingTitle by remember { mutableStateOf<String?>(null) }
    var activeFindingFiles by remember { mutableStateOf<List<FileNodeItem>>(emptyList()) }
    var showCleanupSheet by remember { mutableStateOf(initialFocusSection == "cleanup") }
    var confirmCleanupDialog by remember { mutableStateOf(false) }
    var selectedScanMode by remember(prefs.defaultScanMode) { mutableStateOf(prefs.defaultScanMode) }
    var pendingScopeChange by remember { mutableStateOf<List<String>?>(null) }

    BackHandler(enabled = xRayMode && activeFindingTitle == null && !showCleanupSheet) {
        xRayMode = false
    }

    var showScanningDotIndicator by remember { mutableStateOf(false) }
    LaunchedEffect(findings.isScanning) {
        if (findings.isScanning) {
            delay(130L)
            showScanningDotIndicator = true
        } else {
            showScanningDotIndicator = false
        }
    }

    LaunchedEffect(Unit) {
        if (findings.lastScannedAt == 0L && !findings.isScanning) {
            viewModel.runStorageAnalysis(mode = prefs.defaultScanMode)
        }
    }

    LaunchedEffect(findings, initialFocusSection) {
        if (findings.lastScannedAt > 0L && initialFocusSection != null) {
            when (initialFocusSection) {
                "large_files" -> {
                    activeFindingTitle = "Large Files"
                    activeFindingFiles = findings.largeFiles
                }
                "duplicates" -> {
                    activeFindingTitle = "Duplicate Files"
                    activeFindingFiles = findings.duplicateGroups.flatMap { it.files }
                }
                "empty_folders" -> {
                    activeFindingTitle = "Empty Folders"
                    activeFindingFiles = findings.emptyFolders
                }
            }
        }
    }

    val othersOrUnclassifiedLabel = if (findings.isScanning || findings.isPartial) "Unclassified" else "Others"
    val segments = remember(breakdown, palette, othersOrUnclassifiedLabel) {
        listOf(
            RingSegment("Apps", breakdown.appsBytes, palette.accent),
            RingSegment("Videos", breakdown.videosBytes, palette.chartChartDarkDot),
            RingSegment("Images", breakdown.imagesBytes, palette.chartChartMidDot),
            RingSegment("Docs", breakdown.docsBytes, palette.chartChartLightDot),
            RingSegment(othersOrUnclassifiedLabel, breakdown.audioBytes + breakdown.archivesBytes + breakdown.othersBytes + breakdown.systemBytes, palette.chartChartFaintDot),
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .fileNodeSharedBounds("bento_container_analyzer", cornerRadius = 0.dp)
            .background(palette.primaryBg)
    ) {
        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Fixed Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .pressScale()
                        .testTag("analyzer_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
                }
                Text(
                    text = "Storage Analyzer",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.primaryText,
                    modifier = Modifier
                        .weight(1f)
                        .fileNodeSharedElement("bento_title_analyzer"),
                )
                TextButton(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        xRayMode = !xRayMode
                    },
                    modifier = Modifier.pressScale(),
                ) {
                    Text(if (xRayMode) "Overview" else "X-Ray", color = palette.accent, fontWeight = FontWeight.SemiBold)
                }
                IconButton(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.runStorageAnalysis(mode = selectedScanMode)
                    },
                    modifier = Modifier.pressScale(),
                ) {
                    Icon(Icons.Outlined.Refresh, "Rescan storage", tint = palette.primaryText)
                }
            }

            AnimatedContent(
                targetState = xRayMode,
                transitionSpec = {
                    if (motion.effectivelyReduced) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        val dir = if (targetState) 1 else -1
                        (slideInHorizontally(motion.precisionSpring()) { (it * 0.18f * dir).toInt() } + fadeIn(motion.fastTween(180)))
                            .togetherWith(slideOutHorizontally(motion.fastTween(140)) { (-it * 0.12f * dir).toInt() } + fadeOut(motion.fastTween(110)))
                    }
                },
                label = "analyzerModeTransition",
                modifier = Modifier.weight(1f),
            ) { isXRay ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item {
                        val scopeSelection = if (scopeRoots.isEmpty()) {
                            listOf(com.example.ui.components.ENTIRE_ACCESSIBLE_STORAGE)
                        } else {
                            scopeRoots
                        }
                        com.example.ui.components.SourceSelectionCard(
                            title = "Analysis Scope",
                            emptyText = "Entire Accessible Storage",
                            selectedPaths = scopeSelection,
                            config = com.example.ui.components.ToolPickerPresets.analyzerScope(),
                            viewModel = viewModel,
                            icon = Icons.Outlined.Folder,
                            allowManualEntry = false,
                            cardTestTag = "analyzer_scope_card",
                            onPathsChanged = { chosen ->
                                val nextScope = if (chosen.isEmpty() || com.example.ui.components.ENTIRE_ACCESSIBLE_STORAGE in chosen) {
                                    emptyList()
                                } else {
                                    chosen
                                }
                                if (findings.isScanning) {
                                    pendingScopeChange = nextScope
                                } else {
                                    viewModel.setAnalyzerScopeRoots(nextScope)
                                    viewModel.runStorageAnalysis(nextScope, mode = selectedScanMode)
                                }
                            },
                        )
                    }

                    // Scan Mode Selector (Quick / Standard / Deep)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                ScanMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = selectedScanMode == mode,
                                        onClick = {
                                            selectedScanMode = mode
                                            viewModel.runStorageAnalysis(mode = mode)
                                        },
                                        label = { Text(mode.label) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .pressScale()
                                            .testTag("scan_mode_${mode.name.lowercase()}"),
                                    )
                                }
                            }
                            Text(
                                text = selectedScanMode.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryText,
                            )
                        }
                    }

                    // Cancellable / Pausable Scan Status Card
                    if (scanProgress.state != ScanLifecycleState.IDLE && scanProgress.state != ScanLifecycleState.COMPLETED) {
                        item {
                            Surface(
                                color = palette.darkSurface,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("scan_status_card"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (scanProgress.state == ScanLifecycleState.SCANNING) {
                                            NineDotLoadingIndicator(size = 20.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = when (scanProgress.state) {
                                                    ScanLifecycleState.PAUSED -> "Paused · ${scanProgress.phase.label}"
                                                    ScanLifecycleState.CANCELLING -> "Cancelling scan..."
                                                    ScanLifecycleState.CANCELLED -> "Cancelled · Partial results preserved"
                                                    ScanLifecycleState.PARTIALLY_COMPLETED -> "Partially completed · ${scanProgress.inaccessibleFolders} restricted"
                                                    ScanLifecycleState.FAILED -> scanProgress.errorMessage ?: "Scan failed"
                                                    else -> scanProgress.phase.label
                                                },
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = palette.onDarkSurface,
                                            )
                                            if (!scanProgress.isMinimized && scanProgress.currentFolder.isNotBlank()) {
                                                Text(
                                                    text = scanProgress.currentFolder,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = palette.onDarkSurfaceSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        IconButton(onClick = { viewModel.toggleMinimizeStorageScan() }) {
                                            Icon(
                                                imageVector = if (scanProgress.isMinimized) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                                                contentDescription = "Minimize",
                                                tint = palette.onDarkSurfaceSecondary,
                                            )
                                        }
                                    }

                                    if (!scanProgress.isMinimized) {
                                        val isActive = scanProgress.state == ScanLifecycleState.SCANNING || scanProgress.state == ScanLifecycleState.PAUSED
                                        if (isActive) {
                                            val prog = scanProgress.progressFraction
                                            if (prog != null) {
                                                LinearProgressIndicator(
                                                    progress = { prog },
                                                    color = palette.accent,
                                                    trackColor = palette.onDarkSurfaceSecondary.copy(alpha = 0.25f),
                                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                                )
                                            } else {
                                                LinearProgressIndicator(
                                                    color = palette.accent,
                                                    trackColor = palette.onDarkSurfaceSecondary.copy(alpha = 0.25f),
                                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                                )
                                            }
                                        }

                                        Text(
                                            text = "${scanProgress.filesDiscovered} files · ${scanProgress.foldersScanned} folders · ${FormatUtils.formatBytes(scanProgress.bytesAnalyzed)} · ${(scanProgress.elapsedMs / 1000L)}s",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.onDarkSurfaceSecondary,
                                        )

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (scanProgress.supportsPause && (scanProgress.state == ScanLifecycleState.SCANNING || scanProgress.state == ScanLifecycleState.PAUSED)) {
                                                TextButton(
                                                    onClick = {
                                                        if (scanProgress.state == ScanLifecycleState.PAUSED) viewModel.resumeStorageScan()
                                                        else viewModel.pauseStorageScan()
                                                    },
                                                    modifier = Modifier.testTag("scan_pause_resume_button"),
                                                ) {
                                                    Icon(
                                                        if (scanProgress.state == ScanLifecycleState.PAUSED) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                                        null,
                                                        tint = palette.onDarkSurface,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        if (scanProgress.state == ScanLifecycleState.PAUSED) "Resume" else "Pause",
                                                        color = palette.onDarkSurface,
                                                    )
                                                }
                                            }
                                            if (scanProgress.state == ScanLifecycleState.SCANNING || scanProgress.state == ScanLifecycleState.PAUSED) {
                                                TextButton(
                                                    onClick = { viewModel.cancelStorageScan() },
                                                    modifier = Modifier.testTag("scan_cancel_button"),
                                                ) {
                                                    Icon(Icons.Outlined.Cancel, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Cancel", color = palette.accent)
                                                }
                                            } else if (scanProgress.state == ScanLifecycleState.CANCELLED || scanProgress.state == ScanLifecycleState.FAILED) {
                                                TextButton(
                                                    onClick = { viewModel.runStorageAnalysis(mode = selectedScanMode) },
                                                ) {
                                                    Text("Rescan", color = palette.accent)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isXRay) {
                        item {
                            SectionHeaderLabel("Storage X-Ray · Folder Map")
                        }
                item {
                    Surface(
                        color = palette.cardBg,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    File(xRayPath).parentFile?.takeIf { it.canRead() }
                                        ?.let { viewModel.loadXRayFolder(it.absolutePath) }
                                },
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Up", tint = palette.primaryText)
                            }
                            Text(
                                text = xRayPath,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                items(xRayNodes, key = { it.path }) { node ->
                    val animFrac by animateFloatAsState(
                        targetValue = node.percentageOfParent.coerceIn(0f, 1f),
                        animationSpec = if (!motion.allowChartAnimation || motion.effectivelyReduced) snap() else motion.precisionSpring(),
                        label = "xrayBar_${node.path}",
                    )
                    Surface(
                        color = palette.secondaryBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .pressScale()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                val f = File(node.path)
                                if (f.isDirectory) viewModel.loadXRayFolder(node.path)
                                else onOpenFileViewer(node.path)
                            },
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = node.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.primaryText,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = FormatUtils.formatBytes(node.sizeBytes),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.primaryText,
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { animFrac },
                                color = if (node.percentageOfParent > 0.35f) palette.accent else palette.darkSurface,
                                trackColor = palette.divider,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${(node.percentageOfParent * 100).toInt()}% of folder · ${node.fileCount} items",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondaryText,
                            )
                        }
                    }
                }
            } else {
                // Dotted Circular Storage Chart + Interactive Legend matching Reference Screen 4
                item {
                    val activeSeg = segments.firstOrNull { it.label == highlightedCategory }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        DottedCategoryChart(
                            segments = segments,
                            totalBytes = breakdown.totalBytes,
                            centerTitle = FormatUtils.formatBytes(activeSeg?.bytes ?: breakdown.totalBytes),
                            centerSubtitle = activeSeg?.label ?: "Total",
                            size = 152.dp,
                            highlightedLabel = highlightedCategory,
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            segments.forEach { seg ->
                                val isHighlighted = highlightedCategory == seg.label
                                val rowBg by animateColorAsState(
                                    targetValue = if (isHighlighted) palette.cardBg else palette.primaryBg.copy(alpha = 0f),
                                    animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(140),
                                    label = "segHighlight_${seg.label}",
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressScale(pressedScale = 0.985f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(rowBg)
                                        .clickable {
                                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            highlightedCategory = if (isHighlighted) null else seg.label
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(seg.color)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = seg.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Normal,
                                        ),
                                        color = if (isHighlighted) palette.primaryText else palette.secondaryText,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = FormatUtils.formatBytes(seg.bytes),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.primaryText,
                                    )
                                }
                            }
                        }
                    }
                }

                // Black Used / Free Split Summary Card (shared container target from Home Storage Card)
                item {
                    Surface(
                        color = palette.darkSurface,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .fileNodeSharedBounds("home_storage_card", cornerRadius = 22.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp, horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Layers, null, tint = palette.onDarkSurfaceSecondary, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = FormatUtils.formatBytes(breakdown.usedBytes),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = palette.onDarkSurface,
                                    )
                                    Text("Used", style = MaterialTheme.typography.bodySmall, color = palette.onDarkSurfaceSecondary)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(36.dp)
                                    .background(palette.onDarkSurfaceSecondary.copy(alpha = 0.25f))
                            )
                            Spacer(modifier = Modifier.width(18.dp))
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Storage, null, tint = palette.onDarkSurfaceSecondary, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = FormatUtils.formatBytes(breakdown.freeBytes),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = palette.onDarkSurface,
                                    )
                                    Text("Free", style = MaterialTheme.typography.bodySmall, color = palette.onDarkSurfaceSecondary)
                                }
                            }
                        }
                    }
                }

                // Analysis Rows matching Reference Screen 4
                item {
                    Column {
                        AnalyzerFindingRow(
                            icon = Icons.Outlined.Folder,
                            title = "Large Files",
                            subtitle = "> 50 MB · ${findings.largeFiles.size} files (${FormatUtils.formatBytes(findings.largeFiles.sumOf { it.sizeBytes })})",
                        ) {
                            activeFindingTitle = "Large Files"
                            activeFindingFiles = findings.largeFiles
                        }
                        HorizontalDivider(color = palette.divider)
                        AnalyzerFindingRow(
                            icon = Icons.Outlined.ContentCopy,
                            title = "Duplicate Files",
                            subtitle = "${FormatUtils.formatBytes(findings.duplicateGroups.sumOf { it.reclaimableBytes })} reclaimable · ${findings.duplicateGroups.sumOf { it.files.size }} files",
                        ) {
                            activeFindingTitle = "Duplicate Files"
                            activeFindingFiles = findings.duplicateGroups.flatMap { it.files }
                        }
                        HorizontalDivider(color = palette.divider)
                        AnalyzerFindingRow(
                            icon = Icons.Outlined.FolderOff,
                            title = "Empty Folders",
                            subtitle = "${findings.emptyFolders.size} folders",
                        ) {
                            activeFindingTitle = "Empty Folders"
                            activeFindingFiles = findings.emptyFolders
                        }
                        HorizontalDivider(color = palette.divider)
                        AnalyzerFindingRow(
                            icon = Icons.Outlined.Schedule,
                            title = "Old Files",
                            subtitle = "> 6 months · ${FormatUtils.formatBytes(findings.oldFiles.sumOf { it.sizeBytes })}",
                        ) {
                            activeFindingTitle = "Old Files"
                            activeFindingFiles = findings.oldFiles
                        }
                        HorizontalDivider(color = palette.divider)
                        AnalyzerFindingRow(
                            icon = Icons.Outlined.Memory,
                            title = "Accessible Cache",
                            subtitle = "${FormatUtils.formatBytes(findings.cleanableCacheFiles.sumOf { it.sizeBytes })} (app-accessible only)",
                        ) {
                            activeFindingTitle = "Accessible Cache"
                            activeFindingFiles = findings.cleanableCacheFiles
                        }
                        HorizontalDivider(color = palette.divider)
                        AnalyzerFindingRow(
                            icon = Icons.Outlined.Archive,
                            title = "Unused Archives",
                            subtitle = "${findings.unusedArchives.size} files · ${FormatUtils.formatBytes(findings.unusedArchives.sumOf { it.sizeBytes })}",
                        ) {
                            activeFindingTitle = "Unused Archives"
                            activeFindingFiles = findings.unusedArchives
                        }
                    }
                }

                if (findings.lastScannedAt > 0L) {
                    item {
                        Text(
                            text = "Scanned ${findings.scannedDirectories} accessible directories" +
                                if (findings.inaccessibleDirectories > 0) " · ${findings.inaccessibleDirectories} restricted" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondaryText,
                        )
                    }
                }
            }
                }
            }
        }

        // Dedicated Non-Overlapping Smart Cleanup Bottom Action Bar
        Surface(
            color = palette.primaryBg,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = palette.divider, thickness = 0.6.dp)
                if (findings.isScanning || findings.isPartial) {
                    Text(
                        text = if (findings.isScanning) {
                            "Scan in progress — cleanup recommendations are partial"
                        } else {
                            "Partial scan results — run Standard or Deep scan for full coverage"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.secondaryText,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
                    )
                }
                Button(
                    onClick = { showCleanupSheet = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .height(54.dp)
                        .pressScale()
                        .testTag("smart_cleanup_button"),
                ) {
                    Icon(Icons.Outlined.CleaningServices, null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        if (findings.isScanning) "Review Partial Cleanup" else "Smart Cleanup",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
    }

    if (pendingScopeChange != null) {
        AlertDialog(
            onDismissRequest = { pendingScopeChange = null },
            title = { Text("Change Analysis Scope?") },
            text = { Text("A storage scan is currently running. Cancel the current scan and start analyzing the new scope?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val next = pendingScopeChange!!
                        pendingScopeChange = null
                        viewModel.cancelStorageScan()
                        viewModel.setAnalyzerScopeRoots(next)
                        viewModel.runStorageAnalysis(next, mode = selectedScanMode)
                    },
                ) { Text("Switch Scope", color = palette.accent) }
            },
            dismissButton = {
                TextButton(onClick = { pendingScopeChange = null }) { Text("Keep Scanning") }
            },
        )
    }

    // Finding Detail Sheet
    if (activeFindingTitle != null) {
        ModalBottomSheet(
            onDismissRequest = { activeFindingTitle = null },
            containerColor = palette.secondaryBg,
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(activeFindingTitle!!, style = MaterialTheme.typography.titleLarge, color = palette.primaryText)
                Spacer(modifier = Modifier.height(8.dp))
                if (activeFindingFiles.isEmpty()) {
                    Text("No matching items detected in accessible storage.", color = palette.secondaryText, modifier = Modifier.padding(vertical = 20.dp))
                } else {
                    LazyColumn(modifier = Modifier.height(340.dp)) {
                        items(activeFindingFiles, key = { it.path }) { item ->
                            Column(modifier = Modifier.animateItem()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressScale(pressedScale = 0.985f)
                                        .clickable {
                                            if (!item.isDirectory) onOpenFileViewer(item.path)
                                        }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.name, style = MaterialTheme.typography.titleSmall, color = palette.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${FormatUtils.formatBytes(item.sizeBytes)} · ${item.parentPath}", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(
                                        onClick = {
                                            viewModel.deletePaths(listOf(item.path))
                                            activeFindingFiles = activeFindingFiles.filterNot { it.path == item.path }
                                        },
                                        modifier = Modifier.pressScale(),
                                    ) {
                                        Icon(Icons.Outlined.DeleteOutline, "Delete", tint = palette.accent)
                                    }
                                }
                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Smart Cleanup Review Sheet
    if (showCleanupSheet) {
        val selectedTotal = cleanupCandidates.filter { it.selected }.sumOf { it.item.sizeBytes }
        val selectedCount = cleanupCandidates.count { it.selected }
        ModalBottomSheet(
            onDismissRequest = { showCleanupSheet = false },
            containerColor = palette.secondaryBg,
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("Smart Cleanup Review", style = MaterialTheme.typography.titleLarge, color = palette.primaryText)
                Text(
                    "Nothing is deleted automatically. Review each suggested item below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (cleanupCandidates.isEmpty()) {
                    Text(
                        "No safe cleanup candidates found right now.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(320.dp)) {
                        items(cleanupCandidates, key = { it.item.path }) { cand ->
                            Column(modifier = Modifier.animateItem()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressScale(pressedScale = 0.985f)
                                        .clickable { viewModel.toggleCleanupCandidate(cand.item.path) }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = cand.selected,
                                        onCheckedChange = { viewModel.toggleCleanupCandidate(cand.item.path) },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cand.item.name, style = MaterialTheme.typography.titleSmall, color = palette.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${cand.reason} · ${cand.riskLevel.label} · ${FormatUtils.formatBytes(cand.item.sizeBytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (cand.riskLevel == RiskLevel.HIGH) palette.accent else palette.secondaryText,
                                        )
                                    }
                                }
                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { confirmCleanupDialog = true },
                        enabled = selectedCount > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Clean $selectedCount item(s) · Save ${FormatUtils.formatBytes(selectedTotal)}")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (confirmCleanupDialog) {
        val selectedCount = cleanupCandidates.count { it.selected }
        AlertDialog(
            onDismissRequest = { confirmCleanupDialog = false },
            title = { Text("Confirm Cleanup") },
            text = { Text("Permanently remove $selectedCount selected item(s)? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmCleanupDialog = false
                    showCleanupSheet = false
                    viewModel.executeSmartCleanup()
                }) { Text("Clean Now", color = palette.accent) }
            },
            dismissButton = {
                TextButton(onClick = { confirmCleanupDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AnalyzerFindingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(pressedScale = 0.985f)
            .clickable {
                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, title, tint = palette.primaryText, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = palette.primaryText)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = palette.secondaryText)
    }
}
