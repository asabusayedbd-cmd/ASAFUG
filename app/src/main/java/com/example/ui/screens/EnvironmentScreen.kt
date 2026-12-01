package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.calibration.CalibrationState
import com.example.data.model.EnvironmentalData
import com.example.data.model.HardwareSensorInfo
import com.example.data.physics.PhysicsCalculator
import com.example.data.science.NistSuiteResult
import com.example.data.sensor.AcousticsResearchResult
import com.example.data.sensor.SonarEchoResult
import com.example.data.sensor.TrngEntropyResult
import com.example.i18n.AppLanguage
import com.example.i18n.UiStrings
import com.example.ui.components.AcousticsResearchCard
import com.example.ui.components.BiophysicsPpgCard
import com.example.ui.components.CalibrationLabCard
import com.example.ui.components.FuturisticCard
import com.example.ui.components.HardwareMetrologyCard
import com.example.ui.components.OpticalSpectrometerCard
import com.example.ui.components.QuantumNistCard
import com.example.ui.components.StatChip
import com.example.ui.components.StatsSummaryRow
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.Locale

@Composable
fun EnvironmentScreen(
    environmentalData: EnvironmentalData,
    hardwareSensors: List<HardwareSensorInfo>,
    calibrationState: CalibrationState,
    sonarResult: SonarEchoResult,
    trngState: TrngEntropyResult,
    nistResult: NistSuiteResult,
    acousticsResult: AcousticsResearchResult,
    hasCameraPermission: Boolean,
    strings: UiStrings,
    language: AppLanguage,
    onRequestMicPermission: () -> Unit,
    onTareBaroAltitude: () -> Unit,
    onStartMagCalibration: () -> Unit,
    onStartGyroZeroing: () -> Unit,
    onSetSplOffset: (Float) -> Unit,
    onResetCalibration: () -> Unit,
    onTriggerSonarPing: () -> Unit,
    onCaptureAcousticsImpulse: () -> Unit,
    onResetTrng: () -> Unit,
    onRequestCameraPermission: () -> Unit,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.envTitle,
                        style = MaterialTheme.typography.displaySmall,
                        color = CyberCyan
                    )
                    Text(
                        text = strings.envSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = strings.samplingRateBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald
                    )
                }
            }
        }

        // 1. Acoustic SPL & Real-time FFT Spectrum
        item {
            FuturisticCard(
                title = strings.acousticTitle,
                badgeText = if (environmentalData.micPermissionGranted) {
                    String.format(Locale.US, "%.1f dB", environmentalData.soundLevelDb)
                } else {
                    if (isBangla) "অনুমতি প্রয়োজন" else "MIC LOCKED"
                },
                badgeColor = if (environmentalData.micPermissionGranted) CyberCyan else ElectricAmber
            ) {
                if (!environmentalData.micPermissionGranted) {
                    Text(
                        text = strings.acousticDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onRequestMicPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = VoidBlack),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.enableMicBtn, style = MaterialTheme.typography.labelLarge, color = VoidBlack)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = String.format(Locale.US, "%.1f dB SPL", environmentalData.soundLevelDb),
                                style = MaterialTheme.typography.displayMedium,
                                color = CyberCyan
                            )
                            Text(
                                text = strings.acousticDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatChip(
                            label = strings.dbfsLabel,
                            value = String.format(Locale.US, "%.1f", environmentalData.soundDbfs),
                            unit = "dBFS",
                            color = PlasmaMagenta,
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = strings.dominantFreqLabel,
                            value = if (environmentalData.dominantFreqHz > 0f) String.format(Locale.US, "%.1f", environmentalData.dominantFreqHz) else "---",
                            unit = "Hz",
                            color = ElectricAmber,
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = strings.wavelengthLabel,
                            value = if (environmentalData.soundWavelengthM > 0f) String.format(Locale.US, "%.2f", environmentalData.soundWavelengthM) else "---",
                            unit = "m",
                            color = NeonEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    StatsSummaryRow(
                        stats = environmentalData.soundStats,
                        unit = "dB",
                        strings = strings
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onTriggerSonarPing,
                            enabled = !sonarResult.isMeasuring,
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyberCyan),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1.2f).testTag("sonar_ping_btn")
                        ) {
                            Text(
                                text = if (sonarResult.isMeasuring) (if (isBangla) "পিং হচ্ছে..." else "PINGING...") else strings.sonarPingBtn,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        StatChip(
                            label = strings.sonarEchoLabel,
                            value = sonarResult.echoDistanceMeters?.let { String.format(Locale.US, "%.2f", it) } ?: "---",
                            unit = if (sonarResult.echoDistanceMeters != null) "m" else "",
                            color = if (sonarResult.echoDistanceMeters != null) NeonEmerald else TextMuted,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                    if (sonarResult.statusNote.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "c = ${String.format(Locale.US, "%.1f", sonarResult.speedOfSoundMps)} m/s • ${sonarResult.statusNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    val beaconActive = environmentalData.ultrasonicPeakHz > 0f
                    StatChip(
                        label = if (isBangla) "গোপন আল্ট্রাসনিক বিকন স্নিফার (17.5–21.5 kHz)" else "Covert Ultrasonic Sniffer (17.5–21.5 kHz)",
                        value = if (beaconActive) {
                            String.format(Locale.US, "%.0f Hz (+%.1f dB)", environmentalData.ultrasonicPeakHz, environmentalData.ultrasonicSnrDb)
                        } else {
                            if (isBangla) "কোনো গোপন বিকন নেই (পরিষ্কার)" else "Clean (No Beacon)"
                        },
                        unit = "",
                        color = if (beaconActive) LaserCrimson else NeonEmerald,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Pro Sensor Calibration Lab (3D Ellipsoid Mag + Gyro Zero-Bias + SPL Reference)
        item {
            CalibrationLabCard(
                calibrationState = calibrationState,
                isBangla = isBangla,
                strings = strings,
                onStartMagCalibration = onStartMagCalibration,
                onStartGyroZeroing = onStartGyroZeroing,
                onSetSplOffset = onSetSplOffset,
                onResetCalibration = onResetCalibration
            )
        }

        // Quantum Sensor TRNG & CameraX Rolling-Shutter Flicker Meter (100% Offline)
        item {
            HardwareMetrologyCard(
                trngState = trngState,
                hasCameraPermission = hasCameraPermission,
                isBangla = isBangla,
                onResetTrng = onResetTrng,
                onRequestCameraPermission = onRequestCameraPermission
            )
        }

        // Quantum NIST SP 800-22 Statistical Randomness Audit
        item {
            QuantumNistCard(
                nistResult = nistResult,
                isBangla = isBangla
            )
        }

        // Acoustics RT60 Reverberation, Schroeder Decay & Material Tap Resonance
        item {
            AcousticsResearchCard(
                acousticsResult = acousticsResult,
                micGranted = environmentalData.micPermissionGranted,
                isBangla = isBangla,
                onRequestMicPermission = onRequestMicPermission,
                onCaptureImpulse = onCaptureAcousticsImpulse
            )
        }

        // Optical CIE 1931 Spectrometer, Blackbody Kelvin CCT & Beer-Lambert Absorbance
        item {
            OpticalSpectrometerCard(
                hasCameraPermission = hasCameraPermission,
                isBangla = isBangla,
                onRequestCameraPermission = onRequestCameraPermission
            )
        }

        // Biophysics Fingertip Optical PPG Heart Rate & HRV Lab (RMSSD / SDNN / pNN50)
        item {
            BiophysicsPpgCard(
                hasCameraPermission = hasCameraPermission,
                isBangla = isBangla,
                onRequestCameraPermission = onRequestCameraPermission
            )
        }

        // 2. Geomagnetic Field & WMM Comparison
        item {
            FuturisticCard(
                title = strings.magTitle,
                badgeText = if (!environmentalData.hasMagnetometer) {
                    if (isBangla) "সেন্সর নেই" else "NO SENSOR"
                } else if (environmentalData.magneticAnomalyDetected) {
                    strings.magAnomalyAlert
                } else {
                    strings.magNominal
                },
                badgeColor = if (environmentalData.magneticAnomalyDetected) LaserCrimson else NeonEmerald,
                borderColor = if (environmentalData.magneticAnomalyDetected) LaserCrimson else BorderSubtle
            ) {
                if (!environmentalData.hasMagnetometer) {
                    Text(strings.sensorNotInstalled, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = String.format(Locale.US, "%.1f μT", environmentalData.totalMagneticFieldUf),
                                style = MaterialTheme.typography.displayMedium,
                                color = if (environmentalData.magneticAnomalyDetected) LaserCrimson else NeonEmerald
                            )
                            Text(
                                text = if (environmentalData.hasWmmCalibration) {
                                    strings.magExpectedWmm(environmentalData.wmmExpectedFieldUt, environmentalData.magneticDeclinationDeg)
                                } else {
                                    if (isBangla) "WMM প্রত্যাশিত ক্ষেত্র: GPS লোকেশনের অপেক্ষায়" else "WMM Expected: Waiting for GPS fix"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = String.format(Locale.US, "%.1f°", environmentalData.magneticInclinationDeg),
                                style = MaterialTheme.typography.titleLarge,
                                color = CyberCyan
                            )
                            Text(
                                text = strings.magDipLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatChip("B_x", String.format(Locale.US, "%.1f", environmentalData.magX), "μT", CyberCyan, Modifier.weight(1f))
                        StatChip("B_y", String.format(Locale.US, "%.1f", environmentalData.magY), "μT", ElectricAmber, Modifier.weight(1f))
                        StatChip("B_z", String.format(Locale.US, "%.1f", environmentalData.magZ), "μT", PlasmaMagenta, Modifier.weight(1f))
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    StatsSummaryRow(stats = environmentalData.magStats, unit = "μT", strings = strings)
                }
            }
        }

        // 3. Optical Photometry (Light Sensor)
        item {
            val lightClass = PhysicsCalculator.classifyIlluminance(environmentalData.illuminanceLux, isBangla)
            FuturisticCard(
                title = strings.lightTitle,
                badgeText = if (environmentalData.hasLight) lightClass else strings.sensorNotInstalled,
                badgeColor = if (environmentalData.hasLight) ElectricAmber else TextMuted
            ) {
                if (!environmentalData.hasLight) {
                    Text(strings.lightNotAvailable, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = String.format(Locale.US, "%.1f LUX", environmentalData.illuminanceLux),
                                style = MaterialTheme.typography.displayMedium,
                                color = ElectricAmber
                            )
                            Text(
                                text = strings.lightHardwareActive,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatChip(
                            label = strings.evLabel,
                            value = String.format(Locale.US, "%.1f", environmentalData.exposureValueEv),
                            unit = "EV",
                            color = CyberCyan,
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = strings.irradianceLabel,
                            value = String.format(Locale.US, "%.2f", environmentalData.opticalIrradianceWm2),
                            unit = "W/m²",
                            color = NeonEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    StatsSummaryRow(stats = environmentalData.lightStats, unit = "lx", strings = strings)
                }
            }
        }

        // 4. Barometric Pressure (Hardware Real Only)
        item {
            val trendLabel = if (isBangla) environmentalData.weatherTrend.labelBn else environmentalData.weatherTrend.labelEn
            FuturisticCard(
                title = strings.baroTitle,
                badgeText = if (environmentalData.hasBarometer) trendLabel else strings.sensorNotInstalled,
                badgeColor = if (environmentalData.hasBarometer) CyberCyan else TextMuted
            ) {
                if (!environmentalData.hasBarometer) {
                    Text(strings.baroNotAvailable, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = String.format(Locale.US, "%.2f hPa", environmentalData.pressureHpa),
                                style = MaterialTheme.typography.displayMedium,
                                color = CyberCyan
                            )
                            Text(strings.baroHardwareActive, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = String.format(Locale.US, "%.1f m", environmentalData.barometricAltitudeMeters),
                                style = MaterialTheme.typography.titleLarge,
                                color = ElectricAmber
                            )
                            Text(strings.baroAltLabel, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    StatsSummaryRow(stats = environmentalData.pressureStats, unit = "hPa", strings = strings)

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatChip(strings.airDensityLabel, String.format(Locale.US, "%.3f", environmentalData.airDensityKgM3), "kg/m³", TextPrimary, Modifier.weight(1f))
                        StatChip(strings.rmsVarLabel, String.format(Locale.US, "%.2f", environmentalData.pressureStats.rms), "hPa", TextPrimary, Modifier.weight(1f))
                        StatChip(strings.peakToPeakLabel, String.format(Locale.US, "%.2f", environmentalData.pressureStats.peakToPeak), "hPa", TextPrimary, Modifier.weight(1f))
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatChip(
                            label = strings.relAltDeltaLabel,
                            value = if (environmentalData.hasBaroReference) String.format(Locale.US, "%+.2f", environmentalData.relativeAltitudeDeltaM) else "---",
                            unit = if (environmentalData.hasBaroReference) "m" else "",
                            color = NeonEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = strings.qnhSeaLevelLabel,
                            value = if (environmentalData.solvedQnhHpa > 800f) String.format(Locale.US, "%.1f", environmentalData.solvedQnhHpa) else "---",
                            unit = if (environmentalData.solvedQnhHpa > 800f) "hPa" else "",
                            color = ElectricAmber,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = onTareBaroAltitude,
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyberCyan),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("tare_baro_btn")
                        ) {
                            Text(strings.zeroFloorDeltaHBtn, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // 5. Real Proximity, Battery Thermal & Electrical Power Telemetry
        item {
            FuturisticCard(
                title = strings.thermalPowerTitle,
                badgeText = "${environmentalData.batteryPercent}%",
                badgeColor = PlasmaMagenta
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatChip(
                        label = strings.batteryTempLabel,
                        value = String.format(Locale.US, "%.1f", environmentalData.batteryTempCelsius),
                        unit = "°C",
                        color = ElectricAmber,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = strings.batteryVoltageLabel,
                        value = String.format(Locale.US, "%.2f", environmentalData.batteryVoltageV),
                        unit = "V",
                        color = CyberCyan,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = strings.batteryPowerLabel,
                        value = String.format(Locale.US, "%.2f", environmentalData.batteryPowerWatts),
                        unit = "W",
                        color = PlasmaMagenta,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (environmentalData.hasProximity) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val proxText = if (environmentalData.isObjectNear) {
                        if (isBangla) "কাছে (${environmentalData.proximityCm.toInt()} সেমি)" else "NEAR (${environmentalData.proximityCm.toInt()} cm)"
                    } else {
                        if (isBangla) "দূরে (${environmentalData.proximityCm.toInt()} সেমি)" else "FAR (${environmentalData.proximityCm.toInt()} cm)"
                    }
                    StatChip(
                        label = strings.proximityLabel,
                        value = proxText,
                        unit = "",
                        color = if (environmentalData.isObjectNear) LaserCrimson else NeonEmerald,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (environmentalData.hasThermometer || environmentalData.hasHygrometer) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (environmentalData.hasThermometer) {
                            StatChip(strings.ambientTempLabel, String.format(Locale.US, "%.1f", environmentalData.ambientTempCelsius), "°C", ElectricAmber, Modifier.weight(1f))
                        }
                        if (environmentalData.hasHygrometer) {
                            StatChip(strings.humidityLabel, String.format(Locale.US, "%.1f", environmentalData.relativeHumidityPercent), "%", CyberCyan, Modifier.weight(1f))
                            if (environmentalData.hasThermometer) {
                                StatChip(strings.dewPointLabel, String.format(Locale.US, "%.1f", environmentalData.dewPointCelsius), "°C", NeonEmerald, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // 6. Hardware Sensors Audit
        item {
            FuturisticCard(
                title = strings.hardwareAuditTitle,
                badgeText = strings.sensorsPresentBadge(hardwareSensors.count { it.isPresent }),
                badgeColor = NeonEmerald
            ) {
                hardwareSensors.forEach { sensor ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (sensor.isPresent) NeonEmerald else TextMuted)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (isBangla) sensor.typeNameBn else sensor.typeNameEn,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sensor.isPresent) TextPrimary else TextMuted
                                )
                                Text(
                                    text = sensor.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        if (sensor.isPresent) {
                            Text(
                                text = String.format(Locale.US, "%.2f mA", sensor.powerMa),
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricAmber
                            )
                        } else {
                            Text(
                                text = strings.sensorNotInstalled,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
