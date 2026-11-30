package com.example.data.universe

import com.example.data.physics.PhysicsCalculator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class CosmicTelemetrySnapshot(
    val julianDate: Double = 0.0,
    val localSiderealTimeHours: Double = 0.0,
    val solarAzimuthDeg: Float = 0f,
    val solarElevationDeg: Float = 0f,
    val solarAirMass: Float? = null,
    val solarExoatmosphericWm2: Float = 1361f,
    val moonPhasePercent: Float = 0f,
    val moonPhaseNameEn: String = "",
    val moonPhaseNameBn: String = "",
    val moonAzimuthDeg: Float = 0f,
    val moonElevationDeg: Float = 0f,
    val tidalGravityMicroGal: Float = 0f,
    val skyAimRaHours: Double = 0.0,
    val skyAimDecDeg: Double = 0.0,
    val gravitationalTimeDilationNsDay: Double = 0.0,
    val velocityTimeDilationNsDay: Double = 0.0,
    val eotvosGravityDeltaMgal: Double = 0.0,
    val deBroglieWavelengthMeters: Double = 0.0
)

/**
 * Exact Astronomical Ephemeris (Jean Meeus / USNO algorithms), Relativistic Space-Time,
 * Eötvös Geophysical Coupling, and Black Hole / Cosmology Equations.
 * 100% deterministic physics from real UTC clock, GPS coordinates, and IMU orientation.
 */
object UniversePhysicsEngine {

    const val PLANCK_CONSTANT = 6.62607015e-34 // J·s
    const val REDUCED_PLANCK = 1.054571817e-34 // J·s
    const val BOLTZMANN_K = 1.380649e-23 // J/K
    const val HUBBLE_H0_KM_S_MPC = 70.0
    const val KM_PER_MPC = 3.08567758e19
    const val SOLAR_MASS_KG = 1.98847e30

    fun computeJulianDate(utcMillis: Long): Double {
        return (utcMillis / 86_400_000.0) + 2_440_587.5
    }

    /**
     * Computes Greenwich Mean Sidereal Time (hours 0..24).
     */
    fun computeGmstHours(jd: Double): Double {
        val t = (jd - 2_451_545.0) / 36525.0
        var gmstDeg = 280.46061837 +
            360.98564736629 * (jd - 2_451_545.0) +
            0.000387933 * t * t -
            (t * t * t) / 38_710_000.0
        gmstDeg = ((gmstDeg % 360.0) + 360.0) % 360.0
        return gmstDeg / 15.0
    }

