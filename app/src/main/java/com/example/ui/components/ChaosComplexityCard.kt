package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.science.ChaosComplexityEngine
import com.example.data.science.DiscoveryTargetChannel
import com.example.data.science.TelemetryObservation
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.QuantumViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun ChaosComplexityCard(
    observations: List<TelemetryObservation>,
    hasMagnetometer: Boolean,
    hasBarometer: Boolean,
    isBangla: Boolean
) {
    var selectedChannel by remember {
        mutableStateOf(
            if (hasMagnetometer) DiscoveryTargetChannel.MAGNETIC else DiscoveryTargetChannel.VERTICAL_ACC
        )
    }

    val channelSensorReady = when (selectedChannel) {
        DiscoveryTargetChannel.MAGNETIC -> hasMagnetometer
        DiscoveryTargetChannel.PRESSURE -> hasBarometer
        else -> true
    }

    val res = remember(observations.size, selectedChannel, channelSensorReady) {
        if (!channelSensorReady) {
            null
        } else {
            val series = DoubleArray(observations.size) { idx ->
                val o = observations[idx]
                when (selectedChannel) {
                    DiscoveryTargetChannel.PRESSURE -> o.pressureHpa
                    DiscoveryTargetChannel.MAGNETIC -> o.magUt
                    DiscoveryTargetChannel.VERTICAL_ACC -> o.accMagMps2
                    DiscoveryTargetChannel.THERMAL -> o.batteryTempC
                }
            }
            ChaosComplexityEngine.analyzeSeries(series)
        }
    }

    FuturisticCard(
        title = if (isBangla) {
            "নন-লিনিয়ার ক্যাওস, হার্স্ট সূচক (H) ও নমুনা এন্ট্রপি"
        } else {
            "NONLINEAR CHAOS, HURST EXPONENT & SAMP-EN"
        },
        badgeText = if (res != null) "H=${String.format(Locale.US, "%.2f", res.hurstExponent)}" else "NO SENSOR",
        badgeColor = QuantumViolet
    ) {
        Text(
            text = when {
                res == null -> if (isBangla) "এই ফোনে নির্বাচিত সেন্সরটি নেই (কোনো ডেটা তৈরি করা হয়নি)" else "Selected sensor hardware not installed on this device"
                isBangla -> res.regimeBn
                else -> res.regimeEn
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (res == null) ElectricAmber else NeonEmerald
        )

        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                DiscoveryTargetChannel.MAGNETIC to (if (isBangla) "চৌম্বক" else "Mag"),
                DiscoveryTargetChannel.VERTICAL_ACC to (if (isBangla) "কম্পন" else "Acc"),
                DiscoveryTargetChannel.PRESSURE to (if (isBangla) "বায়ুচাপ" else "Baro")
            ).forEach { (ch, label) ->
                FilterChip(
                    selected = selectedChannel == ch,
                    onClick = { selectedChannel = ch },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = QuantumViolet.copy(alpha = 0.25f),
                        selectedLabelColor = QuantumViolet
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = "Sample Entropy",
                value = res?.let { String.format(Locale.US, "%.3f", it.sampleEntropy) } ?: "---",
                unit = "",
                color = CyberCyan,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = "Hurst R/S (H)",
                value = res?.let { String.format(Locale.US, "%.3f", it.hurstExponent) } ?: "---",
                unit = "",
                color = ElectricAmber,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = "Lyapunov λ₁",
                value = res?.let { String.format(Locale.US, "%+.3f", it.lyapunovProxy) } ?: "---",
                unit = "",
                color = PlasmaMagenta,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = "Hjorth Mobility",
                value = res?.let { String.format(Locale.US, "%.3f", it.hjorthMobility) } ?: "---",
                unit = "",
                color = NeonEmerald,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = "Hjorth Complexity",
                value = res?.let { String.format(Locale.US, "%.3f", it.hjorthComplexity) } ?: "---",
                unit = "",
                color = CyberCyan,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isBangla) {
                "নমুনা বাফার: ${res?.sampleCount ?: 0} ফ্রেম • H>0.5 দীর্ঘ-স্মৃতি প্রবণতা, λ₁>0 ক্যাওটিক বিচ্যুতি নির্দেশ করে।"
            } else {
                "Buffer: ${res?.sampleCount ?: 0} epochs • H>0.5 indicates persistence, λ₁>0 indicates chaotic trajectory divergence."
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
    }
}
