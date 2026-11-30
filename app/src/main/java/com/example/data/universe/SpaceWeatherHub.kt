package com.example.data.universe

import com.example.data.physics.PhysicsCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class NearEarthAsteroidPass(
    val designation: String,
    val closeApproachTimeUtc: String,
    val missDistanceLunarDistances: Double,
    val missDistanceKm: Double,
    val relativeVelocityKmS: Double
)

data class SpaceWeatherState(
    val isLoading: Boolean = false,
    val isOnlineData: Boolean = false,
    val statusNote: String = "IDLE",
    val issLatitude: Double? = null,
    val issLongitude: Double? = null,
    val issAltitudeKm: Double? = null,
    val issVelocityKmh: Double? = null,
    val issVisibility: String = "",
    val issSlantRangeKm: Double? = null,
    val issAzimuthDeg: Float? = null,
    val issElevationDeg: Float? = null,
    val kpIndex: Float? = null,
    val stormLevel: String = "",
    val solarWindSpeedKmS: Float? = null,
    val solarWindDensityPcm3: Float? = null,
    val imfBzNt: Float? = null,
    val imfBtNt: Float? = null,
    val closestAsteroid: NearEarthAsteroidPass? = null,
    val lastUpdatedMs: Long = 0L
)

/**
 * Real-Time Orbital Space Station (ISS) + NOAA SWPC Kp/Solar-Wind/IMF + NASA JPL Near-Earth Asteroid Feed.
 * Strictly uses live HTTPS API responses (zero API keys needed); never invents fake data when offline.
 */
class SpaceWeatherHub {

    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(SpaceWeatherState())
    val state: StateFlow<SpaceWeatherState> = _state.asStateFlow()

    private var fetchJob: Job? = null

    fun refresh(scope: CoroutineScope, userLat: Double, userLon: Double, hasGpsFix: Boolean) {
        if (_state.value.isLoading) return
        fetchJob?.cancel()
        fetchJob = scope.launch(Dispatchers.IO) {
            _state.value = _state.value.copy(isLoading = true, statusNote = "FETCHING_LIVE_TELEMETRY")

            var issLat: Double? = null
            var issLon: Double? = null
            var issAltKm: Double? = null
            var issVelKmh: Double? = null
            var issVis = ""

            try {
                val issReq = Request.Builder()
                    .url("https://api.wheretheiss.at/v1/satellites/25544")
                    .header("User-Agent", "OmniSense-Android/1.0")
                    .build()
                client.newCall(issReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        issLat = json.optDouble("latitude").takeIf { !it.isNaN() }
                        issLon = json.optDouble("longitude").takeIf { !it.isNaN() }
                        issAltKm = json.optDouble("altitude").takeIf { !it.isNaN() }
                        issVelKmh = json.optDouble("velocity").takeIf { !it.isNaN() }
                        issVis = json.optString("visibility", "")
                    }
                }
            } catch (_: Exception) {}

            var kpVal: Float? = null
            try {
                val kpReq = Request.Builder()
                    .url("https://services.swpc.noaa.gov/products/noaa-planetary-k-index.json")
                    .header("User-Agent", "OmniSense-Android/1.0")
                    .build()
                client.newCall(kpReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        if (arr.length() > 1) {
                            val lastRow = arr.getJSONArray(arr.length() - 1)
                            kpVal = lastRow.optString(1).toFloatOrNull()
                        }
                    }
                }
            } catch (_: Exception) {}

