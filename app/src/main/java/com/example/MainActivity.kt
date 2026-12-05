package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.WindowManager
import com.example.ui.FileNodeViewModel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.FileNodeBrandSymbol
import com.example.ui.components.FileNodeBottomNavigationBar
import com.example.ui.components.FileNodeLaunchOverlay
import com.example.ui.components.MainNavTab
import com.example.ui.screens.AccentChoices
import com.example.ui.screens.AppManagerScreen
import com.example.ui.screens.ArchiveManagerScreen
import com.example.ui.screens.BatchRenameScreen
import com.example.ui.screens.FileCompareScreen
import com.example.ui.screens.FileTimelineScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.HiddenExplorerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MetadataStripScreen
import com.example.ui.screens.NetworkShareScreen
import com.example.ui.screens.OperationsQueueScreen
import com.example.ui.screens.RecycleBinScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmartRulesScreen
import com.example.ui.screens.SplitMergeScreen
import com.example.ui.screens.StorageAnalyzerScreen
import com.example.ui.screens.TerminalUtilityScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.UniversalViewerScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.screens.ViewerMode
import com.example.ui.screens.WorkspacesScreen
import com.example.ui.theme.FileNodeTheme
import com.example.ui.theme.LocalAnimatedVisibilityScope
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.LocalSharedTransitionScope
import com.example.ui.theme.rememberMotionConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

import com.example.ui.components.ToolPickerConfig
import com.example.ui.components.ToolPickerPresets
import com.example.ui.components.UniversalFilePickerSheet
import com.example.ui.screens.ChecksumToolScreen

object Routes {
    const val HOME = "home"
    const val FILES = "files"
    const val TOOLS = "tools"
    const val VAULT = "vault"
    const val HIDDEN = "hidden"
    const val SEARCH = "search"
    const val ANALYZER = "analyzer"
    const val ARCHIVE = "archive"
    const val VIEWER = "viewer"
    const val SETTINGS = "settings"
    const val OPERATIONS = "operations"
    const val APPS = "apps"
    const val NETWORK = "network"
    const val BATCH_RENAME = "batch_rename"
    const val COMPARE = "compare"
    const val SPLIT_MERGE = "split_merge"
    const val METADATA_STRIP = "metadata_strip"
    const val TIMELINE = "timeline"
    const val SMART_RULES = "smart_rules"
    const val RECYCLE_BIN = "recycle_bin"
    const val WORKSPACES = "workspaces"
    const val TERMINAL = "terminal"
    const val CHECKSUM = "checksum"
}

class MainActivity : FragmentActivity() {

    private val viewModel: FileNodeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val accentColor = AccentChoices.getOrNull(prefs.accentIndex)?.second ?: AccentChoices[0].second
            val lifecycleOwner = LocalLifecycleOwner.current
            var systemAnimatorScale by remember {
                mutableFloatStateOf(readSystemAnimatorScale(this@MainActivity))
            }
            DisposableEffect(lifecycleOwner) {
                val obs = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        systemAnimatorScale = readSystemAnimatorScale(this@MainActivity)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(obs)
                onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
            }

            val motionConfig = rememberMotionConfig(
                preset = prefs.motionPreset,
                reducedMotionPref = prefs.reducedMotion,
                hapticFeedback = prefs.hapticFeedback,
                animatedClock = prefs.animatedClock,
                decorativeDots = prefs.decorativeDotInteractions,
                animatedCharts = prefs.animatedStorageCharts,
                sharedElements = prefs.sharedElementTransitions,
                speedScale = prefs.animationSpeedScale,
                followSystemMotion = prefs.followSystemMotion,
                systemAnimatorScale = systemAnimatorScale,
            )

