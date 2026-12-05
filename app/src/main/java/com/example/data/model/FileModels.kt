package com.example.data.model

import android.graphics.drawable.Drawable

enum class FileCategory(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCUMENTS("Documents"),
    ARCHIVES("Archives"),
    APK("APK"),
    HIDDEN("Hidden"),
}

enum class HiddenCategory(val label: String) {
    ALL("All"),
    FOLDERS("Folders"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    DOCUMENTS("Docs"),
    CACHE_TEMP("Cache/Temp"),
    APP_RELATED("App Data"),
    UNKNOWN("Unknown"),
}

enum class ViewMode(val label: String) {
    STANDARD_LIST("Standard List"),
    COMPACT_LIST("Compact List"),
    DETAILED_LIST("Detailed List"),
    GRID("Grid"),
    LARGE_GRID("Large Thumbnails"),
    DUAL_PANEL("Dual Panel"),
}

enum class SortField(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    DATE("Date"),
    TYPE("Type"),
}

enum class ListDensity(val label: String) {
    COMPACT("Compact"),
    STANDARD("Standard"),
    COMFORTABLE("Comfortable"),
}

data class FileNodeItem(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val isHidden: Boolean,
    val extension: String,
    val mimeType: String,
    val childCount: Int = 0,
    val category: FileCategory = FileCategory.ALL,
    val isReadable: Boolean = true,
    val isWritable: Boolean = true,
    val parentPath: String = "",
    val hiddenExplanation: String? = null,
    val isSystemImportant: Boolean = false,
)

data class StorageVolumeInfo(
    val id: String,
    val name: String,
    val path: String,
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long,
    val isRemovable: Boolean,
    val isAccessible: Boolean,
) {
    val usedPercent: Int
        get() = if (totalBytes > 0) ((usedBytes.toDouble() / totalBytes) * 100.0).toInt().coerceIn(0, 100) else 0
}

data class StorageBreakdown(
    val totalBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val freeBytes: Long = 0L,
    val appsBytes: Long = 0L,
    val videosBytes: Long = 0L,
    val imagesBytes: Long = 0L,
    val audioBytes: Long = 0L,
    val docsBytes: Long = 0L,
    val archivesBytes: Long = 0L,
    val downloadsBytes: Long = 0L,
    val systemBytes: Long = 0L,
    val othersBytes: Long = 0L,
    val hasFullStorageAccess: Boolean = false,
) {
    val usedPercent: Int
        get() = if (totalBytes > 0) ((usedBytes.toDouble() / totalBytes) * 100.0).toInt().coerceIn(0, 100) else 0
}

data class DuplicateGroup(
    val hash: String,
    val sizePerFile: Long,
    val files: List<FileNodeItem>,
) {
    val reclaimableBytes: Long
        get() = if (files.size > 1) sizePerFile * (files.size - 1) else 0L
}

data class FolderSizeNode(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val percentageOfParent: Float,
)

data class CleanupCandidate(
    val item: FileNodeItem,
    val reason: String,
    val riskLevel: RiskLevel,
    val selected: Boolean = true,
)

enum class RiskLevel(val label: String) {
    LOW("Low Risk"),
    MEDIUM("Review Recommended"),
    HIGH("Caution"),
}

enum class ScanMode(val label: String, val subtitle: String) {
    QUICK("Quick", "Instant storage & media overview"),
    STANDARD("Standard", "Full accessible folder & file breakdown"),
    DEEP("Deep", "Includes SHA-256 duplicate verification"),
}

enum class ScanIntensity(val label: String, val concurrency: Int, val yieldEveryDirs: Int) {
    BATTERY_SAVER("Battery Saver", 2, 12),
    BALANCED("Balanced", 4, 24),
    HIGH_PERFORMANCE("High Performance", 6, 48),
}

enum class ScanLifecycleState(val label: String) {
    IDLE("Idle"),
    SCANNING("Scanning"),
    PAUSED("Paused"),
    CANCELLING("Cancelling scan..."),
    CANCELLED("Cancelled"),
    COMPLETED("Completed"),
    PARTIALLY_COMPLETED("Partially Completed"),
    FAILED("Failed"),
}

enum class ScanPhase(val label: String) {
    STORAGE_DISCOVERY("Phase 1 · Storage Discovery"),
    FILE_DISCOVERY("Phase 2 · File Discovery"),
    CATEGORIZATION("Phase 3 · Categorization & Analysis"),
    DEEP_ANALYSIS("Optional · Deep Duplicate Verification"),
    COMPLETE("Complete"),
}

data class StorageScanProgress(
    val mode: ScanMode = ScanMode.QUICK,
    val state: ScanLifecycleState = ScanLifecycleState.IDLE,
    val phase: ScanPhase = ScanPhase.STORAGE_DISCOVERY,
    val currentFolder: String = "",
    val filesDiscovered: Int = 0,
    val foldersScanned: Int = 0,
    val inaccessibleFolders: Int = 0,
    val bytesAnalyzed: Long = 0L,
    val elapsedMs: Long = 0L,
    val progressFraction: Float? = null, // null when indeterminate
    val estimatedRemainingMs: Long? = null,
    val supportsPause: Boolean = true,
    val isMinimized: Boolean = false,
    val errorMessage: String? = null,
)

data class AnalyzerFindings(
    val largeFiles: List<FileNodeItem> = emptyList(),
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val emptyFolders: List<FileNodeItem> = emptyList(),
    val oldFiles: List<FileNodeItem> = emptyList(),
    val unusedArchives: List<FileNodeItem> = emptyList(),
    val largeDownloads: List<FileNodeItem> = emptyList(),
    val tempFiles: List<FileNodeItem> = emptyList(),
    val cleanableCacheFiles: List<FileNodeItem> = emptyList(),
    val thumbnails: List<FileNodeItem> = emptyList(),
    val folderSizes: List<FolderSizeNode> = emptyList(),
    val lastScannedAt: Long = 0L,
    val isScanning: Boolean = false,
    val isPartial: Boolean = false,
    val scanMode: ScanMode = ScanMode.QUICK,
    val scannedDirectories: Int = 0,
    val inaccessibleDirectories: Int = 0,
)

enum class ArchiveFormat(
    val extension: String,
    val displayName: String,
    val supportsCreation: Boolean,
    val supportsExtraction: Boolean,
    val supportsPassword: Boolean,
    val supportsSplit: Boolean,
) {
    ZIP("zip", "ZIP", true, true, true, true),
    SEVEN_Z("7z", "7Z", true, true, false, false),
    TAR("tar", "TAR", true, true, false, false),
    TAR_GZ("tar.gz", "GZIP (tar.gz)", true, true, false, false),
    TAR_BZ2("tar.bz2", "BZIP2 (tar.bz2)", true, true, false, false),
    TAR_XZ("tar.xz", "XZ (tar.xz)", true, true, false, false),
    RAR("rar", "RAR (Header Inspect)", false, false, false, false),
}

enum class CompressionLevel(val label: String, val zip4jCode: Int) {
    STORE("Store (No compression)", 0),
    FAST("Fast", 3),
    NORMAL("Normal", 5),
    MAXIMUM("Maximum", 7),
    ULTRA("Ultra", 9),
}

data class ArchiveEntryItem(
    val name: String,
    val isDirectory: Boolean,
    val uncompressedSize: Long,
    val compressedSize: Long,
    val lastModified: Long,
    val isEncrypted: Boolean,
)

enum class OperationType(val label: String) {
    COPY("Copy"),
    MOVE("Move"),
    DELETE("Delete"),
    ARCHIVE_CREATE("Compress"),
    ARCHIVE_EXTRACT("Extract"),
    VAULT_IMPORT("Encrypt to Vault"),
    VAULT_EXPORT("Decrypt from Vault"),
    STORAGE_SCAN("Storage Scan"),
    CLEANUP("Smart Cleanup"),
    TRANSFER("Network Share"),
}

enum class OperationStatus {
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
}

data class OperationTask(
    val id: String,
    val title: String,
    val type: OperationType,
    val status: OperationStatus = OperationStatus.RUNNING,
    val progress: Float = 0f,
    val processedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val currentItem: String = "",
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val errorMessage: String? = null,
    val startedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val canPause: Boolean = false,
    val canCancel: Boolean = true,
)

data class VaultItem(
    val id: String,
    val originalName: String,
    val originalPath: String,
    val encryptedFileName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val category: FileCategory,
    val importedAt: Long,
    val folderName: String = "Root",
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val apkPath: String,
    val apkSizeBytes: Long,
    val installedAt: Long,
    val updatedAt: Long,
    val permissions: List<String>,
    val icon: Drawable? = null,
    val isSystemApp: Boolean = false,
)

data class RecycleBinEntry(
    val id: String,
    val originalPath: String,
    val originalName: String,
    val trashPath: String,
    val sizeBytes: Long,
    val deletedAt: Long,
    val isDirectory: Boolean,
)

data class SmartRule(
    val id: String,
    val name: String,
    val extensionFilter: String,
    val categoryFilter: FileCategory?,
    val minSizeKb: Long,
    val sourcePath: String,
    val destinationPath: String,
    val enabled: Boolean = true,
)

data class SavedWorkspace(
    val id: String,
    val name: String,
    val tabPaths: List<String>,
    val dualPanelEnabled: Boolean,
    val savedAt: Long,
)

data class FileCompareResult(
    val leftName: String,
    val rightName: String,
    val leftSize: Long,
    val rightSize: Long,
    val leftModified: Long,
    val rightModified: Long,
    val leftSha256: String,
    val rightSha256: String,
    val identicalContent: Boolean,
    val diffLines: List<String>,
)
