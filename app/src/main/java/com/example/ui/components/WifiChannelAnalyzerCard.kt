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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.data.spectrum.WifiSpectrumAudit
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

/**
 * Dual-Band 2.4 GHz & 5 GHz Wi-Fi Channel Congestion & Clean-Channel Recommender Card.
 */
@Composable
fun WifiChannelAnalyzerCard(
    audit: WifiSpectrumAudit,
    isBangla: Boolean
) {
    FuturisticCard(
        title = if (isBangla) {
            "ওয়াই-ফাই স্পেকট্রাম ও চ্যানেল জ্যাম বিশ্লেষক"
        } else {
            "WI-FI CHANNEL CONGESTION & CLEAN BAND AUDIT"
        },
        badgeText = "${audit.totalWifiAps} AP",
        badgeColor = ElectricAmber
    ) {
        if (audit.totalWifiAps == 0) {
            Text(
                text = if (isBangla) {
                    "আশেপাশে Wi-Fi অ্যাক্সেস পয়েন্ট স্ক্যান হলে 2.4GHz ও 5GHz চ্যানেল জ্যাম বিশ্লেষণ দেখাবে।"
                } else {
                    "Waiting for live Wi-Fi scan results to audit 2.4 GHz & 5 GHz channel interference."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip(
                    label = if (isBangla) "সেরা 2.4GHz চ্যানেল" else "Cleanest 2.4G Ch",
                    value = audit.best24GhzChannel?.let { "Ch $it" } ?: "---",
                    unit = "(${audit.count24Ghz} AP)",
                    color = NeonEmerald,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = if (isBangla) "সেরা 5GHz চ্যানেল" else "Cleanest 5G Ch",
                    value = audit.best5GhzChannel?.let { "Ch $it" } ?: "---",
                    unit = "(${audit.count5Ghz} AP)",
                    color = CyberCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            val topChannels = audit.channelScores.filter { it.bandLabel == "2.4G" || it.apCount > 0 }.take(6)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (ch in topChannels) {
                    val barColor = when {
                        ch.congestionScore >= 65 -> LaserCrimson
                        ch.congestionScore >= 35 -> ElectricAmber
                        else -> NeonEmerald
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfaceDark)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${ch.bandLabel} • Ch ${ch.channel} (${ch.apCount} AP)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                                Text(
                                    text = "${ch.congestionScore}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = barColor
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { ch.congestionScore / 100f },
                                color = barColor,
                                trackColor = BorderSubtle,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}
