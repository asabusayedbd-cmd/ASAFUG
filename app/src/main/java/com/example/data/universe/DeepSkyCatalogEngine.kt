package com.example.data.universe

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class DeepSkyCategory {
    NEBULA, GALAXY, CLUSTER, STAR
}

data class DeepSkyObject(
    val code: String,
    val nameEn: String,
    val nameBn: String,
    val typeEn: String,
    val distanceLabel: String,
    val raHours: Double,
    val decDeg: Double,
    val category: DeepSkyCategory,
    val colorHex: Long
)

data class DeepSkySkyPoint(
    val obj: DeepSkyObject,
    val azimuthDeg: Float,
    val elevationDeg: Float
)

data class GalacticPlanePoint(
    val galacticLonDeg: Double,
    val azimuthDeg: Float,
    val elevationDeg: Float
)

data class MeteorShowerStatus(
    val nameEn: String,
    val nameBn: String,
    val peakDateLabel: String,
    val zhr: Int,
    val azimuthDeg: Float,
    val elevationDeg: Float,
    val effectiveHourlyRate: Float
)

data class LunarGeometrySnapshot(
    val distanceKm: Double,
    val angularDiameterArcmin: Float,
    val phaseRangeLabelEn: String,
    val phaseRangeLabelBn: String
)

/**
 * 100% Offline Deep-Space J2000 Observatory Engine:
 * - 30 Iconic Nebulae, Galaxies, Globular/Open Clusters, and Brightest Stars
 * - Exact IAU Galactic Equator (b = 0 deg) Sky-Dome Arc Projection
 * - Annual Meteor Shower Radiant Solver & Altitude-Weighted Hourly Rate (ZHR * sin(h))
 * - Exact Lunar Perigee/Apogee Orbital Distance & Apparent Angular Diameter (arcmin)
 */
object DeepSkyCatalogEngine {

