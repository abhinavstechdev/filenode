package com.example.ui.components

import com.example.data.model.FileCategory
import com.example.data.model.FileNodeItem
import java.io.File
import java.util.Locale

const val ENTIRE_ACCESSIBLE_STORAGE = "__ALL_ACCESSIBLE_STORAGE__"

enum class PickerSelectionMode {
    SINGLE_FILE,
    MULTI_FILE,
    SINGLE_FOLDER,
    MULTI_FOLDER,
    DESTINATION_FOLDER,
    MIXED_FILES_AND_FOLDERS,
    FOLDER_OR_ALL_STORAGE,
}

data class PickerFilterSpec(
    val allowedExtensions: Set<String> = emptySet(),
    val allowedCategories: Set<FileCategory> = emptySet(),
    val allowFiles: Boolean = true,
    val allowFolders: Boolean = true,
    val showIncompatibleDisabled: Boolean = true,
    val filterSummary: String? = null,
    val incompatibleReason: String = "Incompatible file type",
    val partFileOnly: Boolean = false,
)

data class ToolPickerConfig(
    val toolId: String,
    val title: String,
    val selectionMode: PickerSelectionMode,
    val filterSpec: PickerFilterSpec = PickerFilterSpec(),
    val allowCreateFolder: Boolean = false,
    val allowEntireStorage: Boolean = false,
    val showRecentFilesShortcut: Boolean = true,
    val confirmButtonVerb: String = "Select",
    val emptySelectionHint: String = "Select an item",
)

data class DestinationValidationResult(
    val isValid: Boolean,
    val freeBytes: Long,
    val errorMessage: String? = null,
    val collisionMessage: String? = null,
)

object UniversalSelectionValidator {
    private val archiveExtensions = setOf(
        "zip", "7z", "tar", "gz", "bz2", "xz", "rar", "tgz", "tbz2", "txz",
    )
    private val imageMetadataExtensions = setOf("jpg", "jpeg", "png", "webp")
    private val editableTextExtensions = setOf(
        "txt", "md", "json", "xml", "csv", "log", "kt", "java", "py", "js", "ts",
        "html", "htm", "css", "c", "cpp", "h", "hpp", "yml", "yaml", "ini", "conf",
        "cfg", "properties", "gradle", "kts", "sh", "sql",
    )
    private val partFileRegex = Regex(".*\\.part\\d{3,}$", RegexOption.IGNORE_CASE)

    fun isVaultRestrictedPath(path: String): Boolean {
        val lower = path.lowercase(Locale.US)
        return lower.contains("/.filenode_vault") ||
            lower.endsWith(".filenode_vault") ||
            lower.contains("/vault_preview") ||
            lower.endsWith("vault_preview")
    }

    fun isPartFile(nameOrPath: String): Boolean = partFileRegex.matches(nameOrPath)

    fun isItemSelectable(item: FileNodeItem, config: ToolPickerConfig): Boolean {
        if (isVaultRestrictedPath(item.path)) return false
        val spec = config.filterSpec
        return when (config.selectionMode) {
            PickerSelectionMode.SINGLE_FILE,
            PickerSelectionMode.MULTI_FILE -> !item.isDirectory && matchesFileFilter(item, spec)
            PickerSelectionMode.SINGLE_FOLDER,
            PickerSelectionMode.MULTI_FOLDER,
            PickerSelectionMode.DESTINATION_FOLDER,
            PickerSelectionMode.FOLDER_OR_ALL_STORAGE -> item.isDirectory
            PickerSelectionMode.MIXED_FILES_AND_FOLDERS -> {
                if (item.isDirectory) spec.allowFolders else matchesFileFilter(item, spec)
            }
        }
    }

    fun isItemVisible(item: FileNodeItem, config: ToolPickerConfig, hideIncompatible: Boolean): Boolean {
        if (isVaultRestrictedPath(item.path)) return false
        if (item.isDirectory) return true
        if (!hideIncompatible && config.filterSpec.showIncompatibleDisabled) return true
        return when (config.selectionMode) {
            PickerSelectionMode.SINGLE_FOLDER,
            PickerSelectionMode.MULTI_FOLDER,
            PickerSelectionMode.DESTINATION_FOLDER,
            PickerSelectionMode.FOLDER_OR_ALL_STORAGE -> false
            else -> matchesFileFilter(item, config.filterSpec)
        }
    }

    fun matchesFileFilter(item: FileNodeItem, spec: PickerFilterSpec): Boolean {
        if (item.isDirectory) return spec.allowFolders
        if (!spec.allowFiles) return false
        if (spec.partFileOnly) {
            return isPartFile(item.name)
        }
        val ext = item.extension.lowercase(Locale.US)
        val multiExtMatch = spec.allowedExtensions.any { allowed ->
            val clean = allowed.lowercase(Locale.US)
            ext == clean || item.name.lowercase(Locale.US).endsWith(".$clean")
        }
        val extOk = spec.allowedExtensions.isEmpty() || multiExtMatch
        val catOk = spec.allowedCategories.isEmpty() || item.category in spec.allowedCategories
        return extOk && catOk
    }

