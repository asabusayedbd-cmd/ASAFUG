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
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.mesh.AcousticModemBand
import com.example.data.mesh.PhysicalModemState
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
import com.example.ui.theme.VoidBlack

@Composable
fun PhysicalLayerModemCard(
    modemState: PhysicalModemState,
    micGranted: Boolean,
    hasLightSensor: Boolean,
    currentLux: Float,
    isBangla: Boolean,
    onSelectBand: (AcousticModemBand) -> Unit,
    onTransmitAcoustic: (String) -> Unit,
    onToggleAcousticRx: () -> Unit,
    onTransmitLiFi: (String) -> Unit,
    onToggleLiFiRx: (Boolean) -> Unit
) {
    var payloadInput by remember { mutableStateOf("SOS OK") }

    FuturisticCard(
        title = if (isBangla) {
            "ফিজিক্যাল-লেয়ার অ্যাকুস্টিক FSK ও Li-Fi মডেম"
        } else {
            "PHYSICAL-LAYER ACOUSTIC FSK & OPTICAL LI-FI MODEM"
        },
        badgeText = "ZERO RF",
        badgeColor = PlasmaMagenta,
        borderColor = PlasmaMagenta.copy(alpha = 0.6f)
    ) {
        Text(
            text = if (isBangla) {
                "ব্লুটুথ/Wi-Fi ছাড়াই বাতাসে আল্ট্রাসনিক শব্দ (FSK+CRC8) বা ফ্ল্যাশলাইট-লাইট সেন্সরে (Li-Fi Morse) সরাসরি বার্তা পাঠান ও গ্রহণ করুন।"
            } else {
                "Transmit and receive packets without Bluetooth or Wi-Fi using Ultrasonic BFSK Audio or Torch/Photodiode Optical Li-Fi."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = payloadInput,
            onValueChange = { if (it.length <= 48) payloadInput = it },
            label = {
                Text(
                    if (isBangla) "বার্তা (সর্বোচ্চ ৪৮ অক্ষর)" else "Modem Payload (max 48 chars)",
                    style = MaterialTheme.typography.labelSmall
                )
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyberCyan,
                unfocusedBorderColor = BorderSubtle,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier.fillMaxWidth().testTag("physical_modem_input")
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AcousticModemBand.entries.forEach { band ->
                FilterChip(
                    selected = modemState.selectedBand == band,
                    onClick = { onSelectBand(band) },
                    label = {
                        Text(
                            if (isBangla) band.labelBn else band.labelEn,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyberCyan.copy(alpha = 0.22f),
                        selectedLabelColor = CyberCyan
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onTransmitAcoustic(payloadInput) },
                enabled = !modemState.isAcousticTxActive && payloadInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = VoidBlack),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("acoustic_fsk_tx_btn")
            ) {
                Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    if (modemState.isAcousticTxActive) (if (isBangla) "পাঠানো হচ্ছে..." else "TX...")
                    else (if (isBangla) "অডিও FSK পাঠান" else "TX AUDIO FSK"),
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Button(
                onClick = onToggleAcousticRx,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (modemState.isAcousticRxListening) LaserCrimson.copy(alpha = 0.22f) else SurfaceElevated,
                    contentColor = if (modemState.isAcousticRxListening) LaserCrimson else NeonEmerald
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("acoustic_fsk_rx_btn")
            ) {
                Icon(Icons.Default.Hearing, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    when {
                        !micGranted -> if (isBangla) "মাইক অনুমতি" else "MIC REQ"
                        modemState.isAcousticRxListening -> if (isBangla) "RX বন্ধ (${modemState.acousticRxFrameCount})" else "STOP RX (${modemState.acousticRxFrameCount})"
                        else -> if (isBangla) "অডিও RX চালু" else "LISTEN FSK RX"
                    },
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        if (modemState.lastAcousticRxMessage.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(SurfaceDark)
                    .border(1.dp, if (modemState.lastAcousticCrcOk) NeonEmerald else ElectricAmber, RoundedCornerShape(6.dp))
                    .padding(8.dp)
            ) {
                Text(
                    text = "FSK RX: ${modemState.lastAcousticRxMessage}",
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonEmerald
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        // Optical Li-Fi Flashlight Torch & Photodiode Sensor Row
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onTransmitLiFi(payloadInput) },
                enabled = !modemState.isLiFiTxActive && payloadInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricAmber, contentColor = VoidBlack),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("lifi_torch_tx_btn")
            ) {
                Icon(Icons.Default.FlashlightOn, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    if (modemState.isLiFiTxActive) (if (isBangla) "ফ্ল্যাশ TX..." else "FLASHING...")
                    else (if (isBangla) "Li-Fi টর্চ TX" else "TX LI-FI TORCH"),
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Button(
                onClick = { onToggleLiFiRx(!modemState.isLiFiRxActive) },
                enabled = hasLightSensor,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (modemState.isLiFiRxActive) LaserCrimson.copy(alpha = 0.22f) else SurfaceElevated,
                    contentColor = if (modemState.isLiFiRxActive) LaserCrimson else CyberCyan
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("lifi_lux_rx_btn")
            ) {
                Text(
                    text = when {
                        !hasLightSensor -> if (isBangla) "লাইট সেন্সর নেই" else "NO LUX SENSOR"
                        modemState.isLiFiRxActive -> if (isBangla) "Li-Fi RX বন্ধ (${currentLux.toInt()}lx)" else "STOP RX (${currentLux.toInt()}lx)"
                        else -> if (isBangla) "Li-Fi ফটোডায়োড RX" else "LI-FI LUX RX"
                    },
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        if (modemState.isLiFiTxActive) {
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { modemState.liFiTxProgress },
                color = ElectricAmber,
                trackColor = SurfaceDark,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (modemState.liFiDecodedText.isNotBlank() || modemState.statusNote.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(SurfaceDark)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                    .padding(8.dp)
            ) {
                if (modemState.liFiDecodedText.isNotBlank()) {
                    Text(
                        text = "Li-Fi RX: ${modemState.liFiDecodedText}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricAmber
                    )
                }
                if (modemState.statusNote.isNotBlank()) {
                    Text(
                        text = modemState.statusNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}
