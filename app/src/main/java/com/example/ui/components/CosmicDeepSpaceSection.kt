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
import com.example.data.universe.DeepSkySkyPoint
import com.example.data.universe.LunarGeometrySnapshot
import com.example.data.universe.MeteorShowerStatus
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
    deepSkyPoints: List<DeepSkySkyPoint>,
    meteorShower: MeteorShowerStatus?,
    lunarGeometry: LunarGeometrySnapshot,
    skyTargetMatch: SkyTargetMatch?,
    twilight: SolarTwilightSummary?,
    spaceWeather: SpaceWeatherState,
    isBangla: Boolean
) {
    val tzOffsetHours = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 3_600_000.0

    // 1. Live Celestial Aiming Identifier (Matches 30+ Nebulae, Galaxies, Stars & Planets offline)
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
                        text = if (isBangla) "টেলিস্কোপ এইম লক (নেবুলা/গ্যালাক্সি/গ্রহ)" else "CELESTIAL AIM TARGET LOCK (OFFLINE)",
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

    // 2. Solar Twilight, Lunar Perigee/Apogee & Cosmic Frame Velocity
    Spacer(modifier = Modifier.height(10.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatChip(
            label = if (isBangla) "চাঁদের দূরত্ব ও ব্যাস" else "Moon Distance / Size",
            value = String.format(Locale.US, "%,.0f", lunarGeometry.distanceKm),
            unit = String.format(Locale.US, "km (%.1f')", lunarGeometry.angularDiameterArcmin),
            color = TextPrimary,
            modifier = Modifier.weight(1.3f)
        )
        StatChip(
            label = if (isBangla) "জোয়ার ও কক্ষপথ" else "Lunar Orbit / Tide",
            value = if (isBangla) lunarGeometry.phaseRangeLabelBn else lunarGeometry.phaseRangeLabelEn,
            unit = "",
            color = CyberCyan,
            modifier = Modifier.weight(1f)
        )
    }

    if (hasGpsFix && twilight != null) {
        Spacer(modifier = Modifier.height(8.dp))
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

    // 3. Offline Annual Meteor Shower Radiant Tracker
    if (hasGpsFix && meteorShower != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceDark)
                .border(1.dp, NeonEmerald.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBangla) {
                            "উল্কাবৃষ্টি রেডিয়েন্ট: ${meteorShower.nameBn} (${meteorShower.peakDateLabel})"
                        } else {
                            "METEOR RADIANT: ${meteorShower.nameEn} (Peak ${meteorShower.peakDateLabel})"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "Az %.0f° · El %+.0f° • ZHR %d/hr",
                            meteorShower.azimuthDeg,
                            meteorShower.elevationDeg,
                            meteorShower.zhr
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Text(
                    text = String.format(Locale.US, "%.0f/hr", meteorShower.effectiveHourlyRate),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (meteorShower.effectiveHourlyRate > 15f) ElectricAmber else TextMuted
                )
            }
        }
    }

    // 4. Overhead Nebulae, Galaxies & Star Clusters Right Now (Offline)
    if (hasGpsFix && deepSkyPoints.isNotEmpty()) {
        val visibleDeepSky = deepSkyPoints.filter { it.elevationDeg > 5f }.sortedByDescending { it.elevationDeg }.take(5)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (isBangla) "আকাশের ওপরে দৃশ্যমান নেবুলা ও গ্যালাক্সি (অফলাইন)" else "OVERHEAD NEBULAE & GALAXIES RIGHT NOW (OFFLINE)",
            style = MaterialTheme.typography.labelMedium,
            color = PlasmaMagenta
        )
        Spacer(modifier = Modifier.height(6.dp))
        if (visibleDeepSky.isEmpty()) {
            Text(
                text = if (isBangla) "বর্তমান সময়ে প্রধান গভীর-আকাশ বস্তু দিগন্তের নিচে।" else "Major cataloged targets currently near or below horizon.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (pt in visibleDeepSky) {
                    val col = Color(pt.obj.colorHex)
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
                            text = "${pt.obj.code} · ${if (isBangla) pt.obj.nameBn else pt.obj.nameEn}",
                            style = MaterialTheme.typography.labelSmall,
                            color = col,
                            modifier = Modifier.weight(1.3f)
                        )
                        Text(
                            text = String.format(Locale.US, "Az %.0f° · El %.0f°", pt.azimuthDeg, pt.elevationDeg),
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = pt.obj.distanceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }

    // 5. Real Keplerian Planets Above/Near Horizon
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

    // 6. Optional Live Solar Wind Plasma, IMF Bz & NASA JPL Near-Earth Asteroid (only when online)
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
