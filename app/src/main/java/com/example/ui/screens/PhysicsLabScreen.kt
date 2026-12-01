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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.physics.PhysicsCalculator
import com.example.data.universe.UniversePhysicsEngine
import com.example.i18n.AppLanguage
import com.example.i18n.UiStrings
import com.example.ui.components.ComputationalPhysicsLabCard
import com.example.ui.components.FuturisticCard
import com.example.ui.components.StatChip
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.QuantumViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.Locale
import kotlin.math.PI

@Composable
fun PhysicsLabScreen(
    strings: UiStrings,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val isBangla = language == AppLanguage.BANGLA

    var rfRssi by remember { mutableFloatStateOf(-72f) }
    var rfTxPower by remember { mutableIntStateOf(-59) }
    var rfExponent by remember { mutableFloatStateOf(2.6f) }

    var baroPressure by remember { mutableFloatStateOf(1013.25f) }
    var baroTemp by remember { mutableFloatStateOf(25f) }

    var acousticFreq by remember { mutableFloatStateOf(1000f) }
    var receiverSpeed by remember { mutableFloatStateOf(15f) }

    var orbitalAltitudeKm by remember { mutableFloatStateOf(400f) }
    var selectedBodyIndex by remember { mutableIntStateOf(0) }

    var selectedCosmicBodyIndex by remember { mutableIntStateOf(1) }
    var betaVelocity by remember { mutableFloatStateOf(0.50f) }
    var redshiftZ by remember { mutableFloatStateOf(0.25f) }

    var observerHeightM by remember { mutableFloatStateOf(30f) }
    var linkDistKm by remember { mutableFloatStateOf(15f) }
    var relativeHumidityPct by remember { mutableFloatStateOf(70f) }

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
                    text = strings.labTitle,
                    style = MaterialTheme.typography.displaySmall,
                    color = CyberCyan
                )
                Text(
                    text = strings.labSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // 1. RF Wave Solver
        item {
            val calcDist = PhysicsCalculator.calculateDistanceMeters(rfRssi, rfTxPower, rfExponent)
            val calcWaveArea = PhysicsCalculator.calculateSphericalWaveArea(calcDist)
            val calcFootprint = PhysicsCalculator.calculateCircularFootprintArea(calcDist)
            val calcPowerDensity = PhysicsCalculator.calculatePowerFluxDensity(calcDist, 0f)
            val calcEField = PhysicsCalculator.calculateElectricFieldMvM(calcDist, 0f)
            val calcFspl = PhysicsCalculator.calculateFspl(calcDist, 2440f)

            FuturisticCard(
                title = strings.rfSolverTitle,
                badgeText = "2.44 GHz",
                badgeColor = CyberCyan
            ) {
                Text(
                    text = if (isBangla) {
                        "সিগন্যাল RSSI: ${rfRssi.toInt()} dBm  (Tx: $rfTxPower dBm, n: ${String.format(Locale.US, "%.1f", rfExponent)})"
                    } else {
                        "RSSI: ${rfRssi.toInt()} dBm  (Tx: $rfTxPower dBm, n: ${String.format(Locale.US, "%.1f", rfExponent)})"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricAmber
                )
                Slider(
                    value = rfRssi,
                    onValueChange = { rfRssi = it },
                    valueRange = -95f..-35f,
                    colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan),
                    modifier = Modifier.testTag("rf_rssi_slider")
                )

                Text(
                    text = if (isBangla) {
                        "পাথ-লস সূচক (n): ${String.format(Locale.US, "%.1f", rfExponent)}"
                    } else {
                        "Path-Loss Exponent (n): ${String.format(Locale.US, "%.1f", rfExponent)}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricAmber
                )
                Slider(
                    value = rfExponent,
                    onValueChange = { rfExponent = it },
                    valueRange = 1.8f..4.0f,
                    colors = SliderDefaults.colors(thumbColor = ElectricAmber, activeTrackColor = ElectricAmber),
                    modifier = Modifier.testTag("rf_exponent_slider")
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(if (isBangla) "দূরত্ব d" else "Distance d", String.format(Locale.US, "%.2f", calcDist), "m", CyberCyan, Modifier.weight(1f))
                    StatChip(strings.waveAreaLabel, String.format(Locale.US, "%.1f", calcWaveArea), "m²", ElectricAmber, Modifier.weight(1f))
                    StatChip(strings.footprintAreaLabel, String.format(Locale.US, "%.1f", calcFootprint), "m²", NeonEmerald, Modifier.weight(1f))
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(strings.powerDensityLabel, String.format(Locale.US, "%.2f", calcPowerDensity), "μW/m²", CyberCyan, Modifier.weight(1f))
                    StatChip(strings.electricFieldLabel, String.format(Locale.US, "%.2f", calcEField), "mV/m", PlasmaMagenta, Modifier.weight(1f))
                    StatChip(strings.fsplLabel, String.format(Locale.US, "%.1f", calcFspl), "dB", TextMuted, Modifier.weight(1f))
                }
            }
        }

        // 2. Barometric Atmosphere & Boiling Point Solver
        item {
            val calcAltitude = PhysicsCalculator.calculateBarometricAltitude(baroPressure)
            val calcDensity = PhysicsCalculator.calculateAirDensity(baroPressure, baroTemp)
            val pMmhg = baroPressure * 0.750062
            val boilTempC = (1730.63 / (8.07131 - kotlin.math.log10(pMmhg)) - 233.426).toFloat()

            FuturisticCard(
                title = strings.baroSolverTitle,
                badgeText = "HYPSOMETRIC",
                badgeColor = ElectricAmber
            ) {
                Text(
                    text = if (isBangla) "বায়ুমণ্ডলীয় চাপ: ${baroPressure.toInt()} hPa" else "Atmospheric Pressure: ${baroPressure.toInt()} hPa",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan
                )
                Slider(
                    value = baroPressure,
                    onValueChange = { baroPressure = it },
                    valueRange = 500f..1060f,
                    colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan),
                    modifier = Modifier.testTag("baro_pressure_slider")
                )

                Text(
                    text = if (isBangla) "তাপমাত্রা: ${baroTemp.toInt()} °C" else "Air Temperature: ${baroTemp.toInt()} °C",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricAmber
                )
                Slider(
                    value = baroTemp,
                    onValueChange = { baroTemp = it },
                    valueRange = -30f..50f,
                    colors = SliderDefaults.colors(thumbColor = ElectricAmber, activeTrackColor = ElectricAmber),
                    modifier = Modifier.testTag("baro_temp_slider")
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(if (isBangla) "উচ্চতা (Alt)" else "Altitude", String.format(Locale.US, "%.1f", calcAltitude), "m", CyberCyan, Modifier.weight(1f))
                    StatChip(strings.airDensityLabel, String.format(Locale.US, "%.3f", calcDensity), "kg/m³", ElectricAmber, Modifier.weight(1f))
                    StatChip(if (isBangla) "পানির স্ফুটনাঙ্ক" else "Boil Point", String.format(Locale.US, "%.1f", boilTempC), "°C", NeonEmerald, Modifier.weight(1f))
                }
            }
        }

        // 3. Acoustic Doppler Shift Solver
        item {
            val speedOfSound = PhysicsCalculator.calculateSpeedOfSound(baroTemp)
            val shiftedFreq = PhysicsCalculator.calculateDopplerShift(
                acousticFreq.toDouble(),
                speedOfSound.toDouble(),
                receiverSpeed.toDouble(),
                0.0
            )
            val wavelength = PhysicsCalculator.calculateAcousticWavelength(shiftedFreq.toFloat(), baroTemp)

            FuturisticCard(
                title = strings.dopplerSolverTitle,
                badgeText = "ACOUSTICS",
                badgeColor = NeonEmerald
            ) {
                Text(
                    text = if (isBangla) "উৎস কম্পাঙ্ক: ${acousticFreq.toInt()} Hz" else "Source Frequency: ${acousticFreq.toInt()} Hz",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan
                )
                Slider(
                    value = acousticFreq,
                    onValueChange = { acousticFreq = it },
                    valueRange = 200f..5000f,
                    colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan),
                    modifier = Modifier.testTag("acoustic_freq_slider")
                )

                Text(
                    text = if (isBangla) "পর্যবেক্ষকের বেগ: ${receiverSpeed.toInt()} m/s (${(receiverSpeed * 3.6f).toInt()} km/h)" else "Observer Speed: ${receiverSpeed.toInt()} m/s",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricAmber
                )
                Slider(
                    value = receiverSpeed,
                    onValueChange = { receiverSpeed = it },
                    valueRange = -50f..50f,
                    colors = SliderDefaults.colors(thumbColor = ElectricAmber, activeTrackColor = ElectricAmber),
                    modifier = Modifier.testTag("receiver_speed_slider")
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(if (isBangla) "পরিবর্তিত কম্পাঙ্ক f'" else "Shifted f'", String.format(Locale.US, "%.1f", shiftedFreq), "Hz", NeonEmerald, Modifier.weight(1f))
                    StatChip(if (isBangla) "শব্দের বেগ c" else "Sound Speed", String.format(Locale.US, "%.1f", speedOfSound), "m/s", CyberCyan, Modifier.weight(1f))
                    StatChip(if (isBangla) "তরঙ্গদৈর্ঘ্য λ" else "Wavelength", String.format(Locale.US, "%.2f", wavelength), "m", PlasmaMagenta, Modifier.weight(1f))
                }
            }
        }

        // 4. Celestial & Orbital Mechanics
        item {
            val bodies = listOf(
                Triple(if (isBangla) "পৃথিবী (Earth)" else "Earth", 5.9722e24, 6_378_137.0),
                Triple(if (isBangla) "চাঁদ (Moon)" else "Moon", 7.342e22, 1_737_400.0),
                Triple(if (isBangla) "মঙ্গল (Mars)" else "Mars", 6.4171e23, 3_389_500.0)
            )
            val currentBody = bodies[selectedBodyIndex]
            val altMeters = orbitalAltitudeKm.toDouble() * 1000.0
            val vOrb = PhysicsCalculator.calculateOrbitalVelocity(altMeters, currentBody.second, currentBody.third)
            val vEsc = PhysicsCalculator.calculateEscapeVelocity(altMeters, currentBody.second, currentBody.third)
            val periodMinutes = ((2.0 * PI * (currentBody.third + altMeters)) / vOrb) / 60.0

            FuturisticCard(
                title = strings.orbitalSolverTitle,
                badgeText = currentBody.first,
                badgeColor = PlasmaMagenta
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    bodies.forEachIndexed { idx, (name, _, _) ->
                        FilterChip(
                            selected = selectedBodyIndex == idx,
                            onClick = { selectedBodyIndex = idx },
                            label = { Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PlasmaMagenta.copy(alpha = 0.2f),
                                selectedLabelColor = PlasmaMagenta
                            ),
                            modifier = Modifier.weight(1f).testTag("body_$idx")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isBangla) "কক্ষপথের উচ্চতা: ${orbitalAltitudeKm.toInt()} কিমি" else "Orbital Altitude: ${orbitalAltitudeKm.toInt()} km",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan
                )
                Slider(
                    value = orbitalAltitudeKm,
                    onValueChange = { orbitalAltitudeKm = it },
                    valueRange = 100f..3000f,
                    colors = SliderDefaults.colors(thumbColor = PlasmaMagenta, activeTrackColor = PlasmaMagenta),
                    modifier = Modifier.testTag("orbital_alt_slider")
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(if (isBangla) "কক্ষীয় বেগ" else "Orbital v", String.format(Locale.US, "%.2f", vOrb / 1000.0), "km/s", CyberCyan, Modifier.weight(1f))
                    StatChip(if (isBangla) "মুক্তিবেগ" else "Escape v", String.format(Locale.US, "%.2f", vEsc / 1000.0), "km/s", ElectricAmber, Modifier.weight(1f))
                    StatChip(if (isBangla) "আবর্তনকাল" else "Period T", String.format(Locale.US, "%.1f", periodMinutes), "min", NeonEmerald, Modifier.weight(1f))
                }
            }
        }

        // 5. Universe-Level Astrophysics: Black Hole Event Horizon, Lorentz Relativity & Hubble Expansion
        item {
            val cosmicMasses = listOf(
                Pair(if (isBangla) "পৃথিবী" else "Earth", 5.9722e24),
                Pair(if (isBangla) "সূর্য (1 M☉)" else "Sun (1 M☉)", UniversePhysicsEngine.SOLAR_MASS_KG),
                Pair("Sgr A*", 4.3e6 * UniversePhysicsEngine.SOLAR_MASS_KG),
                Pair("M87*", 6.5e9 * UniversePhysicsEngine.SOLAR_MASS_KG)
            )
            val chosen = cosmicMasses[selectedCosmicBodyIndex]
            val rsMeters = UniversePhysicsEngine.calculateSchwarzschildRadiusMeters(chosen.second)
            val hawkingK = UniversePhysicsEngine.calculateHawkingTemperatureKelvin(chosen.second)
            val lorentzGamma = UniversePhysicsEngine.calculateLorentzFactor(betaVelocity.toDouble())
            val properTimePct = (1.0 / lorentzGamma) * 100.0
            val hubbleMpc = UniversePhysicsEngine.calculateHubbleDistanceMpc(redshiftZ.toDouble())

            val rsFormatted = when {
                rsMeters >= 1_000_000.0 -> String.format(Locale.US, "%.2e", rsMeters / 1000.0) to "km"
                rsMeters >= 1000.0 -> String.format(Locale.US, "%.2f", rsMeters / 1000.0) to "km"
                else -> String.format(Locale.US, "%.3f", rsMeters * 100.0) to "cm"
            }

            FuturisticCard(
                title = if (isBangla) "কৃষ্ণগহ্বর, আপেক্ষিকতা ও হাবল সম্প্রসারণ" else "BLACK HOLE, LORENTZ & COSMIC EXPANSION",
                badgeText = "ASTROPHYSICS",
                badgeColor = QuantumViolet
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    cosmicMasses.forEachIndexed { idx, (label, _) ->
                        FilterChip(
                            selected = selectedCosmicBodyIndex == idx,
                            onClick = { selectedCosmicBodyIndex = idx },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = QuantumViolet.copy(alpha = 0.25f),
                                selectedLabelColor = QuantumViolet
                            ),
                            modifier = Modifier.weight(1f).testTag("cosmic_mass_$idx")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(
                        label = if (isBangla) "সোয়ার্জশিল্ড ব্যাসার্ধ" else "Schwarzschild r_s",
                        value = rsFormatted.first,
                        unit = rsFormatted.second,
                        color = QuantumViolet,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = if (isBangla) "হকিং তাপমাত্রা T_H" else "Hawking Temp",
                        value = String.format(Locale.US, "%.2e", hawkingK),
                        unit = "K",
                        color = CyberCyan,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isBangla) {
                        "আপেক্ষিক বেগ β = v/c: ${String.format(Locale.US, "%.2f", betaVelocity)} c"
                    } else {
                        "Relativistic Velocity β = v/c: ${String.format(Locale.US, "%.2f", betaVelocity)} c"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = PlasmaMagenta
                )
                Slider(
                    value = betaVelocity,
                    onValueChange = { betaVelocity = it },
                    valueRange = 0.0f..0.99f,
                    colors = SliderDefaults.colors(thumbColor = PlasmaMagenta, activeTrackColor = PlasmaMagenta),
                    modifier = Modifier.testTag("lorentz_beta_slider")
                )

                Text(
                    text = if (isBangla) {
                        "কসমোলজিক্যাল রেডশিফট z: ${String.format(Locale.US, "%.2f", redshiftZ)}"
                    } else {
                        "Cosmological Redshift z: ${String.format(Locale.US, "%.2f", redshiftZ)}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricAmber
                )
                Slider(
                    value = redshiftZ,
                    onValueChange = { redshiftZ = it },
                    valueRange = 0.0f..3.0f,
                    colors = SliderDefaults.colors(thumbColor = ElectricAmber, activeTrackColor = ElectricAmber),
                    modifier = Modifier.testTag("hubble_z_slider")
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(
                        label = if (isBangla) "লরেন্টজ গামা γ" else "Lorentz γ",
                        value = String.format(Locale.US, "%.3f", lorentzGamma),
                        unit = "×",
                        color = PlasmaMagenta,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = if (isBangla) "নিজস্ব সময় গতি" else "Clock Rate",
                        value = String.format(Locale.US, "%.1f", properTimePct),
                        unit = "%",
                        color = NeonEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = if (isBangla) "হাবল দূরত্ব (H₀=70)" else "Hubble Dist",
                        value = String.format(Locale.US, "%.0f", hubbleMpc),
                        unit = "Mpc",
                        color = ElectricAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 6. WGS84 Earth Curvature, Geodesic Horizon, Fresnel Zone & Wet-Bulb Physics (100% Offline)
        item {
            val rEarthM = PhysicsCalculator.EARTH_EQUATORIAL_RADIUS_M
            val horizonKm = kotlin.math.sqrt(2.0 * rEarthM * observerHeightM + observerHeightM * observerHeightM) / 1000.0
            val dMeters = linkDistKm * 1000.0
            val earthDropM = (dMeters * dMeters) / (2.0 * rEarthM)
            val fresnelM = 17.32 * kotlin.math.sqrt(linkDistKm / (4.0 * 2.4)) // 1st Fresnel zone @ 2.4 GHz (km -> m)

            // Stull (2011) Wet-Bulb Temperature (deg C) using baroTemp & relativeHumidityPct
            val t = baroTemp.toDouble()
            val rh = relativeHumidityPct.toDouble()
            val wetBulbC = t * kotlin.math.atan(0.151977 * kotlin.math.sqrt(rh + 8.313659)) +
                kotlin.math.atan(t + rh) - kotlin.math.atan(rh - 1.676331) +
                0.00391838 * Math.pow(rh, 1.5) * kotlin.math.atan(0.023101 * rh) - 4.686035

            FuturisticCard(
                title = if (isBangla) "পৃথিবীর বক্রতা, দিগন্ত, ফ্রেনেল জোন ও ওয়েট-বাল্ব" else "EARTH CURVATURE, HORIZON, FRESNEL & HEAT STRESS",
                badgeText = "GEODESY 100% OFFLINE",
                badgeColor = NeonEmerald
            ) {
                Text(
                    text = if (isBangla) "পর্যবেক্ষক / টাওয়ার উচ্চতা: ${observerHeightM.toInt()} m" else "Observer / Tower Height: ${observerHeightM.toInt()} m",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan
                )
                Slider(
                    value = observerHeightM,
                    onValueChange = { observerHeightM = it },
                    valueRange = 2f..500f,
                    colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan),
                    modifier = Modifier.testTag("geodesic_height_slider")
                )

                Text(
                    text = if (isBangla) "দূরত্ব (বক্রতা ও ফ্রেনেল): ${linkDistKm.toInt()} km  |  আর্দ্রতা: ${relativeHumidityPct.toInt()}%" else "Target Distance: ${linkDistKm.toInt()} km  |  RH: ${relativeHumidityPct.toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricAmber
                )
                Slider(
                    value = linkDistKm,
                    onValueChange = { linkDistKm = it },
                    valueRange = 1f..100f,
                    colors = SliderDefaults.colors(thumbColor = ElectricAmber, activeTrackColor = ElectricAmber),
                    modifier = Modifier.testTag("geodesic_dist_slider")
                )

                Slider(
                    value = relativeHumidityPct,
                    onValueChange = { relativeHumidityPct = it },
                    valueRange = 10f..100f,
                    colors = SliderDefaults.colors(thumbColor = NeonEmerald, activeTrackColor = NeonEmerald),
                    modifier = Modifier.testTag("wetbulb_rh_slider")
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(
                        label = if (isBangla) "দিগন্ত দূরত্ব" else "Horizon Dist",
                        value = String.format(Locale.US, "%.1f", horizonKm),
                        unit = "km",
                        color = CyberCyan,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = if (isBangla) "বক্রতা পতন" else "Earth Drop",
                        value = String.format(Locale.US, "%.1f", earthDropM),
                        unit = "m",
                        color = ElectricAmber,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = if (isBangla) "ফ্রেনেল (2.4G)" else "Fresnel R₁",
                        value = String.format(Locale.US, "%.1f", fresnelM),
                        unit = "m",
                        color = PlasmaMagenta,
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = if (isBangla) "ওয়েট-বাল্ব T_w" else "Wet-Bulb",
                        value = String.format(Locale.US, "%.1f", wetBulbC),
                        unit = "°C",
                        color = NeonEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 7. Interactive RK4 Chaotic Attractor, Driven Pendulum, Quantum Tunneling & 1D Heat PDE
        item {
            ComputationalPhysicsLabCard(isBangla = isBangla)
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
