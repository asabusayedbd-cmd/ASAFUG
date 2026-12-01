package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.sensor.AcousticsResearchResult
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.Locale

@Composable
fun AcousticsResearchCard(
    acousticsResult: AcousticsResearchResult,
    micGranted: Boolean,
    isBangla: Boolean,
    onRequestMicPermission: () -> Unit,
    onCaptureImpulse: () -> Unit
) {
    FuturisticCard(
        title = if (isBangla) {
            "অ্যাকুস্টিক RT60, ট্যাপ অনুরণন ও পদার্থ স্থিতিস্থাপকতা"
        } else {
            "ACOUSTIC RT60 REVERB & MATERIAL TAP LAB"
        },
        badgeText = if (acousticsResult.hasResult) "RT60 ${String.format(Locale.US, "%.2fs", acousticsResult.rt60Seconds)}" else "IMPULSE",
        badgeColor = NeonEmerald
    ) {
        Text(
            text = if (isBangla) acousticsResult.materialHintBn else acousticsResult.materialHintEn,
            style = MaterialTheme.typography.bodySmall,
            color = if (acousticsResult.hasResult) NeonEmerald else TextSecondary
        )

        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                if (!micGranted) onRequestMicPermission() else onCaptureImpulse()
            },
            enabled = !acousticsResult.isMeasuring,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (acousticsResult.isMeasuring) SurfaceElevated else CyberCyan,
                contentColor = if (acousticsResult.isMeasuring) ElectricAmber else VoidBlack
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("acoustics_rt60_btn")
        ) {
            Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = when {
                    !micGranted -> if (isBangla) "মাইক্রোফোন অনুমতি দিন" else "GRANT MICROPHONE"
                    acousticsResult.isMeasuring -> if (isBangla) "২.২ সেকেন্ড ইমপালস মাপা হচ্ছে..." else "CAPTURING 2.2s IMPULSE..."
                    else -> if (isBangla) "ইমপালস ক্যাপচার (RT60 ও ট্যাপ)" else "CAPTURE CLAP / TAP IMPULSE"
                },
                style = MaterialTheme.typography.labelSmall
            )
        }

        if (acousticsResult.hasResult) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip(
                    label = if (isBangla) "রিভার্ব RT60" else "Reverb RT60",
                    value = String.format(Locale.US, "%.2f", acousticsResult.rt60Seconds),
                    unit = "s",
                    color = CyberCyan,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = if (isBangla) "ড্যাম্পিং ζ" else "Damping ζ",
                    value = String.format(Locale.US, "%.4f", acousticsResult.dampingRatioZeta),
                    unit = "",
                    color = ElectricAmber,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = if (isBangla) "অনুরণন f₀" else "Tap Peak",
                    value = String.format(Locale.US, "%.0f", acousticsResult.impulsePeakFreqHz),
                    unit = "Hz",
                    color = NeonEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip(
                    label = if (isBangla) "স্পেকট্রাল সেন্ট্রয়েড" else "Centroid",
                    value = String.format(Locale.US, "%.0f", acousticsResult.spectralCentroidHz),
                    unit = "Hz",
                    color = PlasmaMagenta,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = if (isBangla) "ভিয়েনার ফ্ল্যাটনেস" else "Wiener Flatness",
                    value = String.format(Locale.US, "%.3f", acousticsResult.spectralFlatness),
                    unit = "",
                    color = CyberCyan,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isBangla) {
                    "শ্রোডার ব্যাকওয়ার্ড ইন্টিগ্রেশন দিয়ে ঘরের প্রতিধ্বনি (RT60) এবং কাঠ/ধাতু/দেয়ালের ড্যাম্পিং শনাক্ত করে।"
                } else {
                    "Uses Schroeder backward energy integration & 512-pt FFT to solve room RT60 and surface damping ratio."
                },
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}
