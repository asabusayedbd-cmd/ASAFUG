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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.VoidBlack

@Composable
fun OscilloscopeGraph(
    telemetryData: List<FloatArray>,
    showAcc: Boolean = true,
    showGyro: Boolean = true,
    showMag: Boolean = true,
    showPressure: Boolean = false,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.6f)
            .clip(shape)
            .background(VoidBlack)
            .border(1.dp, BorderSubtle, shape)
            .padding(4.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 1. Phosphor CRT Grid (8 horizontal x 10 vertical divisions)
            val hDivs = 8
            val vDivs = 10
            for (i in 0..hDivs) {
                val y = (h / hDivs) * i
                val isCenter = (i == hDivs / 2)
                drawLine(
                    color = if (isCenter) Color(0xFF003844) else Color(0xFF00222B),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = (if (isCenter) 1.5f else 0.8f).dp.toPx(),
                    pathEffect = if (!isCenter) PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f) else null
                )
            }
            for (j in 0..vDivs) {
                val x = (w / vDivs) * j
                val isCenter = (j == vDivs / 2)
                drawLine(
                    color = if (isCenter) Color(0xFF003844) else Color(0xFF00222B),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = (if (isCenter) 1.5f else 0.8f).dp.toPx(),
                    pathEffect = if (!isCenter) PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f) else null
                )
            }

            if (telemetryData.size < 2) {
                drawContext.canvas.nativeCanvas.drawText(
                    "WAITING FOR STREAM SYNC...",
                    w / 2f - 90f,
                    h / 2f,
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(120, 0, 240, 255)
                        textSize = 22f
                        typeface = android.graphics.Typeface.MONOSPACE
                    }
                )
                return@Canvas
            }

            val count = telemetryData.size
            val stepX = w / (count - 1).coerceAtLeast(1)

            // Channels configurations: (Index, Color, Baseline, Scale)
            val channels = listOf(
                Triple(0, CyberCyan, showAcc),          // Acc Magnitude
                Triple(1, ElectricAmber, showGyro),      // Gyro Angular Velocity
                Triple(2, NeonEmerald, showMag),         // Mag Field uT
                Triple(3, PlasmaMagenta, showPressure)   // Pressure offset
            )

            for ((chIdx, color, isVisible) in channels) {
                if (!isVisible) continue

                val path = Path()
                for (i in 0 until count) {
                    val rawVal = telemetryData[i].getOrElse(chIdx) { 0f }
                    // Map raw value to Y coordinate based on channel type
                    val normY = when (chIdx) {
                        0 -> { // Acc (0..20 m/s^2) -> map 9.8 to center
                            val deviation = rawVal - 9.81f
                            (h / 2f) - (deviation * 12f)
                        }
                        1 -> { // Gyro (0..10 rad/s)
                            (h * 0.75f) - (rawVal * 30f)
                        }
                        2 -> { // Mag (20..70 uT)
                            val dev = rawVal - 45f
                            (h * 0.35f) - (dev * 4f)
                        }
                        else -> { // Pressure delta
                            (h / 2f) - (rawVal * 15f)
                        }
                    }.coerceIn(8f, h - 8f)

                    val x = i * stepX
                    if (i == 0) path.moveTo(x, normY) else path.lineTo(x, normY)
                }

                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }

            // Legend indicators at top left
            val legendText = "CH1:ACC(CYAN)  CH2:GYRO(AMB)  CH3:MAG(GRN)"
            drawContext.canvas.nativeCanvas.drawText(
                legendText,
                12f,
                24f,
                android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(160, 240, 245, 255)
                    textSize = 18f
                    isAntiAlias = true
                    typeface = android.graphics.Typeface.MONOSPACE
                }
            )
        }
    }
}
