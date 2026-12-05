package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.ui.FileNodeViewModel
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.util.FormatUtils
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun SourceSelectionCard(
    title: String,
    emptyText: String,
    selectedPaths: List<String>,
    config: ToolPickerConfig,
    viewModel: FileNodeViewModel,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.InsertDriveFile,
    allowManualEntry: Boolean = true,
    enabled: Boolean = true,
    cardTestTag: String = "",
    onPathsChanged: (List<String>) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    var showPicker by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var manualText by remember(selectedPaths) { mutableStateOf(selectedPaths.firstOrNull().orEmpty()) }

    val validPaths = remember(selectedPaths) {
        UniversalSelectionValidator.validateSourcePaths(
            selectedPaths,
            allowAllStorageSentinel = config.allowEntireStorage,
        )
    }
    val hasMissingItems = selectedPaths.size > validPaths.size
    val isAllStorage = validPaths.size == 1 && validPaths.first() == ENTIRE_ACCESSIBLE_STORAGE
    val combinedSize = remember(validPaths) {
        validPaths.filterNot { it == ENTIRE_ACCESSIBLE_STORAGE }.sumOf { p ->
            val f = File(p)
            if (f.exists() && f.isFile) f.length() else 0L
        }
    }

    fun openPicker() {
        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        showPicker = true
    }

    Surface(
        color = palette.cardBg,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .pressScale(enabled = enabled)
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled) { openPicker() }
            .then(if (cardTestTag.isNotEmpty()) Modifier.testTag(cardTestTag) else Modifier),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isAllStorage) Icons.Outlined.Storage else icon,
                    contentDescription = title,
                    tint = palette.primaryText,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.secondaryText,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    AnimatedContent(
                        targetState = Triple(selectedPaths.isEmpty(), isAllStorage, selectedPaths.size),
                        transitionSpec = {
                            if (motion.effectivelyReduced) fadeIn(snap()) togetherWith fadeOut(snap())
                            else fadeIn(motion.fastTween(150)) togetherWith fadeOut(motion.fastTween(110))
                        },
                        label = "sourceSummaryTransition",
                    ) { _ ->
                        Column {
                            when {
                                selectedPaths.isEmpty() -> {
                                    Text(
                                        text = emptyText,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                        color = palette.secondaryText,
                                    )
                                }
                                isAllStorage -> {
                                    Text(
                                        text = "Entire Accessible Storage",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = palette.primaryText,
                                    )
                                    Text(
                                        text = "All readable internal, external, and workspace folders",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                selectedPaths.size == 1 -> {
                                    val single = File(selectedPaths.first())
                                    Text(
                                        text = single.name.ifEmpty { selectedPaths.first() },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = palette.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = buildString {
                                        if (combinedSize > 0L) append("${FormatUtils.formatBytes(combinedSize)} · ")
                                        append(single.parent ?: selectedPaths.first())
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                else -> {
                                    val sizePart = if (combinedSize > 0L) " · ${FormatUtils.formatBytes(combinedSize)}" else ""
                                    Text(
                                        text = "${selectedPaths.size} items selected$sizePart",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = palette.primaryText,
                                    )
                                    Text(
                                        text = selectedPaths.take(3).joinToString(", ") { File(it).name },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = selectedPaths.isNotEmpty() && enabled,
                    enter = fadeIn(motion.fastTween(140)),
                    exit = fadeOut(motion.fastTween(110)),
                ) {
                    IconButton(
                        onClick = { onPathsChanged(emptyList()) },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(Icons.Outlined.Close, "Clear selection", tint = palette.secondaryText, modifier = Modifier.size(18.dp))
                    }
                }

                OutlinedButton(
                    onClick = { openPicker() },
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.pressScale(enabled = enabled),
                ) {
                    Text(if (selectedPaths.isEmpty()) "Browse" else "Change")
                }

                if (allowManualEntry && enabled) {
                    Box {
                        IconButton(
                            onClick = { showOverflow = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Outlined.MoreVert, "Advanced options", tint = palette.secondaryText, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                text = { Text("Advanced: Enter Path Manually") },
                                onClick = {
                                    showOverflow = false
                                    manualText = selectedPaths.firstOrNull().orEmpty()
                                    showManualDialog = true
                                },
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = hasMissingItems,
                enter = if (motion.effectivelyReduced) fadeIn(snap()) else expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(150)),
                exit = if (motion.effectivelyReduced) fadeOut(snap()) else shrinkVertically(motion.fastTween(140)) + fadeOut(motion.fastTween(110)),
            ) {
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = palette.accent, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Some selected items are missing or inaccessible. Tap Change to update.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent,
                    )
                }
            }

            AnimatedVisibility(
                visible = selectedPaths.size > 1,
                enter = if (motion.effectivelyReduced) fadeIn(snap()) else expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(160)),
                exit = if (motion.effectivelyReduced) fadeOut(snap()) else shrinkVertically(motion.fastTween(140)) + fadeOut(motion.fastTween(110)),
            ) {
                LazyRow(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(selectedPaths, key = { it }) { path ->
                        Surface(
                            color = palette.secondaryBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .animateItem()
                                .pressScale(enabled = enabled)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = enabled) {
                                    onPathsChanged(selectedPaths - path)
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = File(path).name.ifEmpty { path },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.primaryText,
                                    maxLines = 1,
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.Outlined.Close, "Remove", tint = palette.secondaryText, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        val initialDir = selectedPaths
            .firstOrNull { it != ENTIRE_ACCESSIBLE_STORAGE }
            ?.let { p ->
                val f = File(p)
                if (f.isDirectory) f.absolutePath else f.parent
            }
            ?: viewModel.defaultAccessibleRoot()

        UniversalFilePickerSheet(
            viewModel = viewModel,
            config = config,
            initialDirectory = initialDir,
            preselectedPaths = selectedPaths,
            onDismiss = { showPicker = false },
            onConfirmSelection = { chosen ->
                onPathsChanged(chosen)
                showPicker = false
            },
        )
    }

    if (showManualDialog) {
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text("Enter Path Manually") },
            text = {
                OutlinedTextField(
                    value = manualText,
                    onValueChange = { manualText = it },
                    label = { Text("Absolute File or Folder Path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = manualText.trim()
                    if (trimmed.isNotEmpty() && !UniversalSelectionValidator.isVaultRestrictedPath(trimmed)) {
                        onPathsChanged(listOf(trimmed))
                    }
                    showManualDialog = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
fun DestinationSelectionCard(
    title: String,
    toolId: String,
    destinationPath: String,
    viewModel: FileNodeViewModel,
    modifier: Modifier = Modifier,
    sameAsSourcePath: String? = null,
    requiredBytes: Long = 0L,
    expectedOutputFileName: String? = null,
    enabled: Boolean = true,
    cardTestTag: String = "",
    onDestinationSelected: (String) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var showPicker by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var manualText by remember(destinationPath) { mutableStateOf(destinationPath) }
    var newFolderName by remember { mutableStateOf("") }

    val lastUsed = remember(toolId, destinationPath) { viewModel.getLastToolDestination(toolId) }
    val downloadsDir = remember { viewModel.resolveDownloadsDir() }
    val validation = remember(destinationPath, requiredBytes, expectedOutputFileName) {
        UniversalSelectionValidator.validateDestination(
            destDir = destinationPath,
            requiredBytes = requiredBytes,
            expectedOutputFileName = expectedOutputFileName,
            readStatFs = { viewModel.fileEngine.readStatFs(it) },
        )
    }

    fun selectAndRemember(path: String) {
        if (!UniversalSelectionValidator.isVaultRestrictedPath(path)) {
            viewModel.rememberToolDestination(toolId, path)
            onDestinationSelected(path)
        }
    }

    fun openDestPicker() {
        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        showPicker = true
    }

    Surface(
        color = palette.cardBg,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .pressScale(enabled = enabled)
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled) { openDestPicker() }
            .then(if (cardTestTag.isNotEmpty()) Modifier.testTag(cardTestTag) else Modifier),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Folder, title, tint = palette.primaryText, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.secondaryText,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = File(destinationPath).name.ifEmpty { "Choose destination folder" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (destinationPath.isBlank()) palette.secondaryText else palette.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildString {
                        if (destinationPath.isNotBlank()) append(destinationPath)
                        if (validation.freeBytes > 0L) {
                            if (isNotEmpty()) append(" · ")
                            append("Free: ${FormatUtils.formatBytes(validation.freeBytes)}")
                        }
                    }
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                OutlinedButton(
                    onClick = { openDestPicker() },
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.pressScale(enabled = enabled),
                ) {
                    Text(if (destinationPath.isBlank()) "Browse" else "Change")
                }
                if (enabled) {
                    Box {
                        IconButton(
                            onClick = { showOverflow = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Outlined.MoreVert, "Destination options", tint = palette.secondaryText, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                text = { Text("Create New Folder Here") },
                                leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null) },
                                onClick = {
                                    showOverflow = false
                                    showNewFolderDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Advanced: Enter Path Manually") },
                                onClick = {
                                    showOverflow = false
                                    manualText = destinationPath
                                    showManualDialog = true
                                },
                            )
                        }
                    }
                }
            }

            val warningText = validation.errorMessage ?: validation.collisionMessage
            AnimatedVisibility(
                visible = warningText != null,
                enter = if (motion.effectivelyReduced) fadeIn(snap()) else expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(150)),
                exit = if (motion.effectivelyReduced) fadeOut(snap()) else shrinkVertically(motion.fastTween(140)) + fadeOut(motion.fastTween(110)),
            ) {
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = palette.accent, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(warningText.orEmpty(), style = MaterialTheme.typography.labelSmall, color = palette.accent)
                }
            }

            // Quick destination shortcuts row
            if (enabled) {
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!sameAsSourcePath.isNullOrBlank() && File(sameAsSourcePath).exists()) {
                        item {
                            DestinationShortcutChip(
                                label = "Same as Source",
                                selected = destinationPath == sameAsSourcePath,
                                onClick = { selectAndRemember(sameAsSourcePath) },
                            )
                        }
                    }
                    item {
                        DestinationShortcutChip(
                            label = "Downloads",
                            selected = destinationPath == downloadsDir,
                            onClick = { selectAndRemember(downloadsDir) },
                        )
                    }
                    if (lastUsed.isNotBlank() && lastUsed != downloadsDir && lastUsed != sameAsSourcePath) {
                        item {
                            DestinationShortcutChip(
                                label = "Last Used",
                                selected = destinationPath == lastUsed,
                                onClick = { selectAndRemember(lastUsed) },
                            )
                        }
                    }
                    item {
                        DestinationShortcutChip(
                            label = "+ New Folder",
                            selected = false,
                            onClick = { showNewFolderDialog = true },
                        )
                    }
                }
            }
        }
    }

    if (showPicker) {
        UniversalFilePickerSheet(
            viewModel = viewModel,
            config = ToolPickerPresets.destinationFolder(toolId = toolId, title = "Choose $title"),
            initialDirectory = destinationPath.ifBlank { viewModel.defaultAccessibleRoot() },
            sameAsSourcePath = sameAsSourcePath,
            lastUsedPath = lastUsed.takeIf { it.isNotBlank() },
            onDismiss = { showPicker = false },
            onConfirmSelection = { chosen ->
                chosen.firstOrNull()?.let { selectAndRemember(it) }
                showPicker = false
            },
        )
    }

    if (showNewFolderDialog) {
        val parent = destinationPath.ifBlank { viewModel.defaultAccessibleRoot() }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create Destination Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder name inside ${File(parent).name}") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newFolderName.trim()
                    if (clean.isNotEmpty()) {
                        scope.launch {
                            viewModel.fileEngine.createFolder(parent, clean).fold(
                                onSuccess = { item ->
                                    newFolderName = ""
                                    showNewFolderDialog = false
                                    selectAndRemember(item.path)
                                },
                                onFailure = {
                                    viewModel.showMessage(it.message ?: "Failed to create folder")
                                    showNewFolderDialog = false
                                },
                            )
                        }
                    }
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showManualDialog) {
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text("Enter Destination Path") },
            text = {
                OutlinedTextField(
                    value = manualText,
                    onValueChange = { manualText = it },
                    label = { Text("Folder Path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = manualText.trim()
                    if (trimmed.isNotEmpty()) selectAndRemember(trimmed)
                    showManualDialog = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun DestinationShortcutChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val bg by animateColorAsState(
        targetValue = if (selected) palette.activeChipBg else palette.secondaryBg,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(160),
        label = "destChipBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) palette.activeChipText else palette.primaryText,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(160),
        label = "destChipFg",
    )
    Surface(
        color = bg,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .pressScale()
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}
