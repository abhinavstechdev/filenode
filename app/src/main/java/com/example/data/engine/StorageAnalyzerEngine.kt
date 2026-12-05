package com.example.data.engine

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import com.example.data.model.AnalyzerFindings
import com.example.data.model.CleanupCandidate
import com.example.data.model.DuplicateGroup
import com.example.data.model.FileCategory
import com.example.data.model.FileNodeItem
import com.example.data.model.FolderSizeNode
import com.example.data.model.RiskLevel
import com.example.data.model.StorageBreakdown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale

class StorageAnalyzerEngine(
    private val context: Context,
    private val fileEngine: StorageAndFileEngine,
) {
    @Volatile
    private var cachedAppsBytes: Long = -1L

    @Volatile
    private var cachedAppsTimestamp: Long = 0L

    private data class CandidateFileRef(
        val file: File,
        val sizeBytes: Long,
        val lastModified: Long,
        val ext: String,
        val category: FileCategory,
    )

    private class DirWalkAccumulator {
        var images = 0L
        var videos = 0L
        var audio = 0L
        var docs = 0L
        var archives = 0L
        var downloads = 0L
        var others = 0L
        var scannedDirs = 0
        var inaccessibleDirs = 0

        val largeFiles = ArrayList<FileNodeItem>()
        val emptyFolders = ArrayList<FileNodeItem>()
        val oldFiles = ArrayList<FileNodeItem>()
        val unusedArchives = ArrayList<FileNodeItem>()
        val largeDownloads = ArrayList<FileNodeItem>()
        val tempFiles = ArrayList<FileNodeItem>()
        val cleanableCacheFiles = ArrayList<FileNodeItem>()
        val thumbnails = ArrayList<FileNodeItem>()
        val sizeBuckets = HashMap<Long, ArrayList<CandidateFileRef>>()
        val topFolderSizes = ArrayList<FolderSizeNode>()
    }

    suspend fun readQuickStorageOverview(): StorageBreakdown = withContext(Dispatchers.IO) {
        val (totalBytes, usedBytes, freeBytes) = readPhysicalStorageStats()
        val appsBytes = readInstalledAppsBytes()
        val remainingUsed = (usedBytes - appsBytes).coerceAtLeast(0L)
        StorageBreakdown(
            totalBytes = totalBytes,
            usedBytes = usedBytes,
            freeBytes = freeBytes,
            appsBytes = appsBytes,
            systemBytes = remainingUsed,
            hasFullStorageAccess = fileEngine.hasAllFilesAccess(),
        )
    }

    suspend fun analyzeStorageBreakdown(roots: List<String>): StorageBreakdown = withContext(Dispatchers.IO) {
        val (totalBytes, usedBytes, freeBytes) = readPhysicalStorageStats()
        val appsDeferred = async { readInstalledAppsBytes() }

        val uniqueRoots = deduplicateRoots(roots)
        val semaphore = Semaphore(6)
        val partials = coroutineScope {
            uniqueRoots.flatMap { root ->
                val isDlRoot = root.absolutePath.endsWith("/Download")
                val topChildren = root.listFiles()?.toList().orEmpty()
                topChildren.map { child ->
                    async(Dispatchers.IO) {
                        if (child.isDirectory) {
                            if (isRestrictedAndroidSubdir(child)) {
                                LongArray(7)
                            } else {
                                semaphore.withPermit {
                                    val counts = LongArray(7)
                                    scanBreakdownOnly(child, isDlRoot || child.name.equals("Download", true), 1, counts)
                                    counts
                                }
                            }
                        } else {
                            val counts = LongArray(7)
                            accumulateBreakdownFile(child, isDlRoot, counts)
                            counts
                        }
                    }
                }
            }.awaitAll()
        }

        var images = 0L
        var videos = 0L
        var audio = 0L
        var docs = 0L
        var archives = 0L
        var downloads = 0L
        var others = 0L
        partials.forEach { c ->
            images += c[0]
            videos += c[1]
            audio += c[2]
            docs += c[3]
            archives += c[4]
            downloads += c[5]
            others += c[6]
        }

        val appsBytes = appsDeferred.await()
        val accounted = appsBytes + videos + images + audio + docs + archives + others
        val remainingUsed = (usedBytes - accounted).coerceAtLeast(0L)

        StorageBreakdown(
            totalBytes = totalBytes,
            usedBytes = usedBytes,
            freeBytes = freeBytes,
            appsBytes = appsBytes,
            videosBytes = videos,
            imagesBytes = images,
            audioBytes = audio,
            docsBytes = docs,
            archivesBytes = archives,
            downloadsBytes = downloads,
            systemBytes = remainingUsed,
            othersBytes = others,
            hasFullStorageAccess = fileEngine.hasAllFilesAccess(),
        )
    }

    /**
     * Single-pass parallel storage analyzer:
     * 1) Immediately emits StatFs/StorageStatsManager + Apps overview (< 20ms).
     * 2) Runs one bounded-parallel filesystem walk across top-level folders to compute
     *    both StorageBreakdown, AnalyzerFindings (except duplicates), and X-Ray root folder map.
     * 3) Runs 2-stage duplicate verification: 24 KB head+mid+tail partial fingerprint pre-filter
     *    in parallel, followed by parallel full SHA-256 only when partial fingerprints collide.
     */
    suspend fun runFastUnifiedAnalysis(
        roots: List<String>,
        largeThresholdBytes: Long = 50L * 1024L * 1024L,
        oldAgeDays: Int = 180,
        onProgress: suspend (breakdown: StorageBreakdown, findings: AnalyzerFindings, phaseLabel: String) -> Unit,
    ): Pair<StorageBreakdown, AnalyzerFindings> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val oldCutoff = now - (oldAgeDays.toLong() * 24L * 60L * 60L * 1000L)
        val archiveOldCutoff = now - (30L * 24L * 3600L * 1000L)

        // Stage 0: Instant physical & app stats
        val (totalBytes, usedBytes, freeBytes) = readPhysicalStorageStats()
        val appsDeferred = async { readInstalledAppsBytes(forceRefresh = true) }
        val quickApps = if (cachedAppsBytes >= 0L) cachedAppsBytes else 0L
        val quickBreakdown = StorageBreakdown(
            totalBytes = totalBytes,
            usedBytes = usedBytes,
            freeBytes = freeBytes,
            appsBytes = quickApps,
            systemBytes = (usedBytes - quickApps).coerceAtLeast(0L),
            hasFullStorageAccess = fileEngine.hasAllFilesAccess(),
        )
        onProgress(
            quickBreakdown,
            AnalyzerFindings(isScanning = true),
            "Scanning folders & storage breakdown...",
        )

        // Stage 1: Single-pass bounded-parallel traversal
        val uniqueRoots = deduplicateRoots(roots)
        val primaryRootPath = uniqueRoots.firstOrNull()?.absolutePath
        val semaphore = Semaphore(6)

        val workerResults = coroutineScope {
            val tasks = mutableListOf<kotlinx.coroutines.Deferred<DirWalkAccumulator>>()
            for (root in uniqueRoots) {
                if (!root.exists() || !root.canRead()) continue
                val children = root.listFiles() ?: continue
                val isPrimaryRoot = root.absolutePath == primaryRootPath
                val isRootDl = root.absolutePath.endsWith("/Download")

                // Accumulate root-level files in one lightweight accumulator
                val rootFilesAcc = DirWalkAccumulator()
                rootFilesAcc.scannedDirs = 1
                val subDirs = ArrayList<File>()
                for (child in children) {
                    if (child.isDirectory) {
                        if (!isRestrictedAndroidSubdir(child)) {
                            subDirs.add(child)
                        }
                    } else {
                        processFileFast(
                            file = child,
                            inDownloads = isRootDl,
                            inCache = false,
                            inThumbs = false,
                            largeThresholdBytes = largeThresholdBytes,
                            oldCutoff = oldCutoff,
                            archiveOldCutoff = archiveOldCutoff,
                            acc = rootFilesAcc,
                        )
                    }
                }
                tasks.add(async(Dispatchers.IO) { rootFilesAcc })

                for (subDir in subDirs) {
                    tasks.add(
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val acc = DirWalkAccumulator()
                                val subName = subDir.name
                                val childIsDl = isRootDl || subName.equals("Download", ignoreCase = true)
                                val childIsCache = subName.equals(".cache", ignoreCase = true) || subName.equals("cache", ignoreCase = true)
                                val childIsThumbs = subName.equals(".thumbnails", ignoreCase = true)
                                val (subSize, subCount) = walkDirFast(
                                    dir = subDir,
                                    inDownloads = childIsDl,
                                    inCache = childIsCache,
                                    inThumbs = childIsThumbs,
                                    depth = 1,
                                    largeThresholdBytes = largeThresholdBytes,
                                    oldCutoff = oldCutoff,
                                    archiveOldCutoff = archiveOldCutoff,
                                    acc = acc,
                                )
                                if (isPrimaryRoot) {
                                    acc.topFolderSizes.add(
                                        FolderSizeNode(
                                            path = subDir.absolutePath,
                                            name = subName,
                                            sizeBytes = subSize,
                                            fileCount = subCount,
                                            percentageOfParent = 0f,
                                        )
                                    )
                                }
                                acc
                            }
                        }
                    )
                }
            }
            tasks.awaitAll()
        }

        // Merge parallel accumulators
        var images = 0L
        var videos = 0L
        var audio = 0L
        var docs = 0L
        var archives = 0L
        var downloads = 0L
        var others = 0L
        var scannedDirs = 0
        var inaccessibleDirs = 0

        val largeFiles = ArrayList<FileNodeItem>()
        val emptyFolders = ArrayList<FileNodeItem>()
        val oldFiles = ArrayList<FileNodeItem>()
        val unusedArchives = ArrayList<FileNodeItem>()
        val largeDownloads = ArrayList<FileNodeItem>()
        val tempFiles = ArrayList<FileNodeItem>()
        val cleanableCacheFiles = ArrayList<FileNodeItem>()
        val thumbnails = ArrayList<FileNodeItem>()
        val sizeBuckets = HashMap<Long, ArrayList<CandidateFileRef>>()
        val topFolderSizes = ArrayList<FolderSizeNode>()

        for (acc in workerResults) {
            images += acc.images
            videos += acc.videos
            audio += acc.audio
            docs += acc.docs
            archives += acc.archives
            downloads += acc.downloads
            others += acc.others
            scannedDirs += acc.scannedDirs
            inaccessibleDirs += acc.inaccessibleDirs
            largeFiles.addAll(acc.largeFiles)
            emptyFolders.addAll(acc.emptyFolders)
            oldFiles.addAll(acc.oldFiles)
            unusedArchives.addAll(acc.unusedArchives)
            largeDownloads.addAll(acc.largeDownloads)
            tempFiles.addAll(acc.tempFiles)
            cleanableCacheFiles.addAll(acc.cleanableCacheFiles)
            thumbnails.addAll(acc.thumbnails)
            topFolderSizes.addAll(acc.topFolderSizes)
            acc.sizeBuckets.forEach { (sz, list) ->
                sizeBuckets.getOrPut(sz) { ArrayList() }.addAll(list)
            }
        }

        // Also scan FileNode's own accessible cache directories
        listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { cacheRoot ->
            cacheRoot.listFiles()?.forEach { f ->
                if (f.isFile) {
                    val len = f.length()
                    val mtime = f.lastModified()
                    val ext = f.extension.lowercase(Locale.US)
                    cleanableCacheFiles.add(
                        fastFileNodeItem(f, f.name, len, mtime, ext, StorageAndFileEngine.categorizeExtension(ext, false))
                    )
                }
            }
        }

        val totalTopBytes = topFolderSizes.sumOf { it.sizeBytes }.coerceAtLeast(1L)
        val normalizedFolders = topFolderSizes
            .sortedByDescending { it.sizeBytes }
            .map { it.copy(percentageOfParent = it.sizeBytes.toFloat() / totalTopBytes.toFloat()) }

        val appsBytes = appsDeferred.await()
        val accounted = appsBytes + videos + images + audio + docs + archives + others
        val remainingUsed = (usedBytes - accounted).coerceAtLeast(0L)

        val finalBreakdown = StorageBreakdown(
            totalBytes = totalBytes,
            usedBytes = usedBytes,
            freeBytes = freeBytes,
            appsBytes = appsBytes,
            videosBytes = videos,
            imagesBytes = images,
            audioBytes = audio,
            docsBytes = docs,
            archivesBytes = archives,
            downloadsBytes = downloads,
            systemBytes = remainingUsed,
            othersBytes = others,
            hasFullStorageAccess = fileEngine.hasAllFilesAccess(),
        )

        val prelimFindings = AnalyzerFindings(
            largeFiles = largeFiles.sortedByDescending { it.sizeBytes },
            duplicateGroups = emptyList(),
            emptyFolders = emptyFolders.sortedBy { it.name },
            oldFiles = oldFiles.sortedBy { it.lastModified },
            unusedArchives = unusedArchives.sortedByDescending { it.sizeBytes },
            largeDownloads = largeDownloads.sortedByDescending { it.sizeBytes },
            tempFiles = tempFiles.sortedByDescending { it.sizeBytes },
            cleanableCacheFiles = cleanableCacheFiles.sortedByDescending { it.sizeBytes },
            thumbnails = thumbnails.sortedByDescending { it.sizeBytes },
            folderSizes = normalizedFolders,
            lastScannedAt = System.currentTimeMillis(),
            isScanning = true,
            scannedDirectories = scannedDirs,
            inaccessibleDirectories = inaccessibleDirs,
        )

        val collidingBuckets = sizeBuckets.entries.filter { it.value.size >= 2 }
        if (collidingBuckets.isEmpty()) {
            val doneFindings = prelimFindings.copy(isScanning = false, lastScannedAt = System.currentTimeMillis())
            onProgress(finalBreakdown, doneFindings, "Scan complete")
            return@withContext finalBreakdown to doneFindings
        }

        // Emit Stage 1 immediately so user sees breakdown + findings right away
        onProgress(finalBreakdown, prelimFindings, "Verifying ${collidingBuckets.size} potential duplicate size groups...")

        // Stage 2: 2-Phase Parallel Duplicate Detection
        val duplicateGroups = detectDuplicatesTwoStage(collidingBuckets)
        val finalFindings = prelimFindings.copy(
            duplicateGroups = duplicateGroups,
            isScanning = false,
            lastScannedAt = System.currentTimeMillis(),
        )
        onProgress(finalBreakdown, finalFindings, "Scan complete")
        finalBreakdown to finalFindings
    }

    private suspend fun detectDuplicatesTwoStage(
        collidingBuckets: List<Map.Entry<Long, ArrayList<CandidateFileRef>>>,
    ): List<DuplicateGroup> = coroutineScope {
        val partialSem = Semaphore(6)
        val fullHashSem = Semaphore(4)

        // Phase 2a: Partial 24KB fingerprint (or full hash for <= 32KB)
        val candidatesAfterPartial = collidingBuckets.map { (size, candidates) ->
            async(Dispatchers.IO) {
                val byPartial = HashMap<String, ArrayList<CandidateFileRef>>()
                val hashedPairs = candidates.map { ref ->
                    async(Dispatchers.IO) {
                        partialSem.withPermit {
                            val fp = if (size <= 32L * 1024L) {
                                fullSha256(ref.file)
                            } else {
                                partialFingerprint(ref.file, size)
                            }
                            ref to fp
                        }
                    }
                }.awaitAll()

                for ((ref, fp) in hashedPairs) {
                    if (fp != null) {
                        byPartial.getOrPut(fp) { ArrayList() }.add(ref)
                    }
                }
                Triple(size, size <= 32L * 1024L, byPartial.entries.filter { it.value.size >= 2 })
            }
        }.awaitAll()

        // Phase 2b: Full SHA-256 verification ONLY when partial fingerprints collide (for files > 32KB)
        val groupTasks = candidatesAfterPartial.flatMap { (size, alreadyFullHashed, partialCollisionEntries) ->
            partialCollisionEntries.map { (partialHash, list) ->
                async(Dispatchers.IO) {
                    if (alreadyFullHashed) {
                        listOf(
                            DuplicateGroup(
                                hash = partialHash,
                                sizePerFile = size,
                                files = list.map {
                                    fastFileNodeItem(it.file, it.file.name, it.sizeBytes, it.lastModified, it.ext, it.category)
                                },
                            )
                        )
                    } else {
                        val byFull = HashMap<String, ArrayList<FileNodeItem>>()
                        val fullPairs = list.map { ref ->
                            async(Dispatchers.IO) {
                                fullHashSem.withPermit {
                                    ref to fullSha256(ref.file)
                                }
                            }
                        }.awaitAll()
                        for ((ref, hash) in fullPairs) {
                            if (hash != null) {
                                byFull.getOrPut(hash) { ArrayList() }.add(
                                    fastFileNodeItem(ref.file, ref.file.name, ref.sizeBytes, ref.lastModified, ref.ext, ref.category)
                                )
                            }
                        }
                        byFull.entries
                            .filter { it.value.size >= 2 }
                            .map { (hash, files) ->
                                DuplicateGroup(hash = hash, sizePerFile = size, files = files)
                            }
                    }
                }
            }
        }

        groupTasks.awaitAll()
            .flatten()
            .sortedByDescending { it.reclaimableBytes }
    }

    private fun walkDirFast(
        dir: File,
        inDownloads: Boolean,
        inCache: Boolean,
        inThumbs: Boolean,
        depth: Int,
        largeThresholdBytes: Long,
        oldCutoff: Long,
        archiveOldCutoff: Long,
        acc: DirWalkAccumulator,
    ): Pair<Long, Int> {
        if (depth > 8 || !dir.exists()) return 0L to 0
        val children = dir.listFiles() ?: run {
            acc.inaccessibleDirs++
            return 0L to 0
        }
        acc.scannedDirs++

        if (children.isEmpty() && depth > 0 && !dir.name.startsWith(".")) {
            acc.emptyFolders.add(
                fastFileNodeItem(
                    file = dir,
                    name = dir.name,
                    len = 0L,
                    mtime = dir.lastModified(),
                    ext = "",
                    cat = FileCategory.ALL,
                    isDir = true,
                )
            )
            return 0L to 0
        }

        var folderSize = 0L
        var folderCount = 0

        for (child in children) {
            if (child.isDirectory) {
                if (isRestrictedAndroidSubdir(child)) continue
                val childName = child.name
                val childIsDl = inDownloads || childName.equals("Download", ignoreCase = true)
                val childIsCache = inCache || childName.equals(".cache", ignoreCase = true) ||
                    childName.equals("cache", ignoreCase = true)
                val childIsThumbs = inThumbs || childName.equals(".thumbnails", ignoreCase = true)
                val (subSize, subCount) = walkDirFast(
                    dir = child,
                    inDownloads = childIsDl,
                    inCache = childIsCache,
                    inThumbs = childIsThumbs,
                    depth = depth + 1,
                    largeThresholdBytes = largeThresholdBytes,
                    oldCutoff = oldCutoff,
                    archiveOldCutoff = archiveOldCutoff,
                    acc = acc,
                )
                folderSize += subSize
                folderCount += subCount
            } else {
                val len = processFileFast(
                    file = child,
                    inDownloads = inDownloads,
                    inCache = inCache,
                    inThumbs = inThumbs,
                    largeThresholdBytes = largeThresholdBytes,
                    oldCutoff = oldCutoff,
                    archiveOldCutoff = archiveOldCutoff,
                    acc = acc,
                )
                folderSize += len
                folderCount++
            }
        }
        return folderSize to folderCount
    }

    private fun processFileFast(
        file: File,
        inDownloads: Boolean,
        inCache: Boolean,
        inThumbs: Boolean,
        largeThresholdBytes: Long,
        oldCutoff: Long,
        archiveOldCutoff: Long,
        acc: DirWalkAccumulator,
    ): Long {
        val len = file.length()
        val name = file.name
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        val cat = StorageAndFileEngine.categorizeExtension(ext, false)

        if (inDownloads) acc.downloads += len
        when (cat) {
            FileCategory.IMAGES -> acc.images += len
            FileCategory.VIDEOS -> acc.videos += len
            FileCategory.AUDIO -> acc.audio += len
            FileCategory.DOCUMENTS -> acc.docs += len
            FileCategory.ARCHIVES -> acc.archives += len
            else -> acc.others += len
        }

        val mtime = file.lastModified()
        val isLarge = len >= largeThresholdBytes
        val isOld = mtime in 1 until oldCutoff
        val isUnusedArchive = cat == FileCategory.ARCHIVES && mtime in 1 until archiveOldCutoff
        val isLargeDownload = inDownloads && len >= 10L * 1024 * 1024
        val isTemp = ext in TEMP_EXTENSIONS || name.startsWith("~$")

        if (isLarge || isOld || isUnusedArchive || isLargeDownload || isTemp || inCache || inThumbs) {
            val item = fastFileNodeItem(file, name, len, mtime, ext, cat)
            if (isLarge) acc.largeFiles.add(item)
            if (isOld) acc.oldFiles.add(item)
            if (isUnusedArchive) acc.unusedArchives.add(item)
            if (isLargeDownload) acc.largeDownloads.add(item)
            if (isTemp) acc.tempFiles.add(item)
            if (inCache) acc.cleanableCacheFiles.add(item)
            if (inThumbs) acc.thumbnails.add(item)
        }

        if (len > 1024L && !inThumbs) {
            acc.sizeBuckets.getOrPut(len) { ArrayList(2) }
                .add(CandidateFileRef(file = file, sizeBytes = len, lastModified = mtime, ext = ext, category = cat))
        }
        return len
    }

    suspend fun inspectFolderChildrenSizes(dirPath: String): List<FolderSizeNode> = withContext(Dispatchers.IO) {
        val dir = File(dirPath)
        if (!dir.exists() || !dir.canRead()) return@withContext emptyList()
        val children = dir.listFiles() ?: return@withContext emptyList()
        val semaphore = Semaphore(6)
        val raw = coroutineScope {
            children.map { child ->
                async(Dispatchers.IO) {
                    if (child.isDirectory) {
                        if (isRestrictedAndroidSubdir(child)) {
                            FolderSizeNode(child.absolutePath, child.name, 0L, 0, 0f)
                        } else {
                            semaphore.withPermit {
                                val (size, count) = fastDirStats(child, 0)
                                FolderSizeNode(child.absolutePath, child.name, size, count, 0f)
                            }
                        }
                    } else {
                        FolderSizeNode(child.absolutePath, child.name, child.length(), 1, 0f)
                    }
                }
            }.awaitAll()
        }
        val total = raw.sumOf { it.sizeBytes }.coerceAtLeast(1L)
        raw.sortedByDescending { it.sizeBytes }
            .map { it.copy(percentageOfParent = it.sizeBytes.toFloat() / total.toFloat()) }
    }

    private fun fastDirStats(dir: File, depth: Int): Pair<Long, Int> {
        if (depth > 6) return 0L to 0
        val children = dir.listFiles() ?: return 0L to 0
        var size = 0L
        var count = 0
        for (c in children) {
            if (c.isDirectory) {
                if (isRestrictedAndroidSubdir(c)) continue
                val (s, n) = fastDirStats(c, depth + 1)
                size += s
                count += n
            } else {
                size += c.length()
                count++
            }
        }
        return size to count
    }

    fun buildSmartCleanupCandidates(findings: AnalyzerFindings): List<CleanupCandidate> {
        val candidates = mutableListOf<CleanupCandidate>()
        val seen = HashSet<String>()

        findings.cleanableCacheFiles.forEach {
            if (seen.add(it.path)) {
                candidates.add(CleanupCandidate(it, "Accessible App Cache", RiskLevel.LOW, selected = true))
            }
        }
        findings.tempFiles.forEach {
            if (seen.add(it.path)) {
                candidates.add(CleanupCandidate(it, "Temporary / Log File", RiskLevel.LOW, selected = true))
            }
        }
        findings.thumbnails.forEach {
            if (seen.add(it.path)) {
                candidates.add(CleanupCandidate(it, "Cached Thumbnail", RiskLevel.LOW, selected = true))
            }
        }
        findings.emptyFolders.forEach {
            if (seen.add(it.path)) {
                candidates.add(CleanupCandidate(it, "Empty Folder", RiskLevel.LOW, selected = true))
            }
        }
        findings.duplicateGroups.forEach { group ->
            group.files.drop(1).forEach { dup ->
                if (seen.add(dup.path)) {
                    candidates.add(CleanupCandidate(dup, "Duplicate File (keeps 1 copy)", RiskLevel.MEDIUM, selected = false))
                }
            }
        }
        findings.unusedArchives.forEach {
            if (seen.add(it.path)) {
                candidates.add(CleanupCandidate(it, "Unused Archive (> 30 days)", RiskLevel.HIGH, selected = false))
            }
        }
        return candidates
    }

    private fun readPhysicalStorageStats(): Triple<Long, Long, Long> {
        val primaryRoot = Environment.getExternalStorageDirectory()
        val (statTotal, statFree) = fileEngine.readStatFs(primaryRoot.absolutePath)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && statTotal > 0L) {
            runCatching {
                val statsManager = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
                if (statsManager != null) {
                    val smTotal = statsManager.getTotalBytes(StorageManager.UUID_DEFAULT)
                    val smFree = statsManager.getFreeBytes(StorageManager.UUID_DEFAULT)
                    if (smTotal > 0L) {
                        return Triple(smTotal, (smTotal - smFree).coerceAtLeast(0L), smFree)
                    }
                }
            }
        }
        return Triple(statTotal, (statTotal - statFree).coerceAtLeast(0L), statFree)
    }

    private fun readInstalledAppsBytes(forceRefresh: Boolean = false): Long {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedAppsBytes >= 0L && (now - cachedAppsTimestamp) < 60_000L) {
            return cachedAppsBytes
        }
        var appsBytes = 0L
        runCatching {
            val pm = context.packageManager
            val packages = pm.getInstalledApplications(0)
            for (app in packages) {
                val apkFile = File(app.sourceDir)
                if (apkFile.exists()) appsBytes += apkFile.length()
            }
        }
        cachedAppsBytes = appsBytes
        cachedAppsTimestamp = now
        return appsBytes
    }

    private fun scanBreakdownOnly(dir: File, inDownloads: Boolean, depth: Int, counts: LongArray) {
        if (depth > 8) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.isDirectory) {
                if (isRestrictedAndroidSubdir(child)) continue
                val isDl = inDownloads || child.name.equals("Download", ignoreCase = true)
                scanBreakdownOnly(child, isDl, depth + 1, counts)
            } else {
                accumulateBreakdownFile(child, inDownloads, counts)
            }
        }
    }

    private fun accumulateBreakdownFile(file: File, inDownloads: Boolean, counts: LongArray) {
        val len = file.length()
        val ext = file.name.substringAfterLast('.', "").lowercase(Locale.US)
        val cat = StorageAndFileEngine.categorizeExtension(ext, false)
        if (inDownloads) counts[5] += len
        when (cat) {
            FileCategory.IMAGES -> counts[0] += len
            FileCategory.VIDEOS -> counts[1] += len
            FileCategory.AUDIO -> counts[2] += len
            FileCategory.DOCUMENTS -> counts[3] += len
            FileCategory.ARCHIVES -> counts[4] += len
            else -> counts[6] += len
        }
    }

    private fun deduplicateRoots(roots: List<String>): List<File> {
        val seen = HashSet<String>()
        val result = ArrayList<File>()
        for (r in roots) {
            val f = File(r)
            val canon = runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
            if (seen.add(canon) && f.exists() && f.canRead()) {
                result.add(f)
            }
        }
        return result
    }

    private fun isRestrictedAndroidSubdir(dir: File): Boolean {
        val p = dir.absolutePath
        val name = dir.name
        return name == ".filenode_vault" ||
            name == "vault_preview" ||
            p.endsWith("/Android/data") ||
            p.endsWith("/Android/obb") ||
            p.contains("/Android/data/") ||
            p.contains("/Android/obb/") ||
            p.contains("/.filenode_vault") ||
            p.contains("/vault_preview")
    }

    private fun fastFileNodeItem(
        file: File,
        name: String,
        len: Long,
        mtime: Long,
        ext: String,
        cat: FileCategory,
        isDir: Boolean = false,
    ): FileNodeItem {
        val hidden = name.startsWith(".")
        return FileNodeItem(
            path = file.absolutePath,
            name = name,
            isDirectory = isDir,
            sizeBytes = len,
            lastModified = mtime,
            isHidden = hidden,
            extension = ext,
            mimeType = if (isDir) "inode/directory" else StorageAndFileEngine.guessMimeType(name, ext),
            childCount = 0,
            category = cat,
            isReadable = true,
            isWritable = true,
            parentPath = file.parent ?: "",
            hiddenExplanation = if (hidden) fileEngine.explainHiddenItem(name, isDir) else null,
            isSystemImportant = false,
        )
    }

    /**
     * Reads 24 KB (first 8 KB + middle 8 KB + last 8 KB) so non-identical files
     * with colliding sizes are eliminated in microseconds without reading gigabytes.
     */
    private fun partialFingerprint(file: File, length: Long): String? {
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            val chunk = ByteArray(8 * 1024)
            RandomAccessFile(file, "r").use { raf ->
                // Head 8 KB
                val r1 = raf.read(chunk)
                if (r1 > 0) md.update(chunk, 0, r1)
                // Middle 8 KB
                val midPos = ((length / 2L) - 4096L).coerceAtLeast(0L)
                raf.seek(midPos)
                val r2 = raf.read(chunk)
                if (r2 > 0) md.update(chunk, 0, r2)
                // Tail 8 KB
                val tailPos = (length - 8192L).coerceAtLeast(0L)
                raf.seek(tailPos)
                val r3 = raf.read(chunk)
                if (r3 > 0) md.update(chunk, 0, r3)
            }
            md.digest().toHexString()
        }.getOrNull()
    }

    private fun fullSha256(file: File): String? {
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(128 * 1024)
            FileInputStream(file).use { input ->
                var read: Int
                while (input.read(buf).also { read = it } != -1) {
                    md.update(buf, 0, read)
                }
            }
            md.digest().toHexString()
        }.getOrNull()
    }

    private fun ByteArray.toHexString(): String {
        val hexChars = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            hexChars[i * 2] = HEX_ARRAY[v ushr 4]
            hexChars[i * 2 + 1] = HEX_ARRAY[v and 0x0F]
        }
        return String(hexChars)
    }

    companion object {
        private val TEMP_EXTENSIONS = setOf("tmp", "temp", "bak", "log")
        private val HEX_ARRAY = "0123456789abcdef".toCharArray()
    }
}
