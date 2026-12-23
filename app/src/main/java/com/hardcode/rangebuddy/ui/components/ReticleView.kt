package com.hardcode.rangebuddy.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import com.hardcode.rangebuddy.logic.UnitConverter
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Renders an accurate illuminated glass scope reticle with the bullet impact / holdover indicator.
 *
 * Sign convention:
 * - [impactXMOA]: positive = right of center, negative = left of center
 *   (matches bullet drift AND where to place the target on the reticle for a wind holdover)
 * - [impactYMOA]: positive = below center (drop), negative = above center (rise)
 *   (matches bullet drop AND where to place the target on the reticle for an elevation holdover)
 */
@Composable
fun ReticleView(
    impactYMOA: Double,
    impactXMOA: Double,
    reticleType: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(Color(0xFFDCE3EB))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val radius = minOf(centerX, centerY)

            // Realistic coated-optic lens gradient with subtle edge vignette
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFF1F5F9),
                        Color(0xFFD8E1EC),
                        Color(0xFFAAB8C8)
                    ),
                    center = Offset(centerX, centerY),
                    radius = radius
                ),
                radius = radius
            )

            // Radius represents 40 MOA (~11.6 MIL) FOV
            val fovRadiusMOA = 40f
            val pixelsPerMOA = radius / fovRadiusMOA

            // Anodized dual-ring scope tube bezel
            drawCircle(
                color = Color(0xFF0E1319),
                radius = radius - 3.5f,
                style = Stroke(width = 7f)
            )
            drawCircle(
                color = Color(0xFF3A4656),
                radius = radius - 8f,
                style = Stroke(width = 1.5f)
            )

            when {
                reticleType == "Chevron" -> drawChevronReticle(centerX, centerY, pixelsPerMOA)
                reticleType == "TMR" -> drawTMRReticle(centerX, centerY, pixelsPerMOA)
                reticleType.contains("EBR-7C", ignoreCase = true) -> drawMOAChristmasTreeReticle(centerX, centerY, pixelsPerMOA)
                reticleType.contains("MOA", ignoreCase = true) -> drawMOAHashReticle(centerX, centerY, pixelsPerMOA)
                else -> drawMilDotReticle(centerX, centerY, pixelsPerMOA)
            }

            // Draw Holdover / Impact Point
            val shiftX = (impactXMOA * pixelsPerMOA).toFloat()
            val shiftY = (impactYMOA * pixelsPerMOA).toFloat()
            val distFromCenter = hypot(shiftX.toDouble(), shiftY.toDouble()).toFloat()
            val maxDrawRadius = radius - 10f

            if (distFromCenter <= maxDrawRadius) {
                val impactX = centerX + shiftX
                val impactY = centerY + shiftY
                val xSize = (radius * 0.055f).coerceIn(6f, 14f)

                drawCircle(
                    color = Color.Red.copy(alpha = 0.25f),
                    radius = xSize * 1.15f,
                    center = Offset(impactX, impactY)
                )
                drawLine(
                    color = Color.Red,
                    start = Offset(impactX - xSize, impactY - xSize),
                    end = Offset(impactX + xSize, impactY + xSize),
                    strokeWidth = 3.5f
                )
                drawLine(
                    color = Color.Red,
                    start = Offset(impactX + xSize, impactY - xSize),
                    end = Offset(impactX - xSize, impactY + xSize),
                    strokeWidth = 3.5f
                )
            } else {
                // Off-scale edge arrow indicating direction when holdover exceeds 40 MOA
                val angle = atan2(shiftY.toDouble(), shiftX.toDouble())
                val tipX = centerX + (maxDrawRadius * cos(angle)).toFloat()
                val tipY = centerY + (maxDrawRadius * sin(angle)).toFloat()
                val arrowSize = (radius * 0.11f).coerceIn(10f, 20f)
                val backLeftX = tipX - (arrowSize * cos(angle - 0.45)).toFloat()
                val backLeftY = tipY - (arrowSize * sin(angle - 0.45)).toFloat()
                val backRightX = tipX - (arrowSize * cos(angle + 0.45)).toFloat()
                val backRightY = tipY - (arrowSize * sin(angle + 0.45)).toFloat()

                val arrowPath = Path().apply {
                    moveTo(tipX, tipY)
                    lineTo(backLeftX, backLeftY)
                    lineTo(backRightX, backRightY)
                    close()
                }
                drawPath(path = arrowPath, color = Color.Red)
            }
        }
    }
}

