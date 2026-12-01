package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.EnvironmentalData
import com.example.data.model.KinematicsData
import com.example.data.science.DiscoveryTargetChannel
import com.example.data.science.SindyDiscoveryResult
import com.example.data.science.TelemetryObservation
import com.example.data.telemetry.BlackBoxState
import com.example.i18n.AppLanguage
import com.example.i18n.UiStrings
import com.example.ui.components.ChaosComplexityCard
import com.example.ui.components.FuturisticCard
import com.example.ui.components.OscilloscopeGraph
import com.example.ui.components.SindyDiscoveryLabCard
import com.example.ui.components.StatChip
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
fun TelemetryScreen(
    telemetryStream: List<FloatArray>,
    environmentalData: EnvironmentalData,
    kinematics: KinematicsData,
    blackBoxState: BlackBoxState,
    sindyResult: SindyDiscoveryResult,
    discoveryObservations: List<TelemetryObservation>,
    discoveryBufferSize: Int,
    language: AppLanguage,
    strings: UiStrings,
    onToggleBlackBox: () -> Unit,
    onClearBlackBox: () -> Unit,
    onGetSealedCsv: () -> String,
    onGetGpx: () -> String,
    onRunSindyDiscovery: (DiscoveryTargetChannel) -> Unit,
    onClearSindyBuffer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isBangla = language == AppLanguage.BANGLA
    var isFrozen by remember { mutableStateOf(false) }
    var frozenBuffer by remember { mutableStateOf<List<FloatArray>>(emptyList()) }

    var showAcc by remember { mutableStateOf(true) }
    var showGyro by remember { mutableStateOf(true) }
    var showMag by remember { mutableStateOf(true) }
    var showCh4 by remember { mutableStateOf(false) }

    val activeStream = if (isFrozen) frozenBuffer else telemetryStream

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
                    text = strings.telTitle,
                    style = MaterialTheme.typography.displaySmall,
                    color = CyberCyan
                )
                Text(
                    text = strings.telSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        item {
            FuturisticCard(
                title = strings.oscTitle,
                badgeText = if (isFrozen) strings.oscFrozen else strings.oscLive,
                badgeColor = if (isFrozen) ElectricAmber else NeonEmerald
            ) {
                OscilloscopeGraph(
                    telemetryData = activeStream,
                    showAcc = showAcc,
                    showGyro = showGyro,
                    showMag = showMag,
                    showPressure = showCh4,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = showAcc,
                        onClick = { showAcc = !showAcc },
                        label = { Text("CH1 ACC", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                            selectedLabelColor = CyberCyan
                        ),
                        modifier = Modifier.weight(1f).testTag("toggle_ch1_acc")
                    )
                    FilterChip(
                        selected = showGyro,
                        onClick = { showGyro = !showGyro },
                        label = { Text("CH2 GYRO", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricAmber.copy(alpha = 0.2f),
                            selectedLabelColor = ElectricAmber
                        ),
                        modifier = Modifier.weight(1f).testTag("toggle_ch2_gyro")
                    )
                    FilterChip(
                        selected = showMag,
                        onClick = { showMag = !showMag },
                        label = { Text("CH3 MAG", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonEmerald.copy(alpha = 0.2f),
                            selectedLabelColor = NeonEmerald
                        ),
                        modifier = Modifier.weight(1f).testTag("toggle_ch3_mag")
                    )
                    FilterChip(
                        selected = showCh4,
                        onClick = { showCh4 = !showCh4 },
                        label = {
                            val ch4Text = when {
                                environmentalData.hasBarometer -> "CH4 BARO"
                                environmentalData.micPermissionGranted -> "CH4 SPL"
                                else -> "CH4 OFF"
                            }
                            Text(ch4Text, style = MaterialTheme.typography.labelSmall)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PlasmaMagenta.copy(alpha = 0.2f),
                            selectedLabelColor = PlasmaMagenta
                        ),
                        modifier = Modifier.weight(1f).testTag("toggle_ch4_baro")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            if (!isFrozen) {
                                frozenBuffer = telemetryStream.toList()
                                isFrozen = true
                            } else {
                                isFrozen = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isFrozen) ElectricAmber.copy(alpha = 0.2f) else CyberCyan.copy(alpha = 0.2f),
                            contentColor = if (isFrozen) ElectricAmber else CyberCyan
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("freeze_stream_button")
                    ) {
                        Icon(
                            imageVector = if (isFrozen) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isFrozen) strings.resumeBtn else strings.freezeBtn, style = MaterialTheme.typography.labelSmall)
                    }

                    Text(
                        text = "FRAMES: ${activeStream.size} / 80",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }

        item {
            FuturisticCard(
                title = strings.busVectorsTitle,
                badgeText = "LIVE BUS",
                badgeColor = CyberCyan
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatChip(
                        label = "Acc [X,Y,Z]",
                        value = String.format(Locale.US, "%.1f, %.1f, %.1f", kinematics.rawAccX, kinematics.rawAccY, kinematics.rawAccZ),
                        unit = "m/s²",
                        color = CyberCyan,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = "Gyro [X,Y,Z]",
                        value = String.format(Locale.US, "%.1f, %.1f, %.1f", kinematics.gyroX, kinematics.gyroY, kinematics.gyroZ),
                        unit = "rad/s",
                        color = ElectricAmber,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatChip(
                        label = "Mag [X,Y,Z]",
                        value = if (environmentalData.hasMagnetometer) {
                            String.format(Locale.US, "%.0f, %.0f, %.0f", environmentalData.magX, environmentalData.magY, environmentalData.magZ)
                        } else "N/A",
                        unit = if (environmentalData.hasMagnetometer) "μT" else "",
                        color = NeonEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = "SPL / Freq / Temp",
                        value = if (environmentalData.micPermissionGranted) {
                            String.format(Locale.US, "%.0fdB / %.0fHz / %.1f°C", environmentalData.soundLevelDb, environmentalData.dominantFreqHz, environmentalData.batteryTempCelsius)
                        } else {
                            String.format(Locale.US, "N/A / N/A / %.1f°C", environmentalData.batteryTempCelsius)
                        },
                        unit = "",
                        color = PlasmaMagenta,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Offline Differential Equation Discovery Lab (SINDy STLSQ + Critical Slowing Down + Air-Ground Admittance)
        item {
            SindyDiscoveryLabCard(
                sindyResult = sindyResult,
                bufferedSamples = discoveryBufferSize,
                hasMagnetometer = environmentalData.hasMagnetometer,
                hasBarometer = environmentalData.hasBarometer,
                isBangla = isBangla,
                onRunDiscovery = onRunSindyDiscovery,
                onClearBuffer = onClearSindyBuffer
            )
        }

        // Nonlinear Chaos, Sample Entropy, Hurst Exponent & Hjorth Complexity
        item {
            ChaosComplexityCard(
                observations = discoveryObservations,
                hasMagnetometer = environmentalData.hasMagnetometer,
                hasBarometer = environmentalData.hasBarometer,
                isBangla = isBangla
            )
        }

        // Tamper-Evident Multi-Sensor Black-Box Recorder (SHA-256 + GPX/CSV Share)
        item {
            FuturisticCard(
                title = strings.blackBoxTitle,
                badgeText = if (blackBoxState.isRecording) "REC ${blackBoxState.durationSec}s" else "${blackBoxState.frameCount} FRAMES",
                badgeColor = if (blackBoxState.isRecording) LaserCrimson else CyberCyan,
                borderColor = if (blackBoxState.isRecording) LaserCrimson else BorderSubtle
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onToggleBlackBox,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (blackBoxState.isRecording) LaserCrimson.copy(alpha = 0.25f) else NeonEmerald.copy(alpha = 0.2f),
                            contentColor = if (blackBoxState.isRecording) LaserCrimson else NeonEmerald
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f).testTag("blackbox_toggle_btn")
                    ) {
                        Icon(
                            imageVector = if (blackBoxState.isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (blackBoxState.isRecording) strings.blackBoxStopBtn else strings.blackBoxStartBtn,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    Button(
                        onClick = onClearBlackBox,
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = ElectricAmber),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("blackbox_clear_btn")
                    ) {
                        Text(strings.blackBoxClearBtn, style = MaterialTheme.typography.labelSmall)
                    }
                }

                if (blackBoxState.sha256Seal.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "SHA-256: ${blackBoxState.sha256Seal.take(32)}…",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald
                    )
                }

                if (blackBoxState.frameCount > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val payload = onGetSealedCsv()
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "OmniSense Black-Box Sealed CSV")
                                    putExtra(Intent.EXTRA_TEXT, payload)
                                }
                                context.startActivity(Intent.createChooser(intent, strings.shareSealedCsvBtn))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan.copy(alpha = 0.2f), contentColor = CyberCyan),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).testTag("share_sealed_csv_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.shareSealedCsvBtn, style = MaterialTheme.typography.labelSmall)
                        }

                        Button(
                            onClick = {
                                val gpx = onGetGpx()
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/gpx+xml"
                                    putExtra(Intent.EXTRA_SUBJECT, "OmniSense Black-Box GPX Track")
                                    putExtra(Intent.EXTRA_TEXT, gpx)
                                }
                                context.startActivity(Intent.createChooser(intent, strings.shareGpxBtn))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = ElectricAmber),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).testTag("share_gpx_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.shareGpxBtn, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        item {
            FuturisticCard(
                title = strings.csvTitle,
                badgeText = "CSV SNAPSHOT",
                badgeColor = NeonEmerald
            ) {
                Text(
                    text = strings.csvDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(10.dp))

                val csvSnapshot = remember(environmentalData, kinematics) {
                    val latLonCsv = if (kinematics.hasGpsFix) String.format(Locale.US, "%.5f,%.5f", kinematics.latitude, kinematics.longitude) else "N/A,N/A"
                    val wmmCsv = if (environmentalData.hasWmmCalibration) String.format(Locale.US, "%.2f", environmentalData.wmmExpectedFieldUt) else "N/A"
                    val lightCsv = if (environmentalData.hasLight) String.format(Locale.US, "%.1f", environmentalData.illuminanceLux) else "N/A"
                    val splCsv = if (environmentalData.micPermissionGranted) String.format(Locale.US, "%.1f", environmentalData.soundLevelDb) else "N/A"
                    val fftCsv = if (environmentalData.micPermissionGranted) String.format(Locale.US, "%.1f", environmentalData.dominantFreqHz) else "N/A"
                    val gTheoCsv = if (kinematics.hasGpsFix) String.format(Locale.US, "%.5f", kinematics.theoreticalGravityMps2) else "N/A"
                    """
                    timestamp_ms,${System.currentTimeMillis()}
                    place,${kinematics.placeName.ifBlank { "N/A" }}
                    lat_lon,$latLonCsv
                    acc_mag_mps2,${String.format(Locale.US, "%.3f", kinematics.rawAccMag)}
                    g_force,${String.format(Locale.US, "%.3f", kinematics.gForce)}
                    gyro_rate_rads,${String.format(Locale.US, "%.3f", kinematics.angularVelocityMag)}
                    jerk_mps3,${String.format(Locale.US, "%.3f", kinematics.jerkMag)}
                    mag_total_ut,${if (environmentalData.hasMagnetometer) String.format(Locale.US, "%.2f", environmentalData.totalMagneticFieldUf) else "N/A"}
                    wmm_expected_ut,$wmmCsv
                    light_lux,$lightCsv
                    sound_spl_db,$splCsv
                    sound_fft_hz,$fftCsv
                    battery_temp_c,${String.format(Locale.US, "%.1f", environmentalData.batteryTempCelsius)}
                    battery_power_w,${String.format(Locale.US, "%.2f", environmentalData.batteryPowerWatts)}
                    theoretical_gravity_mps2,$gTheoCsv
                    """.trimIndent()
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = csvSnapshot,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("OmniSense Telemetry CSV", csvSnapshot)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, strings.copiedToast, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberCyan.copy(alpha = 0.2f),
                        contentColor = CyberCyan
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("copy_telemetry_csv_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.copyCsvBtn, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
