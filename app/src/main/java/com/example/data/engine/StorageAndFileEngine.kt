package com.example.data.engine

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.data.model.FileCategory
import com.example.data.model.FileCompareResult
import com.example.data.model.FileNodeItem
import com.example.data.model.HiddenCategory
import com.example.data.model.RecycleBinEntry
import com.example.data.model.SortField
import com.example.data.model.StorageVolumeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class BatchRenameMode {
    FIND_REPLACE,
    PREFIX,
    SUFFIX,
    SEQUENTIAL,
    UPPERCASE,
    LOWERCASE,
    TITLE_CASE,
    CHANGE_EXTENSION,
    DATE_PREFIX,
}

data class BatchRenamePreviewItem(
    val original: FileNodeItem,
    val newName: String,
    val isExtensionChanged: Boolean,
    val hasConflict: Boolean,
)

class StorageAndFileEngine(private val context: Context) {

    private val trashDir: File by lazy {
        File(context.filesDir, ".filenode_trash").apply { mkdirs() }
    }
    private val trashIndexFile: File by lazy { File(trashDir, "index.json") }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    fun getPrimaryStorageRoot(): File {
        val ext = Environment.getExternalStorageDirectory()
        return if (ext != null && ext.exists() && ext.canRead()) {
            ext
        } else {
            context.getExternalFilesDir(null) ?: context.filesDir
        }
    }

    fun getAppWorkspaceDir(): File {
        return File(context.filesDir, "FileNodeWorkspace").apply { mkdirs() }
    }

