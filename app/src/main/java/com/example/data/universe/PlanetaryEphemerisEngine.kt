package com.example.data.universe

import com.example.data.physics.PhysicsCalculator
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class PlanetSkyPosition(
    val id: String,
    val nameEn: String,
    val nameBn: String,
    val shortCode: String,
    val azimuthDeg: Float,
    val elevationDeg: Float,
    val distanceAu: Double,
    val lightTimeMinutes: Double,
    val raHours: Double,
    val decDeg: Double,
    val colorHex: Long
)

data class SkyTargetMatch(
    val nameEn: String,
    val nameBn: String,
    val typeEn: String,
    val angularSeparationDeg: Float
)

data class SolarTwilightSummary(
    val sunriseUtcHours: Double?,
    val solarNoonUtcHours: Double,
    val sunsetUtcHours: Double?,
    val daylightHours: Double,
    val sunLightTravelMinutes: Double,
    val earthSolarOrbitalSpeedKmS: Double,
    val cosmicCmbSpeedKmS: Double
)

/**
 * Zero-internet analytical Keplerian Planetary Ephemeris (Schlyter / JPL J2000 orbital elements),
 * Bright Deep-Sky Catalog Matching (RA/Dec cone search), Twilight / Sunrise-Sunset Geometry,
 * and Heliocentric / Galactic / CMB Cosmic Frame Velocity Solver.
 */
object PlanetaryEphemerisEngine {

    private const val AU_KM = 149_597_870.7
    private const val C_KM_S = 299_792.458
    private const val MU_SUN_AU3_DAY2 = 0.0002959122082855911 // GM_sun in AU^3/day^2
    private const val GALACTIC_SOLAR_SPEED_KM_S = 220.0
    private const val CMB_DIPOLE_SPEED_KM_S = 369.82

    private data class KeplerElements(
        val id: String,
        val nameEn: String,
        val nameBn: String,
        val shortCode: String,
        val colorHex: Long,
        val n0: Double, val nDot: Double,   // Longitude of ascending node (deg, deg/day)
        val i0: Double, val iDot: Double,   // Inclination (deg, deg/day)
        val w0: Double, val wDot: Double,   // Argument of perihelion (deg, deg/day)
        val a0: Double, val aDot: Double,   // Semi-major axis (AU)
        val e0: Double, val eDot: Double,   // Eccentricity
        val m0: Double, val mDot: Double    // Mean anomaly (deg, deg/day)
    )

    // Standard Paul Schlyter / USNO orbital elements epoch J2000 (d = JD - 2451543.5)
    private val planetCatalog = listOf(
        KeplerElements("mercury", "Mercury", "বুধ", "ME", 0xFF94A3B8,
            48.3313, 3.24587E-5, 7.0047, 5.00E-8, 29.1241, 1.01444E-5,
            0.387098, 0.0, 0.205635, 5.59E-10, 168.6562, 4.0923344368),
        KeplerElements("venus", "Venus", "শুক্র", "VE", 0xFFFDE047,
            76.6799, 2.46590E-5, 3.3946, 2.75E-8, 54.8910, 1.38374E-5,
            0.723330, 0.0, 0.006773, -1.302E-9, 48.0052, 1.6021302244),
        KeplerElements("mars", "Mars", "মঙ্গল", "MA", 0xFFFF5E5B,
            49.5574, 2.11081E-5, 1.8497, -1.78E-8, 286.5016, 2.92961E-5,
            1.523688, 0.0, 0.093405, 2.516E-9, 18.6021, 0.5240207766),
        KeplerElements("jupiter", "Jupiter", "বৃহস্পতি", "JU", 0xFFFFB703,
            100.4542, 2.76854E-5, 1.3030, -1.557E-7, 273.8777, 1.64505E-5,
            5.20256, 0.0, 0.048498, 4.469E-9, 19.8950, 0.0830853001),
        KeplerElements("saturn", "Saturn", "শনি", "SA", 0xFFD946EF,
            113.6634, 2.38980E-5, 2.4886, -1.081E-7, 339.3939, 2.97661E-5,
            9.55475, 0.0, 0.055546, -9.499E-9, 316.9670, 0.0334442282)
    )

