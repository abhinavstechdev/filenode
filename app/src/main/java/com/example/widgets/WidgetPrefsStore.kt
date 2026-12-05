package com.example.widgets

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Environment
import android.os.StatFs
import com.example.ui.theme.AppThemeMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class WidgetPrefsStore(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadConfig(appWidgetId: Int, defaultType: FileNodeWidgetType): WidgetInstanceConfig {
        val raw = prefs.getString("$KEY_CONFIG_PREFIX$appWidgetId", null)
            ?: return WidgetInstanceConfig(appWidgetId = appWidgetId, type = defaultType)
        return runCatching {
            val obj = JSONObject(raw)
            val type = runCatching { FileNodeWidgetType.valueOf(obj.optString("type", defaultType.name)) }
                .getOrDefault(defaultType)
            val theme = runCatching { WidgetThemeChoice.valueOf(obj.optString("theme", WidgetThemeChoice.FOLLOW_APP.name)) }
                .getOrDefault(WidgetThemeChoice.FOLLOW_APP)
            val density = runCatching { WidgetDensity.valueOf(obj.optString("density", WidgetDensity.COMFORTABLE.name)) }
                .getOrDefault(WidgetDensity.COMFORTABLE)
            val recentMode = runCatching { RecentSourceMode.valueOf(obj.optString("recentSourceMode", RecentSourceMode.OPENED.name)) }
                .getOrDefault(RecentSourceMode.OPENED)

            val launchList = jsonToStringList(obj.optJSONArray("launchShortcuts"))
                .ifEmpty { listOf("files", "archive", "hidden", "vault") }
            val actionList = jsonToStringList(obj.optJSONArray("quickActions"))
                .ifEmpty { listOf("create_folder", "create_file", "compress", "search") }
            val pinnedList = mutableListOf<PinnedFolderEntry>()
            val pinnedArr = obj.optJSONArray("pinnedFolders")
            if (pinnedArr != null) {
                for (i in 0 until pinnedArr.length()) {
                    val item = pinnedArr.optJSONObject(i) ?: continue
                    val p = item.optString("path", "")
                    if (p.isNotBlank() && !WidgetCatalog.isVaultRestricted(p)) {
                        pinnedList.add(PinnedFolderEntry(item.optString("label", File(p).name.ifEmpty { p }), p))
                    }
                }
            }

            WidgetInstanceConfig(
                appWidgetId = appWidgetId,
                type = type,
                theme = theme,
                accentHex = obj.optLong("accentHex", 0xFFFF292FL),
                backgroundOpacity = obj.optDouble("backgroundOpacity", 1.0).toFloat().coerceIn(0.25f, 1.0f),
                cornerRadiusDp = obj.optInt("cornerRadiusDp", 22).coerceIn(8, 32),
                iconScale = obj.optDouble("iconScale", 1.0).toFloat().coerceIn(0.8f, 1.3f),
                textScale = obj.optDouble("textScale", 1.0).toFloat().coerceIn(0.8f, 1.3f),
                density = density,
                showTitle = obj.optBoolean("showTitle", true),
                showBranding = obj.optBoolean("showBranding", true),
                showSecondaryInfo = obj.optBoolean("showSecondaryInfo", true),
                useDotMatrixTypography = obj.optBoolean("useDotMatrixTypography", true),
                storageRootPath = obj.optString("storageRootPath", ""),
                doubleRingStyle = obj.optBoolean("doubleRingStyle", true),
                launchShortcuts = launchList,
                quickActions = actionList,
                recentSourceMode = recentMode,
                recentCategoryFilter = obj.optString("recentCategoryFilter", "ALL"),
                recentMaxItems = obj.optInt("recentMaxItems", 4).coerceIn(1, 8),
                recentShowThumbnails = obj.optBoolean("recentShowThumbnails", false),
                recentFilenamePrivacy = obj.optBoolean("recentFilenamePrivacy", false),
                recentSortBySize = obj.optBoolean("recentSortBySize", false),
                syncWithBookmarks = obj.optBoolean("syncWithBookmarks", true),
                pinnedFolders = pinnedList,
                pinnedShowItemCount = obj.optBoolean("pinnedShowItemCount", true),
                cleanupShowCategories = obj.optBoolean("cleanupShowCategories", true),
                monitorShowPrivateIndicator = obj.optBoolean("monitorShowPrivateIndicator", false),
            )
        }.getOrDefault(WidgetInstanceConfig(appWidgetId = appWidgetId, type = defaultType))
    }

    fun saveConfig(config: WidgetInstanceConfig) {
        val obj = JSONObject().apply {
            put("type", config.type.name)
            put("theme", config.theme.name)
            put("accentHex", config.accentHex)
            put("backgroundOpacity", config.backgroundOpacity.toDouble())
            put("cornerRadiusDp", config.cornerRadiusDp)
            put("iconScale", config.iconScale.toDouble())
            put("textScale", config.textScale.toDouble())
            put("density", config.density.name)
            put("showTitle", config.showTitle)
            put("showBranding", config.showBranding)
            put("showSecondaryInfo", config.showSecondaryInfo)
            put("useDotMatrixTypography", config.useDotMatrixTypography)
            put("storageRootPath", config.storageRootPath)
            put("doubleRingStyle", config.doubleRingStyle)
            put("launchShortcuts", JSONArray(config.launchShortcuts))
            put("quickActions", JSONArray(config.quickActions))
            put("recentSourceMode", config.recentSourceMode.name)
            put("recentCategoryFilter", config.recentCategoryFilter)
            put("recentMaxItems", config.recentMaxItems)
            put("recentShowThumbnails", config.recentShowThumbnails)
            put("recentFilenamePrivacy", config.recentFilenamePrivacy)
            put("recentSortBySize", config.recentSortBySize)
            put("syncWithBookmarks", config.syncWithBookmarks)
            put(
                "pinnedFolders",
                JSONArray().apply {
                    config.pinnedFolders.forEach { entry ->
                        put(JSONObject().put("label", entry.label).put("path", entry.path))
                    }
                },
            )
            put("pinnedShowItemCount", config.pinnedShowItemCount)
            put("cleanupShowCategories", config.cleanupShowCategories)
            put("monitorShowPrivateIndicator", config.monitorShowPrivateIndicator)
        }
        prefs.edit().putString("$KEY_CONFIG_PREFIX${config.appWidgetId}", obj.toString()).apply()
    }

    fun deleteConfig(appWidgetId: Int) {
        prefs.edit().remove("$KEY_CONFIG_PREFIX$appWidgetId").apply()
    }

    fun loadPrivacy(): WidgetPrivacyConfig {
        val raw = prefs.getString(KEY_PRIVACY, null) ?: return WidgetPrivacyConfig()
        return runCatching {
            val obj = JSONObject(raw)
            WidgetPrivacyConfig(
                hideFilenames = obj.optBoolean("hideFilenames", false),
                hideThumbnails = obj.optBoolean("hideThumbnails", true),
                hideFileSizes = obj.optBoolean("hideFileSizes", false),
                excludeHiddenFiles = obj.optBoolean("excludeHiddenFiles", true),
                excludedDirectories = jsonToStringList(obj.optJSONArray("excludedDirectories")).toSet(),
                requireAuthOnOpen = obj.optBoolean("requireAuthOnOpen", false),
                disableSensitivePreviews = obj.optBoolean("disableSensitivePreviews", false),
            )
        }.getOrDefault(WidgetPrivacyConfig())
    }

    fun savePrivacy(privacy: WidgetPrivacyConfig) {
        val obj = JSONObject().apply {
            put("hideFilenames", privacy.hideFilenames)
            put("hideThumbnails", privacy.hideThumbnails)
            put("hideFileSizes", privacy.hideFileSizes)
            put("excludeHiddenFiles", privacy.excludeHiddenFiles)
            put("excludedDirectories", JSONArray(privacy.excludedDirectories.toList()))
            put("requireAuthOnOpen", privacy.requireAuthOnOpen)
            put("disableSensitivePreviews", privacy.disableSensitivePreviews)
        }
        prefs.edit().putString(KEY_PRIVACY, obj.toString()).apply()
    }

    fun saveAppThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_APP_THEME, mode.name).apply()
    }

    fun loadAppThemeMode(): AppThemeMode {
        val raw = prefs.getString(KEY_APP_THEME, AppThemeMode.LIGHT.name) ?: AppThemeMode.LIGHT.name
        return runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.LIGHT)
    }

    fun saveSnapshot(snapshot: WidgetSharedSnapshot) {
        val obj = JSONObject().apply {
            put("hasStoragePermission", snapshot.hasStoragePermission)
            put("totalBytes", snapshot.totalBytes)
            put("usedBytes", snapshot.usedBytes)
            put("freeBytes", snapshot.freeBytes)
            put("usedPercent", snapshot.usedPercent)
            put("storageLabel", snapshot.storageLabel)
            put("storageUpdatedAt", snapshot.storageUpdatedAt)
            put("cleanupSavingsBytes", snapshot.cleanupSavingsBytes)
            put("cleanupLastScanAt", snapshot.cleanupLastScanAt)
            put("refreshIntervalMinutes", snapshot.refreshIntervalMinutes)
            put(
                "cleanupCategories",
                JSONArray().apply {
                    snapshot.cleanupCategories.forEach { (cat, bytes) ->
                        put(JSONObject().put("label", cat).put("bytes", bytes))
                    }
                },
            )
            put(
                "recentItems",
                JSONArray().apply {
                    snapshot.recentItems.filter { !WidgetCatalog.isVaultRestricted(it.path) }.take(24).forEach { item ->
                        put(
                            JSONObject()
                                .put("path", item.path)
                                .put("name", item.name)
                                .put("sizeBytes", item.sizeBytes)
                                .put("lastModified", item.lastModified)
                                .put("isDirectory", item.isDirectory)
                                .put("category", item.category)
                                .put("extension", item.extension)
                        )
                    }
                },
            )
            put(
                "bookmarkedFolders",
                JSONArray().apply {
                    snapshot.bookmarkedFolders.filter { !WidgetCatalog.isVaultRestricted(it.path) }.forEach { b ->
                        put(JSONObject().put("label", b.label).put("path", b.path))
                    }
                },
            )
            put(
                "operations",
                JSONArray().apply {
                    snapshot.operations.forEach { op ->
                        put(
                            JSONObject()
                                .put("id", op.id)
                                .put("title", op.title)
                                .put("typeLabel", op.typeLabel)
                                .put("status", op.status)
                                .put("progress", op.progress.toDouble())
                                .put("processedBytes", op.processedBytes)
                                .put("totalBytes", op.totalBytes)
                                .put("currentItem", op.currentItem)
                                .put("canPause", op.canPause)
                                .put("canCancel", op.canCancel)
                                .put("isVaultSensitive", op.isVaultSensitive)
                        )
                    }
                },
            )
        }
        prefs.edit().putString(KEY_SNAPSHOT, obj.toString()).apply()
    }

    fun loadSnapshot(): WidgetSharedSnapshot {
        val raw = prefs.getString(KEY_SNAPSHOT, null)
        if (raw == null) {
            // Fast fallback reading actual StatFs if snapshot has not been persisted yet
            val root = Environment.getExternalStorageDirectory()
            val (total, free) = readStatFsSafe(root?.absolutePath ?: context.filesDir.absolutePath)
            val used = (total - free).coerceAtLeast(0L)
            val pct = if (total > 0L) ((used * 100L) / total).toInt().coerceIn(0, 100) else 0
            return WidgetSharedSnapshot(
                hasStoragePermission = false,
                totalBytes = total,
                usedBytes = used,
                freeBytes = free,
                usedPercent = pct,
                storageLabel = "Internal Storage",
                storageUpdatedAt = System.currentTimeMillis(),
            )
        }
        return runCatching {
            val obj = JSONObject(raw)
            val cleanupCats = mutableListOf<Pair<String, Long>>()
            val catsArr = obj.optJSONArray("cleanupCategories")
            if (catsArr != null) {
                for (i in 0 until catsArr.length()) {
                    val c = catsArr.optJSONObject(i) ?: continue
                    cleanupCats.add(c.optString("label") to c.optLong("bytes"))
                }
            }
            val recents = mutableListOf<WidgetFileEntry>()
            val recArr = obj.optJSONArray("recentItems")
            if (recArr != null) {
                for (i in 0 until recArr.length()) {
                    val r = recArr.optJSONObject(i) ?: continue
                    val p = r.optString("path", "")
                    if (p.isNotBlank() && !WidgetCatalog.isVaultRestricted(p)) {
                        recents.add(
                            WidgetFileEntry(
                                path = p,
                                name = r.optString("name", File(p).name),
                                sizeBytes = r.optLong("sizeBytes"),
                                lastModified = r.optLong("lastModified"),
                                isDirectory = r.optBoolean("isDirectory"),
                                category = r.optString("category", "OTHER"),
                                extension = r.optString("extension", ""),
                            )
                        )
                    }
                }
            }
            val bookmarks = mutableListOf<PinnedFolderEntry>()
            val bmArr = obj.optJSONArray("bookmarkedFolders")
            if (bmArr != null) {
                for (i in 0 until bmArr.length()) {
                    val b = bmArr.optJSONObject(i) ?: continue
                    val p = b.optString("path", "")
                    if (p.isNotBlank() && !WidgetCatalog.isVaultRestricted(p)) {
                        bookmarks.add(PinnedFolderEntry(b.optString("label", File(p).name.ifEmpty { p }), p))
                    }
                }
            }
            val ops = mutableListOf<WidgetOperationEntry>()
            val opArr = obj.optJSONArray("operations")
            if (opArr != null) {
                for (i in 0 until opArr.length()) {
                    val o = opArr.optJSONObject(i) ?: continue
                    ops.add(
                        WidgetOperationEntry(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            typeLabel = o.optString("typeLabel"),
                            status = o.optString("status"),
                            progress = o.optDouble("progress").toFloat(),
                            processedBytes = o.optLong("processedBytes"),
                            totalBytes = o.optLong("totalBytes"),
                            currentItem = o.optString("currentItem"),
                            canPause = o.optBoolean("canPause"),
                            canCancel = o.optBoolean("canCancel"),
                            isVaultSensitive = o.optBoolean("isVaultSensitive", false),
                        )
                    )
                }
            }
            WidgetSharedSnapshot(
                hasStoragePermission = obj.optBoolean("hasStoragePermission", false),
                totalBytes = obj.optLong("totalBytes"),
                usedBytes = obj.optLong("usedBytes"),
                freeBytes = obj.optLong("freeBytes"),
                usedPercent = obj.optInt("usedPercent"),
                storageLabel = obj.optString("storageLabel", "Internal Storage"),
                storageUpdatedAt = obj.optLong("storageUpdatedAt"),
                cleanupSavingsBytes = obj.optLong("cleanupSavingsBytes"),
                cleanupLastScanAt = obj.optLong("cleanupLastScanAt"),
                cleanupCategories = cleanupCats,
                recentItems = recents,
                bookmarkedFolders = bookmarks,
                operations = ops,
                refreshIntervalMinutes = obj.optInt("refreshIntervalMinutes", 30),
            )
        }.getOrDefault(WidgetSharedSnapshot())
    }

    fun setRefreshIntervalMinutes(minutes: Int) {
        val current = loadSnapshot()
        saveSnapshot(current.copy(refreshIntervalMinutes = minutes.coerceIn(15, 180)))
    }

    fun resolvePalette(config: WidgetInstanceConfig): ResolvedWidgetPalette {
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val appMode = loadAppThemeMode()
        val effectiveTheme = when (config.theme) {
            WidgetThemeChoice.FOLLOW_SYSTEM -> if (systemDark) WidgetThemeChoice.DARK else WidgetThemeChoice.LIGHT
            WidgetThemeChoice.FOLLOW_APP -> when (appMode) {
                AppThemeMode.LIGHT -> WidgetThemeChoice.LIGHT
                AppThemeMode.DARK -> WidgetThemeChoice.DARK
                AppThemeMode.AMOLED -> WidgetThemeChoice.AMOLED
                AppThemeMode.SYSTEM -> if (systemDark) WidgetThemeChoice.DARK else WidgetThemeChoice.LIGHT
            }
            else -> config.theme
        }

        val accentInt = config.accentHex.toInt()
        val alphaInt = (config.backgroundOpacity.coerceIn(0.25f, 1.0f) * 255).toInt()
        fun withAlpha(rgb: Int, alpha: Int = alphaInt): Int {
            return AndroidColor.argb(alpha, AndroidColor.red(rgb), AndroidColor.green(rgb), AndroidColor.blue(rgb))
        }

        return when (effectiveTheme) {
            WidgetThemeChoice.LIGHT -> ResolvedWidgetPalette(
                bgColorInt = withAlpha(0xFFF5F5F3.toInt()),
                surfaceColorInt = withAlpha(0xFFE8E8E6.toInt(), (alphaInt * 0.92f).toInt()),
                primaryTextInt = 0xFF111111.toInt(),
                secondaryTextInt = 0xFF666666.toInt(),
                accentInt = accentInt,
                inactiveDotInt = 0xFFD4D4D0.toInt(),
                dividerInt = 0xFFE0E0DC.toInt(),
                isDark = false,
            )
            WidgetThemeChoice.DARK -> ResolvedWidgetPalette(
                bgColorInt = withAlpha(0xFF151515.toInt()),
                surfaceColorInt = withAlpha(0xFF252525.toInt(), (alphaInt * 0.92f).toInt()),
                primaryTextInt = 0xFFFFFFFF.toInt(),
                secondaryTextInt = 0xFFAAAAAA.toInt(),
                accentInt = accentInt,
                inactiveDotInt = 0xFF333333.toInt(),
                dividerInt = 0xFF2B2B2B.toInt(),
                isDark = true,
            )
            WidgetThemeChoice.AMOLED -> ResolvedWidgetPalette(
                bgColorInt = withAlpha(0xFF000000.toInt()),
                surfaceColorInt = withAlpha(0xFF141414.toInt(), (alphaInt * 0.92f).toInt()),
                primaryTextInt = 0xFFFFFFFF.toInt(),
                secondaryTextInt = 0xFF999999.toInt(),
                accentInt = accentInt,
                inactiveDotInt = 0xFF2A2A2A.toInt(),
                dividerInt = 0xFF1F1F1F.toInt(),
                isDark = true,
            )
            WidgetThemeChoice.TRANSPARENT -> ResolvedWidgetPalette(
                bgColorInt = withAlpha(if (systemDark) 0xFF151515.toInt() else 0xFFF5F5F3.toInt(), (alphaInt * 0.68f).toInt()),
                surfaceColorInt = withAlpha(if (systemDark) 0xFF252525.toInt() else 0xFFE8E8E6.toInt(), (alphaInt * 0.58f).toInt()),
                primaryTextInt = if (systemDark) 0xFFFFFFFF.toInt() else 0xFF111111.toInt(),
                secondaryTextInt = if (systemDark) 0xFFCCCCCC.toInt() else 0xFF555555.toInt(),
                accentInt = accentInt,
                inactiveDotInt = if (systemDark) 0x55FFFFFF else 0x44111111,
                dividerInt = if (systemDark) 0x33FFFFFF else 0x22000000,
                isDark = systemDark,
            )
            else -> resolvePalette(config.copy(theme = WidgetThemeChoice.LIGHT))
        }
    }

    fun readStatFsSafe(path: String): Pair<Long, Long> {
        return runCatching {
            val f = File(path)
            val target = if (f.exists()) f.absolutePath else Environment.getExternalStorageDirectory().absolutePath
            val stat = StatFs(target)
            stat.totalBytes to stat.availableBytes
        }.getOrDefault(0L to 0L)
    }

    private fun jsonToStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val v = arr.optString(i, "")
                if (v.isNotBlank()) add(v)
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "filenode_widgets"
        private const val KEY_CONFIG_PREFIX = "widget_cfg_"
        private const val KEY_PRIVACY = "widget_privacy"
        private const val KEY_SNAPSHOT = "widget_snapshot"
        private const val KEY_APP_THEME = "widget_app_theme"
    }
}
