package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.data.model.FileNodeItem
import com.example.data.model.HiddenCategory
import com.example.ui.FileNodeViewModel
import com.example.ui.components.ContextAwareFabMenu
import com.example.ui.components.DeviceFolderPickerDialog
import com.example.ui.components.FabMenuAction
import com.example.ui.components.FileNodeAnimatedChip
import com.example.ui.components.FileNodeEmptyState
import com.example.ui.components.NineDotLoadingIndicator
import com.example.ui.components.PickerFilterSpec
import com.example.ui.components.PickerSelectionMode
import com.example.ui.components.ToolPickerConfig
import com.example.ui.components.UniversalFilePickerSheet
import com.example.ui.components.iconForFile
import com.example.ui.components.pressScale
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.fileNodeSharedBounds
import com.example.ui.theme.fileNodeSharedElement
import com.example.util.FormatUtils
import java.io.File

@Composable
fun HiddenExplorerScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
    onOpenFileViewer: (String) -> Unit,
    onOpenCreateArchive: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val items by viewModel.hiddenItems.collectAsStateWithLifecycle()
    val category by viewModel.hiddenCategory.collectAsStateWithLifecycle()
    val isLoading by viewModel.hiddenLoading.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeIdx by viewModel.activeTabIndex.collectAsStateWithLifecycle()
    val defaultDir = tabs.getOrNull(activeIdx)?.path ?: viewModel.defaultAccessibleRoot()

    var inspectedItem by remember { mutableStateOf<FileNodeItem?>(null) }
    var deleteWarningItem by remember { mutableStateOf<FileNodeItem?>(null) }
    var fabExpanded by remember { mutableStateOf(false) }
    var showCreateHiddenFolderDialog by remember { mutableStateOf(false) }
    var hiddenFolderName by remember { mutableStateOf("") }
    var hiddenFolderDest by remember { mutableStateOf(defaultDir) }
    var showHiddenFolderDestPicker by remember { mutableStateOf(false) }
    var showHideFilesPicker by remember { mutableStateOf(false) }
    var showHideFoldersPicker by remember { mutableStateOf(false) }

    BackHandler(enabled = fabExpanded) {
        fabExpanded = false
    }

    LaunchedEffect(Unit) {
        viewModel.loadHiddenFiles()
    }

    val filtered = remember(items, category) {
        if (category == HiddenCategory.ALL) items
        else items.filter { viewModel.fileEngine.classifyHiddenCategory(it) == category }
    }
    val totalHiddenSize = remember(filtered) { filtered.sumOf { it.sizeBytes } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .fileNodeSharedBounds("bento_container_hidden", cornerRadius = 0.dp)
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
            IconButton(onClick = onBack, modifier = Modifier.pressScale().testTag("hidden_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
            }
            Crossfade(
                targetState = prefs.showHiddenFiles,
                animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(180),
                label = "hiddenIconCrossfade",
            ) { showHidden ->
                Icon(
                    imageVector = if (showHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                    contentDescription = null,
                    tint = palette.primaryText,
                    modifier = Modifier
                        .size(22.dp)
                        .fileNodeSharedElement("bento_icon_hidden"),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Hidden Explorer",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.primaryText,
                    modifier = Modifier.fileNodeSharedElement("bento_title_hidden"),
                )
                Text(
                    text = "${filtered.size} items · ${FormatUtils.formatBytes(totalHiddenSize)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                )
            }
            IconButton(onClick = { viewModel.loadHiddenFiles() }, modifier = Modifier.pressScale()) {
                Icon(Icons.Outlined.Refresh, "Rescan hidden files", tint = palette.primaryText)
            }
        }

        // Show Hidden Toggle + Privacy Clarification Banner
        Surface(
            color = palette.cardBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Show Hidden Files in Explorer",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.primaryText,
                        )
                        Text(
                            "Hiding a file (dot prefix) is not encryption. Use Private Vault to encrypt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondaryText,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = prefs.showHiddenFiles,
                        onCheckedChange = { viewModel.updateBooleanPref("show_hidden", it) },
                    )
                }
            }
        }

        // Category Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(HiddenCategory.entries) { cat ->
                FileNodeAnimatedChip(
                    label = cat.label,
                    selected = cat == category,
                    onClick = { viewModel.setHiddenCategory(cat) },
                )
            }
        }

        if (isLoading) {
            NineDotLoadingIndicator(
                size = 24.dp,
                label = "Scanning hidden files...",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
            )
        }

        AnimatedContent(
            targetState = !isLoading && filtered.isEmpty(),
            transitionSpec = {
                if (motion.effectivelyReduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn(motion.fastTween(160)) togetherWith fadeOut(motion.fastTween(110))
                }
            },
            label = "hiddenContentTransition",
            modifier = Modifier.weight(1f),
        ) { isEmpty ->
            if (isEmpty) {
                FileNodeEmptyState(
                    icon = Icons.Outlined.VisibilityOff,
                    title = "No hidden files found",
                    subtitle = "No accessible dotfiles, .nomedia, or .thumbnails matched this filter.",
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(filtered, key = { it.path }) { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .pressScale(pressedScale = 0.985f)
                                .clickable {
                                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!item.isDirectory) onOpenFileViewer(item.path)
                                    else inspectedItem = item
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (item.isDirectory) Icons.Outlined.Folder else iconForFile(false, item.category, item.extension),
                                    contentDescription = item.name,
                                    tint = palette.primaryText,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${if (item.isDirectory) "${item.childCount} items" else FormatUtils.formatBytes(item.sizeBytes)} · ${item.parentPath}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { inspectedItem = item }, modifier = Modifier.pressScale()) {
                                    Icon(Icons.Outlined.Info, "Explanation", tint = palette.secondaryText, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { viewModel.toggleHideItem(item.path) }, modifier = Modifier.pressScale()) {
                                    Icon(Icons.Outlined.Visibility, "Unhide", tint = palette.primaryText, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deleteWarningItem = item }, modifier = Modifier.pressScale()) {
                                    Icon(Icons.Outlined.DeleteOutline, "Delete", tint = palette.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                            item.hiddenExplanation?.let { exp ->
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    color = palette.secondaryBg,
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text(
                                        text = exp,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.secondaryText,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = palette.divider, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 20.dp))
                    }
                }
            }
        }
    }

    val hiddenFabActions = remember(defaultDir) {
        listOf(
            FabMenuAction(
                id = "hidden_create_folder",
                label = "Create Hidden Folder",
                icon = Icons.Outlined.CreateNewFolder,
                testTag = "hidden_fab_create_folder",
                onClick = {
                    hiddenFolderDest = defaultDir
                    hiddenFolderName = ""
                    showCreateHiddenFolderDialog = true
                },
            ),
            FabMenuAction(
                id = "hidden_select_files",
                label = "Select Files to Hide",
                icon = Icons.Outlined.InsertDriveFile,
                testTag = "hidden_fab_select_files",
                onClick = { showHideFilesPicker = true },
            ),
            FabMenuAction(
                id = "hidden_select_folders",
                label = "Select Folders to Hide",
                icon = Icons.Outlined.FolderOff,
                testTag = "hidden_fab_select_folders",
                onClick = { showHideFoldersPicker = true },
            ),
        )
    }

    ContextAwareFabMenu(
        actions = hiddenFabActions,
        expanded = fabExpanded,
        onExpandedChange = { fabExpanded = it },
        fabTestTag = "hidden_fab_button",
        fabContentDescription = "Hidden Explorer Actions",
    )
    }

    if (inspectedItem != null) {
        val item = inspectedItem!!
        AlertDialog(
            onDismissRequest = { inspectedItem = null },
            title = { Text(item.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.hiddenExplanation ?: "Hidden item", style = MaterialTheme.typography.bodyMedium)
                    Text("Path: ${item.path}", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                    if (!item.isDirectory) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                viewModel.importToVault(listOf(item.path), deleteOriginal = false)
                                inspectedItem = null
                            }) {
                                Icon(Icons.Outlined.Lock, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Move to Vault")
                            }
                            TextButton(onClick = {
                                onOpenCreateArchive(listOf(item.path))
                                inspectedItem = null
                            }) {
                                Icon(Icons.Outlined.Archive, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Compress")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedItem = null }) { Text("Close") }
            },
        )
    }

    if (deleteWarningItem != null) {
        val item = deleteWarningItem!!
        AlertDialog(
            onDismissRequest = { deleteWarningItem = null },
            title = { Text("Delete Hidden Item?") },
            text = {
                Text(
                    if (item.isSystemImportant || item.name == ".nomedia" || item.name == ".config")
                        "Warning: '${item.name}' may be an important configuration or media-indexing control file. Deleting it could expose private thumbnails or break app preferences."
                    else
                        "Delete '${item.name}' (${FormatUtils.formatBytes(item.sizeBytes)})?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deletePaths(listOf(item.path))
                    deleteWarningItem = null
                }) { Text("Delete", color = palette.accent) }
            },
            dismissButton = {
                TextButton(onClick = { deleteWarningItem = null }) { Text("Cancel") }
            },
        )
    }

    if (showCreateHiddenFolderDialog) {
        val effectiveDest = hiddenFolderDest.ifBlank { defaultDir }
        AlertDialog(
            onDismissRequest = { showCreateHiddenFolderDialog = false },
            title = { Text("Create Hidden Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = hiddenFolderName,
                        onValueChange = { hiddenFolderName = it },
                        singleLine = true,
                        label = { Text("Folder name (prefixed with .)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Surface(
                        color = palette.secondaryBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Folder, null, tint = palette.secondaryText, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Location", style = MaterialTheme.typography.labelSmall, color = palette.secondaryText)
                                Text(
                                    text = File(effectiveDest).name.ifEmpty { effectiveDest },
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = palette.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = { showHiddenFolderDestPicker = true }) {
                                Text("Change", color = palette.accent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = hiddenFolderName.isNotBlank(),
                    onClick = {
                        viewModel.createHiddenFolder(effectiveDest, hiddenFolderName)
                        hiddenFolderName = ""
                        showCreateHiddenFolderDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateHiddenFolderDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showHiddenFolderDestPicker) {
        DeviceFolderPickerDialog(
            viewModel = viewModel,
            initialPath = hiddenFolderDest.ifBlank { defaultDir },
            title = "Choose Hidden Folder Location",
            onDismiss = { showHiddenFolderDestPicker = false },
            onFolderSelected = { chosen ->
                hiddenFolderDest = chosen
                showHiddenFolderDestPicker = false
            },
        )
    }

    if (showHideFilesPicker) {
        UniversalFilePickerSheet(
            viewModel = viewModel,
            config = ToolPickerConfig(
                toolId = "hide_files",
                title = "Select Files to Hide",
                selectionMode = PickerSelectionMode.MULTI_FILE,
                filterSpec = PickerFilterSpec(allowFiles = true, allowFolders = false),
                confirmButtonVerb = "Hide Files",
                emptySelectionHint = "Select one or more files to hide",
            ),
            initialDirectory = defaultDir,
            onDismiss = { showHideFilesPicker = false },
            onConfirmSelection = { chosen ->
                showHideFilesPicker = false
                viewModel.hideItems(chosen)
            },
        )
    }

    if (showHideFoldersPicker) {
        UniversalFilePickerSheet(
            viewModel = viewModel,
            config = ToolPickerConfig(
                toolId = "hide_folders",
                title = "Select Folders to Hide",
                selectionMode = PickerSelectionMode.MULTI_FOLDER,
                filterSpec = PickerFilterSpec(allowFiles = false, allowFolders = true),
                confirmButtonVerb = "Hide Folders",
                emptySelectionHint = "Select one or more folders to hide",
            ),
            initialDirectory = defaultDir,
            onDismiss = { showHideFoldersPicker = false },
            onConfirmSelection = { chosen ->
                showHideFoldersPicker = false
                viewModel.hideItems(chosen)
            },
        )
    }
}
