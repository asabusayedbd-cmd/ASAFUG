package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.security.CyberPhysicalForensicsState
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun CyberPhysicalForensicsCard(
    forensics: CyberPhysicalForensicsState,
    isBangla: Boolean
) {
    val badgeColor = when {
        forensics.isSpoofSuspected -> LaserCrimson
        forensics.motionPerturbationDetected -> ElectricAmber
        else -> NeonEmerald
    }

    FuturisticCard(
        title = if (isBangla) {
            "GNSS-IMU স্পুফিং যাচাই ও Wi-Fi মোশন ফরেনসিক্স"
        } else {
            "CYBER-PHYSICAL GNSS INTEGRITY & WIFI MOTION"
        },
        badgeText = "${forensics.gnssIntegrityScorePct}% TRUST",
        badgeColor = badgeColor,
        borderColor = if (forensics.isSpoofSuspected) LaserCrimson else BorderSubtle
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Shield, contentDescription = null, tint = badgeColor, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isBangla) forensics.spoofRiskLabelBn else forensics.spoofRiskLabelEn,
                style = MaterialTheme.typography.bodySmall,
                color = if (forensics.isSpoofSuspected) LaserCrimson else NeonEmerald
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "বেগ অমিল (Δv)" else "GPS-PDR Δv",
                value = String.format(Locale.US, "%.2f", forensics.speedMismatchMps),
                unit = "m/s",
                color = CyberCyan,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "উচ্চতা Δh" else "GPS-Baro Δh",
                value = String.format(Locale.US, "%.1f", forensics.altMismatchMeters),
                unit = "m",
                color = ElectricAmber,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "Wi-Fi σ²" else "Wi-Fi RSSI Var",
                value = String.format(Locale.US, "%.2f", forensics.wifiRssiVarianceDb2),
                unit = "dB²",
                color = if (forensics.motionPerturbationDetected) PlasmaMagenta else NeonEmerald,
                modifier = Modifier.weight(1.1f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isBangla) {
                "প্যাসিভ ফ্রেনেল মোশন (${forensics.trackedWifiAps} AP): ${forensics.perturbationLabelBn}"
            } else {
                "Passive Fresnel sensing (${forensics.trackedWifiAps} APs): ${forensics.perturbationLabelEn}"
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}
