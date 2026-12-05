package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.engine.VaultAuthMethod
import com.example.data.model.FileCategory
import com.example.ui.FileNodeViewModel
import com.example.ui.screens.ArchiveManagerScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.HiddenExplorerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NetworkShareScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.FileNodeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h915dp")
class ContextAwareFabTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun awaitCondition(timeoutMs: Long = 10_000, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(40)
        }
        assertTrue("Condition timed out", predicate())
    }

    @Test
    fun `home screen has no floating action button`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)

        composeRule.setContent {
            FileNodeTheme {
                HomeScreen(
                    viewModel = vm,
                    onOpenFiles = {},
                    onOpenArchive = {},
                    onOpenHidden = {},
                    onOpenVault = {},
                    onOpenAnalyzer = {},
                    onOpenTools = {},
                    onOpenSearch = {},
                    onOpenSettings = {},
                    onOpenOperations = {},
                    onOpenRecycleBin = {},
                    onOpenFileViewer = {},
                    onNavigateToFolder = {},
                    onRequestAllFilesPermission = {},
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("home_fab_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("context_fab_button").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `files screen fab shows context actions and hides paste when clipboard empty`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        val writableDir = File(app.filesDir, "fab_test_dir").apply { mkdirs() }
        vm.navigateToPath(writableDir.absolutePath)

        composeRule.setContent {
            FileNodeTheme {
                FilesScreen(
                    viewModel = vm,
                    onOpenSearch = {},
                    onOpenFileViewer = {},
                    onOpenFileInspector = {},
                    onOpenArchiveBrowser = {},
                    onOpenCreateArchive = { _, _ -> },
                    onOpenBatchRename = {},
                    onOpenRecycleBin = {},
                    onOpenWorkspaceManager = {},
                    onRequestAllFilesPermission = {},
                    onRequestSafTreePicker = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("files_fab_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("files_fab_create_folder").assertIsDisplayed()
        composeRule.onNodeWithTag("files_fab_create_file").assertIsDisplayed()
        composeRule.onNodeWithTag("files_fab_create_archive").assertIsDisplayed()
        composeRule.onNodeWithTag("files_fab_import_files").assertIsDisplayed()
        composeRule.onNodeWithTag("files_fab_bookmark").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("files_fab_paste").fetchSemanticsNodes().isEmpty())

        // Category overview hides creation FAB
        vm.selectCategory(FileCategory.IMAGES)
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("files_fab_button").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `vault screen fab appears only after unlock`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        vm.setupPrimaryVault("1234", VaultAuthMethod.PIN)
        awaitCondition { vm.vaultState.value.isUnlocked }
        vm.lockVault()
        awaitCondition { !vm.vaultState.value.isUnlocked }

        composeRule.setContent {
            FileNodeTheme {
                VaultScreen(
                    viewModel = vm,
                    onRequestImportFile = {},
                    onRequestImportToDecoy = {},
                    onOpenDecryptedPreview = {},
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("vault_fab_button").fetchSemanticsNodes().isEmpty())

        vm.unlockVaultWithCredential("1234")
        awaitCondition { vm.vaultState.value.isUnlocked }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_fab_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_fab_import_files").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_fab_create_folder").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_fab_import_folder").assertIsDisplayed()
    }

    @Test
    fun `archive hidden and network screens expose their context fab menus`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)

        composeRule.setContent {
            FileNodeTheme {
                ArchiveManagerScreen(
                    viewModel = vm,
                    onBack = {},
                    onPickArchiveToExtract = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("archive_fab_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("archive_fab_create").assertIsDisplayed()
        composeRule.onNodeWithTag("archive_fab_extract").assertIsDisplayed()
    }

    @Test
    fun `hidden explorer fab exposes hidden folder and hide pickers`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)

        composeRule.setContent {
            FileNodeTheme {
                HiddenExplorerScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenFileViewer = {},
                    onOpenCreateArchive = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hidden_fab_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hidden_fab_create_folder").assertIsDisplayed()
        composeRule.onNodeWithTag("hidden_fab_select_files").assertIsDisplayed()
        composeRule.onNodeWithTag("hidden_fab_select_folders").assertIsDisplayed()
    }

    @Test
    fun `network share fab exposes send receive and add connection`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)

        composeRule.setContent {
            FileNodeTheme {
                NetworkShareScreen(
                    viewModel = vm,
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("network_fab_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("network_fab_send").assertIsDisplayed()
        composeRule.onNodeWithTag("network_fab_receive").assertIsDisplayed()
        composeRule.onNodeWithTag("network_fab_add_connection").assertIsDisplayed()
    }
}
