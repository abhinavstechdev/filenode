package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.engine.AppManagerAndNetworkEngine
import com.example.data.engine.ArchiveEngine
import com.example.data.engine.BatchRenameMode
import com.example.data.engine.BatchRenamePreviewItem
import com.example.data.engine.DuressConfigState
import com.example.data.engine.DuressMode
import com.example.data.engine.NetworkShareStatus
import com.example.data.engine.StorageAndFileEngine
import com.example.data.engine.StorageAnalyzerEngine
import com.example.data.engine.VaultAuthMethod
import com.example.data.engine.VaultCryptoEngine
import com.example.data.engine.VaultSessionType
import com.example.data.engine.VaultSnapshot
import com.example.data.engine.VaultSpace
import com.example.data.engine.VaultUnlockOutcome
import com.example.data.model.AnalyzerFindings
import com.example.data.model.ArchiveEntryItem
import com.example.data.model.ArchiveFormat
import com.example.data.model.CleanupCandidate
import com.example.data.model.CompressionLevel
import com.example.data.model.FileCategory
import com.example.data.model.FileCompareResult
import com.example.data.model.FileNodeItem
import com.example.data.model.FolderSizeNode
import com.example.data.model.HiddenCategory
import com.example.data.model.InstalledAppInfo
import com.example.data.model.ListDensity
import com.example.data.model.OperationStatus
import com.example.data.model.OperationTask
import com.example.data.model.OperationType
import com.example.data.model.RecycleBinEntry
import com.example.data.model.SavedWorkspace
import com.example.data.model.ScanIntensity
import com.example.data.model.ScanLifecycleState
import com.example.data.model.ScanMode
import com.example.data.model.ScanPhase
import com.example.data.model.SmartRule
import com.example.data.model.SortField
import com.example.data.model.StorageBreakdown
import com.example.data.model.StorageScanProgress
import com.example.data.model.StorageVolumeInfo
import com.example.data.model.VaultItem
import com.example.data.model.ViewMode
import com.example.data.prefs.PreferencesRepository
import com.example.data.prefs.UserPreferences
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.MotionPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class ExplorerTabState(
    val id: String = UUID.randomUUID().toString(),
    val path: String,
    val title: String,
    val items: List<FileNodeItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val requiresPermissionBanner: Boolean = false,
)

data class ClipboardState(
    val paths: List<String> = emptyList(),
    val isCut: Boolean = false,
)

data class SearchUiState(
    val query: String = "",
    val useRegex: Boolean = false,
    val searchInContent: Boolean = false,
    val includeHidden: Boolean = false,
    val category: FileCategory = FileCategory.ALL,
    val extensionFilter: String = "",
    val minSizeMb: String = "",
    val results: List<FileNodeItem> = emptyList(),
    val inaccessibleLocations: List<String> = emptyList(),
    val searchedLocations: List<String> = emptyList(),
    val isSearching: Boolean = false,
)

data class ArchiveUiState(
    val activeArchivePath: String? = null,
    val entries: List<ArchiveEntryItem> = emptyList(),
    val isLoading: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val passwordPromptRequired: Boolean = false,
    val selectedEntries: Set<String> = emptySet(),
)

data class VaultUiState(
    val isSetupComplete: Boolean = false,
    val isUnlocked: Boolean = false,
    val sessionType: VaultSessionType = VaultSessionType.LOCKED,
    val items: List<VaultItem> = emptyList(),
    val folders: List<String> = listOf("Root"),
    val currentFolder: String = "Root",
    val selectedIds: Set<String> = emptySet(),
    val selectedCategory: FileCategory = FileCategory.ALL,
    val searchQuery: String = "",
    val errorMessage: String? = null,
    val failedAttempts: Int = 0,
    val lockoutUntilMillis: Long = 0L,
    val lastUnlockedAt: Long = 0L,
    val isProcessing: Boolean = false,
    val ownerVerifiedForSecurity: Boolean = false,
    val failedAuthShakeTick: Int = 0,
)

class FileNodeViewModel(application: Application) : AndroidViewModel(application) {

