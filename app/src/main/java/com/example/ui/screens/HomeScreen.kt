package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.model.OperationStatus
import com.example.ui.FileNodeViewModel
import com.example.ui.components.AnimatedDotMatrixClock
import com.example.ui.components.AnimatedPercentText
import com.example.ui.components.BentoNavigationCard
import com.example.ui.components.DotMatrixPattern
import com.example.ui.components.DottedStorageRing
import com.example.ui.components.FileNodeBrandSymbol
import com.example.ui.components.LiveSignalDot
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.StaggeredEntrance
import com.example.ui.components.pressScale
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.PureWhite
import com.example.ui.theme.fileNodeSharedBounds
import com.example.util.FormatUtils
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DashboardTileMeta(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
)

@Composable
fun HomeScreen(
    viewModel: FileNodeViewModel,
    onOpenFiles: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenHidden: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenAnalyzer: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenOperations: () -> Unit,
    onOpenRecycleBin: () -> Unit,
    onOpenNetworkShare: () -> Unit,
    onOpenFileViewer: (String) -> Unit,
    onNavigateToFolder: (String) -> Unit,
    onRequestCreateFolder: () -> Unit,
    onRequestCreateFile: () -> Unit,
    onRequestImportFile: () -> Unit,
    onRequestAllFilesPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val breakdown by viewModel.storageBreakdown.collectAsStateWithLifecycle()
    val operations by viewModel.operations.collectAsStateWithLifecycle()
    val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()
    val hasAllAccess by viewModel.hasAllFilesAccess.collectAsStateWithLifecycle()
    val homeEntranceCompleted by viewModel.homeEntranceCompleted.collectAsStateWithLifecycle()
    val playEntrance = remember { !homeEntranceCompleted }

    LaunchedEffect(Unit) {
        if (!homeEntranceCompleted) {
            delay(motion.duration(480).toLong())
            viewModel.markHomeEntranceCompleted()
        }
    }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                val millisIntoMinute = nowMillis % 60_000L
                val waitMs = (60_000L - millisIntoMinute).coerceIn(500L, 60_000L)
                delay(waitMs)
            }
        }
    }

    var overflowExpanded by remember { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }
    var showCustomizeDialog by remember { mutableStateOf(false) }

    val timeText = remember(nowMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMillis))
    }
    val dateText = remember(nowMillis) {
        SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(nowMillis))
    }

    val tileCatalog = remember {
        mapOf(
            "files" to DashboardTileMeta("files", "Files", "Browse & manage", Icons.Outlined.Folder),
            "archive" to DashboardTileMeta("archive", "Archive", "Compress & extract", Icons.Outlined.Archive),
            "hidden" to DashboardTileMeta("hidden", "Hidden", "Find hidden files", Icons.Outlined.VisibilityOff),
            "vault" to DashboardTileMeta("vault", "Vault", "Private & encrypted", Icons.Outlined.Shield),
            "analyzer" to DashboardTileMeta("analyzer", "Analyzer", "Storage insights", Icons.Outlined.Layers),
            "tools" to DashboardTileMeta("tools", "Tools", "More utilities", Icons.Outlined.GridView),
        )
    }

    val visibleTiles = remember(prefs.dashboardOrder, prefs.hiddenDashboardCards) {
        prefs.dashboardOrder
            .filter { it !in prefs.hiddenDashboardCards }
            .mapNotNull { tileCatalog[it] }
    }

    val activeOps = operations.filter { it.status == OperationStatus.RUNNING || it.status == OperationStatus.PAUSED }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.primaryBg)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            item {
                StaggeredEntrance(index = 0, playAnimation = playEntrance) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FileNodeBrandSymbol(
                            size = 24.dp,
                            dotColor = palette.primaryText,
                            highlightAccent = true,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "FileNode",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                ),
                                color = palette.primaryText,
                            )
                            Text(
                                text = "File Manager · Archive · Vault",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryText,
                            )
                        }
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier.testTag("home_search_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = "Search files",
                                tint = palette.primaryText,
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { overflowExpanded = true },
                                modifier = Modifier.testTag("home_overflow_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = "More options",
                                    tint = palette.primaryText,
                                )
                            }
                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Customize Dashboard") },
                                    onClick = {
                                        overflowExpanded = false
                                        showCustomizeDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Operation Queue") },
                                    onClick = {
                                        overflowExpanded = false
                                        onOpenOperations()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Recycle Bin") },
                                    onClick = {
                                        overflowExpanded = false
                                        onOpenRecycleBin()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Settings") },
                                    leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                                    onClick = {
                                        overflowExpanded = false
                                        onOpenSettings()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Optional Dot-Matrix Clock
            if (prefs.showClock) {
                item {
                    StaggeredEntrance(index = 1, playAnimation = playEntrance) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AnimatedDotMatrixClock(
                                timeText = timeText,
                                dateText = dateText,
                            )
                            DotMatrixPattern(
                                modifier = Modifier.size(width = 112.dp, height = 74.dp),
                                columns = 7,
                                rows = 5,
                                playInitialWave = playEntrance,
                                refreshSignal = breakdown.usedBytes,
                            )
                        }
                    }
                }
            }

            // Primary Storage Card
            item {
                val usedFraction = if (breakdown.totalBytes > 0) {
                    breakdown.usedBytes.toFloat() / breakdown.totalBytes.toFloat()
                } else 0f

                StaggeredEntrance(index = 2, playAnimation = playEntrance) {
                    Surface(
                        color = palette.darkSurface,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .fileNodeSharedBounds("home_storage_card", cornerRadius = 24.dp)
                            .pressScale()
                            .clip(RoundedCornerShape(24.dp))
                            .clickable {
                                if (motion.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onOpenAnalyzer()
                            }
                            .testTag("home_storage_card"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp, vertical = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = "Storage",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.onDarkSurfaceSecondary,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                AnimatedPercentText(
                                    percent = breakdown.usedPercent,
                                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 38.sp),
                                    color = palette.onDarkSurface,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${FormatUtils.formatBytes(breakdown.usedBytes)} / ${FormatUtils.formatBytes(breakdown.totalBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.onDarkSurfaceSecondary,
                                )
                            }
                            DottedStorageRing(
                                usedFraction = usedFraction,
                                size = 112.dp,
                                usedColor = palette.accent,
                                freeColor = palette.inactiveDot,
                                reducedMotion = prefs.reducedMotion,
                                revealOnAppear = playEntrance,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Storage,
                                    contentDescription = "Storage capacity",
                                    tint = palette.onDarkSurface,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Permission notice when All Files Access is not granted
            if (!hasAllAccess) {
                item {
                    Surface(
                        color = palette.secondaryBg,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Limited Storage Scope",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.primaryText,
                                )
                                Text(
                                    text = "Grant All Files Access to browse Internal Storage & hidden directories.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.secondaryText,
                                )
                            }
                            TextButton(
                                onClick = {
                                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRequestAllFilesPermission()
                                },
                                modifier = Modifier
                                    .pressScale()
                                    .testTag("grant_all_files_button"),
                            ) {
                                Text("Grant", color = palette.accent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Active background operation banner
            if (activeOps.isNotEmpty()) {
                item {
                    val op = activeOps.first()
                    Surface(
                        color = palette.cardBg,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressScale()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenOperations()
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LiveSignalDot(
                                active = op.status == OperationStatus.RUNNING,
                                color = palette.accent,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = op.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.primaryText,
                                )
                                Text(
                                    text = "${(op.progress * 100).toInt()}% · ${op.currentItem}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "View",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.accent,
                            )
                        }
                    }
                }
            }

            // 2-Column Bento Quick Access Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    visibleTiles.chunked(2).forEachIndexed { rowIdx, pair ->
                        StaggeredEntrance(index = 3 + rowIdx, playAnimation = playEntrance) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                pair.forEach { tile ->
                                    BentoNavigationCard(
                                        title = tile.title,
                                        subtitle = tile.subtitle,
                                        icon = tile.icon,
                                        onClick = {
                                            when (tile.id) {
                                                "files" -> onOpenFiles()
                                                "archive" -> onOpenArchive()
                                                "hidden" -> onOpenHidden()
                                                "vault" -> onOpenVault()
                                                "analyzer" -> onOpenAnalyzer()
                                                "tools" -> onOpenTools()
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        sharedKey = tile.id,
                                        testTag = "bento_card_${tile.id}",
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Optional Recent Files Module (excludes vault paths)
            if (prefs.showRecentModule && prefs.recentFiles.isNotEmpty()) {
                item {
                    val existingRecents = prefs.recentFiles.filter {
                        !it.contains(".filenode_vault") && File(it).exists()
                    }.take(4)
                    if (existingRecents.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeaderLabel("Recent Files")
                            Surface(
                                color = palette.cardBg,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column {
                                    existingRecents.forEachIndexed { idx, path ->
                                        val file = File(path)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .pressScale(pressedScale = 0.985f)
                                                .clickable {
                                                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (file.isDirectory) onNavigateToFolder(path)
                                                    else onOpenFileViewer(path)
                                                }
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Folder,
                                                contentDescription = null,
                                                tint = palette.primaryText,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = file.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = palette.primaryText,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = FormatUtils.formatBytes(file.length()),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.secondaryText,
                                            )
                                        }
                                        if (idx < existingRecents.lastIndex) {
                                            HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Optional Favourites / Bookmarks Module
            if (prefs.showFavouritesModule && (prefs.bookmarks.isNotEmpty() || prefs.favourites.isNotEmpty())) {
                item {
                    val favList = (prefs.bookmarks + prefs.favourites).distinct().filter { File(it).exists() }.take(4)
                    if (favList.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeaderLabel("Bookmarks & Favourites")
                            Surface(
                                color = palette.cardBg,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column {
                                    favList.forEachIndexed { idx, path ->
                                        val file = File(path)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .pressScale(pressedScale = 0.985f)
                                                .clickable {
                                                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (file.isDirectory) onNavigateToFolder(path)
                                                    else onOpenFileViewer(path)
                                                }
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Folder,
                                                contentDescription = null,
                                                tint = palette.primaryText,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = file.name.ifEmpty { path },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = palette.primaryText,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (idx < favList.lastIndex) {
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

        // Scrim overlay when Quick Actions FAB menu is expanded
        AnimatedVisibility(
            visible = fabExpanded,
            enter = fadeIn(motion.fastTween(160)),
            exit = fadeOut(motion.fastTween(140)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.24f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { fabExpanded = false }
            )
        }

        // Compact Expanded Quick Actions Menu + Rotating Red Circular FAB
        val fabRotation by animateFloatAsState(
            targetValue = if (fabExpanded) 45f else 0f,
            animationSpec = if (motion.effectivelyReduced) snap() else motion.precisionSpring(lowBounce = true),
            label = "fabRotation",
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.End,
        ) {
            AnimatedVisibility(
                visible = fabExpanded,
                enter = fadeIn(motion.fastTween(180)) +
                    expandVertically(motion.precisionSpring(), expandFrom = Alignment.Bottom) +
                    scaleIn(
                        animationSpec = motion.precisionSpring(),
                        initialScale = 0.92f,
                        transformOrigin = TransformOrigin(0.9f, 1f),
                    ),
                exit = fadeOut(motion.fastTween(130)) +
                    shrinkVertically(motion.fastTween(140), shrinkTowards = Alignment.Bottom) +
                    scaleOut(
                        animationSpec = motion.fastTween(130),
                        targetScale = 0.94f,
                        transformOrigin = TransformOrigin(0.9f, 1f),
                    ),
            ) {
                Surface(
                    color = palette.darkSurface,
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 6.dp,
                    modifier = Modifier.padding(bottom = 12.dp),
                ) {
                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        QuickFabAction("Create Folder", Icons.Outlined.CreateNewFolder) {
                            fabExpanded = false; onRequestCreateFolder()
                        }
                        QuickFabAction("Create File", Icons.Outlined.NoteAdd) {
                            fabExpanded = false; onRequestCreateFile()
                        }
                        QuickFabAction("Create Archive", Icons.Outlined.Archive) {
                            fabExpanded = false; onOpenArchive()
                        }
                        QuickFabAction("Import File", Icons.Outlined.FileUpload) {
                            fabExpanded = false; onRequestImportFile()
                        }
                        if (clipboard.paths.isNotEmpty()) {
                            QuickFabAction("Paste (${clipboard.paths.size})", Icons.Outlined.ContentPaste) {
                                fabExpanded = false
                                viewModel.pasteClipboard(viewModel.defaultAccessibleRoot())
                            }
                        }
                        QuickFabAction("Bookmark Root", Icons.Outlined.BookmarkAdd) {
                            fabExpanded = false
                            viewModel.toggleBookmark(viewModel.defaultAccessibleRoot())
                            viewModel.showMessage("Toggled root bookmark")
                        }
                        QuickFabAction("Network Share", Icons.Outlined.Wifi) {
                            fabExpanded = false; onOpenNetworkShare()
                        }
                    }
                }
            }

            StaggeredEntrance(index = 5, playAnimation = playEntrance) {
                FloatingActionButton(
                    onClick = {
                        if (motion.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        fabExpanded = !fabExpanded
                    },
                    shape = CircleShape,
                    containerColor = palette.accent,
                    contentColor = PureWhite,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .size(56.dp)
                        .pressScale(pressedScale = 0.92f)
                        .testTag("home_fab_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Quick Actions",
                        modifier = Modifier.graphicsLayer {
                            rotationZ = fabRotation
                        },
                    )
                }
            }
        }
    }

    if (showCustomizeDialog) {
        AlertDialog(
            onDismissRequest = { showCustomizeDialog = false },
            title = { Text("Customize Dashboard") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.updateBooleanPref("show_clock", !prefs.showClock) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = prefs.showClock, onCheckedChange = { viewModel.updateBooleanPref("show_clock", it) })
                        Text("Show Dot-Matrix Clock")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.updateBooleanPref("show_recent_module", !prefs.showRecentModule) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = prefs.showRecentModule, onCheckedChange = { viewModel.updateBooleanPref("show_recent_module", it) })
                        Text("Show Recent Files Module")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.updateBooleanPref("show_favourites_module", !prefs.showFavouritesModule) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = prefs.showFavouritesModule, onCheckedChange = { viewModel.updateBooleanPref("show_favourites_module", it) })
                        Text("Show Bookmarks Module")
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("Visible Bento Cards", style = MaterialTheme.typography.labelLarge)
                    prefs.dashboardOrder.forEach { id ->
                        val meta = tileCatalog[id] ?: return@forEach
                        val isVisible = id !in prefs.hiddenDashboardCards
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val next = prefs.hiddenDashboardCards.toMutableSet()
                                    if (isVisible) next.add(id) else next.remove(id)
                                    viewModel.setHiddenDashboardCards(next)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = isVisible,
                                onCheckedChange = { checked ->
                                    val next = prefs.hiddenDashboardCards.toMutableSet()
                                    if (checked) next.remove(id) else next.add(id)
                                    viewModel.setHiddenDashboardCards(next)
                                },
                            )
                            Text(meta.title, modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = {
                                    val idx = prefs.dashboardOrder.indexOf(id)
                                    if (idx > 0) {
                                        val mutable = prefs.dashboardOrder.toMutableList()
                                        mutable[idx] = mutable[idx - 1].also { mutable[idx - 1] = mutable[idx] }
                                        viewModel.setDashboardOrder(mutable)
                                    }
                                }
                            ) {
                                Text("Up")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCustomizeDialog = false }) {
                    Text("Done")
                }
            },
        )
    }
}

@Composable
private fun QuickFabAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .width(200.dp)
            .pressScale()
            .clickable {
                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.onDarkSurface,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = palette.onDarkSurface,
        )
    }
}