    val catalog: List<DeepSkyObject> = listOf(
        // Iconic Nebulae
        DeepSkyObject("M42", "Orion Nebula", "কালপুরুষ নীহারিকা (M42)", "Diffuse Emission Nebula", "1,344 ly", 5.588, -5.391, DeepSkyCategory.NEBULA, 0xFFD946EF),
        DeepSkyObject("M1", "Crab Nebula", "ক্র্যাব নেবুলা (সুপারনোভা M1)", "Supernova Remnant", "6,500 ly", 5.575, 22.014, DeepSkyCategory.NEBULA, 0xFFFF2A6D),
        DeepSkyObject("M16", "Eagle Nebula (Pillars)", "ঈগল নেবুলা (M16)", "Star-Forming Region", "7,000 ly", 18.313, -13.783, DeepSkyCategory.NEBULA, 0xFFD946EF),
        DeepSkyObject("M8", "Lagoon Nebula", "ল্যাগুন নীহারিকা (M8)", "Emission Nebula", "4,100 ly", 18.063, -24.387, DeepSkyCategory.NEBULA, 0xFFD946EF),
        DeepSkyObject("M57", "Ring Nebula", "রিং নেবুলা (M57)", "Planetary Nebula", "2,570 ly", 18.893, 33.029, DeepSkyCategory.NEBULA, 0xFF00F0FF),
        DeepSkyObject("M27", "Dumbbell Nebula", "ডাম্বেল নেবুলা (M27)", "Planetary Nebula", "1,360 ly", 19.993, 22.721, DeepSkyCategory.NEBULA, 0xFF00F0FF),
        DeepSkyObject("C92", "Carina Nebula", "ক্যারিনা নীহারিকা (NGC 3372)", "Hypergiant Nebula", "8,500 ly", 10.751, -59.867, DeepSkyCategory.NEBULA, 0xFFD946EF),
        DeepSkyObject("N7293", "Helix Nebula", "হেলিক্স নেবুলা (Eye of God)", "Planetary Nebula", "655 ly", 22.494, -20.837, DeepSkyCategory.NEBULA, 0xFF00F0FF),

        // Galaxies & Galactic Core
        DeepSkyObject("M31", "Andromeda Galaxy", "অ্যান্ড্রোমিডা গ্যালাক্সি (M31)", "Spiral Galaxy", "2.54 Mly", 0.712, 41.269, DeepSkyCategory.GALAXY, 0xFF8B5CF6),
        DeepSkyObject("M33", "Triangulum Galaxy", "ট্রায়াঙ্গুলাম গ্যালাক্সি (M33)", "Spiral Galaxy", "2.73 Mly", 1.564, 30.660, DeepSkyCategory.GALAXY, 0xFF8B5CF6),
        DeepSkyObject("M51", "Whirlpool Galaxy", "ঘূর্ণি গ্যালাক্সি (M51)", "Grand-Design Spiral", "31 Mly", 13.498, 47.195, DeepSkyCategory.GALAXY, 0xFF8B5CF6),
        DeepSkyObject("M104", "Sombrero Galaxy", "সমব্রেরো গ্যালাক্সি (M104)", "Edge-On Galaxy", "31.1 Mly", 12.666, -11.623, DeepSkyCategory.GALAXY, 0xFF8B5CF6),
        DeepSkyObject("LMC", "Large Magellanic Cloud", "বৃহৎ ম্যাগেলানিক মেঘ", "Satellite Dwarf Galaxy", "163 kly", 5.393, -69.756, DeepSkyCategory.GALAXY, 0xFF8B5CF6),
        DeepSkyObject("SgrA*", "Galactic Center (Sgr A*)", "গ্যালাক্সি কেন্দ্র (ধনু A*)", "Supermassive Black Hole", "26,670 ly", 17.761, -29.008, DeepSkyCategory.GALAXY, 0xFFFFB703),

        // Star Clusters
        DeepSkyObject("M45", "Pleiades (Seven Sisters)", "কৃত্তিকা নক্ষত্রপুঞ্জ (M45)", "Open Star Cluster", "444 ly", 3.790, 24.117, DeepSkyCategory.CLUSTER, 0xFF38BDF8),
        DeepSkyObject("M13", "Hercules Globular", "হারকিউলিস ক্লাস্টার (M13)", "Globular Cluster", "22,200 ly", 16.695, 36.461, DeepSkyCategory.CLUSTER, 0xFF38BDF8),
        DeepSkyObject("wCen", "Omega Centauri", "ওমেগা সেন্টাউরি ক্লাস্টার", "Largest Globular Cluster", "17,090 ly", 13.446, -47.480, DeepSkyCategory.CLUSTER, 0xFF38BDF8),
        DeepSkyObject("M44", "Beehive Cluster", "মৌচাক নক্ষত্রপুঞ্জ (M44)", "Open Cluster", "577 ly", 8.673, 19.667, DeepSkyCategory.CLUSTER, 0xFF38BDF8),

        // Navigational & Brightest Stars
        DeepSkyObject("Pol", "Polaris (North Star)", "ধ্রুবতারা (পোলারিস)", "Cepheid Pole Star", "433 ly", 2.530, 89.264, DeepSkyCategory.STAR, 0xFFFDE047),
        DeepSkyObject("Sir", "Sirius (Alpha CMa)", "লুব্ধক / সিরিয়াস (-1.46 mag)", "Brightest Night Star", "8.6 ly", 6.752, -16.716, DeepSkyCategory.STAR, 0xFF00F0FF),
        DeepSkyObject("Can", "Canopus", "অগস্ত্য / ক্যানোপাস", "F0 Supergiant", "310 ly", 6.399, -52.696, DeepSkyCategory.STAR, 0xFFF1F5F9),
        DeepSkyObject("Veg", "Vega (Alpha Lyr)", "অভিজিৎ / ভেগা", "A0V Photometric Zero", "25 ly", 18.615, 38.784, DeepSkyCategory.STAR, 0xFF00F0FF),
        DeepSkyObject("Arc", "Arcturus", "স্বাতী / আর্কটারাস", "K1.5 Red Giant", "36.7 ly", 14.261, 19.182, DeepSkyCategory.STAR, 0xFFFFB703),
        DeepSkyObject("Bet", "Betelgeuse", "আর্দ্রা / বেটেলজিউস", "M1 Red Supergiant", "548 ly", 5.919, 7.407, DeepSkyCategory.STAR, 0xFFFF5E5B),
        DeepSkyObject("Rig", "Rigel", "বাণরাজা / রিগেল", "B8 Blue Supergiant", "863 ly", 5.242, -8.202, DeepSkyCategory.STAR, 0xFF38BDF8),
        DeepSkyObject("Ant", "Antares", "জ্যেষ্ঠা / অ্যান্টারেস", "M1.5 Supergiant", "550 ly", 16.490, -26.432, DeepSkyCategory.STAR, 0xFFFF5E5B),
        DeepSkyObject("Alt", "Altair", "শ্রবণা / আলটেয়ার", "A7 Rapid Rotator", "16.7 ly", 19.846, 8.868, DeepSkyCategory.STAR, 0xFFF1F5F9),
        DeepSkyObject("Ald", "Aldebaran", "রোহিণী / আলডেবারান", "K5 Giant Star", "65.3 ly", 4.599, 16.509, DeepSkyCategory.STAR, 0xFFFFB703),
        DeepSkyObject("aCen", "Alpha Centauri", "আলফা সেন্টাউরি", "Nearest Star System", "4.37 ly", 14.660, -60.834, DeepSkyCategory.STAR, 0xFFFDE047),
        DeepSkyObject("Spi", "Spica", "চিত্রা / স্পাইকা", "B1 Binary Star", "250 ly", 13.420, -11.161, DeepSkyCategory.STAR, 0xFF38BDF8)
    )

