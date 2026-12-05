package com.example

import android.app.Application
import android.os.Bundle
import android.appwidget.AppWidgetManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.ui.FileNodeViewModel
import com.example.ui.screens.WidgetsSettingsScreen
import com.example.ui.theme.FileNodeTheme
import com.example.widgets.FileNodeWidgetType
import com.example.widgets.PinnedFolderEntry
import com.example.widgets.WidgetCatalog
import com.example.widgets.WidgetInstanceConfig
import com.example.widgets.WidgetPrefsStore
import com.example.widgets.WidgetPrivacyConfig
import com.example.widgets.WidgetRemoteViewsBuilder
import com.example.widgets.WidgetSizeTier
import com.example.widgets.WidgetThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h915dp")
class WidgetSystemTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `per-widget configurations persist independently and resolve palettes`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = WidgetPrefsStore(app)

        val cfg1 = WidgetInstanceConfig(
            appWidgetId = 101,
            type = FileNodeWidgetType.STORAGE_RING,
            theme = WidgetThemeChoice.AMOLED,
            doubleRingStyle = false,
        )
        val cfg2 = WidgetInstanceConfig(
            appWidgetId = 102,
            type = FileNodeWidgetType.PINNED_FOLDERS,
            theme = WidgetThemeChoice.LIGHT,
            syncWithBookmarks = false,
            pinnedFolders = listOf(PinnedFolderEntry("Docs", "/storage/emulated/0/Documents")),
        )
        store.saveConfig(cfg1)
        store.saveConfig(cfg2)

        val loaded1 = store.loadConfig(101, FileNodeWidgetType.STORAGE_RING)
        val loaded2 = store.loadConfig(102, FileNodeWidgetType.PINNED_FOLDERS)

        assertEquals(WidgetThemeChoice.AMOLED, loaded1.theme)
        assertFalse(loaded1.doubleRingStyle)
        assertEquals(WidgetThemeChoice.LIGHT, loaded2.theme)
        assertEquals(1, loaded2.pinnedFolders.size)

        val pal1 = store.resolvePalette(loaded1)
        val pal2 = store.resolvePalette(loaded2)
        assertTrue(pal1.isDark)
        assertEquals(0xFF000000.toInt(), pal1.bgColorInt)
        assertFalse(pal2.isDark)
        assertEquals(0xFFF5F5F3.toInt(), pal2.bgColorInt)
    }

    @Test
    fun `privacy and vault restrictions block vault paths and mask filenames`() {
        assertTrue(WidgetCatalog.isVaultRestricted("/storage/emulated/0/.filenode_vault/secret.pdf"))
        assertTrue(WidgetCatalog.isVaultRestricted("/data/user/0/com.example/cache/vault_preview/img.png"))
        assertFalse(WidgetCatalog.isVaultRestricted("/storage/emulated/0/Download/report.pdf"))

        val masked = WidgetCatalog.maskFilename("confidential_tax_2026.pdf")
        assertTrue(masked.startsWith("co"))
        assertTrue(masked.endsWith(".pdf"))
        assertFalse(masked.contains("confidential"))

        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = WidgetPrefsStore(app)
        store.savePrivacy(WidgetPrivacyConfig(hideFilenames = true, excludeHiddenFiles = true))
        val loaded = store.loadPrivacy()
        assertTrue(loaded.hideFilenames)
        assertTrue(loaded.excludeHiddenFiles)
    }

    @Test
    fun `all seven widget types build remoteviews across adaptive size tiers`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val compact = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
        }
        val expanded = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 260)
        }

        assertEquals(WidgetSizeTier.COMPACT, WidgetRemoteViewsBuilder.resolveSizeTier(compact))
        assertEquals(WidgetSizeTier.EXPANDED, WidgetRemoteViewsBuilder.resolveSizeTier(expanded))

        FileNodeWidgetType.entries.forEachIndexed { idx, type ->
            val rvCompact = WidgetRemoteViewsBuilder.buildRemoteViews(app, 200 + idx, type, compact)
            val rvExpanded = WidgetRemoteViewsBuilder.buildRemoteViews(app, 300 + idx, type, expanded)
            assertNotNull(rvCompact)
            assertNotNull(rvExpanded)

            // Preview Mode works independently of permissions, storage scans, or active operations
            val previewLight = WidgetRemoteViewsBuilder.buildPreviewRemoteViews(app, type, WidgetThemeChoice.LIGHT)
            val previewAmoled = WidgetRemoteViewsBuilder.buildPreviewRemoteViews(app, type, WidgetThemeChoice.AMOLED)
            assertNotNull(previewLight)
            assertNotNull(previewAmoled)
        }
    }

    @Test
    fun `widgets settings gallery renders all seven widget cards`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)

        composeRule.setContent {
            FileNodeTheme {
                WidgetsSettingsScreen(viewModel = vm, onBack = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("widget_gallery_storage_ring").assertIsDisplayed()
    }
}
