package com.example.widgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.DottedStorageRing
import com.example.ui.components.FileNodeBrandSymbol
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.FormatUtils

@Composable
fun WidgetLivePreviewCard(
    config: WidgetInstanceConfig,
    snapshot: WidgetSharedSnapshot,
    privacy: WidgetPrivacyConfig,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember(context) { WidgetPrefsStore(context) }
    val palette = store.resolvePalette(config)
    val corner = config.cornerRadiusDp.dp

    Surface(
        color = palette.bgColor,
        shape = RoundedCornerShape(corner),
        border = BorderStroke(0.8.dp, Color(palette.dividerInt)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (config.showTitle || config.showBranding) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (config.showBranding) {
                        FileNodeBrandSymbol(
                            size = 14.dp,
                            dotColor = palette.primaryText,
                            highlightAccent = true,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    if (config.showTitle) {
                        Text(
                            text = when (config.type) {
                                FileNodeWidgetType.STORAGE_RING -> "STORAGE"
                                FileNodeWidgetType.QUICK_LAUNCH -> "QUICK LAUNCH"
                                FileNodeWidgetType.QUICK_ACTIONS -> "QUICK ACTIONS"
                                FileNodeWidgetType.RECENT_FILES -> "RECENT FILES"
                                FileNodeWidgetType.PINNED_FOLDERS -> "PINNED FOLDERS"
                                FileNodeWidgetType.SMART_CLEANUP -> "SMART CLEANUP"
                                FileNodeWidgetType.OPERATION_MONITOR -> "FILENODE ACTIVITY"
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = (11f * config.textScale).sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.secondaryText,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        tint = palette.secondaryText,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            when (config.type) {
                FileNodeWidgetType.STORAGE_RING -> PreviewStorageRing(config, snapshot, palette)
                FileNodeWidgetType.QUICK_LAUNCH -> PreviewShortcutGrid(config, palette, isQuickActions = false)
                FileNodeWidgetType.QUICK_ACTIONS -> PreviewShortcutGrid(config, palette, isQuickActions = true)
                FileNodeWidgetType.RECENT_FILES -> PreviewRecentFiles(config, snapshot, privacy, palette)
                FileNodeWidgetType.PINNED_FOLDERS -> PreviewPinnedFolders(config, snapshot, privacy, palette)
                FileNodeWidgetType.SMART_CLEANUP -> PreviewSmartCleanup(config, snapshot, palette)
                FileNodeWidgetType.OPERATION_MONITOR -> PreviewOperationMonitor(config, snapshot, palette)
            }
        }
    }
}

@Composable
private fun PreviewStorageRing(
    config: WidgetInstanceConfig,
    snapshot: WidgetSharedSnapshot,
    palette: ResolvedWidgetPalette,
) {
    val pct = snapshot.usedPercent.coerceIn(0, 100)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DottedStorageRing(
            usedFraction = pct / 100f,
            size = 92.dp,
            usedColor = palette.accent,
            freeColor = Color(palette.inactiveDotInt),
            reducedMotion = true,
            revealOnAppear = false,
        ) {
            Text(
                text = "$pct%",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = palette.primaryText,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${FormatUtils.formatBytes(snapshot.freeBytes)} free · ${snapshot.storageLabel}",
            fontSize = (12f * config.textScale).sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.primaryText,
        )
        if (config.showSecondaryInfo) {
            Text(
                text = "${FormatUtils.formatBytes(snapshot.usedBytes)} / ${FormatUtils.formatBytes(snapshot.totalBytes)}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = (10f * config.textScale).sp,
                color = palette.secondaryText,
            )
        }
    }
}

@Composable
private fun PreviewShortcutGrid(
    config: WidgetInstanceConfig,
    palette: ResolvedWidgetPalette,
    isQuickActions: Boolean,
) {
    val ids = if (isQuickActions) config.quickActions else config.launchShortcuts
    val catalog = if (isQuickActions) WidgetCatalog.quickActionChoices else WidgetCatalog.launchShortcuts
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in 0..1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                for (col in 0..1) {
                    val idx = row * 2 + col
                    val id = ids.getOrNull(idx) ?: catalog[idx % catalog.size].id
                    val meta = catalog.firstOrNull { it.id == id } ?: WidgetShortcutMeta(id, id, id)
                    val isAccent = (idx == 0 && isQuickActions) || id == "vault"
                    Surface(
                        color = palette.surfaceColor,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = previewIconFor(id),
                                contentDescription = meta.shortLabel,
                                tint = if (isAccent) palette.accent else palette.primaryText,
                                modifier = Modifier.size((20f * config.iconScale).dp),
                            )
                            if (config.showSecondaryInfo) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = meta.shortLabel,
                                    fontSize = (11f * config.textScale).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewRecentFiles(
    config: WidgetInstanceConfig,
    snapshot: WidgetSharedSnapshot,
    privacy: WidgetPrivacyConfig,
    palette: ResolvedWidgetPalette,
) {
    val items = snapshot.recentItems.take(config.recentMaxItems.coerceAtMost(3))
    if (items.isEmpty()) {
        Text(
            text = "Recent files will appear here as you open or modify files",
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondaryText,
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEach { item ->
                val mask = privacy.hideFilenames || config.recentFilenamePrivacy
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        imageVector = if (item.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Description,
                        contentDescription = null,
                        tint = palette.primaryText,
                        modifier = Modifier.size((18f * config.iconScale).dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (mask) WidgetCatalog.maskFilename(item.name) else item.name,
                        fontSize = (12f * config.textScale).sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (config.showSecondaryInfo && !privacy.hideFileSizes) {
                        Text(
                            text = FormatUtils.formatBytes(item.sizeBytes),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = (10f * config.textScale).sp,
                            color = palette.secondaryText,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewPinnedFolders(
    config: WidgetInstanceConfig,
    snapshot: WidgetSharedSnapshot,
    privacy: WidgetPrivacyConfig,
    palette: ResolvedWidgetPalette,
) {
    val folders = (if (config.syncWithBookmarks && snapshot.bookmarkedFolders.isNotEmpty()) {
        snapshot.bookmarkedFolders
    } else {
        config.pinnedFolders
    }).ifEmpty {
        listOf(
            PinnedFolderEntry("Download", "/storage/emulated/0/Download"),
            PinnedFolderEntry("Documents", "/storage/emulated/0/Documents"),
            PinnedFolderEntry("Pictures", "/storage/emulated/0/Pictures"),
        )
    }.take(3)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        folders.forEach { folder ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = palette.primaryText,
                    modifier = Modifier.size((18f * config.iconScale).dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (privacy.hideFilenames) WidgetCatalog.maskFilename(folder.label) else folder.label,
                    fontSize = (12f * config.textScale).sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.primaryText,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (config.pinnedShowItemCount && config.showSecondaryInfo) {
                    Text(
                        text = "${WidgetCatalog.safeChildCount(folder.path)} items",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = (10f * config.textScale).sp,
                        color = palette.secondaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewSmartCleanup(
    config: WidgetInstanceConfig,
    snapshot: WidgetSharedSnapshot,
    palette: ResolvedWidgetPalette,
) {
    val hasScan = snapshot.cleanupLastScanAt > 0L
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = if (hasScan) FormatUtils.formatBytes(snapshot.cleanupSavingsBytes) else "No scan yet",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = if (hasScan && snapshot.cleanupSavingsBytes > 0L) palette.accent else palette.primaryText,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(18) { idx ->
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            when {
                                !hasScan -> Color(palette.inactiveDotInt)
                                idx < 7 -> palette.accent
                                idx < 13 -> palette.primaryText
                                else -> Color(palette.inactiveDotInt)
                            }
                        )
                )
            }
        }
        if (config.cleanupShowCategories && config.showSecondaryInfo) {
            Text(
                text = if (hasScan && snapshot.cleanupCategories.isNotEmpty()) {
                    snapshot.cleanupCategories.take(3).joinToString(" · ") { "${it.first} ${FormatUtils.formatBytes(it.second)}" }
                } else {
                    "Run Storage Analyzer to detect duplicates & temp files"
                },
                fontSize = 11.sp,
                color = palette.secondaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PreviewOperationMonitor(
    config: WidgetInstanceConfig,
    snapshot: WidgetSharedSnapshot,
    palette: ResolvedWidgetPalette,
) {
    val op = snapshot.operations.firstOrNull { !it.isVaultSensitive || config.monitorShowPrivateIndicator }
    val pct = if (op != null) (op.progress * 100f).toInt().coerceIn(0, 100) else 0
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        DottedStorageRing(
            usedFraction = pct / 100f,
            size = 56.dp,
            usedColor = palette.accent,
            freeColor = Color(palette.inactiveDotInt),
            reducedMotion = true,
            revealOnAppear = false,
        ) {
            Text(
                text = "$pct%",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = palette.primaryText,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (op == null) "No active operations" else if (op.isVaultSensitive) "Private Background Task" else op.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = op?.currentItem?.ifBlank { op.status } ?: "Tap Queue to view history",
                fontSize = 11.sp,
                color = palette.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun previewIconFor(id: String): ImageVector = when (id) {
    "files", "open_downloads" -> Icons.Outlined.Folder
    "archive", "compress", "extract" -> Icons.Outlined.Archive
    "hidden" -> Icons.Outlined.VisibilityOff
    "vault" -> Icons.Outlined.Shield
    "search" -> Icons.Outlined.Search
    "analyzer", "scan_storage" -> Icons.Outlined.PieChart
    "cleanup", "duplicates", "large_files" -> Icons.Outlined.CleaningServices
    "create_folder" -> Icons.Outlined.CreateNewFolder
    "create_file" -> Icons.Outlined.NoteAdd
    else -> Icons.Outlined.Construction
}