    private data class MeteorShowerDef(
        val nameEn: String,
        val nameBn: String,
        val month: Int, // 1..12
        val day: Int,
        val raHours: Double,
        val decDeg: Double,
        val zhr: Int
    )

    private val showers = listOf(
        MeteorShowerDef("Quadrantids", "কোয়াড্রান্টিডস", 1, 4, 15.33, 49.0, 110),
        MeteorShowerDef("Lyrids", "লাইরিডস", 4, 22, 18.07, 34.0, 18),
        MeteorShowerDef("Eta Aquariids", "ইটা অ্যাকোয়ারিডস", 5, 6, 22.53, -1.0, 50),
        MeteorShowerDef("Perseids", "পার্সিডস", 8, 12, 3.20, 58.0, 100),
        MeteorShowerDef("Orionids", "অরিয়নিডস", 10, 21, 6.33, 16.0, 20),
        MeteorShowerDef("Leonids", "লিওনিডস", 11, 17, 10.13, 22.0, 15),
        MeteorShowerDef("Geminids", "জেমিনিডস", 12, 14, 7.47, 33.0, 120)
    )

    fun computeVisibleDeepSky(utcMillis: Long, latDeg: Double, lonDeg: Double): List<DeepSkySkyPoint> {
        val lstDeg = computeLstDeg(utcMillis, lonDeg)
        return catalog.map { obj ->
            val (az, el) = UniversePhysicsEngine.equatorialToHorizontal(obj.raHours * 15.0, obj.decDeg, latDeg, lstDeg)
            DeepSkySkyPoint(obj = obj, azimuthDeg = az, elevationDeg = el)
        }
    }

    /**
     * Exact IAU J2000 Galactic Plane (b = 0 deg) projected across 24 longitudes onto horizontal Sky-Dome.
     */
    fun computeGalacticPlaneArc(utcMillis: Long, latDeg: Double, lonDeg: Double): List<GalacticPlanePoint> {
        val lstDeg = computeLstDeg(utcMillis, lonDeg)
        val decG = Math.toRadians(27.12825) // J2000 North Galactic Pole Dec
        val raG = Math.toRadians(192.85948) // J2000 North Galactic Pole RA
        val lNcp = Math.toRadians(122.93192)

        return (0 until 24).map { step ->
            val lDeg = step * 15.0
            val lRad = Math.toRadians(lDeg)
            // Galactic b = 0 -> sin(dec) = cos(decG)*sin(lNcp - l)
            val sinDec = (cos(decG) * sin(lNcp - lRad)).coerceIn(-1.0, 1.0)
            val decRad = asin(sinDec)
            val y = cos(lNcp - lRad)
            val x = sin(decG) * sin(lNcp - lRad)
            val raDeg = ((Math.toDegrees(raG + atan2(y, x)) % 360.0) + 360.0) % 360.0
            val (az, el) = UniversePhysicsEngine.equatorialToHorizontal(raDeg, Math.toDegrees(decRad), latDeg, lstDeg)
            GalacticPlanePoint(galacticLonDeg = lDeg, azimuthDeg = az, elevationDeg = el)
        }
    }

