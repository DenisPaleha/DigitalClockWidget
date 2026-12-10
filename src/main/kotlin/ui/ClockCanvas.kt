package ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import java.time.LocalTime

private val DIGIT_SEGMENTS = arrayOf(
    booleanArrayOf(true, true, true, true, true, true, false),     // 0
    booleanArrayOf(false, true, true, false, false, false, false), // 1
    booleanArrayOf(true, true, false, true, true, false, true),    // 2
    booleanArrayOf(true, true, true, true, false, false, true),    // 3
    booleanArrayOf(false, true, true, false, false, true, true),   // 4
    booleanArrayOf(true, false, true, true, false, true, true),    // 5
    booleanArrayOf(true, false, true, true, true, true, true),     // 6
    booleanArrayOf(true, true, true, false, false, false, false),  // 7
    booleanArrayOf(true, true, true, true, true, true, true),      // 8
    booleanArrayOf(true, true, true, true, false, true, true)      // 9
)

@Composable
fun DigitalClockCanvas(
    now: LocalTime,
    activeColor: Color,
    alpha: Float = 1f,
    modifier: Modifier = Modifier
) {
    val clampedAlpha = alpha.coerceIn(0f, 1f)
    val effectiveActiveColor = activeColor.copy(alpha = activeColor.alpha * clampedAlpha)
    val inactiveColor = activeColor.copy(alpha = 0.14f * clampedAlpha)

    val h1 = now.hour / 10
    val h2 = now.hour % 10
    val m1 = now.minute / 10
    val m2 = now.minute % 10
    val colonVisible = (now.nano / 500_000_000) == 0

    Canvas(modifier = modifier) {
        val digitHeightPx = size.height
        val digitWidthPx = digitHeightPx * 0.56f
        val digitSpacingPx = digitHeightPx * 0.14f
        val colonWidthPx = digitHeightPx * 0.22f

        var cursorX = 0f
        val digits = intArrayOf(h1, h2, m1, m2)

        for (i in digits.indices) {
            drawSevenSegmentDigit(
                digit = digits[i],
                topLeft = Offset(cursorX, 0f),
                digitSize = Size(digitWidthPx, digitHeightPx),
                activeColor = effectiveActiveColor,
                inactiveColor = inactiveColor
            )
            cursorX += digitWidthPx + digitSpacingPx

            if (i == 1) {
                drawColon(
                    topLeft = Offset(cursorX, 0f),
                    areaSize = Size(colonWidthPx, digitHeightPx),
                    color = if (colonVisible) effectiveActiveColor else inactiveColor
                )
                cursorX += colonWidthPx + digitSpacingPx
            }
        }
    }
}

private fun DrawScope.drawSevenSegmentDigit(
    digit: Int,
    topLeft: Offset,
    digitSize: Size,
    activeColor: Color,
    inactiveColor: Color
) {
    val w = digitSize.width
    val h = digitSize.height
    val t = w * 0.19f
    val halfT = t / 2f
    val gap = t * 0.18f
    val midY = h / 2f
    val activeMask = DIGIT_SEGMENTS[digit.coerceIn(0, 9)]

    fun horizSegment(yCenter: Float, active: Boolean) {
        val color = if (active) activeColor else inactiveColor
        val path = Path().apply {
            moveTo(topLeft.x + halfT + gap, topLeft.y + yCenter)
            lineTo(topLeft.x + t + gap, topLeft.y + yCenter - halfT)
            lineTo(topLeft.x + w - t - gap, topLeft.y + yCenter - halfT)
            lineTo(topLeft.x + w - halfT - gap, topLeft.y + yCenter)
            lineTo(topLeft.x + w - t - gap, topLeft.y + yCenter + halfT)
            lineTo(topLeft.x + t + gap, topLeft.y + yCenter + halfT)
            close()
        }
        drawPath(path, color)
    }

    fun vertSegment(xCenter: Float, yStart: Float, yEnd: Float, active: Boolean) {
        val color = if (active) activeColor else inactiveColor
        val path = Path().apply {
            moveTo(topLeft.x + xCenter, topLeft.y + yStart + gap)
            lineTo(topLeft.x + xCenter + halfT, topLeft.y + yStart + halfT + gap)
            lineTo(topLeft.x + xCenter + halfT, topLeft.y + yEnd - halfT - gap)
            lineTo(topLeft.x + xCenter, topLeft.y + yEnd - gap)
            lineTo(topLeft.x + xCenter - halfT, topLeft.y + yEnd - halfT - gap)
            lineTo(topLeft.x + xCenter - halfT, topLeft.y + yStart + halfT + gap)
            close()
        }
        drawPath(path, color)
    }

    horizSegment(halfT, activeMask[0])
    horizSegment(h - halfT, activeMask[3])
    horizSegment(midY, activeMask[6])

    vertSegment(w - halfT, halfT, midY, activeMask[1])
    vertSegment(w - halfT, midY, h - halfT, activeMask[2])

    vertSegment(halfT, midY, h - halfT, activeMask[4])
    vertSegment(halfT, halfT, midY, activeMask[5])
}

private fun DrawScope.drawColon(
    topLeft: Offset,
    areaSize: Size,
    color: Color
) {
    val dotSize = areaSize.width * 0.65f
    val x = topLeft.x + (areaSize.width - dotSize) / 2f
    val topY = areaSize.height * 0.30f - dotSize / 2f
    val bottomY = areaSize.height * 0.70f - dotSize / 2f

    drawRect(color = color, topLeft = Offset(x, topY), size = Size(dotSize, dotSize))
    drawRect(color = color, topLeft = Offset(x, bottomY), size = Size(dotSize, dotSize))
}