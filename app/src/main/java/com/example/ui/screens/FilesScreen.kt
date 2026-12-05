package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Hexagon
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.FileCategory
import com.example.data.model.FileNodeItem
import com.example.data.model.ListDensity
import com.example.data.model.SortField
import com.example.data.model.ViewMode
import com.example.ui.FileNodeViewModel
import com.example.ui.components.AnimatedCountLabel
import com.example.ui.components.ContextAwareFabMenu
import com.example.ui.components.DeviceFolderPickerDialog
import com.example.ui.components.FabMenuAction
import com.example.ui.components.FileNodeAnimatedChip
import com.example.ui.components.FileNodeEmptyState
import com.example.ui.components.MinimalSkeletonRow
import com.example.ui.components.NineDotLoadingIndicator
import com.example.ui.components.UniversalSelectionValidator
import com.example.ui.components.iconForFile
import com.example.ui.components.pressScale
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.fileNodeSharedBounds
import com.example.ui.theme.fileNodeSharedElement
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FilesScreen(
    viewModel: FileNodeViewModel,
    onOpenSearch: () -> Unit,
    onOpenFileViewer: (String) -> Unit,
    onOpenFileInspector: (String) -> Unit,
    onOpenArchiveBrowser: (String) -> Unit,
    onOpenCreateArchive: (List<String>, String) -> Unit,
    onRequestImportFiles: (String) -> Unit = {},
    onOpenBatchRename: (List<String>) -> Unit,
    onOpenCompare: (List<String>) -> Unit = {},
    onOpenSplitMerge: (List<String>) -> Unit = {},
    onOpenChecksum: (List<String>) -> Unit = {},
    onOpenMetadataStrip: (List<String>) -> Unit = {},
    onOpenHexViewer: (String) -> Unit = {},
    onOpenTextEditor: (String) -> Unit = {},
    onOpenRecycleBin: () -> Unit,
    onOpenWorkspaceManager: () -> Unit,
    onRequestAllFilesPermission: () -> Unit,
    onRequestSafTreePicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeIdx by viewModel.activeTabIndex.collectAsStateWithLifecycle()
    val activeTab = tabs.getOrNull(activeIdx)
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedPaths by viewModel.selectedPaths.collectAsStateWithLifecycle()
    val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()
    val volumes by viewModel.storageVolumes.collectAsStateWithLifecycle()
    val hasAllAccess by viewModel.hasAllFilesAccess.collectAsStateWithLifecycle()
    val secondaryPath by viewModel.secondaryPanePath.collectAsStateWithLifecycle()
    val secondaryItems by viewModel.secondaryPaneItems.collectAsStateWithLifecycle()
    val navDirection by viewModel.folderNavDirection.collectAsStateWithLifecycle()

    var showLocationsSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var contextItem by remember { mutableStateOf<FileNodeItem?>(null) }
    var renameTarget by remember { mutableStateOf<FileNodeItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteConfirmPaths by remember { mutableStateOf<List<String>?>(null) }
    var deletePermanent by remember { mutableStateOf(false) }
    var newFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var newFolderDestPath by remember { mutableStateOf("") }
    var showNewFolderDestPicker by remember { mutableStateOf(false) }
    var newFileDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("") }
    var newFileDestPath by remember { mutableStateOf("") }
    var showNewFileDestPicker by remember { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }
    var storageFooterHeightPx by remember { mutableIntStateOf(0) }
    var hideWarningTarget by remember { mutableStateOf<FileNodeItem?>(null) }

    val currentPath = activeTab?.path ?: viewModel.defaultAccessibleRoot()
    val currentItems = activeTab?.items ?: emptyList()
    val itemByPath = remember(currentItems) { currentItems.associateBy { it.path } }
    val isCategoryOverview = selectedCategory != FileCategory.ALL
    val dirAccessState by produceState(
        initialValue = Triple(false, false, false),
        key1 = currentPath,
        key2 = hasAllAccess,
    ) {
        value = withContext(Dispatchers.IO) {
            if (currentPath.startsWith("content://") || UniversalSelectionValidator.isVaultRestrictedPath(currentPath)) {
                Triple(false, false, false)
            } else {
                val f = File(currentPath)
                val readable = f.exists() && f.isDirectory && f.canRead()
                val writable = readable && f.canWrite()
                val canUp = f.parentFile?.canRead() == true
                Triple(readable, writable, canUp)
            }
        }
    }
    val isReadableDir = dirAccessState.first
    val isWritableDir = dirAccessState.second
    val canNavigateUp = dirAccessState.third
    val currentDirLabel = remember(currentPath) {
        currentPath.substringAfterLast('/').ifEmpty { "Storage" }
    }
    val isCurrentBookmarked = currentPath in prefs.bookmarks

    BackHandler(enabled = fabExpanded || selectedPaths.isNotEmpty() || canNavigateUp) {
        when {
            fabExpanded -> fabExpanded = false
            selectedPaths.isNotEmpty() -> viewModel.clearSelection()
            else -> viewModel.navigateUp()
        }
    }

    // Delay loading indicator >120ms so fast folder switches never flash spinners
    var showDelayedLoader by remember { mutableStateOf(false) }
    LaunchedEffect(activeTab?.isLoading, currentPath) {
        if (activeTab?.isLoading == true) {
            delay(130L)
            showDelayedLoader = true
        } else {
            showDelayedLoader = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .fileNodeSharedBounds("bento_container_files", cornerRadius = 0.dp)
            .background(palette.primaryBg),
    ) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Animated Explorer Header <-> Contextual Selection Bar
        AnimatedContent(
            targetState = selectedPaths.isNotEmpty(),
            transitionSpec = {
                if (motion.effectivelyReduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    (fadeIn(motion.fastTween(180)) + slideInVertically(motion.precisionSpring()) { -it / 4 })
                        .togetherWith(fadeOut(motion.fastTween(120)) + slideOutVertically(motion.fastTween(140)) { -it / 4 })
                }
            },
            label = "filesHeaderSelectionTransition",
        ) { isSelecting ->
            if (isSelecting) {
                val selectedSize = currentItems.filter { it.path in selectedPaths }.sumOf { it.sizeBytes }
                Surface(
                    color = palette.darkSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { viewModel.clearSelection() }) {
                                Icon(Icons.Outlined.Close, "Clear selection", tint = palette.onDarkSurface)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                AnimatedCountLabel(
                                    count = selectedPaths.size,
                                    suffix = " selected",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.onDarkSurface,
                                )
                                Text(
                                    text = FormatUtils.formatBytes(selectedSize),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.onDarkSurfaceSecondary,
                                )
                            }
                            IconButton(onClick = { viewModel.selectAllInActiveTab() }) {
                                Icon(Icons.Outlined.SelectAll, "Select all", tint = palette.onDarkSurface)
                            }
                            IconButton(onClick = { viewModel.invertSelectionInActiveTab() }) {
                                Icon(Icons.Outlined.CheckBox, "Invert selection", tint = palette.onDarkSurface)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SelectionActionChip("Copy", Icons.Outlined.ContentCopy) {
                                viewModel.copyToClipboard(selectedPaths.toList(), isCut = false)
                            }
                            SelectionActionChip("Move", Icons.Outlined.ContentCut) {
                                viewModel.copyToClipboard(selectedPaths.toList(), isCut = true)
                            }
                            SelectionActionChip("Compress", Icons.Outlined.Archive) {
                                val list = selectedPaths.toList()
                                viewModel.clearSelection()
                                onOpenCreateArchive(list, currentPath)
                            }
                            SelectionActionChip("Rename", Icons.Outlined.DriveFileRenameOutline) {
                                val list = selectedPaths.toList()
                                viewModel.clearSelection()
                                onOpenBatchRename(list)
                            }
                            if (selectedPaths.size == 2) {
                                SelectionActionChip("Compare", Icons.Outlined.CompareArrows) {
                                    val list = selectedPaths.toList()
                                    viewModel.clearSelection()
                                    onOpenCompare(list)
                                }
                            }
                            val selectedPartFiles = selectedPaths.filter { com.example.ui.components.UniversalSelectionValidator.isPartFile(it) }
                            if (selectedPartFiles.isNotEmpty()) {
                                SelectionActionChip("Merge", Icons.Outlined.FileCopy) {
                                    viewModel.clearSelection()
                                    onOpenSplitMerge(selectedPartFiles)
                                }
                            }
                            val selectedRegularFiles = remember(selectedPaths, itemByPath) {
                                selectedPaths.filter { itemByPath[it]?.isDirectory == false }
                            }
                            if (selectedRegularFiles.isNotEmpty()) {
                                SelectionActionChip("Checksum", Icons.Outlined.Tag) {
                                    viewModel.clearSelection()
                                    onOpenChecksum(selectedRegularFiles)
                                }
                            }
                            val selectedImages = selectedPaths.filter {
                                File(it).extension.lowercase() in com.example.ui.components.UniversalSelectionValidator.imageMetadataExtensionSet()
                            }
                            if (selectedImages.isNotEmpty()) {
                                SelectionActionChip("Strip EXIF", Icons.Outlined.Security) {
                                    viewModel.clearSelection()
                                    onOpenMetadataStrip(selectedImages)
                                }
                            }
                            SelectionActionChip("Vault", Icons.Outlined.Lock) {
                                viewModel.importToVault(selectedPaths.toList(), deleteOriginal = false)
                                viewModel.clearSelection()
                            }
                            SelectionActionChip("Share", Icons.Outlined.Share) {
                                viewModel.launchIntentSafely(viewModel.fileEngine.buildShareIntent(selectedPaths.toList()))
                            }
                            SelectionActionChip("Delete", Icons.Outlined.DeleteOutline) {
                                deleteConfirmPaths = selectedPaths.toList()
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                IconButton(
                    onClick = { showLocationsSheet = true },
                    modifier = Modifier.testTag("files_locations_button"),
                ) {
                    Icon(Icons.Outlined.Menu, "Storage locations", tint = palette.primaryText)
                }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showLocationsSheet = true }
                            .padding(horizontal = 4.dp),
                    ) {
                        Text(
                            text = "Files",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.primaryText,
                            modifier = Modifier.fileNodeSharedElement("bento_title_files"),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = activeTab?.title ?: "Storage",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = palette.secondaryText,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = clipboard.paths.isNotEmpty() && isWritableDir && !isCategoryOverview,
                        enter = fadeIn(motion.fastTween(150)),
                        exit = fadeOut(motion.fastTween(110)),
                    ) {
                        IconButton(
                            onClick = { viewModel.pasteClipboard(currentPath) },
                            modifier = Modifier
                                .pressScale()
                                .testTag("files_paste_button"),
                        ) {
                            Icon(Icons.Outlined.ContentPaste, "Paste", tint = palette.accent)
                        }
                    }
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier
                            .fileNodeSharedBounds("search_bar_shared", cornerRadius = 20.dp)
                            .testTag("files_search_button"),
                    ) {
                        Icon(Icons.Outlined.Search, "Search", tint = palette.primaryText)
                    }
                Box {
                    IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.testTag("files_overflow_button")) {
                        Icon(Icons.Outlined.MoreVert, "More", tint = palette.primaryText)
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                    ) {
                        if (isWritableDir && !isCategoryOverview) {
                            DropdownMenuItem(
                                text = { Text("New Folder") },
                                leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    newFolderDestPath = currentPath
                                    newFolderName = ""
                                    newFolderDialog = true
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("New Tab") },
                            leadingIcon = { Icon(Icons.Outlined.Add, null) },
                            onClick = { showOverflowMenu = false; viewModel.addNewTab(currentPath) },
                        )
                        DropdownMenuItem(
                            text = { Text(if (prefs.viewMode == ViewMode.DUAL_PANEL) "Single Panel" else "Dual Panel") },
                            onClick = {
                                showOverflowMenu = false
                                viewModel.setViewMode(
                                    if (prefs.viewMode == ViewMode.DUAL_PANEL) ViewMode.STANDARD_LIST else ViewMode.DUAL_PANEL
                                )
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Grid / List Toggle") },
                            onClick = {
                                showOverflowMenu = false
                                viewModel.setViewMode(
                                    if (prefs.viewMode == ViewMode.GRID) ViewMode.STANDARD_LIST else ViewMode.GRID
                                )
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Sort: ${prefs.sortField.label} (${if (prefs.sortAscending) "Asc" else "Desc"})") },
                            onClick = {
                                showOverflowMenu = false
                                val nextField = SortField.entries[(prefs.sortField.ordinal + 1) % SortField.entries.size]
                                viewModel.setSort(nextField, prefs.sortAscending)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (prefs.showHiddenFiles) "Hide Dotfiles" else "Show Dotfiles") },
                            onClick = {
                                showOverflowMenu = false
                                viewModel.updateBooleanPref("show_hidden", !prefs.showHiddenFiles)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Workspaces & Tabs") },
                            onClick = { showOverflowMenu = false; onOpenWorkspaceManager() },
                        )
                        DropdownMenuItem(
                            text = { Text("Recycle Bin") },
                            onClick = { showOverflowMenu = false; onOpenRecycleBin() },
                        )
                    }
                }
                }
            }
        }

        // Folder Tabs Bar if > 1 tab
        AnimatedVisibility(
            visible = tabs.size > 1,
            enter = expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(150)),
            exit = shrinkVertically(motion.fastTween(140)) + fadeOut(motion.fastTween(100)),
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(tabs, key = { idx, t -> "${t.id}_$idx" }) { idx, tab ->
                    val selected = idx == activeIdx
                    val tabBg by animateColorAsState(
                        targetValue = if (selected) palette.activeChipBg else palette.cardBg,
                        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(150),
                        label = "tabBg",
                    )
                    val tabFg by animateColorAsState(
                        targetValue = if (selected) palette.activeChipText else palette.primaryText,
                        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(150),
                        label = "tabFg",
                    )
                    Surface(
                        color = tabBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .animateItem()
                            .pressScale()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.switchTab(idx)
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = tabFg,
                            )
                            if (tabs.size > 1) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Close tab",
                                    tint = if (selected) palette.activeChipText else palette.secondaryText,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { viewModel.closeTab(idx) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Fixed-height animated Breadcrumb Navigation
        val pathSegments = remember(currentPath) { buildBreadcrumbs(currentPath) }
        AnimatedContent(
            targetState = pathSegments,
            transitionSpec = {
                if (motion.effectivelyReduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn(motion.fastTween(160)) togetherWith fadeOut(motion.fastTween(120))
                }
            },
            label = "breadcrumbTransition",
        ) { segments ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                segments.forEachIndexed { idx, (label, segPath) ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (idx == segments.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (idx == segments.lastIndex) palette.primaryText else palette.secondaryText,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { viewModel.navigateToPath(segPath) }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                    if (idx < segments.lastIndex) {
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = palette.secondaryText,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        // Category Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(FileCategory.entries) { cat ->
                FileNodeAnimatedChip(
                    label = cat.label,
                    selected = cat == selectedCategory,
                    onClick = { viewModel.selectCategory(cat) },
                    testTag = "filter_chip_${cat.name.lowercase()}",
                )
            }
        }

        // Permission restriction notice if needed
        AnimatedVisibility(
            visible = !hasAllAccess,
            enter = expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(150)),
            exit = shrinkVertically(motion.fastTween(140)) + fadeOut(motion.fastTween(100)),
        ) {
            Surface(
                color = palette.secondaryBg,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Scoped mode: grant All Files Access or pick a folder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondaryText,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRequestAllFilesPermission, modifier = Modifier.pressScale()) {
                        Text("Settings", color = palette.accent)
                    }
                    TextButton(onClick = onRequestSafTreePicker, modifier = Modifier.pressScale()) {
                        Text("Pick Folder", color = palette.primaryText)
                    }
                }
            }
        }

        // Main File Area (Dual Panel, Grid, or Swiss List) with PullToRefresh + Directional Folder Transition
        PullToRefreshBox(
            isRefreshing = activeTab?.isLoading == true && showDelayedLoader && currentItems.isNotEmpty(),
            onRefresh = { viewModel.loadActiveTab() },
            modifier = Modifier.weight(1f),
        ) {
            AnimatedContent(
                targetState = currentPath,
                transitionSpec = {
                    if (motion.effectivelyReduced || navDirection == 0) {
                        fadeIn(motion.fastTween(140)) togetherWith fadeOut(motion.fastTween(100))
                    } else {
                        val enterSlide = slideInHorizontally(motion.precisionSpring()) { width ->
                            (width * 0.22f * navDirection).toInt()
                        } + fadeIn(motion.fastTween(180))
                        val exitSlide = slideOutHorizontally(motion.fastTween(160)) { width ->
                            (-width * 0.14f * navDirection).toInt()
                        } + fadeOut(motion.fastTween(120))
                        enterSlide togetherWith exitSlide
                    }
                },
                label = "folderNavigationSlide",
            ) { folderPath ->
                val savedPos = remember(folderPath) { viewModel.getFolderScrollPosition(folderPath) }
                val listState = remember(folderPath) {
                    LazyListState(savedPos.first, savedPos.second)
                }
                val gridState = remember(folderPath) {
                    LazyGridState(savedPos.first, savedPos.second)
                }
                DisposableEffect(folderPath) {
                    onDispose {
                        if (prefs.viewMode == ViewMode.GRID || prefs.viewMode == ViewMode.LARGE_GRID) {
                            viewModel.saveFolderScrollPosition(
                                folderPath,
                                gridState.firstVisibleItemIndex,
                                gridState.firstVisibleItemScrollOffset,
                            )
                        } else {
                            viewModel.saveFolderScrollPosition(
                                folderPath,
                                listState.firstVisibleItemIndex,
                                listState.firstVisibleItemScrollOffset,
                            )
                        }
                    }
                }

                val paneState = when {
                    activeTab?.isLoading == true && currentItems.isEmpty() -> 0
                    activeTab?.error != null -> 1
                    currentItems.isEmpty() -> 2
                    prefs.viewMode == ViewMode.DUAL_PANEL -> 3
                    prefs.viewMode == ViewMode.GRID || prefs.viewMode == ViewMode.LARGE_GRID -> 4
                    else -> 5
                }
                AnimatedContent(
                    targetState = paneState,
                    transitionSpec = {
                        if (motion.effectivelyReduced) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            fadeIn(motion.fastTween(160)) togetherWith fadeOut(motion.fastTween(110))
                        }
                    },
                    label = "filesViewContentState",
                ) { state ->
                if (state == 0) {
                    if (showDelayedLoader) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Spacer(modifier = Modifier.height(24.dp))
                            NineDotLoadingIndicator(size = 28.dp, label = "Reading directory...")
                            Spacer(modifier = Modifier.height(16.dp))
                            repeat(5) { MinimalSkeletonRow() }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                } else if (state == 1 && activeTab?.error != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Outlined.Lock, null, tint = palette.accent, modifier = Modifier.size(36.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Access Restricted",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.primaryText,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = activeTab.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondaryText,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!hasAllAccess) {
                                TextButton(onClick = onRequestAllFilesPermission) {
                                    Text("Grant Permission", color = palette.accent)
                                }
                            } else {
                                TextButton(onClick = { viewModel.navigateUp() }) {
                                    Text("Go Back", color = palette.accent)
                                }
                            }
                            TextButton(onClick = onRequestSafTreePicker) {
                                Text("Pick Folder (SAF)", color = palette.primaryText)
                            }
                            val ownAppData = context.getExternalFilesDir(null)?.parentFile
                            if (currentPath.contains("/Android/data") && ownAppData != null && ownAppData.canRead()) {
                                TextButton(onClick = { viewModel.navigateToPath(ownAppData.absolutePath) }) {
                                    Text("FileNode Data")
                                }
                            } else {
                                TextButton(onClick = { viewModel.navigateToPath(viewModel.fileEngine.getAppWorkspaceDir().absolutePath) }) {
                                    Text("Workspace")
                                }
                            }
                        }
                    }
                } else if (state == 2) {
                    FileNodeEmptyState(
                        icon = Icons.Outlined.Folder,
                        title = "No files in this view",
                        subtitle = "Create a folder or adjust your category filter.",
                        actionLabel = "Create Folder",
                        onAction = {
                            newFolderDestPath = currentPath
                            newFolderName = ""
                            newFolderDialog = true
                        },
                    )
                } else if (state == 3) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            items(currentItems, key = { it.path }) { item ->
                                Column(modifier = Modifier.animateItem()) {
                                    FileListRow(
                                        item = item,
                                        density = ListDensity.COMPACT,
                                        showThumbnails = prefs.showThumbnails,
                                        showExtensions = prefs.showExtensions,
                                        isSelected = item.path in selectedPaths,
                                        onClick = {
                                            if (item.isDirectory) viewModel.navigateToPath(item.path)
                                            else openFileOrArchive(item, viewModel, onOpenFileViewer, onOpenArchiveBrowser)
                                        },
                                        onLongClick = {
                                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.toggleSelection(item.path)
                                        },
                                        onMoreClick = { contextItem = item },
                                    )
                                    HorizontalDivider(color = palette.divider, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
                                }
                            }
                        }
                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.divider))
                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.secondaryBg)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = {
                                        File(secondaryPath).parentFile?.takeIf { it.canRead() }
                                            ?.let { viewModel.navigateSecondaryPane(it.absolutePath) }
                                    },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Up", tint = palette.primaryText, modifier = Modifier.size(16.dp))
                                }
                                Text(
                                    text = File(secondaryPath).name.ifEmpty { "Pane 2" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            LazyColumn(modifier = Modifier.weight(1f)) {
                                items(secondaryItems, key = { it.path }) { item ->
                                    Column(modifier = Modifier.animateItem()) {
                                        FileListRow(
                                            item = item,
                                            density = ListDensity.COMPACT,
                                            showThumbnails = false,
                                            showExtensions = prefs.showExtensions,
                                            isSelected = false,
                                            onClick = {
                                                if (item.isDirectory) viewModel.navigateSecondaryPane(item.path)
                                                else openFileOrArchive(item, viewModel, onOpenFileViewer, onOpenArchiveBrowser)
                                            },
                                            onLongClick = {},
                                            onMoreClick = { contextItem = item },
                                        )
                                        HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                                    }
                                }
                            }
                        }
                    }
                } else if (prefs.viewMode == ViewMode.GRID || prefs.viewMode == ViewMode.LARGE_GRID) {
                    val cols = if (prefs.viewMode == ViewMode.LARGE_GRID) 2 else 3
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(cols),
                        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(currentItems, key = { it.path }) { item ->
                            val selected = item.path in selectedPaths
                            val cardBg by animateColorAsState(
                                targetValue = if (selected) palette.darkSurface else palette.cardBg,
                                animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(160),
                                label = "gridCardBg",
                            )
                            Surface(
                                color = cardBg,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .animateItem()
                                    .pressScale()
                                    .clip(RoundedCornerShape(16.dp))
                                    .combinedClickable(
                                        onClick = {
                                            if (selectedPaths.isNotEmpty()) viewModel.toggleSelection(item.path)
                                            else if (item.isDirectory) viewModel.navigateToPath(item.path)
                                            else openFileOrArchive(item, viewModel, onOpenFileViewer, onOpenArchiveBrowser)
                                        },
                                        onLongClick = {
                                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.toggleSelection(item.path)
                                        },
                                    ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    if (prefs.showThumbnails && item.category == FileCategory.IMAGES && !item.isDirectory) {
                                        val thumbReq = remember(item.path) {
                                            ImageRequest.Builder(context)
                                                .data(File(item.path))
                                                .size(168)
                                                .crossfade(false)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = thumbReq,
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(if (cols == 2) 84.dp else 56.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = iconForFile(item.isDirectory, item.category, item.extension),
                                            contentDescription = item.name,
                                            tint = if (selected) palette.onDarkSurface else palette.primaryText,
                                            modifier = Modifier.size(34.dp),
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = displayFileName(item, prefs.showExtensions),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = if (selected) palette.onDarkSurface else palette.primaryText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 88.dp),
                    ) {
                        val animateRows = motion.allowStagger && currentItems.size <= 80
                        itemsIndexed(currentItems, key = { _, item -> item.path }) { idx, item ->
                            Column(modifier = if (animateRows) Modifier.animateItem() else Modifier) {
                                FileListRow(
                                    item = item,
                                    density = prefs.listDensity,
                                    showThumbnails = prefs.showThumbnails,
                                    showExtensions = prefs.showExtensions,
                                    isSelected = item.path in selectedPaths,
                                    onClick = {
                                        if (selectedPaths.isNotEmpty()) {
                                            viewModel.toggleSelection(item.path)
                                        } else if (item.isDirectory) {
                                            viewModel.navigateToPath(item.path)
                                        } else {
                                            openFileOrArchive(item, viewModel, onOpenFileViewer, onOpenArchiveBrowser)
                                        }
                                    },
                                    onLongClick = {
                                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.toggleSelection(item.path)
                                    },
                                    onMoreClick = { contextItem = item },
                                )
                                if (idx < currentItems.lastIndex) {
                                    HorizontalDivider(
                                        color = palette.divider,
                                        thickness = 0.6.dp,
                                        modifier = Modifier.padding(horizontal = 20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
        }

        // Storage Footer Card matching Reference Screen 2
        val primaryVol = remember(volumes, currentPath) {
            volumes.firstOrNull { currentPath.startsWith(it.path) } ?: volumes.firstOrNull()
        }
        val storageFooterVisible = prefs.showStorageFooter && primaryVol != null
        if (storageFooterVisible && primaryVol != null) {
            val animatedVolProgress by animateFloatAsState(
                targetValue = (primaryVol.usedPercent / 100f).coerceIn(0f, 1f),
                animationSpec = if (motion.effectivelyReduced || !motion.allowChartAnimation) snap() else motion.precisionSpring(),
                label = "footerStorageProgress",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { storageFooterHeightPx = it.height }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Surface(
                    color = palette.cardBg,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Storage,
                                contentDescription = null,
                                tint = palette.primaryText,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = primaryVol.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.primaryText,
                                )
                                Text(
                                    text = "${FormatUtils.formatBytes(primaryVol.usedBytes)} / ${FormatUtils.formatBytes(primaryVol.totalBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.secondaryText,
                                )
                            }
                            Text(
                                text = "${primaryVol.usedPercent}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.primaryText,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { animatedVolProgress },
                            color = palette.darkSurface,
                            trackColor = palette.divider,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                    }
                }
            }
        } else {
            LaunchedEffect(Unit) { storageFooterHeightPx = 0 }
        }
    }

    val filesFabActions = buildList {
        if (isWritableDir && !isCategoryOverview) {
            add(
                FabMenuAction(
                    id = "create_folder",
                    label = "Create Folder",
                    icon = Icons.Outlined.CreateNewFolder,
                    subtitle = "In $currentDirLabel",
                    testTag = "files_fab_create_folder",
                    onClick = {
                        newFolderDestPath = currentPath
                        newFolderName = ""
                        newFolderDialog = true
                    },
                )
            )
            add(
                FabMenuAction(
                    id = "create_file",
                    label = "Create File",
                    icon = Icons.Outlined.NoteAdd,
                    subtitle = "In $currentDirLabel",
                    testTag = "files_fab_create_file",
                    onClick = {
                        newFileDestPath = currentPath
                        newFileName = ""
                        newFileDialog = true
                    },
                )
            )
            add(
                FabMenuAction(
                    id = "create_archive",
                    label = "Create Archive",
                    icon = Icons.Outlined.Archive,
                    subtitle = if (selectedPaths.isNotEmpty()) "${selectedPaths.size} selected" else "Save to $currentDirLabel",
                    testTag = "files_fab_create_archive",
                    onClick = {
                        onOpenCreateArchive(selectedPaths.toList(), currentPath)
                    },
                )
            )
            add(
                FabMenuAction(
                    id = "import_files",
                    label = "Import Files",
                    icon = Icons.Outlined.FileUpload,
                    subtitle = "Into $currentDirLabel",
                    testTag = "files_fab_import_files",
                    onClick = {
                        onRequestImportFiles(currentPath)
                    },
                )
            )
            if (clipboard.paths.isNotEmpty()) {
                add(
                    FabMenuAction(
                        id = "paste",
                        label = "Paste (${clipboard.paths.size})",
                        icon = Icons.Outlined.ContentPaste,
                        subtitle = "Into $currentDirLabel",
                        testTag = "files_fab_paste",
                        onClick = {
                            viewModel.pasteClipboard(currentPath)
                        },
                    )
                )
            }
        }
        if (isReadableDir && !isCategoryOverview) {
            add(
                FabMenuAction(
                    id = "bookmark_current",
                    label = if (isCurrentBookmarked) "Remove Bookmark" else "Bookmark Current Folder",
                    icon = if (isCurrentBookmarked) Icons.Outlined.BookmarkRemove else Icons.Outlined.BookmarkAdd,
                    subtitle = currentDirLabel,
                    testTag = "files_fab_bookmark",
                    onClick = {
                        viewModel.toggleBookmark(currentPath)
                        viewModel.showMessage(
                            if (isCurrentBookmarked) "Removed bookmark for $currentDirLabel"
                            else "Bookmarked $currentDirLabel",
                        )
                    },
                )
            )
        }
    }

    val density = LocalDensity.current
    val fabBottomOffset = if (prefs.showStorageFooter && storageFooterHeightPx > 0) {
        with(density) { storageFooterHeightPx.toDp() } + 12.dp
    } else {
        18.dp
    }

    ContextAwareFabMenu(
        actions = filesFabActions,
        expanded = fabExpanded,
        onExpandedChange = { fabExpanded = it },
        bottomOffset = fabBottomOffset,
        fabTestTag = "files_fab_button",
        fabContentDescription = "Files Actions",
    )
    }

    // File Context Bottom Sheet
    if (contextItem != null) {
        val item = contextItem!!
        ModalBottomSheet(
            onDismissRequest = { contextItem = null },
            containerColor = palette.secondaryBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (item.isDirectory) "${item.childCount} items · ${FormatUtils.formatFullDateTime(item.lastModified)}"
                    else "${FormatUtils.formatBytes(item.sizeBytes)} · ${FormatUtils.formatFullDateTime(item.lastModified)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = palette.divider)

                ContextSheetAction("Open", Icons.Outlined.OpenInNew) {
                    contextItem = null
                    if (item.isDirectory) viewModel.navigateToPath(item.path)
                    else openFileOrArchive(item, viewModel, onOpenFileViewer, onOpenArchiveBrowser)
                }
                if (!item.isDirectory) {
                    ContextSheetAction("Open with External App", Icons.Outlined.OpenInNew) {
                        contextItem = null
                        viewModel.launchIntentSafely(viewModel.fileEngine.buildOpenWithIntent(item.path))
                    }
                }
                ContextSheetAction("Copy", Icons.Outlined.ContentCopy) {
                    contextItem = null
                    viewModel.copyToClipboard(listOf(item.path), isCut = false)
                }
                ContextSheetAction("Move", Icons.Outlined.ContentCut) {
                    contextItem = null
                    viewModel.copyToClipboard(listOf(item.path), isCut = true)
                }
                ContextSheetAction("Rename", Icons.Outlined.DriveFileRenameOutline) {
                    renameTarget = item
                    renameText = item.name
                    contextItem = null
                }
                ContextSheetAction("Duplicate", Icons.Outlined.FileCopy) {
                    contextItem = null
                    viewModel.duplicateItem(item.path)
                }
                ContextSheetAction("Compress", Icons.Outlined.Archive) {
                    contextItem = null
                    onOpenCreateArchive(listOf(item.path), currentPath)
                }
                ContextSheetAction("Compare With...", Icons.Outlined.CompareArrows) {
                    contextItem = null
                    onOpenCompare(listOf(item.path))
                }
                if (!item.isDirectory) {
                    val isPart = com.example.ui.components.UniversalSelectionValidator.isPartFile(item.name)
                    ContextSheetAction(if (isPart) "Merge Split Parts" else "Split into Parts", Icons.Outlined.FileCopy) {
                        contextItem = null
                        onOpenSplitMerge(listOf(item.path))
                    }
                    ContextSheetAction("Generate Checksum", Icons.Outlined.Tag) {
                        contextItem = null
                        onOpenChecksum(listOf(item.path))
                    }
                    if (item.extension.lowercase() in com.example.ui.components.UniversalSelectionValidator.editableTextExtensionSet()) {
                        ContextSheetAction("Open in Text Editor", Icons.Outlined.EditNote) {
                            contextItem = null
                            onOpenTextEditor(item.path)
                        }
                    }
                    if (item.extension.lowercase() in com.example.ui.components.UniversalSelectionValidator.imageMetadataExtensionSet()) {
                        ContextSheetAction("Strip EXIF Metadata", Icons.Outlined.Security) {
                            contextItem = null
                            onOpenMetadataStrip(listOf(item.path))
                        }
                    }
                    ContextSheetAction("Open in Hex Viewer", Icons.Outlined.Hexagon) {
                        contextItem = null
                        onOpenHexViewer(item.path)
                    }
                }
                ContextSheetAction(if (item.isHidden) "Unhide" else "Hide", Icons.Outlined.VisibilityOff) {
                    contextItem = null
                    if (prefs.safetyMode && item.isSystemImportant) {
                        hideWarningTarget = item
                    } else {
                        viewModel.toggleHideItem(item.path)
                    }
                }
                if (!item.isDirectory) {
                    ContextSheetAction("Move to Vault", Icons.Outlined.Lock) {
                        contextItem = null
                        viewModel.importToVault(listOf(item.path), deleteOriginal = true)
                    }
                }
                ContextSheetAction(
                    if (item.path in prefs.favourites) "Remove from Favourites" else "Add to Favourites",
                    Icons.Outlined.StarBorder,
                ) {
                    contextItem = null
                    viewModel.toggleFavourite(item.path)
                }
                if (item.isDirectory) {
                    ContextSheetAction(
                        if (item.path in prefs.bookmarks) "Remove Bookmark" else "Bookmark Folder",
                        Icons.Outlined.BookmarkBorder,
                    ) {
                        contextItem = null
                        viewModel.toggleBookmark(item.path)
                    }
                }
                if (!item.isDirectory) {
                    ContextSheetAction("Share", Icons.Outlined.Share) {
                        contextItem = null
                        viewModel.launchIntentSafely(viewModel.fileEngine.buildShareIntent(listOf(item.path)))
                    }
                }
                ContextSheetAction("Properties & Inspector", Icons.Outlined.Info) {
                    contextItem = null
                    onOpenFileInspector(item.path)
                }
                ContextSheetAction("Delete", Icons.Outlined.DeleteOutline, isDestructive = true) {
                    contextItem = null
                    deleteConfirmPaths = listOf(item.path)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Storage Locations Bottom Sheet
    if (showLocationsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLocationsSheet = false },
            containerColor = palette.secondaryBg,
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("Storage Locations", style = MaterialTheme.typography.titleLarge, color = palette.primaryText)
                Spacer(modifier = Modifier.height(12.dp))
                volumes.forEach { vol ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressScale(pressedScale = 0.985f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showLocationsSheet = false
                                viewModel.navigateToPath(vol.path)
                            }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Storage, null, tint = palette.primaryText)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(vol.name, style = MaterialTheme.typography.titleSmall, color = palette.primaryText)
                            Text(
                                "${FormatUtils.formatBytes(vol.usedBytes)} / ${FormatUtils.formatBytes(vol.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondaryText,
                            )
                        }
                        if (!vol.isAccessible) {
                            Text("Restricted", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                        }
                    }
                }
                val root = viewModel.fileEngine.getPrimaryStorageRoot().absolutePath
                val quickDirs = listOf("Download", "Documents", "Pictures", "Movies", "Music", "DCIM")
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = palette.divider)
                Text("Quick Folders", style = MaterialTheme.typography.labelLarge, color = palette.secondaryText)
                Spacer(modifier = Modifier.height(6.dp))
                quickDirs.forEach { folderName ->
                    val folder = File(root, folderName)
                    if (folder.exists() && folder.canRead()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showLocationsSheet = false
                                    viewModel.navigateToPath(folder.absolutePath)
                                }
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Folder, null, tint = palette.primaryText, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(folderName, style = MaterialTheme.typography.bodyMedium, color = palette.primaryText)
                        }
                    }
                }
                if (prefs.bookmarks.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = palette.divider)
                    Text("Bookmarks", style = MaterialTheme.typography.labelLarge, color = palette.secondaryText)
                    prefs.bookmarks.forEach { bPath ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showLocationsSheet = false
                                    viewModel.navigateToPath(bPath)
                                }
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.BookmarkBorder, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(File(bPath).name.ifEmpty { bPath }, style = MaterialTheme.typography.bodyMedium, color = palette.primaryText)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Rename Dialog
    if (renameTarget != null) {
        val target = renameTarget!!
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("New name") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameItem(target.path, renameText)
                    renameTarget = null
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            },
        )
    }

    // New Folder Dialog (directory-aware with optional destination picker)
    if (newFolderDialog) {
        val effectiveDest = newFolderDestPath.ifBlank { currentPath }
        AlertDialog(
            onDismissRequest = { newFolderDialog = false },
            title = { Text("Create Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        singleLine = true,
                        label = { Text("Folder name") },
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
                            TextButton(onClick = { showNewFolderDestPicker = true }) {
                                Text("Change", color = palette.accent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newFolderName.isNotBlank(),
                    onClick = {
                        viewModel.createFolder(effectiveDest, newFolderName)
                        newFolderName = ""
                        newFolderDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { newFolderDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showNewFolderDestPicker) {
        DeviceFolderPickerDialog(
            viewModel = viewModel,
            initialPath = newFolderDestPath.ifBlank { currentPath },
            title = "Choose Folder Location",
            onDismiss = { showNewFolderDestPicker = false },
            onFolderSelected = { chosen ->
                newFolderDestPath = chosen
                showNewFolderDestPicker = false
            },
        )
    }

    // New File Dialog (directory-aware with optional destination picker)
    if (newFileDialog) {
        val effectiveDest = newFileDestPath.ifBlank { currentPath }
        AlertDialog(
            onDismissRequest = { newFileDialog = false },
            title = { Text("Create File") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newFileName,
                        onValueChange = { newFileName = it },
                        singleLine = true,
                        label = { Text("File name (e.g. notes.txt)") },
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
                            TextButton(onClick = { showNewFileDestPicker = true }) {
                                Text("Change", color = palette.accent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newFileName.isNotBlank(),
                    onClick = {
                        viewModel.createFile(effectiveDest, newFileName)
                        newFileName = ""
                        newFileDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { newFileDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showNewFileDestPicker) {
        DeviceFolderPickerDialog(
            viewModel = viewModel,
            initialPath = newFileDestPath.ifBlank { currentPath },
            title = "Choose File Location",
            onDismiss = { showNewFileDestPicker = false },
            onFolderSelected = { chosen ->
                newFileDestPath = chosen
                showNewFileDestPicker = false
            },
        )
    }

    // Delete Confirmation Dialog with Safety Mode & Recycle Bin toggle
    if (deleteConfirmPaths != null) {
        val targets = deleteConfirmPaths!!
        val hasImportant = targets.any { File(it).name in setOf(".nomedia", ".config", "DCIM", "Android") }
        AlertDialog(
            onDismissRequest = { deleteConfirmPaths = null; deletePermanent = false },
            title = { Text(if (hasImportant) "Safety Warning" else "Delete ${targets.size} item(s)?") },
            text = {
                Column {
                    if (hasImportant) {
                        Text(
                            "One or more selected items appear to be system or configuration directories/files. Deleting them may affect app or media indexing.",
                            color = palette.accent,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text("Are you sure you want to remove ${targets.size} selected item(s)?")
                    if (prefs.useRecycleBin) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { deletePermanent = !deletePermanent },
                        ) {
                            Checkbox(checked = deletePermanent, onCheckedChange = { deletePermanent = it })
                            Text("Delete permanently (bypass Recycle Bin)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deletePaths(targets, permanent = deletePermanent || !prefs.useRecycleBin)
                    deleteConfirmPaths = null
                    deletePermanent = false
                }) { Text("Delete", color = palette.accent) }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmPaths = null; deletePermanent = false }) { Text("Cancel") }
            },
        )
    }

    if (hideWarningTarget != null) {
        val target = hideWarningTarget!!
        AlertDialog(
            onDismissRequest = { hideWarningTarget = null },
            title = { Text("Safety Mode Warning") },
            text = {
                Text("Modifying the hidden state of '${target.name}' may affect media visibility or application behavior. Hiding a file does not encrypt it.")
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.toggleHideItem(target.path)
                    hideWarningTarget = null
                }) { Text("Proceed") }
            },
            dismissButton = {
                TextButton(onClick = { hideWarningTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileListRow(
    item: FileNodeItem,
    density: ListDensity,
    showThumbnails: Boolean,
    showExtensions: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val rowBg by animateColorAsState(
        targetValue = if (isSelected) palette.cardBg else palette.primaryBg,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(150),
        label = "fileRowBg",
    )
    val verticalPadding = when (density) {
        ListDensity.COMPACT -> 8.dp
        ListDensity.STANDARD -> 13.dp
        ListDensity.COMFORTABLE -> 17.dp
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(pressedScale = 0.985f)
            .background(rowBg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 20.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Crossfade(
            targetState = isSelected,
            animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(140),
            label = "rowSelectionIcon",
        ) { selected ->
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "Selected",
                    tint = palette.accent,
                    modifier = Modifier.size(24.dp),
                )
            } else if (showThumbnails && !item.isDirectory && item.category == FileCategory.IMAGES) {
                val context = LocalContext.current
                val thumbReq = remember(item.path) {
                    ImageRequest.Builder(context)
                        .data(File(item.path))
                        .size(96)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = thumbReq,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
            } else {
                Icon(
                    imageVector = iconForFile(item.isDirectory, item.category, item.extension),
                    contentDescription = item.name,
                    tint = palette.primaryText,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayFileName(item, showExtensions),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val metaText = if (item.isDirectory) {
                "${item.childCount} items · ${FormatUtils.formatShortDate(item.lastModified)}"
            } else {
                "${FormatUtils.formatBytes(item.sizeBytes)} · ${FormatUtils.formatShortDate(item.lastModified)}"
            }
            Text(
                text = metaText,
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onMoreClick) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = "File options",
                tint = palette.secondaryText,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SelectionActionChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    Surface(
        color = palette.onDarkSurface.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .pressScale()
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, label, tint = palette.onDarkSurface, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = palette.onDarkSurface)
        }
    }
}

@Composable
private fun ContextSheetAction(
    label: String,
    icon: ImageVector,
    isDestructive: Boolean = false,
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
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isDestructive) palette.accent else palette.primaryText,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (isDestructive) palette.accent else palette.primaryText,
        )
    }
}

private fun openFileOrArchive(
    item: FileNodeItem,
    viewModel: FileNodeViewModel,
    onOpenFileViewer: (String) -> Unit,
    onOpenArchiveBrowser: (String) -> Unit,
) {
    if (item.path.startsWith("content://")) {
        viewModel.launchIntentSafely(viewModel.fileEngine.buildOpenWithIntent(item.path))
        return
    }
    viewModel.recordRecentFile(item.path)
    if (item.category == FileCategory.ARCHIVES) {
        onOpenArchiveBrowser(item.path)
    } else {
        onOpenFileViewer(item.path)
    }
}

private fun displayFileName(item: FileNodeItem, showExtensions: Boolean): String {
    if (item.isDirectory || showExtensions || item.extension.isEmpty()) return item.name
    return item.name.removeSuffix(".${item.extension}")
}

private fun buildBreadcrumbs(path: String): List<Pair<String, String>> {
    if (path.startsWith("content://")) {
        val decoded = android.net.Uri.decode(path).substringAfterLast(':').ifEmpty { "SAF Folder" }
        return listOf("SAF" to path, decoded to path)
    }
    val parts = path.split('/').filter { it.isNotEmpty() }
    if (parts.isEmpty()) return listOf("/" to "/")
    val crumbs = mutableListOf<Pair<String, String>>()
    val acc = StringBuilder()
    parts.forEach { seg ->
        acc.append('/').append(seg)
        crumbs.add(seg to acc.toString())
    }
    return crumbs.takeLast(4)
}
