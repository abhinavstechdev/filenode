package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.FileCategory
import com.example.data.model.FileNodeItem
import com.example.data.model.SortField
import com.example.ui.FileNodeViewModel
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.PureWhite
import com.example.util.FormatUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private const val VIRTUAL_RECENT_FILES = "__RECENT_FILES_VIRTUAL__"

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UniversalFilePickerSheet(
    viewModel: FileNodeViewModel,
    config: ToolPickerConfig,
    initialDirectory: String = viewModel.defaultAccessibleRoot(),
    preselectedPaths: List<String> = emptyList(),
    sameAsSourcePath: String? = null,
    lastUsedPath: String? = null,
    onCreateNewTextFile: ((parentDir: String, fileName: String) -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirmSelection: (List<String>) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val scope = rememberCoroutineScope()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val volumes by viewModel.storageVolumes.collectAsStateWithLifecycle()
    val hasAllAccess by viewModel.hasAllFilesAccess.collectAsStateWithLifecycle()

    val isMulti = config.selectionMode == PickerSelectionMode.MULTI_FILE ||
        config.selectionMode == PickerSelectionMode.MULTI_FOLDER ||
        config.selectionMode == PickerSelectionMode.MIXED_FILES_AND_FOLDERS ||
        config.selectionMode == PickerSelectionMode.FOLDER_OR_ALL_STORAGE
    val isSingleFolderConfirm = config.selectionMode == PickerSelectionMode.SINGLE_FOLDER ||
        config.selectionMode == PickerSelectionMode.DESTINATION_FOLDER

    var currentDir by remember(initialDirectory) {
        val candidate = File(initialDirectory)
        mutableStateOf(
            when {
                initialDirectory == VIRTUAL_RECENT_FILES -> VIRTUAL_RECENT_FILES
                candidate.exists() && candidate.isDirectory && candidate.canRead() -> candidate.absolutePath
                else -> viewModel.defaultAccessibleRoot()
            }
        )
    }
    var navDirection by remember { mutableIntStateOf(0) }
    var directoryItems by remember { mutableStateOf<List<FileNodeItem>>(emptyList()) }
    var directoryError by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var showDelayedLoader by remember { mutableStateOf(false) }
    LaunchedEffect(isLoading, currentDir) {
        if (isLoading) {
            delay(130L)
            showDelayedLoader = true
        } else {
            showDelayedLoader = false
        }
    }

    var selectedPaths by remember(preselectedPaths) {
        mutableStateOf(
            preselectedPaths
                .filter { !UniversalSelectionValidator.isVaultRestrictedPath(it) }
                .distinct()
        )
    }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var gridMode by remember { mutableStateOf(false) }
    var sortField by remember { mutableStateOf(prefs.sortField) }
    var sortAsc by remember { mutableStateOf(prefs.sortAscending) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showHidden by remember { mutableStateOf(prefs.showHiddenFiles) }
    var hideIncompatible by remember { mutableStateOf(false) }
    var categoryChip by remember { mutableStateOf(FileCategory.ALL) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showCreateFileDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("untitled.txt") }
    var reloadTick by remember { mutableIntStateOf(0) }

    val quickFolders = remember(volumes, prefs.bookmarks, prefs.favourites) {
        buildAvailableDeviceFolders(viewModel)
    }

    LaunchedEffect(currentDir, sortField, sortAsc, showHidden, categoryChip, reloadTick) {
        isLoading = true
        directoryError = null
        if (currentDir == VIRTUAL_RECENT_FILES) {
            val recents = prefs.recentFiles
                .asSequence()
                .filter { !UniversalSelectionValidator.isVaultRestrictedPath(it) }
                .map { File(it) }
                .filter { it.exists() && it.isFile && it.canRead() }
                .map { with(viewModel.fileEngine) { it.toFileNodeItem() } }
                .toList()
            directoryItems = viewModel.fileEngine.sortItems(recents, sortField, sortAsc, foldersFirst = false)
            isLoading = false
        } else {
            val effectiveCategory = if (config.selectionMode == PickerSelectionMode.DESTINATION_FOLDER) {
                FileCategory.ALL
            } else categoryChip
            val res = viewModel.fileEngine.listDirectory(
                path = currentDir,
                showHidden = showHidden,
                categoryFilter = effectiveCategory,
                sortField = sortField,
                sortAscending = sortAsc,
                foldersFirst = true,
            )
            res.fold(
                onSuccess = { items ->
                    directoryItems = items.filterNot { UniversalSelectionValidator.isVaultRestrictedPath(it.path) }
                    directoryError = null
                },
                onFailure = { err ->
                    directoryItems = emptyList()
                    directoryError = err.message ?: "Unable to read directory"
                },
            )
            isLoading = false
        }
    }

    val filteredItems = remember(directoryItems, searchQuery, config, hideIncompatible) {
        directoryItems.filter { item ->
            val nameOk = searchQuery.isBlank() || item.name.contains(searchQuery, ignoreCase = true)
            nameOk && UniversalSelectionValidator.isItemVisible(item, config, hideIncompatible)
        }
    }

    fun navigateDir(target: String, hint: Int? = null) {
        if (UniversalSelectionValidator.isVaultRestrictedPath(target)) return
        navDirection = hint ?: when {
            target == currentDir -> 0
            target.length >= currentDir.length -> 1
            else -> -1
        }
        currentDir = target
    }

    fun navigateUp(): Boolean {
        if (currentDir == VIRTUAL_RECENT_FILES) {
            navigateDir(viewModel.defaultAccessibleRoot(), -1)
            return true
        }
        val parent = File(currentDir).parentFile
        if (parent != null && parent.canRead()) {
            navigateDir(parent.absolutePath, -1)
            return true
        }
        return false
    }

    fun toggleSelect(item: FileNodeItem) {
        if (!UniversalSelectionValidator.isItemSelectable(item, config)) return
        if (!isMulti) {
            selectedPaths = if (item.path in selectedPaths) emptyList() else listOf(item.path)
        } else {
            val cleaned = selectedPaths.filterNot { it == ENTIRE_ACCESSIBLE_STORAGE }
            selectedPaths = if (item.path in cleaned) cleaned - item.path else cleaned + item.path
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        BackHandler(enabled = true) {
            if (!navigateUp()) onDismiss()
        }

        DialogMotionContainer(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = palette.primaryBg,
            modifier = Modifier
                .fillMaxSize()
                .testTag("universal_file_picker"),
            topBar = {
                Column(modifier = Modifier.fillMaxWidth().background(palette.primaryBg)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag("picker_close_button")) {
                            Icon(Icons.Outlined.Close, "Close picker", tint = palette.primaryText)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = config.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val subtitle = if (currentDir == VIRTUAL_RECENT_FILES) {
                                "Recent Files"
                            } else {
                                File(currentDir).name.ifEmpty { currentDir }
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { searchExpanded = !searchExpanded },
                            modifier = Modifier.testTag("picker_search_toggle"),
                        ) {
                            Icon(
                                Icons.Outlined.Search,
                                "Search in folder",
                                tint = if (searchExpanded) palette.accent else palette.primaryText,
                            )
                        }
                        if (config.allowCreateFolder && currentDir != VIRTUAL_RECENT_FILES) {
                            IconButton(
                                onClick = { showCreateFolderDialog = true },
                                modifier = Modifier.testTag("picker_new_folder_button"),
                            ) {
                                Icon(Icons.Outlined.CreateNewFolder, "New folder", tint = palette.primaryText)
                            }
                        }
                        IconButton(onClick = { gridMode = !gridMode }) {
                            Icon(
                                if (gridMode) Icons.Outlined.ViewList else Icons.Outlined.GridView,
                                "Toggle grid or list",
                                tint = palette.primaryText,
                            )
                        }
                        IconButton(onClick = { showHidden = !showHidden }) {
                            Icon(
                                if (showHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                "Toggle hidden files",
                                tint = if (showHidden) palette.accent else palette.primaryText,
                            )
                        }
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.AutoMirrored.Outlined.Sort, "Sort options", tint = palette.primaryText)
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                SortField.entries.forEach { sf ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "${sf.label} ${if (sortField == sf) (if (sortAsc) "↑" else "↓") else ""}"
                                            )
                                        },
                                        onClick = {
                                            if (sortField == sf) sortAsc = !sortAsc else sortField = sf
                                            showSortMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // Search field inside picker
                    AnimatedVisibility(
                        visible = searchExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Filter items in current folder...") },
                            singleLine = true,
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Outlined.Close, "Clear search")
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .testTag("picker_search_input"),
                        )
                    }

                    // Quick Access Locations + Destination Shortcuts
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (config.allowEntireStorage) {
                            val allSelected = ENTIRE_ACCESSIBLE_STORAGE in selectedPaths
                            item {
                                QuickLocationChip(
                                    label = "Entire Storage",
                                    icon = Icons.Outlined.Storage,
                                    selected = allSelected,
                                    accentSelected = true,
                                    onClick = {
                                        selectedPaths = listOf(ENTIRE_ACCESSIBLE_STORAGE)
                                    },
                                    testTag = "picker_chip_all_storage",
                                )
                            }
                        }
                        if (!sameAsSourcePath.isNullOrBlank() && File(sameAsSourcePath).exists()) {
                            item {
                                QuickLocationChip(
                                    label = "Same as Source",
                                    icon = Icons.Outlined.Folder,
                                    selected = currentDir == sameAsSourcePath,
                                    onClick = { navigateDir(sameAsSourcePath, 0) },
                                )
                            }
                        }
                        if (!lastUsedPath.isNullOrBlank() && File(lastUsedPath).exists() && lastUsedPath != sameAsSourcePath) {
                            item {
                                QuickLocationChip(
                                    label = "Last Used",
                                    icon = Icons.Outlined.History,
                                    selected = currentDir == lastUsedPath,
                                    onClick = { navigateDir(lastUsedPath, 0) },
                                )
                            }
                        }
                        if (config.showRecentFilesShortcut) {
                            item {
                                QuickLocationChip(
                                    label = "Recent Files",
                                    icon = Icons.Outlined.History,
                                    selected = currentDir == VIRTUAL_RECENT_FILES,
                                    onClick = { navigateDir(VIRTUAL_RECENT_FILES, 0) },
                                    testTag = "picker_chip_recent",
                                )
                            }
                        }
                        items(quickFolders) { q ->
                            QuickLocationChip(
                                label = q.label,
                                icon = if (q.label.contains("Storage", true)) Icons.Outlined.Storage else Icons.Outlined.Folder,
                                selected = currentDir == q.path,
                                onClick = { navigateDir(q.path, 0) },
                            )
                        }
                        items(prefs.favourites.filter { File(it).isDirectory && !UniversalSelectionValidator.isVaultRestrictedPath(it) }) { fav ->
                            QuickLocationChip(
                                label = File(fav).name.ifEmpty { fav },
                                icon = Icons.Outlined.StarBorder,
                                selected = currentDir == fav,
                                onClick = { navigateDir(fav, 0) },
                            )
                        }
                    }

                    // Breadcrumb navigation + Parent up button
                    if (currentDir != VIRTUAL_RECENT_FILES) {
                        val segments = remember(currentDir) { buildPickerBreadcrumbs(currentDir) }
                        val parentReadable = remember(currentDir) {
                            File(currentDir).parentFile?.canRead() == true
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (parentReadable) {
                                IconButton(
                                    onClick = { navigateUp() },
                                    modifier = Modifier.size(28.dp).testTag("picker_up_button"),
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Parent folder", tint = palette.primaryText, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                segments.forEachIndexed { idx, (label, segPath) ->
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (idx == segments.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                                        ),
                                        color = if (idx == segments.lastIndex) palette.primaryText else palette.secondaryText,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { navigateDir(segPath, -1) }
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                    if (idx < segments.lastIndex) {
                                        Icon(Icons.Outlined.ChevronRight, null, tint = palette.secondaryText, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Filter banner / Create Text File option
                    val spec = config.filterSpec
                    if (spec.filterSummary != null || onCreateNewTextFile != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (spec.filterSummary != null) {
                                Text(
                                    text = spec.filterSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.secondaryText,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TextButton(
                                    onClick = { hideIncompatible = !hideIncompatible },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = if (hideIncompatible) "Show All" else "Hide Other",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.accent,
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                            if (onCreateNewTextFile != null && currentDir != VIRTUAL_RECENT_FILES) {
                                TextButton(onClick = { showCreateFileDialog = true }) {
                                    Text("New Text File", color = palette.accent, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    // Category filter row when picking arbitrary files
                    if (spec.allowedExtensions.isEmpty() && spec.allowedCategories.isEmpty() && !spec.partFileOnly &&
                        config.selectionMode != PickerSelectionMode.SINGLE_FOLDER &&
                        config.selectionMode != PickerSelectionMode.MULTI_FOLDER &&
                        config.selectionMode != PickerSelectionMode.DESTINATION_FOLDER &&
                        config.selectionMode != PickerSelectionMode.FOLDER_OR_ALL_STORAGE
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(FileCategory.entries.filter { it != FileCategory.HIDDEN }) { cat ->
                                val active = categoryChip == cat
                                val chipBg by animateColorAsState(
                                    targetValue = if (active) palette.activeChipBg else palette.cardBg,
                                    animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(150),
                                    label = "pickerCatBg",
                                )
                                val chipFg by animateColorAsState(
                                    targetValue = if (active) palette.activeChipText else palette.primaryText,
                                    animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(150),
                                    label = "pickerCatFg",
                                )
                                Surface(
                                    color = chipBg,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .pressScale()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { categoryChip = cat },
                                ) {
                                    Text(
                                        text = cat.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = chipFg,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Multi-select tools & persistent cross-folder selection strip
                    if (isMulti) {
                        val selectableInView = filteredItems.filter { UniversalSelectionValidator.isItemSelectable(it, config) }
                        Surface(
                            color = palette.secondaryBg,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = {
                                                val base = selectedPaths.filterNot { it == ENTIRE_ACCESSIBLE_STORAGE }
                                                selectedPaths = (base + selectableInView.map { it.path }).distinct()
                                            },
                                            enabled = selectableInView.isNotEmpty(),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) {
                                            Icon(Icons.Outlined.SelectAll, null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Select All", style = MaterialTheme.typography.labelSmall)
                                        }
                                        TextButton(
                                            onClick = {
                                                val base = selectedPaths.filterNot { it == ENTIRE_ACCESSIBLE_STORAGE }.toSet()
                                                val viewSet = selectableInView.map { it.path }.toSet()
                                                val outside = base - viewSet
                                                val toggled = viewSet - base
                                                selectedPaths = (outside + toggled).toList()
                                            },
                                            enabled = selectableInView.isNotEmpty(),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) {
                                            Icon(Icons.Outlined.CheckBox, null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Invert", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    AnimatedVisibility(
                                        visible = selectedPaths.isNotEmpty(),
                                        enter = fadeIn(motion.fastTween(140)),
                                        exit = fadeOut(motion.fastTween(100)),
                                    ) {
                                        TextButton(
                                            onClick = { selectedPaths = emptyList() },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.pressScale(),
                                        ) {
                                            Text("Clear (${selectedPaths.size})", color = palette.accent, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                AnimatedVisibility(
                                    visible = selectedPaths.isNotEmpty(),
                                    enter = expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(160)),
                                    exit = shrinkVertically(motion.fastTween(140)) + fadeOut(motion.fastTween(100)),
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        contentPadding = PaddingValues(top = 4.dp, bottom = 2.dp),
                                    ) {
                                        items(selectedPaths, key = { it }) { selPath ->
                                            val label = if (selPath == ENTIRE_ACCESSIBLE_STORAGE) {
                                                "Entire Storage"
                                            } else {
                                                File(selPath).name.ifEmpty { selPath }
                                            }
                                            Surface(
                                                color = palette.darkSurface,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .animateItem()
                                                    .pressScale()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { selectedPaths = selectedPaths - selPath },
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.onDarkSurface,
                                                        maxLines = 1,
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Icon(
                                                        Icons.Outlined.Close,
                                                        "Remove $label",
                                                        tint = palette.onDarkSurfaceSecondary,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = palette.divider, thickness = 0.6.dp)
                }
            },
            bottomBar = {
                PickerBottomConfirmBar(
                    config = config,
                    currentDir = currentDir,
                    selectedPaths = selectedPaths,
                    isSingleFolderConfirm = isSingleFolderConfirm,
                    onConfirm = {
                        when {
                            isSingleFolderConfirm -> {
                                val chosen = selectedPaths.firstOrNull { File(it).isDirectory } ?: currentDir
                                if (chosen != VIRTUAL_RECENT_FILES) onConfirmSelection(listOf(chosen))
                            }
                            config.selectionMode == PickerSelectionMode.FOLDER_OR_ALL_STORAGE && selectedPaths.isEmpty() -> {
                                if (currentDir != VIRTUAL_RECENT_FILES) {
                                    onConfirmSelection(listOf(currentDir))
                                } else {
                                    onConfirmSelection(listOf(ENTIRE_ACCESSIBLE_STORAGE))
                                }
                            }
                            else -> onConfirmSelection(selectedPaths)
                        }
                    },
                    onUseAllStorage = if (config.allowEntireStorage) {
                        { onConfirmSelection(listOf(ENTIRE_ACCESSIBLE_STORAGE)) }
                    } else null,
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                AnimatedContent(
                    targetState = currentDir,
                    transitionSpec = {
                        if (motion.effectivelyReduced || navDirection == 0) {
                            fadeIn(motion.fastTween(120)) togetherWith fadeOut(motion.fastTween(90))
                        } else {
                            val enter = slideInHorizontally(motion.precisionSpring()) { (it * 0.18f * navDirection).toInt() } +
                                fadeIn(motion.fastTween(150))
                            val exit = slideOutHorizontally(motion.fastTween(140)) { (-it * 0.12f * navDirection).toInt() } +
                                fadeOut(motion.fastTween(110))
                            enter togetherWith exit
                        }
                    },
                    label = "pickerDirTransition",
                ) { _ ->
                    val contentState = when {
                        isLoading -> 0
                        directoryError != null -> 1
                        filteredItems.isEmpty() -> 2
                        gridMode -> 3
                        else -> 4
                    }
                    AnimatedContent(
                        targetState = contentState,
                        transitionSpec = {
                            if (motion.effectivelyReduced) {
                                fadeIn(snap()) togetherWith fadeOut(snap())
                            } else {
                                fadeIn(motion.fastTween(150)) togetherWith fadeOut(motion.fastTween(100))
                            }
                        },
                        label = "pickerContentState",
                    ) { state ->
                        when (state) {
                            0 -> {
                                if (showDelayedLoader) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(top = 36.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        NineDotLoadingIndicator(size = 26.dp, label = "Loading items...")
                                    }
                                } else {
                                    Box(modifier = Modifier.fillMaxSize())
                                }
                            }
                            1 -> {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(24.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(Icons.Outlined.Lock, null, tint = palette.accent, modifier = Modifier.size(34.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Folder Restricted", style = MaterialTheme.typography.titleMedium, color = palette.primaryText)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(directoryError ?: "", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { navigateUp() }, modifier = Modifier.pressScale()) {
                                            Text("Go Back")
                                        }
                                        if (!hasAllAccess) {
                                            OutlinedButton(
                                                onClick = { navigateDir(viewModel.fileEngine.getAppWorkspaceDir().absolutePath, 0) },
                                                modifier = Modifier.pressScale(),
                                            ) {
                                                Text("App Workspace")
                                            }
                                        }
                                    }
                                }
                            }
                            2 -> {
                                FileNodeEmptyState(
                                    icon = Icons.Outlined.Folder,
                                    title = if (config.selectionMode == PickerSelectionMode.DESTINATION_FOLDER) {
                                        "No subfolders here"
                                    } else {
                                        "No matching items in this folder"
                                    },
                                    subtitle = if (config.selectionMode == PickerSelectionMode.DESTINATION_FOLDER) {
                                        "Tap Confirm Destination below or create a new folder."
                                    } else {
                                        "Browse another folder or adjust search/filter."
                                    },
                                )
                            }
                            3 -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    contentPadding = PaddingValues(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    items(filteredItems, key = { it.path }) { item ->
                                        val selectable = UniversalSelectionValidator.isItemSelectable(item, config)
                                        val isSel = item.path in selectedPaths
                                        PickerGridCard(
                                            item = item,
                                            isSelected = isSel,
                                            isSelectable = selectable,
                                            showThumbnails = prefs.showThumbnails,
                                            modifier = Modifier.animateItem(),
                                            onClick = {
                                                when {
                                                    item.isDirectory -> navigateDir(item.path, 1)
                                                    selectable -> toggleSelect(item)
                                                }
                                            },
                                            onToggleSelect = { toggleSelect(item) },
                                        )
                                    }
                                }
                            }
                            else -> {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    items(filteredItems, key = { it.path }) { item ->
                                        val selectable = UniversalSelectionValidator.isItemSelectable(item, config)
                                        val isSel = item.path in selectedPaths
                                        Column(modifier = Modifier.animateItem()) {
                                            PickerListRow(
                                                item = item,
                                                isSelected = isSel,
                                                isSelectable = selectable,
                                                incompatibleReason = if (!selectable && !item.isDirectory) config.filterSpec.incompatibleReason else null,
                                                showFolderCheckbox = item.isDirectory && isMulti && selectable,
                                                showThumbnails = prefs.showThumbnails,
                                                onRowClick = {
                                                    when {
                                                        item.isDirectory -> navigateDir(item.path, 1)
                                                        selectable -> toggleSelect(item)
                                                    }
                                                },
                                                onSelectToggle = { toggleSelect(item) },
                                            )
                                            HorizontalDivider(
                                                color = palette.divider,
                                                thickness = 0.5.dp,
                                                modifier = Modifier.padding(horizontal = 16.dp),
                                            )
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

    if (showCreateFolderDialog && currentDir != VIRTUAL_RECENT_FILES) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Create New Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val createdName = newFolderName.trim()
                    if (createdName.isNotEmpty()) {
                        scope.launch {
                            viewModel.fileEngine.createFolder(currentDir, createdName).fold(
                                onSuccess = { item ->
                                    newFolderName = ""
                                    showCreateFolderDialog = false
                                    navigateDir(item.path, 1)
                                    reloadTick++
                                },
                                onFailure = {
                                    viewModel.showMessage(it.message ?: "Failed to create folder")
                                    showCreateFolderDialog = false
                                },
                            )
                        }
                    }
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showCreateFileDialog && onCreateNewTextFile != null && currentDir != VIRTUAL_RECENT_FILES) {
        AlertDialog(
            onDismissRequest = { showCreateFileDialog = false },
            title = { Text("Create Text File") },
            text = {
                OutlinedTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    label = { Text("File name (e.g. notes.txt)") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newFileName.trim()
                    if (clean.isNotEmpty()) {
                        showCreateFileDialog = false
                        onCreateNewTextFile(currentDir, clean)
                    }
                }) { Text("Create & Edit") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFileDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun QuickLocationChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accentSelected: Boolean = false,
    testTag: String = "",
    onClick: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val targetBg = when {
        selected && accentSelected -> palette.accent
        selected -> palette.activeChipBg
        else -> palette.cardBg
    }
    val targetFg = when {
        selected && accentSelected -> PureWhite
        selected -> palette.activeChipText
        else -> palette.primaryText
    }
    val bg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(150),
        label = "quickLocBg",
    )
    val fg by animateColorAsState(
        targetValue = targetFg,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(150),
        label = "quickLocFg",
    )
    Surface(
        color = bg,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .pressScale()
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                if (motion.hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PickerListRow(
    item: FileNodeItem,
    isSelected: Boolean,
    isSelectable: Boolean,
    incompatibleReason: String?,
    showFolderCheckbox: Boolean,
    showThumbnails: Boolean,
    onRowClick: () -> Unit,
    onSelectToggle: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val bg by animateColorAsState(
        targetValue = if (isSelected) palette.cardBg else palette.primaryBg,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(140),
        label = "pickerRowBg",
    )
    val enabledAlpha = if (item.isDirectory || isSelectable) 1f else 0.44f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .alpha(enabledAlpha)
            .combinedClickable(
                onClick = onRowClick,
                onLongClick = { if (isSelectable) onSelectToggle() },
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("picker_row_${item.name}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!item.isDirectory && showThumbnails && item.category == FileCategory.IMAGES) {
            AsyncImage(
                model = File(item.path),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)),
            )
        } else {
            Icon(
                imageVector = iconForFile(item.isDirectory, item.category, item.extension),
                contentDescription = item.name,
                tint = palette.primaryText,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = palette.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = when {
                item.isDirectory -> "${item.childCount} items · ${FormatUtils.formatShortDate(item.lastModified)}"
                incompatibleReason != null -> incompatibleReason
                else -> "${FormatUtils.formatBytes(item.sizeBytes)} · ${FormatUtils.formatShortDate(item.lastModified)}"
            }
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isSelectable && (!item.isDirectory || showFolderCheckbox)) {
            IconButton(
                onClick = onSelectToggle,
                modifier = Modifier.testTag("picker_select_toggle_${item.name}"),
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "Deselect ${item.name}" else "Select ${item.name}",
                    tint = if (isSelected) palette.accent else palette.secondaryText,
                )
            }
        } else if (item.isDirectory) {
            Icon(Icons.Outlined.ChevronRight, "Open folder", tint = palette.secondaryText)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PickerGridCard(
    item: FileNodeItem,
    isSelected: Boolean,
    isSelectable: Boolean,
    showThumbnails: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onToggleSelect: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val cardBg by animateColorAsState(
        targetValue = if (isSelected) palette.darkSurface else palette.cardBg,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(140),
        label = "pickerGridBg",
    )
    val enabledAlpha = if (item.isDirectory || isSelectable) 1f else 0.44f
    Surface(
        color = cardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .pressScale()
            .alpha(enabledAlpha)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = { if (isSelectable) onToggleSelect() },
            ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (!item.isDirectory && showThumbnails && item.category == FileCategory.IMAGES) {
                    AsyncImage(
                        model = File(item.path),
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                } else {
                    Icon(
                        imageVector = iconForFile(item.isDirectory, item.category, item.extension),
                        contentDescription = item.name,
                        tint = if (isSelected) palette.onDarkSurface else palette.primaryText,
                        modifier = Modifier.size(32.dp).align(Alignment.Center),
                    )
                }
                if (isSelectable) {
                    Icon(
                        imageVector = if (isSelected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (isSelected) palette.accent else palette.secondaryText,
                        modifier = Modifier
                            .size(18.dp)
                            .align(Alignment.TopEnd)
                            .clickable { onToggleSelect() },
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.name,
                style = MaterialTheme.typography.labelSmall,
                color = if (isSelected) palette.onDarkSurface else palette.primaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PickerBottomConfirmBar(
    config: ToolPickerConfig,
    currentDir: String,
    selectedPaths: List<String>,
    isSingleFolderConfirm: Boolean,
    onConfirm: () -> Unit,
    onUseAllStorage: (() -> Unit)?,
) {
    val palette = LocalFileNodePalette.current
    val totalSelectedBytes = remember(selectedPaths) {
        selectedPaths
            .filterNot { it == ENTIRE_ACCESSIBLE_STORAGE }
            .sumOf { p ->
                val f = File(p)
                if (f.exists() && f.isFile) f.length() else 0L
            }
    }
    val hasSelection = selectedPaths.isNotEmpty()
    val buttonEnabled = when {
        isSingleFolderConfirm -> currentDir != VIRTUAL_RECENT_FILES
        config.selectionMode == PickerSelectionMode.FOLDER_OR_ALL_STORAGE -> true
        else -> hasSelection
    }

    val buttonText = when {
        isSingleFolderConfirm -> {
            val name = File(currentDir).name.ifEmpty { "Folder" }
            "${config.confirmButtonVerb}: $name"
        }
        config.selectionMode == PickerSelectionMode.FOLDER_OR_ALL_STORAGE -> {
            when {
                ENTIRE_ACCESSIBLE_STORAGE in selectedPaths -> "Use Entire Accessible Storage"
                selectedPaths.isNotEmpty() -> "${config.confirmButtonVerb} (${selectedPaths.size} folder${if (selectedPaths.size == 1) "" else "s"})"
                else -> "Use Current Folder"
            }
        }
        selectedPaths.isEmpty() -> config.emptySelectionHint
        else -> {
            val sizeLabel = if (totalSelectedBytes > 0L) " · ${FormatUtils.formatBytes(totalSelectedBytes)}" else ""
            "${config.confirmButtonVerb} (${selectedPaths.size}$sizeLabel)"
        }
    }

    Surface(
        color = palette.secondaryBg,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onUseAllStorage != null && ENTIRE_ACCESSIBLE_STORAGE !in selectedPaths) {
                    OutlinedButton(
                        onClick = onUseAllStorage,
                        modifier = Modifier
                            .height(48.dp)
                            .pressScale(),
                    ) {
                        Text("All Storage", maxLines = 1)
                    }
                }
                Button(
                    onClick = onConfirm,
                    enabled = buttonEnabled,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(enabled = buttonEnabled)
                        .testTag("picker_confirm_button"),
                ) {
                    Text(buttonText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun buildPickerBreadcrumbs(path: String): List<Pair<String, String>> {
    val parts = path.split('/').filter { it.isNotEmpty() }
    if (parts.isEmpty()) return listOf("/" to "/")
    val list = ArrayList<Pair<String, String>>(parts.size)
    val sb = StringBuilder()
    parts.forEach { seg ->
        sb.append('/').append(seg)
        list.add(seg to sb.toString())
    }
    return list.takeLast(5)
}