    fun validateSourcePaths(paths: List<String>, allowAllStorageSentinel: Boolean = false): List<String> {
        return paths.filter { path ->
            if (isVaultRestrictedPath(path)) false
            else if (allowAllStorageSentinel && path == ENTIRE_ACCESSIBLE_STORAGE) true
            else File(path).exists()
        }
    }

    fun validateDestination(
        destDir: String,
        requiredBytes: Long = 0L,
        expectedOutputFileName: String? = null,
        readStatFs: (String) -> Pair<Long, Long>,
    ): DestinationValidationResult {
        if (destDir.isBlank()) {
            return DestinationValidationResult(
                isValid = false,
                freeBytes = 0L,
                errorMessage = "Choose a destination folder",
            )
        }
        if (isVaultRestrictedPath(destDir)) {
            return DestinationValidationResult(
                isValid = false,
                freeBytes = 0L,
                errorMessage = "Private Vault directories cannot be used as an ordinary destination",
            )
        }
        val dir = File(destDir)
        if (dir.exists() && !dir.isDirectory) {
            return DestinationValidationResult(
                isValid = false,
                freeBytes = 0L,
                errorMessage = "Destination path is a file, not a folder",
            )
        }
        val statTarget = generateSequence(dir) { it.parentFile }.firstOrNull { it.exists() }?.absolutePath ?: destDir
        val (_, freeBytes) = readStatFs(statTarget)
        val canWrite = if (dir.exists()) dir.canWrite() else dir.parentFile?.canWrite() == true
        if (!canWrite) {
            return DestinationValidationResult(
                isValid = false,
                freeBytes = freeBytes,
                errorMessage = "Selected destination is read-only or restricted by Android OS",
            )
        }
        if (requiredBytes > 0L && freeBytes in 1 until requiredBytes) {
            return DestinationValidationResult(
                isValid = false,
                freeBytes = freeBytes,
                errorMessage = "Not enough free space in destination folder",
            )
        }
        val collision = if (!expectedOutputFileName.isNullOrBlank() && dir.exists()) {
            val out = File(dir, expectedOutputFileName)
            if (out.exists()) "'$expectedOutputFileName' already exists in this folder" else null
        } else null
        return DestinationValidationResult(
            isValid = true,
            freeBytes = freeBytes,
            errorMessage = null,
            collisionMessage = collision,
        )
    }

    fun archiveExtensionSet(): Set<String> = archiveExtensions
    fun imageMetadataExtensionSet(): Set<String> = imageMetadataExtensions
    fun editableTextExtensionSet(): Set<String> = editableTextExtensions
}

object ToolPickerPresets {
    fun compress() = ToolPickerConfig(
        toolId = "compress",
        title = "Select Files & Folders to Compress",
        selectionMode = PickerSelectionMode.MIXED_FILES_AND_FOLDERS,
        confirmButtonVerb = "Add Items",
        emptySelectionHint = "Select files or folders to compress",
    )

    fun extract() = ToolPickerConfig(
        toolId = "extract",
        title = "Select Archive",
        selectionMode = PickerSelectionMode.SINGLE_FILE,
        filterSpec = PickerFilterSpec(
            allowedExtensions = UniversalSelectionValidator.archiveExtensionSet(),
            allowFolders = false,
            filterSummary = "Archives: .zip, .7z, .tar, .gz, .bz2, .xz, .rar",
            incompatibleReason = "Requires an archive file",
        ),
        confirmButtonVerb = "Open Archive",
        emptySelectionHint = "Choose an archive",
    )

    fun batchRename() = ToolPickerConfig(
        toolId = "batch_rename",
        title = "Select Items to Rename",
        selectionMode = PickerSelectionMode.MIXED_FILES_AND_FOLDERS,
        confirmButtonVerb = "Use Items",
        emptySelectionHint = "Select files or folders to rename",
    )

    fun compareItem(sideLabel: String = "Item") = ToolPickerConfig(
        toolId = "file_compare",
        title = "Select $sideLabel to Compare",
        selectionMode = PickerSelectionMode.MIXED_FILES_AND_FOLDERS,
        confirmButtonVerb = "Select $sideLabel",
        emptySelectionHint = "Choose a file or folder",
    )

    fun splitSource() = ToolPickerConfig(
        toolId = "split",
        title = "Select File to Split",
        selectionMode = PickerSelectionMode.SINGLE_FILE,
        filterSpec = PickerFilterSpec(allowFolders = false),
        confirmButtonVerb = "Select File",
        emptySelectionHint = "Choose a file to split",
    )

    fun mergeParts() = ToolPickerConfig(
        toolId = "merge",
        title = "Select Split Part (.part001)",
        selectionMode = PickerSelectionMode.MULTI_FILE,
        filterSpec = PickerFilterSpec(
            allowFolders = false,
            partFileOnly = true,
            filterSummary = "Split parts: .part001, .part002...",
            incompatibleReason = "Requires .part001+ split file",
        ),
        confirmButtonVerb = "Select Parts",
        emptySelectionHint = "Select .part001 split files",
    )

