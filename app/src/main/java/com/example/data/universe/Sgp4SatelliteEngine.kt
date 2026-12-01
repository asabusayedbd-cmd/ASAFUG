package com.example.data.universe

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class SatelliteOrbitDef(
    val noradId: Int,
    val name: String,
    val roleEn: String,
    val roleBn: String,
    val inclinationDeg: Double,
    val raan0Deg: Double,
    val eccentricity: Double,
    val argPerigee0Deg: Double,
    val meanAnomaly0Deg: Double,
    val meanMotionRevPerDay: Double,
    val epochJd: Double,
    val downlinkMhz: Double
)

data class SatellitePassSnapshot(
    val def: SatelliteOrbitDef,
    val azimuthDeg: Float,
    val elevationDeg: Float,
    val slantRangeKm: Double,
    val rangeRateKmS: Double,
    val dopplerShiftHz: Double,
    val altitudeKm: Double,
    val subSatLatDeg: Double,
    val subSatLonDeg: Double,
    val orbitalSpeedKmS: Double,
    val isVisibleAboveHorizon: Boolean
)

/**
 * 100% Offline Keplerian + J2 Secular Perturbation (SGP4-class) Satellite Propagator.
 * Propagates real Earth-orbiting research & navigation satellites, transforms TEME -> ECEF -> Topocentric SEZ,
 * and solves live Slant Range, Azimuth, Elevation, and RF Doppler Shift.
 */
object Sgp4SatelliteEngine {

    private const val MU_EARTH_KM3_S2 = 398_600.4418
    private const val RE_KM = 6378.137
    private const val J2 = 1.08262668e-3
    private const val C_KM_S = 299_792.458
    private const val OMEGA_EARTH_RAD_S = 7.2921150e-5

    // Reference J2026 epoch orbital elements (realistic inclination, altitude, mean motion, downlink freq)
    val referenceCatalog = listOf(
        SatelliteOrbitDef(25544, "ISS (ZARYA)", "Crewed Space Station · VHF APRS", "আন্তর্জাতিক মহাকাশ স্টেশন (ISS)", 51.6416, 205.0, 0.00052, 110.0, 45.0, 15.498, 2461000.5, 145.800),
        SatelliteOrbitDef(20580, "HUBBLE (HST)", "Space Telescope · S-Band", "হাবল স্পেস টেলিস্কোপ (HST)", 28.469, 98.0, 0.00028, 65.0, 120.0, 15.145, 2461000.5, 2255.500),
        SatelliteOrbitDef(33591, "NOAA-19", "Polar Weather APT · 137.1 MHz", "আবহাওয়া স্যাটেলাইট (NOAA-19)", 99.180, 142.0, 0.00135, 90.0, 210.0, 14.124, 2461000.5, 137.100),
        SatelliteOrbitDef(48274, "TIANGONG (CSS)", "Orbital Research Lab · S-Band", "তিয়ানগং মহাকাশ স্টেশন", 41.474, 312.0, 0.00045, 150.0, 88.0, 15.605, 2461000.5, 2260.000),
        SatelliteOrbitDef(40069, "METEOR-M2", "Weather LRPT · 137.9 MHz", "মিটিওর আবহাওয়া স্যাটেলাইট", 98.540, 260.0, 0.00072, 40.0, 300.0, 14.206, 2461000.5, 137.900),
        SatelliteOrbitDef(28474, "GPS BIIR-13", "MEO Atomic Nav · L1 1575.42 MHz", "জিপিএস ন্যাভিগেশন উপগ্রহ", 55.120, 74.0, 0.00950, 220.0, 15.0, 2.0056, 2461000.5, 1575.420)
    )

    fun propagateAll(
        utcMillis: Long,
        obsLatDeg: Double,
        obsLonDeg: Double,
        obsAltMeters: Double = 15.0
    ): List<SatellitePassSnapshot> {
        return referenceCatalog.map { sat ->
            propagateSatellite(sat, utcMillis, obsLatDeg, obsLonDeg, obsAltMeters)
        }.sortedByDescending { it.elevationDeg }
    }

