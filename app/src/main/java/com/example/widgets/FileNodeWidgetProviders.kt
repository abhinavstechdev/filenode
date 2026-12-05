package com.example.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.SystemClock

abstract class BaseFileNodeWidgetProvider(
    private val widgetType: FileNodeWidgetType,
) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { id ->
            val options = appWidgetManager.getAppWidgetOptions(id)
            val views = WidgetRemoteViewsBuilder.buildRemoteViews(context, id, widgetType, options)
            appWidgetManager.updateAppWidget(id, views)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val views = WidgetRemoteViewsBuilder.buildRemoteViews(context, appWidgetId, widgetType, newOptions)
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val store = WidgetPrefsStore(context)
        appWidgetIds.forEach { store.deleteConfig(it) }
    }
}

class StorageRingWidgetProvider : BaseFileNodeWidgetProvider(FileNodeWidgetType.STORAGE_RING)
class QuickLaunchWidgetProvider : BaseFileNodeWidgetProvider(FileNodeWidgetType.QUICK_LAUNCH)
class QuickActionsWidgetProvider : BaseFileNodeWidgetProvider(FileNodeWidgetType.QUICK_ACTIONS)
class RecentFilesWidgetProvider : BaseFileNodeWidgetProvider(FileNodeWidgetType.RECENT_FILES)
class PinnedFoldersWidgetProvider : BaseFileNodeWidgetProvider(FileNodeWidgetType.PINNED_FOLDERS)
class SmartCleanupWidgetProvider : BaseFileNodeWidgetProvider(FileNodeWidgetType.SMART_CLEANUP)
class OperationMonitorWidgetProvider : BaseFileNodeWidgetProvider(FileNodeWidgetType.OPERATION_MONITOR)

class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH_WIDGET -> {
                val store = WidgetPrefsStore(context)
                val cur = store.loadSnapshot()
                val root = Environment.getExternalStorageDirectory()
                val (total, free) = store.readStatFsSafe(root?.absolutePath ?: context.filesDir.absolutePath)
                val used = (total - free).coerceAtLeast(0L)
                val pct = if (total > 0L) ((used * 100L) / total).toInt().coerceIn(0, 100) else cur.usedPercent
                store.saveSnapshot(
                    cur.copy(
                        totalBytes = total,
                        usedBytes = used,
                        freeBytes = free,
                        usedPercent = pct,
                        storageUpdatedAt = System.currentTimeMillis(),
                    )
                )
                WidgetUpdateCoordinator.refreshAllInstalledWidgets(context)
            }
            ACTION_TOGGLE_PAUSE -> {
                val opId = intent.getStringExtra(EXTRA_OPERATION_ID) ?: return
                onOperationControlRequested?.invoke(opId, "toggle_pause")
                WidgetUpdateCoordinator.refreshType(context, FileNodeWidgetType.OPERATION_MONITOR)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_CONFIGURATION_CHANGED -> {
                WidgetUpdateCoordinator.refreshAllInstalledWidgets(context)
            }
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.filenode.WIDGET_REFRESH"
        const val ACTION_TOGGLE_PAUSE = "com.example.filenode.WIDGET_TOGGLE_PAUSE"
        const val EXTRA_OPERATION_ID = "op_id"

        @Volatile
        var onOperationControlRequested: ((opId: String, action: String) -> Unit)? = null
    }
}

object WidgetUpdateCoordinator {
    @Volatile
    private var lastMonitorPushMs = 0L

    fun providerClassFor(type: FileNodeWidgetType): Class<out AppWidgetProvider> = when (type) {
        FileNodeWidgetType.STORAGE_RING -> StorageRingWidgetProvider::class.java
        FileNodeWidgetType.QUICK_LAUNCH -> QuickLaunchWidgetProvider::class.java
        FileNodeWidgetType.QUICK_ACTIONS -> QuickActionsWidgetProvider::class.java
        FileNodeWidgetType.RECENT_FILES -> RecentFilesWidgetProvider::class.java
        FileNodeWidgetType.PINNED_FOLDERS -> PinnedFoldersWidgetProvider::class.java
        FileNodeWidgetType.SMART_CLEANUP -> SmartCleanupWidgetProvider::class.java
        FileNodeWidgetType.OPERATION_MONITOR -> OperationMonitorWidgetProvider::class.java
    }

    fun getInstalledWidgetIds(context: Context, type: FileNodeWidgetType): IntArray {
        val manager = AppWidgetManager.getInstance(context) ?: return IntArray(0)
        return runCatching {
            manager.getAppWidgetIds(ComponentName(context, providerClassFor(type)))
        }.getOrDefault(IntArray(0))
    }

    fun getInstalledWidgetCounts(context: Context): Map<FileNodeWidgetType, Int> {
        return FileNodeWidgetType.entries.associateWith { type ->
            getInstalledWidgetIds(context, type).size
        }
    }

    fun updateWidgetById(context: Context, appWidgetId: Int, type: FileNodeWidgetType) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val options = manager.getAppWidgetOptions(appWidgetId)
        val views = WidgetRemoteViewsBuilder.buildRemoteViews(context, appWidgetId, type, options)
        manager.updateAppWidget(appWidgetId, views)
    }

    fun refreshType(context: Context, type: FileNodeWidgetType) {
        val ids = getInstalledWidgetIds(context, type)
        if (ids.isEmpty()) return
        val manager = AppWidgetManager.getInstance(context) ?: return
        ids.forEach { id ->
            val options = manager.getAppWidgetOptions(id)
            val views = WidgetRemoteViewsBuilder.buildRemoteViews(context, id, type, options)
            manager.updateAppWidget(id, views)
        }
    }

    fun refreshOperationsThrottled(context: Context, force: Boolean = false) {
        val ids = getInstalledWidgetIds(context, FileNodeWidgetType.OPERATION_MONITOR)
        if (ids.isEmpty()) return
        val now = SystemClock.uptimeMillis()
        if (!force && (now - lastMonitorPushMs) < 900L) return
        lastMonitorPushMs = now
        refreshType(context, FileNodeWidgetType.OPERATION_MONITOR)
    }

    fun refreshAllInstalledWidgets(context: Context) {
        FileNodeWidgetType.entries.forEach { type ->
            refreshType(context, type)
        }
        refreshGeneratedPreviewsIfSupported(context)
    }

    fun refreshGeneratedPreviewsIfSupported(context: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val manager = AppWidgetManager.getInstance(context) ?: return
        runCatching {
            val method = AppWidgetManager::class.java.getMethod(
                "setWidgetPreview",
                ComponentName::class.java,
                Int::class.javaPrimitiveType,
                android.widget.RemoteViews::class.java,
            )
            FileNodeWidgetType.entries.forEach { type ->
                val provider = ComponentName(context, providerClassFor(type))
                val preview = WidgetRemoteViewsBuilder.buildPreviewRemoteViews(context, type)
                method.invoke(manager, provider, android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, preview)
            }
        }
    }

    fun canPinWidgets(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context) ?: return false
        return manager.isRequestPinAppWidgetSupported
    }

    fun requestPinWidget(context: Context, type: FileNodeWidgetType): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context) ?: return false
        if (!manager.isRequestPinAppWidgetSupported) return false
        val provider = ComponentName(context, providerClassFor(type))
        val callbackIntent = Intent(context, WidgetActionReceiver::class.java).apply {
            action = WidgetActionReceiver.ACTION_REFRESH_WIDGET
        }
        val successCallback = PendingIntent.getBroadcast(
            context,
            80_000 + type.ordinal,
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return manager.requestPinAppWidget(provider, null, successCallback)
    }
}
