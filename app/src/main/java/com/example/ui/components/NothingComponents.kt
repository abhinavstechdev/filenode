package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FileCategory
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.fileNodeSharedBounds
import com.example.ui.theme.fileNodeSharedElement
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Iconic 3x3 Nothing-inspired FileNode brand symbol.
 */
@Composable
fun FileNodeBrandSymbol(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    dotColor: Color = LocalFileNodePalette.current.primaryText,
    highlightAccent: Boolean = false,
) {
    val accent = LocalFileNodePalette.current.accent
    Canvas(modifier = modifier.size(size)) {
        val cols = 3
        val rows = 3
        val stepX = this.size.width / cols
        val stepY = this.size.height / rows
        val baseRadius = (this.size.minDimension / 10f).coerceAtLeast(1.8f)

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                // Reference pattern: slightly varied dot radii forming the FileNode node matrix
                val isNode = !(r == 0 && c == 2) || highlightAccent
                val radius = when {
                    r == 1 && c == 1 -> baseRadius * 1.15f
                    isNode -> baseRadius
                    else -> baseRadius * 0.72f
                }
                val color = if (highlightAccent && r == 0 && c == 2) accent else dotColor
                drawCircle(
                    color = color,
                    radius = radius,
                    center = Offset(stepX * (c + 0.5f), stepY * (r + 0.5f)),
                )
            }
        }
    }
}

/**
 * Decorative fading dot-matrix grid matching the reference Home clock & Tools header.
 * Supports one-time wave reveal, refresh wave pulse, and touch-triggered ripple propagation,
 * while remaining completely static when idle.
 */
@Composable
fun DotMatrixPattern(
    modifier: Modifier = Modifier,
    columns: Int = 7,
    rows: Int = 5,
    dotColor: Color = LocalFileNodePalette.current.secondaryText,
    playInitialWave: Boolean = false,
    refreshSignal: Any? = null,
) {
    val motion = LocalMotionConfig.current
    val palette = LocalFileNodePalette.current
    val waveProgress = remember { Animatable(if (playInitialWave && motion.allowDotGridMotion) 0f else 1f) }
    val rippleProgress = remember { Animatable(0f) }
    var rippleOrigin by remember { mutableStateOf(Offset.Unspecified) }

    LaunchedEffect(playInitialWave, motion.allowDotGridMotion) {
        if (playInitialWave && motion.allowDotGridMotion) {
            waveProgress.snapTo(0f)
            waveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = motion.duration(520), easing = FastOutSlowInEasing),
            )
        } else {
            waveProgress.snapTo(1f)
        }
    }

    LaunchedEffect(refreshSignal) {
        if (refreshSignal != null && refreshSignal != 0 && motion.allowDotGridMotion) {
            waveProgress.snapTo(0f)
            waveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = motion.duration(440), easing = FastOutSlowInEasing),
            )
        }
    }

    LaunchedEffect(rippleOrigin, motion.allowDotGridMotion) {
        if (rippleOrigin != Offset.Unspecified && motion.allowDotGridMotion) {
            rippleProgress.snapTo(0f)
            rippleProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = motion.duration(560), easing = FastOutSlowInEasing),
            )
            rippleOrigin = Offset.Unspecified
        }
    }

    val precomputedDots = remember(columns, rows) {
        Array(rows * columns) { idx ->
            val r = idx / columns
            val c = idx % columns
            val distRatio = ((c.toFloat() / columns) + (r.toFloat() / rows)) / 2f
            val waveThreshold = distRatio * 0.65f
            val baseAlpha = (0.55f - distRatio * 0.4f).coerceIn(0.10f, 0.65f)
            val radiusScale = 1f - distRatio * 0.35f
            floatArrayOf(waveThreshold, baseAlpha, radiusScale)
        }
    }

    Canvas(
        modifier = modifier.pointerInput(motion.allowDotGridMotion) {
            if (!motion.allowDotGridMotion) return@pointerInput
            detectTapGestures { offset ->
                rippleOrigin = offset
            }
        }
    ) {
        val stepX = size.width / columns
        val stepY = size.height / rows
        val maxR = (minOf(stepX, stepY) * 0.24f).coerceAtLeast(1.5f)
        val diagMax = kotlin.math.hypot(size.width, size.height).coerceAtLeast(1f)
        val wProg = waveProgress.value
        val rProg = rippleProgress.value
        val hasRipple = rippleOrigin != Offset.Unspecified && rProg < 1f

        for (r in 0 until rows) {
            val cy = stepY * (r + 0.5f)
            for (c in 0 until columns) {
                val meta = precomputedDots[r * columns + c]
                val waveThreshold = meta[0]
                val baseAlpha = meta[1]
                val radiusScale = meta[2]
                val cx = stepX * (c + 0.5f)
                val waveAlpha = if (wProg >= 1f) 1f else ((wProg - waveThreshold) / 0.35f).coerceIn(0f, 1f)

                var rippleBoost = 0f
                if (hasRipple) {
                    val dist = kotlin.math.hypot(cx - rippleOrigin.x, cy - rippleOrigin.y) / diagMax
                    val ringDelta = kotlin.math.abs(dist - rProg * 0.95f)
                    if (ringDelta < 0.24f) {
                        rippleBoost = ((1f - ringDelta / 0.24f) * (1f - rProg)).coerceIn(0f, 1f)
                    }
                }

                val finalAlpha = (baseAlpha * waveAlpha + rippleBoost * 0.42f).coerceIn(0.05f, 0.95f)
                val radius = maxR * radiusScale * (0.6f + 0.4f * waveAlpha) * (1f + rippleBoost * 0.45f)
                val color = if (rippleBoost > 0.35f) {
                    androidx.compose.ui.graphics.lerp(dotColor, palette.accent, rippleBoost * 0.45f)
                } else {
                    dotColor
                }
                drawCircle(
                    color = color.copy(alpha = finalAlpha),
                    radius = radius,
                    center = Offset(cx, cy),
                )
            }
        }
    }
}

