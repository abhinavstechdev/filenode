package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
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
import com.example.ui.screens.ConcealedSecurityScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.FileNodeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h915dp")
class VaultUiFlowTest {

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
    fun `setup owner pin lock and unlock vault screen without crash`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)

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

        listOf("1", "2", "3", "4").forEach { digit ->
            composeRule.onNodeWithText(digit).performScrollTo().performClick()
        }
        composeRule.onNodeWithTag("vault_unlock_button").performScrollTo().performClick()

        awaitCondition { vm.vaultState.value.isUnlocked }
        composeRule.waitForIdle()
        assertEquals(VaultSessionType.GENUINE, vm.vaultState.value.sessionType)
        composeRule.onNodeWithTag("vault_lock_button").assertIsDisplayed().performClick()

        awaitCondition { !vm.vaultState.value.isUnlocked }
        composeRule.waitForIdle()
        assertFalse(vm.vaultState.value.isUnlocked)

        listOf("1", "2", "3", "4").forEach { digit ->
            composeRule.onNodeWithText(digit).performScrollTo().performClick()
        }
        composeRule.onNodeWithTag("vault_unlock_button").performScrollTo().performClick()

        awaitCondition { vm.vaultState.value.isUnlocked }
        composeRule.waitForIdle()
        assertEquals(VaultSessionType.GENUINE, vm.vaultState.value.sessionType)
    }

    @Test
    fun `mode c setup auto enables duress lock and unlocks decoy vault`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)
        vm.setupPrimaryVault("1234", VaultAuthMethod.PIN)
        awaitCondition { vm.vaultState.value.isUnlocked }

        val latch = CountDownLatch(1)
        var verified = false
        vm.verifyOwnerForSecuritySettings("1234") { ok ->
            verified = ok
            latch.countDown()
        }
        awaitCondition { latch.count == 0L }
        assertTrue(latch.await(1, TimeUnit.SECONDS))
        assertTrue(verified)

        composeRule.setContent {
            FileNodeTheme {
                ConcealedSecurityScreen(
                    viewModel = vm,
                    onRequestImportToDecoy = {},
                    onClose = {},
                )
            }
        }
        composeRule.waitForIdle()
        // Select Mode C, enter 5678 twice, acknowledge destruction, save without toggling top switch manually
        composeRule.onNodeWithText("Mode C · Destruction + Decoy").performClick()
        composeRule.onNodeWithTag("concealed_security_list").performScrollToNode(hasTestTag("duress_secondary_input_1"))
        composeRule.onNodeWithTag("duress_secondary_input_1").performTextInput("5678")
        composeRule.onNodeWithTag("concealed_security_list").performScrollToNode(hasTestTag("duress_secondary_input_2"))
        composeRule.onNodeWithTag("duress_secondary_input_2").performTextInput("5678")
        composeRule.onNodeWithTag("concealed_security_list").performScrollToNode(hasTestTag("duress_destruction_ack"))
        composeRule.onNodeWithTag("duress_destruction_ack").performClick()
        composeRule.onNodeWithTag("concealed_security_list").performScrollToNode(hasTestTag("duress_save_button"))
        composeRule.onNodeWithTag("duress_save_button").performClick()

        // Confirm dialog button appears and enables Mode C
        composeRule.onNodeWithTag("duress_confirm_save_button").performClick()

        awaitCondition { vm.ownerDuressConfig.value?.enabled == true && vm.ownerDuressConfig.value?.mode == DuressMode.DESTRUCTION_AND_DECOY }

        // Lock vault and unlock with Mode C secondary PIN 5678
        vm.lockVault()
        awaitCondition { !vm.vaultState.value.isUnlocked }

        vm.unlockVaultWithCredential("5678")
        awaitCondition { vm.vaultState.value.isUnlocked }
        assertEquals(VaultSessionType.DECOY, vm.vaultState.value.sessionType)
        assertEquals(null, vm.vaultState.value.errorMessage)

        // Reset Private Vault after Mode C so owner can set up a fresh vault again
        vm.resetEntireVaultForFreshSetup()
        awaitCondition { !vm.vaultState.value.isSetupComplete && !vm.vaultState.value.isUnlocked }

        vm.setupPrimaryVault("9999", VaultAuthMethod.PIN)
        awaitCondition { vm.vaultState.value.isUnlocked }
        assertEquals(VaultSessionType.GENUINE, vm.vaultState.value.sessionType)
    }
}
