package com.example.widgets

import androidx.compose.ui.graphics.Color
import java.io.File

enum class FileNodeWidgetType(
    val id: String,
    val title: String,
    val description: String,
    val defaultSizeLabel: String,
    val supportedSizesLabel: String,
) {
    STORAGE_RING(
        id = "storage_ring",
        title = "Storage Ring",
        description = "Real-time storage usage with Nothing dot-matrix circular gauge",
        defaultSizeLabel = "2×2",
        supportedSizesLabel = "1×1 · 2×2 · 4×2",
    ),
    QUICK_LAUNCH(
        id = "quick_launch",
        title = "Quick Launch",
        description = "Direct Bento shortcuts to FileNode sections & utilities",
        defaultSizeLabel = "4×2",
        supportedSizesLabel = "2×2 · 4×1 · 4×2 · 4×4",
    ),
    QUICK_ACTIONS(
        id = "quick_actions",
        title = "Quick Actions",
        description = "Create folders, files, archives, or search from your home screen",
        defaultSizeLabel = "4×2",
        supportedSizesLabel = "2×2 · 4×1 · 4×2 · 4×4",
    ),
    RECENT_FILES(
        id = "recent_files",
        title = "Recent Files",
        description = "Quick access to recently opened, modified, or downloaded files",
        defaultSizeLabel = "2×3",
        supportedSizesLabel = "2×2 · 2×3 · 4×2 · 4×3 · 4×4",
    ),
    PINNED_FOLDERS(
        id = "pinned_folders",
        title = "Pinned Folders",
        description = "Immediate access to bookmarked and favourite directories",
        defaultSizeLabel = "2×3",
        supportedSizesLabel = "2×2 · 2×3 · 4×2 · 4×4",
    ),
    SMART_CLEANUP(
        id = "smart_cleanup",
        title = "Smart Cleanup",
        description = "Potential storage savings breakdown & safe cleanup review",
        defaultSizeLabel = "4×3",
        supportedSizesLabel = "2×2 · 4×2 · 4×3 · 4×4",
    ),
    OPERATION_MONITOR(
        id = "operation_monitor",
        title = "Operation Monitor",
        description = "Monitor active file transfers, archives & scans with controls",
        defaultSizeLabel = "4×2",
        supportedSizesLabel = "2×2 · 4×2 · 4×3 · 4×4",
    ),
}