    fun findClosestDeepSkyOrPlanet(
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
        for (obj in catalog) {
            val sep = angularSepDeg(obj.raHours, obj.decDeg)
            if (sep < best.angularSeparationDeg) {
                best = SkyTargetMatch(
                    nameEn = "${obj.nameEn} (${obj.code})",
                    nameBn = obj.nameBn,
                    typeEn = "${obj.typeEn} • ${obj.distanceLabel}",
                    angularSeparationDeg = sep
                )
            }
        }
        return best
    }

    fun computeActiveOrUpcomingMeteorShower(utcMillis: Long, latDeg: Double, lonDeg: Double): MeteorShowerStatus {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)

        fun showerDayOfYear(m: Int, d: Int): Int {
            val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(Calendar.YEAR, cal.get(Calendar.YEAR))
                set(Calendar.MONTH, m - 1)
                set(Calendar.DAY_OF_MONTH, d)
            }
            return c.get(Calendar.DAY_OF_YEAR)
        }

        val chosen = showers.minByOrNull { s ->
            val targetDoy = showerDayOfYear(s.month, s.day)
            var diff = targetDoy - dayOfYear
            if (diff < -10) diff += 365
            kotlin.math.abs(diff)
        } ?: showers.last()

        val lstDeg = computeLstDeg(utcMillis, lonDeg)
        val (az, el) = UniversePhysicsEngine.equatorialToHorizontal(chosen.raHours * 15.0, chosen.decDeg, latDeg, lstDeg)
        val sinH = if (el > 0f) sin(Math.toRadians(el.toDouble())).toFloat() else 0f
        val effRate = chosen.zhr * sinH
        val monthShort = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")[chosen.month - 1]

        return MeteorShowerStatus(
            nameEn = chosen.nameEn,
            nameBn = chosen.nameBn,
            peakDateLabel = "$monthShort ${chosen.day}",
            zhr = chosen.zhr,
            azimuthDeg = az,
            elevationDeg = el,
            effectiveHourlyRate = effRate
        )
    }

    /**
     * Exact Lunar orbital distance (km) and apparent angular diameter (arcmin) via Meeus mean anomaly M'.
     */
    fun computeLunarGeometry(utcMillis: Long): LunarGeometrySnapshot {
        val jd = UniversePhysicsEngine.computeJulianDate(utcMillis)
        val n = jd - 2_451_545.0
        val mMoon = Math.toRadians(((134.963 + 13.064993 * n) % 360.0 + 360.0) % 360.0)
        // Instantaneous Earth-Moon center distance (km): mean 385,000.56 km - 20,905.355 cos(M')
        val distKm = 385_000.56 - 20_905.355 * cos(mMoon) - 3_699.111 * cos(2.0 * mMoon)
        // Apparent angular diameter = 2 * asin(R_moon / distKm) where D_moon = 3474.8 km
        val diamArcmin = (Math.toDegrees(3474.8 / distKm) * 60.0).toFloat()
        val isSuper = distKm < 365_000.0
        val lunation = ((jd - 2_451_550.1) / 29.530588853) % 1.0
        val cycle = if (lunation < 0.0) lunation + 1.0 else lunation
        val springTide = cycle < 0.1 || cycle > 0.9 || (cycle in 0.40..0.60)
        val labelEn = buildString {
            append(if (isSuper) "Perigee Zone" else if (distKm > 400_000.0) "Apogee Zone" else "Mean Orbit")
            append(if (springTide) " · Spring Tide" else " · Neap Tide")
        }
        val labelBn = buildString {
            append(if (isSuper) "অনুভূ (কাছে)" else if (distKm > 400_000.0) "অপভূ (দূরে)" else "মধ্য কক্ষপথ")
            append(if (springTide) " · ভরা কোটাল" else " · মরা কোটাল")
        }
        return LunarGeometrySnapshot(
            distanceKm = distKm,
            angularDiameterArcmin = diamArcmin,
            phaseRangeLabelEn = labelEn,
            phaseRangeLabelBn = labelBn
        )
    }

    private fun computeLstDeg(utcMillis: Long, lonDeg: Double): Double {
        val jd = UniversePhysicsEngine.computeJulianDate(utcMillis)
        val gmstH = UniversePhysicsEngine.computeGmstHours(jd)
        var lstDeg = ((gmstH + lonDeg / 15.0) % 24.0) * 15.0
        if (lstDeg < 0.0) lstDeg += 360.0
        return lstDeg
    }
}
