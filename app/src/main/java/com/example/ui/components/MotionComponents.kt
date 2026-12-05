package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.OperationStatus
import com.example.data.model.OperationType
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Non-consuming tactile press compression modifier that layers cleanly with clickable/combinedClickable.
 */
fun Modifier.pressScale(
    enabled: Boolean = true,
    pressedScale: Float = 0.965f,
): Modifier = composed {
    val motion = LocalMotionConfig.current
    if (!enabled || motion.effectivelyReduced) return@composed this

    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = motion.precisionSpring(),
        label = "pressScale",
    )

    this
        .pointerInput(enabled) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                waitForUpOrCancellation()
                isPressed = false
            }
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
}

/**
 * Returns horizontal px translation offset for damped mechanical error shake (e.g. Vault failed PIN).
 */
@Composable
fun rememberHorizontalShakeOffset(triggerTick: Int): Float {
    val motion = LocalMotionConfig.current
    val offset = remember { Animatable(0f) }

    LaunchedEffect(triggerTick) {
        if (triggerTick > 0 && !motion.effectivelyReduced) {
            val steps = listOf(-16f, 16f, -11f, 11f, -6f, 6f, 0f)
            val stepMs = motion.duration(38).coerceAtLeast(20)
            steps.forEach { target ->
                offset.animateTo(target, tween(durationMillis = stepMs, easing = FastOutSlowInEasing))
            }
        } else {
            offset.snapTo(0f)
        }
    }
    return offset.value
}

/**
 * Coordinated one-time entrance wrapper for dashboard / tools sections.
 */
@Composable
fun StaggeredEntrance(
    index: Int,
    playAnimation: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val motion = LocalMotionConfig.current
    var visible by remember(playAnimation) {
        mutableStateOf(!playAnimation || !motion.allowStagger)
    }

    LaunchedEffect(playAnimation, motion.allowStagger) {
        if (playAnimation && motion.allowStagger && !visible) {
            delay(motion.staggerDelayMs(index))
            visible = true
        } else {
            visible = true
        }
    }

    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = motion.precisionSpring(),
        label = "stagger_$index",
    )

    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * 18.dp.toPx()
        }
    ) {
        content()
    }
}

/**
 * Signature FileNode cold-start launch sequence:
 * 1. Background matches active theme (off-white / dark / AMOLED)
 * 2. 9-dot logo appears & dots illuminate sequentially
 * 3. Wordmark assembles beside the logo
 * 4. Moves toward Home header / fades away cleanly without delaying startup
 */
@Composable
fun FileNodeLaunchOverlay(
    onFinished: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current

    val dotStep = remember { Animatable(0f) }
    val wordmarkProgress = remember { Animatable(0f) }
    val exitProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        if (motion.effectivelyReduced) {
            onFinished()
            return@LaunchedEffect
        }
        dotStep.animateTo(
            targetValue = 9f,
            animationSpec = tween(durationMillis = motion.duration(280), easing = LinearEasing),
        )
        wordmarkProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = motion.duration(200), easing = FastOutSlowInEasing),
        )
        delay(motion.duration(90).toLong())
        exitProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = motion.duration(180), easing = FastOutSlowInEasing),
        )
        onFinished()
    }

    val overlayAlpha = (1f - exitProgress.value).coerceIn(0f, 1f)
    val contentLift = exitProgress.value * (-48f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha }
            .background(palette.primaryBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                onFinished()
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    translationY = contentLift
                },
        ) {
            Canvas(modifier = Modifier.size(38.dp)) {
                val cols = 3
                val rows = 3
                val stepX = size.width / cols
                val stepY = size.height / rows
                val baseR = (size.minDimension / 9.5f).coerceAtLeast(2.2f)
                // Sequential matrix illumination scan order
                val scanOrder = intArrayOf(0, 1, 2, 5, 4, 3, 6, 7, 8)
                for (orderIdx in 0 until 9) {
                    val idx = scanOrder[orderIdx]
                    val r = idx / 3
                    val c = idx % 3
                    val lit = ((dotStep.value - orderIdx) * 1.4f).coerceIn(0f, 1f)
                    val isCornerAccent = (r == 0 && c == 2)
                    val dotR = when {
                        r == 1 && c == 1 -> baseR * 1.15f
                        isCornerAccent -> baseR * 0.85f
                        else -> baseR
                    } * (0.45f + 0.55f * lit)
                    val dotColor = if (isCornerAccent) {
                        palette.accent.copy(alpha = 0.25f + 0.75f * lit)
                    } else {
                        palette.primaryText.copy(alpha = 0.14f + 0.86f * lit)
                    }
                    drawCircle(
                        color = dotColor,
                        radius = dotR,
                        center = Offset(stepX * (c + 0.5f), stepY * (r + 0.5f)),
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier.graphicsLayer {
                    alpha = wordmarkProgress.value
                    translationX = (1f - wordmarkProgress.value) * 20.dp.toPx()
                }
            ) {
                Text(
                    text = "FileNode",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                    ),
                    color = palette.primaryText,
                )
                Text(
                    text = "File Manager · Archive · Vault",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.secondaryText,
                )
            }
        }
    }
}