private fun DrawScope.drawMilDotReticle(centerX: Float, centerY: Float, pixelsPerMOA: Float) {
    val radius = minOf(centerX, centerY)
    val reticleColor = Color(0xFF1A1C1E)

    drawLine(reticleColor, Offset(centerX - radius, centerY), Offset(centerX + radius, centerY), 2f)
    drawLine(reticleColor, Offset(centerX, centerY - radius), Offset(centerX, centerY + radius), 2f)

    val pixelsPerMil = UnitConverter.MOA_PER_MIL.toFloat() * pixelsPerMOA
    val dotRadius = (radius * 0.018f).coerceIn(2f, 4f)
    for (i in -10..10) {
        if (i == 0) continue
        val offset = i * pixelsPerMil
        if (abs(offset) < radius - 10f) {
            drawCircle(reticleColor, radius = dotRadius, center = Offset(centerX + offset, centerY))
            drawCircle(reticleColor, radius = dotRadius, center = Offset(centerX, centerY + offset))
        }
    }
}

private fun DrawScope.drawMOAHashReticle(centerX: Float, centerY: Float, pixelsPerMOA: Float) {
    val radius = minOf(centerX, centerY)
    val reticleColor = Color(0xFF1A1C1E)

    drawLine(reticleColor, Offset(centerX - radius, centerY), Offset(centerX + radius, centerY), 1.8f)
    drawLine(reticleColor, Offset(centerX, centerY - radius), Offset(centerX, centerY + radius), 1.8f)

    // MOA hashes every 2 MOA, major every 4 MOA
    for (moa in -36..36 step 2) {
        if (moa == 0) continue
        val offset = moa * pixelsPerMOA
        if (abs(offset) >= radius - 10f) continue
        val isMajor = moa % 4 == 0
        val tick = if (isMajor) radius * 0.045f else radius * 0.025f
        drawLine(reticleColor, Offset(centerX + offset, centerY - tick), Offset(centerX + offset, centerY + tick), 1.8f)
        drawLine(reticleColor, Offset(centerX - tick, centerY + offset), Offset(centerX + tick, centerY + offset), 1.8f)
    }
}

private fun DrawScope.drawMOAChristmasTreeReticle(centerX: Float, centerY: Float, pixelsPerMOA: Float) {
    drawMOAHashReticle(centerX, centerY, pixelsPerMOA)
    val radius = minOf(centerX, centerY)
    val dotColor = Color(0xFF1A1C1E)
    val dotRadius = (radius * 0.012f).coerceIn(1.5f, 3f)

    // Windage Christmas-tree holdover dots below horizontal crosshair (4 to 32 MOA drop)
    for (dropMoa in 4..32 step 4) {
        val y = centerY + dropMoa * pixelsPerMOA
        val maxWindMoa = (dropMoa / 2).coerceAtMost(16)
        for (windMoa in 2..maxWindMoa step 2) {
            val dx = windMoa * pixelsPerMOA
            if (hypot(dx.toDouble(), (y - centerY).toDouble()) < radius - 12f) {
                drawCircle(dotColor, radius = dotRadius, center = Offset(centerX - dx, y))
                drawCircle(dotColor, radius = dotRadius, center = Offset(centerX + dx, y))
            }
        }
    }
}

