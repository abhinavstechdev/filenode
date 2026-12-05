package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import kotlin.math.hypot

@Composable
fun PatternLockView(
    modifier: Modifier = Modifier,
    size: Dp = 236.dp,
    onPatternComplete: (String) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current

    var selectedNodes by remember { mutableStateOf<List<Int>>(emptyList()) }
    var activeFinger by remember { mutableStateOf<Offset?>(null) }

    val nodeActivation = List(9) { idx ->
        val anim by animateFloatAsState(
            targetValue = if (idx in selectedNodes) 1f else 0f,
            animationSpec = if (motion.effectivelyReduced) snap() else motion.precisionSpring(lowBounce = true),
            label = "patternNode_$idx",
        )
        anim
    }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "3 by 3 pattern unlock grid" }
            .pointerInput(motion.hapticsEnabled) {
                fun nodeCenter(index: Int): Offset {
                    val col = index % 3
                    val row = index / 3
                    val pad = this.size.width * 0.17f
                    val step = (this.size.width - pad * 2f) / 2f
                    return Offset(pad + col * step, pad + row * step)
                }

                fun hitTest(pos: Offset): Int? {
                    val hitRadius = this.size.width * 0.13f
                    for (i in 0 until 9) {
                        val c = nodeCenter(i)
                        if (hypot(pos.x - c.x, pos.y - c.y) <= hitRadius) return i
                    }
                    return null
                }

                detectDragGestures(
                    onDragStart = { start ->
                        val hit = hitTest(start)
                        selectedNodes = if (hit != null) listOf(hit) else emptyList()
                        activeFinger = start
                        if (hit != null && motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val pos = change.position
                        activeFinger = pos
                        val hit = hitTest(pos)
                        if (hit != null && hit !in selectedNodes) {
                            selectedNodes = selectedNodes + hit
                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDragEnd = {
                        activeFinger = null
                        if (selectedNodes.size >= 4) {
                            onPatternComplete("P:" + selectedNodes.joinToString("-"))
                        }
                        selectedNodes = emptyList()
                    },
                    onDragCancel = {
                        activeFinger = null
                        selectedNodes = emptyList()
                    },
                )
            }
    ) {
        val pad = this.size.width * 0.17f
        val step = (this.size.width - pad * 2f) / 2f
        val centers = List(9) { idx ->
            Offset(pad + (idx % 3) * step, pad + (idx / 3) * step)
        }

        // Connector lines
        if (selectedNodes.isNotEmpty()) {
            for (i in 0 until selectedNodes.lastIndex) {
                drawLine(
                    color = palette.accent,
                    start = centers[selectedNodes[i]],
                    end = centers[selectedNodes[i + 1]],
                    strokeWidth = 6f,
                    cap = StrokeCap.Round,
                )
            }
            activeFinger?.let { finger ->
                drawLine(
                    color = palette.accent.copy(alpha = 0.55f),
                    start = centers[selectedNodes.last()],
                    end = finger,
                    strokeWidth = 5f,
                    cap = StrokeCap.Round,
                )
            }
        }

        // 3x3 Dot-Matrix Nodes
        centers.forEachIndexed { idx, center ->
            val isSelected = idx in selectedNodes
            val t = nodeActivation[idx]
            drawCircle(
                color = if (t > 0.05f) palette.accent.copy(alpha = 0.22f * t) else palette.cardBg,
                radius = 22f + 12f * t,
                center = center,
            )
            drawCircle(
                color = if (isSelected) palette.accent else palette.secondaryText,
                radius = 9f + 3f * t,
                center = center,
            )
        }
    }
}
