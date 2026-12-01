package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.VoidBlack
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ArtificialHorizonView(
    pitchDeg: Float,
    rollDeg: Float,
    azimuthDeg: Float,
    slipX: Float = 0f,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.3f)
            .clip(shape)
            .background(SurfaceDark)
            .border(1.dp, BorderSubtle, shape)
            .padding(4.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val w = size.width
            val h = size.height

            // Sky (#092442) & Ground (#1E150B) colors
            val skyColor = Color(0xFF092544)
            val groundColor = Color(0xFF281C10)
            val horizonLineColor = CyberCyan

            // Pitch sensitivity: 3 pixels per degree of pitch
            val pitchOffsetPx = pitchDeg * 3.5f

            // Draw rotating sky and ground horizon
            rotate(degrees = -rollDeg, pivot = center) {
                translate(left = 0f, top = pitchOffsetPx) {
                    // Sky rect (upper)
                    drawRect(
                        color = skyColor,
                        topLeft = Offset(-w, -h * 2),
                        size = Size(w * 3, h * 2 + center.y)
                    )
                    // Ground rect (lower)
                    drawRect(
                        color = groundColor,
                        topLeft = Offset(-w, center.y),
                        size = Size(w * 3, h * 2)
                    )
                    // Horizon zero line
                    drawLine(
                        color = horizonLineColor,
                        start = Offset(-w, center.y),
                        end = Offset(w * 2, center.y),
                        strokeWidth = 3.dp.toPx()
                    )

                    // Pitch ladder lines (+30, +20, +10, -10, -20, -30)
                    val pitchSteps = listOf(-30, -20, -10, 10, 20, 30)
                    for (deg in pitchSteps) {
                        val y = center.y - (deg * 3.5f)
                        val barWidth = if (deg % 20 == 0) 100f else 60f
                        drawLine(
                            color = CyberCyan.copy(alpha = 0.8f),
                            start = Offset(center.x - barWidth / 2f, y),
                            end = Offset(center.x + barWidth / 2f, y),
                            strokeWidth = 2.dp.toPx()
                        )
                        // Pitch number label
                        drawContext.canvas.nativeCanvas.drawText(
                            "${kotlin.math.abs(deg)}°",
                            center.x + barWidth / 2f + 8f,
                            y + 6f,
                            android.graphics.Paint().apply {
                                color = android.graphics.Color.argb(180, 0, 240, 255)
                                textSize = 20f
                                isAntiAlias = true
                                typeface = android.graphics.Typeface.MONOSPACE
                            }
                        )
                    }
                }
            }

            // Fixed Airplane / Instrument Reticle in Center
            val reticleColor = ElectricAmber
            val reticleArm = 40.dp.toPx()
            // Left wing
            drawLine(
                color = reticleColor,
                start = Offset(center.x - reticleArm - 10f, center.y),
                end = Offset(center.x - 12f, center.y),
                strokeWidth = 4.dp.toPx()
            )
            drawLine(
                color = reticleColor,
                start = Offset(center.x - 12f, center.y),
                end = Offset(center.x - 12f, center.y + 10f),
                strokeWidth = 4.dp.toPx()
            )
            // Center pip
            drawCircle(
                color = reticleColor,
                radius = 4.dp.toPx(),
                center = center
            )
            // Right wing
            drawLine(
                color = reticleColor,
                start = Offset(center.x + 12f, center.y),
                end = Offset(center.x + reticleArm + 10f, center.y),
                strokeWidth = 4.dp.toPx()
            )
            drawLine(
                color = reticleColor,
                start = Offset(center.x + 12f, center.y),
                end = Offset(center.x + 12f, center.y + 10f),
                strokeWidth = 4.dp.toPx()
            )

            // Roll scale arc on top
            val arcRadius = w * 0.35f
            val arcCenter = Offset(center.x, center.y)
            drawArc(
                color = Color.White.copy(alpha = 0.5f),
                startAngle = 210f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = Offset(arcCenter.x - arcRadius, arcCenter.y - arcRadius),
                size = Size(arcRadius * 2, arcRadius * 2),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Roll pointer triangle
            val rollRad = Math.toRadians((-rollDeg - 90).toDouble())
            val pointerTipX = arcCenter.x + ((arcRadius - 10f) * cos(rollRad)).toFloat()
            val pointerTipY = arcCenter.y + ((arcRadius - 10f) * sin(rollRad)).toFloat()
            drawCircle(
                color = ElectricAmber,
                radius = 4.dp.toPx(),
                center = Offset(pointerTipX, pointerTipY)
            )

            // Slip-Skid Indicator at bottom
            val slipWidth = 100.dp.toPx()
            val slipY = h - 14.dp.toPx()
            drawLine(
                color = BorderSubtle,
                start = Offset(center.x - slipWidth / 2f, slipY),
                end = Offset(center.x + slipWidth / 2f, slipY),
                strokeWidth = 2.dp.toPx()
            )
            // Centered bracket markers
            drawLine(color = CyberCyan, start = Offset(center.x - 8f, slipY - 6f), end = Offset(center.x - 8f, slipY + 6f), strokeWidth = 2.dp.toPx())
            drawLine(color = CyberCyan, start = Offset(center.x + 8f, slipY - 6f), end = Offset(center.x + 8f, slipY + 6f), strokeWidth = 2.dp.toPx())
            // Moving ball
            val ballX = (center.x + (slipX * 12f)).coerceIn(center.x - slipWidth / 2f, center.x + slipWidth / 2f)
            drawCircle(color = ElectricAmber, radius = 5.dp.toPx(), center = Offset(ballX, slipY))

            // Azimuth / Compass Tape at top
            drawContext.canvas.nativeCanvas.drawText(
                "HDG ${String.format(java.util.Locale.US, "%03.0f°", azimuthDeg)}",
                center.x - 36f,
                24f,
                android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(230, 0, 240, 255)
                    textSize = 22f
                    isFakeBoldText = true
                    isAntiAlias = true
                    typeface = android.graphics.Typeface.MONOSPACE
                }
            )
        }
    }
}
