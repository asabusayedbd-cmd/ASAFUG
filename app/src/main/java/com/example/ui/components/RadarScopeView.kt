package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.data.model.BleDevicePhysics
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.RadarGrid
import com.example.ui.theme.RadarSweep
import com.example.ui.theme.RadarSweepLine
import com.example.ui.theme.VoidBlack
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun RadarScopeView(
    devices: List<BleDevicePhysics>,
    maxRangeMeters: Float,
    phoneHeadingDeg: Float,
    selectedDevice: BleDevicePhysics?,
    onDeviceSelected: (BleDevicePhysics) -> Unit,
    isBangla: Boolean = true,
    modifier: Modifier = Modifier
) {
    val rangedDevices = devices.filter { it.hasSignalMetrics }

    val infiniteTransition = rememberInfiniteTransition(label = "RadarSweepTransition")
    val sweepAngleDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "SweepAngle"
    )

    val blipPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "BlipPulse"
    )

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(8.dp)
            .pointerInput(rangedDevices, maxRangeMeters, phoneHeadingDeg) {
                detectTapGestures { tapOffset ->
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = min(size.width, size.height) / 2f - 16f
                    var closestDevice: BleDevicePhysics? = null
                    var minDistancePx = 70f

                    // 1. Prefer tapping calibrated directional blips
                    for (dev in rangedDevices) {
                        val bearing = dev.rawBearingDegrees
                        val relDistRatio = (dev.estimatedDistanceMeters / maxRangeMeters).coerceIn(0.05f, 1.0f)
                        val r = relDistRatio * radius
                        if (dev.isBearingCalibrated && bearing != null) {
                            val effectiveAngleDeg = (bearing - phoneHeadingDeg + 360f) % 360f
                            val rad = Math.toRadians((effectiveAngleDeg - 90).toDouble())
                            val bx = center.x + (r * cos(rad)).toFloat()
                            val by = center.y + (r * sin(rad)).toFloat()
                            val distToTap = sqrt((tapOffset.x - bx) * (tapOffset.x - bx) + (tapOffset.y - by) * (tapOffset.y - by))
                            if (distToTap < minDistancePx) {
                                minDistancePx = distToTap
                                closestDevice = dev
                            }
                        } else {
                            // Allow tapping omnidirectional range ring
                            val tapR = sqrt((tapOffset.x - center.x) * (tapOffset.x - center.x) + (tapOffset.y - center.y) * (tapOffset.y - center.y))
                            val ringDelta = abs(tapR - r)
                            if (ringDelta < minDistancePx) {
                                minDistancePx = ringDelta
                                closestDevice = dev
                            }
                        }
                    }
                    closestDevice?.let { onDeviceSelected(it) }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = (min(size.width, size.height) / 2f) - 16.dp.toPx()
            if (maxRadius <= 0) return@Canvas

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF071220), VoidBlack),
                    center = center,
                    radius = maxRadius
                ),
                radius = maxRadius,
                center = center
            )

            val ringCount = 4
            val ringStepMeters = maxRangeMeters / ringCount
            for (i in 1..ringCount) {
                val r = (maxRadius / ringCount) * i
                val isOuter = (i == ringCount)
                drawCircle(
                    color = if (isOuter) CyberCyan.copy(alpha = 0.8f) else RadarGrid.copy(alpha = 0.7f),
                    radius = r,
                    center = center,
                    style = Stroke(
                        width = if (isOuter) 2.dp.toPx() else 1.dp.toPx(),
                        pathEffect = if (!isOuter) PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) else null
                    )
                )

                val unitLabel = if (isBangla) "মি" else "m"
                val distanceLabel = String.format(Locale.US, "%.1f%s", ringStepMeters * i, unitLabel)
                drawContext.canvas.nativeCanvas.drawText(
                    distanceLabel,
                    center.x + 8f,
                    center.y - r + 18f,
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(170, 0, 240, 255)
                        textSize = 22f
                        isAntiAlias = true
                    }
                )
            }

            for (deg in 0 until 360 step 45) {
                val rad = Math.toRadians(deg.toDouble())
                val endX = center.x + (maxRadius * cos(rad)).toFloat()
                val endY = center.y + (maxRadius * sin(rad)).toFloat()
                drawLine(
                    color = RadarGrid.copy(alpha = 0.4f),
                    start = center,
                    end = Offset(endX, endY),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val sweepRad = Math.toRadians((sweepAngleDeg - 90).toDouble())
            val sweepLineEnd = Offset(
                center.x + (maxRadius * cos(sweepRad)).toFloat(),
                center.y + (maxRadius * sin(sweepRad)).toFloat()
            )

            val sweepPath = Path().apply {
                moveTo(center.x, center.y)
                val trailRad = Math.toRadians((sweepAngleDeg - 45 - 90).toDouble())
                lineTo(
                    center.x + (maxRadius * cos(trailRad)).toFloat(),
                    center.y + (maxRadius * sin(trailRad)).toFloat()
                )
                arcTo(
                    rect = androidx.compose.ui.geometry.Rect(
                        center.x - maxRadius,
                        center.y - maxRadius,
                        center.x + maxRadius,
                        center.y + maxRadius
                    ),
                    startAngleDegrees = sweepAngleDeg - 45 - 90,
                    sweepAngleDegrees = 45f,
                    forceMoveTo = false
                )
                close()
            }

            drawPath(
                path = sweepPath,
                brush = Brush.radialGradient(
                    colors = listOf(RadarSweep.copy(alpha = 0.35f), Color.Transparent),
                    center = center,
                    radius = maxRadius
                )
            )

            drawLine(
                color = RadarSweepLine,
                start = center,
                end = sweepLineEnd,
                strokeWidth = 2.dp.toPx()
            )

            val cardinalDirections = if (isBangla) {
                listOf("উ" to 0f, "পূ" to 90f, "দ" to 180f, "প" to 270f)
            } else {
                listOf("N" to 0f, "E" to 90f, "S" to 180f, "W" to 270f)
            }
            for ((idx, pair) in cardinalDirections.withIndex()) {
                val (label, baseAngle) = pair
                val effectiveAngle = (baseAngle - phoneHeadingDeg + 360f) % 360f
                val rad = Math.toRadians((effectiveAngle - 90).toDouble())
                val labelX = center.x + ((maxRadius - 20f) * cos(rad)).toFloat()
                val labelY = center.y + ((maxRadius - 20f) * sin(rad)).toFloat() + 7f

                val isNorth = (idx == 0)
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    labelX - 9f,
                    labelY,
                    android.graphics.Paint().apply {
                        color = if (isNorth) android.graphics.Color.argb(255, 255, 183, 3) else android.graphics.Color.argb(190, 0, 240, 255)
                        textSize = 26f
                        isFakeBoldText = true
                        isAntiAlias = true
                    }
                )
            }

            drawCircle(color = CyberCyan, radius = 5.dp.toPx(), center = center)
            drawCircle(
                color = CyberCyan.copy(alpha = 0.4f),
                radius = 12.dp.toPx(),
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            var omniLabelIndex = 0
            for (dev in rangedDevices) {
                val relDistRatio = (dev.estimatedDistanceMeters / maxRangeMeters).coerceIn(0.04f, 1.0f)
                val r = relDistRatio * maxRadius
                val isSelected = (selectedDevice?.address == dev.address)
                val baseBlipColor = Color(dev.category.badgeColorHex)
                val shortName = if (dev.name.length > 11) dev.name.take(10) + "…" else dev.name
                val unit = if (isBangla) "মি" else "m"

                val bearing = dev.rawBearingDegrees
                if (dev.isBearingCalibrated && bearing != null) {
                    // Calibrated Compass-RSSI Gradient Directional Blip
                    val effectiveAngleDeg = (bearing - phoneHeadingDeg + 360f) % 360f
                    val rad = Math.toRadians((effectiveAngleDeg - 90).toDouble())
                    val blipCenter = Offset(
                        center.x + (r * cos(rad)).toFloat(),
                        center.y + (r * sin(rad)).toFloat()
                    )

                    val minR = ((dev.minDistanceMeters / maxRangeMeters) * maxRadius).coerceIn(4f, maxRadius)
                    val maxR = ((dev.maxDistanceMeters / maxRangeMeters) * maxRadius).coerceIn(minR, maxRadius)
                    val uncertaintyRadius = ((maxR - minR) / 2f).coerceIn(8f, 34f)

                    drawCircle(
                        color = baseBlipColor.copy(alpha = 0.12f),
                        radius = uncertaintyRadius,
                        center = blipCenter
                    )
                    drawCircle(
                        color = baseBlipColor.copy(alpha = 0.45f),
                        radius = uncertaintyRadius,
                        center = blipCenter,
                        style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f))
                    )

                    val pulseRadius = (6.dp.toPx() * (if (isSelected) 1.5f else 1.0f) * blipPulse)
                    drawCircle(color = baseBlipColor.copy(alpha = 0.35f), radius = pulseRadius, center = blipCenter)
                    drawCircle(
                        color = if (isSelected) Color.White else baseBlipColor,
                        radius = if (isSelected) 5.dp.toPx() else 4.dp.toPx(),
                        center = blipCenter
                    )

                    val tagText = "$shortName (${String.format(Locale.US, "%.1f%s", dev.estimatedDistanceMeters, unit)})"
                    drawContext.canvas.nativeCanvas.drawText(
                        tagText,
                        blipCenter.x + 12f,
                        blipCenter.y + 4f,
                        android.graphics.Paint().apply {
                            color = if (isSelected) android.graphics.Color.WHITE else android.graphics.Color.argb(225, 225, 245, 255)
                            textSize = 21f
                            isAntiAlias = true
                        }
                    )
                } else {
                    // Uncalibrated bearing: draw honest omnidirectional range ring (no fake compass angle!)
                    drawCircle(
                        color = baseBlipColor.copy(alpha = if (isSelected) 0.85f else 0.42f),
                        radius = r,
                        center = center,
                        style = Stroke(
                            width = if (isSelected) 2.2.dp.toPx() else 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    )
                    // Place compact label along ring cleanly spaced so multiple rings don't overlap
                    if (omniLabelIndex < 6 || isSelected) {
                        val staggerAngle = (35 + omniLabelIndex * 52) % 360
                        val rad = Math.toRadians(staggerAngle.toDouble())
                        val lx = center.x + (r * cos(rad)).toFloat()
                        val ly = center.y + (r * sin(rad)).toFloat()
                        val tagText = "$shortName ${String.format(Locale.US, "%.1f%s", dev.estimatedDistanceMeters, unit)}"
                        drawContext.canvas.nativeCanvas.drawText(
                            tagText,
                            lx + 6f,
                            ly,
                            android.graphics.Paint().apply {
                                color = if (isSelected) android.graphics.Color.WHITE else android.graphics.Color.argb(200, 210, 235, 250)
                                textSize = 19f
                                isAntiAlias = true
                            }
                        )
                        omniLabelIndex++
                    }
                }
            }
        }
    }
}
