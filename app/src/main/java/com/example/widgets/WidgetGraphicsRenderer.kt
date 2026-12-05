package com.example.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object WidgetGraphicsRenderer {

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
        '%' to intArrayOf(0b11001, 0b11010, 0b00010, 0b00100, 0b01000, 0b01011, 0b10011),
    )

    fun dpToPx(context: Context, dp: Float): Int {
        return (dp * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
    }

    fun renderRoundedSurfaceBitmap(
        widthPx: Int,
        heightPx: Int,
        bgColorInt: Int,
        borderColorInt: Int,
        cornerRadiusPx: Float,
    ): Bitmap {
        val w = widthPx.coerceAtLeast(32)
        val h = heightPx.coerceAtLeast(32)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(1f, 1f, w - 1f, h - 1f)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColorInt
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, fillPaint)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColorInt
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, strokePaint)
        return bmp
    }

    fun renderBrandDotsBitmap(
        sizePx: Int,
        dotColorInt: Int,
        accentColorInt: Int,
    ): Bitmap {
        val s = sizePx.coerceAtLeast(18)
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val step = s / 3f
        val baseR = (s / 10f).coerceAtLeast(1.8f)
        for (r in 0 until 3) {
            for (c in 0 until 3) {
                val isAccent = r == 0 && c == 2
                paint.color = if (isAccent) accentColorInt else dotColorInt
                val rad = if (r == 1 && c == 1) baseR * 1.15f else baseR
                canvas.drawCircle(step * (c + 0.5f), step * (r + 0.5f), rad, paint)
            }
        }
        return bmp
    }

    fun renderStorageRingBitmap(
        sizePx: Int,
        usedPercent: Int,
        palette: ResolvedWidgetPalette,
        doubleRing: Boolean,
        useDotMatrixText: Boolean,
        centerLabel: String = "${usedPercent.coerceIn(0, 100)}%",
    ): Bitmap {
        val s = sizePx.coerceAtLeast(64)
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = s / 2f
        val cy = s / 2f
        val frac = (usedPercent.coerceIn(0, 100) / 100f)

        val outerCount = 28
        val outerR = s * 0.43f
        val dotR = (s * 0.036f).coerceAtLeast(2f)
        val usedOuter = (outerCount * frac).roundToInt()

        for (i in 0 until outerCount) {
            val angle = (-PI / 2.0) + (2.0 * PI * i / outerCount)
            val x = cx + (outerR * cos(angle)).toFloat()
            val y = cy + (outerR * sin(angle)).toFloat()
            paint.color = if (i < usedOuter) palette.accentInt else palette.inactiveDotInt
            canvas.drawCircle(x, y, dotR, paint)
        }

        if (doubleRing) {
            val innerCount = 22
            val innerR = s * 0.33f
            val usedInner = (innerCount * frac).roundToInt()
            for (i in 0 until innerCount) {
                val angle = (-PI / 2.0) + (2.0 * PI * i / innerCount)
                val x = cx + (innerR * cos(angle)).toFloat()
                val y = cy + (innerR * sin(angle)).toFloat()
                paint.color = if (i < usedInner) palette.accentInt else palette.inactiveDotInt
                paint.alpha = if (i < usedInner) 230 else 165
                canvas.drawCircle(x, y, dotR * 0.85f, paint)
            }
            paint.alpha = 255
        }

        if (useDotMatrixText && centerLabel.all { it in DOT_FONT_5X7 }) {
            drawDotMatrixString(
                canvas = canvas,
                text = centerLabel,
                cx = cx,
                cy = cy,
                maxWidth = s * (if (doubleRing) 0.44f else 0.54f),
                colorInt = palette.primaryTextInt,
            )
        } else {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.primaryTextInt
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textSize = s * (if (doubleRing) 0.19f else 0.23f)
            }
            val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(centerLabel, cx, cy - yOffset, textPaint)
        }

        return bmp
    }

    fun renderCleanupDotsBitmap(
        widthPx: Int,
        heightPx: Int,
        categories: List<Pair<String, Long>>,
        palette: ResolvedWidgetPalette,
    ): Bitmap {
        val w = widthPx.coerceAtLeast(120)
        val h = heightPx.coerceAtLeast(24)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val dotCount = (w / 14).coerceIn(12, 28)
        val total = categories.sumOf { it.second }.coerceAtLeast(1L)
        val activeDots = if (categories.isEmpty()) 0 else ((dotCount * 0.72f).roundToInt()).coerceIn(1, dotCount)
        val step = w.toFloat() / dotCount
        val cy = h / 2f
        val r = (minOf(step * 0.34f, h * 0.34f)).coerceAtLeast(2.2f)

        for (i in 0 until dotCount) {
            val cx = step * (i + 0.5f)
            paint.color = when {
                i < (activeDots * 0.55f).roundToInt() -> palette.accentInt
                i < activeDots -> palette.primaryTextInt
                else -> palette.inactiveDotInt
            }
            if (total <= 1L && categories.isEmpty()) {
                paint.color = palette.inactiveDotInt
            }
            canvas.drawCircle(cx, cy, r, paint)
        }
        return bmp
    }

    private fun drawDotMatrixString(
        canvas: Canvas,
        text: String,
        cx: Float,
        cy: Float,
        maxWidth: Float,
        colorInt: Int,
    ) {
        if (text.isEmpty()) return
        val colsPerChar = 5
        val rows = 7
        val gapCols = 1
        val totalCols = text.length * colsPerChar + (text.length - 1) * gapCols
        val cellSize = (maxWidth / totalCols).coerceAtLeast(1.8f)
        val totalWidth = totalCols * cellSize
        val totalHeight = rows * cellSize
        val startX = cx - totalWidth / 2f
        val startY = cy - totalHeight / 2f
        val dotR = (cellSize * 0.42f).coerceAtLeast(1.1f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt }

        var colCursor = 0
        text.forEach { ch ->
            val mask = DOT_FONT_5X7[ch] ?: DOT_FONT_5X7['0']!!
            for (r in 0 until rows) {
                for (c in 0 until colsPerChar) {
                    val bit = 1 shl (colsPerChar - 1 - c)
                    if ((mask[r] and bit) != 0) {
                        val dx = startX + (colCursor + c + 0.5f) * cellSize
                        val dy = startY + (r + 0.5f) * cellSize
                        canvas.drawCircle(dx, dy, dotR, paint)
                    }
                }
            }
            colCursor += colsPerChar + gapCols
        }
    }
}
