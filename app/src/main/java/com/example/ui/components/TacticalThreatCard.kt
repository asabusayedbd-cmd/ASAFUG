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
    strings: UiStrings,
    onExportSecurityLog: () -> Unit = {}
) {
    val highThreatCount = threats.count { it.threatLevel == "HIGH" }

    FuturisticCard(
        title = if (isBangla) "জাতীয় নিরাপত্তা ও ক্যামেরা/ড্রোন/স্টকার রাডার" else "SECURITY SURVEILLANCE, CCTV & DRONE RADAR",
        badgeText = if (highThreatCount > 0) "$highThreatCount HIGH RISK" else if (threats.isNotEmpty()) "${threats.size} ALERTS" else "CLEAN",
        badgeColor = if (highThreatCount > 0) LaserCrimson else if (threats.isNotEmpty()) ElectricAmber else NeonEmerald,
        borderColor = if (highThreatCount > 0) LaserCrimson else BorderSubtle
    ) {
        Text(
            text = if (isBangla) {
                "বাস্তব হার্ডওয়্যার OUI ম্যাক, OpenDroneID (0xFFFA), ঘূর্ণায়মান স্টকার ট্যাগ, Evil-Twin Wi-Fi এবং ONVIF/RTSP সিসিটিভি সতর্কতা।"
            } else {
                "Real hardware OUI vendor matches, ASTM F3411 OpenDroneID (0xFFFA), rotating-MAC stalker alerts, Evil-Twin Wi-Fi & ONVIF CCTV triggers."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (threats.isEmpty()) {
            Text(
                text = if (isBangla) {
                    "কোনো নিশ্চিত ক্যামেরা, ড্রোন, স্টকার ট্যাগ বা RF অসঙ্গতি পাওয়া যায়নি (১০০% বাস্তব স্ক্যান)।"
                } else {
                    "No confirmed covert camera, UAV, stalker tag, or RF anomaly detected (100% live scan)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = NeonEmerald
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
                        "DRONE_RF" -> if (isBangla) "🛸 ড্রোন/UAV" else "🛸 DRONE/UAV"
                        "BLE_TRACKER" -> if (isBangla) "🏷️ স্টকার ট্যাগ" else "🏷️ TRACKER"
                        "EVIL_TWIN_WIFI" -> if (isBangla) "⚠️ ভুয়া Wi-Fi" else "⚠️ EVIL-TWIN"
                        "CELL_ANOMALY" -> if (isBangla) "🗼 সেল সতর্কতা" else "🗼 CELL ALERT"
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
                                            color = TextPrimary,
                                            modifier = Modifier.weight(1f, fill = false)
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
                                    val freqPart = if (item.frequencyMhz > 0f) String.format(Locale.US, " • %.0f MHz", item.frequencyMhz) else ""
                                    val rssiPart = if (item.rssi < 0f) String.format(Locale.US, " • %.1f dBm", item.rssi) else ""
                                    Text(
                                        text = "${item.address}$freqPart$rssiPart",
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
                                    text = if (item.distanceMeters > 0f) String.format(Locale.US, "%.1f m", item.distanceMeters) else "LAN",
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

            Spacer(modifier = Modifier.height(10.dp))
            androidx.compose.material3.Button(
                onClick = onExportSecurityLog,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = CyberCyan.copy(alpha = 0.18f),
                    contentColor = CyberCyan
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isBangla) "SHA-256 সিলড সিকিউরিটি রিপোর্ট এক্সপোর্ট" else "EXPORT SEALED SECURITY AUDIT (SHA-256)",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}
