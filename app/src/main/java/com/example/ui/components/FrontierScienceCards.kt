package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.data.science.DiscoveryTargetChannel
import com.example.data.science.GnssMetrologyState
import com.example.data.science.SindyDiscoveryResult
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.Locale

@Composable
fun GnssMetrologyCard(
    metrology: GnssMetrologyState,
    isBangla: Boolean
) {
    fun fmtSci(v: Double?): String = if (v == null || v <= 0.0) "---" else String.format(Locale.US, "%.2e", v)

    FuturisticCard(
        title = if (isBangla) {
            "পারমাণবিক ঘড়ি Allan বিচ্যুতি ও L1–L5 আয়নোস্ফিয়ার"
        } else {
            "ATOMIC CLOCK ALLAN DEV σy(τ) & L1-L5 PLASMA"
        },
        badgeText = if (metrology.ionoAnomalyDetected) "IONO SURGE" else metrology.noiseRegimeLabel,
        badgeColor = if (metrology.ionoAnomalyDetected) LaserCrimson else CyberCyan,
        borderColor = if (metrology.ionoAnomalyDetected) LaserCrimson else BorderSubtle
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.SatelliteAlt, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isBangla) {
                    "ফোনের কোয়ার্টজ TCXO বনাম GNSS পারমাণবিক ঘড়ি (ppb) এবং L1–L5 ডিসপার্সিভ প্লাজমা (STEC) পরিমাপ:"
                } else {
                    "Phone quartz TCXO vs GNSS atomic clock Allan variance & geometry-free L1–L5 dispersive ionospheric plasma:"
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = "σy (τ=1s)",
                value = fmtSci(metrology.allanDev1s),
                unit = "",
                color = CyberCyan,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = "σy (τ=4s)",
                value = fmtSci(metrology.allanDev4s),
                unit = "",
                color = NeonEmerald,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = "σy (τ=16s)",
                value = fmtSci(metrology.allanDev16s),
                unit = "",
                color = PlasmaMagenta,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "ঘড়ি প্রবাহ" else "Clock Drift",
                value = String.format(Locale.US, "%.1f", metrology.fractionalFreqPpb),
                unit = "ppb",
                color = ElectricAmber,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "L1-L5 জোড়া" else "L1-L5 Pairs",
                value = "${metrology.dualFreqL1L5Pairs}",
                unit = "sat",
                color = if (metrology.dualFreqL1L5Pairs > 0) NeonEmerald else TextMuted,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = "dSTEC / dt",
                value = String.format(Locale.US, "%+.3f", metrology.stecRateTecuPerSec),
                unit = "TECU/s",
                color = if (metrology.ionoAnomalyDetected) LaserCrimson else CyberCyan,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isBangla) {
                "নমুনা যুগ (Epochs): ${metrology.sampleCount} • ঘড়ি ড্রিফট: ${String.format(Locale.US, "%.2f", metrology.clockDriftNsPerSec)} ns/s"
            } else {
                "Epochs collected: ${metrology.sampleCount} • Raw drift: ${String.format(Locale.US, "%.2f", metrology.clockDriftNsPerSec)} ns/s"
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
    }
}

@Composable
fun SindyDiscoveryLabCard(
    sindyResult: SindyDiscoveryResult,
    bufferedSamples: Int,
    hasMagnetometer: Boolean,
    hasBarometer: Boolean,
    isBangla: Boolean,
    onRunDiscovery: (DiscoveryTargetChannel) -> Unit,
    onClearBuffer: () -> Unit
) {
    var selectedChannel by remember {
        mutableStateOf(
            if (hasMagnetometer) sindyResult.targetChannel else DiscoveryTargetChannel.VERTICAL_ACC
        )
    }
    val channelSensorReady = when (selectedChannel) {
        DiscoveryTargetChannel.MAGNETIC -> hasMagnetometer
        DiscoveryTargetChannel.PRESSURE -> hasBarometer
        else -> true
    }

    FuturisticCard(
        title = if (isBangla) {
            "অফলাইন সমীকরণ আবিষ্কার ল্যাব (SINDy ODE)"
        } else {
            "OFFLINE EQUATION DISCOVERY (SINDy + BIFURCATION)"
        },
        badgeText = if (sindyResult.criticalSlowingWarning) "PHASE ALERT" else "R²=${String.format(Locale.US, "%.2f", sindyResult.rSquared)}",
        badgeColor = if (sindyResult.criticalSlowingWarning) LaserCrimson else NeonEmerald,
        borderColor = if (sindyResult.criticalSlowingWarning) LaserCrimson else BorderSubtle
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Science, contentDescription = null, tint = PlasmaMagenta, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isBangla) {
                    "রিয়েল সেন্সর স্ট্রিম থেকে স্বয়ংক্রিয়ভাবে পদার্থবিজ্ঞানের ডিফারেন্সিয়াল সমীকরণ (dx/dt) ও ফেজ-পরিবর্তন (AR-1) বের করে:"
                } else {
                    "Discovers sparse differential equations (STLSQ) & critical-slowing-down phase transitions from your live hardware ring buffer:"
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DiscoveryTargetChannel.entries.forEach { ch ->
                FilterChip(
                    selected = selectedChannel == ch,
                    onClick = { selectedChannel = ch },
                    label = { Text(if (isBangla) ch.labelBn else ch.labelEn, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PlasmaMagenta.copy(alpha = 0.22f),
                        selectedLabelColor = PlasmaMagenta
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onRunDiscovery(selectedChannel) },
                enabled = channelSensorReady,
                colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = VoidBlack),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("run_sindy_discovery_btn")
            ) {
                Icon(Icons.Default.AutoGraph, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        !channelSensorReady -> if (isBangla) "সেন্সর অনুপস্থিত" else "NO HARDWARE SENSOR"
                        isBangla -> "সমীকরণ খুঁজুন ($bufferedSamples)"
                        else -> "DISCOVER LAW ($bufferedSamples frames)"
                    },
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Button(
                onClick = onClearBuffer,
                colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark, contentColor = ElectricAmber),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(if (isBangla) "রিসেট" else "Reset", style = MaterialTheme.typography.labelSmall)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceDark)
                .border(1.dp, CyberCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                .padding(10.dp)
        ) {
            Column {
                Text(
                    text = if (isBangla) "আবিষ্কৃত সমীকরণ:" else "DISCOVERED DYNAMICS LAW:",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = sindyResult.discoveredEquation,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = "AR(1) Slow",
                value = String.format(Locale.US, "%.2f", sindyResult.ar1Autocorr),
                unit = "",
                color = if (sindyResult.ar1Autocorr > 0.85) LaserCrimson else NeonEmerald,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = "Var Ratio",
                value = String.format(Locale.US, "%.2fx", sindyResult.varianceRatio),
                unit = "",
                color = ElectricAmber,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = "Admittance Y",
                value = String.format(Locale.US, "%.3f", sindyResult.airGroundAdmittance),
                unit = "mm/s²·Pa",
                color = CyberCyan,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${sindyResult.sourceRegime} • R² = ${String.format(Locale.US, "%.4f", sindyResult.rSquared)} • n=${sindyResult.sampleCount}",
            style = MaterialTheme.typography.labelSmall,
            color = if (sindyResult.criticalSlowingWarning) LaserCrimson else TextMuted
        )
    }
}
