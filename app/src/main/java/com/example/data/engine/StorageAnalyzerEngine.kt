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
import com.example.data.model.ScanIntensity
import com.example.data.model.ScanLifecycleState
import com.example.data.model.ScanMode
import com.example.data.model.ScanPhase
import com.example.data.model.StorageBreakdown
import com.example.data.model.StorageScanProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class ScanControl {
    val cancelled = AtomicBoolean(false)
    val paused = MutableStateFlow(false)

    fun pause() {
        if (!cancelled.get()) paused.value = true
    }

    fun resume() {
        paused.value = false
    }

    fun cancel() {
        cancelled.set(true)
        paused.value = false
    }

    suspend fun awaitIfPaused() {
        if (cancelled.get()) throw CancellationException("Scan cancelled")
        if (paused.value) {
            paused.first { !it || cancelled.get() }
            if (cancelled.get()) throw CancellationException("Scan cancelled")
        }
    }
}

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
     * Unified 3-mode storage analysis:
     * - QUICK: Instant StatFs/StorageStatsManager + Apps + MediaStore category overview (no filesystem walk/hashing).
     * - STANDARD: Cooperative single-pass iterative walk with progressive updates, circular-ref guard, pause/cancel.
     * - DEEP: STANDARD + 2-stage size-grouped SHA-256 duplicate verification.
     */
    suspend fun runUnifiedAnalysis(
        roots: List<String>,
        mode: ScanMode = ScanMode.STANDARD,
        intensity: ScanIntensity = ScanIntensity.BALANCED,
        largeThresholdBytes: Long = 50L * 1024L * 1024L,
        oldAgeDays: Int = 180,
        includeHidden: Boolean = true,
        excludedFolders: Set<String> = emptySet(),
        control: ScanControl = ScanControl(),
        onProgress: suspend (breakdown: StorageBreakdown, findings: AnalyzerFindings, progress: StorageScanProgress) -> Unit,
    ): Pair<StorageBreakdown, AnalyzerFindings> = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val oldCutoff = startMs - (oldAgeDays.toLong() * 24L * 60L * 60L * 1000L)
        val archiveOldCutoff = startMs - (30L * 24L * 3600L * 1000L)

        // Phase 1: Storage Discovery (instant StatFs / StorageStatsManager)
        val (totalBytes, usedBytes, freeBytes) = readPhysicalStorageStats()
        val quickApps = if (cachedAppsBytes >= 0L) cachedAppsBytes else readInstalledAppsBytes(forceRefresh = false)
        val phase1Breakdown = StorageBreakdown(
            totalBytes = totalBytes,
            usedBytes = usedBytes,
            freeBytes = freeBytes,
            appsBytes = quickApps,
            systemBytes = (usedBytes - quickApps).coerceAtLeast(0L),
            hasFullStorageAccess = fileEngine.hasAllFilesAccess(),
        )
        onProgress(
            phase1Breakdown,
            AnalyzerFindings(isScanning = mode != ScanMode.QUICK, isPartial = true, scanMode = mode),
            StorageScanProgress(
                mode = mode,
                state = ScanLifecycleState.SCANNING,
                phase = ScanPhase.STORAGE_DISCOVERY,
                elapsedMs = System.currentTimeMillis() - startMs,
                progressFraction = if (mode == ScanMode.QUICK) 0.5f else null,
                supportsPause = mode != ScanMode.QUICK,
            ),
        )

        if (mode == ScanMode.QUICK) {
            val appsBytes = readInstalledAppsBytes(forceRefresh = false)
            val mediaSizes = queryMediaStoreCategorySizes()
            val accounted = appsBytes + mediaSizes.values.sum()
            val quickFinal = phase1Breakdown.copy(
                appsBytes = appsBytes,
                imagesBytes = mediaSizes[FileCategory.IMAGES] ?: 0L,
                videosBytes = mediaSizes[FileCategory.VIDEOS] ?: 0L,
                audioBytes = mediaSizes[FileCategory.AUDIO] ?: 0L,
                docsBytes = mediaSizes[FileCategory.DOCUMENTS] ?: 0L,
                archivesBytes = mediaSizes[FileCategory.ARCHIVES] ?: 0L,
                systemBytes = (usedBytes - accounted).coerceAtLeast(0L),
            )
            val quickFindings = AnalyzerFindings(
                lastScannedAt = System.currentTimeMillis(),
                isScanning = false,
                isPartial = false,
                scanMode = ScanMode.QUICK,
            )
            onProgress(
                quickFinal,
                quickFindings,
                StorageScanProgress(
                    mode = ScanMode.QUICK,
                    state = ScanLifecycleState.COMPLETED,
                    phase = ScanPhase.COMPLETE,
                    bytesAnalyzed = accounted,
                    elapsedMs = System.currentTimeMillis() - startMs,
                    progressFraction = 1f,
                    supportsPause = false,
                ),
            )
            return@withContext quickFinal to quickFindings
        }

        // Phase 2 & 3: Cooperative bounded-parallel iterative walk
        val appsDeferred = async { readInstalledAppsBytes(forceRefresh = true) }
        val uniqueRoots = deduplicateRoots(roots).filterNot { root ->
            excludedFolders.any { ex -> root.absolutePath.startsWith(ex) }
        }
        val primaryRootPath = uniqueRoots.firstOrNull()?.absolutePath
        val visitedCanonical = ConcurrentHashMap.newKeySet<String>()
        val semaphore = Semaphore(intensity.concurrency)

        val liveImages = AtomicLong(0L)
        val liveVideos = AtomicLong(0L)
        val liveAudio = AtomicLong(0L)
        val liveDocs = AtomicLong(0L)
        val liveArchives = AtomicLong(0L)
        val liveOthers = AtomicLong(0L)
        val liveFilesCount = AtomicInteger(0)
        val liveDirsCount = AtomicInteger(0)
        val liveInaccessibleCount = AtomicInteger(0)
        val liveBytesAnalyzed = AtomicLong(0L)
        val currentFolderLabel = java.util.concurrent.atomic.AtomicReference("")
        val lastProgressEmitMs = AtomicLong(0L)

        suspend fun maybeEmitProgressive(force: Boolean = false) {
            if (control.cancelled.get()) return
            val now = System.currentTimeMillis()
            val prev = lastProgressEmitMs.get()
            if (!force && (now - prev) < 220L) return
            if (!lastProgressEmitMs.compareAndSet(prev, now)) return

            val img = liveImages.get()
            val vid = liveVideos.get()
            val aud = liveAudio.get()
            val doc = liveDocs.get()
            val arc = liveArchives.get()
            val oth = liveOthers.get()
            val analyzed = liveBytesAnalyzed.get()
            val apps = if (cachedAppsBytes >= 0L) cachedAppsBytes else quickApps
            val accounted = apps + img + vid + aud + doc + arc + oth
            val progBreakdown = phase1Breakdown.copy(
                appsBytes = apps,
                imagesBytes = img,
                videosBytes = vid,
                audioBytes = aud,
                docsBytes = doc,
                archivesBytes = arc,
                othersBytes = oth,
                systemBytes = (usedBytes - accounted).coerceAtLeast(0L),
            )
            val estFrac = if (usedBytes > 0L) (accounted.toFloat() / usedBytes.toFloat()).coerceIn(0.05f, 0.92f) else null
            onProgress(
                progBreakdown,
                AnalyzerFindings(
                    lastScannedAt = now,
                    isScanning = true,
                    isPartial = true,
                    scanMode = mode,
                    scannedDirectories = liveDirsCount.get(),
                    inaccessibleDirectories = liveInaccessibleCount.get(),
                ),
                StorageScanProgress(
                    mode = mode,
                    state = if (control.paused.value) ScanLifecycleState.PAUSED else ScanLifecycleState.SCANNING,
                    phase = ScanPhase.FILE_DISCOVERY,
                    currentFolder = currentFolderLabel.get(),
                    filesDiscovered = liveFilesCount.get(),
                    foldersScanned = liveDirsCount.get(),
                    inaccessibleFolders = liveInaccessibleCount.get(),
                    bytesAnalyzed = analyzed,
                    elapsedMs = now - startMs,
                    progressFraction = estFrac,
                    supportsPause = true,
                ),
            )
        }

        val workerResults = coroutineScope {
            val tasks = mutableListOf<kotlinx.coroutines.Deferred<DirWalkAccumulator>>()
            for (root in uniqueRoots) {
                if (control.cancelled.get()) break
                if (!root.exists() || !root.canRead()) {
                    liveInaccessibleCount.incrementAndGet()
                    continue
                }
                val rootCanon = runCatching { root.canonicalPath }.getOrDefault(root.absolutePath)
                if (!visitedCanonical.add(rootCanon)) continue

                val children = root.listFiles() ?: continue
                val isPrimaryRoot = root.absolutePath == primaryRootPath
                val isRootDl = root.absolutePath.endsWith("/Download")

                val rootFilesAcc = DirWalkAccumulator()
                rootFilesAcc.scannedDirs = 1
                liveDirsCount.incrementAndGet()
                val subDirs = ArrayList<File>()
                for (child in children) {
                    if (control.cancelled.get()) break
                    if (child.isDirectory) {
                        if (!isRestrictedAndroidSubdir(child) && excludedFolders.none { child.absolutePath.startsWith(it) }) {
                            if (includeHidden || !child.name.startsWith(".")) subDirs.add(child)
                        }
                    } else if (includeHidden || !child.name.startsWith(".")) {
                        val len = processFileFast(
                            file = child,
                            inDownloads = isRootDl,
                            inCache = false,
                            inThumbs = false,
                            largeThresholdBytes = largeThresholdBytes,
                            oldCutoff = oldCutoff,
                            archiveOldCutoff = archiveOldCutoff,
                            acc = rootFilesAcc,
                        )
                        liveFilesCount.incrementAndGet()
                        liveBytesAnalyzed.addAndGet(len)
                    }
                }
                tasks.add(async(Dispatchers.IO) { rootFilesAcc })

                for (subDir in subDirs) {
                    tasks.add(
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val acc = DirWalkAccumulator()
                                if (control.cancelled.get()) return@withPermit acc
                                val subName = subDir.name
                                val childIsDl = isRootDl || subName.equals("Download", ignoreCase = true)
                                val childIsCache = subName.equals(".cache", ignoreCase = true) || subName.equals("cache", ignoreCase = true)
                                val childIsThumbs = subName.equals(".thumbnails", ignoreCase = true)
                                val (subSize, subCount) = walkDirCooperative(
                                    startDir = subDir,
                                    inDownloads = childIsDl,
                                    inCache = childIsCache,
                                    inThumbs = childIsThumbs,
                                    largeThresholdBytes = largeThresholdBytes,
                                    oldCutoff = oldCutoff,
                                    archiveOldCutoff = archiveOldCutoff,
                                    includeHidden = includeHidden,
                                    excludedFolders = excludedFolders,
                                    visitedCanonical = visitedCanonical,
                                    intensity = intensity,
                                    control = control,
                                    acc = acc,
                                    onDirVisited = { dirName ->
                                        currentFolderLabel.set(dirName)
                                        liveDirsCount.incrementAndGet()
                                        maybeEmitProgressive(false)
                                    },
                                    onFileVisited = { cat, len ->
                                        liveFilesCount.incrementAndGet()
                                        liveBytesAnalyzed.addAndGet(len)
                                        when (cat) {
                                            FileCategory.IMAGES -> liveImages.addAndGet(len)
                                            FileCategory.VIDEOS -> liveVideos.addAndGet(len)
                                            FileCategory.AUDIO -> liveAudio.addAndGet(len)
                                            FileCategory.DOCUMENTS -> liveDocs.addAndGet(len)
                                            FileCategory.ARCHIVES -> liveArchives.addAndGet(len)
                                            else -> liveOthers.addAndGet(len)
                                        }
                                    },
                                    onInaccessible = { liveInaccessibleCount.incrementAndGet() },
                                )
                                if (isPrimaryRoot && !control.cancelled.get()) {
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

        // Merge parallel accumulators (preserving valid partial results even if cancelled)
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
            if (mode == ScanMode.DEEP) {
                acc.sizeBuckets.forEach { (sz, list) ->
                    sizeBuckets.getOrPut(sz) { ArrayList() }.addAll(list)
                }
            }
        }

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

        val wasCancelled = control.cancelled.get()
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
            isScanning = mode == ScanMode.DEEP && !wasCancelled,
            isPartial = wasCancelled || inaccessibleDirs > 0,
            scanMode = mode,
            scannedDirectories = scannedDirs,
            inaccessibleDirectories = inaccessibleDirs,
        )

        if (wasCancelled || mode != ScanMode.DEEP) {
            val endState = when {
                wasCancelled -> ScanLifecycleState.CANCELLED
                inaccessibleDirs > 0 -> ScanLifecycleState.PARTIALLY_COMPLETED
                else -> ScanLifecycleState.COMPLETED
            }
            onProgress(
                finalBreakdown,
                prelimFindings,
                StorageScanProgress(
                    mode = mode,
                    state = endState,
                    phase = if (wasCancelled) ScanPhase.FILE_DISCOVERY else ScanPhase.COMPLETE,
                    filesDiscovered = liveFilesCount.get(),
                    foldersScanned = scannedDirs,
                    inaccessibleFolders = inaccessibleDirs,
                    bytesAnalyzed = liveBytesAnalyzed.get(),
                    elapsedMs = System.currentTimeMillis() - startMs,
                    progressFraction = if (wasCancelled) null else 1f,
                    supportsPause = false,
                ),
            )
            return@withContext finalBreakdown to prelimFindings
        }

        // Phase 4: Optional Deep Duplicate Verification
        val collidingBuckets = sizeBuckets.entries.filter { it.value.size >= 2 }
        if (collidingBuckets.isEmpty()) {
            val doneFindings = prelimFindings.copy(isScanning = false, lastScannedAt = System.currentTimeMillis())
            onProgress(
                finalBreakdown,
                doneFindings,
                StorageScanProgress(
                    mode = ScanMode.DEEP,
                    state = if (inaccessibleDirs > 0) ScanLifecycleState.PARTIALLY_COMPLETED else ScanLifecycleState.COMPLETED,
                    phase = ScanPhase.COMPLETE,
                    filesDiscovered = liveFilesCount.get(),
                    foldersScanned = scannedDirs,
                    inaccessibleFolders = inaccessibleDirs,
                    bytesAnalyzed = liveBytesAnalyzed.get(),
                    elapsedMs = System.currentTimeMillis() - startMs,
                    progressFraction = 1f,
                    supportsPause = false,
                ),
            )
            return@withContext finalBreakdown to doneFindings
        }

        onProgress(
            finalBreakdown,
            prelimFindings,
            StorageScanProgress(
                mode = ScanMode.DEEP,
                state = ScanLifecycleState.SCANNING,
                phase = ScanPhase.DEEP_ANALYSIS,
                currentFolder = "Verifying ${collidingBuckets.size} candidate size groups",
                filesDiscovered = liveFilesCount.get(),
                foldersScanned = scannedDirs,
                inaccessibleFolders = inaccessibleDirs,
                bytesAnalyzed = liveBytesAnalyzed.get(),
                elapsedMs = System.currentTimeMillis() - startMs,
                progressFraction = 0.92f,
                supportsPause = true,
            ),
        )

        val duplicateGroups = detectDuplicatesTwoStage(collidingBuckets, control)
        val deepCancelled = control.cancelled.get()
        val finalFindings = prelimFindings.copy(
            duplicateGroups = duplicateGroups,
            isScanning = false,
            isPartial = deepCancelled || inaccessibleDirs > 0,
            lastScannedAt = System.currentTimeMillis(),
        )
        onProgress(
            finalBreakdown,
            finalFindings,
            StorageScanProgress(
                mode = ScanMode.DEEP,
                state = when {
                    deepCancelled -> ScanLifecycleState.CANCELLED
                    inaccessibleDirs > 0 -> ScanLifecycleState.PARTIALLY_COMPLETED
                    else -> ScanLifecycleState.COMPLETED
                },
                phase = if (deepCancelled) ScanPhase.DEEP_ANALYSIS else ScanPhase.COMPLETE,
                filesDiscovered = liveFilesCount.get(),
                foldersScanned = scannedDirs,
                inaccessibleFolders = inaccessibleDirs,
                bytesAnalyzed = liveBytesAnalyzed.get(),
                elapsedMs = System.currentTimeMillis() - startMs,
                progressFraction = if (deepCancelled) null else 1f,
                supportsPause = false,
            ),
        )
        finalBreakdown to finalFindings
    }

    suspend fun runFastUnifiedAnalysis(
        roots: List<String>,
        largeThresholdBytes: Long = 50L * 1024L * 1024L,
        oldAgeDays: Int = 180,
        onProgress: suspend (breakdown: StorageBreakdown, findings: AnalyzerFindings, phaseLabel: String) -> Unit,
    ): Pair<StorageBreakdown, AnalyzerFindings> {
        return runUnifiedAnalysis(
            roots = roots,
            mode = ScanMode.DEEP,
            largeThresholdBytes = largeThresholdBytes,
            oldAgeDays = oldAgeDays,
        ) { breakdown, findings, progress ->
            onProgress(breakdown, findings, progress.phase.label)
        }
    }

    private suspend fun detectDuplicatesTwoStage(
        collidingBuckets: List<Map.Entry<Long, ArrayList<CandidateFileRef>>>,
        control: ScanControl,
    ): List<DuplicateGroup> = coroutineScope {
        val partialSem = Semaphore(6)
        val fullHashSem = Semaphore(4)

        val candidatesAfterPartial = collidingBuckets.map { (size, candidates) ->
            async(Dispatchers.IO) {
                if (control.cancelled.get()) return@async Triple(size, false, emptyList<Map.Entry<String, ArrayList<CandidateFileRef>>>())
                runCatching { control.awaitIfPaused() }.onFailure { return@async Triple(size, false, emptyList<Map.Entry<String, ArrayList<CandidateFileRef>>>()) }
                val byPartial = HashMap<String, ArrayList<CandidateFileRef>>()
                val hashedPairs = candidates.map { ref ->
                    async(Dispatchers.IO) {
                        partialSem.withPermit {
                            if (control.cancelled.get()) return@withPermit ref to null
                            val fp = if (size <= 32L * 1024L) {
                                fullSha256(ref.file, control)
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

        val groupTasks = candidatesAfterPartial.flatMap { (size, alreadyFullHashed, partialCollisionEntries) ->
            partialCollisionEntries.map { (partialHash, list) ->
                async(Dispatchers.IO) {
                    if (control.cancelled.get()) return@async emptyList()
                    runCatching { control.awaitIfPaused() }.onFailure { return@async emptyList() }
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
                                    if (control.cancelled.get()) return@withPermit ref to null
                                    ref to fullSha256(ref.file, control)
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

    private data class DirWalkFrame(
        val dir: File,
        val depth: Int,
        val inDownloads: Boolean,
        val inCache: Boolean,
        val inThumbs: Boolean,
    )

    private suspend fun walkDirCooperative(
        startDir: File,
        inDownloads: Boolean,
        inCache: Boolean,
        inThumbs: Boolean,
        largeThresholdBytes: Long,
        oldCutoff: Long,
        archiveOldCutoff: Long,
        includeHidden: Boolean,
        excludedFolders: Set<String>,
        visitedCanonical: MutableSet<String>,
        intensity: ScanIntensity,
        control: ScanControl,
        acc: DirWalkAccumulator,
        onDirVisited: suspend (String) -> Unit,
        onFileVisited: (FileCategory, Long) -> Unit,
        onInaccessible: () -> Unit,
    ): Pair<Long, Int> {
        var totalSize = 0L
        var totalCount = 0
        val stack = ArrayDeque<DirWalkFrame>()
        stack.addLast(DirWalkFrame(startDir, 1, inDownloads, inCache, inThumbs))
        var dirsSinceYield = 0

        while (stack.isNotEmpty()) {
            if (control.cancelled.get()) break
            runCatching { control.awaitIfPaused() }.onFailure { break }

            val frame = stack.removeLast()
            val dir = frame.dir
            if (frame.depth > 8 || !dir.exists()) continue

            val canon = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
            if (!visitedCanonical.add(canon)) continue

            val children = dir.listFiles()
            if (children == null) {
                acc.inaccessibleDirs++
                onInaccessible()
                continue
            }
            acc.scannedDirs++
            dirsSinceYield++

            if (children.isEmpty() && frame.depth > 0 && !dir.name.startsWith(".")) {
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
            } else {
                for (child in children) {
                    if (control.cancelled.get()) break
                    if (child.isDirectory) {
                        if (isRestrictedAndroidSubdir(child)) continue
                        if (excludedFolders.any { child.absolutePath.startsWith(it) }) continue
                        if (!includeHidden && child.name.startsWith(".")) continue
                        val childName = child.name
                        stack.addLast(
                            DirWalkFrame(
                                dir = child,
                                depth = frame.depth + 1,
                                inDownloads = frame.inDownloads || childName.equals("Download", ignoreCase = true),
                                inCache = frame.inCache || childName.equals(".cache", ignoreCase = true) || childName.equals("cache", ignoreCase = true),
                                inThumbs = frame.inThumbs || childName.equals(".thumbnails", ignoreCase = true),
                            )
                        )
                    } else if (includeHidden || !child.name.startsWith(".")) {
                        val ext = child.name.substringAfterLast('.', "").lowercase(Locale.US)
                        val cat = StorageAndFileEngine.categorizeExtension(ext, false)
                        val len = processFileFast(
                            file = child,
                            inDownloads = frame.inDownloads,
                            inCache = frame.inCache,
                            inThumbs = frame.inThumbs,
                            largeThresholdBytes = largeThresholdBytes,
                            oldCutoff = oldCutoff,
                            archiveOldCutoff = archiveOldCutoff,
                            acc = acc,
                        )
                        totalSize += len
                        totalCount++
                        onFileVisited(cat, len)
                    }
                }
            }

            onDirVisited(dir.name.ifEmpty { dir.absolutePath })
            if (dirsSinceYield >= intensity.yieldEveryDirs) {
                dirsSinceYield = 0
                yield()
            }
        }
        return totalSize to totalCount
    }

    private fun queryMediaStoreCategorySizes(): Map<FileCategory, Long> {
        val result = HashMap<FileCategory, Long>()
        runCatching {
            val uri = android.provider.MediaStore.Files.getContentUri("external")
            val projection = arrayOf(
                android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE,
                android.provider.MediaStore.Files.FileColumns.SIZE,
                android.provider.MediaStore.Files.FileColumns.MIME_TYPE,
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                val typeCol = cursor.getColumnIndex(android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE)
                val sizeCol = cursor.getColumnIndex(android.provider.MediaStore.Files.FileColumns.SIZE)
                val mimeCol = cursor.getColumnIndex(android.provider.MediaStore.Files.FileColumns.MIME_TYPE)
                while (cursor.moveToNext()) {
                    val sz = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    if (sz <= 0L) continue
                    val mediaType = if (typeCol >= 0) cursor.getInt(typeCol) else 0
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    val cat = when (mediaType) {
                        android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE -> FileCategory.IMAGES
                        android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO -> FileCategory.VIDEOS
                        android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO -> FileCategory.AUDIO
                        else -> when {
                            mime.contains("zip") || mime.contains("archive") || mime.contains("compressed") -> FileCategory.ARCHIVES
                            mime.startsWith("text/") || mime.contains("pdf") || mime.contains("document") -> FileCategory.DOCUMENTS
                            else -> FileCategory.ALL
                        }
                    }
                    if (cat != FileCategory.ALL) {
                        result[cat] = (result[cat] ?: 0L) + sz
                    }
                }
            }
        }
        return result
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

    private fun fullSha256(file: File, control: ScanControl? = null): String? {
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(128 * 1024)
            FileInputStream(file).use { input ->
                var read: Int
                while (input.read(buf).also { read = it } != -1) {
                    if (control?.cancelled?.get() == true) return null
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
