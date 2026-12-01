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
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.data.model.KinematicsData
import com.example.data.universe.Sgp4SatelliteEngine
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.QuantumViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun Sgp4SatelliteCard(
    kinematics: KinematicsData,
    utcTickSec: Long,
    isBangla: Boolean
) {
    val obsLat = if (kinematics.hasGpsFix) kinematics.latitude else 23.75
    val obsLon = if (kinematics.hasGpsFix) kinematics.longitude else 90.39
    val obsAlt = if (kinematics.hasGpsFix) kinematics.altitudeGpsMeters else 15.0

    val passes = remember(obsLat, obsLon, obsAlt, utcTickSec) {
        Sgp4SatelliteEngine.propagateAll(System.currentTimeMillis(), obsLat, obsLon, obsAlt)
    }
    val visibleCount = passes.count { it.isVisibleAboveHorizon }

    FuturisticCard(
        title = if (isBangla) {
            "অফলাইন SGP4 স্যাটেলাইট কক্ষপথ ও ডপলার ট্র্যাকার"
        } else {
            "OFFLINE SGP4 ORBITAL PASS & DOPPLER TRACKER"
        },
        badgeText = "$visibleCount/${passes.size} VISIBLE",
        badgeColor = if (visibleCount > 0) NeonEmerald else QuantumViolet,
        borderColor = QuantumViolet.copy(alpha = 0.55f)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.SatelliteAlt, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isBangla) {
                    "কেপলারীয় + J2 অরবিট প্রোপাগেটর (ইন্টারনেট ছাড়াই ISS, Hubble, NOAA-19, Tiangong-এর Az/El ও RF ডপলার হিসাব)।"
                } else {
                    "Keplerian + J2 secular propagator computing live Az/El, slant range, sub-sat footprint & RF Doppler shift offline."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        passes.forEach { sat ->
            val elColor = if (sat.isVisibleAboveHorizon) NeonEmerald else TextMuted
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceDark)
                    .border(
                        1.dp,
                        if (sat.isVisibleAboveHorizon) NeonEmerald.copy(alpha = 0.55f) else BorderSubtle,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${sat.def.name} (NORAD ${sat.def.noradId})",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = String.format(Locale.US, "Az %03.0f° · El %+.1f°", sat.azimuthDeg, sat.elevationDeg),
                        style = MaterialTheme.typography.labelMedium,
                        color = elColor
                    )
                }
                Text(
                    text = if (isBangla) sat.def.roleBn else sat.def.roleEn,
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "Range: %.0f km • Alt: %.0f km • Doppler: %+.0f Hz (%.3f MHz) • v=%.2f km/s",
                        sat.slantRangeKm,
                        sat.altitudeKm,
                        sat.dopplerShiftHz,
                        sat.def.downlinkMhz,
                        sat.orbitalSpeedKmS
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (sat.isVisibleAboveHorizon) ElectricAmber else PlasmaMagenta.copy(alpha = 0.75f)
                )
            }
        }
    }
}
