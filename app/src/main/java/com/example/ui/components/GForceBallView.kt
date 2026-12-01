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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SurfaceDark
import kotlin.math.min

@Composable
fun GForceBallView(
    accX: Float,
    accY: Float,
    accZ: Float,
    gForce: Float,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.2f)
            .clip(shape)
            .background(SurfaceDark)
            .border(1.dp, BorderSubtle, shape)
            .padding(4.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = min(size.width, size.height) / 2f - 16.dp.toPx()
            if (maxR <= 0) return@Canvas

            // 1G and 2G concentric circles (1G = 50% radius, 2G = 100% radius)
            val r1G = maxR * 0.5f
            val r2G = maxR

            // Outer 2G ring
            drawCircle(
                color = BorderSubtle,
                radius = r2G,
                center = center,
                style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f))
            )
            // Inner 1G ring
            drawCircle(
                color = CyberCyan.copy(alpha = 0.5f),
                radius = r1G,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Crosshairs
            drawLine(
                color = BorderSubtle,
                start = Offset(center.x - maxR, center.y),
                end = Offset(center.x + maxR, center.y),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = BorderSubtle,
                start = Offset(center.x, center.y - maxR),
                end = Offset(center.x, center.y + maxR),
                strokeWidth = 1.dp.toPx()
            )

            // Labels for rings
            drawContext.canvas.nativeCanvas.drawText(
                "1.0 G",
                center.x + 6f,
                center.y - r1G + 14f,
                android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(150, 0, 240, 255)
                    textSize = 20f
                    isAntiAlias = true
                    typeface = android.graphics.Typeface.MONOSPACE
                }
            )
            drawContext.canvas.nativeCanvas.drawText(
                "2.0 G",
                center.x + 6f,
                center.y - r2G + 14f,
                android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(120, 255, 183, 3)
                    textSize = 20f
                    isAntiAlias = true
                    typeface = android.graphics.Typeface.MONOSPACE
                }
            )

            // Calculate Ball Position from AccX and AccY
            // Scale: 9.8 m/s^2 maps to 1G radius (r1G)
            val scalePxPerMps2 = r1G / 9.80665f
            val ballOffsetX = (-accX * scalePxPerMps2).coerceIn(-maxR, maxR)
            val ballOffsetY = (accY * scalePxPerMps2).coerceIn(-maxR, maxR)
            val ballCenter = Offset(center.x + ballOffsetX, center.y + ballOffsetY)

            // Vector line from center to ball
            val ballColor = when {
                gForce < 1.25f -> NeonEmerald
                gForce < 1.8f -> ElectricAmber
                else -> LaserCrimson
            }

            drawLine(
                color = ballColor.copy(alpha = 0.6f),
                start = center,
                end = ballCenter,
                strokeWidth = 2.dp.toPx()
            )

            // Glowing ball
            drawCircle(
                color = ballColor.copy(alpha = 0.25f),
                radius = 14.dp.toPx(),
                center = ballCenter
            )
            drawCircle(
                color = ballColor,
                radius = 7.dp.toPx(),
                center = ballCenter
            )
            drawCircle(
                color = Color.White,
                radius = 3.dp.toPx(),
                center = ballCenter
            )

            // Magnitude Readout in corner
            drawContext.canvas.nativeCanvas.drawText(
                String.format(java.util.Locale.US, "%.2f G", gForce),
                16f,
                30f,
                android.graphics.Paint().apply {
                    color = android.graphics.Color.WHITE
                    textSize = 28f
                    isFakeBoldText = true
                    isAntiAlias = true
                    typeface = android.graphics.Typeface.MONOSPACE
                }
            )
        }
    }
}
