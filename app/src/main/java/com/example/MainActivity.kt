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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.ui.theme.LocalFileNodePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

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
}

class MainActivity : FragmentActivity() {

    private val viewModel: FileNodeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val accentColor = AccentChoices.getOrNull(prefs.accentIndex)?.second ?: AccentChoices[0].second

            FileNodeTheme(
                themeMode = prefs.themeMode,
                accentColor = accentColor,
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
    val snackbarHostState = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Pending cross-screen arguments held safely in state
    var pendingArchivePaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingRenamePaths by remember { mutableStateOf<List<String>>(emptyList()) }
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
                        hapticEnabled = prefs.hapticFeedback,
                        reducedMotion = prefs.reducedMotion,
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

                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME,
                    modifier = Modifier.weight(1f),
                ) {
                    composable(Routes.HOME) {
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

                    composable(Routes.FILES) {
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
                            onOpenRecycleBin = { navController.navigate(Routes.RECYCLE_BIN) },
                            onOpenWorkspaceManager = { navController.navigate(Routes.WORKSPACES) },
                            onRequestAllFilesPermission = { requestStorageAccess() },
                            onRequestSafTreePicker = { safTreeLauncher.launch(null) },
                        )
                    }

                    composable(Routes.TOOLS) {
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
                                    "file_compare" -> navController.navigate(Routes.COMPARE)
                                    "split_merge" -> navController.navigate(Routes.SPLIT_MERGE)
                                    "smart_rules" -> navController.navigate(Routes.SMART_RULES)
                                    "analyzer" -> openAnalyzer()
                                    "duplicates" -> openAnalyzer("duplicates")
                                    "large_files" -> openAnalyzer("large_files")
                                    "cleanup" -> openAnalyzer("cleanup")
                                    "empty_folders" -> openAnalyzer("empty_folders")
                                    "timeline" -> navController.navigate(Routes.TIMELINE)
                                    "xray" -> openAnalyzer("xray")
                                    "app_manager" -> navController.navigate(Routes.APPS)
                                    "checksum", "inspector" -> {
                                        val first = viewModel.tabs.value.getOrNull(viewModel.activeTabIndex.value)?.items?.firstOrNull { !it.isDirectory }
                                        if (first != null) openViewer(first.path, ViewerMode.INSPECTOR)
                                        else navigateTopTab(MainNavTab.FILES)
                                    }
                                    "hex_viewer" -> {
                                        val first = viewModel.tabs.value.getOrNull(viewModel.activeTabIndex.value)?.items?.firstOrNull { !it.isDirectory }
                                        if (first != null) openViewer(first.path, ViewerMode.HEX)
                                        else navigateTopTab(MainNavTab.FILES)
                                    }
                                    "text_editor" -> {
                                        val firstTxt = viewModel.tabs.value.getOrNull(viewModel.activeTabIndex.value)?.items?.firstOrNull { !it.isDirectory }
                                        if (firstTxt != null) openViewer(firstTxt.path, ViewerMode.TEXT_EDIT)
                                        else {
                                            dialogNameInput = "note.txt"
                                            showCreateFileDialog = true
                                        }
                                    }
                                    "network_share" -> navController.navigate(Routes.NETWORK)
                                    "terminal" -> navController.navigate(Routes.TERMINAL)
                                    "hidden_explorer" -> navController.navigate(Routes.HIDDEN)
                                    "vault" -> navigateTopTab(MainNavTab.VAULT)
                                    "metadata_strip" -> navController.navigate(Routes.METADATA_STRIP)
                                    "recycle_bin" -> navController.navigate(Routes.RECYCLE_BIN)
                                }
                            },
                        )
                    }

                    composable(Routes.VAULT) {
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

                    composable(Routes.HIDDEN) {
                        HiddenExplorerScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenFileViewer = { openViewer(it) },
                            onOpenCreateArchive = { openArchiveScreen(compressPaths = it) },
                        )
                    }

                    composable(Routes.SEARCH) {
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

                    composable(
                        route = "${Routes.ANALYZER}?focus={focus}",
                        arguments = listOf(navArgument("focus") { type = NavType.StringType; defaultValue = "" }),
                    ) { entry ->
                        val focus = entry.arguments?.getString("focus")?.takeIf { it.isNotEmpty() }
                        StorageAnalyzerScreen(
                            viewModel = viewModel,
                            initialFocusSection = focus,
                            onBack = { navController.popBackStack() },
                            onOpenFileViewer = { openViewer(it) },
                        )
                    }

                    composable(
                        route = "${Routes.ARCHIVE}?browse={browse}",
                        arguments = listOf(navArgument("browse") { type = NavType.StringType; defaultValue = "" }),
                    ) { entry ->
                        val browse = entry.arguments?.getString("browse")?.takeIf { it.isNotEmpty() }
                        ArchiveManagerScreen(
                            viewModel = viewModel,
                            initialArchiveToBrowse = browse,
                            initialPathsToCompress = pendingArchivePaths,
                            onBack = { navController.popBackStack() },
                            onPickFilesForArchive = { navigateTopTab(MainNavTab.FILES) },
                            onPickArchiveToExtract = { pickArchiveLauncher.launch(arrayOf("*/*")) },
                        )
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
                        UniversalViewerScreen(
                            filePath = p,
                            initialMode = mode,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onRequestAllFilesPermission = { requestStorageAccess() },
                        )
                    }

                    composable(Routes.OPERATIONS) {
                        OperationsQueueScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.APPS) {
                        AppManagerScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenApkInspector = { openViewer(it) },
                        )
                    }

                    composable(Routes.NETWORK) {
                        NetworkShareScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.BATCH_RENAME) {
                        BatchRenameScreen(
                            initialPaths = pendingRenamePaths,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onPickFiles = { navigateTopTab(MainNavTab.FILES) },
                        )
                    }

                    composable(Routes.COMPARE) {
                        FileCompareScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.SPLIT_MERGE) {
                        SplitMergeScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.METADATA_STRIP) {
                        MetadataStripScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.TIMELINE) {
                        FileTimelineScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenFileViewer = { openViewer(it) },
                        )
                    }

                    composable(Routes.SMART_RULES) {
                        SmartRulesScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.RECYCLE_BIN) {
                        RecycleBinScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.WORKSPACES) {
                        WorkspacesScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.TERMINAL) {
                        TerminalUtilityScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                    }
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
