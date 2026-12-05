package com.example.ui.screens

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
import androidx.compose.ui.draw.clip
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
import com.example.ui.components.DottedStorageRing
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.PureWhite
import com.example.util.FormatUtils
import java.io.File

@Composable
fun ArchiveManagerScreen(
    viewModel: FileNodeViewModel,
    initialArchiveToBrowse: String? = null,
    initialPathsToCompress: List<String> = emptyList(),
    onBack: () -> Unit,
    onPickFilesForArchive: () -> Unit,
    onPickArchiveToExtract: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val archiveState by viewModel.archiveState.collectAsStateWithLifecycle()
    val operations by viewModel.operations.collectAsStateWithLifecycle()

    var showCreateForm by remember { mutableStateOf(initialPathsToCompress.isNotEmpty()) }
    var sourcePaths by remember { mutableStateOf(initialPathsToCompress) }
    var archiveName by remember { mutableStateOf("FileNode_Archive") }
    var destFolder by remember { mutableStateOf(viewModel.defaultAccessibleRoot()) }
    var selectedFormat by remember { mutableStateOf(ArchiveFormat.ZIP) }
    var selectedLevel by remember { mutableStateOf(CompressionLevel.NORMAL) }
    var password by remember { mutableStateOf("") }
    var splitSizeMb by remember { mutableStateOf("") }
    var showDestPicker by remember { mutableStateOf(false) }
    var extractPasswordDialog by remember { mutableStateOf(false) }
    var extractPassword by remember { mutableStateOf("") }

    LaunchedEffect(initialArchiveToBrowse) {
        if (!initialArchiveToBrowse.isNullOrEmpty()) {
            viewModel.openArchive(initialArchiveToBrowse)
        }
    }

    val activeArchiveOps = operations.filter {
        (it.type == OperationType.ARCHIVE_CREATE || it.type == OperationType.ARCHIVE_EXTRACT) &&
            (it.status == OperationStatus.RUNNING || it.status == OperationStatus.PAUSED)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.primaryBg)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = {
                if (showCreateForm) showCreateForm = false else onBack()
            }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
            }
            Icon(Icons.Outlined.Archive, null, tint = palette.primaryText, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (showCreateForm) "Create Archive" else "Archive Manager",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryText,
                modifier = Modifier.weight(1f),
            )
            if (!showCreateForm) {
                TextButton(onClick = { showCreateForm = true }) {
                    Text("New", color = palette.accent, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (showCreateForm) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    SectionHeaderLabel("Source Items (${sourcePaths.size})")
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = palette.cardBg,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            if (sourcePaths.isEmpty()) {
                                Text(
                                    "No items selected yet. Pick files or select items from the Files tab.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.secondaryText,
                                )
                            } else {
                                sourcePaths.forEach { p ->
                                    Text(
                                        text = File(p).name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.primaryText,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = onPickFilesForArchive) {
                                Text("Add Files from Explorer")
                            }
                        }
                    }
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
                    SectionHeaderLabel("Destination Folder")
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = palette.cardBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().clickable { showDestPicker = true },
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(File(destFolder).name.ifEmpty { destFolder }, style = MaterialTheme.typography.titleSmall)
                                Text(destFolder, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(onClick = { showDestPicker = true }) { Text("Browse") }
                        }
                    }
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
                            )
                        }
                    }
                }
                if (selectedFormat.supportsPassword) {
                    item {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Optional AES-256 Password") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (selectedFormat.supportsSplit) {
                    item {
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
                        enabled = sourcePaths.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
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
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Create Archive")
                                }
                                OutlinedButton(
                                    onClick = onPickArchiveToExtract,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Browse / Extract", color = palette.onDarkSurface)
                                }
                            }
                        }
                    }
                }

                // Active Operations with Nothing Dotted Progress Ring
                if (activeArchiveOps.isNotEmpty()) {
                    item { SectionHeaderLabel("Active Archive Operations") }
                    items(activeArchiveOps, key = { it.id }) { op ->
                        Surface(
                            color = palette.cardBg,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DottedStorageRing(
                                    usedFraction = op.progress,
                                    size = 76.dp,
                                    usedColor = palette.accent,
                                    freeColor = palette.divider,
                                ) {
                                    Text(
                                        text = "${(op.progress * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = palette.primaryText,
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(op.title, style = MaterialTheme.typography.titleSmall, color = palette.primaryText)
                                    Text(op.currentItem, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${FormatUtils.formatBytes(op.processedBytes)} / ${FormatUtils.formatBytes(op.totalBytes)} · ${FormatUtils.formatBytes(op.speedBytesPerSec)}/s · ETA ${FormatUtils.formatEta(op.etaSeconds)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.secondaryText,
                                    )
                                }
                                IconButton(onClick = { viewModel.togglePauseTask(op.id) }) {
                                    Icon(if (op.status == OperationStatus.PAUSED) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, "Pause/Resume")
                                }
                                IconButton(onClick = { viewModel.cancelTask(op.id) }) {
                                    Icon(Icons.Outlined.Close, "Cancel", tint = palette.accent)
                                }
                            }
                        }
                    }
                }

                // Browsed Archive Contents
                if (archiveState.activeArchivePath != null) {
                    val archPath = archiveState.activeArchivePath!!
                    item {
                        val archFile = File(archPath)
                        SectionHeaderLabel("Inspecting · ${archFile.name}")
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val dest = File(archFile.parentFile ?: File(viewModel.defaultAccessibleRoot()), archFile.nameWithoutExtension)
                                    val selected = archiveState.selectedEntries.takeIf { it.isNotEmpty() }
                                    viewModel.extractArchive(archPath, dest.absolutePath, extractPassword.takeIf { it.isNotEmpty() }, selected)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.darkSurface, contentColor = palette.onDarkSurface),
                            ) {
                                Text(if (archiveState.selectedEntries.isEmpty()) "Extract All" else "Extract (${archiveState.selectedEntries.size})")
                            }
                            OutlinedButton(onClick = {
                                viewModel.testArchiveIntegrity(archPath, extractPassword.takeIf { it.isNotEmpty() })
                            }) {
                                Icon(Icons.Outlined.Verified, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Test Integrity")
                            }
                        }
                    }
                    if (archiveState.isLoading) {
                        item { LinearProgressIndicator(color = palette.accent, modifier = Modifier.fillMaxWidth()) }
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
                    items(archiveState.entries) { entry ->
                        val isSel = entry.name in archiveState.selectedEntries
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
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

                // Recent Archives
                item {
                    SectionHeaderLabel("Recent Archives")
                }
                val existingRecents = prefs.recentArchives.filter { File(it).exists() }
                if (existingRecents.isEmpty()) {
                    item {
                        Text(
                            "No recent archives yet. Open a ZIP, 7Z, or TAR file to inspect or extract.",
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

    if (showDestPicker) {
        com.example.ui.components.DeviceFolderPickerDialog(
            viewModel = viewModel,
            initialPath = destFolder,
            title = "Select Archive Destination",
            onDismiss = { showDestPicker = false },
            onFolderSelected = {
                destFolder = it
                showDestPicker = false
            },
        )
    }
}
