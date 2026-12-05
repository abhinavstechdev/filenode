package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.engine.BatchRenameMode
import com.example.data.model.FileCategory
import com.example.data.model.FileNodeItem
import com.example.ui.FileNodeViewModel
import com.example.ui.components.ENTIRE_ACCESSIBLE_STORAGE
import com.example.ui.components.FileNodeEmptyState
import com.example.ui.components.NineDotLoadingIndicator
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.SourceSelectionCard
import com.example.ui.components.ToolPickerPresets
import com.example.ui.components.UniversalFilePickerSheet
import com.example.ui.components.pressScale
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.PureWhite
import com.example.ui.theme.fileNodeSharedBounds
import com.example.ui.theme.fileNodeSharedElement
import com.example.util.FormatUtils
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun BatchRenameScreen(
    initialPaths: List<String>,
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
    onPickFiles: () -> Unit = {},
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    var selectedPaths by remember(initialPaths) { mutableStateOf(initialPaths) }
    val items = remember(selectedPaths) {
        selectedPaths.mapNotNull { p ->
            val f = File(p)
            if (f.exists()) with(viewModel.fileEngine) { f.toFileNodeItem() } else null
        }
    }
    var mode by remember { mutableStateOf(BatchRenameMode.PREFIX) }
    var paramA by remember { mutableStateOf("") }
    var paramB by remember { mutableStateOf("") }
    var startNum by remember { mutableStateOf("1") }

    val previews = remember(items, mode, paramA, paramB, startNum) {
        viewModel.previewBatchRename(items, mode, paramA, paramB, startNum.toIntOrNull() ?: 1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .fileNodeSharedBounds("tool_container_batch_rename", cornerRadius = 0.dp)
            .background(palette.primaryBg),
    ) {
        SimpleToolTopBar("Batch Rename", onBack, sharedKey = "batch_rename")
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SourceSelectionCard(
                    title = "Items to Rename",
                    emptyText = "Select files or folders to batch rename",
                    selectedPaths = selectedPaths,
                    config = ToolPickerPresets.batchRename(),
                    viewModel = viewModel,
                    icon = Icons.Outlined.DriveFileRenameOutline,
                    cardTestTag = "batch_rename_source_card",
                    onPathsChanged = { selectedPaths = it },
                )
            }
            if (items.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BatchRenameMode.entries) { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = {
                                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    mode = m
                                },
                                label = { Text(m.name.replace('_', ' ')) },
                                modifier = Modifier.pressScale(),
                            )
                        }
                    }
                }
                item {
                    AnimatedContent(
                        targetState = mode,
                        transitionSpec = {
                            if (motion.effectivelyReduced) {
                                fadeIn(snap()) togetherWith fadeOut(snap())
                            } else {
                                fadeIn(motion.fastTween(150)) togetherWith fadeOut(motion.fastTween(100))
                            }
                        },
                        label = "batchRenameParamMode",
                    ) { curMode ->
                        when (curMode) {
                            BatchRenameMode.FIND_REPLACE -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(paramA, { paramA = it }, label = { Text("Find") }, modifier = Modifier.weight(1f))
                                    OutlinedTextField(paramB, { paramB = it }, label = { Text("Replace") }, modifier = Modifier.weight(1f))
                                }
                            }
                            BatchRenameMode.PREFIX, BatchRenameMode.SUFFIX -> {
                                OutlinedTextField(paramA, { paramA = it }, label = { Text("Text") }, modifier = Modifier.fillMaxWidth())
                            }
                            BatchRenameMode.SEQUENTIAL -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(paramA, { paramA = it }, label = { Text("Base Name") }, modifier = Modifier.weight(1f))
                                    OutlinedTextField(startNum, { startNum = it }, label = { Text("Start #") }, modifier = Modifier.weight(0.5f))
                                }
                            }
                            BatchRenameMode.CHANGE_EXTENSION -> {
                                OutlinedTextField(paramA, { paramA = it }, label = { Text("New Extension (warning: may affect opening)") }, modifier = Modifier.fillMaxWidth())
                            }
                            else -> Unit
                        }
                    }
                }
                item { SectionHeaderLabel("Before -> After Preview") }
                items(previews, key = { it.original.path }) { p ->
                    val nameTint by animateColorAsState(
                        targetValue = if (p.hasConflict) palette.accent else palette.primaryText,
                        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(150),
                        label = "renamePreviewTint",
                    )
                    Surface(
                        color = palette.cardBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(p.original.name, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                            Text(
                                text = "-> ${p.newName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = nameTint,
                            )
                            if (p.hasConflict) Text("Conflict with existing name", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                            if (p.isExtensionChanged) Text("Extension change warning", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = items.isNotEmpty(),
            enter = expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(160)),
            exit = shrinkVertically(motion.fastTween(140)) + fadeOut(motion.fastTween(100)),
        ) {
            val validCount = previews.count { !it.hasConflict && it.newName != it.original.name }
            Button(
                onClick = {
                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.applyBatchRename(previews)
                    onBack()
                },
                enabled = validCount > 0,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(50.dp)
                    .pressScale(enabled = validCount > 0)
                    .testTag("batch_rename_apply_button"),
            ) {
                Text("Apply Rename ($validCount)")
            }
        }
    }
}

@Composable
fun FileTimelineScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
    onOpenFileViewer: (String) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    var scopePaths by remember { mutableStateOf(listOf(ENTIRE_ACCESSIBLE_STORAGE)) }
    var grouped by remember { mutableStateOf<Map<String, List<FileNodeItem>>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }
    var showDelayedLoader by remember { mutableStateOf(false) }

    LaunchedEffect(isLoading) {
        if (isLoading) {
            delay(130L)
            showDelayedLoader = true
        } else {
            showDelayedLoader = false
        }
    }

    LaunchedEffect(scopePaths) {
        isLoading = true
        val roots = if (scopePaths.isEmpty() || ENTIRE_ACCESSIBLE_STORAGE in scopePaths) {
            viewModel.accessibleRoots()
        } else {
            scopePaths.filter { File(it).exists() && File(it).canRead() }
        }
        viewModel.fileEngine.searchFiles(
            roots = roots,
            query = "",
            useRegex = false,
            categoryFilter = FileCategory.ALL,
            includeHidden = false,
        ).also { (items, _) ->
            grouped = items.filter { !it.isDirectory }
                .sortedByDescending { it.lastModified }
                .groupBy { FormatUtils.formatShortDate(it.lastModified) }
        }
        isLoading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .fileNodeSharedBounds("tool_container_timeline", cornerRadius = 0.dp)
            .background(palette.primaryBg),
    ) {
        SimpleToolTopBar("File Timeline", onBack, sharedKey = "timeline")
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            SourceSelectionCard(
                title = "Timeline Scope",
                emptyText = "Entire Accessible Storage",
                selectedPaths = scopePaths,
                config = ToolPickerPresets.timelineScope(),
                viewModel = viewModel,
                icon = Icons.Outlined.Schedule,
                allowManualEntry = false,
                cardTestTag = "timeline_scope_card",
                onPathsChanged = { chosen ->
                    scopePaths = chosen.ifEmpty { listOf(ENTIRE_ACCESSIBLE_STORAGE) }
                },
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        val stateCode = when {
            isLoading && grouped.isEmpty() -> 0
            grouped.isEmpty() -> 1
            else -> 2
        }
        AnimatedContent(
            targetState = stateCode,
            transitionSpec = {
                if (motion.effectivelyReduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn(motion.fastTween(160)) togetherWith fadeOut(motion.fastTween(110))
                }
            },
            label = "timelineState",
            modifier = Modifier.weight(1f),
        ) { state ->
            when (state) {
                0 -> {
                    if (showDelayedLoader) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            NineDotLoadingIndicator(size = 26.dp, label = "Building timeline...")
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
                1 -> {
                    FileNodeEmptyState(
                        icon = Icons.Outlined.Schedule,
                        title = "No recent file activity",
                        subtitle = "Choose another folder or add files to see your chronological timeline.",
                    )
                }
                else -> {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        grouped.forEach { (dateLabel, list) ->
                            item(key = "hdr_$dateLabel") { SectionHeaderLabel(dateLabel) }
                            items(list, key = { it.path }) { item ->
                                Column(modifier = Modifier.animateItem()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .pressScale(pressedScale = 0.985f)
                                            .clickable { onOpenFileViewer(item.path) }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, style = MaterialTheme.typography.titleSmall, color = palette.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(item.parentPath, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(FormatUtils.formatBytes(item.sizeBytes), style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                                    }
                                    HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RecycleBinScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val entries by viewModel.recycleBin.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .fileNodeSharedBounds("tool_container_recycle_bin", cornerRadius = 0.dp)
            .background(palette.primaryBg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.pressScale()) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
            }
            Text(
                "Recycle Bin",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryText,
                modifier = Modifier
                    .weight(1f)
                    .fileNodeSharedElement("tool_title_recycle_bin"),
            )
            AnimatedVisibility(
                visible = entries.isNotEmpty(),
                enter = fadeIn(motion.fastTween(140)),
                exit = fadeOut(motion.fastTween(100)),
            ) {
                TextButton(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.emptyRecycleBin()
                    },
                    modifier = Modifier.pressScale(),
                ) {
                    Text("Empty", color = palette.accent)
                }
            }
        }
        AnimatedContent(
            targetState = entries.isEmpty(),
            transitionSpec = {
                if (motion.effectivelyReduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn(motion.fastTween(160)) togetherWith fadeOut(motion.fastTween(110))
                }
            },
            label = "recycleBinState",
            modifier = Modifier.weight(1f),
        ) { isEmpty ->
            if (isEmpty) {
                FileNodeEmptyState(
                    icon = Icons.Outlined.DeleteOutline,
                    title = "Recycle Bin is empty",
                    subtitle = "Files moved to trash appear here until restored or permanently cleared.",
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(entries, key = { it.id }) { entry ->
                        Surface(
                            color = palette.cardBg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(),
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.originalName, style = MaterialTheme.typography.titleSmall)
                                    Text("${FormatUtils.formatBytes(entry.sizeBytes)} · Deleted ${FormatUtils.formatShortDate(entry.deletedAt)}", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                                }
                                IconButton(
                                    onClick = {
                                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.restoreRecycleBinEntry(entry)
                                    },
                                    modifier = Modifier.pressScale(),
                                ) {
                                    Icon(Icons.Outlined.RestoreFromTrash, "Restore", tint = palette.primaryText)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WorkspacesScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        SimpleToolTopBar("Quick Workspaces", onBack)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Workspace Name") }, modifier = Modifier.weight(1f))
                Button(
                    onClick = {
                        viewModel.saveCurrentWorkspace(name, prefs.viewMode == com.example.data.model.ViewMode.DUAL_PANEL)
                        name = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.darkSurface, contentColor = palette.onDarkSurface),
                    modifier = Modifier.pressScale(),
                ) { Text("Save") }
            }
            AnimatedContent(
                targetState = prefs.workspaces.isEmpty(),
                transitionSpec = {
                    if (motion.effectivelyReduced) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        fadeIn(motion.fastTween(160)) togetherWith fadeOut(motion.fastTween(110))
                    }
                },
                label = "workspacesListState",
                modifier = Modifier.weight(1f),
            ) { isEmpty ->
                if (isEmpty) {
                    FileNodeEmptyState(
                        icon = Icons.Outlined.ViewCarousel,
                        title = "No saved workspaces",
                        subtitle = "Save open Explorer tabs and layout so you can restore them in one tap.",
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(prefs.workspaces, key = { it.id }) { ws ->
                            Surface(
                                color = palette.cardBg,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem()
                                    .pressScale()
                                    .clickable {
                                        viewModel.restoreWorkspace(ws)
                                        onBack()
                                    },
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(ws.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("${ws.tabPaths.size} tab(s) · ${FormatUtils.formatFullDateTime(ws.savedAt)}", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TerminalUtilityScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val logListState = rememberLazyListState()
    var cwd by remember { mutableStateOf(viewModel.defaultAccessibleRoot()) }
    var showFolderPicker by remember { mutableStateOf(false) }
    var commandInput by remember { mutableStateOf("") }
    var outputLog by remember {
        mutableStateOf(
            listOf(
                "FileNode Diagnostic Shell (in-process safe mode)",
                "Commands: help, pwd, ls, cd <dir>, stat <file>, cat <file>, mkdir <dir>, df, uname, clear",
            )
        )
    }

    LaunchedEffect(outputLog.size) {
        if (outputLog.isNotEmpty()) {
            if (motion.effectivelyReduced) {
                logListState.scrollToItem(outputLog.lastIndex)
            } else {
                logListState.animateScrollToItem(outputLog.lastIndex)
            }
        }
    }

    fun execute(cmdLine: String) {
        val parts = cmdLine.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return
        val cmd = parts[0].lowercase()
        val arg = parts.drop(1).joinToString(" ")
        val reply = when (cmd) {
            "clear" -> {
                outputLog = emptyList()
                return
            }
            "help" -> "help, pwd, ls, cd <dir>, stat <file>, cat <file>, mkdir <dir>, df, uname, clear"
            "pwd" -> cwd
            "ls" -> {
                val f = File(cwd)
                if (!f.canRead()) "Permission denied"
                else f.listFiles()?.sortedBy { it.name }?.joinToString("\n") {
                    "${if (it.isDirectory) "[DIR]" else "     "} ${it.name} (${it.length()} B)"
                } ?: "(empty)"
            }
            "cd" -> {
                val target = if (arg == "..") File(cwd).parentFile else if (arg.startsWith("/")) File(arg) else File(cwd, arg)
                if (target != null && target.exists() && target.isDirectory && target.canRead()) {
                    cwd = target.canonicalPath
                    "-> $cwd"
                } else "Cannot access directory: $arg"
            }
            "stat" -> {
                val f = if (arg.startsWith("/")) File(arg) else File(cwd, arg)
                if (!f.exists()) "Not found: $arg"
                else "Path: ${f.absolutePath}\nSize: ${f.length()} B\nModified: ${FormatUtils.formatFullDateTime(f.lastModified())}\nR=${f.canRead()} W=${f.canWrite()}"
            }
            "cat" -> {
                val f = if (arg.startsWith("/")) File(arg) else File(cwd, arg)
                if (!f.exists() || !f.isFile || !f.canRead()) "Cannot read: $arg"
                else if (f.length() > 64 * 1024) "File too large (>64KB) for terminal cat"
                else runCatching { f.readText() }.getOrDefault("Error reading file")
            }
            "mkdir" -> {
                val f = File(cwd, arg)
                if (f.mkdirs()) "Created ${f.name}" else "Failed to create $arg"
            }
            "df" -> {
                val (total, free) = viewModel.fileEngine.readStatFs(cwd)
                "Total: ${FormatUtils.formatBytes(total)} | Used: ${FormatUtils.formatBytes(total - free)} | Free: ${FormatUtils.formatBytes(free)}"
            }
            "uname" -> "Android API ${android.os.Build.VERSION.SDK_INT} (${android.os.Build.SUPPORTED_ABIS.joinToString()})"
            else -> "Unknown command '$cmd'. Type 'help'."
        }
        outputLog = (outputLog + "$ $cmdLine" + reply).takeLast(120)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .fileNodeSharedBounds("tool_container_terminal", cornerRadius = 0.dp)
            .background(palette.darkSurface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.pressScale()) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.onDarkSurface)
            }
            Text(
                text = "Terminal · ${File(cwd).name.ifEmpty { cwd }}",
                style = MaterialTheme.typography.titleMedium,
                color = palette.onDarkSurface,
                modifier = Modifier
                    .weight(1f)
                    .fileNodeSharedElement("tool_title_terminal"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            OutlinedButton(
                onClick = { showFolderPicker = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .pressScale()
                    .testTag("terminal_cwd_picker_button"),
            ) {
                Icon(Icons.Outlined.Folder, null, tint = palette.onDarkSurface, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Folder", color = palette.onDarkSurface, style = MaterialTheme.typography.labelSmall)
            }
        }
        LazyColumn(
            state = logListState,
            modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(outputLog) { line ->
                Text(
                    line,
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onDarkSurface,
                    modifier = Modifier.animateItem(),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                placeholder = { Text("Enter command (e.g. ls, df)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    execute(commandInput)
                    commandInput = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                modifier = Modifier.pressScale(),
            ) { Text("Run") }
        }
    }

    if (showFolderPicker) {
        UniversalFilePickerSheet(
            viewModel = viewModel,
            config = ToolPickerPresets.terminalCwd(),
            initialDirectory = cwd,
            onDismiss = { showFolderPicker = false },
            onConfirmSelection = { chosen ->
                showFolderPicker = false
                chosen.firstOrNull()?.let { dir ->
                    cwd = dir
                    outputLog = (outputLog + "$ cd \"$dir\"" + "-> $dir").takeLast(120)
                }
            },
        )
    }
}

@Composable
fun SimpleToolTopBar(
    title: String,
    onBack: () -> Unit,
    sharedKey: String? = null,
    trailingContent: @Composable RowScope.() -> Unit = {},
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = {
                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onBack()
            },
            modifier = Modifier.pressScale(),
        ) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = palette.primaryText,
            modifier = Modifier
                .weight(1f)
                .then(if (sharedKey != null) Modifier.fileNodeSharedElement("tool_title_$sharedKey") else Modifier),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailingContent()
    }
}