    fun getStorageVolumes(): List<StorageVolumeInfo> {
        val volumes = mutableListOf<StorageVolumeInfo>()
        val internalRoot = Environment.getExternalStorageDirectory()
        if (internalRoot != null && internalRoot.exists()) {
            val stats = readStatFs(internalRoot.absolutePath)
            volumes.add(
                StorageVolumeInfo(
                    id = "internal",
                    name = "Internal Storage",
                    path = internalRoot.absolutePath,
                    totalBytes = stats.first,
                    freeBytes = stats.second,
                    usedBytes = (stats.first - stats.second).coerceAtLeast(0L),
                    isRemovable = false,
                    isAccessible = internalRoot.canRead() && hasAllFilesAccess(),
                )
            )
        }

        // Check removable SD / USB mounts via StorageManager & externalFilesDirs
        val extDirs = context.getExternalFilesDirs(null)
        extDirs.drop(1).forEachIndexed { idx, appDir ->
            if (appDir != null) {
                // Attempt to resolve volume root above /Android/data/...
                val rootPath = resolveVolumeRootFromAppDir(appDir)
                val targetFile = File(rootPath)
                if (targetFile.exists() && volumes.none { it.path == targetFile.absolutePath }) {
                    val stats = readStatFs(targetFile.absolutePath)
                    volumes.add(
                        StorageVolumeInfo(
                            id = "ext_$idx",
                            name = "External Storage ${idx + 1}",
                            path = targetFile.absolutePath,
                            totalBytes = stats.first,
                            freeBytes = stats.second,
                            usedBytes = (stats.first - stats.second).coerceAtLeast(0L),
                            isRemovable = true,
                            isAccessible = targetFile.canRead(),
                        )
                    )
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            sm?.storageVolumes?.forEachIndexed { idx, sv ->
                val dir = sv.directory
                if (dir != null && dir.exists() && volumes.none { it.path == dir.absolutePath }) {
                    val stats = readStatFs(dir.absolutePath)
                    volumes.add(
                        StorageVolumeInfo(
                            id = "sv_$idx",
                            name = sv.getDescription(context) ?: "Storage ${idx + 1}",
                            path = dir.absolutePath,
                            totalBytes = stats.first,
                            freeBytes = stats.second,
                            usedBytes = (stats.first - stats.second).coerceAtLeast(0L),
                            isRemovable = sv.isRemovable,
                            isAccessible = dir.canRead(),
                        )
                    )
                }
            }
        }

        val workspace = getAppWorkspaceDir()
        val wsStats = readStatFs(workspace.absolutePath)
        volumes.add(
            StorageVolumeInfo(
                id = "workspace",
                name = "App Workspace",
                path = workspace.absolutePath,
                totalBytes = wsStats.first,
                freeBytes = wsStats.second,
                usedBytes = (wsStats.first - wsStats.second).coerceAtLeast(0L),
                isRemovable = false,
                isAccessible = true,
            )
        )
        return volumes
    }

    private fun resolveVolumeRootFromAppDir(appDir: File): String {
        val path = appDir.absolutePath
        val marker = "/Android/data/"
        val idx = path.indexOf(marker)
        return if (idx > 0) path.substring(0, idx) else path
    }

    fun readStatFs(path: String): Pair<Long, Long> {
        return runCatching {
            val stat = StatFs(path)
            val total = stat.blockCountLong * stat.blockSizeLong
            val available = stat.availableBlocksLong * stat.blockSizeLong
            total to available
        }.getOrDefault(0L to 0L)
    }

    suspend fun listDirectory(
        path: String,
        showHidden: Boolean,
        categoryFilter: FileCategory = FileCategory.ALL,
        sortField: SortField = SortField.NAME,
        sortAscending: Boolean = true,
        foldersFirst: Boolean = true,
    ): Result<List<FileNodeItem>> = withContext(Dispatchers.IO) {
        runCatching {
            if (path.startsWith("content://")) {
                val uri = android.net.Uri.parse(path)
                val treeDoc = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, uri)
                    ?: androidx.documentfile.provider.DocumentFile.fromSingleUri(context, uri)
                    ?: throw IllegalStateException("Cannot resolve SAF folder URI")
                if (!treeDoc.canRead()) throw SecurityException("SAF permission restricted for $path")

                val mapped = treeDoc.listFiles().mapNotNull { doc ->
                    val name = doc.name ?: return@mapNotNull null
                    val hidden = name.startsWith(".")
                    if (!showHidden && categoryFilter != FileCategory.HIDDEN && hidden) {
                        return@mapNotNull null
                    }
                    val isDir = doc.isDirectory
                    val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase(Locale.getDefault())
                    val cat = categorizeExtension(ext, isDir)
                    val item = FileNodeItem(
                        path = doc.uri.toString(),
                        name = name,
                        isDirectory = isDir,
                        sizeBytes = if (isDir) 0L else doc.length(),
                        lastModified = doc.lastModified(),
                        isHidden = hidden,
                        extension = ext,
                        mimeType = doc.type ?: guessMimeType(name, ext),
                        childCount = if (isDir) doc.listFiles().size else 0,
                        category = cat,
                        isReadable = doc.canRead(),
                        isWritable = doc.canWrite(),
                        parentPath = path,
                        hiddenExplanation = if (hidden) explainHiddenItem(name, isDir) else null,
                        isSystemImportant = isImportantSystemName(name, path),
                    )
                    when (categoryFilter) {
                        FileCategory.ALL -> item
                        FileCategory.HIDDEN -> if (item.isHidden) item else null
                        else -> if (item.isDirectory || item.category == categoryFilter) item else null
                    }
                }
                return@runCatching sortItems(mapped, sortField, sortAscending, foldersFirst)
            }

            val dir = File(path)
            if (!dir.exists()) throw IllegalStateException("Directory does not exist: $path")
            val isAndroidRestricted = path.contains("/Android/data") || path.contains("/Android/obb")
            if (!dir.canRead() || dir.listFiles() == null) {
                if (isAndroidRestricted && hasAllFilesAccess()) {
                    throw SecurityException(
                        "Android 11+ restricts direct access to Android/data and Android/obb even with All Files Access granted. Use Pick Folder (SAF) for compatible subfolders or open FileNode's own app folder."
                    )
                } else if (!hasAllFilesAccess()) {
                    throw SecurityException(
                        "All Files Access is not granted for $path. Tap Grant Permission to allow access in Android Settings, or pick a folder via SAF."
                    )
                } else {
                    throw SecurityException("Permission restricted by Android OS for $path")
                }
            }
            val rawFiles = dir.listFiles()
                ?: throw SecurityException("Unable to read contents of $path.")

            val mapped = rawFiles.mapNotNull { file ->
                if (file.name == ".filenode_vault" || file.name == "vault_preview") {
                    return@mapNotNull null
                }
                val hidden = file.isHidden || file.name.startsWith(".")
                if (!showHidden && categoryFilter != FileCategory.HIDDEN && hidden) {
                    return@mapNotNull null
                }
                val item = file.toFileNodeItem()
                when (categoryFilter) {
                    FileCategory.ALL -> item
                    FileCategory.HIDDEN -> if (item.isHidden) item else null
                    else -> if (item.isDirectory || item.category == categoryFilter) item else null
                }
            }

            sortItems(mapped, sortField, sortAscending, foldersFirst)
        }
    }

    fun sortItems(
        items: List<FileNodeItem>,
        sortField: SortField,
        ascending: Boolean,
        foldersFirst: Boolean,
    ): List<FileNodeItem> {
        val comparator = Comparator<FileNodeItem> { a, b ->
            if (foldersFirst && a.isDirectory != b.isDirectory) {
                return@Comparator if (a.isDirectory) -1 else 1
            }
            val cmp = when (sortField) {
                SortField.NAME -> a.name.lowercase(Locale.getDefault()).compareTo(b.name.lowercase(Locale.getDefault()))
                SortField.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
                SortField.DATE -> a.lastModified.compareTo(b.lastModified)
                SortField.TYPE -> a.extension.lowercase(Locale.getDefault()).compareTo(b.extension.lowercase(Locale.getDefault()))
            }
            if (ascending) cmp else -cmp
        }
        return items.sortedWith(comparator)
    }

    fun File.toFileNodeItem(): FileNodeItem {
        val isDir = isDirectory
        val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase(Locale.getDefault())
        val mime = if (isDir) "inode/directory" else guessMimeType(name, ext)
        val cat = categorizeExtension(ext, isDir)
        val count = if (isDir && canRead()) list()?.size ?: 0 else 0
        val hidden = isHidden || name.startsWith(".")
        val explanation = if (hidden) explainHiddenItem(name, isDir) else null
        val important = isImportantSystemName(name, absolutePath)
        return FileNodeItem(
            path = absolutePath,
            name = name,
            isDirectory = isDir,
            sizeBytes = if (isDir) 0L else length(),
            lastModified = lastModified(),
            isHidden = hidden,
            extension = ext,
            mimeType = mime,
            childCount = count,
            category = cat,
            isReadable = canRead(),
            isWritable = canWrite(),
            parentPath = parent ?: "",
            hiddenExplanation = explanation,
            isSystemImportant = important,
        )
    }

    private fun isImportantSystemName(name: String, path: String): Boolean {
        val criticalNames = setOf(".nomedia", ".config", ".android_secure", "Android", "DCIM")
        return name in criticalNames || path.endsWith("/Android/data") || path.endsWith("/Android/obb")
    }

    fun explainHiddenItem(name: String, isDirectory: Boolean): String {
        val lower = name.lowercase(Locale.getDefault())
        return when {
            lower == ".nomedia" ->
                "Prevents supported media indexing services from displaying media inside this folder in galleries."
            lower == ".thumbnails" ->
                "May contain generated image or video thumbnail previews created by media indexers."
            lower == ".cache" || lower.contains("cache") ->
                "May contain temporary cached data that apps can usually regenerate."
            lower == ".config" || lower.endsWith(".cfg") || lower.endsWith(".conf") ->
                "May contain application or tool configuration data. Avoid deleting unless certain."
            lower == ".trash" || lower.contains("trash") || lower.contains("recycle") ->
                "Folder used for deleted items awaiting permanent removal."
            lower.startsWith(".trashed-") ->
                "MediaStore trashed item managed by Android system gallery/files."
            isDirectory && lower.startsWith(".") ->
                "Application-created or user-hidden directory (dot-prefix hides it from standard listings)."
            lower.startsWith(".") ->
                "Hidden file using a dot prefix. Hiding a file does not encrypt or password-protect it."
            else -> "Hidden system or application-specific item."
        }
    }

    fun classifyHiddenCategory(item: FileNodeItem): HiddenCategory {
        val lower = item.name.lowercase(Locale.getDefault())
        return when {
            item.isDirectory && (lower.contains("cache") || lower.contains("temp") || lower == ".thumbnails") ->
                HiddenCategory.CACHE_TEMP
            item.isDirectory && (lower == ".config" || lower.startsWith(".")) ->
                HiddenCategory.FOLDERS
            lower == ".nomedia" || lower.contains("cache") || lower.endsWith(".tmp") || lower.endsWith(".log") ->
                HiddenCategory.CACHE_TEMP
            item.category == FileCategory.IMAGES -> HiddenCategory.IMAGES
            item.category == FileCategory.VIDEOS -> HiddenCategory.VIDEOS
            item.category == FileCategory.DOCUMENTS -> HiddenCategory.DOCUMENTS
            lower == ".config" || lower.endsWith(".ini") || lower.endsWith(".nomedia") -> HiddenCategory.APP_RELATED
            item.extension.isEmpty() -> HiddenCategory.UNKNOWN
            else -> HiddenCategory.APP_RELATED
        }
    }

    suspend fun discoverHiddenItems(
        roots: List<String>,
        maxDepth: Int = 5,
        maxResults: Int = 600,
    ): List<FileNodeItem> = withContext(Dispatchers.IO) {
        val discovered = mutableListOf<FileNodeItem>()
        val seen = HashSet<String>()
        fun walk(dir: File, depth: Int) {
            if (depth > maxDepth || discovered.size >= maxResults) return
            if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (discovered.size >= maxResults) break
                val isHidden = child.isHidden || child.name.startsWith(".")
                val isNomediaOrThumb = child.name.equals(".nomedia", ignoreCase = true) ||
                    child.name.equals(".thumbnails", ignoreCase = true) ||
                    child.name.endsWith(".tmp", ignoreCase = true)
                if ((isHidden || isNomediaOrThumb) && seen.add(child.absolutePath)) {
                    discovered.add(child.toFileNodeItem())
                }
                if (child.isDirectory && !child.absolutePath.contains("/Android/data/")) {
                    walk(child, depth + 1)
                }
            }
        }
        roots.forEach { walk(File(it), 0) }
        discovered.sortedByDescending { it.lastModified }
    }

