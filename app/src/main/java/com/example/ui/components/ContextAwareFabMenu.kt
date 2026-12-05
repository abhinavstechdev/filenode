package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.delay

@Immutable
data class FabMenuAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val subtitle: String? = null,
    val enabled: Boolean = true,
    val testTag: String? = null,
    val onClick: () -> Unit,
)

/**
 * Context-aware floating action button and staggered action menu matching the FileNode
 * Nothing OS + Swiss Minimalism motion system.
 *
 * Automatically dismisses on outside tap, when actions become empty, or when leaving the screen.
 */
@Composable
fun ContextAwareFabMenu(
    actions: List<FabMenuAction>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = actions.isNotEmpty(),
    bottomOffset: Dp = 18.dp,
    fabTestTag: String = "context_fab_button",
    fabContentDescription: String = "Actions",
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val showFab = visible && actions.isNotEmpty()

    LaunchedEffect(showFab) {
        if (!showFab && expanded) {
            onExpandedChange(false)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (expanded) {
                onExpandedChange(false)
            }
        }
    }

    val animatedBottomOffset by animateDpAsState(
        targetValue = bottomOffset,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.precisionSpring(),
        label = "fabBottomOffset",
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxMenuHeight = (maxHeight - animatedBottomOffset - 112.dp).coerceIn(160.dp, 400.dp)

        // Subtle background dimming with outside-tap dismissal
        AnimatedVisibility(
            visible = showFab && expanded,
            enter = if (motion.effectivelyReduced) fadeIn(snap()) else fadeIn(motion.fastTween(160)),
            exit = if (motion.effectivelyReduced) fadeOut(snap()) else fadeOut(motion.fastTween(140)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.24f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onExpandedChange(false) },
            )
        }

        val fabRotation by animateFloatAsState(
            targetValue = if (expanded && showFab) 45f else 0f,
            animationSpec = if (motion.effectivelyReduced) snap() else motion.precisionSpring(lowBounce = true),
            label = "contextFabRotation",
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = animatedBottomOffset),
            horizontalAlignment = Alignment.End,
        ) {
            AnimatedVisibility(
                visible = showFab && expanded,
                enter = if (motion.effectivelyReduced) {
                    fadeIn(snap())
                } else {
                    fadeIn(motion.fastTween(180)) +
                        expandVertically(motion.precisionSpring(), expandFrom = Alignment.Bottom) +
                        scaleIn(
                            animationSpec = motion.precisionSpring(),
                            initialScale = 0.90f,
                            transformOrigin = TransformOrigin(0.9f, 1f),
                        )
                },
                exit = if (motion.effectivelyReduced) {
                    fadeOut(snap())
                } else {
                    fadeOut(motion.fastTween(130)) +
                        shrinkVertically(motion.fastTween(140), shrinkTowards = Alignment.Bottom) +
                        scaleOut(
                            animationSpec = motion.fastTween(130),
                            targetScale = 0.92f,
                            transformOrigin = TransformOrigin(0.9f, 1f),
                        )
                },
            ) {
                Surface(
                    color = palette.darkSurface,
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .padding(bottom = 12.dp)
                        .widthIn(min = 210.dp, max = 276.dp)
                        .heightIn(max = maxMenuHeight),
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 8.dp),
                    ) {
                        actions.forEachIndexed { index, action ->
                            StaggeredFabMenuItem(
                                action = action,
                                index = index,
                                totalCount = actions.size,
                                menuExpanded = expanded,
                                onDismiss = { onExpandedChange(false) },
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showFab,
                enter = if (motion.effectivelyReduced) {
                    fadeIn(snap())
                } else {
                    fadeIn(motion.fastTween(160)) + scaleIn(
                        animationSpec = motion.precisionSpring(lowBounce = true),
                        initialScale = 0.80f,
                    )
                },
                exit = if (motion.effectivelyReduced) {
                    fadeOut(snap())
                } else {
                    fadeOut(motion.fastTween(120)) + scaleOut(
                        animationSpec = motion.fastTween(140),
                        targetScale = 0.80f,
                    )
                },
            ) {
                FloatingActionButton(
                    onClick = {
                        if (motion.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onExpandedChange(!expanded)
                    },
                    shape = CircleShape,
                    containerColor = palette.accent,
                    contentColor = PureWhite,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .size(56.dp)
                        .pressScale(pressedScale = 0.92f)
                        .testTag(fabTestTag),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = if (expanded) "Close $fabContentDescription" else fabContentDescription,
                        modifier = Modifier.graphicsLayer {
                            rotationZ = fabRotation
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun StaggeredFabMenuItem(
    action: FabMenuAction,
    index: Int,
    totalCount: Int,
    menuExpanded: Boolean,
    onDismiss: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val progress = remember { Animatable(if (motion.effectivelyReduced) 1f else 0f) }

    LaunchedEffect(menuExpanded, motion.effectivelyReduced) {
        if (!menuExpanded) {
            progress.snapTo(0f)
            return@LaunchedEffect
        }
        if (motion.effectivelyReduced || !motion.allowStagger) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        val reverseIndex = (totalCount - 1 - index).coerceAtLeast(0)
        val delayMs = motion.staggerDelayMs(reverseIndex, maxItems = 7, stepMs = 24)
        if (delayMs > 0L) delay(delayMs)
        progress.animateTo(1f, animationSpec = motion.precisionSpring())
    }

    val itemModifier = Modifier
        .widthIn(min = 210.dp, max = 276.dp)
        .graphicsLayer {
            val v = progress.value
            alpha = v
            translationY = (1f - v) * 14f
        }
        .alpha(if (action.enabled) 1f else 0.45f)
        .pressScale(enabled = action.enabled)
        .clickable(enabled = action.enabled) {
            if (motion.hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onDismiss()
            action.onClick()
        }
        .let { base ->
            if (action.testTag != null) base.testTag(action.testTag) else base
        }
        .padding(horizontal = 16.dp, vertical = 11.dp)

    Row(
        modifier = itemModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Icon(
            imageVector = action.icon,
            contentDescription = action.label,
            tint = palette.onDarkSurface,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = action.label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = palette.onDarkSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!action.subtitle.isNullOrBlank()) {
                Text(
                    text = action.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onDarkSurfaceSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
