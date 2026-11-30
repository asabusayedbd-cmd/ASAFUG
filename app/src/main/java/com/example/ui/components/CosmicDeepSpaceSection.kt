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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.universe.PlanetSkyPosition
import com.example.data.universe.SkyTargetMatch
import com.example.data.universe.SolarTwilightSummary
import com.example.data.universe.SpaceWeatherState
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.QuantumViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import java.util.TimeZone

@Composable
fun CosmicDeepSpaceSection(
    hasGpsFix: Boolean,
    planets: List<PlanetSkyPosition>,
    skyTargetMatch: SkyTargetMatch?,
    twilight: SolarTwilightSummary?,
    spaceWeather: SpaceWeatherState,
    isBangla: Boolean
) {
    val tzOffsetHours = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 3_600_000.0

    // 1. Live Celestial Aiming Identifier (Where the phone is pointing right now)
    if (hasGpsFix && skyTargetMatch != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceDark)
                .border(1.dp, QuantumViolet.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBangla) "টেলিস্কোপ এইম লক (আকাশে ফোন দিক)" else "CELESTIAL AIM TARGET LOCK",
                        style = MaterialTheme.typography.labelSmall,
                        color = QuantumViolet
                    )
                    Text(
                        text = if (isBangla) skyTargetMatch.nameBn else skyTargetMatch.nameEn,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = skyTargetMatch.typeEn,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Text(
                    text = String.format(Locale.US, "Δ %.1f°", skyTargetMatch.angularSeparationDeg),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (skyTargetMatch.angularSeparationDeg < 15f) NeonEmerald else CyberCyan
                )
            }
        }
    }

    // 2. Solar Twilight & Cosmic Frame Velocity
    if (hasGpsFix && twilight != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (isBangla) "সৌর-জাগতিক বেগ ও সূর্যোদয়/সূর্যাস্ত" else "SOLAR TWILIGHT & COSMIC FRAME VELOCITY",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricAmber
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "সূর্যোদয় / সূর্যাস্ত" else "Sunrise / Sunset",
                value = "${formatLocalHour(twilight.sunriseUtcHours, tzOffsetHours)} / ${formatLocalHour(twilight.sunsetUtcHours, tzOffsetHours)}",
                unit = "",
                color = ElectricAmber,
                modifier = Modifier.weight(1.3f)
            )
            StatChip(
                label = if (isBangla) "দিনের দৈর্ঘ্য" else "Daylight",
                value = String.format(Locale.US, "%.1f", twilight.daylightHours),
                unit = "hr",
                color = CyberCyan,
                modifier = Modifier.weight(0.8f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "সূর্য আলো সময়" else "Sun Light Time",
                value = String.format(Locale.US, "%.2f", twilight.sunLightTravelMinutes),
                unit = "min",
                color = ElectricAmber,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "সূর্য-কক্ষ বেগ" else "Earth Orbit v",
                value = String.format(Locale.US, "%.2f", twilight.earthSolarOrbitalSpeedKmS),
                unit = "km/s",
                color = NeonEmerald,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "মহাজাগতিক CMB বেগ" else "CMB Cosmic v",
                value = String.format(Locale.US, "%.1f", twilight.cosmicCmbSpeedKmS),
                unit = "km/s",
                color = PlasmaMagenta,
                modifier = Modifier.weight(1f)
            )
        }
    }

    // 3. Real Keplerian Planets Above/Near Horizon
    if (hasGpsFix && planets.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (isBangla) "সৌরজগতের গ্রহসমূহের রিয়েল অবস্থান (J2000)" else "REAL-TIME SOLAR SYSTEM PLANETS (J2000)",
            style = MaterialTheme.typography.labelMedium,
            color = CyberCyan
        )
        Spacer(modifier = Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (p in planets) {
                val above = p.elevationDeg > 0f
                val pColor = Color(p.colorHex)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isBangla) "${p.shortCode} · ${p.nameBn}" else "${p.shortCode} · ${p.nameEn}",
                        style = MaterialTheme.typography.labelSmall,
                        color = pColor,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = String.format(Locale.US, "Az %.0f° · El %+.0f°", p.azimuthDeg, p.elevationDeg),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (above) NeonEmerald else TextMuted,
                        modifier = Modifier.weight(1.2f)
                    )
                    Text(
                        text = String.format(Locale.US, "%.2f AU (%.1fm)", p.distanceAu, p.lightTimeMinutes),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }

    // 4. Live Solar Wind Plasma, IMF Bz & NASA JPL Near-Earth Asteroid
    if (spaceWeather.isOnlineData) {
        if (spaceWeather.solarWindSpeedKmS != null || spaceWeather.imfBzNt != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip(
                    label = if (isBangla) "সৌর বায়ু বেগ" else "Solar Wind",
                    value = spaceWeather.solarWindSpeedKmS?.let { String.format(Locale.US, "%.0f", it) } ?: "---",
                    unit = if (spaceWeather.solarWindSpeedKmS != null) "km/s" else "",
                    color = ElectricAmber,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = if (isBangla) "প্রোটন ঘনত্ব" else "Proton Density",
                    value = spaceWeather.solarWindDensityPcm3?.let { String.format(Locale.US, "%.1f", it) } ?: "---",
                    unit = if (spaceWeather.solarWindDensityPcm3 != null) "p/cm³" else "",
                    color = CyberCyan,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "IMF Bz",
                    value = spaceWeather.imfBzNt?.let { String.format(Locale.US, "%+.1f", it) } ?: "---",
                    unit = if (spaceWeather.imfBzNt != null) "nT" else "",
                    color = if ((spaceWeather.imfBzNt ?: 0f) < -5f) LaserCrimson else NeonEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        spaceWeather.closestAsteroid?.let { neo ->
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceDark)
                    .border(1.dp, LaserCrimson.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Column {
                    Text(
                        text = if (isBangla) {
                            "NASA JPL নিকটতম গ্রহাণু: ${neo.designation}"
                        } else {
                            "NASA JPL NEAR-EARTH ASTEROID: ${neo.designation}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = LaserCrimson
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "Miss: %.2f LD (%.0f km) • Speed: %.1f km/s • %s",
                            neo.missDistanceLunarDistances,
                            neo.missDistanceKm,
                            neo.relativeVelocityKmS,
                            neo.closeApproachTimeUtc
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

private fun formatLocalHour(utcHours: Double?, offsetHours: Double): String {
    if (utcHours == null) return "--:--"
    val local = ((utcHours + offsetHours) % 24.0 + 24.0) % 24.0
    val h = local.toInt()
    val m = ((local - h) * 60.0).toInt().coerceIn(0, 59)
    return String.format(Locale.US, "%02d:%02d", h, m)
}