    val prefsRepo = PreferencesRepository(application)
    val fileEngine = StorageAndFileEngine(application)
    val analyzerEngine = StorageAnalyzerEngine(application, fileEngine)
    val archiveEngine = ArchiveEngine()
    val vaultEngine = VaultCryptoEngine(application)
    val appNetEngine = AppManagerAndNetworkEngine(application, fileEngine)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        UserPreferences(),
    )

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _hasAllFilesAccess = MutableStateFlow(fileEngine.hasAllFilesAccess())
    val hasAllFilesAccess: StateFlow<Boolean> = _hasAllFilesAccess.asStateFlow()

    private val _storageVolumes = MutableStateFlow<List<StorageVolumeInfo>>(emptyList())
    val storageVolumes: StateFlow<List<StorageVolumeInfo>> = _storageVolumes.asStateFlow()

    private val _storageBreakdown = MutableStateFlow(StorageBreakdown())
    val storageBreakdown: StateFlow<StorageBreakdown> = _storageBreakdown.asStateFlow()

    private val _analyzerFindings = MutableStateFlow(AnalyzerFindings())
    val analyzerFindings: StateFlow<AnalyzerFindings> = _analyzerFindings.asStateFlow()

    private val _analysisStatusLabel = MutableStateFlow("Ready to scan")
    val analysisStatusLabel: StateFlow<String> = _analysisStatusLabel.asStateFlow()

    private val _scanProgress = MutableStateFlow(StorageScanProgress())
    val scanProgress: StateFlow<StorageScanProgress> = _scanProgress.asStateFlow()

    private var activeScanControl: com.example.data.engine.ScanControl? = null
    private var activeScanTaskId: String? = null

    // Empty list = Entire Accessible Storage; non-empty = user-selected folder(s)
    private val _analyzerScopeRoots = MutableStateFlow<List<String>>(emptyList())
    val analyzerScopeRoots: StateFlow<List<String>> = _analyzerScopeRoots.asStateFlow()

    private val _cleanupCandidates = MutableStateFlow<List<CleanupCandidate>>(emptyList())
    val cleanupCandidates: StateFlow<List<CleanupCandidate>> = _cleanupCandidates.asStateFlow()

    private val _tabs = MutableStateFlow<List<ExplorerTabState>>(emptyList())
    val tabs: StateFlow<List<ExplorerTabState>> = _tabs.asStateFlow()

    private val _activeTabIndex = MutableStateFlow(0)
    val activeTabIndex: StateFlow<Int> = _activeTabIndex.asStateFlow()

    private val _secondaryPanePath = MutableStateFlow("")
    val secondaryPanePath: StateFlow<String> = _secondaryPanePath.asStateFlow()

    private val _secondaryPaneItems = MutableStateFlow<List<FileNodeItem>>(emptyList())
    val secondaryPaneItems: StateFlow<List<FileNodeItem>> = _secondaryPaneItems.asStateFlow()

    private val _selectedCategory = MutableStateFlow(FileCategory.ALL)
    val selectedCategory: StateFlow<FileCategory> = _selectedCategory.asStateFlow()

    private val _selectedPaths = MutableStateFlow<Set<String>>(emptySet())
    val selectedPaths: StateFlow<Set<String>> = _selectedPaths.asStateFlow()

    private val _clipboard = MutableStateFlow(ClipboardState())
    val clipboard: StateFlow<ClipboardState> = _clipboard.asStateFlow()

    private val _hiddenItems = MutableStateFlow<List<FileNodeItem>>(emptyList())
    val hiddenItems: StateFlow<List<FileNodeItem>> = _hiddenItems.asStateFlow()

    private val _hiddenCategory = MutableStateFlow(HiddenCategory.ALL)
    val hiddenCategory: StateFlow<HiddenCategory> = _hiddenCategory.asStateFlow()

    private val _hiddenLoading = MutableStateFlow(false)
    val hiddenLoading: StateFlow<Boolean> = _hiddenLoading.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _archiveState = MutableStateFlow(ArchiveUiState())
    val archiveState: StateFlow<ArchiveUiState> = _archiveState.asStateFlow()

    private val _vaultState = MutableStateFlow(VaultUiState())
    val vaultState: StateFlow<VaultUiState> = _vaultState.asStateFlow()

    // Owner-only concealed state — strictly null unless Genuine Vault + Owner Verification succeeded
    private val _ownerDuressConfig = MutableStateFlow<DuressConfigState?>(null)
    val ownerDuressConfig: StateFlow<DuressConfigState?> = _ownerDuressConfig.asStateFlow()

    private val _ownerDecoySnapshot = MutableStateFlow<VaultSnapshot?>(null)
    val ownerDecoySnapshot: StateFlow<VaultSnapshot?> = _ownerDecoySnapshot.asStateFlow()

    private val _duressSimulationLog = MutableStateFlow<List<String>>(emptyList())
    val duressSimulationLog: StateFlow<List<String>> = _duressSimulationLog.asStateFlow()

    private val _operations = MutableStateFlow<List<OperationTask>>(emptyList())
    val operations: StateFlow<List<OperationTask>> = _operations.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _downloadedApks = MutableStateFlow<List<FileNodeItem>>(emptyList())
    val downloadedApks: StateFlow<List<FileNodeItem>> = _downloadedApks.asStateFlow()

    private val _appsLoading = MutableStateFlow(false)
    val appsLoading: StateFlow<Boolean> = _appsLoading.asStateFlow()

    private val _recycleBin = MutableStateFlow<List<RecycleBinEntry>>(emptyList())
    val recycleBin: StateFlow<List<RecycleBinEntry>> = _recycleBin.asStateFlow()

    private val _xRayPath = MutableStateFlow("")
    val xRayPath: StateFlow<String> = _xRayPath.asStateFlow()

    private val _xRayNodes = MutableStateFlow<List<FolderSizeNode>>(emptyList())
    val xRayNodes: StateFlow<List<FolderSizeNode>> = _xRayNodes.asStateFlow()

    val shareStatus: StateFlow<NetworkShareStatus> = appNetEngine.shareStatus

    // Session-scoped motion state (prevents replaying cold-start or entrance sequences)
    private val _launchAnimationCompleted = MutableStateFlow(false)
    val launchAnimationCompleted: StateFlow<Boolean> = _launchAnimationCompleted.asStateFlow()

    private val _homeEntranceCompleted = MutableStateFlow(false)
    val homeEntranceCompleted: StateFlow<Boolean> = _homeEntranceCompleted.asStateFlow()

    private val _toolsEntranceCompleted = MutableStateFlow(false)
    val toolsEntranceCompleted: StateFlow<Boolean> = _toolsEntranceCompleted.asStateFlow()

    // +1 = forward into subfolder, -1 = backward/up, 0 = neutral
    private val _folderNavDirection = MutableStateFlow(0)
    val folderNavDirection: StateFlow<Int> = _folderNavDirection.asStateFlow()

    private val folderScrollPositions = HashMap<String, Pair<Int, Int>>()

    private val taskCancelFlags = HashMap<String, AtomicBoolean>()
    private val taskPauseFlags = HashMap<String, AtomicBoolean>()
    private val taskJobs = HashMap<String, Job>()
    private var analysisJob: Job? = null
    private var activeVaultDek: ByteArray? = null
    private var suppressNextBackgroundLock = false
    private val lastProgressEmitMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val widgetStore by lazy { com.example.widgets.WidgetPrefsStore(getApplication()) }

    init {
        com.example.widgets.WidgetActionReceiver.onOperationControlRequested = { opId, action ->
            if (action == "toggle_pause") togglePauseTask(opId)
        }
        refreshPermissionAndStorage()
        viewModelScope.launch {
            vaultEngine.resumePendingDestructionIfNeeded()
            val prefs = prefsRepo.preferencesFlow.first()
            val (initialPath, secondaryDefault) = withContext(Dispatchers.IO) {
                val path = when {
                    prefs.startupPath.isNotEmpty() && File(prefs.startupPath).canRead() -> prefs.startupPath
                    prefs.restoreLastSession && prefs.lastVisitedPath.isNotEmpty() && File(prefs.lastVisitedPath).canRead() -> prefs.lastVisitedPath
                    else -> defaultAccessibleRoot()
                }
                path to fileEngine.getAppWorkspaceDir().absolutePath
            }
            _tabs.value = listOf(
                ExplorerTabState(path = initialPath, title = File(initialPath).name.ifEmpty { "Storage" })
            )
            _secondaryPanePath.value = secondaryDefault
            loadActiveTab()
            loadSecondaryPane()
            _vaultState.update {
                it.copy(
                    isSetupComplete = vaultEngine.isAnyVaultConfigured(prefs.vaultPinHash),
                    failedAttempts = prefs.vaultFailedAttempts,
                    lockoutUntilMillis = prefs.vaultLockoutUntilMillis,
                )
            }
        }
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                _vaultState.update {
                    it.copy(
                        isSetupComplete = vaultEngine.isAnyVaultConfigured(prefs.vaultPinHash),
                        failedAttempts = prefs.vaultFailedAttempts,
                        lockoutUntilMillis = prefs.vaultLockoutUntilMillis,
                    )
                }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun defaultAccessibleRoot(): String {
        val ext = fileEngine.getPrimaryStorageRoot()
        return if (ext.canRead() && fileEngine.hasAllFilesAccess()) {
            ext.absolutePath
        } else {
            // Fall back to app's external files or internal workspace if All Files Access is not granted
            val appExt = getApplication<Application>().getExternalFilesDir(null)
            if (appExt != null && appExt.canRead()) appExt.absolutePath else fileEngine.getAppWorkspaceDir().absolutePath
        }
    }

    fun refreshPermissionAndStorage() {
        _hasAllFilesAccess.value = fileEngine.hasAllFilesAccess()
        viewModelScope.launch {
            val (volumes, quick, recycleEntries) = withContext(Dispatchers.IO) {
                Triple(
                    fileEngine.getStorageVolumes(),
                    analyzerEngine.readQuickStorageOverview(),
                    fileEngine.getRecycleBinEntries(),
                )
            }
            _storageVolumes.value = volumes
            _storageBreakdown.update { cur ->
                if (_analyzerFindings.value.lastScannedAt > 0L) {
                    val accounted = quick.appsBytes + cur.videosBytes + cur.imagesBytes +
                        cur.audioBytes + cur.docsBytes + cur.archivesBytes + cur.othersBytes
                    cur.copy(
                        totalBytes = quick.totalBytes,
                        usedBytes = quick.usedBytes,
                        freeBytes = quick.freeBytes,
                        appsBytes = quick.appsBytes,
                        systemBytes = (quick.usedBytes - accounted).coerceAtLeast(0L),
                        hasFullStorageAccess = quick.hasFullStorageAccess,
                    )
                } else {
                    quick
                }
            }
            _recycleBin.value = recycleEntries
            syncWidgetsNow()
        }
        if (_tabs.value.isNotEmpty()) {
            loadActiveTab()
        }
    }

    fun accessibleRoots(): List<String> {
        val roots = mutableListOf<String>()
        if (fileEngine.hasAllFilesAccess()) {
            roots.add(fileEngine.getPrimaryStorageRoot().absolutePath)
        } else {
            getApplication<Application>().getExternalFilesDir(null)?.let { roots.add(it.absolutePath) }
        }
        roots.add(fileEngine.getAppWorkspaceDir().absolutePath)
        return roots.distinct()
    }

    fun navigateToPath(path: String, tabIndex: Int = _activeTabIndex.value, directionHint: Int? = null) {
        viewModelScope.launch {
            val currentTabs = _tabs.value.toMutableList()
            if (tabIndex !in currentTabs.indices) return@launch
            val oldPath = currentTabs[tabIndex].path
            val resolvedDir = directionHint ?: when {
                oldPath == path -> 0
                path.startsWith(oldPath.trimEnd('/') + "/") -> 1
                oldPath.startsWith(path.trimEnd('/') + "/") -> -1
                path.length >= oldPath.length -> 1
                else -> -1
            }
            _folderNavDirection.value = resolvedDir
            val label = when {
                path == fileEngine.getPrimaryStorageRoot().absolutePath -> "Internal Storage"
                path == fileEngine.getAppWorkspaceDir().absolutePath -> "App Workspace"
                path.startsWith("content://") -> {
                    val uri = android.net.Uri.parse(path)
                    androidx.documentfile.provider.DocumentFile.fromTreeUri(getApplication(), uri)?.name ?: "SAF Folder"
                }
                else -> File(path).name.ifEmpty { path }
            }
            currentTabs[tabIndex] = currentTabs[tabIndex].copy(path = path, title = label)
            _tabs.value = currentTabs
            _selectedPaths.value = emptySet()
            if (!path.startsWith("content://")) {
                prefsRepo.setLastVisitedPath(path)
            }
            loadTab(tabIndex)
        }
    }

    fun navigateUp(tabIndex: Int = _activeTabIndex.value): Boolean {
        val tab = _tabs.value.getOrNull(tabIndex) ?: return false
        if (tab.path.startsWith("content://")) {
            navigateToPath(defaultAccessibleRoot(), tabIndex, directionHint = -1)
            return true
        }
        val parent = File(tab.path).parentFile ?: return false
        if (!parent.canRead()) return false
        navigateToPath(parent.absolutePath, tabIndex, directionHint = -1)
        return true
    }

    fun selectCategory(category: FileCategory) {
        _selectedCategory.value = category
        loadActiveTab()
    }

    fun loadActiveTab() {
        loadTab(_activeTabIndex.value)
    }

    private fun loadTab(index: Int) {
        viewModelScope.launch {
            val tab = _tabs.value.getOrNull(index) ?: return@launch
            val prefs = preferences.value
            _tabs.update { list ->
                list.mapIndexed { i, t -> if (i == index) t.copy(isLoading = true, error = null) else t }
            }
            val result = fileEngine.listDirectory(
                path = tab.path,
                showHidden = prefs.showHiddenFiles || _selectedCategory.value == FileCategory.HIDDEN,
                categoryFilter = _selectedCategory.value,
                sortField = prefs.sortField,
                sortAscending = prefs.sortAscending,
                foldersFirst = prefs.foldersFirst,
            )
            _tabs.update { list ->
                list.mapIndexed { i, t ->
                    if (i != index) t
                    else result.fold(
                        onSuccess = { items ->
                            t.copy(
                                items = items,
                                isLoading = false,
                                error = null,
                                requiresPermissionBanner = !fileEngine.hasAllFilesAccess(),
                            )
                        },
                        onFailure = { err ->
                            t.copy(
                                items = emptyList(),
                                isLoading = false,
                                error = err.message ?: "Unable to read directory",
                                requiresPermissionBanner = !fileEngine.hasAllFilesAccess(),
                            )
                        },
                    )
                }
            }
        }
    }

    fun addNewTab(path: String = defaultAccessibleRoot()) {
        val label = File(path).name.ifEmpty { "Storage" }
        _tabs.update { it + ExplorerTabState(path = path, title = label) }
        _activeTabIndex.value = _tabs.value.lastIndex
        loadActiveTab()
    }

    fun switchTab(index: Int) {
        if (index in _tabs.value.indices) {
            _activeTabIndex.value = index
            _selectedPaths.value = emptySet()
            loadActiveTab()
        }
    }

    fun closeTab(index: Int) {
        if (_tabs.value.size <= 1) return
        _tabs.update { it.filterIndexed { i, _ -> i != index } }
        _activeTabIndex.value = _activeTabIndex.value.coerceIn(0, _tabs.value.lastIndex)
        loadActiveTab()
    }

    fun navigateSecondaryPane(path: String) {
        _secondaryPanePath.value = path
        loadSecondaryPane()
    }

    fun loadSecondaryPane() {
        viewModelScope.launch {
            val prefs = preferences.value
            val res = fileEngine.listDirectory(
                path = _secondaryPanePath.value,
                showHidden = prefs.showHiddenFiles,
                categoryFilter = FileCategory.ALL,
                sortField = prefs.sortField,
                sortAscending = prefs.sortAscending,
                foldersFirst = prefs.foldersFirst,
            )
            _secondaryPaneItems.value = res.getOrDefault(emptyList())
        }
    }

    fun toggleSelection(path: String) {
        _selectedPaths.update { current ->
            if (path in current) current - path else current + path
        }
    }

    fun clearSelection() {
        _selectedPaths.value = emptySet()
    }

    fun selectAllInActiveTab() {
        val items = _tabs.value.getOrNull(_activeTabIndex.value)?.items ?: return
        _selectedPaths.value = items.map { it.path }.toSet()
    }

    fun invertSelectionInActiveTab() {
        val items = _tabs.value.getOrNull(_activeTabIndex.value)?.items ?: return
        val all = items.map { it.path }.toSet()
        _selectedPaths.value = all - _selectedPaths.value
    }

    fun copyToClipboard(paths: List<String>, isCut: Boolean) {
        _clipboard.value = ClipboardState(paths = paths, isCut = isCut)
        _selectedPaths.value = emptySet()
        _statusMessage.value = "${paths.size} item(s) ready to ${if (isCut) "move" else "paste"}"
    }

    fun pasteClipboard(destinationDir: String) {
        val clip = _clipboard.value
        if (clip.paths.isEmpty()) return
        val taskId = UUID.randomUUID().toString()
        val type = if (clip.isCut) OperationType.MOVE else OperationType.COPY
        addTask(
            OperationTask(
                id = taskId,
                title = "${type.label} ${clip.paths.size} item(s)",
                type = type,
                canPause = false,
                canCancel = false,
            )
        )
        viewModelScope.launch {
            val res = fileEngine.copyOrMove(
                sourcePaths = clip.paths,
                destinationDir = destinationDir,
                isMove = clip.isCut,
            ) { processed, total, current ->
                updateTask(taskId) {
                    it.copy(
                        progress = if (total > 0) processed.toFloat() / total else 0f,
                        processedBytes = processed,
                        totalBytes = total,
                        currentItem = current,
                    )
                }
            }
            res.fold(
                onSuccess = { count ->
                    updateTask(taskId) {
                        it.copy(status = OperationStatus.COMPLETED, progress = 1f, completedAt = System.currentTimeMillis())
                    }
                    if (clip.isCut) _clipboard.value = ClipboardState()
                    _statusMessage.value = "${type.label} complete ($count item(s))"
                    loadActiveTab()
                    loadSecondaryPane()
                },
                onFailure = { e ->
                    updateTask(taskId) {
                        it.copy(status = OperationStatus.FAILED, errorMessage = e.message, completedAt = System.currentTimeMillis())
                    }
                    _statusMessage.value = e.message ?: "Operation failed"
                },
            )
        }
    }

    fun createFolder(parentPath: String, name: String) {
        viewModelScope.launch {
            fileEngine.createFolder(parentPath, name).fold(
                onSuccess = {
                    _statusMessage.value = "Folder '$name' created"
                    loadActiveTab()
                },
                onFailure = { _statusMessage.value = it.message ?: "Failed to create folder" },
            )
        }
    }

    fun createFile(parentPath: String, name: String, content: String = "") {
        viewModelScope.launch {
            fileEngine.createFile(parentPath, name, content).fold(
                onSuccess = {
                    _statusMessage.value = "File '$name' created"
                    loadActiveTab()
                },
                onFailure = { _statusMessage.value = it.message ?: "Failed to create file" },
            )
        }
    }

    fun renameItem(path: String, newName: String) {
        viewModelScope.launch {
            fileEngine.renameItem(path, newName).fold(
                onSuccess = {
                    _statusMessage.value = "Renamed to $newName"
                    loadActiveTab()
                    refreshHiddenFilesIfNeeded()
                },
                onFailure = { _statusMessage.value = it.message ?: "Rename failed" },
            )
        }
    }

    fun duplicateItem(path: String) {
        viewModelScope.launch {
            fileEngine.duplicateItem(path).fold(
                onSuccess = {
                    _statusMessage.value = "Duplicated as ${it.name}"
                    loadActiveTab()
                },
                onFailure = { _statusMessage.value = it.message ?: "Duplicate failed" },
            )
        }
    }

    fun deletePaths(paths: List<String>, permanent: Boolean = false) {
        val useTrash = !permanent && preferences.value.useRecycleBin
        viewModelScope.launch {
            fileEngine.deleteItems(paths, moveToRecycleBin = useTrash).fold(
                onSuccess = { count ->
                    _selectedPaths.value = emptySet()
                    _recycleBin.value = fileEngine.getRecycleBinEntries()
                    _statusMessage.value = if (useTrash) "Moved $count item(s) to Recycle Bin" else "Deleted $count item(s)"
                    loadActiveTab()
                    refreshHiddenFilesIfNeeded()
                    refreshPermissionAndStorage()
                },
                onFailure = { _statusMessage.value = it.message ?: "Delete failed" },
            )
        }
    }

    fun restoreRecycleBinEntry(entry: RecycleBinEntry) {
        viewModelScope.launch {
            fileEngine.restoreFromRecycleBin(entry).fold(
                onSuccess = {
                    _recycleBin.value = fileEngine.getRecycleBinEntries()
                    _statusMessage.value = "Restored ${entry.originalName}"
                    loadActiveTab()
                },
                onFailure = { _statusMessage.value = it.message ?: "Restore failed" },
            )
        }
    }

    fun emptyRecycleBin() {
        viewModelScope.launch {
            fileEngine.emptyRecycleBin().onSuccess { count ->
                _recycleBin.value = emptyList()
                _statusMessage.value = "Permanently removed $count trashed item(s)"
            }
        }
    }

    fun hideItems(paths: List<String>) {
        if (paths.isEmpty()) return
        viewModelScope.launch {
            var count = 0
            for (path in paths) {
                val f = File(path)
                if (f.exists() && !f.name.startsWith(".")) {
                    if (fileEngine.toggleHideFile(path).isSuccess) count++
                }
            }
            _statusMessage.value = if (count > 0) "Hidden $count item(s)" else "Selected items are already hidden"
            loadActiveTab()
            loadHiddenFiles()
        }
    }

    fun createHiddenFolder(parentPath: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val hiddenName = if (trimmed.startsWith(".")) trimmed else ".$trimmed"
        viewModelScope.launch {
            fileEngine.createFolder(parentPath, hiddenName).fold(
                onSuccess = {
                    _statusMessage.value = "Hidden folder '$hiddenName' created"
                    loadActiveTab()
                    loadHiddenFiles()
                },
                onFailure = { _statusMessage.value = it.message ?: "Failed to create hidden folder" },
            )
        }
    }

    fun toggleHideItem(path: String) {
        viewModelScope.launch {
            fileEngine.toggleHideFile(path).fold(
                onSuccess = {
                    _statusMessage.value = if (it.isHidden) "Hidden: ${it.name}" else "Unhidden: ${it.name}"
                    loadActiveTab()
                    refreshHiddenFilesIfNeeded()
                },
                onFailure = { _statusMessage.value = it.message ?: "Failed to toggle hidden state" },
            )
        }
    }

    fun loadHiddenFiles() {
        viewModelScope.launch {
            _hiddenLoading.value = true
            _hiddenItems.value = fileEngine.discoverHiddenItems(accessibleRoots())
            _hiddenLoading.value = false
        }
    }

    private fun refreshHiddenFilesIfNeeded() {
        if (_hiddenItems.value.isNotEmpty()) loadHiddenFiles()
    }

    fun setHiddenCategory(cat: HiddenCategory) {
        _hiddenCategory.value = cat
    }

    fun runSearch(
        query: String,
        useRegex: Boolean,
        searchContent: Boolean,
        includeHidden: Boolean,
        category: FileCategory,
        ext: String,
        minSizeMb: String,
        saveQuery: Boolean = false,
    ) {
        viewModelScope.launch {
            val roots = accessibleRoots()
            val minBytes = (minSizeMb.toDoubleOrNull()?.times(1024.0 * 1024.0))?.toLong() ?: 0L
            _searchState.update {
                it.copy(
                    query = query,
                    useRegex = useRegex,
                    searchInContent = searchContent,
                    includeHidden = includeHidden,
                    category = category,
                    extensionFilter = ext,
                    minSizeMb = minSizeMb,
                    isSearching = true,
                    searchedLocations = roots,
                )
            }
            if (query.isNotBlank()) {
                prefsRepo.addSearchQuery(query, save = saveQuery)
            }
            val (results, inaccessible) = fileEngine.searchFiles(
                roots = roots,
                query = query,
                useRegex = useRegex,
                categoryFilter = category,
                includeHidden = includeHidden,
                minSizeBytes = minBytes,
                extensionFilter = ext,
                searchInTextContent = searchContent,
            )
            _searchState.update {
                it.copy(
                    results = results,
                    inaccessibleLocations = inaccessible,
                    isSearching = false,
                )
            }
        }
    }

    fun setAnalyzerScopeRoots(scopePaths: List<String>) {
        val cleaned = scopePaths.filter { it.isNotBlank() && File(it).exists() && File(it).canRead() }.distinct()
        _analyzerScopeRoots.value = cleaned
        runStorageAnalysis(cleaned)
    }

    fun runStorageAnalysis(
        scopePaths: List<String>? = null,
        mode: ScanMode = preferences.value.defaultScanMode,
    ) {
        if (scopePaths != null) {
            _analyzerScopeRoots.value = scopePaths.filter { it.isNotBlank() && File(it).exists() && File(it).canRead() }.distinct()
        }
        activeScanControl?.cancel()
        analysisJob?.cancel()
        val control = com.example.data.engine.ScanControl()
        activeScanControl = control

        val taskId = UUID.randomUUID().toString()
        activeScanTaskId = taskId
        val prefs = preferences.value
        val activeScope = _analyzerScopeRoots.value
        val roots = if (activeScope.isEmpty()) accessibleRoots() else activeScope
        val defaultRoot = activeScope.firstOrNull() ?: defaultAccessibleRoot()

        addTask(
            OperationTask(
                id = taskId,
                title = "${mode.label} Storage Scan",
                type = OperationType.STORAGE_SCAN,
                canPause = mode != ScanMode.QUICK,
                canCancel = true,
            )
        )

        analysisJob = viewModelScope.launch {
            _analysisStatusLabel.value = "${mode.label} scan starting..."
            _scanProgress.value = StorageScanProgress(
                mode = mode,
                state = ScanLifecycleState.SCANNING,
                phase = ScanPhase.STORAGE_DISCOVERY,
                supportsPause = mode != ScanMode.QUICK,
            )
            _analyzerFindings.update { it.copy(isScanning = mode != ScanMode.QUICK, scanMode = mode) }
            try {
                val (finalBreakdown, finalFindings) = analyzerEngine.runUnifiedAnalysis(
                    roots = roots,
                    mode = mode,
                    intensity = prefs.scanIntensity,
                    largeThresholdBytes = prefs.scanLargeThresholdMb.toLong() * 1024L * 1024L,
                    oldAgeDays = prefs.scanOldAgeDays,
                    includeHidden = prefs.scanIncludeHidden,
                    excludedFolders = prefs.scanExcludedFolders,
                    control = control,
                ) { breakdown, findings, progress ->
                    _storageBreakdown.value = breakdown
                    _analyzerFindings.value = findings
                    _scanProgress.value = progress.copy(isMinimized = _scanProgress.value.isMinimized)
                    _analysisStatusLabel.value = when (progress.state) {
                        ScanLifecycleState.PAUSED -> "Paused · ${progress.phase.label}"
                        ScanLifecycleState.CANCELLING -> "Cancelling scan..."
                        ScanLifecycleState.CANCELLED -> "Scan cancelled · Partial results kept"
                        else -> progress.phase.label
                    }
                    updateTask(taskId) { task ->
                        task.copy(
                            status = when (progress.state) {
                                ScanLifecycleState.PAUSED -> OperationStatus.PAUSED
                                ScanLifecycleState.CANCELLED -> OperationStatus.CANCELLED
                                ScanLifecycleState.COMPLETED, ScanLifecycleState.PARTIALLY_COMPLETED -> OperationStatus.COMPLETED
                                ScanLifecycleState.FAILED -> OperationStatus.FAILED
                                else -> OperationStatus.RUNNING
                            },
                            progress = progress.progressFraction ?: task.progress,
                            processedBytes = progress.bytesAnalyzed,
                            totalBytes = breakdown.usedBytes.coerceAtLeast(progress.bytesAnalyzed),
                            currentItem = progress.currentFolder.ifBlank { "${progress.filesDiscovered} files" },
                        )
                    }
                    if (findings.folderSizes.isNotEmpty() && (_xRayPath.value.isEmpty() || _xRayPath.value == defaultRoot || activeScope.isNotEmpty())) {
                        _xRayPath.value = defaultRoot
                        _xRayNodes.value = findings.folderSizes
                    }
                }
                _storageBreakdown.value = finalBreakdown
                _analyzerFindings.value = finalFindings
                _cleanupCandidates.value = analyzerEngine.buildSmartCleanupCandidates(finalFindings)
                updateTask(taskId) {
                    it.copy(
                        status = if (control.cancelled.get()) OperationStatus.CANCELLED else OperationStatus.COMPLETED,
                        progress = if (control.cancelled.get()) it.progress else 1f,
                        completedAt = System.currentTimeMillis(),
                    )
                }
                if (_xRayPath.value.isEmpty() || _xRayPath.value == defaultRoot || activeScope.isNotEmpty()) {
                    _xRayPath.value = defaultRoot
                    _xRayNodes.value = finalFindings.folderSizes
                } else {
                    loadXRayFolder(_xRayPath.value)
                }
                syncWidgetsNow(forceMonitor = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                _scanProgress.update {
                    it.copy(state = ScanLifecycleState.CANCELLED, isMinimized = false)
                }
                _analysisStatusLabel.value = "Scan cancelled"
                updateTask(taskId) { it.copy(status = OperationStatus.CANCELLED, completedAt = System.currentTimeMillis()) }
            } catch (e: Exception) {
                _scanProgress.update {
                    it.copy(state = ScanLifecycleState.FAILED, errorMessage = e.message ?: "Scan failed")
                }
                _analysisStatusLabel.value = "Scan failed: ${e.message ?: "Unknown error"}"
                updateTask(taskId) {
                    it.copy(status = OperationStatus.FAILED, errorMessage = e.message, completedAt = System.currentTimeMillis())
                }
            } finally {
                _analyzerFindings.update { if (it.isScanning) it.copy(isScanning = false) else it }
                if (activeScanControl === control) activeScanControl = null
            }
        }
    }

    fun pauseStorageScan() {
        val ctrl = activeScanControl ?: return
        ctrl.pause()
        _scanProgress.update { it.copy(state = ScanLifecycleState.PAUSED) }
        _analysisStatusLabel.value = "Scan paused"
        activeScanTaskId?.let { id -> updateTask(id) { it.copy(status = OperationStatus.PAUSED) } }
    }

    fun resumeStorageScan() {
        val ctrl = activeScanControl ?: return
        ctrl.resume()
        _scanProgress.update { it.copy(state = ScanLifecycleState.SCANNING) }
        _analysisStatusLabel.value = _scanProgress.value.phase.label
        activeScanTaskId?.let { id -> updateTask(id) { it.copy(status = OperationStatus.RUNNING) } }
    }

    fun cancelStorageScan() {
        val ctrl = activeScanControl
        if (ctrl == null) {
            _analyzerFindings.update { it.copy(isScanning = false) }
            _scanProgress.update { it.copy(state = ScanLifecycleState.CANCELLED) }
            _analysisStatusLabel.value = "Scan cancelled"
            return
        }
        _scanProgress.update { it.copy(state = ScanLifecycleState.CANCELLING) }
        _analysisStatusLabel.value = "Cancelling scan..."
        ctrl.cancel()
        analysisJob?.cancel()
    }

    fun toggleMinimizeStorageScan() {
        _scanProgress.update { it.copy(isMinimized = !it.isMinimized) }
    }

    fun clearAnalyzerCache() {
        cancelStorageScan()
        _analyzerFindings.value = AnalyzerFindings()
        _cleanupCandidates.value = emptyList()
        _scanProgress.value = StorageScanProgress()
        _analysisStatusLabel.value = "Cache cleared · Ready to scan"
        syncWidgetsNow()
    }

    fun markAnalyzerCacheStale() {
        if (_analyzerFindings.value.lastScannedAt > 0L) {
            _analyzerFindings.update { it.copy(isPartial = true) }
        }
    }

    fun loadXRayFolder(path: String) {
        viewModelScope.launch {
            _xRayPath.value = path
            _xRayNodes.value = analyzerEngine.inspectFolderChildrenSizes(path)
        }
    }

    fun toggleCleanupCandidate(path: String) {
        _cleanupCandidates.update { list ->
            list.map { if (it.item.path == path) it.copy(selected = !it.selected) else it }
        }
    }

    fun executeSmartCleanup() {
        val selected = _cleanupCandidates.value.filter { it.selected }.map { it.item.path }
        if (selected.isEmpty()) {
            _statusMessage.value = "No cleanup items selected"
            return
        }
        viewModelScope.launch {
            fileEngine.deleteItems(selected, moveToRecycleBin = false).fold(
                onSuccess = { count ->
                    _statusMessage.value = "Cleaned $count item(s)"
                    runStorageAnalysis()
                },
                onFailure = { _statusMessage.value = it.message ?: "Cleanup failed" },
            )
        }
    }

    // Archive operations
    fun openArchive(path: String, password: String? = null) {
        viewModelScope.launch {
            prefsRepo.addRecentArchive(path)
            _archiveState.update { it.copy(activeArchivePath = path, isLoading = true, error = null, selectedEntries = emptySet()) }
            archiveEngine.listEntries(path, password).fold(
                onSuccess = { entries ->
                    _archiveState.update {
                        it.copy(entries = entries, isLoading = false, passwordPromptRequired = false)
                    }
                },
                onFailure = { e ->
                    val needsPw = e.message?.contains("password", ignoreCase = true) == true
                    _archiveState.update {
                        it.copy(
                            entries = emptyList(),
                            isLoading = false,
                            error = e.message ?: "Failed to read archive",
                            passwordPromptRequired = needsPw,
                        )
                    }
                },
            )
        }
    }

    fun toggleArchiveEntrySelection(name: String) {
        _archiveState.update { state ->
            val next = if (name in state.selectedEntries) state.selectedEntries - name else state.selectedEntries + name
            state.copy(selectedEntries = next)
        }
    }

    fun createArchive(
        sourcePaths: List<String>,
        destinationDir: String,
        archiveName: String,
        format: ArchiveFormat,
        level: CompressionLevel,
        password: String?,
        splitMb: Long?,
    ) {
        val cleanName = archiveName.trim().ifEmpty { "archive_${System.currentTimeMillis()}" }
        val fullName = if (cleanName.endsWith(".${format.extension}", ignoreCase = true)) cleanName else "$cleanName.${format.extension}"
        val destFile = File(destinationDir, fullName)
        val taskId = UUID.randomUUID().toString()
        val cancelFlag = AtomicBoolean(false)
        val pauseFlag = AtomicBoolean(false)
        taskCancelFlags[taskId] = cancelFlag
        taskPauseFlags[taskId] = pauseFlag

        addTask(
            OperationTask(
                id = taskId,
                title = "Compress $fullName",
                type = OperationType.ARCHIVE_CREATE,
                canPause = true,
                canCancel = true,
            )
        )

        val job = viewModelScope.launch {
            val res = archiveEngine.createArchive(
                sourcePaths = sourcePaths,
                destinationFile = destFile,
                format = format,
                compressionLevel = level,
                password = password,
                splitSizeBytes = splitMb?.let { it * 1024L * 1024L },
                cancelFlag = cancelFlag,
                pauseFlag = pauseFlag,
            ) { prog ->
                updateTask(taskId) {
                    it.copy(
                        progress = if (prog.totalBytes > 0) prog.processedBytes.toFloat() / prog.totalBytes else 0f,
                        processedBytes = prog.processedBytes,
                        totalBytes = prog.totalBytes,
                        currentItem = prog.currentFile,
                        speedBytesPerSec = prog.speedBytesPerSec,
                        etaSeconds = prog.etaSeconds,
                    )
                }
            }
            res.fold(
                onSuccess = { outFile ->
                    prefsRepo.addRecentArchive(outFile.absolutePath)
                    updateTask(taskId) {
                        it.copy(status = OperationStatus.COMPLETED, progress = 1f, completedAt = System.currentTimeMillis())
                    }
                    _statusMessage.value = "Archive created: ${outFile.name}"
                    loadActiveTab()
                },
                onFailure = { e ->
                    val status = if (cancelFlag.get()) OperationStatus.CANCELLED else OperationStatus.FAILED
                    updateTask(taskId) {
                        it.copy(status = status, errorMessage = e.message, completedAt = System.currentTimeMillis())
                    }
                    _statusMessage.value = e.message ?: "Archive creation failed"
                },
            )
        }
        taskJobs[taskId] = job
    }

    fun extractArchive(
        archivePath: String,
        destinationDir: String,
        password: String?,
        selectedEntryNames: Set<String>? = null,
    ) {
        val archiveFile = File(archivePath)
        val taskId = UUID.randomUUID().toString()
        val cancelFlag = AtomicBoolean(false)
        val pauseFlag = AtomicBoolean(false)
        taskCancelFlags[taskId] = cancelFlag
        taskPauseFlags[taskId] = pauseFlag

        addTask(
            OperationTask(
                id = taskId,
                title = "Extract ${archiveFile.name}",
                type = OperationType.ARCHIVE_EXTRACT,
                canPause = true,
                canCancel = true,
            )
        )

        val job = viewModelScope.launch {
            val res = archiveEngine.extractArchive(
                archiveFile = archiveFile,
                destinationDir = File(destinationDir),
                password = password,
                selectedEntryNames = selectedEntryNames,
                cancelFlag = cancelFlag,
                pauseFlag = pauseFlag,
            ) { prog ->
                updateTask(taskId) {
                    it.copy(
                        progress = if (prog.totalBytes > 0) prog.processedBytes.toFloat() / prog.totalBytes else 0f,
                        processedBytes = prog.processedBytes,
                        totalBytes = prog.totalBytes,
                        currentItem = prog.currentFile,
                        speedBytesPerSec = prog.speedBytesPerSec,
                        etaSeconds = prog.etaSeconds,
                    )
                }
            }
            res.fold(
                onSuccess = { outDir ->
                    updateTask(taskId) {
                        it.copy(status = OperationStatus.COMPLETED, progress = 1f, completedAt = System.currentTimeMillis())
                    }
                    _statusMessage.value = "Extracted to ${outDir.name}"
                    loadActiveTab()
                },
                onFailure = { e ->
                    val status = if (cancelFlag.get()) OperationStatus.CANCELLED else OperationStatus.FAILED
                    updateTask(taskId) {
                        it.copy(status = status, errorMessage = e.message, completedAt = System.currentTimeMillis())
                    }
                    _statusMessage.value = e.message ?: "Extraction failed"
                },
            )
        }
        taskJobs[taskId] = job
    }

    fun testArchiveIntegrity(path: String, password: String? = null) {
        viewModelScope.launch {
            archiveEngine.testIntegrity(File(path), password).fold(
                onSuccess = { msg -> _archiveState.update { it.copy(message = msg) }; _statusMessage.value = msg },
                onFailure = { e -> _statusMessage.value = e.message ?: "Integrity check failed" },
            )
        }
    }

    fun removeZipEntry(archivePath: String, entryName: String, password: String? = null) {
        viewModelScope.launch {
            archiveEngine.removeZipEntry(File(archivePath), entryName, password).fold(
                onSuccess = {
                    _statusMessage.value = "Removed $entryName"
                    openArchive(archivePath, password)
                },
                onFailure = { _statusMessage.value = it.message ?: "Failed to remove entry" },
            )
        }
    }

    // Vault Operations
    private fun clearInMemoryDek() {
        activeVaultDek?.let { java.util.Arrays.fill(it, 0.toByte()) }
        activeVaultDek = null
    }

    private fun currentVaultSpace(): VaultSpace? = when (_vaultState.value.sessionType) {
        VaultSessionType.GENUINE -> VaultSpace.GENUINE
        VaultSessionType.DECOY -> VaultSpace.DECOY
        VaultSessionType.LOCKED -> null
    }

    fun setupPrimaryVault(secret: String, method: VaultAuthMethod) {
        if (secret.length < 4) {
            _vaultState.update { it.copy(errorMessage = "Enter at least 4 digits, characters, or pattern nodes") }
            return
        }
        viewModelScope.launch {
            runCatching {
                val prefs = prefsRepo.preferencesFlow.first()
                vaultEngine.initializePrimaryVault(secret, method, enableBiometric = prefs.vaultBiometricEnabled).fold(
                    onSuccess = { (hash, salt, dek) ->
                        prefsRepo.saveVaultCredentials(hash, salt, method.name)
                        clearInMemoryDek()
                        activeVaultDek = dek
                        _vaultState.value = VaultUiState(
                            isSetupComplete = true,
                            isUnlocked = true,
                            sessionType = VaultSessionType.GENUINE,
                            items = emptyList(),
                            folders = listOf("Root"),
                            currentFolder = "Root",
                            lastUnlockedAt = System.currentTimeMillis(),
                        )
                        _statusMessage.value = "Private Vault initialized with AES-256-GCM"
                    },
                    onFailure = { e ->
                        _vaultState.update { it.copy(errorMessage = e.message ?: "Vault initialization failed") }
                    },
                )
            }.onFailure { e ->
                _vaultState.update { it.copy(errorMessage = e.message ?: "Vault initialization failed") }
            }
        }
    }

    fun unlockVaultWithCredential(secret: String) {
        viewModelScope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                val prefs = prefsRepo.preferencesFlow.first()
                if (prefs.vaultLockoutUntilMillis > now) {
                    val remSec = ((prefs.vaultLockoutUntilMillis - now) / 1000L).coerceAtLeast(1L)
                    _vaultState.update { it.copy(errorMessage = "Too many failed attempts. Wait ${remSec}s.") }
                    return@launch
                }
                if (!vaultEngine.isAnyVaultConfigured(prefs.vaultPinHash)) {
                    val method = runCatching { VaultAuthMethod.valueOf(prefs.vaultPrimaryAuthMethod) }
                        .getOrDefault(VaultAuthMethod.PIN)
                    setupPrimaryVault(secret, method)
                    return@launch
                }

                when (val outcome = vaultEngine.verifyAndUnlock(secret, prefs.vaultPinHash, prefs.vaultSalt)) {
                    is VaultUnlockOutcome.Genuine -> {
                        prefsRepo.setVaultFailedState(0, 0L)
                        if (prefs.vaultBiometricEnabled) {
                            withContext(Dispatchers.IO) {
                                vaultEngine.enableBiometricForGenuine(outcome.dek)
                            }
                        }
                        clearInMemoryDek()
                        activeVaultDek = outcome.dek
                        _vaultState.value = VaultUiState(
                            isSetupComplete = true,
                            isUnlocked = true,
                            sessionType = VaultSessionType.GENUINE,
                            items = outcome.snapshot.items,
                            folders = outcome.snapshot.folders,
                            currentFolder = "Root",
                            lastUnlockedAt = System.currentTimeMillis(),
                        )
                    }
                    is VaultUnlockOutcome.Decoy -> {
                        prefsRepo.setVaultFailedState(0, 0L)
                        if (outcome.genuineWasDestroyed) {
                            prefsRepo.clearPrimaryVaultMarker()
                            prefsRepo.updateBoolean("vault_biometric", false)
                            prefsRepo.scrubPathsFromRecentFiles(outcome.scrubbedPaths)
                        }
                        clearInMemoryDek()
                        activeVaultDek = outcome.dek
                        _ownerDuressConfig.value = null
                        _ownerDecoySnapshot.value = null
                        _vaultState.value = VaultUiState(
                            isSetupComplete = true,
                            isUnlocked = true,
                            sessionType = VaultSessionType.DECOY,
                            items = outcome.snapshot.items,
                            folders = outcome.snapshot.folders,
                            currentFolder = "Root",
                            lastUnlockedAt = System.currentTimeMillis(),
                        )
                    }
                    is VaultUnlockOutcome.EmptyAfterDestruction -> {
                        prefsRepo.saveVaultCredentials(outcome.freshHash, outcome.freshSalt, prefs.vaultPrimaryAuthMethod)
                        prefsRepo.updateBoolean("vault_biometric", false)
                        prefsRepo.scrubPathsFromRecentFiles(outcome.scrubbedPaths)
                        clearInMemoryDek()
                        activeVaultDek = outcome.freshDek
                        _ownerDuressConfig.value = null
                        _ownerDecoySnapshot.value = null
                        _vaultState.value = VaultUiState(
                            isSetupComplete = true,
                            isUnlocked = true,
                            sessionType = VaultSessionType.GENUINE,
                            items = emptyList(),
                            folders = listOf("Root"),
                            currentFolder = "Root",
                            lastUnlockedAt = System.currentTimeMillis(),
                        )
                    }
                    VaultUnlockOutcome.NotInitialized -> {
                        val method = runCatching { VaultAuthMethod.valueOf(prefs.vaultPrimaryAuthMethod) }
                            .getOrDefault(VaultAuthMethod.PIN)
                        setupPrimaryVault(secret, method)
                    }
                    VaultUnlockOutcome.InvalidCredential -> {
                        val fails = prefs.vaultFailedAttempts + 1
                        val lockoutMs = when {
                            fails >= 10 -> 300_000L
                            fails >= 8 -> 60_000L
                            fails >= 5 -> 30_000L
                            else -> 0L
                        }
                        val until = if (lockoutMs > 0L) System.currentTimeMillis() + lockoutMs else 0L
                        prefsRepo.setVaultFailedState(fails, until)
                        val msg = if (lockoutMs > 0L) {
                            "Incorrect credential · Locked for ${lockoutMs / 1000L}s"
                        } else {
                            "Incorrect credential (attempt $fails)"
                        }
                        _vaultState.update {
                            it.copy(
                                failedAttempts = fails,
                                lockoutUntilMillis = until,
                                errorMessage = msg,
                                failedAuthShakeTick = it.failedAuthShakeTick + 1,
                            )
                        }
                    }
                }
            }.onFailure { e ->
                _vaultState.update { it.copy(errorMessage = e.message ?: "Unable to unlock vault") }
            }
        }
    }

    fun unlockVaultViaBiometric() {
        viewModelScope.launch {
            runCatching {
                val prefs = prefsRepo.preferencesFlow.first()
                if (prefs.vaultPinHash.isNullOrEmpty()) {
                    _vaultState.update { it.copy(errorMessage = "Enter credential to unlock vault") }
                    return@launch
                }
                vaultEngine.unlockGenuineWithBiometric().fold(
                    onSuccess = { (dek, snap) ->
                        prefsRepo.setVaultFailedState(0, 0L)
                        clearInMemoryDek()
                        activeVaultDek = dek
                        _vaultState.value = VaultUiState(
                            isSetupComplete = true,
                            isUnlocked = true,
                            sessionType = VaultSessionType.GENUINE,
                            items = snap.items,
                            folders = snap.folders,
                            currentFolder = "Root",
                            lastUnlockedAt = System.currentTimeMillis(),
                        )
                    },
                    onFailure = { e ->
                        _vaultState.update { it.copy(errorMessage = e.message ?: "Enter credential to unlock") }
                    },
                )
            }.onFailure { e ->
                _vaultState.update { it.copy(errorMessage = e.message ?: "Biometric unlock failed") }
            }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val dek = activeVaultDek
            withContext(Dispatchers.IO) {
                runCatching {
                    if (enabled && _vaultState.value.sessionType == VaultSessionType.GENUINE && dek != null) {
                        vaultEngine.enableBiometricForGenuine(dek)
                    } else if (!enabled && _vaultState.value.sessionType == VaultSessionType.GENUINE) {
                        vaultEngine.disableBiometricForGenuine()
                    }
                }
            }
            prefsRepo.updateBoolean("vault_biometric", enabled)
        }
    }

    fun changePrimaryVaultCredential(
        currentSecret: String,
        newSecret: String,
        newMethod: VaultAuthMethod,
        onResult: (Result<Unit>) -> Unit,
    ) {
        val state = _vaultState.value
        val dek = activeVaultDek
        if (!state.isUnlocked || dek == null || state.sessionType != VaultSessionType.GENUINE) {
            onResult(Result.failure(IllegalStateException("Primary vault session required")))
            return
        }
        viewModelScope.launch {
            runCatching {
                val prefs = prefsRepo.preferencesFlow.first()
                vaultEngine.changePrimaryCredential(
                    currentSecret = currentSecret,
                    activeDek = dek,
                    prefsPrimaryHash = prefs.vaultPinHash,
                    prefsPrimarySalt = prefs.vaultSalt,
                    newSecret = newSecret,
                    enableBiometric = prefs.vaultBiometricEnabled,
                ).fold(
                    onSuccess = { (newHash, newSalt) ->
                        prefsRepo.saveVaultCredentials(newHash, newSalt, newMethod.name)
                        _statusMessage.value = "Primary vault credential updated"
                        onResult(Result.success(Unit))
                    },
                    onFailure = { onResult(Result.failure(it)) },
                )
            }.onFailure { onResult(Result.failure(it)) }
        }
    }

    fun lockVault() {
        clearInMemoryDek()
        _ownerDuressConfig.value = null
        _ownerDecoySnapshot.value = null
        _duressSimulationLog.value = emptyList()
        _vaultState.update {
            it.copy(
                isUnlocked = false,
                sessionType = VaultSessionType.LOCKED,
                items = emptyList(),
                folders = listOf("Root"),
                currentFolder = "Root",
                selectedIds = emptySet(),
                searchQuery = "",
                errorMessage = null,
                ownerVerifiedForSecurity = false,
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { vaultEngine.wipePreviewCache() }
        }
    }

    fun setSuppressNextBackgroundLock(suppress: Boolean) {
        suppressNextBackgroundLock = suppress
    }

    fun onAppBackgrounded() {
        if (preferences.value.vaultSensitivePreviewProtection) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { vaultEngine.wipePreviewCache() }
            }
        }
        if (suppressNextBackgroundLock) {
            suppressNextBackgroundLock = false
            return
        }
        if (preferences.value.vaultLockOnBackground && _vaultState.value.isUnlocked) {
            lockVault()
        }
    }

    fun checkVaultAutoLock() {
        val state = _vaultState.value
        val timeoutMs = preferences.value.vaultAutoLockSeconds * 1000L
        if (state.isUnlocked && timeoutMs > 0 && System.currentTimeMillis() - state.lastUnlockedAt > timeoutMs) {
            lockVault()
        }
    }

    fun setVaultCategoryFilter(category: FileCategory) {
        _vaultState.update { it.copy(selectedCategory = category, lastUnlockedAt = System.currentTimeMillis()) }
    }

    fun setVaultSearchQuery(query: String) {
        _vaultState.update { it.copy(searchQuery = query, lastUnlockedAt = System.currentTimeMillis()) }
    }

    fun setVaultFolder(folder: String) {
        _vaultState.update { it.copy(currentFolder = folder, selectedIds = emptySet(), lastUnlockedAt = System.currentTimeMillis()) }
    }

    fun toggleVaultItemSelection(id: String) {
        _vaultState.update { cur ->
            val next = if (id in cur.selectedIds) cur.selectedIds - id else cur.selectedIds + id
            cur.copy(selectedIds = next, lastUnlockedAt = System.currentTimeMillis())
        }
    }

    fun clearVaultSelection() {
        _vaultState.update { it.copy(selectedIds = emptySet()) }
    }

    fun selectAllVisibleVaultItems(visibleIds: List<String>) {
        _vaultState.update { it.copy(selectedIds = visibleIds.toSet()) }
    }

    fun createVaultFolder(folderName: String) {
        val space = currentVaultSpace() ?: return
        val dek = activeVaultDek ?: return
        viewModelScope.launch {
            val snap = vaultEngine.createVaultFolder(space, dek, folderName)
            _vaultState.update {
                it.copy(folders = snap.folders, currentFolder = folderName.trim().ifEmpty { it.currentFolder }, lastUnlockedAt = System.currentTimeMillis())
            }
        }
    }

    fun moveSelectedVaultItemsToFolder(targetFolder: String) {
        val space = currentVaultSpace() ?: return
        val dek = activeVaultDek ?: return
        val ids = _vaultState.value.selectedIds
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val snap = vaultEngine.moveItemsToFolder(space, dek, ids, targetFolder)
            _vaultState.update {
                it.copy(items = snap.items, folders = snap.folders, selectedIds = emptySet(), lastUnlockedAt = System.currentTimeMillis())
            }
        }
    }

    fun importToVault(paths: List<String>, deleteOriginal: Boolean) {
        val state = _vaultState.value
        val space = currentVaultSpace()
        val dek = activeVaultDek
        if (!state.isUnlocked || space == null || dek == null) {
            _statusMessage.value = "Unlock the Private Vault first"
            return
        }
        viewModelScope.launch {
            _vaultState.update { it.copy(isProcessing = true, lastUnlockedAt = System.currentTimeMillis()) }
            var success = 0
            for (p in paths) {
                val f = File(p)
                if (f.isFile) {
                    val res = vaultEngine.importAndEncryptWithDek(space, f, dek, deleteOriginal, state.currentFolder)
                    if (res.isSuccess) success++
                }
            }
            val snap = vaultEngine.getSnapshot(space, dek)
            _vaultState.update {
                it.copy(items = snap.items, folders = snap.folders, isProcessing = false, lastUnlockedAt = System.currentTimeMillis())
            }
            _statusMessage.value = "Encrypted $success file(s) in Private Vault"
            if (deleteOriginal) loadActiveTab()
        }
    }

    fun importFolderToVault(folderPath: String, deleteOriginal: Boolean) {
        val state = _vaultState.value
        val space = currentVaultSpace()
        val dek = activeVaultDek
        if (!state.isUnlocked || space == null || dek == null) {
            _statusMessage.value = "Unlock the Private Vault first"
            return
        }
        val dir = File(folderPath)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) {
            _statusMessage.value = "Selected folder is not readable"
            return
        }
        viewModelScope.launch {
            _vaultState.update { it.copy(isProcessing = true, lastUnlockedAt = System.currentTimeMillis()) }
            val targetFolder = dir.name.ifBlank { state.currentFolder }
            vaultEngine.createVaultFolder(space, dek, targetFolder)
            var success = 0
            val files = withContext(Dispatchers.IO) {
                dir.walkTopDown().filter { it.isFile && it.canRead() }.toList()
            }
            for (f in files) {
                val res = vaultEngine.importAndEncryptWithDek(space, f, dek, deleteOriginal, targetFolder)
                if (res.isSuccess) success++
            }
            if (deleteOriginal && success == files.size) {
                withContext(Dispatchers.IO) { dir.deleteRecursively() }
            }
            val snap = vaultEngine.getSnapshot(space, dek)
            _vaultState.update {
                it.copy(
                    items = snap.items,
                    folders = snap.folders,
                    currentFolder = targetFolder,
                    isProcessing = false,
                    lastUnlockedAt = System.currentTimeMillis(),
                )
            }
            _statusMessage.value = "Encrypted $success file(s) from '${dir.name}' into Private Vault"
            if (deleteOriginal) loadActiveTab()
        }
    }

    suspend fun decryptVaultPreviewFile(item: VaultItem): Result<File> {
        val space = currentVaultSpace() ?: return Result.failure(IllegalStateException("Vault locked"))
        val dek = activeVaultDek ?: return Result.failure(IllegalStateException("Vault locked"))
        _vaultState.update { it.copy(lastUnlockedAt = System.currentTimeMillis()) }
        return vaultEngine.decryptForPreviewWithDek(space, item, dek)
    }

    fun exportFromVault(item: VaultItem, destinationDir: String) {
        val space = currentVaultSpace() ?: return
        val dek = activeVaultDek ?: return
        viewModelScope.launch {
            val out = File(destinationDir, item.originalName)
            vaultEngine.decryptToFileWithDek(space, item, dek, out).fold(
                onSuccess = {
                    _statusMessage.value = "Decrypted & exported to ${out.name}"
                    loadActiveTab()
                },
                onFailure = { _statusMessage.value = it.message ?: "Export failed" },
            )
        }
    }

    fun exportSelectedFromVault(destinationDir: String) {
        val space = currentVaultSpace() ?: return
        val dek = activeVaultDek ?: return
        val selected = _vaultState.value.items.filter { it.id in _vaultState.value.selectedIds }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            var count = 0
            selected.forEach { item ->
                val out = File(destinationDir, item.originalName)
                if (vaultEngine.decryptToFileWithDek(space, item, dek, out).isSuccess) count++
            }
            _vaultState.update { it.copy(selectedIds = emptySet()) }
            _statusMessage.value = "Exported $count item(s)"
            loadActiveTab()
        }
    }

    fun deleteFromVault(item: VaultItem) {
        val space = currentVaultSpace() ?: return
        val dek = activeVaultDek ?: return
        viewModelScope.launch {
            vaultEngine.secureDeleteVaultItem(space, dek, item).fold(
                onSuccess = {
                    val snap = vaultEngine.getSnapshot(space, dek)
                    _vaultState.update { it.copy(items = snap.items, folders = snap.folders, selectedIds = it.selectedIds - item.id) }
                    _statusMessage.value = "Securely removed from Vault"
                },
                onFailure = { _statusMessage.value = it.message ?: "Delete failed" },
            )
        }
    }

    fun deleteSelectedFromVault() {
        val space = currentVaultSpace() ?: return
        val dek = activeVaultDek ?: return
        val selected = _vaultState.value.items.filter { it.id in _vaultState.value.selectedIds }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            selected.forEach { vaultEngine.secureDeleteVaultItem(space, dek, it) }
            val snap = vaultEngine.getSnapshot(space, dek)
            _vaultState.update { it.copy(items = snap.items, folders = snap.folders, selectedIds = emptySet()) }
            _statusMessage.value = "Securely removed ${selected.size} item(s)"
        }
    }

    fun exportVaultBackup() {
        val space = currentVaultSpace() ?: return
        viewModelScope.launch {
            val out = File(defaultAccessibleRoot(), "FileNode_Vault_Backup_${System.currentTimeMillis()}.zip")
            vaultEngine.exportEncryptedBackupZip(space, out).fold(
                onSuccess = { _statusMessage.value = "Encrypted vault backup saved to ${it.name}" },
                onFailure = { _statusMessage.value = it.message ?: "Backup failed" },
            )
        }
    }

    // --- Concealed Owner-Only Security Configuration (Strictly Genuine Session Only) ---

    fun verifyOwnerForSecuritySettings(credential: String, onResult: (Boolean) -> Unit) {
        if (_vaultState.value.sessionType != VaultSessionType.GENUINE) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            runCatching {
                val prefs = prefsRepo.preferencesFlow.first()
                val ok = vaultEngine.verifyOwnerCredential(credential, prefs.vaultPinHash, prefs.vaultSalt)
                if (ok) {
                    val cfg = vaultEngine.getDuressConfigState()
                    val decoySnap = runCatching { vaultEngine.getOwnerDecoySnapshot() }
                        .getOrDefault(VaultSnapshot())
                    _ownerDuressConfig.value = cfg.copy(
                        decoyItemCount = decoySnap.items.size,
                        decoyFolderCount = decoySnap.folders.size,
                    )
                    _ownerDecoySnapshot.value = decoySnap
                    _vaultState.update { it.copy(ownerVerifiedForSecurity = true) }
                }
                ok
            }.fold(
                onSuccess = { ok -> onResult(ok) },
                onFailure = { onResult(false) },
            )
        }
    }

    fun closeConcealedSecuritySettings() {
        _vaultState.update { it.copy(ownerVerifiedForSecurity = false) }
        _ownerDuressConfig.value = null
        _ownerDecoySnapshot.value = null
        _duressSimulationLog.value = emptyList()
    }

    fun saveDuressConfiguration(
        enabled: Boolean,
        mode: DuressMode,
        newSecondarySecret: String?,
        secondaryMethod: VaultAuthMethod,
        destructionAcknowledged: Boolean,
        onResult: (Result<DuressConfigState>) -> Unit,
    ) {
        if (_vaultState.value.sessionType != VaultSessionType.GENUINE || !_vaultState.value.ownerVerifiedForSecurity) {
            onResult(Result.failure(SecurityException("Owner verification required")))
            return
        }
        viewModelScope.launch {
            runCatching {
                val prefs = prefsRepo.preferencesFlow.first()
                val res = vaultEngine.configureDuressProtection(
                    enabled = enabled,
                    mode = mode,
                    newSecondarySecret = newSecondarySecret,
                    secondaryMethod = secondaryMethod,
                    destructionAcknowledged = destructionAcknowledged,
                    prefsPrimaryHash = prefs.vaultPinHash,
                    prefsPrimarySalt = prefs.vaultSalt,
                )
                res.onSuccess { cfg ->
                    val decoySnap = runCatching { vaultEngine.getOwnerDecoySnapshot() }
                        .getOrDefault(VaultSnapshot())
                    _ownerDuressConfig.value = cfg.copy(
                        decoyItemCount = decoySnap.items.size,
                        decoyFolderCount = decoySnap.folders.size,
                    )
                    _ownerDecoySnapshot.value = decoySnap
                }
                res
            }.fold(
                onSuccess = { res -> onResult(res) },
                onFailure = { e -> onResult(Result.failure(e)) },
            )
        }
    }

    fun saveOwnerAdminPassword(
        newAdminSecret: String?,
        method: VaultAuthMethod,
        onResult: (Result<DuressConfigState>) -> Unit,
    ) {
        if (_vaultState.value.sessionType != VaultSessionType.GENUINE || !_vaultState.value.ownerVerifiedForSecurity) {
            onResult(Result.failure(SecurityException("Owner verification required")))
            return
        }
        viewModelScope.launch {
            runCatching {
                val prefs = prefsRepo.preferencesFlow.first()
                val res = vaultEngine.setAdminCredential(
                    newAdminSecret = newAdminSecret,
                    method = method,
                    prefsPrimaryHash = prefs.vaultPinHash,
                    prefsPrimarySalt = prefs.vaultSalt,
                )
                res.onSuccess { cfg -> _ownerDuressConfig.value = cfg }
                res
            }.fold(
                onSuccess = { res -> onResult(res) },
                onFailure = { e -> onResult(Result.failure(e)) },
            )
        }
    }

    fun resetAdvancedVaultProtection(onDone: () -> Unit) {
        if (_vaultState.value.sessionType != VaultSessionType.GENUINE || !_vaultState.value.ownerVerifiedForSecurity) return
        viewModelScope.launch {
            vaultEngine.disableAndResetDuressProtection()
            _ownerDuressConfig.value = vaultEngine.getDuressConfigState()
            _ownerDecoySnapshot.value = VaultSnapshot()
            _duressSimulationLog.value = emptyList()
            _statusMessage.value = "Secondary protection reset"
            onDone()
        }
    }

    fun resetEntireVaultForFreshSetup() {
        viewModelScope.launch {
            clearInMemoryDek()
            vaultEngine.resetAllVaultData()
            prefsRepo.clearPrimaryVaultMarker()
            prefsRepo.updateBoolean("vault_biometric", false)
            _ownerDuressConfig.value = null
            _ownerDecoySnapshot.value = null
            _duressSimulationLog.value = emptyList()
            _vaultState.value = VaultUiState(
                isSetupComplete = false,
                isUnlocked = false,
                sessionType = VaultSessionType.LOCKED,
            )
            _statusMessage.value = "Private Vault reset · Set a new credential to start fresh"
        }
    }

    fun createDecoyFolderFromOwnerConsole(folderName: String) {
        if (_vaultState.value.sessionType != VaultSessionType.GENUINE || !_vaultState.value.ownerVerifiedForSecurity) return
        viewModelScope.launch {
            val snap = vaultEngine.ownerCreateDecoyFolder(folderName)
            _ownerDecoySnapshot.value = snap
            _ownerDuressConfig.update { it?.copy(decoyItemCount = snap.items.size, decoyFolderCount = snap.folders.size) }
        }
    }

    fun createDecoyNoteFromOwnerConsole(title: String, content: String, folderName: String) {
        if (_vaultState.value.sessionType != VaultSessionType.GENUINE || !_vaultState.value.ownerVerifiedForSecurity) return
        viewModelScope.launch {
            vaultEngine.ownerCreateDecoyNote(title, content, folderName).onSuccess {
                val snap = vaultEngine.getOwnerDecoySnapshot()
                _ownerDecoySnapshot.value = snap
                _ownerDuressConfig.update { it?.copy(decoyItemCount = snap.items.size, decoyFolderCount = snap.folders.size) }
            }
        }
    }

    fun importFileToDecoyFromOwnerConsole(file: File, deleteOriginal: Boolean, folderName: String) {
        if (_vaultState.value.sessionType != VaultSessionType.GENUINE || !_vaultState.value.ownerVerifiedForSecurity) return
        viewModelScope.launch {
            vaultEngine.ownerImportToDecoy(file, deleteOriginal, folderName).onSuccess {
                val snap = vaultEngine.getOwnerDecoySnapshot()
                _ownerDecoySnapshot.value = snap
                _ownerDuressConfig.update { it?.copy(decoyItemCount = snap.items.size, decoyFolderCount = snap.folders.size) }
                _statusMessage.value = "Added file to decoy vault"
            }
        }
    }

    fun deleteDecoyItemFromOwnerConsole(item: VaultItem) {
        if (_vaultState.value.sessionType != VaultSessionType.GENUINE || !_vaultState.value.ownerVerifiedForSecurity) return
        viewModelScope.launch {
            val snap = vaultEngine.ownerDeleteDecoyItem(item)
            _ownerDecoySnapshot.value = snap
            _ownerDuressConfig.update { it?.copy(decoyItemCount = snap.items.size, decoyFolderCount = snap.folders.size) }
        }
    }

    fun runDuressSimulationTest(mode: DuressMode) {
        if (_vaultState.value.sessionType != VaultSessionType.GENUINE || !_vaultState.value.ownerVerifiedForSecurity) return
        viewModelScope.launch {
            _duressSimulationLog.value = vaultEngine.runDuressSimulationTest(mode)
        }
    }

    // Apps & Network
    fun loadAppsAndApks() {
        viewModelScope.launch {
            _appsLoading.value = true
            _installedApps.value = appNetEngine.getInstalledLauncherApps()
            _downloadedApks.value = appNetEngine.scanDownloadedApks(accessibleRoots())
            _appsLoading.value = false
        }
    }

    fun exportAppApk(app: InstalledAppInfo) {
        viewModelScope.launch {
            val dir = File(defaultAccessibleRoot(), "FileNode_APKs")
            appNetEngine.exportApk(app, dir).fold(
                onSuccess = { _statusMessage.value = "Exported APK to ${it.absolutePath}" },
                onFailure = { _statusMessage.value = it.message ?: "APK export failed" },
            )
        }
    }

    fun toggleNetworkShare(dirPath: String) {
        if (shareStatus.value.isRunning) {
            appNetEngine.stopLocalHttpShare()
        } else {
            appNetEngine.startLocalHttpShare(dirPath).onFailure {
                _statusMessage.value = it.message ?: "Unable to start local share"
            }
        }
    }

    // Batch Rename & Smart Rules & Workspaces
    fun previewBatchRename(
        items: List<FileNodeItem>,
        mode: BatchRenameMode,
        paramA: String,
        paramB: String,
        startNum: Int,
    ): List<BatchRenamePreviewItem> = fileEngine.previewBatchRename(items, mode, paramA, paramB, startNum)

    fun applyBatchRename(previews: List<BatchRenamePreviewItem>) {
        viewModelScope.launch {
            fileEngine.applyBatchRename(previews).fold(
                onSuccess = { count ->
                    _statusMessage.value = "Renamed $count item(s)"
                    loadActiveTab()
                },
                onFailure = { _statusMessage.value = it.message ?: "Batch rename failed" },
            )
        }
    }

    fun saveCurrentWorkspace(name: String, dualPanel: Boolean) {
        viewModelScope.launch {
            val current = preferences.value.workspaces.toMutableList()
            current.add(
                0,
                SavedWorkspace(
                    id = UUID.randomUUID().toString(),
                    name = name.ifBlank { "Workspace ${current.size + 1}" },
                    tabPaths = _tabs.value.map { it.path },
                    dualPanelEnabled = dualPanel,
                    savedAt = System.currentTimeMillis(),
                )
            )
            prefsRepo.saveWorkspaces(current)
            _statusMessage.value = "Workspace saved"
        }
    }

    fun restoreWorkspace(ws: SavedWorkspace) {
        _tabs.value = ws.tabPaths.map { p ->
            ExplorerTabState(path = p, title = File(p).name.ifEmpty { "Storage" })
        }.ifEmpty {
            listOf(ExplorerTabState(path = defaultAccessibleRoot(), title = "Storage"))
        }
        _activeTabIndex.value = 0
        loadActiveTab()
        _statusMessage.value = "Restored workspace '${ws.name}'"
    }

    fun addSmartRule(rule: SmartRule) {
        viewModelScope.launch {
            val updated = listOf(rule) + preferences.value.smartRules
            prefsRepo.saveSmartRules(updated)
            _statusMessage.value = "Rule '${rule.name}' saved"
        }
    }

    fun deleteSmartRule(ruleId: String) {
        viewModelScope.launch {
            prefsRepo.saveSmartRules(preferences.value.smartRules.filterNot { it.id == ruleId })
        }
    }

    fun previewSmartRuleMatches(rule: SmartRule): List<FileNodeItem> {
        val src = File(rule.sourcePath)
        if (!src.exists() || !src.canRead()) return emptyList()
        val extFilter = rule.extensionFilter.trim().removePrefix(".").lowercase()
        return src.listFiles()?.mapNotNull { f ->
            if (!f.isFile) return@mapNotNull null
            val item = with(fileEngine) { f.toFileNodeItem() }
            val extOk = extFilter.isEmpty() || item.extension == extFilter
            val catOk = rule.categoryFilter == null || item.category == rule.categoryFilter
            val sizeOk = item.sizeBytes >= rule.minSizeKb * 1024L
            if (extOk && catOk && sizeOk) item else null
        } ?: emptyList()
    }

    fun executeSmartRule(rule: SmartRule) {
        val matches = previewSmartRuleMatches(rule)
        if (matches.isEmpty()) {
            _statusMessage.value = "No matching files found in ${rule.sourcePath}"
            return
        }
        viewModelScope.launch {
            File(rule.destinationPath).mkdirs()
            fileEngine.copyOrMove(
                sourcePaths = matches.map { it.path },
                destinationDir = rule.destinationPath,
                isMove = true,
            ).fold(
                onSuccess = { count ->
                    _statusMessage.value = "Organized $count file(s) via '${rule.name}'"
                    loadActiveTab()
                },
                onFailure = { _statusMessage.value = it.message ?: "Rule execution failed" },
            )
        }
    }

    // Operation Queue Controls
    fun togglePauseTask(taskId: String) {
        if (taskId == activeScanTaskId) {
            if (_scanProgress.value.state == ScanLifecycleState.PAUSED) resumeStorageScan() else pauseStorageScan()
            return
        }
        val flag = taskPauseFlags[taskId] ?: return
        val next = !flag.get()
        flag.set(next)
        updateTask(taskId) {
            it.copy(status = if (next) OperationStatus.PAUSED else OperationStatus.RUNNING)
        }
    }

    fun cancelTask(taskId: String) {
        if (taskId == activeScanTaskId) {
            cancelStorageScan()
            return
        }
        taskCancelFlags[taskId]?.set(true)
        taskJobs[taskId]?.cancel()
        updateTask(taskId) {
            it.copy(status = OperationStatus.CANCELLED, completedAt = System.currentTimeMillis())
        }
    }

    fun clearCompletedTasks() {
        _operations.update { list -> list.filter { it.status == OperationStatus.RUNNING || it.status == OperationStatus.PAUSED } }
    }

    private fun addTask(task: OperationTask) {
        _operations.update { listOf(task) + it }
    }

    private fun updateTask(id: String, transform: (OperationTask) -> OperationTask) {
        val now = android.os.SystemClock.uptimeMillis()
        _operations.update { list ->
            var changed = false
            val next = list.map { task ->
                if (task.id != id) {
                    task
                } else {
                    val updated = transform(task)
                    val isRunningProgress = task.status == OperationStatus.RUNNING &&
                        updated.status == OperationStatus.RUNNING &&
                        updated.progress < 1f
                    val last = lastProgressEmitMs[id] ?: 0L
                    if (isRunningProgress && (now - last) < 120L) {
                        task
                    } else {
                        lastProgressEmitMs[id] = now
                        changed = true
                        updated
                    }
                }
            }
            if (changed) next else list
        }
        com.example.widgets.WidgetUpdateCoordinator.refreshOperationsThrottled(getApplication(), force = false)
    }

    fun syncWidgetsNow(forceMonitor: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val prefs = preferences.value
            val b = _storageBreakdown.value
            val findings = _analyzerFindings.value
            val candidates = _cleanupCandidates.value
            val ops = _operations.value

            widgetStore.saveAppThemeMode(prefs.themeMode)

            val recentEntries = prefs.recentFiles
                .asSequence()
                .filter { !com.example.widgets.WidgetCatalog.isVaultRestricted(it) }
                .mapNotNull { path ->
                    val f = File(path)
                    if (!f.exists()) null
                    else {
                        val ext = f.extension.lowercase()
                        val cat = when (ext) {
                            "jpg", "jpeg", "png", "webp", "gif", "heic" -> "IMAGES"
                            "mp4", "mkv", "mov", "avi", "webm" -> "VIDEOS"
                            "mp3", "wav", "flac", "aac", "ogg", "m4a" -> "AUDIO"
                            "zip", "7z", "tar", "gz", "bz2", "xz", "rar" -> "ARCHIVES"
                            "apk" -> "APKS"
                            "pdf", "doc", "docx", "txt", "md", "csv", "xls", "xlsx", "ppt", "pptx" -> "DOCUMENTS"
                            else -> "OTHER"
                        }
                        com.example.widgets.WidgetFileEntry(
                            path = f.absolutePath,
                            name = f.name,
                            sizeBytes = if (f.isFile) f.length() else 0L,
                            lastModified = f.lastModified(),
                            isDirectory = f.isDirectory,
                            category = cat,
                            extension = ext,
                        )
                    }
                }
                .take(20)
                .toList()

            val bookmarkEntries = (prefs.bookmarks + prefs.favourites)
                .asSequence()
                .distinct()
                .filter { !com.example.widgets.WidgetCatalog.isVaultRestricted(it) }
                .mapNotNull { p ->
                    val f = File(p)
                    if (f.exists() && f.isDirectory) {
                        com.example.widgets.PinnedFolderEntry(f.name.ifEmpty { p }, f.absolutePath)
                    } else null
                }
                .take(12)
                .toList()

            val cleanupCats = buildList {
                val dupBytes = findings.duplicateGroups.sumOf { grp -> grp.files.drop(1).sumOf { it.sizeBytes } }
                if (dupBytes > 0L) add("Duplicates" to dupBytes)
                val largeBytes = findings.largeFiles.sumOf { it.sizeBytes }
                if (largeBytes > 0L) add("Large Files" to largeBytes)
                val tempBytes = candidates.sumOf { it.item.sizeBytes }
                if (tempBytes > 0L) add("Temp/Cache" to tempBytes)
            }
            val totalSavings = cleanupCats.sumOf { it.second }

            val opEntries = ops.take(6).map { op ->
                val isVault = op.title.contains("Vault", ignoreCase = true) ||
                    op.currentItem.contains(".filenode_vault", ignoreCase = true)
                com.example.widgets.WidgetOperationEntry(
                    id = op.id,
                    title = if (isVault) "Private Operation" else op.title,
                    typeLabel = op.type.label,
                    status = op.status.name,
                    progress = op.progress,
                    processedBytes = if (isVault) 0L else op.processedBytes,
                    totalBytes = if (isVault) 0L else op.totalBytes,
                    currentItem = if (isVault) "Protected" else op.currentItem,
                    canPause = op.canPause,
                    canCancel = op.canCancel,
                    isVaultSensitive = isVault,
                )
            }

            val existingSnap = widgetStore.loadSnapshot()
            val usedPct = if (b.totalBytes > 0L) ((b.usedBytes * 100L) / b.totalBytes).toInt().coerceIn(0, 100) else 0
            widgetStore.saveSnapshot(
                existingSnap.copy(
                    hasStoragePermission = _hasAllFilesAccess.value,
                    totalBytes = b.totalBytes,
                    usedBytes = b.usedBytes,
                    freeBytes = b.freeBytes,
                    usedPercent = usedPct,
                    storageLabel = "Internal Storage",
                    storageUpdatedAt = System.currentTimeMillis(),
                    cleanupSavingsBytes = totalSavings,
                    cleanupLastScanAt = findings.lastScannedAt,
                    cleanupCategories = cleanupCats,
                    recentItems = recentEntries,
                    bookmarkedFolders = bookmarkEntries,
                    operations = opEntries,
                )
            )
            if (forceMonitor) {
                com.example.widgets.WidgetUpdateCoordinator.refreshOperationsThrottled(ctx, force = true)
            } else {
                com.example.widgets.WidgetUpdateCoordinator.refreshAllInstalledWidgets(ctx)
            }
        }
    }

    fun launchIntentSafely(intent: Intent?) {
        if (intent == null) {
            _statusMessage.value = "No compatible file or app handler available"
            return
        }
        runCatching {
            val chooser = Intent.createChooser(intent, "Open with").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            getApplication<Application>().startActivity(chooser)
        }.onFailure {
            _statusMessage.value = "No installed application can handle this file type"
        }
    }

    // Preference shortcuts
    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch {
        prefsRepo.setThemeMode(mode)
        widgetStore.saveAppThemeMode(mode)
        com.example.widgets.WidgetUpdateCoordinator.refreshAllInstalledWidgets(getApplication())
    }
    fun setDefaultScanMode(mode: ScanMode) = viewModelScope.launch { prefsRepo.setDefaultScanMode(mode) }
    fun setScanIntensity(intensity: ScanIntensity) = viewModelScope.launch { prefsRepo.setScanIntensity(intensity) }
    fun setScanLargeThresholdMb(mb: Int) = viewModelScope.launch { prefsRepo.setScanLargeThresholdMb(mb) }
    fun setScanOldAgeDays(days: Int) = viewModelScope.launch { prefsRepo.setScanOldAgeDays(days) }
    fun setScanExcludedFolders(paths: Set<String>) = viewModelScope.launch { prefsRepo.setScanExcludedFolders(paths) }
    fun setAccentIndex(idx: Int) = viewModelScope.launch { prefsRepo.setAccentIndex(idx) }
    fun setMotionPreset(preset: MotionPreset) = viewModelScope.launch { prefsRepo.setMotionPreset(preset) }
    fun setAnimationSpeedScale(scale: Float) = viewModelScope.launch { prefsRepo.setAnimationSpeedScale(scale) }
    fun setViewMode(mode: ViewMode) = viewModelScope.launch { prefsRepo.setViewMode(mode) }
    fun setListDensity(density: ListDensity) = viewModelScope.launch { prefsRepo.setListDensity(density) }
    fun setSort(field: SortField, asc: Boolean) = viewModelScope.launch {
        prefsRepo.setSort(field, asc)
        loadActiveTab()
    }
    fun updateBooleanPref(key: String, value: Boolean) = viewModelScope.launch {
        prefsRepo.updateBoolean(key, value)
        if (key == "show_hidden") loadActiveTab()
    }
    fun toggleBookmark(path: String) = viewModelScope.launch {
        prefsRepo.toggleBookmark(path)
        syncWidgetsNow()
    }
    fun toggleFavourite(path: String) = viewModelScope.launch {
        prefsRepo.toggleFavourite(path)
        syncWidgetsNow()
    }
    fun recordRecentFile(path: String) {
        if (path.contains("vault_preview") || path.contains(".filenode_vault")) return
        viewModelScope.launch {
            prefsRepo.addRecentFile(path)
            syncWidgetsNow()
        }
    }
    fun togglePinnedTool(id: String) = viewModelScope.launch { prefsRepo.togglePinnedTool(id) }
    fun toggleHiddenTool(id: String) = viewModelScope.launch { prefsRepo.toggleHiddenTool(id) }
    fun setDashboardOrder(order: List<String>) = viewModelScope.launch { prefsRepo.setDashboardOrder(order) }
    fun setHiddenDashboardCards(hidden: Set<String>) = viewModelScope.launch { prefsRepo.setHiddenDashboardCards(hidden) }
    fun setVaultAutoLock(sec: Int) = viewModelScope.launch { prefsRepo.setVaultAutoLockSeconds(sec) }
    fun setVaultPrimaryAuthMethod(method: VaultAuthMethod) = viewModelScope.launch { prefsRepo.setVaultAuthMethod(method.name) }
    fun removeSavedSearch(q: String) = viewModelScope.launch { prefsRepo.removeSavedSearch(q) }
    fun setStartupPath(path: String) = viewModelScope.launch { prefsRepo.setStartupPath(path) }

    fun rememberToolDestination(toolId: String, path: String) {
        if (toolId.isBlank() || path.isBlank()) return
        viewModelScope.launch { prefsRepo.saveToolDestination(toolId, path) }
    }

    fun getLastToolDestination(toolId: String): String {
        val saved = preferences.value.toolDestinations[toolId]
        if (!saved.isNullOrBlank() && File(saved).exists() && File(saved).isDirectory) {
            return saved
        }
        return ""
    }

    fun resolveDownloadsDir(): String {
        val dl = File(fileEngine.getPrimaryStorageRoot(), "Download")
        return if (dl.exists() && dl.isDirectory && dl.canRead()) dl.absolutePath else defaultAccessibleRoot()
    }

    fun markLaunchAnimationCompleted() { _launchAnimationCompleted.value = true }
    fun markHomeEntranceCompleted() { _homeEntranceCompleted.value = true }
    fun markToolsEntranceCompleted() { _toolsEntranceCompleted.value = true }

    fun saveFolderScrollPosition(path: String, index: Int, offset: Int) {
        folderScrollPositions[path] = index to offset
    }

    fun getFolderScrollPosition(path: String): Pair<Int, Int> = folderScrollPositions[path] ?: (0 to 0)

    override fun onCleared() {
        super.onCleared()
        appNetEngine.stopLocalHttpShare()
        vaultEngine.wipePreviewCache()
        clearInMemoryDek()
    }
}