    suspend fun searchFiles(
        roots: List<String>,
        query: String,
        useRegex: Boolean,
        categoryFilter: FileCategory,
        includeHidden: Boolean,
        minSizeBytes: Long = 0L,
        maxSizeBytes: Long = Long.MAX_VALUE,
        extensionFilter: String = "",
        searchInTextContent: Boolean = false,
    ): Pair<List<FileNodeItem>, List<String>> = withContext(Dispatchers.IO) {
        val results = mutableListOf<FileNodeItem>()
        val inaccessible = mutableListOf<String>()
        val regex = if (useRegex && query.isNotBlank()) runCatching { Regex(query, RegexOption.IGNORE_CASE) }.getOrNull() else null
        val lowerQuery = query.trim().lowercase(Locale.getDefault())
        val lowerExt = extensionFilter.trim().removePrefix(".").lowercase(Locale.getDefault())

        fun walk(dir: File, depth: Int) {
            if (depth > 8 || results.size >= 400) return
            if (!dir.exists()) return
            if (!dir.canRead()) {
                inaccessible.add(dir.absolutePath)
                return
            }
            val children = dir.listFiles() ?: run {
                inaccessible.add(dir.absolutePath)
                return
            }
            for (child in children) {
                if (results.size >= 400) break
                if (child.name == ".filenode_vault" || child.name == "vault_preview") continue
                val hidden = child.isHidden || child.name.startsWith(".")
                if (!includeHidden && hidden) continue

                val item = child.toFileNodeItem()
                val matchesCat = categoryFilter == FileCategory.ALL ||
                    (categoryFilter == FileCategory.HIDDEN && item.isHidden) ||
                    (!item.isDirectory && item.category == categoryFilter)

                val matchesExt = lowerExt.isEmpty() || item.extension == lowerExt
                val matchesSize = item.isDirectory || (item.sizeBytes in minSizeBytes..maxSizeBytes)

                val matchesQuery = when {
                    query.isBlank() -> true
                    regex != null -> regex.containsMatchIn(item.name)
                    else -> item.name.lowercase(Locale.getDefault()).contains(lowerQuery) ||
                        (searchInTextContent && !item.isDirectory && item.sizeBytes < 512 * 1024 &&
                            item.category == FileCategory.DOCUMENTS &&
                            runCatching { child.readText().lowercase(Locale.getDefault()).contains(lowerQuery) }.getOrDefault(false))
                }

                if (matchesCat && matchesExt && matchesSize && matchesQuery) {
                    results.add(item)
                }

                if (child.isDirectory) {
                    walk(child, depth + 1)
                }
            }
        }

        roots.forEach { walk(File(it), 0) }
        results to inaccessible.distinct()
    }

