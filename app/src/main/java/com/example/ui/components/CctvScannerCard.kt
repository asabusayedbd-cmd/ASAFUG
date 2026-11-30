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
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.security.CctvScanState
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

@Composable
fun CctvScannerCard(
    scanState: CctvScanState,
    isBangla: Boolean,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit
) {
    val confirmedCount = scanState.detectedNodes.count { it.isConfirmedCamera }
    val badgeColor = when {
        confirmedCount > 0 -> LaserCrimson
        scanState.isScanning -> ElectricAmber
        else -> CyberCyan
    }
    val badgeText = when {
        scanState.isScanning -> "${scanState.scannedHosts}/${scanState.totalHosts}"
        confirmedCount > 0 -> if (isBangla) "$confirmedCount সিসিটিভি" else "$confirmedCount CCTV"
        else -> "ONVIF/RTSP"
    }

    FuturisticCard(
        title = if (isBangla) "নিকটবর্তী সিসিটিভি ও আইপি ক্যামেরা স্ক্যানার" else "NEARBY CCTV & IP CAMERA FORENSIC SCANNER",
        badgeText = badgeText,
        badgeColor = badgeColor,
        borderColor = if (confirmedCount > 0) LaserCrimson else BorderSubtle
    ) {
        Text(
            text = if (isBangla) {
                "ওয়াই-ফাই নেটওয়ার্কে থাকা সক্রিয় ONVIF, RTSP (554/8554), Hikvision (8000), Dahua (37777) এবং ওয়েব ক্যামেরা পোর্ট সরাসরি স্ক্যান করে।"
            } else {
                "Actively sweeps your local Wi-Fi subnet via ONVIF WS-Discovery, SSDP, ARP MAC OUI, and live TCP probes on RTSP/DVR ports (554, 8554, 8000, 37777)."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { if (scanState.isScanning) onStopScan() else onStartScan() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (scanState.isScanning) LaserCrimson.copy(alpha = 0.22f) else CyberCyan,
                    contentColor = if (scanState.isScanning) LaserCrimson else VoidBlack
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("cctv_scan_btn")
            ) {
                Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (scanState.isScanning) {
                        if (isBangla) "স্ক্যান থামান" else "STOP CCTV SCAN"
                    } else {
                        if (isBangla) "সিসিটিভি / ল্যান স্ক্যান করুন" else "SCAN NEARBY CCTV / LAN"
                    },
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        if (scanState.isScanning && scanState.totalHosts > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            val prog = (scanState.scannedHosts.toFloat() / scanState.totalHosts.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { prog },
                color = CyberCyan,
                trackColor = SurfaceDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${scanState.subnetPrefix} • ${scanState.scannedHosts}/${scanState.totalHosts} hosts",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        } else if (scanState.statusNote == "WIFI_NOT_CONNECTED") {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isBangla) {
                    "সাবনেট সিসিটিভি স্ক্যানের জন্য আগে একটি Wi-Fi নেটওয়ার্কে যুক্ত হোন।"
                } else {
                    "Connect to a Wi-Fi network to run active ONVIF/RTSP subnet camera discovery."
                },
                style = MaterialTheme.typography.bodySmall,
                color = ElectricAmber
            )
        } else if (!scanState.isScanning && scanState.statusNote == "CLEAN_SUBNET") {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isBangla) {
                    "${scanState.subnetPrefix} সাবনেটে কোনো খোলা সিসিটিভি/RTSP পোর্ট পাওয়া যায়নি।"
                } else {
                    "No open CCTV/RTSP or ONVIF camera ports found on ${scanState.subnetPrefix}."
                },
                style = MaterialTheme.typography.bodySmall,
                color = NeonEmerald
            )
        }

        if (scanState.detectedNodes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                scanState.detectedNodes.take(12).forEach { node ->
                    val nodeColor = if (node.isConfirmedCamera) LaserCrimson else CyberCyan
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(SurfaceDark)
                            .border(1.dp, nodeColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${node.ipAddress}${if (node.vendorName.isNotBlank()) " • ${node.vendorName}" else ""}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(nodeColor.copy(alpha = 0.18f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (node.isConfirmedCamera) "CAM ${node.confidenceScore}%" else "HOST ${node.rttMs}ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = nodeColor
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            val meta = listOfNotNull(
                                node.protocolSummary.takeIf { it.isNotBlank() },
                                if (node.openCameraPorts.isNotEmpty()) "Ports: ${node.openCameraPorts.joinToString(",")}" else null,
                                node.macAddress.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")
                            Text(meta, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            if (node.bannerInfo.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(node.bannerInfo, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}