    fun checksum() = ToolPickerConfig(
        toolId = "checksum",
        title = "Select Files for Checksum",
        selectionMode = PickerSelectionMode.MULTI_FILE,
        filterSpec = PickerFilterSpec(allowFolders = false),
        confirmButtonVerb = "Compute Hashes",
        emptySelectionHint = "Select files to verify",
    )

    fun inspector() = ToolPickerConfig(
        toolId = "inspector",
        title = "Select File or Folder to Inspect",
        selectionMode = PickerSelectionMode.MIXED_FILES_AND_FOLDERS,
        confirmButtonVerb = "Inspect",
        emptySelectionHint = "Choose a file or folder",
    )

    fun hexViewer() = ToolPickerConfig(
        toolId = "hex_viewer",
        title = "Select File for Hex Viewer",
        selectionMode = PickerSelectionMode.SINGLE_FILE,
        filterSpec = PickerFilterSpec(allowFolders = false),
        confirmButtonVerb = "Open Hex",
        emptySelectionHint = "Choose a binary or data file",
    )

    fun textEditor() = ToolPickerConfig(
        toolId = "text_editor",
        title = "Select Text or Code File",
        selectionMode = PickerSelectionMode.SINGLE_FILE,
        filterSpec = PickerFilterSpec(
            allowedExtensions = UniversalSelectionValidator.editableTextExtensionSet(),
            allowFolders = false,
            filterSummary = "Text & Code (.txt, .md, .json, .xml, .kt, .csv...)",
            incompatibleReason = "Requires readable text/code file",
        ),
        confirmButtonVerb = "Edit File",
        emptySelectionHint = "Choose a text or code file",
    )

    fun metadataStrip() = ToolPickerConfig(
        toolId = "metadata_strip",
        title = "Select Images to Strip EXIF",
        selectionMode = PickerSelectionMode.MULTI_FILE,
        filterSpec = PickerFilterSpec(
            allowedExtensions = UniversalSelectionValidator.imageMetadataExtensionSet(),
            allowFolders = false,
            filterSummary = "Supported images: .jpg, .jpeg, .png, .webp",
            incompatibleReason = "Requires JPEG, PNG, or WebP image",
        ),
        confirmButtonVerb = "Select Images",
        emptySelectionHint = "Select images",
    )

    fun smartRulesSource() = ToolPickerConfig(
        toolId = "smart_rules_src",
        title = "Select Rule Source Folder",
        selectionMode = PickerSelectionMode.SINGLE_FOLDER,
        showRecentFilesShortcut = false,
        confirmButtonVerb = "Choose Folder",
        emptySelectionHint = "Choose source folder",
    )

    fun smartRulesDestination() = destinationFolder(
        toolId = "smart_rules_dst",
        title = "Select Rule Destination Folder",
    )

    fun analyzerScope() = ToolPickerConfig(
        toolId = "analyzer",
        title = "Select Folders or Entire Storage",
        selectionMode = PickerSelectionMode.FOLDER_OR_ALL_STORAGE,
        allowEntireStorage = true,
        showRecentFilesShortcut = false,
        confirmButtonVerb = "Analyze Scope",
        emptySelectionHint = "Entire Accessible Storage",
    )

    fun timelineScope() = ToolPickerConfig(
        toolId = "timeline",
        title = "Select Timeline Scope",
        selectionMode = PickerSelectionMode.FOLDER_OR_ALL_STORAGE,
        allowEntireStorage = true,
        showRecentFilesShortcut = false,
        confirmButtonVerb = "Show Timeline",
        emptySelectionHint = "Entire Accessible Storage",
    )

    fun networkShare() = ToolPickerConfig(
        toolId = "network_share",
        title = "Select Folder to Share",
        selectionMode = PickerSelectionMode.SINGLE_FOLDER,
        allowCreateFolder = true,
        showRecentFilesShortcut = false,
        confirmButtonVerb = "Share Folder",
        emptySelectionHint = "Choose folder to share",
    )

    fun terminalCwd() = ToolPickerConfig(
        toolId = "terminal",
        title = "Select Working Directory",
        selectionMode = PickerSelectionMode.SINGLE_FOLDER,
        allowCreateFolder = true,
        showRecentFilesShortcut = false,
        confirmButtonVerb = "Open Here",
        emptySelectionHint = "Choose working directory",
    )

    fun destinationFolder(
        toolId: String,
        title: String = "Choose Destination Folder",
    ) = ToolPickerConfig(
        toolId = toolId,
        title = title,
        selectionMode = PickerSelectionMode.DESTINATION_FOLDER,
        allowCreateFolder = true,
        showRecentFilesShortcut = false,
        confirmButtonVerb = "Confirm Destination",
        emptySelectionHint = "Choose destination folder",
    )
}
