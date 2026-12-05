package com.example.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.util.FormatUtils
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WidgetRemoteViewsBuilder {

    fun resolveSizeTier(options: Bundle?): WidgetSizeTier {
        if (options == null) return WidgetSizeTier.DEFAULT
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
        return when {
            minW < 150 && minH < 130 -> WidgetSizeTier.COMPACT
            minW >= 250 && minH >= 200 -> WidgetSizeTier.EXPANDED
            else -> WidgetSizeTier.DEFAULT
        }
    }

    fun buildPreviewRemoteViews(
        context: Context,
        type: FileNodeWidgetType,
        themeChoice: WidgetThemeChoice = WidgetThemeChoice.FOLLOW_APP,
        options: Bundle? = null,
    ): RemoteViews {
        val store = WidgetPrefsStore(context)
        val config = WidgetInstanceConfig(appWidgetId = -1, type = type, theme = themeChoice)
        val privacy = WidgetPrivacyConfig()
        val snapshot = WidgetPreviewData.storageSnapshot
        val palette = store.resolvePalette(config)
        val tier = resolveSizeTier(options)
        return buildForMode(context, -1, config, privacy, snapshot, palette, tier, options, isPreview = true)
    }

    fun buildRemoteViews(
        context: Context,
        appWidgetId: Int,
        type: FileNodeWidgetType,
        options: Bundle? = null,
    ): RemoteViews {
        val store = WidgetPrefsStore(context)
        val config = store.loadConfig(appWidgetId, type)
        val privacy = store.loadPrivacy()
        val snapshot = store.loadSnapshot()
        val palette = store.resolvePalette(config)
        val tier = resolveSizeTier(options)
        return buildForMode(context, appWidgetId, config, privacy, snapshot, palette, tier, options, isPreview = false)
    }

    private fun buildForMode(
        context: Context,
        appWidgetId: Int,
        config: WidgetInstanceConfig,
        privacy: WidgetPrivacyConfig,
        snapshot: WidgetSharedSnapshot,
        palette: ResolvedWidgetPalette,
        tier: WidgetSizeTier,
        options: Bundle?,
        isPreview: Boolean,
    ): RemoteViews {
        return when (config.type) {
            FileNodeWidgetType.STORAGE_RING -> buildStorageRing(context, appWidgetId, config, snapshot, palette, tier, options, isPreview)
            FileNodeWidgetType.QUICK_LAUNCH -> buildShortcutGrid(context, appWidgetId, config, palette, tier, options, isQuickActions = false)
            FileNodeWidgetType.QUICK_ACTIONS -> buildShortcutGrid(context, appWidgetId, config, palette, tier, options, isQuickActions = true)
            FileNodeWidgetType.RECENT_FILES -> buildRecentFiles(context, appWidgetId, config, privacy, snapshot, palette, tier, options, isPreview)
            FileNodeWidgetType.PINNED_FOLDERS -> buildPinnedFolders(context, appWidgetId, config, privacy, snapshot, palette, tier, options, isPreview)
            FileNodeWidgetType.SMART_CLEANUP -> buildSmartCleanup(context, appWidgetId, config, snapshot, palette, tier, options, isPreview)
            FileNodeWidgetType.OPERATION_MONITOR -> buildOperationMonitor(context, appWidgetId, config, snapshot, palette, tier, options)
        }
    }

    private fun applySurfaceBackground(
        context: Context,
        views: RemoteViews,
        config: WidgetInstanceConfig,
        palette: ResolvedWidgetPalette,
        options: Bundle?,
    ) {
        val wDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 220)?.coerceAtLeast(80) ?: 220
        val hDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160)?.coerceAtLeast(80) ?: 160
        val wPx = WidgetGraphicsRenderer.dpToPx(context, wDp.toFloat())
        val hPx = WidgetGraphicsRenderer.dpToPx(context, hDp.toFloat())
        val radiusPx = WidgetGraphicsRenderer.dpToPx(context, config.cornerRadiusDp.toFloat()).toFloat()
        val bgBmp = WidgetGraphicsRenderer.renderRoundedSurfaceBitmap(
            widthPx = wPx,
            heightPx = hPx,
            bgColorInt = palette.bgColorInt,
            borderColorInt = palette.dividerInt,
            cornerRadiusPx = radiusPx,
        )
        views.setImageViewBitmap(R.id.widget_bg_image, bgBmp)

        val showHeader = config.showTitle || config.showBranding
        views.setViewVisibility(R.id.widget_header_row, if (showHeader) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_brand_dots, if (config.showBranding) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_title_text, if (config.showTitle) View.VISIBLE else View.GONE)
        if (config.showBranding) {
            val brandBmp = WidgetGraphicsRenderer.renderBrandDotsBitmap(
                sizePx = WidgetGraphicsRenderer.dpToPx(context, 16f),
                dotColorInt = palette.primaryTextInt,
                accentColorInt = palette.accentInt,
            )
            views.setImageViewBitmap(R.id.widget_brand_dots, brandBmp)
        }
        views.setTextColor(R.id.widget_title_text, palette.secondaryTextInt)
    }

    private fun buildStorageRing(
        context: Context,
        appWidgetId: Int,
        config: WidgetInstanceConfig,
        snapshot: WidgetSharedSnapshot,
        palette: ResolvedWidgetPalette,
        tier: WidgetSizeTier,
        options: Bundle?,
        isPreview: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_storage_ring)
        applySurfaceBackground(context, views, config, palette, options)
        views.setTextViewText(R.id.widget_title_text, "STORAGE")

        val store = WidgetPrefsStore(context)
        val rootPath = if (isPreview) "" else config.storageRootPath
        val targetUnavailable = !isPreview && rootPath.isNotBlank() && !File(rootPath).exists()
        val (totalBytes, freeBytes) = if (!isPreview && rootPath.isNotBlank() && !targetUnavailable) {
            store.readStatFsSafe(rootPath)
        } else {
            snapshot.totalBytes to snapshot.freeBytes
        }
        val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
        val usedPct = if (isPreview) snapshot.usedPercent else if (totalBytes > 0L) ((usedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else snapshot.usedPercent

        val ringDp = when (tier) {
            WidgetSizeTier.COMPACT -> 68f
            WidgetSizeTier.DEFAULT -> 88f
            WidgetSizeTier.EXPANDED -> 108f
        }
        val ringBmp = WidgetGraphicsRenderer.renderStorageRingBitmap(
            sizePx = WidgetGraphicsRenderer.dpToPx(context, ringDp),
            usedPercent = usedPct,
            palette = palette,
            doubleRing = config.doubleRingStyle,
            useDotMatrixText = config.useDotMatrixTypography,
        )
        views.setImageViewBitmap(R.id.widget_storage_ring_img, ringBmp)
        views.setInt(R.id.widget_refresh_btn, "setColorFilter", palette.secondaryTextInt)
        views.setOnClickPendingIntent(
            R.id.widget_refresh_btn,
            buildBroadcastPendingIntent(context, appWidgetId, WidgetActionReceiver.ACTION_REFRESH_WIDGET),
        )

        if (targetUnavailable) {
            views.setTextViewText(R.id.widget_storage_primary, "Storage unavailable")
            views.setTextViewText(R.id.widget_storage_secondary, "Tap to reconfigure")
            views.setTextColor(R.id.widget_storage_primary, palette.accentInt)
            views.setTextColor(R.id.widget_storage_secondary, palette.secondaryTextInt)
            views.setOnClickPendingIntent(
                R.id.widget_root,
                WidgetDeepLinkContract.buildConfigPendingIntent(context, appWidgetId, FileNodeWidgetType.STORAGE_RING),
            )
            return views
        }

        val label = if (rootPath.isNotBlank()) File(rootPath).name.ifEmpty { snapshot.storageLabel } else snapshot.storageLabel
        val freeText = FormatUtils.formatBytes(freeBytes)
        val totalText = FormatUtils.formatBytes(totalBytes)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(snapshot.storageUpdatedAt.takeIf { it > 0 } ?: System.currentTimeMillis()))

        views.setTextViewText(R.id.widget_storage_primary, if (tier == WidgetSizeTier.COMPACT) "$freeText free" else "$freeText free · $label")
        views.setTextViewText(
            R.id.widget_storage_secondary,
            if (isPreview) "${FormatUtils.formatBytes(usedBytes)} / $totalText"
            else "${FormatUtils.formatBytes(usedBytes)} / $totalText · $timeFmt",
        )
        views.setTextColor(R.id.widget_storage_primary, palette.primaryTextInt)
        views.setTextColor(R.id.widget_storage_secondary, palette.secondaryTextInt)
        views.setViewVisibility(R.id.widget_storage_primary, if (tier == WidgetSizeTier.COMPACT && !config.showSecondaryInfo) View.GONE else View.VISIBLE)
        views.setViewVisibility(R.id.widget_storage_secondary, if (config.showSecondaryInfo && tier != WidgetSizeTier.COMPACT) View.VISIBLE else View.GONE)

        if (!isPreview && !snapshot.hasStoragePermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            views.setViewVisibility(R.id.widget_permission_cta, View.VISIBLE)
            views.setTextColor(R.id.widget_permission_cta, palette.accentInt)
            views.setOnClickPendingIntent(
                R.id.widget_permission_cta,
                WidgetDeepLinkContract.buildPendingIntent(context, 10_000 + appWidgetId, WidgetDeepLinkContract.ACTION_GRANT_PERMISSION),
            )
        } else {
            views.setViewVisibility(R.id.widget_permission_cta, View.GONE)
        }

        views.setOnClickPendingIntent(
            R.id.widget_root,
            WidgetDeepLinkContract.buildPendingIntent(context, 11_000 + appWidgetId, WidgetDeepLinkContract.ACTION_OPEN_ANALYZER),
        )
        return views
    }

    private fun buildShortcutGrid(
        context: Context,
        appWidgetId: Int,
        config: WidgetInstanceConfig,
        palette: ResolvedWidgetPalette,
        tier: WidgetSizeTier,
        options: Bundle?,
        isQuickActions: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_shortcut_grid)
        applySurfaceBackground(context, views, config, palette, options)
        views.setTextViewText(R.id.widget_title_text, if (isQuickActions) "QUICK ACTIONS" else "QUICK LAUNCH")
        views.setInt(R.id.widget_config_btn, "setColorFilter", palette.secondaryTextInt)
        views.setOnClickPendingIntent(
            R.id.widget_config_btn,
            WidgetDeepLinkContract.buildConfigPendingIntent(context, appWidgetId, config.type),
        )

        val ids = if (isQuickActions) config.quickActions else config.launchShortcuts
        val catalog = if (isQuickActions) WidgetCatalog.quickActionChoices else WidgetCatalog.launchShortcuts
        val slotContainers = listOf(R.id.slot_1, R.id.slot_2, R.id.slot_3, R.id.slot_4)
        val slotIcons = listOf(R.id.slot_1_icon, R.id.slot_2_icon, R.id.slot_3_icon, R.id.slot_4_icon)
        val slotLabels = listOf(R.id.slot_1_label, R.id.slot_2_label, R.id.slot_3_label, R.id.slot_4_label)

        val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110) ?: 110
        val singleRowMode = minH < 95
        views.setViewVisibility(R.id.row_2, if (singleRowMode) View.GONE else View.VISIBLE)

        for (i in 0 until 4) {
            val shortcutId = ids.getOrNull(i) ?: catalog[i % catalog.size].id
            val meta = catalog.firstOrNull { it.id == shortcutId } ?: WidgetShortcutMeta(shortcutId, shortcutId, shortcutId)
            val action = WidgetDeepLinkContract.shortcutIdToAction(shortcutId)
            val iconRes = iconForShortcut(shortcutId)
            val isAccentTile = (i == 0 && isQuickActions) || shortcutId == "vault"

            val tileDrawable = when {
                palette.bgColorInt == 0xFF000000.toInt() -> R.drawable.widget_tile_amoled
                palette.isDark -> R.drawable.widget_tile_dark
                else -> R.drawable.widget_tile_light
            }
            views.setInt(slotContainers[i], "setBackgroundResource", tileDrawable)
            views.setImageViewResource(slotIcons[i], iconRes)
            views.setInt(slotIcons[i], "setColorFilter", if (isAccentTile) palette.accentInt else palette.primaryTextInt)
            views.setTextViewText(slotLabels[i], meta.shortLabel)
            views.setTextColor(slotLabels[i], palette.primaryTextInt)
            views.setTextViewTextSize(slotLabels[i], TypedValue.COMPLEX_UNIT_SP, 11f * config.textScale)
            views.setViewVisibility(slotLabels[i], if (tier == WidgetSizeTier.COMPACT && !config.showSecondaryInfo) View.GONE else View.VISIBLE)

            val reqCode = 20_000 + appWidgetId * 10 + i
            views.setOnClickPendingIntent(
                slotContainers[i],
                WidgetDeepLinkContract.buildPendingIntent(
                    context = context,
                    requestCode = reqCode,
                    action = action,
                    requireAuth = shortcutId == "vault",
                ),
            )
        }
        return views
    }

    private fun buildRecentFiles(
        context: Context,
        appWidgetId: Int,
        config: WidgetInstanceConfig,
        privacy: WidgetPrivacyConfig,
        snapshot: WidgetSharedSnapshot,
        palette: ResolvedWidgetPalette,
        tier: WidgetSizeTier,
        options: Bundle?,
        isPreview: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_list_panel)
        applySurfaceBackground(context, views, config, palette, options)
        views.setTextViewText(R.id.widget_title_text, "RECENT FILES")
        views.setTextViewText(R.id.widget_action_link, "View All")
        views.setTextColor(R.id.widget_action_link, palette.accentInt)
        views.setInt(R.id.widget_config_btn, "setColorFilter", palette.secondaryTextInt)

        views.setOnClickPendingIntent(
            R.id.widget_action_link,
            WidgetDeepLinkContract.buildPendingIntent(context, 30_000 + appWidgetId, WidgetDeepLinkContract.ACTION_OPEN_RECENT_FILES),
        )
        views.setOnClickPendingIntent(
            R.id.widget_config_btn,
            WidgetDeepLinkContract.buildConfigPendingIntent(context, appWidgetId, FileNodeWidgetType.RECENT_FILES),
        )

        if (!isPreview && !snapshot.hasStoragePermission) {
            showEmptyState(
                views = views,
                palette = palette,
                title = "Storage access needed",
                cta = "Grant Access",
                pendingIntent = WidgetDeepLinkContract.buildPendingIntent(context, 31_000 + appWidgetId, WidgetDeepLinkContract.ACTION_GRANT_PERMISSION),
            )
            return views
        }

        val maxRows = when (tier) {
            WidgetSizeTier.COMPACT -> 2
            WidgetSizeTier.DEFAULT -> config.recentMaxItems.coerceAtMost(3)
            WidgetSizeTier.EXPANDED -> config.recentMaxItems.coerceAtMost(4)
        }

        val filtered = if (isPreview) {
            snapshot.recentItems.take(4)
        } else {
            snapshot.recentItems
                .asSequence()
                .filter { entry -> !WidgetCatalog.isVaultRestricted(entry.path) }
                .filter { entry -> !privacy.excludeHiddenFiles || !entry.name.startsWith(".") }
                .filter { entry -> privacy.excludedDirectories.none { dir -> entry.path.startsWith(dir) } }
                .filter { entry ->
                    when (config.recentSourceMode) {
                        RecentSourceMode.DOWNLOADS -> entry.path.contains("/Download", ignoreCase = true)
                        RecentSourceMode.FOLDERS -> entry.isDirectory
                        RecentSourceMode.ARCHIVES -> entry.category == "ARCHIVES"
                        else -> true
                    }
                }
                .filter { entry ->
                    config.recentCategoryFilter == "ALL" || entry.category.equals(config.recentCategoryFilter, ignoreCase = true)
                }
                .filter { entry -> File(entry.path).exists() }
                .let { seq -> if (config.recentSortBySize) seq.sortedByDescending { it.sizeBytes } else seq }
                .take(maxRows)
                .toList()
        }

        if (filtered.isEmpty()) {
            showEmptyState(
                views = views,
                palette = palette,
                title = "No recent files",
                cta = "Browse Files",
                pendingIntent = WidgetDeepLinkContract.buildPendingIntent(context, 32_000 + appWidgetId, WidgetDeepLinkContract.ACTION_OPEN_FILES),
            )
            return views
        }

        views.setViewVisibility(R.id.widget_empty_container, View.GONE)
        views.setViewVisibility(R.id.widget_rows_container, View.VISIBLE)

        val rowIds = listOf(R.id.list_row_1, R.id.list_row_2, R.id.list_row_3, R.id.list_row_4)
        val iconIds = listOf(R.id.list_row_1_icon, R.id.list_row_2_icon, R.id.list_row_3_icon, R.id.list_row_4_icon)
        val titleIds = listOf(R.id.list_row_1_title, R.id.list_row_2_title, R.id.list_row_3_title, R.id.list_row_4_title)
        val metaIds = listOf(R.id.list_row_1_meta, R.id.list_row_2_meta, R.id.list_row_3_meta, R.id.list_row_4_meta)

        for (i in 0 until 4) {
            val item = filtered.getOrNull(i)
            if (item == null) {
                views.setViewVisibility(rowIds[i], View.GONE)
            } else {
                views.setViewVisibility(rowIds[i], View.VISIBLE)
                val maskName = privacy.hideFilenames || config.recentFilenamePrivacy
                val displayTitle = if (maskName) WidgetCatalog.maskFilename(item.name) else item.name
                views.setTextViewText(titleIds[i], displayTitle)
                views.setTextColor(titleIds[i], palette.primaryTextInt)
                views.setTextViewTextSize(titleIds[i], TypedValue.COMPLEX_UNIT_SP, 12f * config.textScale)

                val showMeta = config.showSecondaryInfo && !privacy.hideFileSizes && tier != WidgetSizeTier.COMPACT
                views.setViewVisibility(metaIds[i], if (showMeta) View.VISIBLE else View.GONE)
                views.setTextViewText(metaIds[i], if (item.isDirectory) "Folder" else FormatUtils.formatBytes(item.sizeBytes))
                views.setTextColor(metaIds[i], palette.secondaryTextInt)

                views.setImageViewResource(iconIds[i], if (item.isDirectory) R.drawable.ic_widget_folder else R.drawable.ic_widget_file)
                views.setInt(iconIds[i], "setColorFilter", palette.primaryTextInt)

                val action = if (item.isDirectory) WidgetDeepLinkContract.ACTION_OPEN_FOLDER else WidgetDeepLinkContract.ACTION_OPEN_VIEWER
                views.setOnClickPendingIntent(
                    rowIds[i],
                    WidgetDeepLinkContract.buildPendingIntent(
                        context = context,
                        requestCode = 33_000 + appWidgetId * 10 + i,
                        action = action,
                        targetPath = item.path,
                        requireAuth = privacy.requireAuthOnOpen,
                    ),
                )
            }
        }
        return views
    }

    private fun buildPinnedFolders(
        context: Context,
        appWidgetId: Int,
        config: WidgetInstanceConfig,
        privacy: WidgetPrivacyConfig,
        snapshot: WidgetSharedSnapshot,
        palette: ResolvedWidgetPalette,
        tier: WidgetSizeTier,
        options: Bundle?,
        isPreview: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_list_panel)
        applySurfaceBackground(context, views, config, palette, options)
        views.setTextViewText(R.id.widget_title_text, "PINNED FOLDERS")
        views.setTextViewText(R.id.widget_action_link, "Configure")
        views.setTextColor(R.id.widget_action_link, palette.accentInt)
        views.setInt(R.id.widget_config_btn, "setColorFilter", palette.secondaryTextInt)

        val configPi = WidgetDeepLinkContract.buildConfigPendingIntent(context, appWidgetId, FileNodeWidgetType.PINNED_FOLDERS)
        views.setOnClickPendingIntent(R.id.widget_action_link, configPi)
        views.setOnClickPendingIntent(R.id.widget_config_btn, configPi)

        val validFolders = if (isPreview) {
            snapshot.bookmarkedFolders.take(4)
        } else {
            val defaultFolders = buildList {
                val ext = Environment.getExternalStorageDirectory()
                if (ext != null && ext.exists()) {
                    listOf("Download", "Documents", "Pictures").forEach { sub ->
                        val f = File(ext, sub)
                        if (f.exists() && f.isDirectory) add(PinnedFolderEntry(sub, f.absolutePath))
                    }
                }
            }

            val rawList = when {
                config.syncWithBookmarks && snapshot.bookmarkedFolders.isNotEmpty() -> snapshot.bookmarkedFolders
                config.pinnedFolders.isNotEmpty() -> config.pinnedFolders
                else -> defaultFolders
            }

            val maxRows = when (tier) {
                WidgetSizeTier.COMPACT -> 2
                WidgetSizeTier.DEFAULT -> 3
                WidgetSizeTier.EXPANDED -> 4
            }

            rawList
                .filter { !WidgetCatalog.isVaultRestricted(it.path) && File(it.path).exists() }
                .take(maxRows)
        }

        if (validFolders.isEmpty()) {
            showEmptyState(
                views = views,
                palette = palette,
                title = "No pinned folders",
                cta = "Choose Folders",
                pendingIntent = configPi,
            )
            return views
        }

        views.setViewVisibility(R.id.widget_empty_container, View.GONE)
        views.setViewVisibility(R.id.widget_rows_container, View.VISIBLE)

        val rowIds = listOf(R.id.list_row_1, R.id.list_row_2, R.id.list_row_3, R.id.list_row_4)
        val iconIds = listOf(R.id.list_row_1_icon, R.id.list_row_2_icon, R.id.list_row_3_icon, R.id.list_row_4_icon)
        val titleIds = listOf(R.id.list_row_1_title, R.id.list_row_2_title, R.id.list_row_3_title, R.id.list_row_4_title)
        val metaIds = listOf(R.id.list_row_1_meta, R.id.list_row_2_meta, R.id.list_row_3_meta, R.id.list_row_4_meta)

        for (i in 0 until 4) {
            val folder = validFolders.getOrNull(i)
            if (folder == null) {
                views.setViewVisibility(rowIds[i], View.GONE)
            } else {
                views.setViewVisibility(rowIds[i], View.VISIBLE)
                val title = if (privacy.hideFilenames) WidgetCatalog.maskFilename(folder.label) else folder.label
                views.setTextViewText(titleIds[i], title)
                views.setTextColor(titleIds[i], palette.primaryTextInt)
                views.setTextViewTextSize(titleIds[i], TypedValue.COMPLEX_UNIT_SP, 12f * config.textScale)

                val showCount = config.pinnedShowItemCount && config.showSecondaryInfo && tier != WidgetSizeTier.COMPACT
                views.setViewVisibility(metaIds[i], if (showCount) View.VISIBLE else View.GONE)
                if (showCount) {
                    val count = if (isPreview) {
                        WidgetPreviewData.pinnedItemCounts[folder.path] ?: 0
                    } else {
                        WidgetCatalog.safeChildCount(folder.path)
                    }
                    views.setTextViewText(metaIds[i], "$count items")
                    views.setTextColor(metaIds[i], palette.secondaryTextInt)
                }
                views.setImageViewResource(iconIds[i], R.drawable.ic_widget_folder)
                views.setInt(iconIds[i], "setColorFilter", palette.primaryTextInt)

                views.setOnClickPendingIntent(
                    rowIds[i],
                    WidgetDeepLinkContract.buildPendingIntent(
                        context = context,
                        requestCode = 40_000 + appWidgetId * 10 + i,
                        action = WidgetDeepLinkContract.ACTION_OPEN_FOLDER,
                        targetPath = folder.path,
                        requireAuth = privacy.requireAuthOnOpen,
                    ),
                )
            }
        }
        return views
    }

    private fun buildSmartCleanup(
        context: Context,
        appWidgetId: Int,
        config: WidgetInstanceConfig,
        snapshot: WidgetSharedSnapshot,
        palette: ResolvedWidgetPalette,
        tier: WidgetSizeTier,
        options: Bundle?,
        isPreview: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_smart_cleanup)
        applySurfaceBackground(context, views, config, palette, options)
        views.setTextViewText(R.id.widget_title_text, "SMART CLEANUP")
        views.setInt(R.id.widget_refresh_btn, "setColorFilter", palette.secondaryTextInt)
        views.setOnClickPendingIntent(
            R.id.widget_refresh_btn,
            buildBroadcastPendingIntent(context, appWidgetId, WidgetActionReceiver.ACTION_REFRESH_WIDGET),
        )

        val hasScan = isPreview || snapshot.cleanupLastScanAt > 0L
        val savingsText = if (hasScan) FormatUtils.formatBytes(snapshot.cleanupSavingsBytes) else "No scan yet"
        val scanTimeText = when {
            isPreview -> "Potential space savings"
            hasScan -> {
                val ageHrs = ((System.currentTimeMillis() - snapshot.cleanupLastScanAt) / 3_600_000L)
                val stamp = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(snapshot.cleanupLastScanAt))
                if (ageHrs >= 24) "Outdated · Last scan $stamp" else "Last scan $stamp"
            }
            else -> "Run Storage Analyzer to detect reclaimable space"
        }

        views.setTextViewText(R.id.cleanup_savings_value, savingsText)
        views.setTextColor(R.id.cleanup_savings_value, if (hasScan && snapshot.cleanupSavingsBytes > 0L) palette.accentInt else palette.primaryTextInt)
        views.setTextViewText(R.id.cleanup_subtitle, scanTimeText)
        views.setTextColor(R.id.cleanup_subtitle, palette.secondaryTextInt)

        val dotsBmp = WidgetGraphicsRenderer.renderCleanupDotsBitmap(
            widthPx = WidgetGraphicsRenderer.dpToPx(context, 240f),
            heightPx = WidgetGraphicsRenderer.dpToPx(context, 16f),
            categories = snapshot.cleanupCategories,
            palette = palette,
        )
        views.setImageViewBitmap(R.id.cleanup_dots_bar, dotsBmp)

        val catSummary = if (hasScan && snapshot.cleanupCategories.isNotEmpty() && config.cleanupShowCategories) {
            snapshot.cleanupCategories.take(3).joinToString(" · ") { (label, bytes) ->
                "$label ${FormatUtils.formatBytes(bytes)}"
            }
        } else {
            ""
        }
        views.setTextViewText(R.id.cleanup_categories_text, catSummary)
        views.setTextColor(R.id.cleanup_categories_text, palette.secondaryTextInt)
        views.setViewVisibility(
            R.id.cleanup_categories_text,
            if (catSummary.isNotBlank() && tier != WidgetSizeTier.COMPACT) View.VISIBLE else View.GONE,
        )

        views.setTextColor(R.id.cleanup_scan_btn, palette.primaryTextInt)
        views.setTextColor(R.id.cleanup_review_btn, palette.accentInt)
        views.setOnClickPendingIntent(
            R.id.cleanup_scan_btn,
            WidgetDeepLinkContract.buildPendingIntent(context, 50_000 + appWidgetId, WidgetDeepLinkContract.ACTION_QUICK_SCAN_STORAGE),
        )
        views.setOnClickPendingIntent(
            R.id.cleanup_review_btn,
            WidgetDeepLinkContract.buildPendingIntent(context, 51_000 + appWidgetId, WidgetDeepLinkContract.ACTION_OPEN_CLEANUP),
        )
        views.setOnClickPendingIntent(
            R.id.widget_root,
            WidgetDeepLinkContract.buildPendingIntent(context, 52_000 + appWidgetId, WidgetDeepLinkContract.ACTION_OPEN_CLEANUP),
        )
        return views
    }

    private fun buildOperationMonitor(
        context: Context,
        appWidgetId: Int,
        config: WidgetInstanceConfig,
        snapshot: WidgetSharedSnapshot,
        palette: ResolvedWidgetPalette,
        tier: WidgetSizeTier,
        options: Bundle?,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_operation_monitor)
        applySurfaceBackground(context, views, config, palette, options)
        views.setTextViewText(R.id.widget_title_text, "FILENODE ACTIVITY")
        views.setTextColor(R.id.monitor_queue_link, palette.accentInt)
        views.setOnClickPendingIntent(
            R.id.monitor_queue_link,
            WidgetDeepLinkContract.buildPendingIntent(context, 60_000 + appWidgetId, WidgetDeepLinkContract.ACTION_OPEN_OPERATIONS),
        )
        views.setOnClickPendingIntent(
            R.id.widget_root,
            WidgetDeepLinkContract.buildPendingIntent(context, 61_000 + appWidgetId, WidgetDeepLinkContract.ACTION_OPEN_OPERATIONS),
        )

        val visibleOps = snapshot.operations.filter { op ->
            !op.isVaultSensitive || config.monitorShowPrivateIndicator
        }
        val activeOps = visibleOps.filter { it.status == "RUNNING" || it.status == "PAUSED" }
        val primary = activeOps.firstOrNull() ?: visibleOps.firstOrNull()

        if (primary == null) {
            views.setViewVisibility(R.id.monitor_idle_container, View.VISIBLE)
            views.setViewVisibility(R.id.monitor_active_container, View.GONE)
            views.setInt(R.id.monitor_idle_icon, "setColorFilter", palette.secondaryTextInt)
            views.setTextViewText(R.id.monitor_idle_title, "No active tasks")
            views.setTextColor(R.id.monitor_idle_title, palette.primaryTextInt)
            views.setTextViewText(R.id.monitor_idle_cta, if (tier == WidgetSizeTier.COMPACT) "View queue" else "Open Queue")
            views.setTextColor(R.id.monitor_idle_cta, palette.accentInt)
            return views
        }

        views.setViewVisibility(R.id.monitor_idle_container, View.GONE)
        views.setViewVisibility(R.id.monitor_active_container, View.VISIBLE)

        val pct = (primary.progress * 100f).toInt().coerceIn(0, 100)
        val ringBmp = WidgetGraphicsRenderer.renderStorageRingBitmap(
            sizePx = WidgetGraphicsRenderer.dpToPx(context, 64f),
            usedPercent = pct,
            palette = palette,
            doubleRing = false,
            useDotMatrixText = config.useDotMatrixTypography,
        )
        views.setImageViewBitmap(R.id.monitor_ring_img, ringBmp)

        val safeTitle = if (primary.isVaultSensitive) "Private Background Task" else primary.title
        val safeItem = if (primary.isVaultSensitive) "Protected operation" else primary.currentItem.ifBlank { primary.status }
        val extraCount = (activeOps.size - 1).coerceAtLeast(0)
        val sizeSummary = if (!primary.isVaultSensitive && primary.totalBytes > 0L) {
            "${FormatUtils.formatBytes(primary.processedBytes)} / ${FormatUtils.formatBytes(primary.totalBytes)}"
        } else {
            primary.status
        }
        val metaLine = if (extraCount > 0) "$sizeSummary · +$extraCount running" else sizeSummary

        views.setTextViewText(R.id.monitor_op_title, safeTitle)
        views.setTextViewText(R.id.monitor_op_item, safeItem)
        views.setTextViewText(R.id.monitor_op_meta, metaLine)
        views.setTextColor(R.id.monitor_op_title, palette.primaryTextInt)
        views.setTextColor(R.id.monitor_op_item, palette.secondaryTextInt)
        views.setTextColor(R.id.monitor_op_meta, palette.secondaryTextInt)

        val isRunningOrPaused = primary.status == "RUNNING" || primary.status == "PAUSED"
        val showControls = isRunningOrPaused && (primary.canPause || primary.canCancel) && tier != WidgetSizeTier.COMPACT
        views.setViewVisibility(R.id.monitor_controls_row, if (showControls) View.VISIBLE else View.GONE)
        if (showControls) {
            views.setViewVisibility(R.id.monitor_pause_resume_btn, if (primary.canPause) View.VISIBLE else View.GONE)
            views.setImageViewResource(
                R.id.monitor_pause_resume_btn,
                if (primary.status == "PAUSED") R.drawable.ic_widget_play else R.drawable.ic_widget_pause,
            )
            views.setInt(R.id.monitor_pause_resume_btn, "setColorFilter", palette.primaryTextInt)
            views.setOnClickPendingIntent(
                R.id.monitor_pause_resume_btn,
                buildBroadcastPendingIntent(context, appWidgetId, WidgetActionReceiver.ACTION_TOGGLE_PAUSE, primary.id),
            )
            views.setViewVisibility(R.id.monitor_cancel_btn, if (primary.canCancel) View.VISIBLE else View.GONE)
            views.setInt(R.id.monitor_cancel_btn, "setColorFilter", palette.accentInt)
            views.setOnClickPendingIntent(
                R.id.monitor_cancel_btn,
                WidgetDeepLinkContract.buildPendingIntent(
                    context = context,
                    requestCode = 62_000 + appWidgetId,
                    action = WidgetDeepLinkContract.ACTION_OPEN_OPERATIONS,
                    targetPath = primary.id,
                ),
            )
        }
        return views
    }

    private fun showEmptyState(
        views: RemoteViews,
        palette: ResolvedWidgetPalette,
        title: String,
        cta: String,
        pendingIntent: PendingIntent,
    ) {
        views.setViewVisibility(R.id.widget_rows_container, View.GONE)
        views.setViewVisibility(R.id.widget_empty_container, View.VISIBLE)
        views.setTextViewText(R.id.widget_empty_title, title)
        views.setTextViewText(R.id.widget_empty_cta, cta)
        views.setTextColor(R.id.widget_empty_title, palette.secondaryTextInt)
        views.setTextColor(R.id.widget_empty_cta, palette.accentInt)
        views.setOnClickPendingIntent(R.id.widget_empty_cta, pendingIntent)
    }

    private fun buildBroadcastPendingIntent(
        context: Context,
        appWidgetId: Int,
        action: String,
        opId: String? = null,
    ): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).apply {
            this.action = action
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            if (opId != null) putExtra(WidgetActionReceiver.EXTRA_OPERATION_ID, opId)
        }
        return PendingIntent.getBroadcast(
            context,
            70_000 + appWidgetId + action.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun iconForShortcut(id: String): Int = when (id) {
        "files", "open_downloads" -> R.drawable.ic_widget_folder
        "archive", "compress", "extract" -> R.drawable.ic_widget_archive
        "hidden" -> R.drawable.ic_widget_hidden
        "vault" -> R.drawable.ic_widget_vault
        "search" -> R.drawable.ic_widget_search
        "analyzer", "cleanup", "duplicates", "large_files", "scan_storage" -> R.drawable.ic_widget_analyzer
        "create_folder" -> R.drawable.ic_widget_add_folder
        "create_file" -> R.drawable.ic_widget_add_file
        "operations" -> R.drawable.ic_widget_storage
        else -> R.drawable.ic_widget_tools
    }
}
