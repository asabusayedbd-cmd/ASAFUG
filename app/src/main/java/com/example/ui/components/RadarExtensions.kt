package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.bluetooth.GattProbeReading
import com.example.data.spectrum.WifiAwareMeshState
import com.example.i18n.UiStrings
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun WifiAwareMeshCard(
    meshState: WifiAwareMeshState,
    isBangla: Boolean,
    strings: UiStrings,
    onStartMesh: () -> Unit
) {
    val statusBadge = when {
        !meshState.isSupported -> if (isBangla) "হার্ডওয়্যার নেই" else "NO NAN HW"
        meshState.isAttached -> if (isBangla) "মেশ সক্রিয় (${meshState.peers.size})" else "MESH LIVE (${meshState.peers.size})"
        else -> meshState.statusText
    }
    val badgeColor = when {
        !meshState.isSupported -> TextMuted
        meshState.isAttached -> NeonEmerald
        else -> ElectricAmber
    }

    FuturisticCard(
        title = strings.wifiMeshTitle,
        badgeText = statusBadge,
        badgeColor = badgeColor
    ) {
        if (!meshState.isSupported) {
            Text(
                text = if (isBangla) {
                    "এই ফোনের Wi-Fi চিপে হার্ডওয়্যার Wi-Fi Aware (NAN) ফিচার সমর্থিত নয়।"
                } else {
                    "This device's Wi-Fi chipset does not advertise Wi-Fi Aware (NAN) hardware support."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isBangla) {
                        "ইন্টারনেট ছাড়াই কাছের OmniSense ফোনের দিক, গতি ও বায়ুচাপ শেয়ার ও RTT দূরত্ব পরিমাপ।"
                    } else {
                        "Direct P2P discovery & RTT ranging with nearby OmniSense phones (zero internet required)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f)
                )
                if (!meshState.isAttached) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onStartMesh,
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyberCyan),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("start_wifi_mesh_btn")
                    ) {
                        Text(strings.wifiMeshStartBtn, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (meshState.peers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                meshState.peers.forEach { peer ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfaceDark)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(peer.deviceLabel, style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "HDG %.0f° • %.1f km/h • %.1f hPa",
                                    peer.headingDeg,
                                    peer.speedKmh,
                                    peer.pressureHpa
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = peer.rttDistanceMeters?.let { String.format(Locale.US, "%.2f m RTT", it) } ?: "NAN P2P",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonEmerald
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BleGattProbeCard(
    gattReading: GattProbeReading,
    isBangla: Boolean,
    strings: UiStrings,
    onRetryConnect: (() -> Unit)? = null,
    onDisconnect: () -> Unit
) {
    if (gattReading.targetAddress.isBlank() && gattReading.statusNote.isBlank()) return

    val badgeColor = when {
        gattReading.isConnected -> NeonEmerald
        gattReading.isConnecting -> ElectricAmber
        else -> LaserCrimson
    }

    FuturisticCard(
        title = strings.gattProbeTitle,
        badgeText = gattReading.statusNote.ifBlank { "GATT" },
        badgeColor = badgeColor,
        borderColor = badgeColor.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = gattReading.deviceGapName?.takeIf { it.isNotBlank() }
                        ?: gattReading.targetName.ifBlank { gattReading.targetAddress },
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                val metaParts = listOfNotNull(
                    gattReading.bondStateLabel.takeIf { it.isNotBlank() },
                    gattReading.liveRssiDbm?.let { "$it dBm" },
                    gattReading.manufacturerName?.takeIf { it.isNotBlank() },
                    gattReading.modelNumber?.takeIf { it.isNotBlank() }
                )
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricAmber
                    )
                }
                if (gattReading.serviceSummary.isNotBlank()) {
                    Text(
                        text = if (isBangla) "সার্ভিস UUID: ${gattReading.serviceSummary}" else "Service UUIDs: ${gattReading.serviceSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyberCyan
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.End) {
                if (!gattReading.isConnected && !gattReading.isConnecting && onRetryConnect != null && gattReading.targetAddress.isNotBlank()) {
                    Button(
                        onClick = onRetryConnect,
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan.copy(alpha = 0.2f), contentColor = CyberCyan),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("gatt_retry_btn")
                    ) {
                        Text(if (isBangla) "আবার চেষ্টা" else "RETRY", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Button(
                    onClick = onDisconnect,
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = LaserCrimson),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("gatt_disconnect_btn")
                ) {
                    Text(strings.gattDisconnectBtn, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        val hasValues = gattReading.batteryPercent != null ||
            gattReading.temperatureC != null ||
            gattReading.humidityPercent != null ||
            gattReading.pressureHpa != null ||
            gattReading.heartRateBpm != null

        if (hasValues) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                gattReading.batteryPercent?.let {
                    StatChip("Battery", "$it", "%", NeonEmerald, Modifier.weight(1f))
                }
                gattReading.temperatureC?.let {
                    StatChip("Temp", String.format(Locale.US, "%.2f", it), "°C", ElectricAmber, Modifier.weight(1f))
                }
                gattReading.humidityPercent?.let {
                    StatChip("Humidity", String.format(Locale.US, "%.1f", it), "%", CyberCyan, Modifier.weight(1f))
                }
                gattReading.pressureHpa?.let {
                    StatChip("Press", String.format(Locale.US, "%.1f", it), "hPa", PlasmaMagenta, Modifier.weight(1f))
                }
                gattReading.heartRateBpm?.let {
                    StatChip("Heart", "$it", "BPM", LaserCrimson, Modifier.weight(1f))
                }
            }
        }
    }
}
