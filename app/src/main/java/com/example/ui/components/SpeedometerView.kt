package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.VoidBlack
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun SpeedometerView(
    speedMps: Float,
    maxScaleKmh: Float = 120f,
    sourceLabel: String = "PDR",
    isBangla: Boolean = true,
    modifier: Modifier = Modifier
) {
    val speedKmh = speedMps * 3.6f
    val dynamicMax = when {
        speedKmh <= 18f -> 24f // Walk/Run scale
        speedKmh <= 60f -> 80f // City scale
        else -> maxScaleKmh
    }
    val progressTarget = (speedKmh / dynamicMax).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(durationMillis = 220),
        label = "SpeedGaugeAnim"
    )

    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.45f)
            .clip(shape)
            .background(
                Brush.radialGradient(
                    colors = listOf(SurfaceDark, VoidBlack)
                )
            )
            .border(1.dp, BorderSubtle, shape)
            .padding(8.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(w / 2f, h * 0.62f)
            val radius = min(w * 0.42f, h * 0.56f)
            val startAngle = 145f
            val sweepTotal = 250f

            // Background arc track
            drawArc(
                color = Color(0xFF152238),
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
            )

            // Active speed arc
            val arcColor = when {
                speedKmh < 2f -> CyberCyan
                speedKmh < 12f -> NeonEmerald
                speedKmh < 60f -> ElectricAmber
                else -> LaserCrimson
            }
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(CyberCyan, NeonEmerald, ElectricAmber, arcColor),
                    center = center
                ),
                startAngle = startAngle,
                sweepAngle = sweepTotal * animatedProgress,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
            )

            // Tick marks around arc
            val tickCount = 8
            for (i in 0..tickCount) {
                val frac = i.toFloat() / tickCount
                val angleDeg = startAngle + (sweepTotal * frac)
                val rad = Math.toRadians(angleDeg.toDouble())
                val innerR = radius - 20.dp.toPx()
                val outerR = radius - 10.dp.toPx()
                drawLine(
                    color = CyberCyan.copy(alpha = 0.5f),
                    start = Offset(center.x + (innerR * cos(rad)).toFloat(), center.y + (innerR * sin(rad)).toFloat()),
                    end = Offset(center.x + (outerR * cos(rad)).toFloat(), center.y + (outerR * sin(rad)).toFloat()),
                    strokeWidth = 2.dp.toPx()
                )
            }

            // Needle tip
            val needleAngle = startAngle + (sweepTotal * animatedProgress)
            val needleRad = Math.toRadians(needleAngle.toDouble())
            val needleEnd = Offset(
                center.x + ((radius - 6.dp.toPx()) * cos(needleRad)).toFloat(),
                center.y + ((radius - 6.dp.toPx()) * sin(needleRad)).toFloat()
            )
            drawLine(
                color = Color.White,
                start = center,
                end = needleEnd,
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(color = arcColor, radius = 6.dp.toPx(), center = center)

            // Digital readout in center
            val speedStr = String.format(Locale.US, "%.1f", speedKmh)
            drawContext.canvas.nativeCanvas.drawText(
                speedStr,
                center.x,
                center.y - 26f,
                android.graphics.Paint().apply {
                    color = android.graphics.Color.WHITE
                    textSize = 68f
                    textAlign = android.graphics.Paint.Align.CENTER
                    isFakeBoldText = true
                    isAntiAlias = true
                }
            )
            drawContext.canvas.nativeCanvas.drawText(
                "km/h  •  ${String.format(Locale.US, "%.2f m/s", speedMps)}",
                center.x,
                center.y + 42f,
                android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(220, 0, 240, 255)
                    textSize = 26f
                    textAlign = android.graphics.Paint.Align.CENTER
                    isAntiAlias = true
                }
            )

            val motionState = if (isBangla) {
                when {
                    speedKmh < 0.8f -> "স্থির অবস্থা (Stationary)"
                    speedKmh < 6.5f -> "হাঁটা (Walking) [$sourceLabel]"
                    speedKmh < 18f -> "দৌড়ানো / সাইকেল [$sourceLabel]"
                    else -> "যানবাহন / দ্রুত গতি [$sourceLabel]"
                }
            } else {
                when {
                    speedKmh < 0.8f -> "STATIONARY"
                    speedKmh < 6.5f -> "WALKING [$sourceLabel]"
                    speedKmh < 18f -> "RUNNING / BIKE [$sourceLabel]"
                    else -> "VEHICLE MOTION [$sourceLabel]"
                }
            }
            drawContext.canvas.nativeCanvas.drawText(
                motionState,
                center.x,
                h - 14f,
                android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(230, 0, 255, 136)
                    textSize = 23f
                    textAlign = android.graphics.Paint.Align.CENTER
                    isFakeBoldText = true
                    isAntiAlias = true
                }
            )
        }
    }
}