enum class WidgetThemeChoice(val label: String) {
    FOLLOW_SYSTEM("System"),
    FOLLOW_APP("FileNode"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED"),
    TRANSPARENT("Glass"),
}

enum class WidgetDensity(val label: String) {
    COMPACT("Compact"),
    COMFORTABLE("Comfortable"),
}

enum class RecentSourceMode(val label: String) {
    OPENED("Opened"),
    MODIFIED("Modified"),
    CREATED("Created"),
    DOWNLOADS("Downloads"),
    FOLDERS("Folders"),
    ARCHIVES("Archives"),
}

enum class WidgetSizeTier {
    COMPACT,
    DEFAULT,
    EXPANDED,
}

data class PinnedFolderEntry(
    val label: String,
    val path: String,
)

data class WidgetInstanceConfig(
    val appWidgetId: Int,
    val type: FileNodeWidgetType,
    val theme: WidgetThemeChoice = WidgetThemeChoice.FOLLOW_APP,
    val accentHex: Long = 0xFFFF292FL,
    val backgroundOpacity: Float = 1.0f,
    val cornerRadiusDp: Int = 22,
    val iconScale: Float = 1.0f,
    val textScale: Float = 1.0f,
    val density: WidgetDensity = WidgetDensity.COMFORTABLE,
    val showTitle: Boolean = true,
    val showBranding: Boolean = true,
    val showSecondaryInfo: Boolean = true,
    val useDotMatrixTypography: Boolean = true,
    // Storage Ring
    val storageRootPath: String = "",
    val doubleRingStyle: Boolean = true,
    // Quick Launch
    val launchShortcuts: List<String> = listOf("files", "archive", "hidden", "vault"),
    // Quick Actions
    val quickActions: List<String> = listOf("create_folder", "create_file", "compress", "search"),
    // Recent Files
    val recentSourceMode: RecentSourceMode = RecentSourceMode.OPENED,
    val recentCategoryFilter: String = "ALL",
    val recentMaxItems: Int = 4,
    val recentShowThumbnails: Boolean = false,
    val recentFilenamePrivacy: Boolean = false,
    val recentSortBySize: Boolean = false,
    // Pinned Folders
    val syncWithBookmarks: Boolean = true,
    val pinnedFolders: List<PinnedFolderEntry> = emptyList(),
    val pinnedShowItemCount: Boolean = true,
    // Smart Cleanup
    val cleanupShowCategories: Boolean = true,
    // Operation Monitor
    val monitorShowPrivateIndicator: Boolean = false,
)

data class WidgetPrivacyConfig(
    val hideFilenames: Boolean = false,
    val hideThumbnails: Boolean = true,
    val hideFileSizes: Boolean = false,
    val excludeHiddenFiles: Boolean = true,
    val excludedDirectories: Set<String> = emptySet(),
    val requireAuthOnOpen: Boolean = false,
    val disableSensitivePreviews: Boolean = false,
)

data class WidgetFileEntry(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val isDirectory: Boolean,
    val category: String,
    val extension: String,
)

data class WidgetOperationEntry(
    val id: String,
    val title: String,
    val typeLabel: String,
    val status: String, // RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED
    val progress: Float,
    val processedBytes: Long,
    val totalBytes: Long,
    val currentItem: String,
    val canPause: Boolean,
    val canCancel: Boolean,
    val isVaultSensitive: Boolean = false,
)

data class WidgetSharedSnapshot(
    val hasStoragePermission: Boolean = false,
    val totalBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val freeBytes: Long = 0L,
    val usedPercent: Int = 0,
    val storageLabel: String = "Internal Storage",
    val storageUpdatedAt: Long = 0L,
    val cleanupSavingsBytes: Long = 0L,
    val cleanupLastScanAt: Long = 0L,
    val cleanupCategories: List<Pair<String, Long>> = emptyList(),
    val recentItems: List<WidgetFileEntry> = emptyList(),
    val bookmarkedFolders: List<PinnedFolderEntry> = emptyList(),
    val operations: List<WidgetOperationEntry> = emptyList(),
    val refreshIntervalMinutes: Int = 30,
)

data class ResolvedWidgetPalette(
    val bgColorInt: Int,
    val surfaceColorInt: Int,
    val primaryTextInt: Int,
    val secondaryTextInt: Int,
    val accentInt: Int,
    val inactiveDotInt: Int,
    val dividerInt: Int,
    val isDark: Boolean,
) {
    val bgColor: Color get() = Color(bgColorInt)
    val surfaceColor: Color get() = Color(surfaceColorInt)
    val primaryText: Color get() = Color(primaryTextInt)
    val secondaryText: Color get() = Color(secondaryTextInt)
    val accent: Color get() = Color(accentInt)
}

data class WidgetShortcutMeta(
    val id: String,
    val label: String,
    val shortLabel: String,
)

object WidgetCatalog {
    val launchShortcuts: List<WidgetShortcutMeta> = listOf(
        WidgetShortcutMeta("home", "Home Dashboard", "Home"),
        WidgetShortcutMeta("files", "Files", "Files"),
        WidgetShortcutMeta("archive", "Archive Manager", "Archive"),
        WidgetShortcutMeta("hidden", "Hidden Explorer", "Hidden"),
        WidgetShortcutMeta("vault", "Private Vault", "Vault"),
        WidgetShortcutMeta("analyzer", "Storage Analyzer", "Analyzer"),
        WidgetShortcutMeta("tools", "Tools", "Tools"),
        WidgetShortcutMeta("search", "Global Search", "Search"),
        WidgetShortcutMeta("cleanup", "Smart Cleanup", "Cleanup"),
        WidgetShortcutMeta("duplicates", "Duplicate Finder", "Duplicates"),
        WidgetShortcutMeta("large_files", "Large Files", "Large"),
        WidgetShortcutMeta("app_manager", "App Manager", "Apps"),
        WidgetShortcutMeta("network_share", "Network Share", "Share"),
        WidgetShortcutMeta("recycle_bin", "Recycle Bin", "Bin"),
        WidgetShortcutMeta("operations", "Operation Queue", "Queue"),
    )