private val DOT_FONT_5X7: Map<Char, IntArray> = mapOf(
    '0' to intArrayOf(0b01110, 0b10001, 0b10011, 0b10101, 0b11001, 0b10001, 0b01110),
    '1' to intArrayOf(0b00100, 0b01100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110),
    '2' to intArrayOf(0b01110, 0b10001, 0b00001, 0b00110, 0b01000, 0b10000, 0b11111),
    '3' to intArrayOf(0b11110, 0b00001, 0b00001, 0b01110, 0b00001, 0b00001, 0b11110),
    '4' to intArrayOf(0b00010, 0b00110, 0b01010, 0b10010, 0b11111, 0b00010, 0b00010),
    '5' to intArrayOf(0b11111, 0b10000, 0b11110, 0b00001, 0b00001, 0b10001, 0b01110),
    '6' to intArrayOf(0b00110, 0b01000, 0b10000, 0b11110, 0b10001, 0b10001, 0b01110),
    '7' to intArrayOf(0b11111, 0b00001, 0b00010, 0b00100, 0b01000, 0b01000, 0b01000),
    '8' to intArrayOf(0b01110, 0b10001, 0b10001, 0b01110, 0b10001, 0b10001, 0b01110),
    '9' to intArrayOf(0b01110, 0b10001, 0b10001, 0b01111, 0b00001, 0b00010, 0b01100),
    ':' to intArrayOf(0b00000, 0b00100, 0b00100, 0b00000, 0b00100, 0b00100, 0b00000),
)

/**
 * Pixel-matrix instrument clock:
 * - Fixed-width digit slots prevent width shifts.
 * - Only digits that changed transition their 5x7 dot pixels smoothly from previous to next glyph.
 * - Date transitions smoothly on day rollover.
 */
