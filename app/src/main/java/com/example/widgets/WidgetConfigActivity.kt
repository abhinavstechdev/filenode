package com.example.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.pressScale
import com.example.ui.theme.FileNodeTheme
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.PureWhite
import java.io.File

class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(Activity.RESULT_CANCELED)

        val appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val store = WidgetPrefsStore(this)
        val detectedType = detectWidgetType(appWidgetId)
        val initialConfig = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            store.loadConfig(appWidgetId, detectedType)
        } else {
            WidgetInstanceConfig(appWidgetId = 0, type = detectedType)
        }
        val appTheme = store.loadAppThemeMode()

        setContent {
            FileNodeTheme(themeMode = appTheme) {
                WidgetConfigScreen(
                    initialConfig = initialConfig,
                    store = store,
                    onCancel = { finish() },
                    onSave = { finalConfig ->
                        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                            store.saveConfig(finalConfig.copy(appWidgetId = appWidgetId))
                            WidgetUpdateCoordinator.updateWidgetById(this, appWidgetId, finalConfig.type)
                            val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                            setResult(Activity.RESULT_OK, resultValue)
                        }
                        finish()
                    },
                )
            }
        }
    }

    private fun detectWidgetType(appWidgetId: Int): FileNodeWidgetType {
        val explicit = intent?.getStringExtra(EXTRA_WIDGET_TYPE)
        if (!explicit.isNullOrBlank()) {
            runCatching { return FileNodeWidgetType.valueOf(explicit) }
        }
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val info = AppWidgetManager.getInstance(this)?.getAppWidgetInfo(appWidgetId)
            val cls = info?.provider?.className.orEmpty()
            return when {
                cls.contains("StorageRing") -> FileNodeWidgetType.STORAGE_RING
                cls.contains("QuickLaunch") -> FileNodeWidgetType.QUICK_LAUNCH
                cls.contains("QuickActions") -> FileNodeWidgetType.QUICK_ACTIONS
                cls.contains("RecentFiles") -> FileNodeWidgetType.RECENT_FILES
                cls.contains("PinnedFolders") -> FileNodeWidgetType.PINNED_FOLDERS
                cls.contains("SmartCleanup") -> FileNodeWidgetType.SMART_CLEANUP
                cls.contains("OperationMonitor") -> FileNodeWidgetType.OPERATION_MONITOR
                else -> FileNodeWidgetType.STORAGE_RING
            }
        }
        return FileNodeWidgetType.STORAGE_RING
    }

    companion object {
        const val EXTRA_WIDGET_TYPE = "widget_type"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetConfigScreen(
    initialConfig: WidgetInstanceConfig,
    store: WidgetPrefsStore,
    onCancel: () -> Unit,
    onSave: (WidgetInstanceConfig) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val context = LocalContext.current
    var config by remember { mutableStateOf(initialConfig) }
    val snapshot = remember { store.loadSnapshot() }
    val privacy = remember { store.loadPrivacy() }

    val accentOptions = remember {
        listOf(
            "Nothing Red" to 0xFFFF292FL,
            "Signal Orange" to 0xFFFF5A1FL,
            "Amber" to 0xFFE09F1FL,
            "Slate" to 0xFF545454L,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.primaryBg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCancel, modifier = Modifier.pressScale()) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Cancel", tint = palette.primaryText)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Configure ${config.type.title}",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.primaryText,
                )
                Text(
                    text = "Default ${config.type.defaultSizeLabel} · Supports ${config.type.supportedSizesLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                )
            }
            Button(
                onClick = { onSave(config) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                modifier = Modifier.pressScale(),
            ) {
                Text("Save")
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.weight(1f),
        ) {
            // Live Preview
            item {
                SectionHeaderLabel("Live Preview")
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(palette.secondaryBg)
                        .padding(16.dp),
                ) {
                    WidgetLivePreviewCard(
                        config = config,
                        snapshot = snapshot,
                        privacy = privacy,
                    )
                }
            }

            // Appearance Theme
            item {
                SectionHeaderLabel("Theme")
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WidgetThemeChoice.entries.forEach { choice ->
                        FilterChip(
                            selected = config.theme == choice,
                            onClick = { config = config.copy(theme = choice) },
                            label = { Text(choice.label) },
                            modifier = Modifier.pressScale(),
                        )
                    }
                }
            }

            // Accent
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Accent", style = MaterialTheme.typography.bodyMedium, color = palette.primaryText, modifier = Modifier.weight(1f))
                    accentOptions.forEach { (_, hex) ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .clickable { config = config.copy(accentHex = hex) },
                        ) {
                            if (config.accentHex == hex) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .align(Alignment.Center)
                                        .clip(CircleShape)
                                        .background(PureWhite),
                                )
                            }
                        }
                    }
                }
            }

            // Opacity & Corner Radius
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Background Opacity (${(config.backgroundOpacity * 100).toInt()}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondaryText,
                    )
                    Slider(
                        value = config.backgroundOpacity,
                        onValueChange = { config = config.copy(backgroundOpacity = it) },
                        valueRange = 0.35f..1.0f,
                    )
                    Text(
                        "Corner Rounding (${config.cornerRadiusDp} dp)",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondaryText,
                    )
                    Slider(
                        value = config.cornerRadiusDp.toFloat(),
                        onValueChange = { config = config.copy(cornerRadiusDp = it.toInt()) },
                        valueRange = 10f..30f,
                    )
                }
            }

            // Display Toggles
            item {
                SectionHeaderLabel("Layout & Typography")
                Spacer(modifier = Modifier.height(6.dp))
                Surface(color = palette.cardBg, shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        ConfigToggleRow("Show Title", config.showTitle) { config = config.copy(showTitle = it) }
                        ConfigToggleRow("Show FileNode Branding", config.showBranding) { config = config.copy(showBranding = it) }
                        ConfigToggleRow("Show Secondary Info", config.showSecondaryInfo) { config = config.copy(showSecondaryInfo = it) }
                        ConfigToggleRow("Dot-Matrix Typography", config.useDotMatrixTypography) { config = config.copy(useDotMatrixTypography = it) }
                    }
                }
            }

            // Widget-specific options
            item {
                when (config.type) {
                    FileNodeWidgetType.STORAGE_RING -> StorageRingConfigSection(config) { config = it }
                    FileNodeWidgetType.QUICK_LAUNCH -> ShortcutListConfigSection(
                        title = "Shortcuts (4 Slots)",
                        selected = config.launchShortcuts,
                        catalog = WidgetCatalog.launchShortcuts,
                    ) { config = config.copy(launchShortcuts = it) }
                    FileNodeWidgetType.QUICK_ACTIONS -> ShortcutListConfigSection(
                        title = "Actions (4 Slots)",
                        selected = config.quickActions,
                        catalog = WidgetCatalog.quickActionChoices,
                    ) { config = config.copy(quickActions = it) }
                    FileNodeWidgetType.RECENT_FILES -> RecentFilesConfigSection(config) { config = it }
                    FileNodeWidgetType.PINNED_FOLDERS -> PinnedFoldersConfigSection(config, context) { config = it }
                    FileNodeWidgetType.SMART_CLEANUP -> ConfigToggleRow(
                        "Show Category Breakdown",
                        config.cleanupShowCategories,
                    ) { config = config.copy(cleanupShowCategories = it) }
                    FileNodeWidgetType.OPERATION_MONITOR -> ConfigToggleRow(
                        "Show Generic Private Activity Indicator",
                        config.monitorShowPrivateIndicator,
                    ) { config = config.copy(monitorShowPrivateIndicator = it) }
                }
            }
        }
    }
}