/**
 * Nothing-style double-ring or single-ring dotted circular storage gauge.
 */
@Composable
fun DottedStorageRing(
    usedFraction: Float,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    usedColor: Color = LocalFileNodePalette.current.accent,
    freeColor: Color = LocalFileNodePalette.current.inactiveDot,
    reducedMotion: Boolean = false,
    revealOnAppear: Boolean = true,
    centerContent: @Composable () -> Unit = {},
) {
    val motion = LocalMotionConfig.current
    val effectiveReduced = reducedMotion || !motion.allowChartAnimation || motion.effectivelyReduced
    var appeared by remember { mutableStateOf(!revealOnAppear || effectiveReduced) }
    LaunchedEffect(Unit) {
        if (!appeared) appeared = true
    }

    val animatedFraction by animateFloatAsState(
        targetValue = if (appeared) usedFraction.coerceIn(0f, 1f) else 0f,
        animationSpec = if (effectiveReduced) snap() else motion.precisionSpring(),
        label = "storageRingFraction",
    )

    val outerVectors = remember {
        Array(28) { i ->
            val angle = (-PI / 2.0) + (2.0 * PI * i / 28)
            floatArrayOf(cos(angle).toFloat(), sin(angle).toFloat())
        }
    }
    val innerVectors = remember {
        Array(24) { i ->
            val angle = (-PI / 2.0) + (2.0 * PI * i / 24)
            floatArrayOf(cos(angle).toFloat(), sin(angle).toFloat())
        }
    }
    val innerUsedColor = remember(usedColor) { usedColor.copy(alpha = 0.9f) }
    val innerFreeColor = remember(freeColor) { freeColor.copy(alpha = 0.65f) }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outerCount = 28
            val innerCount = 24
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val outerR = this.size.minDimension * 0.43f
            val innerR = this.size.minDimension * 0.32f
            val dotR = this.size.minDimension * 0.036f

            val usedOuter = (outerCount * animatedFraction).roundToInt()
            val usedInner = (innerCount * animatedFraction).roundToInt()

            for (i in 0 until outerCount) {
                val vec = outerVectors[i]
                drawCircle(
                    color = if (i < usedOuter) usedColor else freeColor,
                    radius = dotR,
                    center = Offset(cx + outerR * vec[0], cy + outerR * vec[1]),
                )
            }
            for (i in 0 until innerCount) {
                val vec = innerVectors[i]
                drawCircle(
                    color = if (i < usedInner) innerUsedColor else innerFreeColor,
                    radius = dotR * 0.88f,
                    center = Offset(cx + innerR * vec[0], cy + innerR * vec[1]),
                )
            }
        }
        centerContent()
    }
}

