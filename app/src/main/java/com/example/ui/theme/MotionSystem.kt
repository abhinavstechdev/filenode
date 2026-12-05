package com.example.ui.theme

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

enum class MotionPreset(val label: String, val subtitle: String) {
    FULL("Full", "Rich transitions, dot-matrix motion & shared elements"),
    BALANCED("Balanced", "Mechanical precision springs & focused spatial transitions"),
    MINIMAL("Minimal", "Fast essential feedback only"),
    REDUCED("Reduced", "Instant state changes, zero decorative motion"),
}

@Immutable
data class MotionConfig(
    val preset: MotionPreset = MotionPreset.BALANCED,
    val isReducedMotionPref: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val animatedClockEnabled: Boolean = true,
    val decorativeDotsEnabled: Boolean = true,
    val animatedChartsEnabled: Boolean = true,
    val sharedElementsEnabled: Boolean = true,
    val speedScale: Float = 1.0f,
    val followSystemMotion: Boolean = true,
    val systemAnimatorScale: Float = 1.0f,
    val autoThrottled: Boolean = false,
) {
    val systemAnimatorOff: Boolean
        get() = followSystemMotion && systemAnimatorScale <= 0.01f

    val effectivelyReduced: Boolean
        get() = isReducedMotionPref || preset == MotionPreset.REDUCED || systemAnimatorOff

    val allowStagger: Boolean
        get() = !effectivelyReduced && !autoThrottled && (preset == MotionPreset.FULL || preset == MotionPreset.BALANCED)

    val allowSharedElements: Boolean
        get() = !effectivelyReduced && !autoThrottled && sharedElementsEnabled && preset != MotionPreset.MINIMAL

    val allowClockAnimation: Boolean
        get() = !effectivelyReduced && animatedClockEnabled && preset != MotionPreset.MINIMAL

    val allowDotGridMotion: Boolean
        get() = !effectivelyReduced && !autoThrottled && decorativeDotsEnabled && (preset == MotionPreset.FULL || preset == MotionPreset.BALANCED)

    val allowChartAnimation: Boolean
        get() = !effectivelyReduced && animatedChartsEnabled

    private val presetTimeFactor: Float
        get() = when (preset) {
            MotionPreset.FULL -> 1.05f
            MotionPreset.BALANCED -> 1.0f
            MotionPreset.MINIMAL -> 0.55f
            MotionPreset.REDUCED -> 0f
        }

    fun duration(baseMs: Int): Int {
        if (effectivelyReduced || baseMs <= 0) return 0
        val effectiveSystem = if (followSystemMotion && systemAnimatorScale > 0.01f) {
            systemAnimatorScale.coerceIn(0.4f, 1.5f)
        } else {
            1.0f
        }
        return (baseMs * speedScale.coerceIn(0.5f, 1.5f) * presetTimeFactor * effectiveSystem)
            .roundToInt()
            .coerceIn(40, 1200)
    }

    fun staggerDelayMs(index: Int, maxItems: Int = 6, stepMs: Int = 22): Long {
        if (!allowStagger) return 0L
        val capped = index.coerceIn(0, maxItems)
        return duration(capped * stepMs).toLong()
    }

    fun <T> precisionSpring(lowBounce: Boolean = false): FiniteAnimationSpec<T> {
        if (effectivelyReduced) return snap()
        val stiffnessBase = when (preset) {
            MotionPreset.FULL -> 440f
            MotionPreset.BALANCED -> 540f
            MotionPreset.MINIMAL -> 820f
            MotionPreset.REDUCED -> 1000f
        }
        val adjustedStiffness = (stiffnessBase / speedScale.coerceIn(0.6f, 1.4f)).coerceIn(260f, 1200f)
        val damping = if (lowBounce && preset == MotionPreset.FULL) 0.86f else Spring.DampingRatioNoBouncy
        return spring(dampingRatio = damping, stiffness = adjustedStiffness)
    }

    fun <T> containerSpring(): FiniteAnimationSpec<T> {
        if (effectivelyReduced) return snap()
        val base = when (preset) {
            MotionPreset.FULL -> 380f
            MotionPreset.BALANCED -> 460f
            MotionPreset.MINIMAL -> 780f
            MotionPreset.REDUCED -> 1000f
        }
        return spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = (base / speedScale.coerceIn(0.6f, 1.4f)).coerceIn(240f, 1100f),
        )
    }

    fun <T> fastTween(baseMs: Int = 220): FiniteAnimationSpec<T> {
        val d = duration(baseMs)
        return if (d <= 0) snap() else tween(durationMillis = d, easing = FastOutSlowInEasing)
    }
}

val LocalMotionConfig = staticCompositionLocalOf { MotionConfig() }

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

val LocalAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.fileNodeSharedBounds(
    key: String,
    cornerRadius: Dp = 20.dp,
): Modifier = composed {
    val motion = LocalMotionConfig.current
    val sharedScope = LocalSharedTransitionScope.current
    val animScope = LocalAnimatedVisibilityScope.current
    // Full-screen destination containers (cornerRadius == 0.dp) skip LookaheadScope bounds
    // in BALANCED mode to prevent double-layout passes across large LazyColumns.
    val enableForTarget = motion.allowSharedElements &&
        (cornerRadius > 0.dp || motion.preset == MotionPreset.FULL)
    if (!enableForTarget || sharedScope == null || animScope == null) {
        this
    } else {
        with(sharedScope) {
            val boundsState = rememberSharedContentState(key = key)
            this@composed.sharedBounds(
                sharedContentState = boundsState,
                animatedVisibilityScope = animScope,
                boundsTransform = { _, _ -> motion.containerSpring() },
                clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(cornerRadius)),
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.fileNodeSharedElement(
    key: String,
): Modifier = composed {
    val motion = LocalMotionConfig.current
    val sharedScope = LocalSharedTransitionScope.current
    val animScope = LocalAnimatedVisibilityScope.current
    if (!motion.allowSharedElements || sharedScope == null || animScope == null) {
        this
    } else {
        with(sharedScope) {
            val elemState = rememberSharedContentState(key = key)
            this@composed.sharedElement(
                state = elemState,
                animatedVisibilityScope = animScope,
                boundsTransform = { _, _ -> motion.containerSpring() },
            )
        }
    }
}

@Composable
fun rememberMotionConfig(
    preset: MotionPreset,
    reducedMotionPref: Boolean,
    hapticFeedback: Boolean,
    animatedClock: Boolean,
    decorativeDots: Boolean,
    animatedCharts: Boolean,
    sharedElements: Boolean,
    speedScale: Float,
    followSystemMotion: Boolean,
    systemAnimatorScale: Float,
): MotionConfig = remember(
    preset,
    reducedMotionPref,
    hapticFeedback,
    animatedClock,
    decorativeDots,
    animatedCharts,
    sharedElements,
    speedScale,
    followSystemMotion,
    systemAnimatorScale,
) {
    MotionConfig(
        preset = preset,
        isReducedMotionPref = reducedMotionPref,
        hapticsEnabled = hapticFeedback,
        animatedClockEnabled = animatedClock,
        decorativeDotsEnabled = decorativeDots,
        animatedChartsEnabled = animatedCharts,
        sharedElementsEnabled = sharedElements,
        speedScale = speedScale,
        followSystemMotion = followSystemMotion,
        systemAnimatorScale = systemAnimatorScale,
    )
}
