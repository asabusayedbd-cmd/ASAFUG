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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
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
import com.example.data.science.UsbOtgBridgeState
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
fun UsbOtgScienceCard(
    usbState: UsbOtgBridgeState,
    isBangla: Boolean,
    onRefreshUsb: () -> Unit,
    onRequestUsbPermission: (String) -> Unit,
    onToggleUsbStream: (String) -> Unit
) {
    FuturisticCard(
        title = if (isBangla) {
            "USB-OTG হার্ডওয়্যার ল্যাব (RTL-SDR / LoRa / Arduino)"
        } else {
            "USB-OTG HARDWARE BRIDGE (SDR / UART / LORA)"
        },
        badgeText = "${usbState.attachedDevices.size} USB",
        badgeColor = if (usbState.attachedDevices.isNotEmpty()) NeonEmerald else CyberCyan
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Usb, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (!usbState.isUsbHostSupported) {
                        if (isBangla) "এই ডিভাইসে USB Host সমর্থিত নয়" else "USB Host API unavailable on this device"
                    } else if (usbState.attachedDevices.isEmpty()) {
                        if (isBangla) {
                            "কোনো USB-OTG যন্ত্র যুক্ত নেই। RTL-SDR, HackRF, Arduino বা LoRa সিরিয়াল অ্যাডাপ্টার লাগিয়ে রিফ্রেশ করুন।"
                        } else {
                            "No USB-OTG instrument attached. Plug in RTL-SDR, HackRF, Arduino, or LoRa UART via OTG."
                        }
                    } else {
                        if (isBangla) "${usbState.attachedDevices.size}টি USB ইনস্ট্রুমেন্ট শনাক্ত হয়েছে" else "${usbState.attachedDevices.size} USB instrument(s) enumerated"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onRefreshUsb,
                colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyberCyan),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("usb_otg_refresh_btn")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = if (isBangla) "রিফ্রেশ" else "Refresh", modifier = Modifier.size(15.dp))
            }
        }

        usbState.attachedDevices.forEach { dev ->
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceDark)
                    .border(1.dp, CyberCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Text(
                    text = "${dev.productLabel} (${String.format(Locale.US, "%04X:%04X", dev.vendorId, dev.productId)})",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
                Text(
                    text = if (isBangla) dev.scientificRoleBn else dev.scientificRoleEn,
                    style = MaterialTheme.typography.bodySmall,
                    color = NeonEmerald
                )
                Text(
                    text = "${dev.endpointSummary} • ${dev.deviceName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )

                Spacer(modifier = Modifier.height(6.dp))
                val isStreamingThis = usbState.isReadingStream && usbState.activeStreamDeviceName == dev.deviceName
                Button(
                    onClick = {
                        if (!dev.hasPermission) onRequestUsbPermission(dev.deviceName)
                        else onToggleUsbStream(dev.deviceName)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = when {
                            !dev.hasPermission -> ElectricAmber
                            isStreamingThis -> LaserCrimson.copy(alpha = 0.25f)
                            else -> CyberCyan
                        },
                        contentColor = if (isStreamingThis) LaserCrimson else VoidBlack
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when {
                            !dev.hasPermission -> if (isBangla) "USB অনুমতি দিন" else "GRANT USB PERMISSION"
                            isStreamingThis -> if (isBangla) "প্যাকেট স্ট্রিম বন্ধ (${usbState.totalBytesRead} B)" else "STOP STREAM (${usbState.totalBytesRead} B)"
                            else -> if (isBangla) "র‍্য (RAW) ডেটা স্ট্রিম পড়ুন" else "READ RAW BULK / UART STREAM"
                        },
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        if (usbState.lastHexPreview.isNotBlank() || usbState.statusNote.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(SurfaceDark)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                    .padding(8.dp)
            ) {
                if (usbState.lastHexPreview.isNotBlank()) {
                    Text(text = "HEX: ${usbState.lastHexPreview}", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                    Text(text = "ASC: ${usbState.lastAsciiPreview}", style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
                }
                if (usbState.statusNote.isNotBlank()) {
                    Text(text = usbState.statusNote, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }
        }
    }
}