data class RingSegment(
    val label: String,
    val bytes: Long,
    val color: Color,
)

/**
 * Multi-category dotted circular chart matching the Storage Analyzer blueprint.
 * Smoothly transitions segment fractions and supports category highlight focus.
 */
@Composable
fun DottedCategoryChart(
    segments: List<RingSegment>,
    totalBytes: Long,
    centerTitle: String,
    centerSubtitle: String,
    modifier: Modifier = Modifier,
    size: Dp = 148.dp,
    emptyColor: Color = LocalFileNodePalette.current.chartChartFaintDot,
    highlightedLabel: String? = null,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    var appeared by remember { mutableStateOf(!motion.allowChartAnimation || motion.effectivelyReduced) }
    LaunchedEffect(Unit) {
        if (!appeared) appeared = true
    }

    val safeTotal = totalBytes.coerceAtLeast(1L).toFloat()
    val animatedFractions = segments.mapIndexed { idx, seg ->
        val targetFrac = if (appeared) (seg.bytes.toFloat() / safeTotal).coerceIn(0f, 1f) else 0f
        animateFloatAsState(
            targetValue = targetFrac,
            animationSpec = if (!motion.allowChartAnimation || motion.effectivelyReduced) snap() else motion.precisionSpring(),
            label = "segFrac_$idx",
        ).value
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outerCount = 32
            val innerCount = 26
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val outerR = this.size.minDimension * 0.44f
            val innerR = this.size.minDimension * 0.35f
            val dotR = this.size.minDimension * 0.030f

            val outerColors = MutableList(outerCount) { emptyColor }
            val innerColors = MutableList(innerCount) { emptyColor }
            val outerScales = FloatArray(outerCount) { 1f }
            val innerScales = FloatArray(innerCount) { 1f }

            var outerIdx = 0
            var innerIdx = 0
            segments.forEachIndexed { idx, seg ->
                val frac = animatedFractions.getOrElse(idx) { 0f }
                val isSelected = highlightedLabel != null && seg.label == highlightedLabel
                val dimOthers = highlightedLabel != null && seg.label != highlightedLabel
                val segColor = if (dimOthers) seg.color.copy(alpha = 0.25f) else seg.color
                val dotScale = if (isSelected) 1.26f else 1f
                val oCount = if (seg.bytes > 0L) (frac * outerCount).roundToInt().coerceAtLeast(1) else 0
                val iCount = if (seg.bytes > 0L) (frac * innerCount).roundToInt().coerceAtLeast(1) else 0
                repeat(oCount) {
                    if (outerIdx < outerCount) {
                        outerColors[outerIdx] = segColor
                        outerScales[outerIdx] = dotScale
                        outerIdx++
                    }
                }
                repeat(iCount) {
                    if (innerIdx < innerCount) {
                        innerColors[innerIdx] = segColor
                        innerScales[innerIdx] = dotScale
                        innerIdx++
                    }
                }
            }

            for (i in 0 until outerCount) {
                val angle = (-PI / 2.0) + (2.0 * PI * i / outerCount)
                drawCircle(
                    color = outerColors[i],
                    radius = dotR * outerScales[i],
                    center = Offset(cx + (outerR * cos(angle)).toFloat(), cy + (outerR * sin(angle)).toFloat()),
                )
            }
            for (i in 0 until innerCount) {
                val angle = (-PI / 2.0) + (2.0 * PI * i / innerCount)
                drawCircle(
                    color = innerColors[i],
                    radius = dotR * 0.88f * innerScales[i],
                    center = Offset(cx + (innerR * cos(angle)).toFloat(), cy + (innerR * sin(angle)).toFloat()),
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerTitle,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.primaryText,
            )
            Text(
                text = centerSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondaryText,
            )
        }
    }
}

enum class MainNavTab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Home", Icons.Outlined.Home),
    FILES("files", "Files", Icons.Outlined.Folder),
    TOOLS("tools", "Tools", Icons.Outlined.Construction),
    VAULT("vault", "Vault", Icons.Outlined.Shield),
}