@Composable
private fun ConfigToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalFileNodePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.primaryText, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorageRingConfigSection(
    config: WidgetInstanceConfig,
    onChange: (WidgetInstanceConfig) -> Unit,
) {
    val ext = remember { Environment.getExternalStorageDirectory()?.absolutePath.orEmpty() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeaderLabel("Storage Ring Options")
        ConfigToggleRow("Double-Ring Gauge Style", config.doubleRingStyle) {
            onChange(config.copy(doubleRingStyle = it))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = config.storageRootPath.isBlank() || config.storageRootPath == ext,
                onClick = { onChange(config.copy(storageRootPath = "")) },
                label = { Text("Internal Storage") },
            )
            if (ext.isNotBlank()) {
                listOf("Download", "DCIM", "Documents").forEach { sub ->
                    val p = File(ext, sub).absolutePath
                    if (File(p).exists()) {
                        FilterChip(
                            selected = config.storageRootPath == p,
                            onClick = { onChange(config.copy(storageRootPath = p)) },
                            label = { Text(sub) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortcutListConfigSection(
    title: String,
    selected: List<String>,
    catalog: List<WidgetShortcutMeta>,
    onChange: (List<String>) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    var activeSlot by remember { mutableStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeaderLabel(title)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            for (i in 0 until 4) {
                val id = selected.getOrNull(i) ?: catalog[i % catalog.size].id
                val meta = catalog.firstOrNull { it.id == id }
                FilterChip(
                    selected = activeSlot == i,
                    onClick = { activeSlot = i },
                    label = { Text("${i + 1}: ${meta?.shortLabel ?: id}") },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Text("Tap to assign slot ${activeSlot + 1}:", style = MaterialTheme.typography.labelSmall, color = palette.secondaryText)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            catalog.forEach { item ->
                FilterChip(
                    selected = selected.getOrNull(activeSlot) == item.id,
                    onClick = {
                        val updated = selected.toMutableList()
                        while (updated.size < 4) updated.add(catalog[updated.size % catalog.size].id)
                        updated[activeSlot] = item.id
                        onChange(updated)
                    },
                    label = { Text(item.label) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentFilesConfigSection(
    config: WidgetInstanceConfig,
    onChange: (WidgetInstanceConfig) -> Unit,
) {
    val categories = listOf("ALL", "IMAGES", "VIDEOS", "AUDIO", "DOCUMENTS", "ARCHIVES", "APKS")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeaderLabel("Recent Files Source & Filter")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RecentSourceMode.entries.forEach { mode ->
                FilterChip(
                    selected = config.recentSourceMode == mode,
                    onClick = { onChange(config.copy(recentSourceMode = mode)) },
                    label = { Text(mode.label) },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { cat ->
                FilterChip(
                    selected = config.recentCategoryFilter == cat,
                    onClick = { onChange(config.copy(recentCategoryFilter = cat)) },
                    label = { Text(cat) },
                )
            }
        }
        ConfigToggleRow("Filename Privacy Mask", config.recentFilenamePrivacy) {
            onChange(config.copy(recentFilenamePrivacy = it))
        }
        ConfigToggleRow("Sort by File Size", config.recentSortBySize) {
            onChange(config.copy(recentSortBySize = it))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PinnedFoldersConfigSection(
    config: WidgetInstanceConfig,
    context: android.content.Context,
    onChange: (WidgetInstanceConfig) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val availableFolders = remember {
        buildList {
            val ext = Environment.getExternalStorageDirectory()
            if (ext != null && ext.exists()) {
                add(PinnedFolderEntry("Internal Storage", ext.absolutePath))
                listOf("Download", "Documents", "Pictures", "Movies", "Music", "DCIM").forEach { sub ->
                    val f = File(ext, sub)
                    if (f.exists() && f.isDirectory) add(PinnedFolderEntry(sub, f.absolutePath))
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeaderLabel("Pinned Folders")
        ConfigToggleRow("Sync with FileNode Bookmarks", config.syncWithBookmarks) {
            onChange(config.copy(syncWithBookmarks = it))
        }
        ConfigToggleRow("Show Item Counts", config.pinnedShowItemCount) {
            onChange(config.copy(pinnedShowItemCount = it))
        }
        if (!config.syncWithBookmarks) {
            config.pinnedFolders.forEachIndexed { idx, entry ->
                Surface(color = palette.cardBg, shape = RoundedCornerShape(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(entry.label, style = MaterialTheme.typography.bodyMedium, color = palette.primaryText, modifier = Modifier.weight(1f))
                        if (idx > 0) {
                            IconButton(onClick = {
                                val list = config.pinnedFolders.toMutableList()
                                val item = list.removeAt(idx)
                                list.add(idx - 1, item)
                                onChange(config.copy(pinnedFolders = list))
                            }) {
                                Icon(Icons.Outlined.ArrowUpward, "Move Up", modifier = Modifier.size(18.dp))
                            }
                        }
                        if (idx < config.pinnedFolders.lastIndex) {
                            IconButton(onClick = {
                                val list = config.pinnedFolders.toMutableList()
                                val item = list.removeAt(idx)
                                list.add(idx + 1, item)
                                onChange(config.copy(pinnedFolders = list))
                            }) {
                                Icon(Icons.Outlined.ArrowDownward, "Move Down", modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = {
                            onChange(config.copy(pinnedFolders = config.pinnedFolders.filterIndexed { i, _ -> i != idx }))
                        }) {
                            Icon(Icons.Outlined.DeleteOutline, "Remove", tint = palette.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Text("Add Folder:", style = MaterialTheme.typography.labelSmall, color = palette.secondaryText)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                availableFolders.forEach { candidate ->
                    val alreadyAdded = config.pinnedFolders.any { it.path == candidate.path }
                    FilterChip(
                        selected = alreadyAdded,
                        onClick = {
                            if (!alreadyAdded) {
                                onChange(config.copy(pinnedFolders = config.pinnedFolders + candidate))
                            }
                        },
                        leadingIcon = if (!alreadyAdded) {
                            { Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text(candidate.label) },
                    )
                }
            }
        }
    }
}