            FileNodeTheme(
                themeMode = prefs.themeMode,
                accentColor = accentColor,
                motionConfig = motionConfig,
            ) {
                FileNodeAppShell(
                    viewModel = viewModel,
                    onUpdateFlagSecure = { secure ->
                        if (secure) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                    },
                    onOpenAllFilesSettings = { openAllFilesAccessSettings() },
                )
            }
        }
    }

    private fun readSystemAnimatorScale(context: android.content.Context): Float {
        return runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
    }

    private fun openAllFilesAccessSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = Uri.parse("package:$packageName")
                    }
                )
            }.onFailure {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun FileNodeAppShell(
    viewModel: FileNodeViewModel,
    onUpdateFlagSecure: (Boolean) -> Unit,
    onOpenAllFilesSettings: () -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
    val launchDone by viewModel.launchAnimationCompleted.collectAsStateWithLifecycle()
    val motion = LocalMotionConfig.current
    val snackbarHostState = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Pending cross-screen arguments held safely in state
    var pendingArchivePaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingRenamePaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingComparePaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingSplitMergePaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingChecksumPaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingMetadataPaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var toolsPickerRequest by remember { mutableStateOf<Pair<ToolPickerConfig, ViewerMode>?>(null) }
    var pendingDecoyFolder by remember { mutableStateOf("Root") }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showCreateFileDialog by remember { mutableStateOf(false) }
    var dialogNameInput by remember { mutableStateOf("") }

    // Legacy storage permission launcher for API < 30
    val legacyPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionAndStorage()
    }

    fun requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            onOpenAllFilesSettings()
        } else {
            legacyPermLauncher.launch(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            )
        }
    }

    // SAF Import Document into workspace or active folder
    val importFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val destDir = File(viewModel.tabs.value.getOrNull(viewModel.activeTabIndex.value)?.path ?: viewModel.defaultAccessibleRoot())
                withContext(Dispatchers.IO) {
                    runCatching {
                        val name = resolveDisplayName(context, uri) ?: "imported_${System.currentTimeMillis()}"
                        val outFile = File(destDir, name)
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(outFile).use { output -> input.copyTo(output) }
                        }
                        outFile
                    }.onSuccess { f ->
                        viewModel.showMessage("Imported ${f.name}")
                        viewModel.loadActiveTab()
                    }.onFailure {
                        viewModel.showMessage("Import failed: ${it.message}")
                    }
                }
            }
        }
    }

    // SAF Import directly into active Private Vault (Genuine or Decoy based on active session)
    val vaultImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.setSuppressNextBackgroundLock(false)
        if (uri != null) {
            scope.launch {
                val temp = File(context.cacheDir, resolveDisplayName(context, uri) ?: "vault_import_${System.currentTimeMillis()}")
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(temp).use { output -> input.copyTo(output) }
                    }
                }
                viewModel.importToVault(listOf(temp.absolutePath), deleteOriginal = true)
            }
        }
    }

    // SAF Import directly into Decoy Vault from Owner Security Console
    val decoyImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.setSuppressNextBackgroundLock(false)
        if (uri != null) {
            scope.launch {
                val temp = File(context.cacheDir, resolveDisplayName(context, uri) ?: "decoy_import_${System.currentTimeMillis()}")
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(temp).use { output -> input.copyTo(output) }
                    }
                }
                viewModel.importFileToDecoyFromOwnerConsole(temp, deleteOriginal = true, folderName = pendingDecoyFolder)
            }
        }
    }

    // SAF Pick Archive to browse/extract
    val pickArchiveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val localCopy = File(context.cacheDir, resolveDisplayName(context, uri) ?: "archive.zip")
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(localCopy).use { output -> input.copyTo(output) }
                    }
                }
                viewModel.openArchive(localCopy.absolutePath)
            }
        }
    }

    // SAF Folder Tree Picker (copies/indexes accessible SAF folder)
    val safTreeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            val doc = DocumentFile.fromTreeUri(context, treeUri)
            viewModel.showMessage("Opened folder: ${doc?.name ?: treeUri.lastPathSegment}")
            viewModel.navigateToPath(treeUri.toString())
        }
    }

    // Lifecycle observer for permission refresh & vault sensitive preview / auto-lock protection
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.refreshPermissionAndStorage()
                    viewModel.checkVaultAutoLock()
                }
                Lifecycle.Event.ON_STOP -> {
                    viewModel.onAppBackgrounded()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val viewerPathArg = backStackEntry?.arguments?.getString("path")?.let { Uri.decode(it) }.orEmpty()
    val isSensitiveVaultRoute = currentRoute == Routes.VAULT ||
        (currentRoute.startsWith(Routes.VIEWER) && viewerPathArg.contains("vault_preview"))

    LaunchedEffect(isSensitiveVaultRoute, prefs.vaultSensitivePreviewProtection) {
        onUpdateFlagSecure(isSensitiveVaultRoute && prefs.vaultSensitivePreviewProtection)
    }

    LaunchedEffect(statusMsg) {
        if (statusMsg != null) {
            snackbarHostState.showSnackbar(statusMsg!!)
            viewModel.clearStatusMessage()
        }
    }

    val topLevelRoutes = setOf(Routes.HOME, Routes.FILES, Routes.TOOLS, Routes.VAULT)
    val showMainNav = currentRoute in topLevelRoutes

    val selectedTab = when (currentRoute) {
        Routes.FILES -> MainNavTab.FILES
        Routes.TOOLS -> MainNavTab.TOOLS
        Routes.VAULT -> MainNavTab.VAULT
        else -> MainNavTab.HOME
    }

    fun navigateTopTab(tab: MainNavTab) {
        navController.navigate(tab.route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openViewer(path: String, mode: ViewerMode = ViewerMode.AUTO) {
        val encoded = Uri.encode(path)
        navController.navigate("${Routes.VIEWER}?path=$encoded&mode=${mode.name}")
    }

    fun openArchiveScreen(browsePath: String? = null, compressPaths: List<String> = emptyList()) {
        pendingArchivePaths = compressPaths
        val encoded = browsePath?.let { Uri.encode(it) } ?: ""
        navController.navigate("${Routes.ARCHIVE}?browse=$encoded")
    }

    fun openAnalyzer(focus: String? = null) {
        navController.navigate("${Routes.ANALYZER}?focus=${focus ?: ""}")
    }

    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            Box(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 700.dp && showMainNav
                    val palette = LocalFileNodePalette.current

                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        containerColor = palette.primaryBg,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            if (showMainNav && !useNavRail) {
                                FileNodeBottomNavigationBar(
                                    selectedTab = selectedTab,
                                    onSelectTab = ::navigateTopTab,
                                    hapticEnabled = prefs.hapticFeedback && motion.hapticsEnabled,
                                    reducedMotion = motion.effectivelyReduced,
                                )
                            }
                        },
                    ) { innerPadding ->
                        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                            if (useNavRail) {
                                NavigationRail(containerColor = palette.navContainerBg) {
                                    Spacer(modifier = Modifier.padding(top = 12.dp))
                                    FileNodeBrandSymbol(size = 24.dp, dotColor = palette.primaryText)
                                    Spacer(modifier = Modifier.padding(top = 18.dp))
                                    MainNavTab.entries.forEach { tab ->
                                        NavigationRailItem(
                                            selected = tab == selectedTab,
                                            onClick = { navigateTopTab(tab) },
                                            icon = { Icon(tab.icon, tab.label) },
                                            label = { Text(tab.label) },
                                        )
                                    }
                                }
                            }

                            val navDuration = motion.duration(240)
                            NavHost(
                                navController = navController,
                                startDestination = Routes.HOME,
                                modifier = Modifier.weight(1f),
                                enterTransition = {
                                    if (motion.effectivelyReduced) EnterTransition.None
                                    else {
                                        val isTopTab = targetState.destination.route in topLevelRoutes &&
                                            initialState.destination.route in topLevelRoutes
                                        if (isTopTab) {
                                            fadeIn(tween(motion.duration(170), easing = FastOutSlowInEasing))
                                        } else {
                                            fadeIn(tween(navDuration, easing = FastOutSlowInEasing)) +
                                                slideIntoContainer(
                                                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                                    animationSpec = tween(navDuration, easing = FastOutSlowInEasing),
                                                    initialOffset = { (it * 0.16f).toInt() },
                                                )
                                        }
                                    }
                                },
                                exitTransition = {
                                    if (motion.effectivelyReduced) ExitTransition.None
                                    else {
                                        val isTopTab = targetState.destination.route in topLevelRoutes &&
                                            initialState.destination.route in topLevelRoutes
                                        if (isTopTab) {
                                            fadeOut(tween(motion.duration(130), easing = FastOutSlowInEasing))
                                        } else {
                                            fadeOut(tween(navDuration, easing = FastOutSlowInEasing)) +
                                                slideOutOfContainer(
                                                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                                    animationSpec = tween(navDuration, easing = FastOutSlowInEasing),
                                                    targetOffset = { (it * 0.10f).toInt() },
                                                )
                                        }
                                    }
                                },
                                popEnterTransition = {
                                    if (motion.effectivelyReduced) EnterTransition.None
                                    else {
                                        fadeIn(tween(navDuration, easing = FastOutSlowInEasing)) +
                                            slideIntoContainer(
                                                towards = AnimatedContentTransitionScope.SlideDirection.End,
                                                animationSpec = tween(navDuration, easing = FastOutSlowInEasing),
                                                initialOffset = { (it * 0.10f).toInt() },
                                            )
                                    }
                                },
                                popExitTransition = {
                                    if (motion.effectivelyReduced) ExitTransition.None
                                    else {
                                        fadeOut(tween(navDuration, easing = FastOutSlowInEasing)) +
                                            slideOutOfContainer(
                                                towards = AnimatedContentTransitionScope.SlideDirection.End,
                                                animationSpec = tween(navDuration, easing = FastOutSlowInEasing),
                                                targetOffset = { (it * 0.16f).toInt() },
                                            )
                                    }
                                },
                            ) {
                                composable(Routes.HOME) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        HomeScreen(
                                            viewModel = viewModel,
                                            onOpenFiles = { navigateTopTab(MainNavTab.FILES) },
                                            onOpenArchive = { openArchiveScreen() },
                                            onOpenHidden = { navController.navigate(Routes.HIDDEN) },
                                            onOpenVault = { navigateTopTab(MainNavTab.VAULT) },
                                            onOpenAnalyzer = { openAnalyzer() },
                                            onOpenTools = { navigateTopTab(MainNavTab.TOOLS) },
                                            onOpenSearch = { navController.navigate(Routes.SEARCH) },
                                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                                            onOpenOperations = { navController.navigate(Routes.OPERATIONS) },
                                            onOpenRecycleBin = { navController.navigate(Routes.RECYCLE_BIN) },
                                            onOpenNetworkShare = { navController.navigate(Routes.NETWORK) },
                                            onOpenFileViewer = { openViewer(it) },
                                            onNavigateToFolder = { path ->
                                                viewModel.navigateToPath(path)
                                                navigateTopTab(MainNavTab.FILES)
                                            },
                                            onRequestCreateFolder = { dialogNameInput = ""; showCreateFolderDialog = true },
                                            onRequestCreateFile = { dialogNameInput = ""; showCreateFileDialog = true },
                                            onRequestImportFile = { importFileLauncher.launch(arrayOf("*/*")) },
                                            onRequestAllFilesPermission = { requestStorageAccess() },
                                        )
                                    }
                                }

                                composable(Routes.FILES) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        FilesScreen(
                                            viewModel = viewModel,
                                            onOpenSearch = { navController.navigate(Routes.SEARCH) },
                                            onOpenFileViewer = { openViewer(it) },
                                            onOpenFileInspector = { openViewer(it, ViewerMode.INSPECTOR) },
                                            onOpenArchiveBrowser = { openArchiveScreen(browsePath = it) },
                                            onOpenCreateArchive = { openArchiveScreen(compressPaths = it) },
                                            onOpenBatchRename = {
                                                pendingRenamePaths = it
                                                navController.navigate(Routes.BATCH_RENAME)
                                            },
                                            onOpenCompare = {
                                                pendingComparePaths = it
                                                navController.navigate(Routes.COMPARE)
                                            },
                                            onOpenSplitMerge = {
                                                pendingSplitMergePaths = it
                                                navController.navigate(Routes.SPLIT_MERGE)
                                            },
                                            onOpenChecksum = {
                                                pendingChecksumPaths = it
                                                navController.navigate(Routes.CHECKSUM)
                                            },
                                            onOpenMetadataStrip = {
                                                pendingMetadataPaths = it
                                                navController.navigate(Routes.METADATA_STRIP)
                                            },
                                            onOpenHexViewer = { openViewer(it, ViewerMode.HEX) },
                                            onOpenTextEditor = { openViewer(it, ViewerMode.TEXT_EDIT) },
                                            onOpenRecycleBin = { navController.navigate(Routes.RECYCLE_BIN) },
                                            onOpenWorkspaceManager = { navController.navigate(Routes.WORKSPACES) },
                                            onRequestAllFilesPermission = { requestStorageAccess() },
                                            onRequestSafTreePicker = { safTreeLauncher.launch(null) },
                                        )
                                    }
                                }

                                composable(Routes.TOOLS) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        ToolsScreen(
                                            viewModel = viewModel,
                                            onToolSelected = { id ->
                                                when (id) {
                                                    "compress" -> openArchiveScreen(compressPaths = emptyList())
                                                    "extract" -> openArchiveScreen()
                                                    "batch_rename" -> {
                                                        pendingRenamePaths = viewModel.selectedPaths.value.toList()
                                                        navController.navigate(Routes.BATCH_RENAME)
                                                    }
                                                    "file_compare" -> {
                                                        pendingComparePaths = emptyList()
                                                        navController.navigate(Routes.COMPARE)
                                                    }
                                                    "split_merge" -> {
                                                        pendingSplitMergePaths = emptyList()
                                                        navController.navigate(Routes.SPLIT_MERGE)
                                                    }
                                                    "smart_rules" -> navController.navigate(Routes.SMART_RULES)
                                                    "analyzer" -> openAnalyzer()
                                                    "duplicates" -> openAnalyzer("duplicates")
                                                    "large_files" -> openAnalyzer("large_files")
                                                    "cleanup" -> openAnalyzer("cleanup")
                                                    "empty_folders" -> openAnalyzer("empty_folders")
                                                    "timeline" -> navController.navigate(Routes.TIMELINE)
                                                    "xray" -> openAnalyzer("xray")
                                                    "app_manager" -> navController.navigate(Routes.APPS)
                                                    "checksum" -> {
                                                        pendingChecksumPaths = emptyList()
                                                        navController.navigate(Routes.CHECKSUM)
                                                    }
                                                    "inspector" -> {
                                                        toolsPickerRequest = ToolPickerPresets.inspector() to ViewerMode.INSPECTOR
                                                    }
                                                    "hex_viewer" -> {
                                                        toolsPickerRequest = ToolPickerPresets.hexViewer() to ViewerMode.HEX
                                                    }
                                                    "text_editor" -> {
                                                        toolsPickerRequest = ToolPickerPresets.textEditor() to ViewerMode.TEXT_EDIT
                                                    }
                                                    "network_share" -> navController.navigate(Routes.NETWORK)
                                                    "terminal" -> navController.navigate(Routes.TERMINAL)
                                                    "hidden_explorer" -> navController.navigate(Routes.HIDDEN)
                                                    "vault" -> navigateTopTab(MainNavTab.VAULT)
                                                    "metadata_strip" -> {
                                                        pendingMetadataPaths = emptyList()
                                                        navController.navigate(Routes.METADATA_STRIP)
                                                    }
                                                    "recycle_bin" -> navController.navigate(Routes.RECYCLE_BIN)
                                                }
                                            },
                                        )
                                    }
                                }

                                composable(Routes.VAULT) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        VaultScreen(
                                            viewModel = viewModel,
                                            onRequestImportFile = {
                                                viewModel.setSuppressNextBackgroundLock(true)
                                                vaultImportLauncher.launch(arrayOf("*/*"))
                                            },
                                            onRequestImportToDecoy = { folder ->
                                                pendingDecoyFolder = folder
                                                viewModel.setSuppressNextBackgroundLock(true)
                                                decoyImportLauncher.launch(arrayOf("*/*"))
                                            },
                                            onOpenDecryptedPreview = { openViewer(it) },
                                        )
                                    }
                                }

                                composable(Routes.HIDDEN) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        HiddenExplorerScreen(
                                            viewModel = viewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenFileViewer = { openViewer(it) },
                                            onOpenCreateArchive = { openArchiveScreen(compressPaths = it) },
                                        )
                                    }
                                }

                                composable(Routes.SEARCH) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        SearchScreen(
                                            viewModel = viewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenFileViewer = { openViewer(it) },
                                            onNavigateToFolder = { path ->
                                                viewModel.navigateToPath(path)
                                                navigateTopTab(MainNavTab.FILES)
                                            },
                                        )
                                    }
                                }

                                composable(
                                    route = "${Routes.ANALYZER}?focus={focus}",
                                    arguments = listOf(navArgument("focus") { type = NavType.StringType; defaultValue = "" }),
                                ) { entry ->
                                    val focus = entry.arguments?.getString("focus")?.takeIf { it.isNotEmpty() }
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        StorageAnalyzerScreen(
                                            viewModel = viewModel,
                                            initialFocusSection = focus,
                                            onBack = { navController.popBackStack() },
                                            onOpenFileViewer = { openViewer(it) },
                                        )
                                    }
                                }

                                composable(
                                    route = "${Routes.ARCHIVE}?browse={browse}",
                                    arguments = listOf(navArgument("browse") { type = NavType.StringType; defaultValue = "" }),
                                ) { entry ->
                                    val browse = entry.arguments?.getString("browse")?.takeIf { it.isNotEmpty() }
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        ArchiveManagerScreen(
                                            viewModel = viewModel,
                                            initialArchiveToBrowse = browse,
                                            initialPathsToCompress = pendingArchivePaths,
                                            onBack = { navController.popBackStack() },
                                            onPickFilesForArchive = { navigateTopTab(MainNavTab.FILES) },
                                            onPickArchiveToExtract = { pickArchiveLauncher.launch(arrayOf("*/*")) },
                                        )
                                    }
                                }

                                composable(
                                    route = "${Routes.VIEWER}?path={path}&mode={mode}",
                                    arguments = listOf(
                                        navArgument("path") { type = NavType.StringType; defaultValue = "" },
                                        navArgument("mode") { type = NavType.StringType; defaultValue = ViewerMode.AUTO.name },
                                    ),
                                ) { entry ->
                                    val p = Uri.decode(entry.arguments?.getString("path").orEmpty())
                                    val modeStr = entry.arguments?.getString("mode") ?: ViewerMode.AUTO.name
                                    val mode = runCatching { ViewerMode.valueOf(modeStr) }.getOrDefault(ViewerMode.AUTO)
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        UniversalViewerScreen(
                                            filePath = p,
                                            initialMode = mode,
                                            viewModel = viewModel,
                                            onBack = { navController.popBackStack() },
                                        )
                                    }
                                }

                                composable(Routes.SETTINGS) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        SettingsScreen(
                                            viewModel = viewModel,
                                            onBack = { navController.popBackStack() },
                                            onRequestAllFilesPermission = { requestStorageAccess() },
                                        )
                                    }
                                }

                                composable(Routes.OPERATIONS) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        OperationsQueueScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                                    }
                                }

                                composable(Routes.APPS) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        AppManagerScreen(
                                            viewModel = viewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenApkInspector = { openViewer(it) },
                                        )
                                    }
                                }

                                composable(Routes.NETWORK) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        NetworkShareScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                                    }
                                }

                                composable(Routes.BATCH_RENAME) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        BatchRenameScreen(
                                            initialPaths = pendingRenamePaths,
                                            viewModel = viewModel,
                                            onBack = { navController.popBackStack() },
                                            onPickFiles = { navigateTopTab(MainNavTab.FILES) },
                                        )
                                    }
                                }

                                composable(Routes.COMPARE) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        FileCompareScreen(
                                            viewModel = viewModel,
                                            initialPaths = pendingComparePaths,
                                            onBack = { navController.popBackStack() },
                                        )
                                    }
                                }

                                composable(Routes.SPLIT_MERGE) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        SplitMergeScreen(
                                            viewModel = viewModel,
                                            initialPaths = pendingSplitMergePaths,
                                            onBack = { navController.popBackStack() },
                                        )
                                    }
                                }

                                composable(Routes.CHECKSUM) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        ChecksumToolScreen(
                                            viewModel = viewModel,
                                            initialPaths = pendingChecksumPaths,
                                            onBack = { navController.popBackStack() },
                                        )
                                    }
                                }

                                composable(Routes.METADATA_STRIP) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        MetadataStripScreen(
                                            viewModel = viewModel,
                                            initialPaths = pendingMetadataPaths,
                                            onBack = { navController.popBackStack() },
                                        )
                                    }
                                }

                                composable(Routes.TIMELINE) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        FileTimelineScreen(
                                            viewModel = viewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenFileViewer = { openViewer(it) },
                                        )
                                    }
                                }

                                composable(Routes.SMART_RULES) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        SmartRulesScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                                    }
                                }

                                composable(Routes.RECYCLE_BIN) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        RecycleBinScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                                    }
                                }

                                composable(Routes.WORKSPACES) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        WorkspacesScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                                    }
                                }

                                composable(Routes.TERMINAL) {
                                    CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                        TerminalUtilityScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                                    }
                                }
                            }
                        }
                    }
                }

                toolsPickerRequest?.let { (pickerCfg, targetMode) ->
                    UniversalFilePickerSheet(
                        viewModel = viewModel,
                        config = pickerCfg,
                        onCreateNewTextFile = if (targetMode == ViewerMode.TEXT_EDIT) {
                            { parentDir, fileName ->
                                toolsPickerRequest = null
                                scope.launch {
                                    viewModel.fileEngine.createFile(parentDir, fileName, "").onSuccess { created ->
                                        openViewer(created.path, ViewerMode.TEXT_EDIT)
                                    }.onFailure {
                                        viewModel.showMessage(it.message ?: "Unable to create file")
                                    }
                                }
                            }
                        } else null,
                        onDismiss = { toolsPickerRequest = null },
                        onConfirmSelection = { chosen ->
                            toolsPickerRequest = null
                            chosen.firstOrNull()?.let { pickedPath ->
                                viewModel.recordRecentFile(pickedPath)
                                openViewer(pickedPath, targetMode)
                            }
                        },
                    )
                }

                if (!launchDone) {
                    FileNodeLaunchOverlay(
                        onFinished = { viewModel.markLaunchAnimationCompleted() },
                    )
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Create Folder") },
            text = {
                OutlinedTextField(
                    value = dialogNameInput,
                    onValueChange = { dialogNameInput = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.createFolder(viewModel.defaultAccessibleRoot(), dialogNameInput)
                    showCreateFolderDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel") } },
        )
    }

    if (showCreateFileDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFileDialog = false },
            title = { Text("Create File") },
            text = {
                OutlinedTextField(
                    value = dialogNameInput,
                    onValueChange = { dialogNameInput = it },
                    label = { Text("File name (e.g. notes.txt)") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.createFile(viewModel.defaultAccessibleRoot(), dialogNameInput)
                    showCreateFileDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateFileDialog = false }) { Text("Cancel") } },
        )
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment
}