            // Live DSCOVR/ACE Solar Wind Plasma (density p/cm3, speed km/s)
            var solarWindSpeed: Float? = null
            var solarWindDensity: Float? = null
            try {
                val windReq = Request.Builder()
                    .url("https://services.swpc.noaa.gov/products/solar-wind/plasma-1-day.json")
                    .header("User-Agent", "OmniSense-Android/1.0")
                    .build()
                client.newCall(windReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        for (idx in arr.length() - 1 downTo 1) {
                            val row = arr.getJSONArray(idx)
                            val spd = row.optString(2).toFloatOrNull()
                            val den = row.optString(1).toFloatOrNull()
                            if (spd != null) {
                                solarWindSpeed = spd
                                solarWindDensity = den
                                break
                            }
                        }
                    }
                }
            } catch (_: Exception) {}

            // Live Interplanetary Magnetic Field (IMF Bz, Bt in nT)
            var imfBz: Float? = null
            var imfBt: Float? = null
            try {
                val magReq = Request.Builder()
                    .url("https://services.swpc.noaa.gov/products/solar-wind/mag-1-day.json")
                    .header("User-Agent", "OmniSense-Android/1.0")
                    .build()
                client.newCall(magReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        for (idx in arr.length() - 1 downTo 1) {
                            val row = arr.getJSONArray(idx)
                            val bz = row.optString(3).toFloatOrNull()
                            val bt = row.optString(6).toFloatOrNull()
                            if (bz != null) {
                                imfBz = bz
                                imfBt = bt
                                break
                            }
                        }
                    }
                }
            } catch (_: Exception) {}

            // NASA JPL CNEOS Near-Earth Asteroid Close-Approach API (Public, no API key)
            var asteroid: NearEarthAsteroidPass? = null
            try {
                val cadReq = Request.Builder()
                    .url("https://ssd-api.jpl.nasa.gov/cad.api?date-min=now&date-max=+7&dist-max=0.05&sort=dist")
                    .header("User-Agent", "OmniSense-Android/1.0")
                    .build()
                client.newCall(cadReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        asteroid = parseJplCadJson(resp.body?.string().orEmpty())
                    }
                }
            } catch (_: Exception) {}

            val latVal = issLat
            val lonVal = issLon
            val altVal = issAltKm
            val gotAny = (latVal != null && lonVal != null) || kpVal != null || solarWindSpeed != null || asteroid != null
            var slantRangeKm: Double? = null
            var azDeg: Float? = null
            var elDeg: Float? = null
            if (hasGpsFix && latVal != null && lonVal != null && altVal != null) {
                val pass = computeSatelliteLookAngles(
                    obsLat = userLat,
                    obsLon = userLon,
                    satLat = latVal,
                    satLon = lonVal,
                    satAltKm = altVal
                )
                slantRangeKm = pass.first
                azDeg = pass.second
                elDeg = pass.third
            }

            val storm = kpVal?.let {
                when {
                    it >= 8f -> "G4/G5 Severe Storm"
                    it >= 7f -> "G3 Strong Storm"
                    it >= 6f -> "G2 Moderate Storm"
                    it >= 5f -> "G1 Minor Storm"
                    else -> "Quiet / Nominal (G0)"
                }
            } ?: ""

            _state.value = SpaceWeatherState(
                isLoading = false,
                isOnlineData = gotAny,
                statusNote = if (gotAny) "LIVE_SYNC" else "OFFLINE_NO_NETWORK",
                issLatitude = latVal,
                issLongitude = lonVal,
                issAltitudeKm = altVal,
                issVelocityKmh = issVelKmh,
                issVisibility = issVis,
                issSlantRangeKm = slantRangeKm,
                issAzimuthDeg = azDeg,
                issElevationDeg = elDeg,
                kpIndex = kpVal,
                stormLevel = storm,
                solarWindSpeedKmS = solarWindSpeed,
                solarWindDensityPcm3 = solarWindDensity,
                imfBzNt = imfBz,
                imfBtNt = imfBt,
                closestAsteroid = asteroid,
                lastUpdatedMs = System.currentTimeMillis()
            )
        }
    }

    companion object {
        private const val AU_KM = 149_597_870.7
        private const val LUNAR_DISTANCE_KM = 384_400.0

        fun parseJplCadJson(rawJson: String): NearEarthAsteroidPass? {
            if (rawJson.isBlank()) return null
            return try {
                val root = JSONObject(rawJson)
                val fields = root.optJSONArray("fields") ?: return null
                val data = root.optJSONArray("data") ?: return null
                if (data.length() == 0) return null

                val fieldMap = mutableMapOf<String, Int>()
                for (i in 0 until fields.length()) {
                    fieldMap[fields.getString(i)] = i
                }
                val row = data.getJSONArray(0)
                val des = row.optString(fieldMap["des"] ?: 0, "")
                val cd = row.optString(fieldMap["cd"] ?: 3, "")
                val distAu = row.optString(fieldMap["dist"] ?: 4, "").toDoubleOrNull() ?: return null
                val vRel = row.optString(fieldMap["v_rel"] ?: 7, "").toDoubleOrNull() ?: 0.0
                val distKm = distAu * AU_KM
                val distLd = distKm / LUNAR_DISTANCE_KM

                NearEarthAsteroidPass(
                    designation = des,
                    closeApproachTimeUtc = cd,
                    missDistanceLunarDistances = distLd,
                    missDistanceKm = distKm,
                    relativeVelocityKmS = vRel
                )
            } catch (_: Exception) {
                null
            }
        }

        /**
         * Exact 3D spherical ECEF look-angle solver from observer (lat, lon) to orbital spacecraft (lat, lon, altKm).
         * Returns Triple(slantRangeKm, azimuthDeg, elevationDeg).
         */
        fun computeSatelliteLookAngles(
            obsLat: Double,
            obsLon: Double,
            satLat: Double,
            satLon: Double,
            satAltKm: Double
        ): Triple<Double, Float, Float> {
            val reKm = PhysicsCalculator.EARTH_EQUATORIAL_RADIUS_M / 1000.0
            val rSat = reKm + satAltKm

            val phiO = Math.toRadians(obsLat)
            val lamO = Math.toRadians(obsLon)
            val phiS = Math.toRadians(satLat)
            val lamS = Math.toRadians(satLon)

            val xo = reKm * cos(phiO) * cos(lamO)
            val yo = reKm * cos(phiO) * sin(lamO)
            val zo = reKm * sin(phiO)

            val xs = rSat * cos(phiS) * cos(lamS)
            val ys = rSat * cos(phiS) * sin(lamS)
            val zs = rSat * sin(phiS)

            val dx = xs - xo
            val dy = ys - yo
            val dz = zs - zo
            val slantKm = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.1)

            // ENU topocentric transform
            val east = -sin(lamO) * dx + cos(lamO) * dy
            val north = -sin(phiO) * cos(lamO) * dx - sin(phiO) * sin(lamO) * dy + cos(phiO) * dz
            val up = cos(phiO) * cos(lamO) * dx + cos(phiO) * sin(lamO) * dy + sin(phiO) * dz

            val az = ((Math.toDegrees(atan2(east, north)) % 360.0) + 360.0) % 360.0
            val el = Math.toDegrees(asin((up / slantKm).coerceIn(-1.0, 1.0)))
            return Triple(slantKm, az.toFloat(), el.toFloat())
        }
    }
}