@Composable
fun AnimatedDotMatrixClock(
    timeText: String,
    dateText: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current

    Column(
        modifier = modifier.semantics {
            contentDescription = "$timeText, $dateText"
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            timeText.forEachIndexed { idx, ch ->
                if (ch == ':') {
                    DotMatrixColonSlot(
                        color = palette.primaryText,
                        dotHeight = 40.dp,
                    )
                } else {
                    DotMatrixDigitSlot(
                        digit = ch,
                        color = palette.primaryText,
                        ghostColor = palette.divider.copy(alpha = 0.28f),
                        animate = motion.allowClockAnimation,
                        durationMs = motion.duration(260),
                        slotIndex = idx,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        AnimatedContent(
            targetState = dateText,
            transitionSpec = {
                if (motion.effectivelyReduced || !motion.allowClockAnimation) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    (fadeIn(motion.fastTween(200)) + slideInVertically(motion.fastTween(200)) { it / 3 })
                        .togetherWith(fadeOut(motion.fastTween(140)))
                }
            },
            label = "clockDateTransition",
        ) { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText,
            )
        }
    }
}

@Composable
private fun DotMatrixColonSlot(
    color: Color,
    dotHeight: Dp,
) {
    Canvas(modifier = Modifier.size(width = 8.dp, height = dotHeight)) {
        val r = (size.width * 0.26f).coerceAtLeast(1.8f)
        val cx = size.width / 2f
        drawCircle(color = color, radius = r, center = Offset(cx, size.height * 0.34f))
        drawCircle(color = color, radius = r, center = Offset(cx, size.height * 0.66f))
    }
}

@Composable
private fun DotMatrixDigitSlot(
    digit: Char,
    color: Color,
    ghostColor: Color,
    animate: Boolean,
    durationMs: Int,
    slotIndex: Int,
) {
    var previousDigit by remember(slotIndex) { mutableStateOf(digit) }
    var currentDigit by remember(slotIndex) { mutableStateOf(digit) }
    val transitionProgress = remember(slotIndex) { Animatable(1f) }

    LaunchedEffect(digit) {
        if (digit != currentDigit) {
            previousDigit = currentDigit
            currentDigit = digit
            if (animate && durationMs > 0) {
                transitionProgress.snapTo(0f)
                transitionProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
                )
            } else {
                transitionProgress.snapTo(1f)
            }
        }
    }

    Canvas(modifier = Modifier.size(width = 24.dp, height = 40.dp)) {
        val cols = 5
        val rows = 7
        val stepX = size.width / cols
        val stepY = size.height / rows
        val maxDotR = (minOf(stepX, stepY) * 0.39f).coerceAtLeast(1.4f)

        val prevMask = DOT_FONT_5X7[previousDigit] ?: DOT_FONT_5X7['0']!!
        val nextMask = DOT_FONT_5X7[currentDigit] ?: DOT_FONT_5X7['0']!!
        val rawT = transitionProgress.value

        for (r in 0 until rows) {
            val rowDelay = (r / rows.toFloat()) * 0.25f
            val localT = ((rawT - rowDelay) / (1f - 0.25f)).coerceIn(0f, 1f)
            for (c in 0 until cols) {
                val bit = 1 shl (cols - 1 - c)
                val wasOn = (prevMask[r] and bit) != 0
                val isOn = (nextMask[r] and bit) != 0

                val center = Offset(stepX * (c + 0.5f), stepY * (r + 0.5f))
                val activeWeight = when {
                    wasOn && isOn -> 1f
                    !wasOn && isOn -> localT
                    wasOn && !isOn -> 1f - localT
                    else -> 0f
                }

                // Subtle inactive matrix dot for instrument display precision
                drawCircle(
                    color = ghostColor,
                    radius = maxDotR * 0.45f,
                    center = center,
                )

                if (activeWeight > 0.02f) {
                    drawCircle(
                        color = color.copy(alpha = activeWeight.coerceIn(0f, 1f)),
                        radius = maxDotR * (0.35f + 0.65f * activeWeight),
                        center = center,
                    )
                }
            }
        }
    }
}

/**
 * Animated percentage / integer display that only slides/crossfades on actual numeric changes.
 */
@Composable
fun AnimatedPercentText(
    percent: Int,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val motion = LocalMotionConfig.current
    val animatedPercent by animateIntAsState(
        targetValue = percent.coerceIn(0, 100),
        animationSpec = if (motion.allowChartAnimation && !motion.effectivelyReduced) {
            tween(durationMillis = motion.duration(420), easing = FastOutSlowInEasing)
        } else {
            snap()
        },
        label = "animatedPercent",
    )

    Text(
        text = "$animatedPercent%",
        style = style,
        color = color,
        modifier = modifier,
    )
}

/**
 * Animated count label for multi-select toolbar or badge counters without shifting layout width.
 */
@Composable
fun AnimatedCountLabel(
    count: Int,
    suffix: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val motion = LocalMotionConfig.current
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            targetState = count,
            transitionSpec = {
                if (motion.effectivelyReduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    val dir = if (targetState >= initialState) 1 else -1
                    (fadeIn(motion.fastTween(140)) + slideInVertically(motion.fastTween(160)) { dir * it / 2 })
                        .togetherWith(fadeOut(motion.fastTween(100)) + slideOutVertically(motion.fastTween(140)) { -dir * it / 2 })
                }
            },
            label = "countTicker",
        ) { value ->
            Text(text = value.toString(), style = style, color = color)
        }
        Text(text = suffix, style = style, color = color)
    }
}

/**
 * Unified 9-dot sequential illumination & subtle wave loading indicator matching FileNode's brand symbol.
 */
