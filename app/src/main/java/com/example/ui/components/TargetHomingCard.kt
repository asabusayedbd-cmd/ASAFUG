package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.security.SteeringZone
import com.example.data.security.TargetHomingState
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.Locale

@Composable
fun TargetHomingCard(
    homingState: TargetHomingState,
    isBangla: Boolean,
    onToggleGeiger: () -> Unit,
    onClearLock: () -> Unit
) {
    if (homingState.targetAddress == null) return

    val zoneColor = when (homingState.steeringZone) {
        SteeringZone.FRONT -> NeonEmerald
        SteeringZone.SLIGHT_LEFT, SteeringZone.SLIGHT_RIGHT -> CyberCyan
        SteeringZone.HARD_LEFT, SteeringZone.HARD_RIGHT, SteeringZone.BEHIND -> ElectricAmber
        SteeringZone.CALIBRATING -> TextMuted
    }

    val directionLabel = if (isBangla) homingState.steeringZone.labelBn else homingState.steeringZone.labelEn
    val arrow = when (homingState.steeringZone) {
        SteeringZone.FRONT -> "▲"
        SteeringZone.SLIGHT_LEFT -> "↖"
        SteeringZone.HARD_LEFT -> "◀"
        SteeringZone.SLIGHT_RIGHT -> "↗"
        SteeringZone.HARD_RIGHT -> "▶"
        SteeringZone.BEHIND -> "▼"
        SteeringZone.CALIBRATING -> "⟳"
    }

    FuturisticCard(
        title = if (isBangla) "টার্গেট-লক ২ডি ট্রাইলেটারেশন ও হোমিং" else "TARGET-LOCK 2D TRILATERATION & HOMING",
        badgeText = "${homingState.anchorCount} ANCHORS",
        badgeColor = zoneColor,
        borderColor = zoneColor
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = homingState.targetName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = "${homingState.targetAddress} • ${String.format(Locale.US, "%.1f dBm", homingState.filteredRssi)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(zoneColor.copy(alpha = 0.16f))
                    .border(1.dp, zoneColor, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "$arrow $directionLabel",
                    style = MaterialTheme.typography.labelLarge,
                    color = zoneColor
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "বর্তমান দূরত্ব" else "Live Range",
                value = String.format(Locale.US, "%.2f", homingState.solvedRangeFromCurrentM ?: homingState.currentDistanceMeters),
                unit = "m",
                color = zoneColor,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "দিক কোণ" else "Rel. Angle",
                value = homingState.relativeAngleDeg?.let { String.format(Locale.US, "%+.0f", it) } ?: "---",
                unit = "°",
                color = CyberCyan,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "২ডি সমাধান" else "2D Solved",
                value = if (homingState.solvedTargetX != null && homingState.solvedTargetY != null) {
                    String.format(Locale.US, "%.1f,%.1f", homingState.solvedTargetX, homingState.solvedTargetY)
                } else {
                    "${homingState.anchorCount}/3"
                },
                unit = if (homingState.solvedTargetX != null) "m" else "pts",
                color = if (homingState.solvedTargetX != null) NeonEmerald else ElectricAmber,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (isBangla) {
                "সঠিক বাম/ডান/সামনে দিক পেতে ফোন হাতে ৩৬০° ঘুরুন এবং ২ডি অবস্থান লক করতে ৩-৫ মিটার হাঁটুন।"
            } else {
                "Rotate 360° for compass gradient steering, or walk 3–5m across ≥3 anchors to solve exact (X,Y) 2D target coordinates."
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onToggleGeiger,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (homingState.hapticGeigerEnabled) NeonEmerald else SurfaceElevated,
                    contentColor = if (homingState.hapticGeigerEnabled) VoidBlack else CyberCyan
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("geiger_haptic_btn")
            ) {
                Icon(Icons.Default.Vibration, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isBangla) {
                        if (homingState.hapticGeigerEnabled) "গাইগার ভাইব্রেশন চালু" else "গাইগার ভাইব্রেশন"
                    } else {
                        if (homingState.hapticGeigerEnabled) "GEIGER HAPTIC ON" else "GEIGER HAPTIC"
                    },
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Button(
                onClick = onClearLock,
                colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = LaserCrimson),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("clear_target_lock_btn")
            ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isBangla) "আনলক" else "UNLOCK", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