    val quickActionChoices: List<WidgetShortcutMeta> = listOf(
        WidgetShortcutMeta("create_folder", "Create Folder", "New Folder"),
        WidgetShortcutMeta("create_file", "Create File", "New File"),
        WidgetShortcutMeta("compress", "Compress", "Compress"),
        WidgetShortcutMeta("search", "Search", "Search"),
        WidgetShortcutMeta("extract", "Extract Archive", "Extract"),
        WidgetShortcutMeta("import_files", "Import Files", "Import"),
        WidgetShortcutMeta("batch_rename", "Batch Rename", "Rename"),
        WidgetShortcutMeta("checksum", "Generate Checksum", "Checksum"),
        WidgetShortcutMeta("inspector", "Inspect File", "Inspect"),
        WidgetShortcutMeta("file_compare", "Compare Files", "Compare"),
        WidgetShortcutMeta("split_merge", "Split / Merge", "Split"),
        WidgetShortcutMeta("scan_storage", "Scan Storage", "Scan"),
        WidgetShortcutMeta("duplicates", "Find Duplicates", "Duplicates"),
        WidgetShortcutMeta("large_files", "Find Large Files", "Large"),
        WidgetShortcutMeta("send_files", "Send Files", "Send"),
        WidgetShortcutMeta("receive_files", "Receive Files", "Receive"),
        WidgetShortcutMeta("open_downloads", "Open Downloads", "Downloads"),
    )

    fun isVaultRestricted(path: String): Boolean {
        val lower = path.lowercase()
        return lower.contains(".filenode_vault") || lower.contains("vault_preview")
    }

    fun maskFilename(name: String): String {
        val dot = name.lastIndexOf('.')
        val ext = if (dot > 0) name.substring(dot) else ""
        val stem = if (dot > 0) name.substring(0, dot) else name
        val prefix = stem.take(2)
        return if (stem.length <= 2) "••$ext" else "$prefix••••$ext"
    }

    fun safeChildCount(path: String): Int {
        if (isVaultRestricted(path)) return 0
        return runCatching { File(path).listFiles()?.size ?: 0 }.getOrDefault(0)
    }
}

/**
 * Isolated sample data used strictly in Preview Mode (launcher widget picker & gallery).
 * Never mixed with real user data, storage scans, or the live Operation Queue.
 */
object WidgetPreviewData {
    private const val GB = 1_000_000_000L
    private const val MB = 1_000_000L

    val storageSnapshot = WidgetSharedSnapshot(
        hasStoragePermission = true,
        totalBytes = (225.9 * GB).toLong(),
        usedBytes = (116.8 * GB).toLong(),
        freeBytes = (109.1 * GB).toLong(),
        usedPercent = 52,
        storageLabel = "Internal Storage",
        storageUpdatedAt = 0L,
        cleanupSavingsBytes = (3.84 * GB).toLong(),
        cleanupLastScanAt = 1L,
        cleanupCategories = listOf(
            "Duplicates" to (2.12 * GB).toLong(),
            "Temp Files" to (1.72 * GB).toLong(),
        ),
        recentItems = listOf(
            WidgetFileEntry("/sample/Project.pdf", "Project.pdf", (4.2 * MB).toLong(), 0L, false, "DOCUMENTS", "pdf"),
            WidgetFileEntry("/sample/Backup.zip", "Backup.zip", 128L * MB, 0L, false, "ARCHIVES", "zip"),
            WidgetFileEntry("/sample/Photo.jpg", "Photo.jpg", (2.8 * MB).toLong(), 0L, false, "IMAGES", "jpg"),
            WidgetFileEntry("/sample/Video.mp4", "Video.mp4", 64L * MB, 0L, false, "VIDEOS", "mp4"),
        ),
        bookmarkedFolders = listOf(
            PinnedFolderEntry("Downloads", "/sample/Downloads"),
            PinnedFolderEntry("Documents", "/sample/Documents"),
            PinnedFolderEntry("Pictures", "/sample/Pictures"),
            PinnedFolderEntry("Projects", "/sample/Projects"),
        ),
        operations = listOf(
            WidgetOperationEntry(
                id = "preview_op",
                title = "Compressing files",
                typeLabel = "Compress",
                status = "RUNNING",
                progress = 0.72f,
                processedBytes = (1.8 * GB).toLong(),
                totalBytes = (2.5 * GB).toLong(),
                currentItem = "Backup.zip · 24 MB/s · 30s left",
                canPause = true,
                canCancel = true,
                isVaultSensitive = false,
            )
        ),
    )

    val pinnedItemCounts: Map<String, Int> = mapOf(
        "/sample/Downloads" to 87,
        "/sample/Documents" to 48,
        "/sample/Pictures" to 142,
        "/sample/Projects" to 24,
    )
}