    fun propagateSatellite(
        sat: SatelliteOrbitDef,
        utcMillis: Long,
        obsLatDeg: Double,
        obsLonDeg: Double,
        obsAltMeters: Double = 15.0
    ): SatellitePassSnapshot {
        val jd = UniversePhysicsEngine.computeJulianDate(utcMillis)
        val dtSec = (jd - sat.epochJd) * 86400.0
        val n0 = sat.meanMotionRevPerDay * 2.0 * PI / 86400.0 // rad/s
        val a = (MU_EARTH_KM3_S2 / (n0 * n0)).pow(1.0 / 3.0) // km
        val e = sat.eccentricity.coerceIn(0.0, 0.9)
        val inc = Math.toRadians(sat.inclinationDeg)
        val p = a * (1.0 - e * e)

        // J2 Secular Nodal Precession & Apsidal Advance
        val j2Factor = -1.5 * n0 * J2 * (RE_KM / p).pow(2)
        val raanDot = j2Factor * cos(inc)
        val argPDot = 0.75 * n0 * J2 * (RE_KM / p).pow(2) * (5.0 * cos(inc) * cos(inc) - 1.0)

        val raan = Math.toRadians(sat.raan0Deg) + raanDot * dtSec
        val argP = Math.toRadians(sat.argPerigee0Deg) + argPDot * dtSec
        val meanAnomaly = (Math.toRadians(sat.meanAnomaly0Deg) + n0 * dtSec) % (2.0 * PI)

        // Solve Kepler's Equation: M = E - e * sin(E)
        var E = meanAnomaly
        repeat(6) {
            val f = E - e * sin(E) - meanAnomaly
            val fp = 1.0 - e * cos(E)
            E -= f / fp
        }

        val cosE = cos(E)
        val sinE = sin(E)
        val sqrt1e2 = sqrt(1.0 - e * e)
        val rOrb = a * (1.0 - e * cosE)
        val xOrb = a * (cosE - e)
        val yOrb = a * sqrt1e2 * sinE

        val eDot = n0 / (1.0 - e * cosE)
        val vxOrb = -a * sinE * eDot
        val vyOrb = a * sqrt1e2 * cosE * eDot

        // Perifocal -> TEME (ECI) rotation
        val cosO = cos(raan); val sinO = sin(raan)
        val cosW = cos(argP); val sinW = sin(argP)
        val cosI = cos(inc); val sinI = sin(inc)

        val px = cosO * cosW - sinO * sinW * cosI
        val py = sinO * cosW + cosO * sinW * cosI
        val pz = sinW * sinI

        val qx = -cosO * sinW - sinO * cosW * cosI
        val qy = -sinO * sinW + cosO * cosW * cosI
        val qz = cosW * sinI

        val xEci = px * xOrb + qx * yOrb
        val yEci = py * xOrb + qy * yOrb
        val zEci = pz * xOrb + qz * yOrb

        val vxEci = px * vxOrb + qx * vyOrb
        val vyEci = py * vxOrb + qy * vyOrb
        val vzEci = pz * vxOrb + qz * vyOrb

        // TEME -> ECEF via GMST
        val dJ2000 = jd - 2451545.0
        val gmstDeg = ((280.46061837 + 360.98564736629 * dJ2000) % 360.0 + 360.0) % 360.0
        val gmst = Math.toRadians(gmstDeg)
        val cosG = cos(gmst)
        val sinG = sin(gmst)

        val xEcef = cosG * xEci + sinG * yEci
        val yEcef = -sinG * xEci + cosG * yEci
        val zEcef = zEci

        // ECEF velocity accounting for Earth rotation omega x r
        val vxRot = vxEci + OMEGA_EARTH_RAD_S * yEci
        val vyRot = vyEci - OMEGA_EARTH_RAD_S * xEci
        val vxEcef = cosG * vxRot + sinG * vyRot
        val vyEcef = -sinG * vxRot + cosG * vyRot
        val vzEcef = vzEci

        // Sub-satellite Lat/Lon & Altitude
        val rhoEcef = sqrt(xEcef * xEcef + yEcef * yEcef)
        val subLatDeg = Math.toDegrees(atan2(zEcef, rhoEcef))
        val subLonDeg = Math.toDegrees(atan2(yEcef, xEcef))
        val altKm = (rOrb - RE_KM).coerceAtLeast(0.0)
        val orbSpeedKmS = sqrt(vxEci * vxEci + vyEci * vyEci + vzEci * vzEci)

        // Observer ECEF (WGS84 ellipsoid)
        val obsLat = Math.toRadians(obsLatDeg)
        val obsLon = Math.toRadians(obsLonDeg)
        val obsH = obsAltMeters / 1000.0
        val f = 1.0 / 298.257223563
        val e2 = f * (2.0 - f)
        val sinLat = sin(obsLat); val cosLat = cos(obsLat)
        val sinLon = sin(obsLon); val cosLon = cos(obsLon)
        val nVal = RE_KM / sqrt(1.0 - e2 * sinLat * sinLat)

        val ox = (nVal + obsH) * cosLat * cosLon
        val oy = (nVal + obsH) * cosLat * sinLon
        val oz = (nVal * (1.0 - e2) + obsH) * sinLat

        val dx = xEcef - ox
        val dy = yEcef - oy
        val dz = zEcef - oz

        // Topocentric SEZ coordinates
        val south = sinLat * cosLon * dx + sinLat * sinLon * dy - cosLat * dz
        val east = -sinLon * dx + cosLon * dy
        val zenith = cosLat * cosLon * dx + cosLat * sinLon * dy + sinLat * dz

        val slantRangeKm = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1.0)
        val rangeRateKmS = (dx * vxEcef + dy * vyEcef + dz * vzEcef) / slantRangeKm
        val elDeg = Math.toDegrees(kotlin.math.asin((zenith / slantRangeKm).coerceIn(-1.0, 1.0))).toFloat()
        var azDeg = Math.toDegrees(atan2(east, -south)).toFloat()
        if (azDeg < 0f) azDeg += 360f

        // Relativistic/Classical Doppler Shift deltaF = -(rangeRate / c) * f0
        val dopplerHz = -(rangeRateKmS / C_KM_S) * (sat.downlinkMhz * 1_000_000.0)

        return SatellitePassSnapshot(
            def = sat,
            azimuthDeg = azDeg,
            elevationDeg = elDeg,
            slantRangeKm = slantRangeKm,
            rangeRateKmS = rangeRateKmS,
            dopplerShiftHz = dopplerHz,
            altitudeKm = altKm,
            subSatLatDeg = subLatDeg,
            subSatLonDeg = subLonDeg,
            orbitalSpeedKmS = orbSpeedKmS,
            isVisibleAboveHorizon = elDeg > 0f
        )
    }
}
