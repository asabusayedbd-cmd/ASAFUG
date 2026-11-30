package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.location.GnssSatellitePoint
import com.example.data.model.KinematicsData
import com.example.data.universe.CosmicTelemetrySnapshot
import com.example.data.universe.DeepSkyCatalogEngine
import com.example.data.universe.DeepSkyCategory
import com.example.data.universe.PlanetaryEphemerisEngine
import com.example.data.universe.SpaceWeatherState
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.QuantumViolet
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Universe-Level Telemetry Card:
 * 1) Live Compass-Stabilized Orbital GNSS + Celestial Sky-Dome Canvas (Real GnssStatus + Ephemeris + ISS)
 * 2) Zero-Internet Astronomical & Tidal Ephemeris (LST, Sun/Moon Az-El, Moon Phase, Tidal Gravity uGal, Sky Aim RA/Dec)
 * 3) Relativistic Space-Time & Eotvos Geophysical Telemetry (GR+SR Time Dilation ns/day, Eotvos mGal, De Broglie)
 * 4) Live ISS Orbital Pass + NOAA SWPC Geomagnetic Kp Index
 */
@Composable
fun CosmicUniverseCard(
    kinematics: KinematicsData,
    satellites: List<GnssSatellitePoint>,
    cosmic: CosmicTelemetrySnapshot,
    spaceWeather: SpaceWeatherState,
    isBangla: Boolean,
    onRefreshSpaceWeather: () -> Unit
) {
    val activeCount = satellites.count { it.usedInFix }
    val utcNow = remember(cosmic.julianDate) { System.currentTimeMillis() }
    val planets = remember(kinematics.hasGpsFix, kinematics.latitude, kinematics.longitude, cosmic.julianDate) {
        if (kinematics.hasGpsFix) {
            PlanetaryEphemerisEngine.computeVisiblePlanets(utcNow, kinematics.latitude, kinematics.longitude)
        } else emptyList()
    }
    val galacticCore = remember(kinematics.hasGpsFix, kinematics.latitude, kinematics.longitude, cosmic.julianDate) {
        if (kinematics.hasGpsFix) {
            PlanetaryEphemerisEngine.computeGalacticCenterHorizontal(utcNow, kinematics.latitude, kinematics.longitude)
        } else null
    }
    val deepSkyPoints = remember(kinematics.hasGpsFix, kinematics.latitude, kinematics.longitude, cosmic.julianDate) {
        if (kinematics.hasGpsFix) {
            DeepSkyCatalogEngine.computeVisibleDeepSky(utcNow, kinematics.latitude, kinematics.longitude)
        } else emptyList()
    }
    val galacticArc = remember(kinematics.hasGpsFix, kinematics.latitude, kinematics.longitude, cosmic.julianDate) {
        if (kinematics.hasGpsFix) {
            DeepSkyCatalogEngine.computeGalacticPlaneArc(utcNow, kinematics.latitude, kinematics.longitude)
        } else emptyList()
    }
    val meteorShower = remember(kinematics.hasGpsFix, kinematics.latitude, kinematics.longitude, cosmic.julianDate) {
        if (kinematics.hasGpsFix) {
            DeepSkyCatalogEngine.computeActiveOrUpcomingMeteorShower(utcNow, kinematics.latitude, kinematics.longitude)
        } else null
    }
    val lunarGeometry = remember(cosmic.julianDate) {
        DeepSkyCatalogEngine.computeLunarGeometry(utcNow)
    }
    val skyTargetMatch = remember(cosmic.skyAimRaHours, cosmic.skyAimDecDeg, planets) {
        if (kinematics.hasGpsFix) {
            DeepSkyCatalogEngine.findClosestDeepSkyOrPlanet(cosmic.skyAimRaHours, cosmic.skyAimDecDeg, planets)
        } else null
    }
    val twilight = remember(kinematics.hasGpsFix, kinematics.latitude, kinematics.longitude, cosmic.julianDate) {
        if (kinematics.hasGpsFix) {
            PlanetaryEphemerisEngine.computeSolarTwilightAndCosmicSpeed(utcNow, kinematics.latitude, kinematics.longitude)
        } else null
    }

    FuturisticCard(
        title = if (isBangla) {
            "কসমিক ও অরবিটাল স্পেস-টাইম অবজারভেটরি"
        } else {
            "COSMIC & ORBITAL SPACE-TIME OBSERVATORY"
        },
        badgeText = if (satellites.isNotEmpty()) "${activeCount}/${satellites.size} ORBIT" else "ASTRO-REL",
        badgeColor = QuantumViolet,
        borderColor = QuantumViolet.copy(alpha = 0.7f)
    ) {
        Text(
            text = if (isBangla) {
                "রিয়েল GNSS স্যাটেলাইট কক্ষপথ স্কাই-ডোম, সূর্য-চাঁদ এফেমেরিস, টাইডাল মাধ্যাকর্ষণ ও আইনস্টাইনিয়ান আপেক্ষিক সময়-প্রসারণ।"
            } else {
                "Live GNSS constellation sky-dome, Sun/Moon ephemeris, tidal gravity, sky-aim RA/Dec, and relativistic time dilation."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 1. Live Orbital Sky-Dome Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.15f)
                .clip(RoundedCornerShape(12.dp))
                .background(DeepSpace)
                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                .padding(8.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = (minOf(size.width, size.height) / 2f) * 0.86f
                val headingRad = Math.toRadians(kinematics.azimuthYawDeg.toDouble())

                // Elevation rings: 0° (horizon), 30°, 60°
                listOf(1.0f, 0.667f, 0.333f).forEachIndexed { idx, frac ->
                    drawCircle(
                        color = if (idx == 0) CyberCyan.copy(alpha = 0.45f) else BorderSubtle,
                        radius = maxR * frac,
                        center = Offset(cx, cy),
                        style = Stroke(width = if (idx == 0) 1.5.dp.toPx() else 1.dp.toPx())
                    )
                }

                // Crosshairs for device forward/lateral orientation
                drawLine(
                    color = BorderSubtle.copy(alpha = 0.7f),
                    start = Offset(cx - maxR, cy),
                    end = Offset(cx + maxR, cy),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = BorderSubtle.copy(alpha = 0.7f),
                    start = Offset(cx, cy - maxR),
                    end = Offset(cx, cy + maxR),
                    strokeWidth = 1.dp.toPx()
                )

                // Helper to project (Azimuth, Elevation) onto rotated sky-dome (North rotates by -heading)
                fun projectSky(azDeg: Float, elDeg: Float): Offset {
                    val elClamped = elDeg.coerceIn(0f, 90f)
                    val r = maxR * ((90f - elClamped) / 90f)
                    val relRad = Math.toRadians(azDeg.toDouble()) - headingRad
                    return Offset(
                        x = cx + (r * sin(relRad)).toFloat(),
                        y = cy - (r * cos(relRad)).toFloat()
                    )
                }

                val paint = android.graphics.Paint().apply {
                    textSize = 10.dp.toPx()
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                }

                // Draw rotating N/E/S/W cardinal labels
                val cardinals = listOf("N" to 0f, "E" to 90f, "S" to 180f, "W" to 270f)
                for ((label, az) in cardinals) {
                    val relRad = Math.toRadians(az.toDouble()) - headingRad
                    val lx = cx + ((maxR + 12.dp.toPx()) * sin(relRad)).toFloat()
                    val ly = cy - ((maxR + 12.dp.toPx()) * cos(relRad)).toFloat() + 4.dp.toPx()
                    paint.color = if (label == "N") 0xFFFFB703.toInt() else 0xFF94A3B8.toInt()
                    drawContext.canvas.nativeCanvas.drawText(label, lx, ly, paint)
                }

                // Plot real GNSS satellites
                for (sat in satellites) {
                    if (sat.elevationDeg < 0f) continue
                    val pt = projectSky(sat.azimuthDeg, sat.elevationDeg)
                    val satColor = when (sat.constellation) {
                        "GPS" -> NeonEmerald
                        "GAL" -> CyberCyan
                        "GLO" -> ElectricAmber
                        "BDS" -> PlasmaMagenta
                        else -> QuantumViolet
                    }
                    if (sat.hasL5) {
                        drawCircle(
                            color = CyberCyan,
                            radius = 7.dp.toPx(),
                            center = pt,
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    }
                    drawCircle(
                        color = if (sat.usedInFix) satColor else satColor.copy(alpha = 0.45f),
                        radius = if (sat.usedInFix) 4.2.dp.toPx() else 2.8.dp.toPx(),
                        center = pt
                    )
                    if (sat.usedInFix) {
                        paint.color = 0xFFE2E8F0.toInt()
                        paint.textSize = 8.dp.toPx()
                        drawContext.canvas.nativeCanvas.drawText(
                            "${sat.constellation.take(1)}${sat.svid}",
                            pt.x,
                            pt.y - 6.dp.toPx(),
                            paint
                        )
                    }
                }

                // Plot Sun when above -5 deg
                if (kinematics.hasGpsFix && cosmic.solarElevationDeg > -5f) {
                    val sunPt = projectSky(cosmic.solarAzimuthDeg, cosmic.solarElevationDeg.coerceAtLeast(0f))
                    drawCircle(color = ElectricAmber.copy(alpha = 0.3f), radius = 11.dp.toPx(), center = sunPt)
                    drawCircle(color = ElectricAmber, radius = 5.5.dp.toPx(), center = sunPt)
                    paint.color = 0xFFFFB703.toInt()
                    paint.textSize = 9.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText("SUN", sunPt.x, sunPt.y - 9.dp.toPx(), paint)
                }

                // Plot Moon when above -5 deg
                if (kinematics.hasGpsFix && cosmic.moonElevationDeg > -5f) {
                    val moonPt = projectSky(cosmic.moonAzimuthDeg, cosmic.moonElevationDeg.coerceAtLeast(0f))
                    drawCircle(color = TextPrimary, radius = 5.dp.toPx(), center = moonPt)
                    paint.color = 0xFFF1F5F9.toInt()
                    paint.textSize = 9.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText("MOON", moonPt.x, moonPt.y - 8.dp.toPx(), paint)
                }

                // Plot live ISS look-angle if online and above -10 deg
                val issAz = spaceWeather.issAzimuthDeg
                val issEl = spaceWeather.issElevationDeg
                if (issAz != null && issEl != null && issEl > -10f) {
                    val issPt = projectSky(issAz, issEl.coerceAtLeast(0f))
                    drawCircle(
                        color = LaserCrimson,
                        radius = 9.dp.toPx(),
                        center = issPt,
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                    drawCircle(color = CyberCyan, radius = 3.5.dp.toPx(), center = issPt)
                    paint.color = 0xFFFF2A6D.toInt()
                    paint.textSize = 9.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText("ISS", issPt.x, issPt.y - 11.dp.toPx(), paint)
                }

                // Plot Galactic Core (Sgr A*) when above horizon
                if (galacticCore != null && galacticCore.second > 0f) {
                    val sgrPt = projectSky(galacticCore.first, galacticCore.second)
                    drawCircle(color = QuantumViolet.copy(alpha = 0.35f), radius = 10.dp.toPx(), center = sgrPt)
                    drawCircle(color = QuantumViolet, radius = 3.5.dp.toPx(), center = sgrPt)
                    paint.color = 0xFFC4B5FD.toInt()
                    paint.textSize = 8.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText("SgrA*", sgrPt.x, sgrPt.y - 8.dp.toPx(), paint)
                }

                // Plot visible Solar System planets
                for (p in planets) {
                    if (p.elevationDeg < 0f) continue
                    val pt = projectSky(p.azimuthDeg, p.elevationDeg)
                    val col = Color(p.colorHex)
                    drawCircle(color = col.copy(alpha = 0.3f), radius = 8.dp.toPx(), center = pt)
                    drawCircle(color = col, radius = 4.dp.toPx(), center = pt)
                    paint.color = (p.colorHex or 0xFF000000L).toInt()
                    paint.textSize = 8.5.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText(p.shortCode, pt.x, pt.y - 7.dp.toPx(), paint)
                }

                // Plot Milky Way Galactic Plane Arc (b = 0 deg) above horizon
                if (galacticArc.isNotEmpty()) {
                    var prevPt: Offset? = null
                    for (gp in galacticArc) {
                        if (gp.elevationDeg >= 0f) {
                            val pt = projectSky(gp.azimuthDeg, gp.elevationDeg)
                            drawCircle(color = QuantumViolet.copy(alpha = 0.45f), radius = 2.dp.toPx(), center = pt)
                            prevPt?.let { p0 ->
                                drawLine(
                                    color = QuantumViolet.copy(alpha = 0.35f),
                                    start = p0,
                                    end = pt,
                                    strokeWidth = 1.5.dp.toPx()
                                )
                            }
                            prevPt = pt
                        } else {
                            prevPt = null
                        }
                    }
                }

                // Plot Bright Nebulae, Galaxies & Star Clusters above 5 deg
                for (ds in deepSkyPoints) {
                    if (ds.elevationDeg < 5f || ds.obj.category == DeepSkyCategory.STAR) continue
                    val pt = projectSky(ds.azimuthDeg, ds.elevationDeg)
                    val col = Color(ds.obj.colorHex)
                    drawCircle(
                        color = col.copy(alpha = 0.7f),
                        radius = 4.5.dp.toPx(),
                        center = pt,
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                    paint.color = (ds.obj.colorHex or 0xFF000000L).toInt()
                    paint.textSize = 7.5.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText(ds.obj.code, pt.x, pt.y - 6.dp.toPx(), paint)
                }
            }

            if (satellites.isEmpty()) {
                Text(
                    text = if (isBangla) {
                        "খোলা আকাশের নিচে GPS চালু করলে লাইভ স্যাটেলাইট কক্ষপথ দেখাবে"
                    } else {
                        "Go outdoors with GPS enabled to plot live orbital satellites"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isBangla) {
                "সবুজ=GPS  সায়ান=Galileo  হলুদ=GLONASS  বেগুনি=BeiDou  রিং=L5"
            } else {
                "Green=GPS  Cyan=Galileo  Amber=GLONASS  Magenta=BeiDou  Ring=L5 Dual-Freq"
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 2. Zero-Internet Solar, Lunar & Sky-Aim Ephemeris
        Text(
            text = if (isBangla) "অ্যাস্ট্রোনমিক্যাল ও টাইডাল এফেমেরিস" else "ASTRONOMICAL & TIDAL EPHEMERIS",
            style = MaterialTheme.typography.labelMedium,
            color = CyberCyan
        )
        Spacer(modifier = Modifier.height(6.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "সূর্যের উচ্চতা" else "Sun Alt / Az",
                value = if (kinematics.hasGpsFix) {
                    String.format(Locale.US, "%+.1f° / %.0f°", cosmic.solarElevationDeg, cosmic.solarAzimuthDeg)
                } else "---",
                unit = "",
                color = ElectricAmber,
                modifier = Modifier.weight(1.2f)
            )
            StatChip(
                label = if (isBangla) "স্থানীয় নক্ষত্র সময় (LST)" else "Local Sidereal (LST)",
                value = if (kinematics.hasGpsFix) formatHoursHm(cosmic.localSiderealTimeHours) else "---",
                unit = "",
                color = CyberCyan,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "চাঁদের দশা" else "Moon Illumination",
                value = String.format(Locale.US, "%.0f%%", cosmic.moonPhasePercent),
                unit = if (isBangla) cosmic.moonPhaseNameBn else cosmic.moonPhaseNameEn,
                color = TextPrimary,
                modifier = Modifier.weight(1.3f)
            )
            StatChip(
                label = if (isBangla) "টাইডাল মাধ্যাকর্ষণ" else "Tidal Gravity Δg",
                value = if (kinematics.hasGpsFix) String.format(Locale.US, "%+.0f", cosmic.tidalGravityMicroGal) else "---",
                unit = if (kinematics.hasGpsFix) "μGal" else "",
                color = QuantumViolet,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "ফোন-এইম আকাশ RA" else "Sky-Aim RA",
                value = if (kinematics.hasGpsFix) formatHoursHm(cosmic.skyAimRaHours) else "---",
                unit = "",
                color = NeonEmerald,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "ফোন-এইম Dec" else "Sky-Aim Dec",
                value = if (kinematics.hasGpsFix) String.format(Locale.US, "%+.1f", cosmic.skyAimDecDeg) else "---",
                unit = if (kinematics.hasGpsFix) "°" else "",
                color = NeonEmerald,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "সৌর ধ্রুবক" else "Solar Flux",
                value = String.format(Locale.US, "%.0f", cosmic.solarExoatmosphericWm2),
                unit = "W/m²",
                color = ElectricAmber,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 3. Relativistic Space-Time & Eotvos Geophysical Telemetry
        Text(
            text = if (isBangla) "আইনস্টাইন আপেক্ষিকতা ও ইয়টভোস বলবিদ্যা" else "RELATIVISTIC SPACE-TIME & EÖTVÖS",
            style = MaterialTheme.typography.labelMedium,
            color = PlasmaMagenta
        )
        Spacer(modifier = Modifier.height(6.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "GR উচ্চতা সময় প্রসারণ" else "GR Grav Time",
                value = if (kinematics.hasGpsFix) String.format(Locale.US, "%+.3f", cosmic.gravitationalTimeDilationNsDay) else "---",
                unit = if (kinematics.hasGpsFix) "ns/d" else "",
                color = CyberCyan,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "SR বেগ সময় সংকোচন" else "SR Vel Time",
                value = if (kinematics.hasGpsFix) String.format(Locale.US, "%+.3f", cosmic.velocityTimeDilationNsDay) else "---",
                unit = if (kinematics.hasGpsFix) "ns/d" else "",
                color = PlasmaMagenta,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "ইয়টভোস Δg" else "Eötvös Δg",
                value = if (kinematics.hasGpsFix) String.format(Locale.US, "%+.2f", cosmic.eotvosGravityDeltaMgal) else "---",
                unit = if (kinematics.hasGpsFix) "mGal" else "",
                color = NeonEmerald,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 4. Live ISS Orbital Pass & NOAA SWPC Space Weather Kp Index
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isBangla) "ISS স্পেস স্টেশন ও NOAA সৌরঝড় (Kp)" else "LIVE ISS PASS & NOAA SPACE WEATHER",
                style = MaterialTheme.typography.labelMedium,
                color = NeonEmerald,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onRefreshSpaceWeather,
                enabled = !spaceWeather.isLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SurfaceElevated,
                    contentColor = CyberCyan
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("refresh_space_weather_btn")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (spaceWeather.isLoading) "..." else if (isBangla) "লাইভ সিঙ্ক" else "SYNC LIVE",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        when {
            spaceWeather.statusNote == "OFFLINE_NO_NETWORK" -> {
                Text(
                    text = if (isBangla) {
                        "অফলাইন: ISS কক্ষপথ ও NOAA সৌরঝড় Kp তথ্য আনতে ইন্টারনেট সংযোগ নেই (কোনো অনুমানকৃত ডেটা দেখানো হয়নি)।"
                    } else {
                        "OFFLINE_NO_NETWORK: Internet required for live ISS orbit & NOAA SWPC Kp feed (no fake data generated)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ElectricAmber
                )
            }
            spaceWeather.isOnlineData -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(
                        label = if (isBangla) "NOAA Kp সূচক" else "NOAA Kp Index",
                        value = spaceWeather.kpIndex?.let { String.format(Locale.US, "%.1f", it) } ?: "---",
                        unit = spaceWeather.stormLevel,
                        color = if ((spaceWeather.kpIndex ?: 0f) >= 5f) LaserCrimson else NeonEmerald,
                        modifier = Modifier.weight(1.2f)
                    )
                    StatChip(
                        label = if (isBangla) "ISS স্ল্যান্ট দূরত্ব" else "ISS Slant Range",
                        value = spaceWeather.issSlantRangeKm?.let { String.format(Locale.US, "%.0f", it) } ?: "---",
                        unit = if (spaceWeather.issSlantRangeKm != null) "km" else "",
                        color = CyberCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(
                        label = "ISS Az / El",
                        value = if (spaceWeather.issAzimuthDeg != null && spaceWeather.issElevationDeg != null) {
                            String.format(Locale.US, "%.0f° / %+.0f°", spaceWeather.issAzimuthDeg, spaceWeather.issElevationDeg)
                        } else "---",
                        unit = "",
                        color = if ((spaceWeather.issElevationDeg ?: -90f) > 0f) NeonEmerald else TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = if (isBangla) "ISS বেগ ও উচ্চতা" else "ISS Speed / Alt",
                        value = spaceWeather.issVelocityKmh?.let { String.format(Locale.US, "%.0f", it) } ?: "---",
                        unit = spaceWeather.issAltitudeKm?.let { String.format(Locale.US, "km/h @ %.0fkm", it) } ?: "",
                        color = ElectricAmber,
                        modifier = Modifier.weight(1.3f)
                    )
                }
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Public, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isBangla) {
                            "ISS লাইভ অবস্থান ও NOAA সৌরঝড় দেখতে SYNC LIVE চাপুন।"
                        } else {
                            "Tap SYNC LIVE to fetch live ISS, NOAA solar wind/Kp & NASA JPL asteroids."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }

        CosmicDeepSpaceSection(
            hasGpsFix = kinematics.hasGpsFix,
            planets = planets,
            deepSkyPoints = deepSkyPoints,
            meteorShower = meteorShower,
            lunarGeometry = lunarGeometry,
            skyTargetMatch = skyTargetMatch,
            twilight = twilight,
            spaceWeather = spaceWeather,
            isBangla = isBangla
        )
    }
}

private fun formatHoursHm(hours: Double): String {
    val norm = ((hours % 24.0) + 24.0) % 24.0
    val h = norm.toInt()
    val m = ((norm - h) * 60.0).toInt().coerceIn(0, 59)
    return String.format(Locale.US, "%02dh %02dm", h, m)
}
