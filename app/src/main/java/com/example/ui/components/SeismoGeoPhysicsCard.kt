package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.sensor.SeismoHvsrResult
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun SeismoGeoPhysicsCard(
    hvsr: SeismoHvsrResult,
    isBangla: Boolean
) {
    FuturisticCard(
        title = if (isBangla) {
            "নাকামুরা HVSR ভূ-অনুরণন ও মেঘ-ভিত্তি উচ্চতা (LCL)"
        } else {
            "NAKAMURA 3-AXIS HVSR & METEO CLOUD BASE"
        },
        badgeText = if (hvsr.predominantFreqHz > 0f) "f₀ ${String.format(Locale.US, "%.1fHz", hvsr.predominantFreqHz)}" else "GEOPHYSICS",
        badgeColor = ElectricAmber
    ) {
        Text(
            text = if (isBangla) hvsr.groundClassBn else hvsr.groundClassEn,
            style = MaterialTheme.typography.bodySmall,
            color = NeonEmerald
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "সাইট কম্পাঙ্ক f₀" else "Site f₀",
                value = if (hvsr.predominantFreqHz > 0f) String.format(Locale.US, "%.1f", hvsr.predominantFreqHz) else "---",
                unit = "Hz",
                color = CyberCyan,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "বিবর্ধন A₀ (H/V)" else "H/V Gain A₀",
                value = String.format(Locale.US, "%.2f", hvsr.hvsrAmplificationA0),
                unit = "×",
                color = ElectricAmber,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "H / V অনুপাত" else "Pol Ratio",
                value = String.format(Locale.US, "%.2f", hvsr.polarizationRatio),
                unit = "",
                color = PlasmaMagenta,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "মেঘের উচ্চতা (LCL)" else "LCL Cloud Base",
                value = if (hvsr.lclCloudBaseMeters > 0f) String.format(Locale.US, "%.0f", hvsr.lclCloudBaseMeters) else "N/A",
                unit = if (hvsr.lclCloudBaseMeters > 0f) "m" else "",
                color = NeonEmerald,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "বায়ুমণ্ডল স্থিতি" else "Atmosphere",
                value = hvsr.convectiveInstabilityProxy.take(15),
                unit = "",
                color = CyberCyan,
                modifier = Modifier.weight(1.3f)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isBangla) {
                "৩-অক্ষের FFT দিয়ে অনুভূমিক ও উল্লম্ব কম্পন (H/V) এবং থার্মো-হাইগ্রোমিটার থেকে LCL মেঘ-উচ্চতা গণনা।"
            } else {
                "3-axis accelerometer FFT H/V spectral ratio + Espy psychrometric Lifted Condensation Level altitude."
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}