    /**
     * Computes full real-time astronomical + relativistic telemetry for the device's live GPS & attitude.
     */
    fun computeCosmicTelemetry(
        utcMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        altitudeMeters: Double,
        speedMps: Float,
        headingDeg: Float,
        pitchDeg: Float
    ): CosmicTelemetrySnapshot {
        val jd = computeJulianDate(utcMillis)
        val n = jd - 2_451_545.0 // Days since J2000.0
        val gmstH = computeGmstHours(jd)
        var lstH = (gmstH + lonDeg / 15.0) % 24.0
        if (lstH < 0.0) lstH += 24.0
        val lstDeg = lstH * 15.0

        // --- Solar Ephemeris (USNO ~0.01 deg accuracy) ---
        val gSolar = Math.toRadians(((357.529 + 0.98560028 * n) % 360.0 + 360.0) % 360.0)
        val qSolar = ((280.459 + 0.98564736 * n) % 360.0 + 360.0) % 360.0
        val lSolar = Math.toRadians(
            ((qSolar + 1.915 * sin(gSolar) + 0.020 * sin(2.0 * gSolar)) % 360.0 + 360.0) % 360.0
        )
        val earthSunAu = 1.00014 - 0.01671 * cos(gSolar) - 0.00014 * cos(2.0 * gSolar)
        val solarIrradiance = (1361.0 / (earthSunAu * earthSunAu)).toFloat()

        val eps = Math.toRadians(23.439 - 0.00000036 * n) // Obliquity of ecliptic
        val sinDecS = sin(eps) * sin(lSolar)
        val decS = asin(sinDecS.coerceIn(-1.0, 1.0))
        val raSRad = atan2(cos(eps) * sin(lSolar), cos(lSolar))
        val raSDeg = ((Math.toDegrees(raSRad) % 360.0) + 360.0) % 360.0
        val (sunAz, sunAlt) = equatorialToHorizontal(raSDeg, Math.toDegrees(decS), latDeg, lstDeg)

        val airMass = if (sunAlt > 1f) {
            val zRad = Math.toRadians(90.0 - sunAlt)
            (1.0 / (cos(zRad) + 0.50572 * (96.07995 - (90.0 - sunAlt)).pow(-1.6364))).toFloat().coerceAtLeast(1.0f)
        } else null

        // --- Lunar Ephemeris (Low-precision Meeus ~0.3 deg) ---
        val lMoonDeg = ((218.316 + 13.176396 * n) % 360.0 + 360.0) % 360.0
        val mMoon = Math.toRadians(((134.963 + 13.064993 * n) % 360.0 + 360.0) % 360.0)
        val fMoon = Math.toRadians(((93.272 + 13.229350 * n) % 360.0 + 360.0) % 360.0)
        val lonMoon = Math.toRadians(lMoonDeg + 6.289 * sin(mMoon))
        val latMoon = Math.toRadians(5.128 * sin(fMoon))
        val sinDecM = sin(latMoon) * cos(eps) + cos(latMoon) * sin(eps) * sin(lonMoon)
        val decM = asin(sinDecM.coerceIn(-1.0, 1.0))
        val raMRad = atan2(sin(lonMoon) * cos(eps) - tan(latMoon) * sin(eps), cos(lonMoon))
        val raMDeg = ((Math.toDegrees(raMRad) % 360.0) + 360.0) % 360.0
        val (moonAz, moonAlt) = equatorialToHorizontal(raMDeg, Math.toDegrees(decM), latDeg, lstDeg)

        // Moon Phase from Synodic Cycle (New Moon epoch JD 2451550.1, period 29.530588853 days)
        val lunation = ((jd - 2_451_550.1) / 29.530588853) % 1.0
        val phaseCycle = if (lunation < 0.0) lunation + 1.0 else lunation
        val illumination = ((1.0 - cos(2.0 * PI * phaseCycle)) / 2.0 * 100.0).toFloat()
        val (phaseEn, phaseBn) = classifyMoonPhase(phaseCycle)

        // Lunar + Solar Vertical Tidal Gravity Perturbation (microGal, 1 uGal = 1e-8 m/s^2)
        // Lunar peak ~110 uGal, Solar peak ~50 uGal: proportional to (3 cos^2(z) - 1)
        val cosZm = sin(Math.toRadians(moonAlt.toDouble()))
        val cosZs = sin(Math.toRadians(sunAlt.toDouble()))
        val tidalMicroGal = (55.0 * (3.0 * cosZm * cosZm - 1.0) + 25.0 * (3.0 * cosZs * cosZs - 1.0)).toFloat()

        // --- Celestial Aiming Coordinates (where user points phone screen/top) ---
        val aimAltDeg = (-pitchDeg).toDouble().coerceIn(-89.9, 89.9)
        val (aimRaH, aimDecD) = horizontalToEquatorial(headingDeg.toDouble(), aimAltDeg, latDeg, lstDeg)

        // --- Relativistic Time Dilation & Eötvös Effect ---
        val c = PhysicsCalculator.SPEED_OF_LIGHT
        val gLocal = PhysicsCalculator.calculateTheoreticalGravity(latDeg, altitudeMeters)
        // General Relativity gravitational blueshift relative to sea level: +gh/c^2 * 86400e9 ns/day
        val gravNsDay = (gLocal * altitudeMeters / (c * c)) * 86_400.0 * 1e9

        // Special Relativity time dilation from Earth tangential rotation + live velocity
        val vEarthMps = PhysicsCalculator.calculateEarthTangentialSpeed(latDeg) / 3.6
        val hdgRad = Math.toRadians(headingDeg.toDouble())
        val vEastMps = vEarthMps + speedMps * sin(hdgRad)
        val vNorthMps = speedMps * cos(hdgRad)
        val vTotalSq = vEastMps * vEastMps + vNorthMps * vNorthMps
        val velNsDay = -(0.5 * vTotalSq / (c * c)) * 86_400.0 * 1e9

        // Eötvös Effect: Delta g = -(2 * omega * v_east * cos(lat) + v^2 / R) converted to mGal (1 m/s^2 = 10^5 mGal)
        val latRad = Math.toRadians(latDeg)
        val vEastRel = speedMps * sin(hdgRad)
        val deltaG = -(2.0 * PhysicsCalculator.EARTH_ROTATION_RATE_RAD_S * vEastRel * cos(latRad) +
            (speedMps * speedMps) / PhysicsCalculator.EARTH_EQUATORIAL_RADIUS_M)
        val eotvosMgal = deltaG * 1e5

        val deBroglie = if (speedMps > 0.05f) PLANCK_CONSTANT / (70.0 * speedMps) else 0.0

        return CosmicTelemetrySnapshot(
            julianDate = jd,
            localSiderealTimeHours = lstH,
            solarAzimuthDeg = sunAz,
            solarElevationDeg = sunAlt,
            solarAirMass = airMass,
            solarExoatmosphericWm2 = solarIrradiance,
            moonPhasePercent = illumination,
            moonPhaseNameEn = phaseEn,
            moonPhaseNameBn = phaseBn,
            moonAzimuthDeg = moonAz,
            moonElevationDeg = moonAlt,
            tidalGravityMicroGal = tidalMicroGal,
            skyAimRaHours = aimRaH,
            skyAimDecDeg = aimDecD,
            gravitationalTimeDilationNsDay = gravNsDay,
            velocityTimeDilationNsDay = velNsDay,
            eotvosGravityDeltaMgal = eotvosMgal,
            deBroglieWavelengthMeters = deBroglie
        )
    }

