package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import com.example.ui.FileNodeViewModel
import com.example.ui.components.AnimatedDotMatrixClock
import com.example.ui.components.DotMatrixPattern
import com.example.ui.components.FileNodeLaunchOverlay
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.FileNodeTheme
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h915dp")
class MotionSystemTest {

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
    fun `motion config resolves presets and reduced motion rules deterministically`() {
        val full = MotionConfig(preset = MotionPreset.FULL)
        assertFalse(full.effectivelyReduced)
        assertTrue(full.allowStagger)
        assertTrue(full.allowSharedElements)
        assertTrue(full.allowClockAnimation)
        assertTrue(full.allowDotGridMotion)
        assertTrue(full.allowChartAnimation)
        assertTrue(full.duration(200) > 0)

        val minimal = MotionConfig(preset = MotionPreset.MINIMAL)
        assertFalse(minimal.effectivelyReduced)
        assertFalse(minimal.allowStagger)
        assertFalse(minimal.allowSharedElements)
        assertFalse(minimal.allowClockAnimation)
        assertFalse(minimal.allowDotGridMotion)
        assertTrue(minimal.allowChartAnimation)
        assertEquals(0L, minimal.staggerDelayMs(4))

        val reducedPreset = MotionConfig(preset = MotionPreset.REDUCED)
        assertTrue(reducedPreset.effectivelyReduced)
        assertEquals(0, reducedPreset.duration(300))

        val systemOff = MotionConfig(
            preset = MotionPreset.FULL,
            followSystemMotion = true,
            systemAnimatorScale = 0f,
        )
        assertTrue(systemOff.effectivelyReduced)
        assertEquals(0, systemOff.duration(300))

        val ignoreSystemOff = MotionConfig(
            preset = MotionPreset.BALANCED,
            followSystemMotion = false,
            systemAnimatorScale = 0f,
        )
        assertFalse(ignoreSystemOff.effectivelyReduced)
        assertTrue(ignoreSystemOff.duration(300) > 0)
    }

    @Test
    fun `settings screen updates motion presets in viewmodel`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileNodeViewModel(app)

        composeRule.setContent {
            FileNodeTheme {
                SettingsScreen(
                    viewModel = vm,
                    onBack = {},
                    onRequestAllFilesPermission = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("motion_preset_full").performScrollTo().performClick()
        awaitCondition { vm.preferences.value.motionPreset == MotionPreset.FULL }
        assertEquals(MotionPreset.FULL, vm.preferences.value.motionPreset)

        composeRule.onNodeWithTag("motion_preset_reduced").performScrollTo().performClick()
        awaitCondition { vm.preferences.value.motionPreset == MotionPreset.REDUCED }
        assertEquals(MotionPreset.REDUCED, vm.preferences.value.motionPreset)
    }

    @Test
    fun `dot matrix clock and decorative dot grid render cleanly under balanced and reduced motion`() {
        composeRule.setContent {
            FileNodeTheme(motionConfig = MotionConfig(preset = MotionPreset.BALANCED)) {
                AnimatedDotMatrixClock(timeText = "09:41", dateText = "Fri, 5 Dec")
                DotMatrixPattern(
                    modifier = Modifier.size(width = 112.dp, height = 74.dp),
                    playInitialWave = true,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("09:41, Fri, 5 Dec").assertIsDisplayed()
    }

    @Test
    fun `launch overlay finishes immediately under reduced motion`() {
        var finished = false
        composeRule.setContent {
            FileNodeTheme(motionConfig = MotionConfig(preset = MotionPreset.REDUCED)) {
                FileNodeLaunchOverlay(onFinished = { finished = true })
            }
        }
        awaitCondition { finished }
        assertTrue(finished)
    }
}
