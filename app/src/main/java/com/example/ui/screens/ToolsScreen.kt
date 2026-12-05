package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Hexagon
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.FileNodeViewModel
import com.example.ui.components.DotMatrixPattern
import com.example.ui.components.FileNodeBrandSymbol
import com.example.ui.components.FileNodeEmptyState
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.StaggeredEntrance
import com.example.ui.components.pressScale
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.fileNodeSharedBounds
import com.example.ui.theme.fileNodeSharedElement
import kotlinx.coroutines.delay

data class ToolDefinition(
    val id: String,
    val title: String,
    val section: String,
    val icon: ImageVector,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ToolsScreen(
    viewModel: FileNodeViewModel,
    onToolSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val toolsEntranceCompleted by viewModel.toolsEntranceCompleted.collectAsStateWithLifecycle()
    val playEntrance = remember { !toolsEntranceCompleted }
    var filterQuery by remember { mutableStateOf("") }
    var toolContextTarget by remember { mutableStateOf<ToolDefinition?>(null) }

    LaunchedEffect(Unit) {
        if (!toolsEntranceCompleted) {
            delay(motion.duration(440).toLong())
            viewModel.markToolsEntranceCompleted()
        }
    }

    val allTools = remember {
        listOf(
            // FILE OPERATIONS
            ToolDefinition("compress", "Compress", "FILE OPERATIONS", Icons.Outlined.Archive),
            ToolDefinition("extract", "Extract", "FILE OPERATIONS", Icons.Outlined.FolderZip),
            ToolDefinition("batch_rename", "Batch Rename", "FILE OPERATIONS", Icons.Outlined.DriveFileRenameOutline),
            ToolDefinition("file_compare", "File Compare", "FILE OPERATIONS", Icons.Outlined.CompareArrows),
            ToolDefinition("split_merge", "Split / Merge", "FILE OPERATIONS", Icons.Outlined.FileCopy),
            ToolDefinition("smart_rules", "Auto Rules", "FILE OPERATIONS", Icons.Outlined.Rule),

            // ANALYZE & CLEAN
            ToolDefinition("analyzer", "Storage Analyzer", "ANALYZE & CLEAN", Icons.Outlined.PieChart),
            ToolDefinition("duplicates", "Duplicates", "ANALYZE & CLEAN", Icons.Outlined.ContentCopy),
            ToolDefinition("large_files", "Large Files", "ANALYZE & CLEAN", Icons.Outlined.Storage),
            ToolDefinition("cleanup", "Cleanup", "ANALYZE & CLEAN", Icons.Outlined.CleaningServices),
            ToolDefinition("empty_folders", "Empty Folders", "ANALYZE & CLEAN", Icons.Outlined.FolderOff),
            ToolDefinition("timeline", "File Timeline", "ANALYZE & CLEAN", Icons.Outlined.Schedule),
            ToolDefinition("xray", "Folder X-Ray", "ANALYZE & CLEAN", Icons.Outlined.Layers),

            // ADVANCED
            ToolDefinition("app_manager", "App Manager", "ADVANCED", Icons.Outlined.Android),
            ToolDefinition("checksum", "Checksum", "ADVANCED", Icons.Outlined.Tag),
            ToolDefinition("inspector", "File Inspector", "ADVANCED", Icons.Outlined.Info),
            ToolDefinition("hex_viewer", "Hex Viewer", "ADVANCED", Icons.Outlined.Hexagon),
            ToolDefinition("text_editor", "Text Editor", "ADVANCED", Icons.Outlined.EditNote),
            ToolDefinition("network_share", "Network Share", "ADVANCED", Icons.Outlined.Wifi),
            ToolDefinition("terminal", "Terminal", "ADVANCED", Icons.Outlined.Terminal),

            // PRIVACY
            ToolDefinition("hidden_explorer", "Hidden Explorer", "PRIVACY", Icons.Outlined.VisibilityOff),
            ToolDefinition("vault", "Private Vault", "PRIVACY", Icons.Outlined.Shield),
            ToolDefinition("metadata_strip", "Strip Metadata", "PRIVACY", Icons.Outlined.Security),
            ToolDefinition("recycle_bin", "Recycle Bin", "PRIVACY", Icons.Outlined.DeleteOutline),
        )
    }

    val visibleTools = remember(allTools, filterQuery, prefs.hiddenTools) {
        allTools.filter { tool ->
            tool.id !in prefs.hiddenTools &&
                (filterQuery.isBlank() || tool.title.contains(filterQuery, ignoreCase = true))
        }
    }

    val sections = listOf("FILE OPERATIONS", "ANALYZE & CLEAN", "ADVANCED", "PRIVACY")
    val oneToOneSharedTools = remember {
        setOf(
            "batch_rename",
            "file_compare",
            "split_merge",
            "smart_rules",
            "timeline",
            "app_manager",
            "checksum",
            "network_share",
            "terminal",
            "metadata_strip",
            "recycle_bin",
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .fileNodeSharedBounds("bento_container_tools", cornerRadius = 0.dp)
            .background(palette.primaryBg),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header matching Reference Screen 3
        item {
            StaggeredEntrance(index = 0, playAnimation = playEntrance) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FileNodeBrandSymbol(size = 24.dp, dotColor = palette.primaryText, highlightAccent = true)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Tools",
                        style = MaterialTheme.typography.headlineLarge,
                        color = palette.primaryText,
                        modifier = Modifier
                            .weight(1f)
                            .fileNodeSharedElement("bento_title_tools"),
                    )
                    DotMatrixPattern(
                        modifier = Modifier.size(width = 88.dp, height = 56.dp),
                        columns = 6,
                        rows = 4,
                        playInitialWave = playEntrance,
                    )
                }
            }
        }

        item {
            StaggeredEntrance(index = 1, playAnimation = playEntrance) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text("Filter utilities... (long-press card to pin)") },
                    singleLine = true,
                    trailingIcon = {
                        AnimatedVisibility(
                            visible = filterQuery.isNotEmpty(),
                            enter = fadeIn(motion.fastTween(140)),
                            exit = fadeOut(motion.fastTween(100)),
                        ) {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(Icons.Outlined.Close, "Clear tool filter")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (visibleTools.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                    FileNodeEmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = "No matching utilities",
                        subtitle = "Clear or refine your filter query to view tools.",
                        actionLabel = if (filterQuery.isNotEmpty()) "Clear Filter" else null,
                        onAction = { filterQuery = "" },
                    )
                }
            }
        }

        sections.forEachIndexed { secIdx, sectionName ->
            val sectionTools = visibleTools.filter { it.section == sectionName }
            if (sectionTools.isNotEmpty()) {
                item(key = "hdr_$sectionName") {
                    StaggeredEntrance(index = 2 + secIdx, playAnimation = playEntrance) {
                        Column {
                            Spacer(modifier = Modifier.height(4.dp))
                            SectionHeaderLabel(sectionName)
                        }
                    }
                }
                item(key = "grid_$sectionName") {
                    StaggeredEntrance(index = 2 + secIdx, playAnimation = playEntrance) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            sectionTools.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    pair.forEach { tool ->
                                        val isPinned = tool.id in prefs.pinnedTools
                                        val hasSharedKey = tool.id in oneToOneSharedTools
                                        val bg by animateColorAsState(
                                            targetValue = if (isPinned) palette.darkSurface else palette.cardBg,
                                            animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(180),
                                            label = "toolBg_${tool.id}",
                                        )
                                        val fg by animateColorAsState(
                                            targetValue = if (isPinned) palette.onDarkSurface else palette.primaryText,
                                            animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(180),
                                            label = "toolFg_${tool.id}",
                                        )
                                        val arrowColor = if (isPinned) palette.onDarkSurfaceSecondary else palette.secondaryText
                                        Surface(
                                            color = bg,
                                            shape = RoundedCornerShape(20.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .then(
                                                    if (hasSharedKey) Modifier.fileNodeSharedBounds("tool_container_${tool.id}", cornerRadius = 20.dp)
                                                    else Modifier
                                                )
                                                .pressScale()
                                                .clip(RoundedCornerShape(20.dp))
                                                .combinedClickable(
                                                    onClick = {
                                                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onToolSelected(tool.id)
                                                    },
                                                    onLongClick = {
                                                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        toolContextTarget = tool
                                                    },
                                                )
                                                .testTag("tool_card_${tool.id}"),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(16.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.NorthEast,
                                                    contentDescription = null,
                                                    tint = arrowColor,
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .size(15.dp),
                                                )
                                                Column {
                                                    Icon(
                                                        imageVector = tool.icon,
                                                        contentDescription = tool.title,
                                                        tint = fg,
                                                        modifier = Modifier.size(24.dp),
                                                    )
                                                    Spacer(modifier = Modifier.height(14.dp))
                                                    Text(
                                                        text = tool.title,
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = fg,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = if (hasSharedKey) Modifier.fileNodeSharedElement("tool_title_${tool.id}") else Modifier,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (prefs.hiddenTools.isNotEmpty()) {
            item {
                TextButton(
                    onClick = {
                        prefs.hiddenTools.toList().forEach { viewModel.toggleHiddenTool(it) }
                    },
                    modifier = Modifier.pressScale(),
                ) {
                    Text("Restore ${prefs.hiddenTools.size} hidden tool(s)", color = palette.accent)
                }
            }
        }
    }

    if (toolContextTarget != null) {
        val t = toolContextTarget!!
        val isPinned = t.id in prefs.pinnedTools
        AlertDialog(
            onDismissRequest = { toolContextTarget = null },
            title = { Text(t.title) },
            text = { Text("Customize how '${t.title}' appears on the Tools dashboard.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.togglePinnedTool(t.id)
                    toolContextTarget = null
                }) {
                    Text(if (isPinned) "Unpin Highlight" else "Pin (Black Card)")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.toggleHiddenTool(t.id)
                    toolContextTarget = null
                }) {
                    Text("Hide Tool", color = palette.accent)
                }
            },
        )
    }
}
