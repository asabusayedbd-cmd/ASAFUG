package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.location.InertialSlamState
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun InertialNavSlamCard(
    slamState: InertialSlamState,
    isBangla: Boolean,
    onResetSlam: () -> Unit
) {
    FuturisticCard(
        title = if (isBangla) {
            "ZUPT ওডোমেট্রি ও ম্যাগনেটিক SLAM ইনডোর ম্যাপ"
        } else {
            "ZUPT INERTIAL ODOMETRY & MAGNETIC SLAM"
        },
        badgeText = if (slamState.isZuptStance) "ZUPT LOCKED" else "MOVING",
        badgeColor = if (slamState.isZuptStance) NeonEmerald else ElectricAmber
    ) {
        Text(
            text = if (isBangla) {
                "GPS ছাড়াই হাঁটার সময় পায়ের স্থিতি-দশা (ZUPT) এবং চৌম্বকীয় ফিঙ্গারপ্রিন্ট দিয়ে রিয়েল-টাইম ২ডি পথ ও লুপ-ক্লোজার শনাক্ত করে।"
            } else {
                "Tracks GPS-denied 2D dead-reckoning trajectory using Zero-Velocity Update (ZUPT) stance locks and geomagnetic loop-closure matching."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DeepSpace)
                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            val nodes = slamState.trajectory
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f

                // Grid axes
                drawLine(BorderSubtle.copy(alpha = 0.5f), Offset(0f, cy), Offset(size.width, cy), 1.dp.toPx())
                drawLine(BorderSubtle.copy(alpha = 0.5f), Offset(cx, 0f), Offset(cx, size.height), 1.dp.toPx())

                if (nodes.size >= 2) {
                    val minX = nodes.minOf { it.xMeters }
                    val maxX = nodes.maxOf { it.xMeters }
                    val minY = nodes.minOf { it.yMeters }
                    val maxY = nodes.maxOf { it.yMeters }
                    val midX = (minX + maxX) / 2f
                    val midY = (minY + maxY) / 2f
                    val span = maxOf(maxX - minX, maxY - minY, 4f)
                    val scale = (minOf(size.width, size.height) * 0.78f) / span

                    val path = Path()
                    nodes.forEachIndexed { idx, node ->
                        val px = cx + (node.xMeters - midX) * scale
                        val py = cy - (node.yMeters - midY) * scale
                        if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    drawPath(path, color = CyberCyan, style = Stroke(width = 2.2.dp.toPx()))

                    val first = nodes.first()
                    val last = nodes.last()
                    drawCircle(
                        color = NeonEmerald,
                        radius = 4.dp.toPx(),
                        center = Offset(cx + (first.xMeters - midX) * scale, cy - (first.yMeters - midY) * scale)
                    )
                    drawCircle(
                        color = PlasmaMagenta,
                        radius = 5.5.dp.toPx(),
                        center = Offset(cx + (last.xMeters - midX) * scale, cy - (last.yMeters - midY) * scale)
                    )
                } else {
                    drawCircle(color = CyberCyan.copy(alpha = 0.7f), radius = 5.dp.toPx(), center = Offset(cx, cy))
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "ম্যাপ নোড" else "SLAM Nodes",
                value = "${slamState.trajectory.size}",
                unit = "",
                color = CyberCyan,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "লুপ ক্লোজার" else "Loop Closures",
                value = "${slamState.loopClosuresDetected}",
                unit = "",
                color = if (slamState.loopClosuresDetected > 0) NeonEmerald else TextMuted,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "বিস্তৃতি" else "Path Span",
                value = String.format(Locale.US, "%.1f", slamState.pathSpanMeters),
                unit = "m",
                color = ElectricAmber,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onResetSlam,
            colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyberCyan),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("slam_reset_btn")
        ) {
            Text(
                if (isBangla) "ইনডোর SLAM ট্র্যাজেক্টরি রিসেট" else "RESET INDOOR SLAM PATH",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