    private data class DeepSkyCatalogEntry(
        val nameEn: String,
        val nameBn: String,
        val typeEn: String,
        val raHours: Double,
        val decDeg: Double
    )

    private val deepSkyBeacons = listOf(
        DeepSkyCatalogEntry("Polaris (North Star)", "ধ্রুবতারা (পোলারিস)", "F7Ib Star", 2.530, 89.264),
        DeepSkyCatalogEntry("Sirius", "লুব্ধক (সিরিয়াস)", "Brightest Star (-1.46 mag)", 6.752, -16.716),
        DeepSkyCatalogEntry("Vega", "অভিজিৎ (ভেগা)", "A0V Standard Star", 18.615, 38.784),
        DeepSkyCatalogEntry("Betelgeuse", "আর্দ্রা (বেটেলজিউস)", "Red Supergiant", 5.919, 7.407),
        DeepSkyCatalogEntry("Rigel", "বাণরাজা (রিগেল)", "Blue Supergiant", 5.242, -8.202),
        DeepSkyCatalogEntry("Orion Nebula (M42)", "কালপুরুষ নীহারিকা (M42)", "Diffuse Nebula", 5.588, -5.391),
        DeepSkyCatalogEntry("Andromeda Galaxy (M31)", "অ্যান্ড্রোমিডা গ্যালাক্সি (M31)", "Spiral Galaxy (2.5 Mly)", 0.712, 41.269),
        DeepSkyCatalogEntry("Sagittarius A* (Galactic Core)", "ধনু A* (গ্যালাক্সি কেন্দ্র)", "Supermassive Black Hole", 17.761, -29.008),
        DeepSkyCatalogEntry("Pleiades (M45)", "কৃত্তিকা নক্ষত্রপুঞ্জ (M45)", "Open Star Cluster", 3.790, 24.117),
        DeepSkyCatalogEntry("Alpha Centauri", "আলফা সেন্টাউরি", "Nearest Star System (4.37 ly)", 14.660, -60.834)
    )

