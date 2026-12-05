package com.example.widgets

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.MainActivity

object WidgetDeepLinkContract {
    const val EXTRA_WIDGET_ACTION = "filenode_widget_action"
    const val EXTRA_WIDGET_TARGET_PATH = "filenode_widget_target_path"
    const val EXTRA_WIDGET_REQUIRE_AUTH = "filenode_widget_require_auth"

    // Screen / Shortcut Destinations
    const val ACTION_OPEN_HOME = "open_home"
    const val ACTION_OPEN_FILES = "open_files"
    const val ACTION_OPEN_FOLDER = "open_folder"
    const val ACTION_OPEN_ARCHIVE = "open_archive"
    const val ACTION_OPEN_HIDDEN = "open_hidden"
    const val ACTION_OPEN_VAULT = "open_vault"
    const val ACTION_OPEN_ANALYZER = "open_analyzer"
    const val ACTION_OPEN_CLEANUP = "open_cleanup"
    const val ACTION_OPEN_DUPLICATES = "open_duplicates"
    const val ACTION_OPEN_LARGE_FILES = "open_large_files"
    const val ACTION_OPEN_TOOLS = "open_tools"
    const val ACTION_OPEN_SEARCH = "open_search"
    const val ACTION_OPEN_RECENT_FILES = "open_recent_files"
    const val ACTION_OPEN_VIEWER = "open_viewer"
    const val ACTION_OPEN_APPS = "open_apps"
    const val ACTION_OPEN_NETWORK = "open_network"
    const val ACTION_OPEN_RECYCLE_BIN = "open_recycle_bin"
    const val ACTION_OPEN_OPERATIONS = "open_operations"
    const val ACTION_GRANT_PERMISSION = "grant_permission"

    // Quick Action Flows (open Universal File/Folder Picker or direct dialog)
    const val ACTION_QUICK_CREATE_FOLDER = "quick_create_folder"
    const val ACTION_QUICK_CREATE_FILE = "quick_create_file"
    const val ACTION_QUICK_COMPRESS = "quick_compress"
    const val ACTION_QUICK_EXTRACT = "quick_extract"
    const val ACTION_QUICK_IMPORT = "quick_import"
    const val ACTION_QUICK_BATCH_RENAME = "quick_batch_rename"
    const val ACTION_QUICK_CHECKSUM = "quick_checksum"
    const val ACTION_QUICK_INSPECTOR = "quick_inspector"
    const val ACTION_QUICK_COMPARE = "quick_compare"
    const val ACTION_QUICK_SPLIT_MERGE = "quick_split_merge"
    const val ACTION_QUICK_SCAN_STORAGE = "quick_scan_storage"
    const val ACTION_QUICK_SEND_FILES = "quick_send_files"
    const val ACTION_QUICK_RECEIVE_FILES = "quick_receive_files"
    const val ACTION_QUICK_OPEN_DOWNLOADS = "quick_open_downloads"

    fun shortcutIdToAction(id: String): String = when (id) {
        "home" -> ACTION_OPEN_HOME
        "files" -> ACTION_OPEN_FILES
        "archive" -> ACTION_OPEN_ARCHIVE
        "hidden" -> ACTION_OPEN_HIDDEN
        "vault" -> ACTION_OPEN_VAULT
        "analyzer" -> ACTION_OPEN_ANALYZER
        "tools" -> ACTION_OPEN_TOOLS
        "search" -> ACTION_OPEN_SEARCH
        "cleanup" -> ACTION_OPEN_CLEANUP
        "duplicates" -> ACTION_OPEN_DUPLICATES
        "large_files" -> ACTION_OPEN_LARGE_FILES
        "app_manager" -> ACTION_OPEN_APPS
        "network_share" -> ACTION_OPEN_NETWORK
        "recycle_bin" -> ACTION_OPEN_RECYCLE_BIN
        "operations" -> ACTION_OPEN_OPERATIONS
        "create_folder" -> ACTION_QUICK_CREATE_FOLDER
        "create_file" -> ACTION_QUICK_CREATE_FILE
        "compress" -> ACTION_QUICK_COMPRESS
        "extract" -> ACTION_QUICK_EXTRACT
        "import_files" -> ACTION_QUICK_IMPORT
        "batch_rename" -> ACTION_QUICK_BATCH_RENAME
        "checksum" -> ACTION_QUICK_CHECKSUM
        "inspector" -> ACTION_QUICK_INSPECTOR
        "file_compare" -> ACTION_QUICK_COMPARE
        "split_merge" -> ACTION_QUICK_SPLIT_MERGE
        "scan_storage" -> ACTION_QUICK_SCAN_STORAGE
        "send_files" -> ACTION_QUICK_SEND_FILES
        "receive_files" -> ACTION_QUICK_RECEIVE_FILES
        "open_downloads" -> ACTION_QUICK_OPEN_DOWNLOADS
        else -> ACTION_OPEN_FILES
    }

    fun buildActivityIntent(
        context: Context,
        action: String,
        targetPath: String? = null,
        requireAuth: Boolean = false,
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            this.action = "com.example.filenode.WIDGET_ACTION.$action"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_WIDGET_ACTION, action)
            if (!targetPath.isNullOrBlank()) {
                putExtra(EXTRA_WIDGET_TARGET_PATH, targetPath)
            }
            putExtra(EXTRA_WIDGET_REQUIRE_AUTH, requireAuth)
        }
    }

    fun buildPendingIntent(
        context: Context,
        requestCode: Int,
        action: String,
        targetPath: String? = null,
        requireAuth: Boolean = false,
    ): PendingIntent {
        val intent = buildActivityIntent(context, action, targetPath, requireAuth)
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun buildConfigPendingIntent(
        context: Context,
        appWidgetId: Int,
        type: FileNodeWidgetType,
    ): PendingIntent {
        val intent = Intent(context, WidgetConfigActivity::class.java).apply {
            action = "android.appwidget.action.APPWIDGET_CONFIGURE"
            putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(WidgetConfigActivity.EXTRA_WIDGET_TYPE, type.name)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            90_000 + appWidgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
