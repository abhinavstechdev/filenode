package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Build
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FileCategory
import com.example.ui.theme.LocalFileNodePalette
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
 */
@Composable
fun DotMatrixPattern(
    modifier: Modifier = Modifier,
    columns: Int = 7,
    rows: Int = 5,
    dotColor: Color = LocalFileNodePalette.current.secondaryText,
) {
    Canvas(modifier = modifier) {
        val stepX = size.width / columns
        val stepY = size.height / rows
        val maxR = (minOf(stepX, stepY) * 0.24f).coerceAtLeast(1.5f)
        for (r in 0 until rows) {
            for (c in 0 until columns) {
                val distRatio = ((c.toFloat() / columns) + (r.toFloat() / rows)) / 2f
                val alpha = (0.55f - distRatio * 0.4f).coerceIn(0.10f, 0.65f)
                val radius = maxR * (1f - distRatio * 0.35f)
                drawCircle(
                    color = dotColor.copy(alpha = alpha),
                    radius = radius,
                    center = Offset(stepX * (c + 0.5f), stepY * (r + 0.5f)),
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
    centerContent: @Composable () -> Unit = {},
) {
    val animatedFraction by animateFloatAsState(
        targetValue = usedFraction.coerceIn(0f, 1f),
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = 220f),
        label = "storageRingFraction",
    )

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
                val angle = (-PI / 2.0) + (2.0 * PI * i / outerCount)
                val x = cx + (outerR * cos(angle)).toFloat()
                val y = cy + (outerR * sin(angle)).toFloat()
                drawCircle(
                    color = if (i < usedOuter) usedColor else freeColor,
                    radius = dotR,
                    center = Offset(x, y),
                )
            }
            for (i in 0 until innerCount) {
                val angle = (-PI / 2.0) + (2.0 * PI * i / innerCount)
                val x = cx + (innerR * cos(angle)).toFloat()
                val y = cy + (innerR * sin(angle)).toFloat()
                drawCircle(
                    color = if (i < usedInner) usedColor.copy(alpha = 0.9f) else freeColor.copy(alpha = 0.65f),
                    radius = dotR * 0.88f,
                    center = Offset(x, y),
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
) {
    val palette = LocalFileNodePalette.current
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outerCount = 32
            val innerCount = 26
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val outerR = this.size.minDimension * 0.44f
            val innerR = this.size.minDimension * 0.35f
            val dotR = this.size.minDimension * 0.030f

            val safeTotal = totalBytes.coerceAtLeast(1L)
            val outerColors = MutableList(outerCount) { emptyColor }
            val innerColors = MutableList(innerCount) { emptyColor }

            var outerIdx = 0
            var innerIdx = 0
            segments.forEach { seg ->
                val frac = (seg.bytes.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
                val oCount = (frac * outerCount).roundToInt().coerceAtLeast(if (seg.bytes > 0) 1 else 0)
                val iCount = (frac * innerCount).roundToInt().coerceAtLeast(if (seg.bytes > 0) 1 else 0)
                repeat(oCount) {
                    if (outerIdx < outerCount) outerColors[outerIdx++] = seg.color
                }
                repeat(iCount) {
                    if (innerIdx < innerCount) innerColors[innerIdx++] = seg.color
                }
            }

            for (i in 0 until outerCount) {
                val angle = (-PI / 2.0) + (2.0 * PI * i / outerCount)
                drawCircle(
                    color = outerColors[i],
                    radius = dotR,
                    center = Offset(cx + (outerR * cos(angle)).toFloat(), cy + (outerR * sin(angle)).toFloat()),
                )
            }
            for (i in 0 until innerCount) {
                val angle = (-PI / 2.0) + (2.0 * PI * i / innerCount)
                drawCircle(
                    color = innerColors[i],
                    radius = dotR * 0.88f,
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
    val haptic = LocalHapticFeedback.current
    val tabs = MainNavTab.entries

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
            val selectedIdx = tabs.indexOf(selectedTab).coerceAtLeast(0)
            val pillOffset by animateDpAsState(
                targetValue = slotWidth * selectedIdx,
                animationSpec = if (reducedMotion) tween(0) else spring(stiffness = 450f, dampingRatio = 0.85f),
                label = "navCapsuleOffset",
            )

            // Sliding rounded black/white capsule indicator
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .padding(horizontal = 4.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(palette.navSelectedPillBg)
            )

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val tint by animateColorAsState(
                        targetValue = if (isSelected) palette.navSelectedContent else palette.navUnselectedContent,
                        animationSpec = tween(if (reducedMotion) 0 else 150),
                        label = "navTint_${tab.name}",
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
                                if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                            modifier = Modifier.size(22.dp),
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
    testTag: String = "",
) {
    val palette = LocalFileNodePalette.current
    val bg = if (highlightedDark) palette.darkSurface else palette.cardBg
    val fg = if (highlightedDark) palette.onDarkSurface else palette.primaryText
    val subFg = if (highlightedDark) palette.onDarkSurfaceSecondary else palette.secondaryText

    Surface(
        color = bg,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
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
                    modifier = Modifier.size(26.dp),
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
