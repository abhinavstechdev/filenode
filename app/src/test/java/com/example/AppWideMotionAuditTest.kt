package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.engine.DuressMode
import com.example.data.engine.VaultAuthMethod
import com.example.data.engine.VaultSessionType
import com.example.ui.FileNodeViewModel
import com.example.ui.components.ToolPickerPresets
import com.example.ui.components.UniversalFilePickerSheet
import com.example.ui.screens.BatchRenameScreen
import com.example.ui.screens.ChecksumToolScreen
import com.example.ui.screens.ConcealedSecurityScreen
import com.example.ui.screens.FileCompareScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.RecycleBinScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.FileNodeTheme
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.MotionConfig
import com.example.ui.theme.MotionPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h915dp")
class AppWideMotionAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun awaitCondition(timeoutMs: Long = 20_000, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(40)
        }
        assertTrue("Condition timed out", predicate())
    }

    private fun awaitUiCondition(timeoutMs: Long = 20_000, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.waitForIdle()
            Thread.sleep(40)
        }
        composeRule.waitForIdle()
        assertTrue("UI condition timed out", predicate())
    }

    @Test
    fun `motion presets cycle cleanly across all four modes in settings`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)

        composeRule.setContent {
            val prefs = vm.preferences.value
            val config = MotionConfig(
                preset = prefs.motionPreset,
                isReducedMotionPref = prefs.reducedMotion,
            )
            FileNodeTheme(motionConfig = config) {
                SettingsScreen(
                    viewModel = vm,
                    onBack = {},
                    onRequestAllFilesPermission = {},
                )
            }
        }
        composeRule.waitForIdle()

        listOf(
            "motion_preset_full" to MotionPreset.FULL,
            "motion_preset_balanced" to MotionPreset.BALANCED,
            "motion_preset_minimal" to MotionPreset.MINIMAL,
            "motion_preset_reduced" to MotionPreset.REDUCED,
        ).forEach { (tag, expected) ->
            composeRule.onNodeWithTag(tag).performScrollTo().performClick()
            awaitCondition { vm.preferences.value.motionPreset == expected }
            assertEquals(expected, vm.preferences.value.motionPreset)
        }
    }

    @Test
    fun `home tools and theme switching preserve viewmodel state under full motion`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        var screenStep by mutableIntStateOf(0)

        composeRule.setContent {
            if (screenStep == 0) {
                FileNodeTheme(
                    themeMode = AppThemeMode.AMOLED,
                    motionConfig = MotionConfig(preset = MotionPreset.FULL),
                ) {
                    val activeMotion = LocalMotionConfig.current
                    assertFalse(activeMotion.effectivelyReduced)
                    ToolsScreen(
                        viewModel = vm,
                        onToolSelected = {},
                    )
                }
            } else {
                FileNodeTheme(
                    themeMode = AppThemeMode.LIGHT,
                    motionConfig = MotionConfig(preset = MotionPreset.BALANCED),
                ) {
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
                        onOpenNetworkShare = {},
                        onOpenFileViewer = {},
                        onNavigateToFolder = {},
                        onRequestCreateFolder = {},
                        onRequestCreateFile = {},
                        onRequestImportFile = {},
                        onRequestAllFilesPermission = {},
                    )
                }
            }
        }
        awaitUiCondition {
            composeRule.onAllNodesWithTag("tool_card_batch_rename").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("tool_card_batch_rename").assertIsDisplayed()

        screenStep = 1
        awaitUiCondition {
            composeRule.onAllNodesWithText("FileNode").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("FileNode").assertIsDisplayed()
    }

    @Test
    fun `universal file picker animates cleanly under full motion and confirms selection`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        val tmpDir = kotlin.io.path.createTempDirectory("filenode_motion_picker").toFile()
        val f1 = File(tmpDir, "notes_motion.txt").apply { writeText("hello") }
        var confirmed = emptyList<String>()

        try {
            composeRule.setContent {
                FileNodeTheme(motionConfig = MotionConfig(preset = MotionPreset.FULL)) {
                    UniversalFilePickerSheet(
                        viewModel = vm,
                        config = ToolPickerPresets.compress(),
                        initialDirectory = tmpDir.absolutePath,
                        onDismiss = {},
                        onConfirmSelection = { confirmed = it },
                    )
                }
            }
            composeRule.waitForIdle()
            awaitUiCondition { composeRule.onAllNodesWithText("notes_motion.txt").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("picker_select_toggle_notes_motion.txt").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("picker_confirm_button").performClick()
            composeRule.waitForIdle()
            assertEquals(listOf(f1.absolutePath), confirmed)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `vault locks immediately and decoy remains visually indistinguishable from genuine`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        vm.setupPrimaryVault("1111", VaultAuthMethod.PIN)
        awaitCondition { vm.vaultState.value.isUnlocked }

        val latch = CountDownLatch(1)
        vm.verifyOwnerForSecuritySettings("1111") { ok ->
            assertTrue(ok)
            latch.countDown()
        }
        awaitCondition { latch.count == 0L }
        assertTrue(latch.await(1, TimeUnit.SECONDS))

        var showVault by mutableIntStateOf(0)

        composeRule.setContent {
            FileNodeTheme(motionConfig = MotionConfig(preset = MotionPreset.FULL)) {
                if (showVault == 0) {
                    ConcealedSecurityScreen(
                        viewModel = vm,
                        onRequestImportToDecoy = {},
                        onClose = {},
                    )
                } else {
                    VaultScreen(
                        viewModel = vm,
                        onRequestImportFile = {},
                        onRequestImportToDecoy = {},
                        onOpenDecryptedPreview = {},
                    )
                }
            }
        }
        try {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Mode A · Decoy Vault").performClick()
            composeRule.onNodeWithTag("concealed_security_list").performScrollToNode(hasTestTag("duress_secondary_input_1"))
            composeRule.onNodeWithTag("duress_secondary_input_1").performTextInput("2222")
            composeRule.onNodeWithTag("concealed_security_list").performScrollToNode(hasTestTag("duress_secondary_input_2"))
            composeRule.onNodeWithTag("duress_secondary_input_2").performTextInput("2222")
            composeRule.onNodeWithTag("concealed_security_list").performScrollToNode(hasTestTag("duress_save_button"))
            composeRule.onNodeWithTag("duress_save_button").performClick()
            awaitCondition { vm.ownerDuressConfig.value?.enabled == true && vm.ownerDuressConfig.value?.mode == DuressMode.DECOY_ONLY }

            // Switch to Decoy session inside VaultScreen: must show identical "Private Vault" header and zero decoy labels
            vm.lockVault()
            awaitCondition { !vm.vaultState.value.isUnlocked }
            vm.unlockVaultWithCredential("2222")
            awaitCondition { vm.vaultState.value.isUnlocked && vm.vaultState.value.sessionType == VaultSessionType.DECOY }

            showVault = 1
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Private Vault").assertIsDisplayed()
            assertTrue(composeRule.onAllNodesWithText("Decoy", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())

            // Locking clears immediately even in FULL motion
            composeRule.onNodeWithTag("vault_lock_button").performClick()
            awaitCondition { !vm.vaultState.value.isUnlocked }
            composeRule.waitForIdle()
            assertFalse(vm.vaultState.value.isUnlocked)
        } finally {
            vm.resetEntireVaultForFreshSetup()
            awaitCondition { !vm.vaultState.value.isSetupComplete }
        }
    }

    @Test
    fun `animated tool screens preserve functional state under full motion`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        val tmpDir = kotlin.io.path.createTempDirectory("filenode_tools_motion").toFile()
        val f1 = File(tmpDir, "alpha_file.txt").apply { writeText("alpha content") }
        val f2 = File(tmpDir, "beta_file.txt").apply { writeText("beta content") }
        var toolStep by mutableIntStateOf(0)

        try {
            composeRule.setContent {
                FileNodeTheme(motionConfig = MotionConfig(preset = MotionPreset.FULL)) {
                    when (toolStep) {
                        0 -> ChecksumToolScreen(
                            viewModel = vm,
                            initialPaths = listOf(f1.absolutePath),
                            onBack = {},
                        )
                        1 -> BatchRenameScreen(
                            initialPaths = listOf(f1.absolutePath, f2.absolutePath),
                            viewModel = vm,
                            onBack = {},
                        )
                        2 -> FileCompareScreen(
                            viewModel = vm,
                            initialPaths = listOf(f1.absolutePath, f2.absolutePath),
                            onBack = {},
                        )
                        else -> RecycleBinScreen(
                            viewModel = vm,
                            onBack = {},
                        )
                    }
                }
            }
            composeRule.waitForIdle()
            awaitUiCondition {
                composeRule.onAllNodesWithText("SHA-256").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("COMPUTED DIGESTS (1)").assertIsDisplayed()
            composeRule.onNodeWithText("SHA-256").assertIsDisplayed()

            toolStep = 1
            composeRule.waitForIdle()
            composeRule.onAllNodesWithText("alpha_file.txt").onFirst().assertIsDisplayed()

            toolStep = 2
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("compare_left_card").assertIsDisplayed()
            composeRule.onNodeWithTag("compare_right_card").assertIsDisplayed()

            toolStep = 3
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Recycle Bin").assertIsDisplayed()
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