    fun equatorialToHorizontal(raDeg: Double, decDeg: Double, latDeg: Double, lstDeg: Double): Pair<Float, Float> {
        val ha = Math.toRadians(((lstDeg - raDeg) % 360.0 + 360.0) % 360.0)
        val dec = Math.toRadians(decDeg)
        val lat = Math.toRadians(latDeg)

        val sinAlt = sin(dec) * sin(lat) + cos(dec) * cos(lat) * cos(ha)
        val alt = asin(sinAlt.coerceIn(-1.0, 1.0))
        val cosAz = (sin(dec) - sin(alt) * sin(lat)) / (cos(alt) * cos(lat)).coerceAtLeast(1e-6)
        var azDeg = Math.toDegrees(kotlin.math.acos(cosAz.coerceIn(-1.0, 1.0)))
        if (sin(ha) > 0.0) azDeg = 360.0 - azDeg
        return azDeg.toFloat() to Math.toDegrees(alt).toFloat()
    }

    fun horizontalToEquatorial(azDeg: Double, altDeg: Double, latDeg: Double, lstDeg: Double): Pair<Double, Double> {
        val az = Math.toRadians(azDeg)
        val alt = Math.toRadians(altDeg)
        val lat = Math.toRadians(latDeg)

        val sinDec = sin(alt) * sin(lat) + cos(alt) * cos(lat) * cos(az)
        val dec = asin(sinDec.coerceIn(-1.0, 1.0))
        val y = -sin(az) * cos(alt)
        val x = sin(alt) * cos(lat) - cos(alt) * sin(lat) * cos(az)
        val haDeg = Math.toDegrees(atan2(y, x))
        val raDeg = ((lstDeg - haDeg) % 360.0 + 360.0) % 360.0
        return (raDeg / 15.0) to Math.toDegrees(dec)
    }

    private fun classifyMoonPhase(cycle: Double): Pair<String, String> = when {
        cycle < 0.0625 || cycle >= 0.9375 -> "New Moon" to "অমাবস্যা"
        cycle < 0.1875 -> "Waxing Crescent" to "শুক্লপক্ষ (বাড়ন্ত চাঁদ)"
        cycle < 0.3125 -> "First Quarter" to "প্রথম চতুর্থাংশ"
        cycle < 0.4375 -> "Waxing Gibbous" to "পূর্ণিমার কাছাকাছি"
        cycle < 0.5625 -> "Full Moon" to "পূর্ণিমা"
        cycle < 0.6875 -> "Waning Gibbous" to "কৃষ্ণপক্ষ (ক্ষয়িষ্ণু)"
        cycle < 0.8125 -> "Last Quarter" to "শেষ চতুর্থাংশ"
        else -> "Waning Crescent" to "অমাবস্যার কাছাকাছি"
    }

    // --- Deep-Space, Black Hole & Relativistic Physics Solvers ---

    fun calculateSchwarzschildRadiusMeters(massKg: Double): Double {
        val c = PhysicsCalculator.SPEED_OF_LIGHT
        return (2.0 * PhysicsCalculator.GRAVITATIONAL_CONSTANT * massKg) / (c * c)
    }

    fun calculateHawkingTemperatureKelvin(massKg: Double): Double {
        if (massKg <= 0.0) return 0.0
        val c = PhysicsCalculator.SPEED_OF_LIGHT
        return (REDUCED_PLANCK * c * c * c) / (8.0 * PI * PhysicsCalculator.GRAVITATIONAL_CONSTANT * massKg * BOLTZMANN_K)
    }

    fun calculateLorentzFactor(betaVelocityRatio: Double): Double {
        val b = betaVelocityRatio.coerceIn(0.0, 0.999999)
        return 1.0 / sqrt(1.0 - b * b)
    }

    fun calculateHubbleDistanceMpc(redshiftZ: Double): Double {
        val z = redshiftZ.coerceAtLeast(0.0)
        // Relativistic Doppler approximation for velocity ratio: v/c = ((1+z)^2 - 1) / ((1+z)^2 + 1)
        val zp1Sq = (1.0 + z) * (1.0 + z)
        val vKmS = ((zp1Sq - 1.0) / (zp1Sq + 1.0)) * (PhysicsCalculator.SPEED_OF_LIGHT / 1000.0)
        return vKmS / HUBBLE_H0_KM_S_MPC
    }
}
