package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ArchiveFormat
import com.example.data.model.CompressionLevel
import com.example.data.model.OperationStatus
import com.example.data.model.OperationType
import com.example.ui.FileNodeViewModel
import com.example.ui.components.ArchiveMotionGlyph
import com.example.ui.components.ContextAwareFabMenu
import com.example.ui.components.DestinationSelectionCard
import com.example.ui.components.FabMenuAction
import com.example.ui.components.NineDotLoadingIndicator
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.SourceSelectionCard
import com.example.ui.components.ToolPickerPresets
import com.example.ui.components.UniversalFilePickerSheet
import com.example.ui.components.UniversalSelectionValidator
import com.example.ui.components.pressScale
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.PureWhite
import com.example.ui.theme.fileNodeSharedBounds
import com.example.ui.theme.fileNodeSharedElement
import com.example.util.FormatUtils
import java.io.File

@Composable
fun ArchiveManagerScreen(
    viewModel: FileNodeViewModel,
    initialArchiveToBrowse: String? = null,
    initialPathsToCompress: List<String> = emptyList(),
    initialDestinationFolder: String? = null,
    onBack: () -> Unit,
    onPickFilesForArchive: () -> Unit = {},
    onPickArchiveToExtract: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val archiveState by viewModel.archiveState.collectAsStateWithLifecycle()
    val operations by viewModel.operations.collectAsStateWithLifecycle()

    var showCreateForm by remember { mutableStateOf(initialPathsToCompress.isNotEmpty()) }
    var sourcePaths by remember(initialPathsToCompress) { mutableStateOf(initialPathsToCompress) }
    var archiveName by remember(initialPathsToCompress) {
        val suggested = initialPathsToCompress.firstOrNull()?.let { File(it).nameWithoutExtension }?.takeIf { it.isNotBlank() }
            ?: "FileNode_Archive"
        mutableStateOf(suggested)
    }
    var destFolder by remember(initialDestinationFolder, initialPathsToCompress) {
        val initialDest = initialDestinationFolder?.takeIf { it.isNotBlank() }
            ?: viewModel.getLastToolDestination("compress").takeIf { it.isNotBlank() }
            ?: initialPathsToCompress.firstOrNull()?.let { File(it).parent }
            ?: viewModel.defaultAccessibleRoot()
        mutableStateOf(initialDest)
    }
    var extractDestFolder by remember {
        mutableStateOf(viewModel.getLastToolDestination("extract").ifBlank { viewModel.defaultAccessibleRoot() })
    }
    var selectedFormat by remember { mutableStateOf(ArchiveFormat.ZIP) }
    var selectedLevel by remember { mutableStateOf(CompressionLevel.NORMAL) }
    var password by remember { mutableStateOf("") }
    var splitSizeMb by remember { mutableStateOf("") }
    var showArchiveSourcePicker by remember { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }
    var extractPasswordDialog by remember { mutableStateOf(false) }
    var extractPassword by remember { mutableStateOf("") }

    BackHandler(enabled = fabExpanded || showCreateForm) {
        if (fabExpanded) fabExpanded = false else showCreateForm = false
    }

    LaunchedEffect(initialArchiveToBrowse) {
        if (!initialArchiveToBrowse.isNullOrEmpty()) {
            viewModel.openArchive(initialArchiveToBrowse)
            File(initialArchiveToBrowse).parent?.let { parent ->
                if (viewModel.getLastToolDestination("extract").isBlank()) {
                    extractDestFolder = parent
                }
            }
        }
    }

    var dismissedOpIds by remember { mutableStateOf(setOf<String>()) }
    val activeArchiveOps = operations.filter {
        (it.type == OperationType.ARCHIVE_CREATE || it.type == OperationType.ARCHIVE_EXTRACT) &&
            it.id !in dismissedOpIds
    }.take(3)

    Box(
        modifier = modifier
            .fillMaxSize()
            .fileNodeSharedBounds("bento_container_archive", cornerRadius = 0.dp)
            .background(palette.primaryBg),
    ) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    if (showCreateForm) showCreateForm = false else onBack()
                },
                modifier = Modifier.pressScale(),
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
            }
            Icon(
                Icons.Outlined.Archive,
                null,
                tint = palette.primaryText,
                modifier = Modifier
                    .size(22.dp)
                    .fileNodeSharedElement("bento_icon_archive"),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (showCreateForm) "Create Archive" else "Archive Manager",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryText,
                modifier = Modifier
                    .weight(1f)
                    .fileNodeSharedElement("bento_title_archive"),
            )
            AnimatedVisibility(
                visible = !showCreateForm,
                enter = fadeIn(motion.fastTween(140)),
                exit = fadeOut(motion.fastTween(100)),
            ) {
                TextButton(onClick = { showCreateForm = true }, modifier = Modifier.pressScale()) {
                    Text("New", color = palette.accent, fontWeight = FontWeight.Bold)
                }
            }
        }

        AnimatedContent(
            targetState = showCreateForm,
            transitionSpec = {
                if (motion.effectivelyReduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    val dir = if (targetState) 1 else -1
                    (slideInHorizontally(motion.precisionSpring()) { (it * 0.22f * dir).toInt() } + fadeIn(motion.fastTween(180)))
                        .togetherWith(slideOutHorizontally(motion.fastTween(150)) { (-it * 0.14f * dir).toInt() } + fadeOut(motion.fastTween(110)))
                }
            },
            label = "archiveFormTransition",
            modifier = Modifier.weight(1f),
        ) { createMode ->
        if (createMode) {
            val sourceTotalBytes = remember(sourcePaths) {
                sourcePaths.sumOf { path ->
                    val f = File(path)
                    if (f.exists()) viewModel.fileEngine.calculateSize(f) else 0L
                }
            }
            val destValidation = remember(destFolder, sourceTotalBytes, archiveName, selectedFormat) {
                val outName = "${archiveName.trim().ifEmpty { "FileNode_Archive" }}.${selectedFormat.extension}"
                UniversalSelectionValidator.validateDestination(
                    destDir = destFolder,
                    requiredBytes = sourceTotalBytes,
                    expectedOutputFileName = outName,
                    readStatFs = { viewModel.fileEngine.readStatFs(it) },
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    SourceSelectionCard(
                        title = "Source Files & Folders (${sourcePaths.size})",
                        emptyText = "Choose files or folders to compress",
                        selectedPaths = sourcePaths,
                        config = ToolPickerPresets.compress(),
                        viewModel = viewModel,
                        icon = Icons.Outlined.Archive,
                        cardTestTag = "archive_source_card",
                        onPathsChanged = { chosen ->
                            sourcePaths = chosen
                            if (archiveName == "FileNode_Archive" && chosen.isNotEmpty()) {
                                val stem = File(chosen.first()).nameWithoutExtension
                                if (stem.isNotBlank()) archiveName = stem
                            }
                        },
                    )
                }
                item {
                    OutlinedTextField(
                        value = archiveName,
                        onValueChange = { archiveName = it },
                        label = { Text("Archive Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    DestinationSelectionCard(
                        title = "Destination Folder",
                        toolId = "compress",
                        destinationPath = destFolder,
                        viewModel = viewModel,
                        sameAsSourcePath = sourcePaths.firstOrNull()?.let { File(it).parent },
                        requiredBytes = sourceTotalBytes,
                        expectedOutputFileName = "${archiveName.trim().ifEmpty { "FileNode_Archive" }}.${selectedFormat.extension}",
                        cardTestTag = "archive_dest_card",
                        onDestinationSelected = { destFolder = it },
                    )
                }
                item {
                    SectionHeaderLabel("Format (Creation Supported)")
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ArchiveFormat.entries.filter { it.supportsCreation }) { fmt ->
                            FilterChip(
                                selected = selectedFormat == fmt,
                                onClick = { selectedFormat = fmt },
                                label = { Text(fmt.displayName) },
                                modifier = Modifier.pressScale(),
                            )
                        }
                    }
                }
                item {
                    SectionHeaderLabel("Compression Level")
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CompressionLevel.entries) { lvl ->
                            FilterChip(
                                selected = selectedLevel == lvl,
                                onClick = { selectedLevel = lvl },
                                label = { Text(lvl.label) },
                                modifier = Modifier.pressScale(),
                            )
                        }
                    }
                }
                item {
                    AnimatedVisibility(
                        visible = selectedFormat.supportsPassword,
                        enter = expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(150)),
                        exit = shrinkVertically(motion.fastTween(140)) + fadeOut(motion.fastTween(100)),
                    ) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Optional AES-256 Password") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                item {
                    AnimatedVisibility(
                        visible = selectedFormat.supportsSplit,
                        enter = expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(150)),
                        exit = shrinkVertically(motion.fastTween(140)) + fadeOut(motion.fastTween(100)),
                    ) {
                        OutlinedTextField(
                            value = splitSizeMb,
                            onValueChange = { splitSizeMb = it },
                            label = { Text("Optional Split Size (MB, e.g. 50)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.rememberToolDestination("compress", destFolder)
                            viewModel.createArchive(
                                sourcePaths = sourcePaths,
                                destinationDir = destFolder,
                                archiveName = archiveName,
                                format = selectedFormat,
                                level = selectedLevel,
                                password = password.takeIf { it.isNotEmpty() },
                                splitMb = splitSizeMb.toLongOrNull(),
                            )
                            showCreateForm = false
                        },
                        enabled = sourcePaths.isNotEmpty() && destValidation.isValid,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .pressScale(enabled = sourcePaths.isNotEmpty() && destValidation.isValid)
                            .testTag("create_archive_confirm_button"),
                    ) {
                        Text("Create Archive", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Hero Action Card
                item {
                    Surface(
                        color = palette.darkSurface,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.FolderZip, null, tint = palette.onDarkSurface, modifier = Modifier.size(34.dp))
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        "Compress & Extract",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = palette.onDarkSurface,
                                    )
                                    Text(
                                        "Create & Extract: ZIP, 7Z, TAR, GZ, BZ2, XZ · RAR: Header Inspect",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.onDarkSurfaceSecondary,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { showCreateForm = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                                    modifier = Modifier.weight(1f).pressScale(),
                                ) {
                                    Text("Create Archive")
                                }
                                OutlinedButton(
                                    onClick = { showArchiveSourcePicker = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .pressScale()
                                        .testTag("archive_browse_device_button"),
                                ) {
                                    Text("Browse / Extract", color = palette.onDarkSurface)
                                }
                            }
                        }
                    }
                }

                // Direct visual Archive Selection Card
                item {
                    val activePath = archiveState.activeArchivePath
                    SourceSelectionCard(
                        title = "Archive to Extract or Inspect",
                        emptyText = "Select archive (.zip, .7z, .tar, .gz, .bz2, .xz, .rar)",
                        selectedPaths = if (!activePath.isNullOrBlank()) listOf(activePath) else emptyList(),
                        config = ToolPickerPresets.extract(),
                        viewModel = viewModel,
                        icon = Icons.Outlined.FolderZip,
                        cardTestTag = "archive_extract_source_card",
                        onPathsChanged = { chosen ->
                            chosen.firstOrNull()?.let { archPath ->
                                viewModel.openArchive(archPath)
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onPickArchiveToExtract) {
                            Text("Import via Android System Picker", style = MaterialTheme.typography.labelSmall, color = palette.secondaryText)
                        }
                    }
                }

                // Archive Operations with Geometric Converging/Diverging Motion Glyph
                if (activeArchiveOps.isNotEmpty()) {
                    item { SectionHeaderLabel("Archive Operations") }
                    items(activeArchiveOps, key = { it.id }) { op ->
                        Surface(
                            color = palette.cardBg,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ArchiveMotionGlyph(
                                    type = op.type,
                                    status = op.status,
                                    progress = op.progress,
                                    size = 76.dp,
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(op.title, style = MaterialTheme.typography.titleSmall, color = palette.primaryText)
                                    Text(
                                        text = when (op.status) {
                                            OperationStatus.COMPLETED -> "Completed · ${(op.progress * 100).toInt()}%"
                                            OperationStatus.FAILED -> op.errorMessage ?: "Operation failed"
                                            OperationStatus.CANCELLED -> "Cancelled"
                                            else -> op.currentItem
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (op.status == OperationStatus.FAILED) palette.accent else palette.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${FormatUtils.formatBytes(op.processedBytes)} / ${FormatUtils.formatBytes(op.totalBytes)} · ${FormatUtils.formatBytes(op.speedBytesPerSec)}/s · ETA ${FormatUtils.formatEta(op.etaSeconds)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.secondaryText,
                                    )
                                }
                                if (op.status == OperationStatus.RUNNING || op.status == OperationStatus.PAUSED) {
                                    IconButton(onClick = { viewModel.togglePauseTask(op.id) }) {
                                        Icon(if (op.status == OperationStatus.PAUSED) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, "Pause/Resume")
                                    }
                                    IconButton(onClick = { viewModel.cancelTask(op.id) }) {
                                        Icon(Icons.Outlined.Close, "Cancel", tint = palette.accent)
                                    }
                                } else {
                                    IconButton(onClick = { dismissedOpIds = dismissedOpIds + op.id }) {
                                        Icon(Icons.Outlined.Close, "Dismiss", tint = palette.secondaryText)
                                    }
                                }
                            }
                        }
                    }
                }

                // Browsed Archive Contents + Extraction Destination Selection Card
                if (archiveState.activeArchivePath != null) {
                    val archPath = archiveState.activeArchivePath!!
                    val archFile = File(archPath)
                    val requiredUncompressed = archiveState.entries.sumOf { it.uncompressedSize.coerceAtLeast(0L) }
                    item {
                        DestinationSelectionCard(
                            title = "Extract Destination",
                            toolId = "extract",
                            destinationPath = extractDestFolder,
                            viewModel = viewModel,
                            sameAsSourcePath = archFile.parent,
                            requiredBytes = requiredUncompressed,
                            cardTestTag = "archive_extract_dest_card",
                            onDestinationSelected = { extractDestFolder = it },
                        )
                    }
                    item {
                        SectionHeaderLabel("Inspecting · ${archFile.name}")
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val targetSub = File(extractDestFolder, archFile.nameWithoutExtension)
                                    viewModel.rememberToolDestination("extract", extractDestFolder)
                                    val selected = archiveState.selectedEntries.takeIf { it.isNotEmpty() }
                                    viewModel.extractArchive(archPath, targetSub.absolutePath, extractPassword.takeIf { it.isNotEmpty() }, selected)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.darkSurface, contentColor = palette.onDarkSurface),
                                modifier = Modifier.pressScale(),
                            ) {
                                Text(if (archiveState.selectedEntries.isEmpty()) "Extract All" else "Extract (${archiveState.selectedEntries.size})")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.testArchiveIntegrity(archPath, extractPassword.takeIf { it.isNotEmpty() })
                                },
                                modifier = Modifier.pressScale(),
                            ) {
                                Icon(Icons.Outlined.Verified, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Test Integrity")
                            }
                        }
                    }
                    if (archiveState.isLoading) {
                        item { NineDotLoadingIndicator(size = 24.dp, label = "Reading archive structure...") }
                    }
                    archiveState.error?.let { err ->
                        item {
                            Surface(color = palette.cardBg, shape = RoundedCornerShape(12.dp)) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(err, color = palette.accent, style = MaterialTheme.typography.bodySmall)
                                    if (archiveState.passwordPromptRequired) {
                                        TextButton(onClick = { extractPasswordDialog = true }) {
                                            Text("Enter Archive Password")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    items(archiveState.entries, key = { it.name }) { entry ->
                        val isSel = entry.name in archiveState.selectedEntries
                        Column(modifier = Modifier.animateItem()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressScale(pressedScale = 0.985f)
                                    .clickable { viewModel.toggleArchiveEntrySelection(entry.name) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = isSel, onCheckedChange = { viewModel.toggleArchiveEntrySelection(entry.name) })
                                Icon(
                                    if (entry.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Archive,
                                    null,
                                    tint = palette.primaryText,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.bodyMedium, color = palette.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${FormatUtils.formatBytes(entry.uncompressedSize)} (compressed ${FormatUtils.formatBytes(entry.compressedSize)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.secondaryText,
                                    )
                                }
                                if (entry.isEncrypted) {
                                    Icon(Icons.Outlined.Lock, "Encrypted", tint = palette.accent, modifier = Modifier.size(16.dp))
                                }
                                if (archPath.endsWith(".zip", ignoreCase = true) && !entry.isDirectory) {
                                    IconButton(onClick = { viewModel.removeZipEntry(archPath, entry.name, extractPassword.takeIf { it.isNotEmpty() }) }) {
                                        Icon(Icons.Outlined.DeleteOutline, "Remove", tint = palette.secondaryText, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                        }
                    }
                }

                // Recent Archives
                item {
                    SectionHeaderLabel("Recent Archives")
                }
                val existingRecents = prefs.recentArchives.filter { File(it).exists() }
                if (existingRecents.isEmpty()) {
                    item {
                        Text(
                            "No recent archives yet. Select a ZIP, 7Z, or TAR file above to inspect or extract.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondaryText,
                        )
                    }
                } else {
                    items(existingRecents) { path ->
                        val f = File(path)
                        Surface(
                            color = palette.cardBg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .pressScale()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { viewModel.openArchive(path) },
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Archive, null, tint = palette.primaryText)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(f.name, style = MaterialTheme.typography.titleSmall, color = palette.primaryText)
                                    Text(FormatUtils.formatBytes(f.length()), style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                                }
                                Icon(Icons.Outlined.CheckCircle, null, tint = palette.secondaryText, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
        }
    }

    val archiveFabActions = remember(showCreateForm) {
        if (showCreateForm) {
            emptyList()
        } else {
            listOf(
                FabMenuAction(
                    id = "archive_create",
                    label = "Create Archive",
                    icon = Icons.Outlined.Archive,
                    testTag = "archive_fab_create",
                    onClick = { showCreateForm = true },
                ),
                FabMenuAction(
                    id = "archive_select_extract",
                    label = "Select Archive for Extraction",
                    icon = Icons.Outlined.FolderZip,
                    testTag = "archive_fab_extract",
                    onClick = { showArchiveSourcePicker = true },
                ),
            )
        }
    }

    ContextAwareFabMenu(
        actions = archiveFabActions,
        visible = !showCreateForm,
        expanded = fabExpanded,
        onExpandedChange = { fabExpanded = it },
        fabTestTag = "archive_fab_button",
        fabContentDescription = "Archive Actions",
    )
    }

    if (extractPasswordDialog) {
        AlertDialog(
            onDismissRequest = { extractPasswordDialog = false },
            title = { Text("Archive Password") },
            text = {
                OutlinedTextField(
                    value = extractPassword,
                    onValueChange = { extractPassword = it },
                    label = { Text("Password") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    extractPasswordDialog = false
                    archiveState.activeArchivePath?.let { viewModel.openArchive(it, extractPassword) }
                }) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { extractPasswordDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showArchiveSourcePicker) {
        UniversalFilePickerSheet(
            viewModel = viewModel,
            config = ToolPickerPresets.extract(),
            initialDirectory = archiveState.activeArchivePath?.let { File(it).parent } ?: viewModel.defaultAccessibleRoot(),
            onDismiss = { showArchiveSourcePicker = false },
            onConfirmSelection = { chosen ->
                showArchiveSourcePicker = false
                chosen.firstOrNull()?.let { viewModel.openArchive(it) }
            },
        )
    }
}
