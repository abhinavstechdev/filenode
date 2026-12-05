package com.example.ui.screens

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
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.FileNodeItem
import com.example.data.model.RiskLevel
import com.example.ui.FileNodeViewModel
import com.example.ui.components.DottedCategoryChart
import com.example.ui.components.RingSegment
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.PureWhite
import com.example.util.FormatUtils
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
    val breakdown by viewModel.storageBreakdown.collectAsStateWithLifecycle()
    val findings by viewModel.analyzerFindings.collectAsStateWithLifecycle()
    val analysisStatus by viewModel.analysisStatusLabel.collectAsStateWithLifecycle()
    val cleanupCandidates by viewModel.cleanupCandidates.collectAsStateWithLifecycle()
    val xRayPath by viewModel.xRayPath.collectAsStateWithLifecycle()
    val xRayNodes by viewModel.xRayNodes.collectAsStateWithLifecycle()

    var xRayMode by remember { mutableStateOf(initialFocusSection == "xray") }
    var activeFindingTitle by remember { mutableStateOf<String?>(null) }
    var activeFindingFiles by remember { mutableStateOf<List<FileNodeItem>>(emptyList()) }
    var showCleanupSheet by remember { mutableStateOf(initialFocusSection == "cleanup") }
    var confirmCleanupDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (findings.lastScannedAt == 0L && !findings.isScanning) {
            viewModel.runStorageAnalysis()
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

    val segments = remember(breakdown, palette) {
        listOf(
            RingSegment("Apps", breakdown.appsBytes, palette.accent),
            RingSegment("Videos", breakdown.videosBytes, palette.chartChartDarkDot),
            RingSegment("Images", breakdown.imagesBytes, palette.chartChartMidDot),
            RingSegment("Docs", breakdown.docsBytes, palette.chartChartLightDot),
            RingSegment("Others", breakdown.audioBytes + breakdown.archivesBytes + breakdown.othersBytes + breakdown.systemBytes, palette.chartChartFaintDot),
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.primaryBg)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("analyzer_back_button")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
                    }
                    Text(
                        text = "Storage Analyzer",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.primaryText,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { xRayMode = !xRayMode }) {
                        Text(if (xRayMode) "Overview" else "X-Ray", color = palette.accent, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = { viewModel.runStorageAnalysis() }) {
                        Icon(Icons.Outlined.Refresh, "Rescan storage", tint = palette.primaryText)
                    }
                }
            }

            if (findings.isScanning) {
                item {
                    Column {
                        LinearProgressIndicator(
                            color = palette.accent,
                            trackColor = palette.divider,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = analysisStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondaryText,
                        )
                    }
                }
            }

            if (xRayMode) {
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
                items(xRayNodes) { node ->
                    Surface(
                        color = palette.secondaryBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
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
                                progress = { node.percentageOfParent.coerceIn(0f, 1f) },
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
                // Dotted Circular Storage Chart + Legend matching Reference Screen 4
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        DottedCategoryChart(
                            segments = segments,
                            totalBytes = breakdown.totalBytes,
                            centerTitle = FormatUtils.formatBytes(breakdown.totalBytes),
                            centerSubtitle = "Total",
                            size = 152.dp,
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            segments.forEach { seg ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(seg.color)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = seg.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.secondaryText,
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

                // Black Used / Free Split Summary Card
                item {
                    Surface(
                        color = palette.darkSurface,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth(),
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

        // Prominent Red Smart Cleanup CTA at bottom
        Button(
            onClick = { showCleanupSheet = true },
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .height(54.dp)
                .testTag("smart_cleanup_button"),
        ) {
            Icon(Icons.Outlined.CleaningServices, null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text("Smart Cleanup", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        }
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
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
                                IconButton(onClick = {
                                    viewModel.deletePaths(listOf(item.path))
                                    activeFindingFiles = activeFindingFiles.filterNot { it.path == item.path }
                                }) {
                                    Icon(Icons.Outlined.DeleteOutline, "Delete", tint = palette.accent)
                                }
                            }
                            HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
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