@Composable
fun FileNodeBottomNavigationBar(
    selectedTab: MainNavTab,
    onSelectTab: (MainNavTab) -> Unit,
    hapticEnabled: Boolean = true,
    reducedMotion: Boolean = false,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val tabs = MainNavTab.entries
    val effectiveReduced = reducedMotion || motion.effectivelyReduced

    Surface(
        color = palette.navContainerBg,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(width = 0.5.dp, color = palette.divider),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .height(58.dp),
        ) {
            val slotWidth = maxWidth / tabs.size
            val selectedIdx = tabs.indexOf(selectedTab).coerceAtLeast(0).toFloat()
            val animatedIndex by animateFloatAsState(
                targetValue = selectedIdx,
                animationSpec = if (effectiveReduced) snap() else motion.precisionSpring(lowBounce = true),
                label = "navCapsuleIndex",
            )
            // Dynamic horizontal stretch during capsule flight via GPU graphicsLayer (zero layout passes)
            val velocityDelta = kotlin.math.abs(selectedIdx - animatedIndex).coerceIn(0f, 1.5f)
            val stretchFactor = if (effectiveReduced) 1f else 1f + (velocityDelta * 0.16f)

            // Single morphing capsule indicator
            Box(
                modifier = Modifier
                    .width(slotWidth)
                    .fillMaxHeight()
                    .padding(horizontal = 4.dp)
                    .graphicsLayer {
                        translationX = animatedIndex * slotWidth.toPx()
                        scaleX = stretchFactor
                        transformOrigin = TransformOrigin.Center
                    }
                    .background(palette.navSelectedPillBg, RoundedCornerShape(28.dp))
            )

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val tint by animateColorAsState(
                        targetValue = if (isSelected) palette.navSelectedContent else palette.navUnselectedContent,
                        animationSpec = if (effectiveReduced) snap() else motion.fastTween(160),
                        label = "navTint_${tab.name}",
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected && !effectiveReduced) 1.06f else 1f,
                        animationSpec = if (effectiveReduced) snap() else motion.precisionSpring(),
                        label = "navScale_${tab.name}",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(28.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (hapticEnabled && motion.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelectTab(tab)
                            }
                            .testTag("nav_tab_${tab.route}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BentoNavigationCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlightedDark: Boolean = false,
    sharedKey: String? = null,
    testTag: String = "",
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val bg = if (highlightedDark) palette.darkSurface else palette.cardBg
    val fg = if (highlightedDark) palette.onDarkSurface else palette.primaryText
    val subFg = if (highlightedDark) palette.onDarkSurfaceSecondary else palette.secondaryText

    val sharedContainerMod = if (sharedKey != null) {
        Modifier.fileNodeSharedBounds("bento_container_$sharedKey", cornerRadius = 20.dp)
    } else {
        Modifier
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .then(sharedContainerMod)
            .pressScale()
            .clip(RoundedCornerShape(20.dp))
            .clickable {
                if (motion.hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.NorthEast,
                contentDescription = null,
                tint = subFg,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(16.dp),
            )
            Column(modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = fg,
                    modifier = Modifier
                        .size(26.dp)
                        .then(if (sharedKey != null) Modifier.fileNodeSharedElement("bento_icon_$sharedKey") else Modifier),
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (sharedKey != null) Modifier.fileNodeSharedElement("bento_title_$sharedKey") else Modifier,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun SectionHeaderLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.sp),
        color = palette.secondaryText,
        modifier = modifier,
    )
}

fun iconForFile(isDirectory: Boolean, category: FileCategory, extension: String): ImageVector {
    if (isDirectory) return Icons.Outlined.Folder
    return when (category) {
        FileCategory.IMAGES -> Icons.Outlined.Image
        FileCategory.VIDEOS -> Icons.Outlined.VideoFile
        FileCategory.AUDIO -> Icons.Outlined.AudioFile
        FileCategory.DOCUMENTS -> Icons.Outlined.Description
        FileCategory.ARCHIVES -> Icons.Outlined.Archive
        FileCategory.APK -> Icons.Outlined.Android
        else -> when (extension.lowercase()) {
            "zip", "rar", "7z", "tar", "gz" -> Icons.Outlined.Archive
            "apk" -> Icons.Outlined.Android
            else -> Icons.Outlined.InsertDriveFile
        }
    }
}
