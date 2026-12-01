package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.location.GnssSatellitePoint
import com.example.data.location.InertialSlamState
import com.example.data.model.KinematicsData
import com.example.data.physics.PhysicsCalculator
import com.example.data.science.GnssMetrologyState
import com.example.data.sensor.SeismoHvsrResult
import com.example.data.universe.CosmicTelemetrySnapshot
import com.example.data.universe.SpaceWeatherState
import com.example.i18n.AppLanguage
import com.example.i18n.UiStrings
import com.example.ui.components.ArtificialHorizonView
import com.example.ui.components.CosmicMuonDetectorCard
import com.example.ui.components.CosmicUniverseCard
import com.example.ui.components.FuturisticCard
import com.example.ui.components.GForceBallView
import com.example.ui.components.GnssMetrologyCard
import com.example.ui.components.InertialNavSlamCard
import com.example.ui.components.SeismoGeoPhysicsCard
import com.example.ui.components.Sgp4SatelliteCard
import com.example.ui.components.SpeedometerView
import com.example.ui.components.StatChip
import com.example.ui.components.StatsSummaryRow
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.Locale

@Composable
fun KinematicsScreen(
    kinematics: KinematicsData,
    gnssSatellites: List<GnssSatellitePoint>,
    gnssMetrology: GnssMetrologyState,
    cosmicTelemetry: CosmicTelemetrySnapshot,
    spaceWeatherState: SpaceWeatherState,
    slamState: InertialSlamState,
    hvsrState: SeismoHvsrResult,
    utcTickSec: Long,
    baroAltitudeMeters: Float,
    hasCameraPermission: Boolean,
    strings: UiStrings,
    language: AppLanguage,
    hasLocationPermission: Boolean,
    onRequestLocationRefresh: () -> Unit,
    onRefreshSpaceWeather: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    onResetTripStats: () -> Unit,
    onResetSlam: () -> Unit,
    onTareTilt: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBangla = language == AppLanguage.BANGLA

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBlack)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Column {
                Text(
                    text = strings.kinTitle,
                    style = MaterialTheme.typography.displaySmall,
                    color = CyberCyan
                )
                Text(
                    text = strings.kinSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // 1. Live Speedometer Check (GPS + PDR Weinberg Stride Fusion)
        item {
            FuturisticCard(
                title = strings.speedCheckTitle,
                badgeText = kinematics.speedSourceLabel,
                badgeColor = if (kinematics.speedSourceLabel == "GPS") NeonEmerald else CyberCyan,
                borderColor = CyberCyan.copy(alpha = 0.6f)
            ) {
                SpeedometerView(
                    speedMps = kinematics.fusedSpeedMps,
                    sourceLabel = kinematics.speedSourceLabel,
                    isBangla = isBangla,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatChip(
                        label = strings.maxSpeedLabel,
                        value = String.format(Locale.US, "%.1f", kinematics.maxSpeedMps * 3.6f),
                        unit = "km/h",
                        color = ElectricAmber,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = strings.avgSpeedLabel,
                        value = String.format(Locale.US, "%.1f", kinematics.avgSpeedMps * 3.6f),
                        unit = "km/h",
                        color = CyberCyan,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = strings.tripDistanceLabel,
                        value = if (kinematics.totalDistanceMeters >= 1000f) {
                            String.format(Locale.US, "%.2f", kinematics.totalDistanceMeters / 1000f)
                        } else {
                            String.format(Locale.US, "%.0f", kinematics.totalDistanceMeters)
                        },
                        unit = if (kinematics.totalDistanceMeters >= 1000f) "km" else "m",
                        color = NeonEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatChip(
                        label = strings.verticalSpeedLabel,
                        value = String.format(Locale.US, "%+.2f", kinematics.verticalSpeedMps),
                        unit = "m/s",
                        color = PlasmaMagenta,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = strings.strideLengthLabel,
                        value = if (kinematics.hasDetectedStep) String.format(Locale.US, "%.2f", kinematics.strideLengthMeters) else "---",
                        unit = if (kinematics.hasDetectedStep) "m" else "",
                        color = CyberCyan,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = strings.brakingDistLabel,
                        value = String.format(Locale.US, "%.1f", kinematics.stoppingDistanceMeters),
                        unit = "m",
                        color = LaserCrimson,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatChip(
                        label = strings.kineticEnergyLabel,
                        value = String.format(Locale.US, "%.0f", kinematics.kineticEnergyJoules),
                        unit = "J",
                        color = ElectricAmber,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = strings.momentumLabel,
                        value = String.format(Locale.US, "%.0f", kinematics.momentumKgMs),
                        unit = "kg·m/s",
                        color = NeonEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onResetTripStats,
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyberCyan),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("reset_trip_button")
                    ) {
                        Text(strings.resetTripBtn, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // 2. Phone Real Place & Geodetic Position Card
        item {
            FuturisticCard(
                title = strings.placeCardTitle,
                badgeText = if (kinematics.hasGpsFix) "${strings.gpsLockedBadge} (${kinematics.locationProvider})" else strings.gpsSearchingBadge,
                badgeColor = if (kinematics.hasGpsFix) NeonEmerald else ElectricAmber,
                borderColor = if (kinematics.hasGpsFix) NeonEmerald.copy(alpha = 0.6f) else ElectricAmber
            ) {
                if (!kinematics.hasGpsFix) {
                    Text(
                        text = strings.acquiringGpsText,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onRequestLocationRefresh,
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = VoidBlack),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (hasLocationPermission) strings.refreshGpsBtn else strings.grantPermissionBtn,
                            style = MaterialTheme.typography.labelLarge,
                            color = VoidBlack
                        )
                    }
                } else {
                    if (kinematics.placeName.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.Top, modifier = Modifier.weight(1f)) {
                                Icon(
                                    Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = NeonEmerald,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = kinematics.placeName,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = TextPrimary
                                    )
                                    if (kinematics.placeFullAddress.isNotBlank() &&
                                        kinematics.placeFullAddress != kinematics.placeName
                                    ) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = kinematics.placeFullAddress,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                    if (kinematics.placeSource.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (isBangla) {
                                                "উৎস: ${kinematics.placeSource}"
                                            } else {
                                                "Source: ${kinematics.placeSource}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CyberCyan
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onRequestLocationRefresh,
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyberCyan),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("refresh_place_btn")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = strings.refreshGpsBtn, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isBangla) {
                                    "সঠিক এলাকার নাম আনতে ইন্টারনেট সংযোগ প্রয়োজন..."
                                } else {
                                    "Connect internet to resolve exact street & area name..."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = ElectricAmber,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onRequestLocationRefresh,
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyberCyan),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("refresh_place_btn")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = strings.refreshGpsBtn, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatChip(
                            label = strings.latLonLabel,
                            value = String.format(Locale.US, "%.4f°, %.4f°", kinematics.latitude, kinematics.longitude),
                            unit = "",
                            color = CyberCyan,
                            modifier = Modifier.weight(1.4f)
                        )
                        StatChip(
                            label = strings.gpsAccuracyLabel,
                            value = String.format(Locale.US, "±%.1f", kinematics.gpsAccuracyMeters),
                            unit = "m",
                            color = NeonEmerald,
                            modifier = Modifier.weight(0.8f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatChip(
                            label = strings.gpsAltitudeLabel,
                            value = String.format(Locale.US, "%.1f", kinematics.altitudeGpsMeters),
                            unit = "m",
                            color = ElectricAmber,
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = strings.groundSpeedLabel,
                            value = String.format(Locale.US, "%.1f", kinematics.gpsSpeedMps * 3.6f),
                            unit = "km/h",
                            color = PlasmaMagenta,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "DMS: ${PhysicsCalculator.formatDms(kinematics.latitude, true)}  ${PhysicsCalculator.formatDms(kinematics.longitude, false)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                if (kinematics.satellitesInView > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatChip(
                            label = strings.gnssSatellitesLabel,
                            value = "${kinematics.satellitesUsed}/${kinematics.satellitesInView}",
                            unit = "SV",
                            color = NeonEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = strings.gnssCn0Label,
                            value = String.format(Locale.US, "%.1f", kinematics.avgCn0DbHz),
                            unit = "dB-Hz",
                            color = CyberCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (kinematics.gnssConstellations.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = kinematics.gnssConstellations,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatChip(
                            label = strings.gnssL5Label,
                            value = "${kinematics.l5SatelliteCount}",
                            unit = "L5",
                            color = if (kinematics.l5SatelliteCount > 0) NeonEmerald else CyberCyan,
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = strings.gnssMultipathLabel,
                            value = "${kinematics.multipathCount}",
                            unit = "MP",
                            color = if (kinematics.multipathCount > 2) ElectricAmber else NeonEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = strings.gnssClockBiasLabel,
                            value = if (kinematics.gnssClockBiasUncertaintyNs > 0.0) String.format(Locale.US, "%.0f", kinematics.gnssClockBiasUncertaintyNs) else "---",
                            unit = if (kinematics.gnssClockBiasUncertaintyNs > 0.0) "ns" else "",
                            color = PlasmaMagenta,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2b. Atomic Clock Allan Deviation & L1-L5 Ionospheric Plasma Metrology
        item {
            GnssMetrologyCard(
                metrology = gnssMetrology,
                isBangla = isBangla
            )
        }

        // 3. WGS84 Geodetic Physics & Planetary Rotation
        item {
            FuturisticCard(
                title = strings.geodeticTitle,
                badgeText = "SOMIGLIANA WGS84",
                badgeColor = ElectricAmber
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(strings.theoreticalGravityLabel, if (kinematics.hasGpsFix) String.format(Locale.US, "%.4f", kinematics.theoreticalGravityMps2) else "---", if (kinematics.hasGpsFix) "m/s²" else "", CyberCyan, Modifier.weight(1f))
                    StatChip(strings.measuredGravityLabel, if (kinematics.hasMeasuredGravity) String.format(Locale.US, "%.4f", kinematics.measuredGravityMps2) else "---", if (kinematics.hasMeasuredGravity) "m/s²" else "", NeonEmerald, Modifier.weight(1f))
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(strings.gravityAnomalyLabel, if (kinematics.hasGpsFix && kinematics.hasMeasuredGravity) String.format(Locale.US, "%+.1f", kinematics.gravityAnomalyMgals) else "---", if (kinematics.hasGpsFix && kinematics.hasMeasuredGravity) "mGal" else "", ElectricAmber, Modifier.weight(1f))
                    StatChip(strings.earthSpeedLabel, if (kinematics.hasGpsFix) String.format(Locale.US, "%.0f", kinematics.earthTangentialSpeedKmH) else "---", "km/h", NeonEmerald, Modifier.weight(1f))
                    StatChip(strings.coriolisLabel, if (kinematics.hasGpsFix) String.format(Locale.US, "%.1e", kinematics.coriolisParameterF) else "---", "rad/s", PlasmaMagenta, Modifier.weight(1f))
                }
            }
        }

        // 4. 3D Artificial Horizon
        item {
            FuturisticCard(
                title = strings.horizonTitle,
                badgeText = String.format(Locale.US, "%.0f°", kinematics.azimuthYawDeg),
                badgeColor = CyberCyan
            ) {
                ArtificialHorizonView(
                    pitchDeg = kinematics.pitchDeg,
                    rollDeg = kinematics.rollDeg,
                    azimuthDeg = kinematics.azimuthYawDeg,
                    slipX = kinematics.linearAccX,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(strings.azimuthHeadingLabel, String.format(Locale.US, "%05.1f°", kinematics.azimuthYawDeg), "", CyberCyan, Modifier.weight(1f))
                    StatChip(strings.pitchLabel, String.format(Locale.US, "%.1f°", kinematics.pitchDeg), "", ElectricAmber, Modifier.weight(1f))
                    StatChip(strings.rollLabel, String.format(Locale.US, "%.1f°", kinematics.rollDeg), "", NeonEmerald, Modifier.weight(1f))
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatChip(
                        label = strings.surfaceSlopeLabel,
                        value = String.format(Locale.US, "%.2f", kinematics.surfaceSlopeDeg),
                        unit = "°",
                        color = CyberCyan,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = strings.surfaceGradeLabel,
                        value = String.format(Locale.US, "%.1f", kinematics.surfaceGradePercent),
                        unit = "%",
                        color = ElectricAmber,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onTareTilt,
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyberCyan),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("tare_tilt_btn")
                    ) {
                        Text(strings.zeroLevelBtn, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // 5. Dynamic G-Force Reticle
        item {
            FuturisticCard(
                title = strings.gForceTitle,
                badgeText = String.format(Locale.US, "%.2f G", kinematics.gForce),
                badgeColor = when {
                    kinematics.gForce > 1.8f -> LaserCrimson
                    kinematics.gForce > 1.3f -> ElectricAmber
                    else -> NeonEmerald
                }
            ) {
                GForceBallView(
                    accX = kinematics.rawAccX,
                    accY = kinematics.rawAccY,
                    accZ = kinematics.rawAccZ,
                    gForce = kinematics.gForce,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                StatsSummaryRow(stats = kinematics.gForceStats, unit = "G", strings = strings)
            }
        }

        // 6. Inertial Kinematics, Jerk & Steps
        item {
            FuturisticCard(
                title = strings.inertialTitle,
                badgeText = String.format(Locale.US, "%.1f m/s³", kinematics.jerkMag),
                badgeColor = if (kinematics.jerkMag > 15f) LaserCrimson else CyberCyan
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(strings.totalAccLabel, String.format(Locale.US, "%.2f", kinematics.rawAccMag), "m/s²", CyberCyan, Modifier.weight(1f))
                    StatChip(strings.linearAccLabel, String.format(Locale.US, "%.2f", kinematics.linearAccMag), "m/s²", ElectricAmber, Modifier.weight(1f))
                    StatChip(strings.gyroRateLabel, String.format(Locale.US, "%.2f", kinematics.angularVelocityMag), "rad/s", PlasmaMagenta, Modifier.weight(1f))
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(strings.jerkLabel, String.format(Locale.US, "%.2f", kinematics.jerkMag), "m/s³", if (kinematics.jerkMag > 10f) LaserCrimson else TextPrimary, Modifier.weight(1f))
                    StatChip(strings.stepCounterLabel, "${kinematics.sessionSteps}", "", NeonEmerald, Modifier.weight(1f))
                }
            }
        }

        // 7. Seismic Micro-Tremor Analyzer
        item {
            val seismicDesc = if (isBangla) {
                when {
                    kinematics.peakGroundAccPgaG < 0.01f -> "শান্ত মাইক্রো-সিসমিক পটভূমি"
                    kinematics.peakGroundAccPgaG < 0.05f -> "সামান্য কম্পন অনুভূত"
                    kinematics.peakGroundAccPgaG < 0.15f -> "মাঝারি সিসমিক কম্পন"
                    else -> "তীব্র কম্পন সতর্কতা!"
                }
            } else {
                when {
                    kinematics.peakGroundAccPgaG < 0.01f -> "Microseismic Background"
                    kinematics.peakGroundAccPgaG < 0.05f -> "Slight Noticeable Tremor"
                    kinematics.peakGroundAccPgaG < 0.15f -> "Moderate Seismic Vibration"
                    else -> "High Kinetic Shock Hazard"
                }
            }

            FuturisticCard(
                title = strings.seismicTitle,
                badgeText = "MMI ${String.format(Locale.US, "%.1f", kinematics.modifiedMercalliIntensity)}",
                badgeColor = if (kinematics.modifiedMercalliIntensity > 2.5f) LaserCrimson else NeonEmerald
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = String.format(Locale.US, "%.4f g PGA", kinematics.peakGroundAccPgaG),
                            style = MaterialTheme.typography.displayMedium,
                            color = if (kinematics.modifiedMercalliIntensity > 2.5f) LaserCrimson else CyberCyan
                        )
                        Text(text = seismicDesc, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = String.format(Locale.US, "%.2f cm/s²", kinematics.peakGroundAccPgaG * 980.665f),
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricAmber
                        )
                        Text(text = strings.peakGroundAccLabel, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(strings.vibRmsLabel, String.format(Locale.US, "%.3f", kinematics.vibrationRmsMps2), "m/s²", CyberCyan, Modifier.weight(1f))
                    StatChip(strings.vibPeakHzLabel, String.format(Locale.US, "%.1f", kinematics.vibrationPeakHz), "Hz", ElectricAmber, Modifier.weight(1f))
                    StatChip(strings.vibRpmLabel, String.format(Locale.US, "%.0f", kinematics.vibrationRpm), "RPM", NeonEmerald, Modifier.weight(1f))
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(
                        label = strings.vibHarmonicsLabel,
                        value = if (kinematics.vibSecondHarmonicHz > 0f) {
                            String.format(Locale.US, "%.0f / %.0f", kinematics.vibSecondHarmonicHz, kinematics.vibThirdHarmonicHz)
                        } else "---",
                        unit = "Hz",
                        color = PlasmaMagenta,
                        modifier = Modifier.weight(1.3f)
                    )
                    StatChip(
                        label = strings.staLtaLabel,
                        value = String.format(Locale.US, "%.2f×", kinematics.staLtaRatio),
                        unit = if (kinematics.seismicTriggerActive) "TRIG" else "",
                        color = if (kinematics.seismicTriggerActive) LaserCrimson else CyberCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 8. Universe-Level Cosmic & Orbital Space-Time Observatory
        item {
            CosmicUniverseCard(
                kinematics = kinematics,
                satellites = gnssSatellites,
                cosmic = cosmicTelemetry,
                spaceWeather = spaceWeatherState,
                isBangla = isBangla,
                onRefreshSpaceWeather = onRefreshSpaceWeather
            )
        }

        // 9. 3-Axis Nakamura HVSR Geophysics & LCL Cloud Base
        item {
            SeismoGeoPhysicsCard(
                hvsr = hvsrState,
                isBangla = isBangla
            )
        }

        // 10. ZUPT Inertial Odometry & 2D Magnetic Fingerprinting SLAM
        item {
            InertialNavSlamCard(
                slamState = slamState,
                isBangla = isBangla,
                onResetSlam = onResetSlam
            )
        }

        // 11. Offline SGP4 Satellite Pass & RF Doppler Propagator
        item {
            Sgp4SatelliteCard(
                kinematics = kinematics,
                utcTickSec = utcTickSec,
                isBangla = isBangla
            )
        }

        // 12. Dark-Frame CMOS Cosmic-Ray Muon / Ionizing Particle Counter
        item {
            CosmicMuonDetectorCard(
                hasCameraPermission = hasCameraPermission,
                baroAltitudeMeters = baroAltitudeMeters,
                isBangla = isBangla,
                onRequestCameraPermission = onRequestCameraPermission
            )
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