private fun DrawScope.drawChevronReticle(centerX: Float, centerY: Float, pixelsPerMOA: Float) {
    val reticleColor = Color(0xFF1A1C1E)
    val tipY = centerY
    val innerTipY = tipY + 2.1f * pixelsPerMOA
    val baseLegsY = tipY + 5.3f * pixelsPerMOA
    val chevronWidthMOA = 5.5f

    // Red Illuminated Chevron (100m tip, 200m inner tip, 300m base)
    val chevronPath = Path().apply {
        moveTo(centerX, tipY)
        lineTo(centerX - (chevronWidthMOA / 2f) * pixelsPerMOA, baseLegsY)
        lineTo(centerX - (chevronWidthMOA / 4f) * pixelsPerMOA, baseLegsY)
        lineTo(centerX, innerTipY)
        lineTo(centerX + (chevronWidthMOA / 4f) * pixelsPerMOA, baseLegsY)
        lineTo(centerX + (chevronWidthMOA / 2f) * pixelsPerMOA, baseLegsY)
        close()
    }
    drawPath(path = chevronPath, color = Color(0xFFD32F2F))

    // Vertical BDC stadia stem
    drawLine(
        color = reticleColor,
        start = Offset(centerX, baseLegsY + 1f * pixelsPerMOA),
        end = Offset(centerX, tipY + 36f * pixelsPerMOA),
        strokeWidth = 2f
    )

    // BDC Stadia Lines (400m - 800m)
    val bdcData = listOf(
        Triple(9.9f, 4.2f, "4"),
        Triple(13.6f, 3.3f, ""),
        Triple(19.6f, 2.8f, "6"),
        Triple(27.5f, 2.4f, ""),
        Triple(35.5f, 2.1f, "8")
    )

    val paint = Paint().apply {
        isAntiAlias = true
        textSize = (3.4f * pixelsPerMOA).coerceIn(10f, 28f)
        typeface = Typeface.DEFAULT_BOLD
    }

    bdcData.forEach { (yOffset, widthMOA, label) ->
        val y = tipY + yOffset * pixelsPerMOA
        val linePx = widthMOA * pixelsPerMOA

        drawLine(
            color = reticleColor,
            start = Offset(centerX - linePx / 2f, y),
            end = Offset(centerX + linePx / 2f, y),
            strokeWidth = 2f
        )

        if (label.isNotEmpty()) {
            paint.color = if (label == "4") android.graphics.Color.rgb(211, 47, 47) else android.graphics.Color.rgb(26, 28, 30)
            drawContext.canvas.nativeCanvas.drawText(
                label,
                centerX + (linePx / 2f) + 2f * pixelsPerMOA,
                y + paint.textSize * 0.35f,
                paint
            )
        }
    }

    // Side Acquisition Bars (kept inside 40 MOA FOV)
    val barInnerX = 16f * pixelsPerMOA
    val barOuterX = 34f * pixelsPerMOA
    val tickSize = 4f * pixelsPerMOA

    drawLine(reticleColor, Offset(centerX - barOuterX, tipY), Offset(centerX - barInnerX, tipY), 3.5f)
    drawLine(reticleColor, Offset(centerX - barOuterX, tipY - tickSize), Offset(centerX - barOuterX, tipY + tickSize), 3.5f)

    drawLine(reticleColor, Offset(centerX + barInnerX, tipY), Offset(centerX + barOuterX, tipY), 3.5f)
    drawLine(reticleColor, Offset(centerX + barOuterX, tipY - tickSize), Offset(centerX + barOuterX, tipY + tickSize), 3.5f)
}

private fun DrawScope.drawTMRReticle(centerX: Float, centerY: Float, pixelsPerMOA: Float) {
    val radius = minOf(centerX, centerY)
    val reticleColor = Color(0xFF1A1C1E)
    val pixelsPerMil = UnitConverter.MOA_PER_MIL.toFloat() * pixelsPerMOA

    // Center Aperture (0.2 MIL gap)
    val gapPx = 0.2f * pixelsPerMil

    drawLine(reticleColor, Offset(centerX - radius, centerY), Offset(centerX - gapPx / 2f, centerY), 2f)
    drawLine(reticleColor, Offset(centerX + gapPx / 2f, centerY), Offset(centerX + radius, centerY), 2f)
    drawLine(reticleColor, Offset(centerX, centerY - radius), Offset(centerX, centerY - gapPx / 2f), 2f)
    drawLine(reticleColor, Offset(centerX, centerY + gapPx / 2f), Offset(centerX, centerY + radius), 2f)

    // 1.0 MIL and 0.5 MIL hash marks
    for (i in -10..10) {
        if (i != 0) {
            val offset1 = i * pixelsPerMil
            if (abs(offset1) < radius - 10f) {
                val hSize = radius * 0.045f
                drawLine(reticleColor, Offset(centerX + offset1, centerY - hSize), Offset(centerX + offset1, centerY + hSize), 2f)
                drawLine(reticleColor, Offset(centerX - hSize, centerY + offset1), Offset(centerX + hSize, centerY + offset1), 2f)
            }
        }
        val offset05 = (i + 0.5f) * pixelsPerMil
        if (abs(offset05) < radius - 10f) {
            val hSize = radius * 0.024f
            drawLine(reticleColor, Offset(centerX + offset05, centerY - hSize), Offset(centerX + offset05, centerY + hSize), 1.6f)
            drawLine(reticleColor, Offset(centerX - hSize, centerY + offset05), Offset(centerX + hSize, centerY + offset05), 1.6f)
        }
    }

    // Thick outer posts starting at 5 MILs
    val thickBarStart = 5f * pixelsPerMil
    val thickBarWidth = (radius * 0.045f).coerceIn(4f, 10f)
    if (thickBarStart < radius) {
        drawLine(reticleColor, Offset(centerX, centerY - radius), Offset(centerX, centerY - thickBarStart), thickBarWidth)
        drawLine(reticleColor, Offset(centerX, centerY + thickBarStart), Offset(centerX, centerY + radius), thickBarWidth)
        drawLine(reticleColor, Offset(centerX - radius, centerY), Offset(centerX - thickBarStart, centerY), thickBarWidth)
        drawLine(reticleColor, Offset(centerX + thickBarStart, centerY), Offset(centerX + radius, centerY), thickBarWidth)
    }
}