    suspend fun createFolder(parentPath: String, name: String): Result<FileNodeItem> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = name.trim()
            require(clean.isNotEmpty() && !clean.contains('/')) { "Invalid folder name" }
            val target = File(parentPath, clean)
            if (target.exists()) throw IllegalStateException("A file or folder named '$clean' already exists")
            if (!target.mkdirs()) throw IllegalStateException("Failed to create folder (permission denied or read-only)")
            target.toFileNodeItem()
        }
    }

    suspend fun createFile(parentPath: String, name: String, initialContent: String = ""): Result<FileNodeItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = name.trim()
                require(clean.isNotEmpty() && !clean.contains('/')) { "Invalid file name" }
                val target = File(parentPath, clean)
                if (target.exists()) throw IllegalStateException("'$clean' already exists")
                target.writeText(initialContent)
                target.toFileNodeItem()
            }
        }

    suspend fun renameItem(path: String, newName: String): Result<FileNodeItem> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = newName.trim()
            require(clean.isNotEmpty() && !clean.contains('/')) { "Invalid name" }
            val src = File(path)
            if (!src.exists()) throw IllegalStateException("Source no longer exists")
            val dst = File(src.parentFile, clean)
            if (dst.exists()) throw IllegalStateException("Destination '$clean' already exists")
            if (!src.renameTo(dst)) throw IllegalStateException("Rename failed — check permissions")
            dst.toFileNodeItem()
        }
    }

    suspend fun duplicateItem(path: String): Result<FileNodeItem> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(path)
            if (!src.exists()) throw IllegalStateException("Source does not exist")
            val baseName = src.nameWithoutExtension
            val ext = if (src.isDirectory || src.extension.isEmpty()) "" else ".${src.extension}"
            var idx = 1
            var dst: File
            do {
                val suffix = if (idx == 1) "_copy" else "_copy_$idx"
                dst = File(src.parentFile, "$baseName$suffix$ext")
                idx++
            } while (dst.exists())
            copyRecursive(src, dst) { _, _ -> }
            dst.toFileNodeItem()
        }
    }

    suspend fun copyOrMove(
        sourcePaths: List<String>,
        destinationDir: String,
        isMove: Boolean,
        overwrite: Boolean = false,
        onProgress: (processed: Long, total: Long, currentName: String) -> Unit = { _, _, _ -> },
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val destRoot = File(destinationDir)
            if (!destRoot.exists() || !destRoot.isDirectory) {
                throw IllegalStateException("Destination directory does not exist")
            }
            val sources = sourcePaths.map { File(it) }.filter { it.exists() }
            val totalBytes = sources.sumOf { calculateSize(it) }.coerceAtLeast(1L)
            var processed = 0L
            var count = 0

            for (src in sources) {
                var target = File(destRoot, src.name)
                if (target.absolutePath == src.absolutePath) continue
                if (target.exists() && !overwrite) {
                    target = generateUniqueTarget(destRoot, src)
                }
                if (isMove && src.renameTo(target)) {
                    processed += calculateSize(target)
                    onProgress(processed, totalBytes, src.name)
                    count++
                } else {
                    copyRecursive(src, target) { delta, name ->
                        processed += delta
                        onProgress(processed.coerceAtMost(totalBytes), totalBytes, name)
                    }
                    if (isMove) {
                        src.deleteRecursively()
                    }
                    count++
                }
            }
            count
        }
    }

    private fun generateUniqueTarget(dir: File, src: File): File {
        val base = if (src.isDirectory) src.name else src.nameWithoutExtension
        val ext = if (src.isDirectory || src.extension.isEmpty()) "" else ".${src.extension}"
        var idx = 1
        var candidate: File
        do {
            candidate = File(dir, "${base}_$idx$ext")
            idx++
        } while (candidate.exists())
        return candidate
    }

    private fun copyRecursive(src: File, dst: File, onBytes: (Long, String) -> Unit) {
        if (src.isDirectory) {
            dst.mkdirs()
            src.listFiles()?.forEach { child ->
                copyRecursive(child, File(dst, child.name), onBytes)
            }
        } else {
            dst.parentFile?.mkdirs()
            val buf = ByteArray(64 * 1024)
            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { output ->
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read)
                        onBytes(read.toLong(), src.name)
                    }
                }
            }
        }
    }

    fun calculateSize(file: File): Long {
        if (!file.exists()) return 0L
        if (!file.isDirectory) return file.length()
        return file.listFiles()?.sumOf { calculateSize(it) } ?: 0L
    }

    suspend fun deleteItems(
        paths: List<String>,
        moveToRecycleBin: Boolean,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            val index = loadRecycleBinInternal().toMutableList()
            for (p in paths) {
                val f = File(p)
                if (!f.exists()) continue
                if (moveToRecycleBin && !p.startsWith(trashDir.absolutePath)) {
                    val id = UUID.randomUUID().toString()
                    val trashTarget = File(trashDir, "${id}_${f.name}")
                    val size = calculateSize(f)
                    val moved = f.renameTo(trashTarget) || run {
                        copyRecursive(f, trashTarget) { _, _ -> }
                        f.deleteRecursively()
                    }
                    if (moved) {
                        index.add(
                            0,
                            RecycleBinEntry(
                                id = id,
                                originalPath = f.absolutePath,
                                originalName = f.name,
                                trashPath = trashTarget.absolutePath,
                                sizeBytes = size,
                                deletedAt = System.currentTimeMillis(),
                                isDirectory = trashTarget.isDirectory,
                            )
                        )
                        count++
                    }
                } else {
                    if (f.deleteRecursively()) {
                        index.removeAll { it.trashPath == p }
                        count++
                    }
                }
            }
            saveRecycleBinInternal(index)
            count
        }
    }

    suspend fun getRecycleBinEntries(): List<RecycleBinEntry> = withContext(Dispatchers.IO) {
        loadRecycleBinInternal().filter { File(it.trashPath).exists() }
    }

    suspend fun restoreFromRecycleBin(entry: RecycleBinEntry): Result<FileNodeItem> = withContext(Dispatchers.IO) {
        runCatching {
            val trashed = File(entry.trashPath)
            if (!trashed.exists()) throw IllegalStateException("Trashed file no longer exists")
            val original = File(entry.originalPath)
            original.parentFile?.mkdirs()
            val target = if (original.exists()) generateUniqueTarget(original.parentFile!!, original) else original
            val restored = trashed.renameTo(target) || run {
                copyRecursive(trashed, target) { _, _ -> }
                trashed.deleteRecursively()
            }
            if (!restored) throw IllegalStateException("Could not restore item")
            val updated = loadRecycleBinInternal().filterNot { it.id == entry.id }
            saveRecycleBinInternal(updated)
            target.toFileNodeItem()
        }
    }

    suspend fun emptyRecycleBin(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val entries = loadRecycleBinInternal()
            var count = 0
            entries.forEach {
                if (File(it.trashPath).deleteRecursively()) count++
            }
            saveRecycleBinInternal(emptyList())
            count
        }
    }

    private fun loadRecycleBinInternal(): List<RecycleBinEntry> {
        if (!trashIndexFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(trashIndexFile.readText())
            List(arr.length()) { idx ->
                val o = arr.getJSONObject(idx)
                RecycleBinEntry(
                    id = o.getString("id"),
                    originalPath = o.getString("origPath"),
                    originalName = o.getString("origName"),
                    trashPath = o.getString("trashPath"),
                    sizeBytes = o.getLong("size"),
                    deletedAt = o.getLong("deletedAt"),
                    isDirectory = o.optBoolean("isDir", false),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveRecycleBinInternal(entries: List<RecycleBinEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("origPath", e.originalPath)
                put("origName", e.originalName)
                put("trashPath", e.trashPath)
                put("size", e.sizeBytes)
                put("deletedAt", e.deletedAt)
                put("isDir", e.isDirectory)
            })
        }
        trashIndexFile.writeText(arr.toString())
    }

    suspend fun toggleHideFile(path: String): Result<FileNodeItem> = withContext(Dispatchers.IO) {
        val f = File(path)
        val newName = if (f.name.startsWith(".")) f.name.removePrefix(".") else ".${f.name}"
        renameItem(path, newName)
    }

    suspend fun computeChecksums(path: String): Result<Map<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(path)
            require(file.exists() && file.isFile && file.canRead()) { "Readable file required for checksum" }
            val md5 = MessageDigest.getInstance("MD5")
            val sha1 = MessageDigest.getInstance("SHA-1")
            val sha256 = MessageDigest.getInstance("SHA-256")
            val sha512 = MessageDigest.getInstance("SHA-512")
            val buf = ByteArray(64 * 1024)
            FileInputStream(file).use { input ->
                var read: Int
                while (input.read(buf).also { read = it } != -1) {
                    md5.update(buf, 0, read)
                    sha1.update(buf, 0, read)
                    sha256.update(buf, 0, read)
                    sha512.update(buf, 0, read)
                }
            }
            mapOf(
                "MD5" to md5.digest().toHex(),
                "SHA-1" to sha1.digest().toHex(),
                "SHA-256" to sha256.digest().toHex(),
                "SHA-512" to sha512.digest().toHex(),
            )
        }
    }

    suspend fun compareFiles(leftPath: String, rightPath: String): Result<FileCompareResult> = withContext(Dispatchers.IO) {
        runCatching {
            val left = File(leftPath)
            val right = File(rightPath)
            require(left.exists() && right.exists()) { "Both files must exist" }
            val leftHash = if (left.isFile) computeChecksums(leftPath).getOrNull()?.get("SHA-256") ?: "-" else "DIR"
            val rightHash = if (right.isFile) computeChecksums(rightPath).getOrNull()?.get("SHA-256") ?: "-" else "DIR"

            val diffs = mutableListOf<String>()
            if (left.isFile && right.isFile && left.length() < 512 * 1024 && right.length() < 512 * 1024) {
                val lLines = runCatching { left.readLines() }.getOrDefault(emptyList())
                val rLines = runCatching { right.readLines() }.getOrDefault(emptyList())
                val maxLines = maxOf(lLines.size, rLines.size).coerceAtMost(200)
                for (i in 0 until maxLines) {
                    val l = lLines.getOrNull(i)
                    val r = rLines.getOrNull(i)
                    if (l != r) {
                        if (l != null) diffs.add("L${i + 1} - $l")
                        if (r != null) diffs.add("R${i + 1} + $r")
                    }
                }
            } else if (left.isDirectory && right.isDirectory) {
                val lSet = left.list()?.toSet() ?: emptySet()
                val rSet = right.list()?.toSet() ?: emptySet()
                (lSet - rSet).forEach { diffs.add("Only in Left: $it") }
                (rSet - lSet).forEach { diffs.add("Only in Right: $it") }
                (lSet intersect rSet).take(30).forEach { name ->
                    val lf = File(left, name)
                    val rf = File(right, name)
                    if (lf.length() != rf.length()) {
                        diffs.add("Size differs [$name]: ${lf.length()} B vs ${rf.length()} B")
                    }
                }
            }

            FileCompareResult(
                leftName = left.name,
                rightName = right.name,
                leftSize = if (left.isDirectory) calculateSize(left) else left.length(),
                rightSize = if (right.isDirectory) calculateSize(right) else right.length(),
                leftModified = left.lastModified(),
                rightModified = right.lastModified(),
                leftSha256 = leftHash,
                rightSha256 = rightHash,
                identicalContent = leftHash == rightHash && leftHash != "-",
                diffLines = diffs,
            )
        }
    }

    fun previewBatchRename(
        items: List<FileNodeItem>,
        mode: BatchRenameMode,
        paramA: String,
        paramB: String,
        startNumber: Int = 1,
    ): List<BatchRenamePreviewItem> {
        val dateFormat = SimpleDateFormat("yyyyMMdd", Locale.US)
        val generatedNames = mutableSetOf<String>()
        return items.mapIndexed { idx, item ->
            val file = File(item.path)
            val base = if (item.isDirectory) item.name else file.nameWithoutExtension
            val ext = if (item.isDirectory || file.extension.isEmpty()) "" else ".${file.extension}"
            val newName = when (mode) {
                BatchRenameMode.FIND_REPLACE -> {
                    if (paramA.isEmpty()) item.name else item.name.replace(paramA, paramB)
                }
                BatchRenameMode.PREFIX -> "$paramA${item.name}"
                BatchRenameMode.SUFFIX -> "$base$paramA$ext"
                BatchRenameMode.SEQUENTIAL -> {
                    val num = (startNumber + idx).toString().padStart(3, '0')
                    val stem = paramA.ifBlank { base }
                    "${stem}_$num$ext"
                }
                BatchRenameMode.UPPERCASE -> "${base.uppercase(Locale.getDefault())}$ext"
                BatchRenameMode.LOWERCASE -> "${base.lowercase(Locale.getDefault())}$ext"
                BatchRenameMode.TITLE_CASE -> {
                    val titled = base.split(" ", "_", "-").joinToString(" ") { part ->
                        part.lowercase(Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) }
                    }
                    "$titled$ext"
                }
                BatchRenameMode.CHANGE_EXTENSION -> {
                    val cleanExt = paramA.trim().removePrefix(".")
                    if (item.isDirectory || cleanExt.isEmpty()) item.name else "$base.$cleanExt"
                }
                BatchRenameMode.DATE_PREFIX -> "${dateFormat.format(Date(item.lastModified))}_${item.name}"
            }
            val siblingExists = File(item.parentPath, newName).exists() && newName != item.name
            val conflict = siblingExists || !generatedNames.add(newName)
            val extChanged = !item.isDirectory && newName.substringAfterLast('.', "") != item.extension
            BatchRenamePreviewItem(
                original = item,
                newName = newName,
                isExtensionChanged = extChanged,
                hasConflict = conflict,
            )
        }
    }

    suspend fun applyBatchRename(previews: List<BatchRenamePreviewItem>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            for (p in previews) {
                if (!p.hasConflict && p.newName != p.original.name) {
                    val res = renameItem(p.original.path, p.newName)
                    if (res.isSuccess) count++
                }
            }
            count
        }
    }

    fun buildShareIntent(paths: List<String>): Intent? {
        if (paths.size == 1 && paths.first().startsWith("content://")) {
            val uri = android.net.Uri.parse(paths.first())
            return Intent(Intent.ACTION_SEND).apply {
                type = context.contentResolver.getType(uri) ?: "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val files = paths.map { File(it) }.filter { it.exists() && it.isFile }
        if (files.isEmpty()) return null
        val authority = "${context.packageName}.fileprovider"
        return if (files.size == 1) {
            val uri = FileProvider.getUriForFile(context, authority, files.first())
            Intent(Intent.ACTION_SEND).apply {
                type = guessMimeType(files.first().name, files.first().extension)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val uris = ArrayList(files.map { FileProvider.getUriForFile(context, authority, it) })
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun buildOpenWithIntent(path: String): Intent? {
        if (path.startsWith("content://")) {
            val uri = android.net.Uri.parse(path)
            return Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, context.contentResolver.getType(uri) ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val file = File(path)
        if (!file.exists() || !file.isFile) return null
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, guessMimeType(file.name, file.extension))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    companion object {
        fun categorizeExtension(ext: String, isDir: Boolean): FileCategory {
            if (isDir) return FileCategory.ALL
            return when (ext.lowercase(Locale.getDefault())) {
                "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg", "raw", "dng" -> FileCategory.IMAGES
                "mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "wmv", "m4v" -> FileCategory.VIDEOS
                "mp3", "wav", "flac", "aac", "ogg", "m4a", "opus", "wma" -> FileCategory.AUDIO
                "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json", "xml",
                "kt", "java", "py", "js", "ts", "html", "css", "c", "cpp", "h", "log", "yml", "yaml", "ini", "conf" -> FileCategory.DOCUMENTS
                "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz", "tbz2", "txz", "iso" -> FileCategory.ARCHIVES
                "apk", "apks", "xapk" -> FileCategory.APK
                else -> FileCategory.ALL
            }
        }

        fun guessMimeType(name: String, ext: String): String {
            if (ext.isNotEmpty()) {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase(Locale.getDefault()))
                    ?.let { return it }
            }
            return when (ext.lowercase(Locale.getDefault())) {
                "md", "kt", "java", "py", "json", "xml", "log", "conf", "ini", "yaml", "yml" -> "text/plain"
                "7z" -> "application/x-7z-compressed"
                "rar" -> "application/vnd.rar"
                "tar" -> "application/x-tar"
                "gz", "tgz" -> "application/gzip"
                "apk" -> "application/vnd.android.package-archive"
                else -> if (name.endsWith(".tar.gz")) "application/gzip" else "application/octet-stream"
            }
        }
    }
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