@Composable
fun NineDotLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    label: String? = null,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current

    val phase = if (!motion.effectivelyReduced) {
        val transition = rememberInfiniteTransition(label = "nineDotLoading")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 9f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = motion.duration(950).coerceAtLeast(350), easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "nineDotPhase",
        )
        anim
    } else {
        4.5f
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val cols = 3
            val rows = 3
            val stepX = this.size.width / cols
            val stepY = this.size.height / rows
            val baseR = (this.size.minDimension / 10f).coerceAtLeast(1.8f)

            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val idx = r * 3 + c
                    val dist = kotlin.math.min(
                        kotlin.math.abs(phase - idx),
                        9f - kotlin.math.abs(phase - idx),
                    )
                    val energy = if (motion.effectivelyReduced) 0.7f else (1f - (dist / 2.6f)).coerceIn(0.18f, 1f)
                    val color = if (r == 0 && c == 2 && energy > 0.65f) {
                        palette.accent
                    } else {
                        palette.primaryText.copy(alpha = energy)
                    }
                    drawCircle(
                        color = color,
                        radius = baseR * (0.72f + 0.42f * energy),
                        center = Offset(stepX * (c + 0.5f), stepY * (r + 0.5f)),
                    )
                }
            }
        }
        if (!label.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondaryText,
            )
        }
    }
}

/**
 * Geometric Nothing-inspired motion glyph for Archive compression / extraction / completion.
 * - COMPRESS: outer nodes converge inward toward central archive cube.
 * - EXTRACT: nodes diverge outward cleanly from central archive.
 * - COMPLETED: transforms into crisp minimal checkmark.
 * - PAUSED: stops cleanly without fake animation.
 */
@Composable
fun ArchiveMotionGlyph(
    type: OperationType,
    status: OperationStatus,
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current

    val isRunning = status == OperationStatus.RUNNING
    val cycle = if (isRunning && !motion.effectivelyReduced) {
        val inf = rememberInfiniteTransition(label = "archiveGlyph")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = motion.duration(1250).coerceAtLeast(500), easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "archiveCycle",
        )
        v
    } else {
        0.5f
    }

    val checkAnim by animateFloatAsState(
        targetValue = if (status == OperationStatus.COMPLETED) 1f else 0f,
        animationSpec = motion.precisionSpring(),
        label = "archiveCheck",
    )

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        DottedStorageRing(
            usedFraction = if (status == OperationStatus.COMPLETED) 1f else progress,
            size = size,
            usedColor = if (status == OperationStatus.FAILED || status == OperationStatus.CANCELLED) palette.accent else palette.accent,
            freeColor = palette.divider,
            reducedMotion = motion.effectivelyReduced,
        ) {
            Canvas(modifier = Modifier.size(size * 0.48f)) {
                val w = this.size.width
                val h = this.size.height
                val cx = w / 2f
                val cy = h / 2f
                if (status == OperationStatus.COMPLETED) {
                    val p = Path().apply {
                        val x1 = cx - w * 0.22f
                        val y1 = cy + h * 0.02f
                        val x2 = cx - w * 0.05f
                        val y2 = cy + h * 0.20f
                        val x3 = cx + w * 0.25f
                        val y3 = cy - h * 0.18f
                        moveTo(x1, y1)
                        val firstSeg = (checkAnim * 2f).coerceIn(0f, 1f)
                        lineTo(x1 + (x2 - x1) * firstSeg, y1 + (y2 - y1) * firstSeg)
                        if (checkAnim > 0.5f) {
                            val secondSeg = ((checkAnim - 0.5f) * 2f).coerceIn(0f, 1f)
                            lineTo(x2 + (x3 - x2) * secondSeg, y2 + (y3 - y2) * secondSeg)
                        }
                    }
                    drawPath(
                        path = p,
                        color = palette.primaryText,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                } else {
                    val outerRadius = this.size.minDimension * 0.38f
                    val innerRadius = this.size.minDimension * 0.12f
                    val t = if (type == OperationType.ARCHIVE_CREATE) cycle else 1f - cycle
                    val curRadius = outerRadius + (innerRadius - outerRadius) * t
                    val dotCount = 6
                    for (i in 0 until dotCount) {
                        val angle = (2.0 * PI * i / dotCount)
                        val dx = cx + (curRadius * cos(angle)).toFloat()
                        val dy = cy + (curRadius * sin(angle)).toFloat()
                        drawCircle(
                            color = palette.primaryText.copy(alpha = if (isRunning) (0.35f + 0.65f * (1f - kotlin.math.abs(t - 0.5f))) else 0.7f),
                            radius = 2.2.dp.toPx(),
                            center = Offset(dx, dy),
                        )
                    }
                    drawCircle(
                        color = if (status == OperationStatus.FAILED) palette.accent else palette.primaryText,
                        radius = 3.2.dp.toPx(),
                        center = Offset(cx, cy),
                    )
                }
            }
        }
    }
}

