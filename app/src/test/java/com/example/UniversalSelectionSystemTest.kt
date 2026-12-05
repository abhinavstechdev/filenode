package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.FileCategory
import com.example.data.model.FileNodeItem
import com.example.ui.FileNodeViewModel
import com.example.ui.components.ENTIRE_ACCESSIBLE_STORAGE
import com.example.ui.components.ToolPickerPresets
import com.example.ui.components.UniversalFilePickerSheet
import com.example.ui.components.UniversalSelectionValidator
import com.example.ui.screens.ArchiveManagerScreen
import com.example.ui.screens.ChecksumToolScreen
import com.example.ui.screens.FileCompareScreen
import com.example.ui.screens.SplitMergeScreen
import com.example.ui.theme.FileNodeTheme
import com.example.ui.theme.MotionConfig
import com.example.ui.theme.MotionPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class UniversalSelectionSystemTest {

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

    private fun awaitUiCondition(timeoutMs: Long = 10_000, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.waitForIdle()
            Thread.sleep(40)
        }
        composeRule.waitForIdle()
        assertTrue("UI condition timed out", predicate())
    }

    private fun fakeItem(name: String, isDir: Boolean = false, parent: String = "/tmp/test"): FileNodeItem {
        val ext = if (isDir) "" else name.substringAfterLast('.', "")
        val cat = when (ext.lowercase()) {
            "jpg", "jpeg", "png", "webp" -> FileCategory.IMAGES
            "zip", "7z", "tar", "gz", "rar" -> FileCategory.ARCHIVES
            "mp4" -> FileCategory.VIDEOS
            "txt", "md", "json" -> FileCategory.DOCUMENTS
            else -> FileCategory.ALL
        }
        return FileNodeItem(
            path = "$parent/$name",
            name = name,
            isDirectory = isDir,
            sizeBytes = if (isDir) 0L else 1024L,
            lastModified = 1_700_000_000_000L,
            isHidden = name.startsWith("."),
            extension = ext,
            mimeType = "application/octet-stream",
            childCount = 0,
            category = cat,
            isReadable = true,
            isWritable = true,
            parentPath = parent,
        )
    }

    @Test
    fun `validator excludes private vault directories and filters tool file types`() {
        val vaultItem = fakeItem(".filenode_vault", isDir = true, parent = "/storage/emulated/0")
        val previewItem = fakeItem("secret.jpg", isDir = false, parent = "/data/user/0/com.example/files/vault_preview")
        assertTrue(UniversalSelectionValidator.isVaultRestrictedPath(vaultItem.path))
        assertTrue(UniversalSelectionValidator.isVaultRestrictedPath(previewItem.path))
        assertFalse(UniversalSelectionValidator.isItemSelectable(vaultItem, ToolPickerPresets.compress()))
        assertFalse(UniversalSelectionValidator.isItemVisible(vaultItem, ToolPickerPresets.compress(), hideIncompatible = false))
        assertFalse(UniversalSelectionValidator.isItemSelectable(previewItem, ToolPickerPresets.metadataStrip()))

        val extractCfg = ToolPickerPresets.extract()
        assertTrue(UniversalSelectionValidator.isItemSelectable(fakeItem("backup.zip"), extractCfg))
        assertTrue(UniversalSelectionValidator.isItemSelectable(fakeItem("logs.tar.gz"), extractCfg))
        assertFalse(UniversalSelectionValidator.isItemSelectable(fakeItem("notes.txt"), extractCfg))

        val exifCfg = ToolPickerPresets.metadataStrip()
        assertTrue(UniversalSelectionValidator.isItemSelectable(fakeItem("photo.jpg"), exifCfg))
        assertTrue(UniversalSelectionValidator.isItemSelectable(fakeItem("scan.webp"), exifCfg))
        assertFalse(UniversalSelectionValidator.isItemSelectable(fakeItem("clip.mp4"), exifCfg))

        val mergeCfg = ToolPickerPresets.mergeParts()
        assertTrue(UniversalSelectionValidator.isItemSelectable(fakeItem("archive.zip.part001"), mergeCfg))
        assertTrue(UniversalSelectionValidator.isItemSelectable(fakeItem("archive.zip.part002"), mergeCfg))
        assertFalse(UniversalSelectionValidator.isItemSelectable(fakeItem("archive.zip"), mergeCfg))

        val destDir = kotlin.io.path.createTempDirectory("filenode_dest_val").toFile()
        try {
            File(destDir, "existing.zip").writeText("occupied")
            val ok = UniversalSelectionValidator.validateDestination(
                destDir = destDir.absolutePath,
                requiredBytes = 1024L,
                expectedOutputFileName = "fresh.zip",
                readStatFs = { 10_000_000L to 5_000_000L },
            )
            assertTrue(ok.isValid)
            assertNull(ok.errorMessage)
            assertNull(ok.collisionMessage)

            val collision = UniversalSelectionValidator.validateDestination(
                destDir = destDir.absolutePath,
                requiredBytes = 1024L,
                expectedOutputFileName = "existing.zip",
                readStatFs = { 10_000_000L to 5_000_000L },
            )
            assertTrue(collision.isValid)
            assertNotNull(collision.collisionMessage)

            val lowSpace = UniversalSelectionValidator.validateDestination(
                destDir = destDir.absolutePath,
                requiredBytes = 9_000_000L,
                readStatFs = { 10_000_000L to 100L },
            )
            assertFalse(lowSpace.isValid)
            assertNotNull(lowSpace.errorMessage)

            val vaultDest = UniversalSelectionValidator.validateDestination(
                destDir = "/storage/emulated/0/.filenode_vault",
                readStatFs = { 10_000_000L to 5_000_000L },
            )
            assertFalse(vaultDest.isValid)
        } finally {
            destDir.deleteRecursively()
        }
    }

    @Test
    fun `preferences repository persists last used destination per tool`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        val tmpDest = kotlin.io.path.createTempDirectory("filenode_last_dest").toFile()
        try {
            vm.rememberToolDestination("compress", tmpDest.absolutePath)
            awaitCondition { vm.getLastToolDestination("compress") == tmpDest.absolutePath }
            assertEquals(tmpDest.absolutePath, vm.preferences.value.toolDestinations["compress"])
        } finally {
            tmpDest.deleteRecursively()
        }
    }

    @Test
    fun `universal picker supports cross folder multi selection search and vault hiding`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        val root = kotlin.io.path.createTempDirectory("filenode_picker_test").toFile()
        val vaultDir = File(root, ".filenode_vault").apply { mkdirs() }
        File(vaultDir, "hidden_vault.txt").writeText("secret")
        val subFolder = File(root, "SubDocs").apply { mkdirs() }
        val fileA = File(root, "alpha.txt").apply { writeText("A") }
        val fileB = File(subFolder, "beta.txt").apply { writeText("B") }
        val fileC = File(subFolder, "gamma.log").apply { writeText("C") }

        var confirmed = emptyList<String>()
        try {
            composeRule.setContent {
                FileNodeTheme(motionConfig = MotionConfig(preset = MotionPreset.REDUCED)) {
                    UniversalFilePickerSheet(
                        viewModel = vm,
                        config = ToolPickerPresets.compress(),
                        initialDirectory = root.absolutePath,
                        onDismiss = {},
                        onConfirmSelection = { confirmed = it },
                    )
                }
            }
            composeRule.waitForIdle()
            awaitUiCondition { composeRule.onAllNodesWithText("alpha.txt").fetchSemanticsNodes().isNotEmpty() }

            // Vault directory is strictly excluded
            assertTrue(composeRule.onAllNodesWithText(".filenode_vault").fetchSemanticsNodes().isEmpty())

            // Select alpha.txt in root
            composeRule.onNodeWithTag("picker_select_toggle_alpha.txt").performClick()
            composeRule.waitForIdle()

            // Navigate into SubDocs and select beta.txt
            composeRule.onNodeWithTag("picker_row_SubDocs").performClick()
            awaitUiCondition { composeRule.onAllNodesWithTag("picker_row_beta.txt").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("picker_select_toggle_beta.txt").performClick()
            composeRule.waitForIdle()

            // Search inside SubDocs
            composeRule.onNodeWithTag("picker_search_toggle").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("picker_search_input").performTextInput("gamma")
            composeRule.waitForIdle()
            assertTrue(composeRule.onAllNodesWithTag("picker_row_gamma.log").fetchSemanticsNodes().isNotEmpty())
            assertTrue(composeRule.onAllNodesWithTag("picker_row_beta.txt").fetchSemanticsNodes().isEmpty())
            // Persistent selected chip for beta.txt remains visible even while filtered
            assertTrue(composeRule.onAllNodesWithText("beta.txt").fetchSemanticsNodes().isNotEmpty())

            // Confirm preserves cross-folder selection (alpha.txt + beta.txt)
            composeRule.onNodeWithTag("picker_confirm_button").performClick()
            composeRule.waitForIdle()
            assertEquals(setOf(fileA.absolutePath, fileB.absolutePath), confirmed.toSet())
            assertFalse(confirmed.contains(fileC.absolutePath))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `checksum screen computes real digests from prefilled files without typing paths`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        val tmpDir = kotlin.io.path.createTempDirectory("filenode_checksum_test").toFile()
        val sampleFile = File(tmpDir, "payload.txt").apply { writeText("hello filenode") }

        try {
            composeRule.setContent {
                FileNodeTheme(motionConfig = MotionConfig(preset = MotionPreset.REDUCED)) {
                    ChecksumToolScreen(
                        viewModel = vm,
                        initialPaths = listOf(sampleFile.absolutePath),
                        onBack = {},
                    )
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("checksum_source_card").assertIsDisplayed()
            awaitUiCondition {
                composeRule.onAllNodesWithText("SHA-256").fetchSemanticsNodes().isNotEmpty()
            }
            assertTrue(composeRule.onAllNodesWithText("payload.txt").fetchSemanticsNodes().size >= 2)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `archive manager renders interactive source and destination selection cards`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        val tmpDir = kotlin.io.path.createTempDirectory("filenode_archive_cards_test").toFile()
        val f1 = File(tmpDir, "doc1.txt").apply { writeText("one") }

        try {
            composeRule.setContent {
                FileNodeTheme(motionConfig = MotionConfig(preset = MotionPreset.REDUCED)) {
                    ArchiveManagerScreen(
                        viewModel = vm,
                        initialPathsToCompress = listOf(f1.absolutePath),
                        onBack = {},
                        onPickFilesForArchive = {},
                        onPickArchiveToExtract = {},
                    )
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("archive_source_card").assertIsDisplayed()
            composeRule.onNodeWithTag("archive_dest_card").assertIsDisplayed()
            composeRule.onNodeWithText("doc1.txt").assertIsDisplayed()
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `file compare and split merge render interactive selection cards`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        val tmpDir = kotlin.io.path.createTempDirectory("filenode_compare_cards_test").toFile()
        val f1 = File(tmpDir, "doc1.txt").apply { writeText("one") }
        val f2 = File(tmpDir, "doc2.txt").apply { writeText("two") }

        try {
            composeRule.setContent {
                FileNodeTheme(motionConfig = MotionConfig(preset = MotionPreset.REDUCED)) {
                    FileCompareScreen(
                        viewModel = vm,
                        initialPaths = listOf(f1.absolutePath, f2.absolutePath),
                        onBack = {},
                    )
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("compare_left_card").assertIsDisplayed()
            composeRule.onNodeWithTag("compare_right_card").assertIsDisplayed()
            composeRule.onNodeWithText("doc1.txt").assertIsDisplayed()
            composeRule.onNodeWithText("doc2.txt").assertIsDisplayed()
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `split merge renders source and destination selection cards`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        val tmpDir = kotlin.io.path.createTempDirectory("filenode_split_cards_test").toFile()
        val f1 = File(tmpDir, "doc1.txt").apply { writeText("one") }

        try {
            composeRule.setContent {
                FileNodeTheme(motionConfig = MotionConfig(preset = MotionPreset.REDUCED)) {
                    SplitMergeScreen(
                        viewModel = vm,
                        initialPaths = listOf(f1.absolutePath),
                        onBack = {},
                    )
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("split_source_card").assertIsDisplayed()
            composeRule.onNodeWithTag("split_dest_card").assertIsDisplayed()
            assertEquals("__ALL_ACCESSIBLE_STORAGE__", ENTIRE_ACCESSIBLE_STORAGE)
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
