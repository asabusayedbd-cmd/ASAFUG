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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.data.spectrum.ClassifiedThreatItem
import com.example.i18n.UiStrings
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun TacticalThreatRadarCard(
    threats: List<ClassifiedThreatItem>,
    isBangla: Boolean,
    strings: UiStrings
) {
    val highThreatCount = threats.count { it.threatLevel == "HIGH" }

    FuturisticCard(
        title = if (isBangla) "জাতীয় নিরাপত্তা ও ক্যামেরা/ড্রোন ফাইন্ডার রাডার" else "NATIONAL SECURITY CAMERA & DRONE RADAR",
        badgeText = if (highThreatCount > 0) "$highThreatCount HIGH THREATS" else "SECURE",
        badgeColor = if (highThreatCount > 0) LaserCrimson else NeonEmerald,
        borderColor = if (highThreatCount > 0) LaserCrimson else BorderSubtle
    ) {
        Text(
            text = if (isBangla) {
                "কাছাকাছি থাকা গোপন ক্যামেরা, ড্রোন আরএফ কন্ট্রোল লিংক এবং ব্লুটুথ ট্র্যাকার রিয়েল-টাইমে স্ক্যান ও ট্র্যাক করছে।"
            } else {
                "Real-time tactical sweep identifying covert cameras, UAV/Drone RF control links, and tracking tags."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (threats.isEmpty()) {
            Text(
                text = if (isBangla) "কোনো সন্দেহজনক সিগন্যাল পাওয়া যায়নি।" else "No tactical threats detected in spectrum.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                threats.forEach { item ->
                    val threatColor = when (item.threatLevel) {
                        "HIGH" -> LaserCrimson
                        "MEDIUM" -> ElectricAmber
                        else -> NeonEmerald
                    }
                    val catIconBadge = when (item.category) {
                        "CAMERA" -> if (isBangla) "📷 ক্যামেরা" else "📷 CAMERA"
                        "DRONE_RF" -> if (isBangla) "🛸 ড্রোন" else "🛸 DRONE"
                        "BLE_TRACKER" -> if (isBangla) "🏷️ ট্র্যাকার" else "🏷️ TRACKER"
                        else -> "📡 RF"
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(SurfaceDark)
                            .border(1.dp, threatColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(threatColor)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(threatColor.copy(alpha = 0.2f))
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Text(catIconBadge, style = MaterialTheme.typography.labelSmall, color = threatColor)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${item.address} • ${String.format(Locale.US, "%.1f MHz", item.frequencyMhz)} • ${String.format(Locale.US, "%.1f dBm", item.rssi)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = item.details,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = String.format(Locale.US, "%.1f m", item.distanceMeters),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = threatColor
                                )
                                Text(
                                    text = item.threatLevel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = threatColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
