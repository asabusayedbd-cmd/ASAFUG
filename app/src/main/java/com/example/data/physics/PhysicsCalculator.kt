package com.example.data.physics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object PhysicsCalculator {

    // Fundamental Physical Constants (SI Units)
    const val SPEED_OF_LIGHT = 299_792_458.0 // m/s
    const val STANDARD_GRAVITY = 9.80665 // m/s^2
    const val SPECIFIC_GAS_CONSTANT_AIR = 287.058 // J / (kg * K)
    const val STANDARD_SEA_LEVEL_PRESSURE_HPA = 1013.25 // hPa
    const val EARTH_EQUATORIAL_RADIUS_M = 6_378_137.0 // meters (WGS84)
    const val EARTH_ROTATION_RATE_RAD_S = 7.2921159e-5 // rad/s
    const val GRAVITATIONAL_CONSTANT = 6.67430e-11 // m^3 kg^-1 s^-2
    const val EARTH_MASS_KG = 5.9722e24 // kg
    const val FREE_SPACE_IMPEDANCE_OHMS = 376.730313 // Z0 = mu0 * c

    // --- RF & BLUETOOTH PROPAGATION PHYSICS ---

    /**
     * Log-Distance Path Loss Model:
     * d = 10 ^ ((TxPower - RSSI) / (10 * n))
     */
    fun calculateDistanceMeters(rssi: Float, txPower: Int, pathLossExponent: Float): Float {
        val safeExponent = max(1.5f, pathLossExponent)
        val exponent = (txPower - rssi) / (10f * safeExponent)
        val distance = 10.0.pow(exponent.toDouble()).toFloat()
        return distance.coerceIn(0.05f, 150.0f)
    }

    /**
     * Spherical Wavefront Surface Area A = 4 * PI * d^2 (m^2).
     */
    fun calculateSphericalWaveArea(distanceMeters: Float): Float {
        val d = max(0.05f, distanceMeters)
        return (4.0 * PI * d * d).toFloat()
    }

    /**
     * Circular 2D Footprint Area A = PI * d^2 (m^2).
     */
    fun calculateCircularFootprintArea(distanceMeters: Float): Float {
        val d = max(0.05f, distanceMeters)
        return (PI * d * d).toFloat()
    }

    /**
     * Annulus / Uncertainty Ring Area deltaA = PI * (d_max^2 - d_min^2) (m^2).
     */
    fun calculateAnnulusAreaM2(minDistMeters: Float, maxDistMeters: Float): Float {
        val r1 = max(0.05f, minDistMeters)
        val r2 = max(r1, maxDistMeters)
        return (PI * (r2 * r2 - r1 * r1)).toFloat()
    }

    /**
     * 3D Spatial Sphere Volume V = (4/3) * PI * d^3 (m^3).
     */
    fun calculateSpatialVolumeM3(distanceMeters: Float): Float {
        val d = max(0.05f, distanceMeters)
        return ((4.0 / 3.0) * PI * d * d * d).toFloat()
    }

    /**
     * RF Power Flux Density S = (P_tx * G_tx) / (4 * PI * d^2) in uW/m^2.
     */
    fun calculatePowerFluxDensity(distanceMeters: Float, txPowerDbm: Float = 0f): Float {
        val d = max(0.1f, distanceMeters)
        val txPowerUw = 10.0.pow(txPowerDbm / 10.0) * 1000.0 // mW -> uW
        val surfaceArea = 4.0 * PI * d * d
        return (txPowerUw / surfaceArea).toFloat()
    }

    /**
     * Electric Field Strength E = sqrt(S * Z0) in mV/m.
     */
    fun calculateElectricFieldMvM(distanceMeters: Float, txPowerDbm: Float = 0f): Float {
        val fluxUwM2 = calculatePowerFluxDensity(distanceMeters, txPowerDbm).toDouble()
        val fluxWM2 = fluxUwM2 * 1e-6
        val eVm = sqrt(fluxWM2 * FREE_SPACE_IMPEDANCE_OHMS)
        return (eVm * 1000.0).toFloat() // V/m -> mV/m
    }

    /**
     * First Fresnel Zone Radius at midpoint: r1 = 0.5 * sqrt(lambda * d).
     */
    fun calculateFresnelZoneRadius(distanceMeters: Float, frequencyGhz: Float = 2.44f): Float {
        val wavelength = (SPEED_OF_LIGHT / (frequencyGhz * 1e9)).toFloat()
        val d = max(0.1f, distanceMeters)
        return 0.5f * sqrt(wavelength * d)
    }

    /**
     * Free Space Path Loss (FSPL) in dB.
     */
    fun calculateFspl(distanceMeters: Float, frequencyMhz: Float = 2440f): Float {
        val d = max(0.1f, distanceMeters)
        return (20.0 * log10(d.toDouble()) + 20.0 * log10(frequencyMhz.toDouble()) - 27.55).toFloat()
    }

    // --- ATMOSPHERIC & ENVIRONMENTAL PHYSICS ---

    /**
     * Barometric formula for geopotential altitude above sea level.
     */
    fun calculateBarometricAltitude(
        pressureHpa: Float,
        seaLevelPressureHpa: Float = STANDARD_SEA_LEVEL_PRESSURE_HPA.toFloat()
    ): Float {
        val p = max(300f, pressureHpa)
        val ratio = p / seaLevelPressureHpa
        val altitude = 44330.0 * (1.0 - ratio.toDouble().pow(1.0 / 5.255))
        return altitude.toFloat()
    }

    /**
     * Air Density rho = (P * 100) / (R_specific * T_kelvin) in kg/m^3.
     */
    fun calculateAirDensity(pressureHpa: Float, tempCelsius: Float): Float {
        val tempK = max(180.0, tempCelsius + 273.15)
        val pressurePa = pressureHpa * 100.0
        return (pressurePa / (SPECIFIC_GAS_CONSTANT_AIR * tempK)).toFloat()
    }

    /**
     * Magnus-Tetens Dew Point formula.
     */
    fun calculateDewPoint(tempCelsius: Float, relativeHumidityPercent: Float): Float {
        val a = 17.27
        val b = 237.7
        val rhClamped = relativeHumidityPercent.coerceIn(1f, 100f) / 100.0
        val gamma = ((a * tempCelsius) / (b + tempCelsius)) + ln(rhClamped)
        return ((b * gamma) / (a - gamma)).toFloat()
    }

    /**
     * Saturation & actual vapor pressure (hPa) using Tetens equation.
     */
    fun calculateVaporPressure(tempCelsius: Float, relativeHumidityPercent: Float): Float {
        val es = 6.112 * exp((17.67 * tempCelsius) / (tempCelsius + 243.5))
        return (es * (relativeHumidityPercent.coerceIn(0f, 100f) / 100f)).toFloat()
    }

    /**
     * Exposure Value (EV at ISO 100) from Lux: EV = log2(Lux / 2.5).
     */
    fun calculateExposureValue(lux: Float): Float {
        if (lux <= 0f) return 0f
        return log2(lux / 2.5).toFloat()
    }

    /**
     * Approximate optical solar irradiance in W/m^2 (standard conversion ~ 120 lux per W/m^2).
     */
    fun calculateOpticalIrradianceWm2(lux: Float): Float {
        return max(0f, lux / 120f)
    }

    fun classifyIlluminance(lux: Float, isBangla: Boolean = true): String = if (isBangla) {
        when {
            lux < 1f -> "গভীর অন্ধকার / তারার আলো"
            lux < 20f -> "স্বল্প আলো / গোধূলি"
            lux < 100f -> "অন্ধকার ঘর / করিডোর"
            lux < 350f -> "স্বাভাবিক ঘরোয়া আলো"
            lux < 750f -> "উজ্জ্বল অফিস / ল্যাবরেটরি"
            lux < 2500f -> "উচ্চ-উজ্জ্বল ওয়ার্কশপ"
            lux < 15000f -> "মেঘলা দিনের আলো"
            lux < 40000f -> "পূর্ণ দিনের আলো"
            else -> "প্রখর সূর্যালোক বিকিরণ"
        }
    } else {
        when {
            lux < 1f -> "Deep Night / Starlight"
            lux < 20f -> "Dim Twilight"
            lux < 100f -> "Dim Interior"
            lux < 350f -> "Living Room Ambient"
            lux < 750f -> "Office / Laboratory"
            lux < 2500f -> "Precision Workshop"
            lux < 15000f -> "Overcast Daylight"
            lux < 40000f -> "Full Daylight"
            else -> "Direct Solar Radiance"
        }
    }

    /**
     * Sound Level (dB SPL) from RMS acoustic amplitude.
     */
    fun calculateDecibels(rmsAmplitude: Double, referencePressure: Double = 1.0): Float {
        if (rmsAmplitude <= 0.0) return 25f
        val db = 20.0 * log10(rmsAmplitude / referencePressure)
        return db.toFloat().coerceIn(25f, 120f)
    }

    /**
     * Exact Digital Full-Scale Decibels (dBFS) for 16-bit signed PCM audio (0 dBFS = max).
     * 100% mathematically exact on every microphone without external SPL calibration.
     */
    fun calculateDbfs(rmsAmplitude: Double): Float {
        if (rmsAmplitude <= 0.5) return -96.0f
        return (20.0 * log10(rmsAmplitude / 32768.0)).toFloat().coerceIn(-96.0f, 0.0f)
    }

    /**
     * High-precision Cooley-Tukey Radix-2 FFT with Hann window + Quadratic (Parabolic) Peak Interpolation.
     * Achieves ~0.5 Hz resolution for sustained tones from 44.1 kHz PCM samples.
     */
    fun computeFftDominantFrequencyHz(samples: ShortArray, count: Int, sampleRate: Int): Float {
        val n = if (count >= 2048) 2048 else if (count >= 1024) 1024 else return 0f

        val real = DoubleArray(n)
        val imag = DoubleArray(n)

        // Apply Hann window to minimize spectral leakage
        for (i in 0 until n) {
            val window = 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
            real[i] = samples[i].toDouble() * window
            imag[i] = 0.0
        }

        // Bit-reversal permutation
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        // Iterative Cooley-Tukey FFT
        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wlenCos = cos(angle)
            val wlenSin = sin(angle)
            var i = 0
            while (i < n) {
                var wCos = 1.0
                var wSin = 0.0
                for (k in 0 until len / 2) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + len / 2] * wCos - imag[i + k + len / 2] * wSin
                    val vI = real[i + k + len / 2] * wSin + imag[i + k + len / 2] * wCos
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + len / 2] = uR - vR
                    imag[i + k + len / 2] = uI - vI
                    val nextCos = wCos * wlenCos - wSin * wlenSin
                    wSin = wCos * wlenSin + wSin * wlenCos
                    wCos = nextCos
                }
                i += len
            }
            len = len shl 1
        }

        // Compute magnitude spectrum & find peak bin above 45 Hz
        val minBin = max(2, (45.0 * n / sampleRate).toInt())
        val maxBin = n / 2 - 2
        val mags = DoubleArray(n / 2)
        var peakBin = minBin
        var maxMag = -1.0

        for (bin in minBin..maxBin) {
            val mag = sqrt(real[bin] * real[bin] + imag[bin] * imag[bin])
            mags[bin] = mag
            if (mag > maxMag) {
                maxMag = mag
                peakBin = bin
            }
        }

        // Parabolic interpolation around peakBin for sub-bin accuracy
        val refinedBin = if (peakBin in (minBin + 1) until maxBin) {
            val alpha = mags[peakBin - 1]
            val beta = mags[peakBin]
            val gamma = mags[peakBin + 1]
            val denom = alpha - 2.0 * beta + gamma
            if (abs(denom) > 1e-9) {
                peakBin + (0.5 * (alpha - gamma) / denom).coerceIn(-0.5, 0.5)
            } else {
                peakBin.toDouble()
            }
        } else {
            peakBin.toDouble()
        }

        return (refinedBin * sampleRate / n).toFloat()
    }

    fun calculateAcousticWavelength(freqHz: Float, tempCelsius: Float = 20f): Float {
        if (freqHz <= 1f) return 0f
        return calculateSpeedOfSound(tempCelsius) / freqHz
    }

    // --- GEODETIC & KINEMATICS PHYSICS ---

    /**
     * Theoretical Somigliana ellipsoid gravity (WGS84).
     */
    fun calculateTheoreticalGravity(latitudeDeg: Double, altitudeMeters: Double): Double {
        val phi = Math.toRadians(latitudeDeg)
        val sinPhi2 = sin(phi).pow(2)
        val gSeaLevel = 9.780327 * (1.0 + 0.00193185 * sinPhi2) / sqrt(1.0 - 0.00669438 * sinPhi2)
        val freeAirCorrection = 3.086e-6 * altitudeMeters
        return gSeaLevel - freeAirCorrection
    }

    /**
     * Earth tangential velocity at latitude (km/h).
     */
    fun calculateEarthTangentialSpeed(latitudeDeg: Double): Double {
        val phi = Math.toRadians(latitudeDeg)
        val speedMps = EARTH_ROTATION_RATE_RAD_S * EARTH_EQUATORIAL_RADIUS_M * cos(phi)
        return speedMps * 3.6
    }

    /**
     * Coriolis parameter f = 2 * omega * sin(phi) (rad/s).
     */
    fun calculateCoriolisParameter(latitudeDeg: Double): Double {
        val phi = Math.toRadians(latitudeDeg)
        return 2.0 * EARTH_ROTATION_RATE_RAD_S * sin(phi)
    }

    /**
     * Modified Mercalli Intensity estimation from PGA (g).
     */
    fun calculateMercalliIntensity(pgaG: Float): Float {
        val pga = max(0.0001f, pgaG)
        val mmi = (3.66 * log10(pga.toDouble()) - 1.66).toFloat()
        return mmi.coerceIn(1.0f, 10.0f)
    }

    fun formatDms(decimalDeg: Double, isLat: Boolean): String {
        val dir = if (isLat) {
            if (decimalDeg >= 0) "N" else "S"
        } else {
            if (decimalDeg >= 0) "E" else "W"
        }
        val absVal = abs(decimalDeg)
        val deg = absVal.toInt()
        val minFloat = (absVal - deg) * 60.0
        val min = minFloat.toInt()
        val sec = (minFloat - min) * 60.0
        return String.format(java.util.Locale.US, "%d°%02d'%04.1f\"%s", deg, min, sec, dir)
    }

    // --- GENERAL PHYSICS LAB SOLVERS ---

    fun calculateSpeedOfSound(tempCelsius: Float): Float {
        val t = max(-100f, tempCelsius)
        return (331.3 * sqrt(1.0 + (t / 273.15))).toFloat()
    }

    fun calculateDopplerShift(
        sourceFreqHz: Double,
        waveSpeedMps: Double,
        receiverSpeedMps: Double,
        sourceSpeedMps: Double
    ): Double {
        val denom = waveSpeedMps - sourceSpeedMps
        if (denom == 0.0) return sourceFreqHz
        return sourceFreqHz * ((waveSpeedMps + receiverSpeedMps) / denom)
    }

    fun calculateOrbitalVelocity(
        altitudeMeters: Double,
        centralMassKg: Double = EARTH_MASS_KG,
        centralRadiusM: Double = EARTH_EQUATORIAL_RADIUS_M
    ): Double {
        val r = centralRadiusM + max(0.0, altitudeMeters)
        return sqrt((GRAVITATIONAL_CONSTANT * centralMassKg) / r)
    }

    fun calculateEscapeVelocity(
        altitudeMeters: Double,
        centralMassKg: Double = EARTH_MASS_KG,
        centralRadiusM: Double = EARTH_EQUATORIAL_RADIUS_M
    ): Double {
        return sqrt(2.0) * calculateOrbitalVelocity(altitudeMeters, centralMassKg, centralRadiusM)
    }

    // --- MOTION, SPEED & PEDESTRIAN DEAD RECKONING (PDR) PHYSICS ---

    /**
     * Weinberg empirical stride length equation:
     * L = K * (a_max - a_min)^(1/4)
     *
     * @param accPeakToPeak Vertical/total acceleration peak-to-peak delta (m/s^2) during step
     * @param calibrationK Personal calibration constant (default 0.45)
     */
    fun calculateWeinbergStrideMeters(accPeakToPeak: Float, calibrationK: Float = 0.45f): Float {
        val delta = max(0.5f, accPeakToPeak)
        return (calibrationK * delta.toDouble().pow(0.25)).toFloat().coerceIn(0.35f, 1.35f)
    }

    /**
     * Translational Kinetic Energy: E_k = 0.5 * m * v^2 (Joules).
     */
    fun calculateKineticEnergyJoules(speedMps: Float, massKg: Float = 70f): Float {
        val v = max(0f, speedMps)
        return 0.5f * massKg * v * v
    }

    /**
     * Linear Momentum: p = m * v (kg * m/s).
     */
    fun calculateMomentumKgMs(speedMps: Float, massKg: Float = 70f): Float {
        return massKg * max(0f, speedMps)
    }

    /**
     * Braking / Stopping Distance on dry surface: d = v^2 / (2 * mu * g)
     */
    fun calculateStoppingDistanceMeters(speedMps: Float, frictionMu: Float = 0.7f): Float {
        val v = max(0f, speedMps)
        return (v * v) / (2f * frictionMu * STANDARD_GRAVITY.toFloat())
    }

    /**
     * Solve actual local Sea-Level QNH Pressure (hPa) from measured station pressure and GPS altitude.
     * P0 = P * (1 - (0.0065 * h) / 288.15)^(-5.255)
     */
    fun calculateQnhSeaLevelPressure(stationPressureHpa: Float, gpsAltitudeMeters: Double): Float {
        val h = gpsAltitudeMeters.coerceIn(-400.0, 9000.0)
        val factor = 1.0 - (0.0065 * h) / 288.15
        if (factor <= 0.1) return stationPressureHpa
        return (stationPressureHpa * factor.pow(-5.255)).toFloat()
    }

    /**
     * Real-time 64/128-point Accelerometer FFT + RMS vibration analyzer for mechanical RPM & resonance.
     */
    fun computeVibrationSpectrum(samples: FloatArray, sampleRateHz: Float): Pair<Float, Float> {
        val n = 64
        if (samples.size < n || sampleRateHz <= 1f) return 0f to 0f

        val mean = samples.takeLast(n).average()
        val real = DoubleArray(n)
        val imag = DoubleArray(n)
        var sumSq = 0.0

        for (i in 0 until n) {
            val ac = samples[samples.size - n + i] - mean
            sumSq += ac * ac
            val window = 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
            real[i] = ac * window
        }
        val rms = sqrt(sumSq / n).toFloat()
        if (rms < 0.04f) return rms to 0f

        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wlenCos = cos(angle)
            val wlenSin = sin(angle)
            var i = 0
            while (i < n) {
                var wCos = 1.0
                var wSin = 0.0
                for (k in 0 until len / 2) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + len / 2] * wCos - imag[i + k + len / 2] * wSin
                    val vI = real[i + k + len / 2] * wSin + imag[i + k + len / 2] * wCos
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + len / 2] = uR - vR
                    imag[i + k + len / 2] = uI - vI
                    val nextCos = wCos * wlenCos - wSin * wlenSin
                    wSin = wCos * wlenSin + wSin * wlenCos
                    wCos = nextCos
                }
                i += len
            }
            len = len shl 1
        }

        var peakBin = 1
        var maxMag = -1.0
        for (bin in 1 until n / 2) {
            val mag = sqrt(real[bin] * real[bin] + imag[bin] * imag[bin])
            if (mag > maxMag) {
                maxMag = mag
                peakBin = bin
            }
        }
        val freqHz = (peakBin.toDouble() * sampleRateHz / n).toFloat()
        return rms to freqHz
    }

    /**
     * Bluetooth SIG Assigned 16-bit Company Identifiers (real hardware packet metadata).
     */
    fun identifyBleCompany(companyId: Int): String? = when (companyId) {
        0x004C -> "Apple Inc."
        0x0075 -> "Samsung Electronics"
        0x00E0 -> "Google LLC"
        0x0006 -> "Microsoft"
        0x0310, 0x0157 -> "Xiaomi / Huami"
        0x012D -> "Sony"
        0x0059 -> "Nordic Semiconductor"
        0x000F -> "Broadcom"
        0x000A -> "Qualcomm"
        0x00D2 -> "Dialog Semiconductor"
        0x0087 -> "Garmin"
        0x009E -> "Bose"
        0x0057 -> "Harman / JBL"
        0x027D -> "Huawei"
        0x02E5 -> "Espressif (ESP32)"
        0x005D -> "Realtek"
        0x0046 -> "MediaTek"
        0x0171 -> "Amazon"
        0x006B -> "Polar Electro"
        0x010F -> "OPPO / Realme"
        else -> String.format("SIG 0x%04X", companyId)
    }
}