/**
 * Minimal Nothing-style skeleton placeholder row for delayed loading states.
 */
@Composable
fun MinimalSkeletonRow(
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(palette.divider.copy(alpha = 0.5f))
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.divider.copy(alpha = 0.65f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.32f)
                    .height(9.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.divider.copy(alpha = 0.45f))
            )
        }
    }
}

/**
 * Cohesive Nothing + Swiss empty state container with gentle spring entrance.
 */
@Composable
fun FileNodeEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    var visible by remember { mutableStateOf(motion.effectivelyReduced) }
    LaunchedEffect(Unit) { visible = true }

    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.precisionSpring(),
        label = "emptyStateReveal",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp)
            .graphicsLayer {
                alpha = progress
                val scale = 0.96f + 0.04f * progress
                scaleX = scale
                scaleY = scale
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.material3.Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.secondaryText,
            modifier = Modifier.size(38.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.primaryText,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondaryText,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(modifier = Modifier.height(10.dp))
            androidx.compose.material3.TextButton(
                onClick = onAction,
                modifier = Modifier.pressScale(),
            ) {
                Text(actionLabel, color = palette.accent)
            }
        }
    }
}

/**
 * Animated pill chip with smooth color transition, tactile press scale, and optional haptic feedback.
 */
@Composable
fun FileNodeAnimatedChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    accentSelected: Boolean = false,
    testTag: String = "",
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    val targetBg = when {
        selected && accentSelected -> palette.accent
        selected -> palette.activeChipBg
        else -> palette.cardBg
    }
    val targetFg = when {
        selected && accentSelected -> Color.White
        selected -> palette.activeChipText
        else -> palette.primaryText
    }
    val animBg by androidx.compose.animation.animateColorAsState(
        targetValue = targetBg,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(160),
        label = "chipBg",
    )
    val animFg by androidx.compose.animation.animateColorAsState(
        targetValue = targetFg,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(160),
        label = "chipFg",
    )

    androidx.compose.material3.Surface(
        color = animBg,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .pressScale()
            .clip(RoundedCornerShape(18.dp))
            .clickable {
                if (motion.hapticsEnabled) {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                androidx.compose.material3.Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = animFg,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = animFg,
                maxLines = 1,
            )
        }
    }
}

/**
 * Smooth entrance wrapper for full-screen Compose Dialog overlays (e.g. UniversalFilePickerSheet).
 */
@Composable
fun DialogMotionContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val motion = LocalMotionConfig.current
    val progress = remember { Animatable(if (motion.effectivelyReduced) 1f else 0f) }

    LaunchedEffect(motion.effectivelyReduced) {
        if (motion.effectivelyReduced) {
            progress.snapTo(1f)
        } else {
            progress.animateTo(1f, animationSpec = motion.containerSpring())
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * 28.dp.toPx()
            val scale = 0.985f + 0.015f * p
            scaleX = scale
            scaleY = scale
        }
    ) {
        content()
    }
}

/**
 * Live signal pulse dot used only while an active server or live background task is running.
 */
@Composable
fun LiveSignalDot(
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val motion = LocalMotionConfig.current
    val pulse = if (active && !motion.effectivelyReduced) {
        val inf = rememberInfiniteTransition(label = "liveDotPulse")
        val a by inf.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = motion.duration(780).coerceAtLeast(320), easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "liveDotAlpha",
        )
        a
    } else {
        1f
    }

    Box(
        modifier = modifier
            .size(10.dp)
            .graphicsLayer {
                alpha = if (active) pulse else 0.45f
                val s = if (active && !motion.effectivelyReduced) (0.88f + 0.24f * pulse) else 1f
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .background(color)
    )
}