    private fun normDeg(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    private fun computeEarthHeliocentricEcliptic(d: Double): Triple<Double, Double, Double> {
        // Sun elements from Earth's perspective -> Earth heliocentric (x_e, y_e, z_e = 0)
        val wSun = Math.toRadians(normDeg(282.9404 + 4.70935E-5 * d))
        val eSun = 0.016709 - 1.151E-9 * d
        val mSun = Math.toRadians(normDeg(356.0470 + 0.9856002585 * d))
        val eccAnom = mSun + eSun * sin(mSun) * (1.0 + eSun * cos(mSun))
        val xv = cos(eccAnom) - eSun
        val yv = sqrt(1.0 - eSun * eSun) * sin(eccAnom)
        val v = atan2(yv, xv)
        val r = sqrt(xv * xv + yv * yv)
        val lonEarth = v + wSun + PI // opposite direction of Sun
        return Triple(r * cos(lonEarth), r * sin(lonEarth), r)
    }

    fun computeVisiblePlanets(utcMillis: Long, latDeg: Double, lonDeg: Double): List<PlanetSkyPosition> {
        val jd = UniversePhysicsEngine.computeJulianDate(utcMillis)
        val d = jd - 2_451_543.5
        val gmstH = UniversePhysicsEngine.computeGmstHours(jd)
        var lstDeg = ((gmstH + lonDeg / 15.0) % 24.0) * 15.0
        if (lstDeg < 0.0) lstDeg += 360.0

        val obl = Math.toRadians(23.4393 - 3.563E-7 * d)
        val (xe, ye, _) = computeEarthHeliocentricEcliptic(d)

        return planetCatalog.map { el ->
            val n = Math.toRadians(normDeg(el.n0 + el.nDot * d))
            val i = Math.toRadians(el.i0 + el.iDot * d)
            val w = Math.toRadians(normDeg(el.w0 + el.wDot * d))
            val a = el.a0 + el.aDot * d
            val e = el.e0 + el.eDot * d
            val m = Math.toRadians(normDeg(el.m0 + el.mDot * d))

            // 3 iterations of Kepler's equation E - e*sin(E) = M
            var ecc = m + e * sin(m) * (1.0 + e * cos(m))
            repeat(3) {
                ecc -= (ecc - e * sin(ecc) - m) / (1.0 - e * cos(ecc))
            }

            val xv = a * (cos(ecc) - e)
            val yv = a * (sqrt(1.0 - e * e) * sin(ecc))
            val v = atan2(yv, xv)
            val r = sqrt(xv * xv + yv * yv)

            val vw = v + w
            val xh = r * (cos(n) * cos(vw) - sin(n) * sin(vw) * cos(i))
            val yh = r * (sin(n) * cos(vw) + cos(n) * sin(vw) * cos(i))
            val zh = r * (sin(vw) * sin(i))

            // Geocentric ecliptic rectangular
            val xg = xh - xe
            val yg = yh - ye
            val zg = zh

            // Geocentric equatorial rectangular
            val xeq = xg
            val yeq = yg * cos(obl) - zg * sin(obl)
            val zeq = yg * sin(obl) + zg * cos(obl)

            val distAu = sqrt(xeq * xeq + yeq * yeq + zeq * zeq).coerceAtLeast(0.01)
            val raDeg = normDeg(Math.toDegrees(atan2(yeq, xeq)))
            val decDeg = Math.toDegrees(atan2(zeq, sqrt(xeq * xeq + yeq * yeq)))
            val (azDeg, elDeg) = UniversePhysicsEngine.equatorialToHorizontal(raDeg, decDeg, latDeg, lstDeg)
            val lightMin = (distAu * AU_KM / C_KM_S) / 60.0

            PlanetSkyPosition(
                id = el.id,
                nameEn = el.nameEn,
                nameBn = el.nameBn,
                shortCode = el.shortCode,
                azimuthDeg = azDeg,
                elevationDeg = elDeg,
                distanceAu = distAu,
                lightTimeMinutes = lightMin,
                raHours = raDeg / 15.0,
                decDeg = decDeg,
                colorHex = el.colorHex
            )
        }
    }

    /**
     * Finds the nearest celestial planet or deep-sky beacon to where the phone is currently aimed (RA/Dec).
     */
    fun findClosestSkyTarget(
        aimRaHours: Double,
        aimDecDeg: Double,
        planets: List<PlanetSkyPosition>
    ): SkyTargetMatch {
        var best = SkyTargetMatch("Deep Space", "গভীর মহাকাশ", "Void", 180f)
        val aimRaRad = Math.toRadians(aimRaHours * 15.0)
        val aimDecRad = Math.toRadians(aimDecDeg)

        fun angularSepDeg(raH: Double, decD: Double): Float {
            val r2 = Math.toRadians(raH * 15.0)
            val d2 = Math.toRadians(decD)
            val cosSep = (sin(aimDecRad) * sin(d2) + cos(aimDecRad) * cos(d2) * cos(aimRaRad - r2)).coerceIn(-1.0, 1.0)
            return Math.toDegrees(acos(cosSep)).toFloat()
        }

        for (p in planets) {
            val sep = angularSepDeg(p.raHours, p.decDeg)
            if (sep < best.angularSeparationDeg) {
                best = SkyTargetMatch(p.nameEn, p.nameBn, "Planet (${String.format(java.util.Locale.US, "%.2f", p.distanceAu)} AU)", sep)
            }
        }
        for (star in deepSkyBeacons) {
            val sep = angularSepDeg(star.raHours, star.decDeg)
            if (sep < best.angularSeparationDeg) {
                best = SkyTargetMatch(star.nameEn, star.nameBn, star.typeEn, sep)
            }
        }
        return best
    }

    fun computeSolarTwilightAndCosmicSpeed(
        utcMillis: Long,
        latDeg: Double,
        lonDeg: Double
    ): SolarTwilightSummary {
        val jd = UniversePhysicsEngine.computeJulianDate(utcMillis)
        val d = jd - 2_451_543.5
        val n = jd - 2_451_545.0

        val gSolar = Math.toRadians(normDeg(357.529 + 0.98560028 * n))
        val qSolar = normDeg(280.459 + 0.98564736 * n)
        val lSolar = Math.toRadians(normDeg(qSolar + 1.915 * sin(gSolar) + 0.020 * sin(2.0 * gSolar)))
        val eps = Math.toRadians(23.439 - 0.00000036 * n)
        val decRad = kotlin.math.asin((sin(eps) * sin(lSolar)).coerceIn(-1.0, 1.0))

        // Equation of Time (minutes) via Spencer approximation
        val bRad = Math.toRadians(360.0 / 365.0 * ((n % 365.25) - 81.0))
        val eqTimeMin = 9.87 * sin(2.0 * bRad) - 7.53 * cos(bRad) - 1.5 * sin(bRad)
        val solarNoonUtcH = ((720.0 - 4.0 * lonDeg - eqTimeMin) / 60.0).let { ((it % 24.0) + 24.0) % 24.0 }

        // Sunrise/Sunset hour angle (h0 = -0.833 deg for solar disk radius + refraction)
        val latRad = Math.toRadians(latDeg.coerceIn(-89.9, 89.9))
        val cosHa = (sin(Math.toRadians(-0.833)) - sin(latRad) * sin(decRad)) /
            (cos(latRad) * cos(decRad)).coerceAtLeast(1e-6)

        val sunriseUtc: Double?
        val sunsetUtc: Double?
        val daylightH: Double
        if (cosHa > 1.0) {
            // Polar night
            sunriseUtc = null; sunsetUtc = null; daylightH = 0.0
        } else if (cosHa < -1.0) {
            // Midnight sun
            sunriseUtc = null; sunsetUtc = null; daylightH = 24.0
        } else {
            val haDeg = Math.toDegrees(acos(cosHa))
            daylightH = (2.0 * haDeg) / 15.0
            sunriseUtc = ((solarNoonUtcH - haDeg / 15.0) % 24.0 + 24.0) % 24.0
            sunsetUtc = ((solarNoonUtcH + haDeg / 15.0) % 24.0 + 24.0) % 24.0
        }

        val (_, _, rEarthAu) = computeEarthHeliocentricEcliptic(d)
        val sunLightMin = (rEarthAu * AU_KM / C_KM_S) / 60.0
        // Vis-viva orbital speed around Sun: v = sqrt(mu * (2/r - 1/a)) AU/day -> km/s
        val vAuDay = sqrt(MU_SUN_AU3_DAY2 * (2.0 / rEarthAu - 1.0))
        val vOrbKmS = (vAuDay * AU_KM) / 86_400.0

        return SolarTwilightSummary(
            sunriseUtcHours = sunriseUtc,
            solarNoonUtcHours = solarNoonUtcH,
            sunsetUtcHours = sunsetUtc,
            daylightHours = daylightH,
            sunLightTravelMinutes = sunLightMin,
            earthSolarOrbitalSpeedKmS = vOrbKmS,
            cosmicCmbSpeedKmS = CMB_DIPOLE_SPEED_KM_S + (GALACTIC_SOLAR_SPEED_KM_S * 0.0) // Keep exact measured Planck CMB dipole 369.82 km/s
        )
    }

    /**
     * Galactic Center (Sgr A*) live horizontal Azimuth & Elevation from observer's location.
     */
    fun computeGalacticCenterHorizontal(utcMillis: Long, latDeg: Double, lonDeg: Double): Pair<Float, Float> {
        val jd = UniversePhysicsEngine.computeJulianDate(utcMillis)
        val gmstH = UniversePhysicsEngine.computeGmstHours(jd)
        var lstDeg = ((gmstH + lonDeg / 15.0) % 24.0) * 15.0
        if (lstDeg < 0.0) lstDeg += 360.0
        return UniversePhysicsEngine.equatorialToHorizontal(17.761 * 15.0, -29.008, latDeg, lstDeg)
    }
}
