package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.example.data.spectrum.HeatmapLayer
import com.example.data.spectrum.SpatialHeatmapState
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VoidBlack
import java.util.Locale
import kotlin.math.max

@Composable
fun SpatialHeatmapView(
    heatmapState: SpatialHeatmapState,
    activeLayer: HeatmapLayer,
    isBangla: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(VoidBlack)
                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                .padding(6.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val centerX = w / 2f
                val centerY = h / 2f

                // Compute bounding span centered around user's current PDR coordinates or cells
                val allX = heatmapState.cells.map { it.centerXMeters } + heatmapState.currentXMeters
                val allY = heatmapState.cells.map { it.centerYMeters } + heatmapState.currentYMeters
                val spanHalfMeters = max(
                    4.5f,
                    max(
                        (allX.maxOrNull() ?: 0f) - heatmapState.currentXMeters,
                        max(
                            heatmapState.currentXMeters - (allX.minOrNull() ?: 0f),
                            max(
                                (allY.maxOrNull() ?: 0f) - heatmapState.currentYMeters,
                                heatmapState.currentYMeters - (allY.minOrNull() ?: 0f)
                            )
                        )
                    ) + 1.5f
                )

                val pxPerMeter = (minOf(w, h) / 2f) / spanHalfMeters
                val cellMeters = 0.75f
                val cellPx = cellMeters * pxPerMeter

                // 1. Meter Gridlines
                val stepM = if (spanHalfMeters > 10f) 2f else 1f
                var m = -spanHalfMeters.toInt().toFloat()
                while (m <= spanHalfMeters) {
                    val dx = centerX + m * pxPerMeter
                    val dy = centerY - m * pxPerMeter
                    drawLine(
                        color = Color(0xFF0E2235),
                        start = Offset(dx, 0f),
                        end = Offset(dx, h),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = Color(0xFF0E2235),
                        start = Offset(0f, dy),
                        end = Offset(w, dy),
                        strokeWidth = 1.dp.toPx()
                    )
                    m += stepM
                }

                // Origin Crosshair (0,0 start)
                val ox = centerX + (0f - heatmapState.currentXMeters) * pxPerMeter
                val oy = centerY - (0f - heatmapState.currentYMeters) * pxPerMeter
                drawLine(Color(0xFF204868), Offset(ox - 10f, oy), Offset(ox + 10f, oy), 1.5f)
                drawLine(Color(0xFF204868), Offset(ox, oy - 10f), Offset(ox, oy + 10f), 1.5f)

                // 2. Render recorded 0.75m spatial cells
                for (cell in heatmapState.cells) {
                    val norm = when (activeLayer) {
                        HeatmapLayer.MAGNETIC_DELTA -> (cell.magDeltaUt / 40f).coerceIn(0f, 1f)
                        HeatmapLayer.RF_RSSI -> ((cell.rfDbm + 95f) / 55f).coerceIn(0f, 1f)
                        HeatmapLayer.ACOUSTIC_DB -> ((cell.soundDb - 30f) / 60f).coerceIn(0f, 1f)
                    }
                    val fillColor = heatmapGradientColor(norm)
                    val cx = centerX + (cell.centerXMeters - heatmapState.currentXMeters) * pxPerMeter
                    val cy = centerY - (cell.centerYMeters - heatmapState.currentYMeters) * pxPerMeter

                    drawRect(
                        color = fillColor.copy(alpha = 0.72f),
                        topLeft = Offset(cx - cellPx / 2f, cy - cellPx / 2f),
                        size = Size(cellPx.coerceAtLeast(8f), cellPx.coerceAtLeast(8f))
                    )
                    drawRect(
                        color = fillColor.copy(alpha = 0.95f),
                        topLeft = Offset(cx - cellPx / 2f, cy - cellPx / 2f),
                        size = Size(cellPx.coerceAtLeast(8f), cellPx.coerceAtLeast(8f)),
                        style = Stroke(width = 1f)
                    )
                }

                // 3. Current Phone Position Cursor at Center
                drawCircle(color = CyberCyan.copy(alpha = 0.25f), radius = 14.dp.toPx(), center = Offset(centerX, centerY))
                drawCircle(color = Color.White, radius = 5.dp.toPx(), center = Offset(centerX, centerY))
                drawCircle(color = CyberCyan, radius = 3.dp.toPx(), center = Offset(centerX, centerY))

                val statusLine = String.format(
                    Locale.US,
                    "X:%.1fm Y:%.1fm • %d %s",
                    heatmapState.currentXMeters,
                    heatmapState.currentYMeters,
                    heatmapState.cells.size,
                    if (isBangla) "সেল" else "cells"
                )
                drawContext.canvas.nativeCanvas.drawText(
                    statusLine,
                    14f,
                    28f,
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(210, 0, 240, 255)
                        textSize = 24f
                        isAntiAlias = true
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Color Scale Legend
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(SurfaceDark)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val (lowTxt, highTxt) = when (activeLayer) {
                HeatmapLayer.MAGNETIC_DELTA -> "0 μT" to "40+ μT"
                HeatmapLayer.RF_RSSI -> "-95 dBm" to "-40 dBm"
                HeatmapLayer.ACOUSTIC_DB -> "30 dB" to "90+ dB"
            }
            Text(lowTxt, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF0A2A4A), NeonEmerald, ElectricAmber, LaserCrimson)
                        )
                    )
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(highTxt, style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
        }
    }
}

private fun heatmapGradientColor(t: Float): Color {
    val v = t.coerceIn(0f, 1f)
    return when {
        v < 0.33f -> Color(0xFF0E6BA8)
        v < 0.66f -> NeonEmerald
        v < 0.85f -> ElectricAmber
        else -> LaserCrimson
    }
}
