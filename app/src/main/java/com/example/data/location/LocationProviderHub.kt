package com.example.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.GnssMeasurement
import android.location.GnssMeasurementsEvent
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.data.science.DualBandCarrierSample
import com.example.data.science.GnssFrontierMetrology
import com.example.data.science.GnssMetrologyState
import com.example.data.sensor.SensorManagerHub
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class GnssSatellitePoint(
    val svid: Int,
    val constellation: String,
    val azimuthDeg: Float,
    val elevationDeg: Float,
    val cn0DbHz: Float,
    val usedInFix: Boolean,
    val hasL5: Boolean
)

class LocationProviderHub(
    private val context: Context,
    private val sensorHub: SensorManagerHub
) {
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)
    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val _hasPermission = MutableStateFlow(false)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private val _gnssSatellites = MutableStateFlow<List<GnssSatellitePoint>>(emptyList())
    val gnssSatellites: StateFlow<List<GnssSatellitePoint>> = _gnssSatellites.asStateFlow()

    private val gnssMetrology = GnssFrontierMetrology()
    val metrologyState: StateFlow<GnssMetrologyState> = gnssMetrology.state

    private var locationCallback: LocationCallback? = null
    private var nativeListener: LocationListener? = null
    private var gnssCallback: GnssStatus.Callback? = null
    private var gnssMeasurementsCallback: GnssMeasurementsEvent.Callback? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var hubScope: CoroutineScope? = null

    private var lastGeocodedLat = 0.0
    private var lastGeocodedLon = 0.0
    private var lastGeocodeAttemptMs = 0L
    private var preferBangla = true

    private var lastLocation: Location? = null
    private var lastProviderLabel: String = "GPS"

    private var cachedPlaceName = ""
    private var cachedFullAddress = ""
    private var cachedPlaceSource = ""
    private var cachedIsOnline = false

    fun checkPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val granted = fine || coarse
        _hasPermission.value = granted
        return granted
    }

    fun setPreferredLanguage(bangla: Boolean) {
        if (preferBangla == bangla) return
        preferBangla = bangla
        val loc = lastLocation ?: return
        if (isNetworkAvailable()) {
            lastGeocodeAttemptMs = 0L
            resolvePlaceName(loc, lastProviderLabel, forceOnline = true)
        }
    }

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope) {
        hubScope = scope
        if (!checkPermission()) return

        stop()

        // 1. Try Fused Location Provider
        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { loc: Location? ->
                loc?.let { handleLocationUpdate(it, "Fused") }
            }

            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000)
                .setMinUpdateIntervalMillis(1500)
                .build()

            locationCallback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.let { handleLocationUpdate(it, "Fused GPS") }
                }
            }
            fusedLocationClient.requestLocationUpdates(request, locationCallback!!, context.mainLooper)
        } catch (_: Exception) {}

        // 2. Also attach native LocationManager GPS/Network fallback
        try {
            val listener = LocationListener { loc ->
                handleLocationUpdate(loc, loc.provider?.uppercase() ?: "GPS")
            }
            nativeListener = listener
            if (locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true) {
                locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?.let { handleLocationUpdate(it, "GPS") }
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    3000L,
                    1f,
                    listener,
                    context.mainLooper
                )
            }
            if (locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true) {
                locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    ?.let { handleLocationUpdate(it, "Network") }
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    5000L,
                    5f,
                    listener,
                    context.mainLooper
                )
            }
        } catch (_: Exception) {}

        // 3. Register real GNSS Satellite Constellation & Carrier-to-Noise Status Callback
        try {
            val gCallback = object : GnssStatus.Callback() {
                override fun onSatelliteStatusChanged(status: GnssStatus) {
                    val count = status.satelliteCount
                    var used = 0
                    var cn0Sum = 0f
                    var gps = 0
                    var gal = 0
                    var glo = 0
                    var bds = 0
                    var other = 0
                    val skyPoints = ArrayList<GnssSatellitePoint>(count)

                    for (i in 0 until count) {
                        val isUsed = status.usedInFix(i)
                        if (isUsed) used++
                        val cn0 = status.getCn0DbHz(i)
                        cn0Sum += cn0
                        val constLabel = when (status.getConstellationType(i)) {
                            GnssStatus.CONSTELLATION_GPS -> { gps++; "GPS" }
                            GnssStatus.CONSTELLATION_GALILEO -> { gal++; "GAL" }
                            GnssStatus.CONSTELLATION_GLONASS -> { glo++; "GLO" }
                            GnssStatus.CONSTELLATION_BEIDOU -> { bds++; "BDS" }
                            GnssStatus.CONSTELLATION_QZSS -> { other++; "QZSS" }
                            GnssStatus.CONSTELLATION_IRNSS -> { other++; "NAVIC" }
                            else -> { other++; "SAT" }
                        }
                        val hasL5 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && status.hasCarrierFrequencyHz(i)) {
                            status.getCarrierFrequencyHz(i) in 1_160_000_000f..1_210_000_000f
                        } else false
                        skyPoints.add(
                            GnssSatellitePoint(
                                svid = status.getSvid(i),
                                constellation = constLabel,
                                azimuthDeg = status.getAzimuthDegrees(i),
                                elevationDeg = status.getElevationDegrees(i),
                                cn0DbHz = cn0,
                                usedInFix = isUsed,
                                hasL5 = hasL5
                            )
                        )
                    }
                    _gnssSatellites.value = skyPoints
                    val avgCn0 = if (count > 0) cn0Sum / count else 0f
                    val parts = buildList {
                        if (gps > 0) add("GPS:$gps")
                        if (gal > 0) add("GAL:$gal")
                        if (glo > 0) add("GLO:$glo")
                        if (bds > 0) add("BDS:$bds")
                        if (other > 0) add("OTH:$other")
                    }
                    sensorHub.updateGnssStatus(
                        inView = count,
                        used = used,
                        avgCn0DbHz = avgCn0,
                        constellations = parts.joinToString(" ")
                    )
                }
            }
            gnssCallback = gCallback
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationManager?.registerGnssStatusCallback(context.mainExecutor, gCallback)
            } else {
                @Suppress("DEPRECATION")
                locationManager?.registerGnssStatusCallback(gCallback, Handler(Looper.getMainLooper()))
            }
        } catch (_: Exception) {}

        // 3b. Register Raw GNSS Carrier Measurements Callback (L5 Dual-Freq, Multipath, Clock Bias)
        try {
            val measCallback = object : GnssMeasurementsEvent.Callback() {
                override fun onGnssMeasurementsReceived(eventArgs: GnssMeasurementsEvent) {
                    var l5Count = 0
                    var multipathCount = 0
                    val dualSamples = ArrayList<DualBandCarrierSample>(eventArgs.measurements.size)

                    for (m in eventArgs.measurements) {
                        val freqHz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && m.hasCarrierFrequencyHz()) {
                            m.carrierFrequencyHz.toDouble()
                        } else 1_575_420_000.0

                        if (freqHz in 1_160_000_000.0..1_210_000_000.0) {
                            l5Count++
                        }
                        if (m.multipathIndicator == GnssMeasurement.MULTIPATH_INDICATOR_DETECTED) {
                            multipathCount++
                        }

                        val adrValid = (m.accumulatedDeltaRangeState and GnssMeasurement.ADR_STATE_VALID) != 0
                        val adr = if (adrValid) m.accumulatedDeltaRangeMeters else 0.0
                        dualSamples.add(
                            DualBandCarrierSample(
                                key = "${m.constellationType}:${m.svid}",
                                freqHz = freqHz,
                                adrMeters = adr,
                                pseudorangeMeters = m.pseudorangeRateMetersPerSecond
                            )
                        )
                    }
                    val clockBiasUncNs = if (eventArgs.clock.hasBiasUncertaintyNanos()) {
                        eventArgs.clock.biasUncertaintyNanos
                    } else 0.0
                    val driftNsPerS = if (eventArgs.clock.hasDriftNanosPerSecond()) {
                        eventArgs.clock.driftNanosPerSecond
                    } else null

                    gnssMetrology.recordEpoch(
                        clockDriftNsPerSec = driftNsPerS,
                        dualSamples = dualSamples
                    )

                    sensorHub.updateGnssMeasurements(
                        l5Count = l5Count,
                        multipathCount = multipathCount,
                        clockBiasUncNs = clockBiasUncNs
                    )
                }
            }
            gnssMeasurementsCallback = measCallback
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationManager?.registerGnssMeasurementsCallback(context.mainExecutor, measCallback)
            } else {
                @Suppress("DEPRECATION")
                locationManager?.registerGnssMeasurementsCallback(measCallback, Handler(Looper.getMainLooper()))
            }
        } catch (_: Exception) {}

        // 4. Listen for internet restoration so offline GPS fixes automatically resolve to street names
        try {
            val netCb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val loc = lastLocation ?: return
                    if (!cachedIsOnline || cachedPlaceName.isBlank()) {
                        lastGeocodeAttemptMs = 0L
                        resolvePlaceName(loc, lastProviderLabel, forceOnline = true)
                    }
                }
            }
            networkCallback = netCb
            connectivityManager?.registerDefaultNetworkCallback(netCb)
        } catch (_: Exception) {}
    }

    private fun handleLocationUpdate(loc: Location, providerLabel: String) {
        lastLocation = loc
        lastProviderLabel = providerLabel

        val accuracy = if (loc.hasAccuracy()) loc.accuracy else 25f
        val alt = if (loc.hasAltitude()) loc.altitude else 0.0
        val speed = if (loc.hasSpeed()) loc.speed else 0f

        sensorHub.updateGeodeticPosition(
            lat = loc.latitude,
            lon = loc.longitude,
            alt = alt,
            speed = speed,
            accuracy = accuracy,
            provider = providerLabel,
            placeName = cachedPlaceName,
            placeFullAddress = cachedFullAddress,
            placeSource = cachedPlaceSource,
            isOnlineGeocoded = cachedIsOnline
        )

        val distMovedM = if (lastGeocodedLat != 0.0 || lastGeocodedLon != 0.0) {
            val res = FloatArray(1)
            Location.distanceBetween(lastGeocodedLat, lastGeocodedLon, loc.latitude, loc.longitude, res)
            res[0]
        } else {
            Float.MAX_VALUE
        }

        val now = System.currentTimeMillis()
        val hasInternet = isNetworkAvailable()
        val shouldRetryOnline = hasInternet && !cachedIsOnline && (now - lastGeocodeAttemptMs > 5000L)
        val movedSignificantly = distMovedM > 25f && (now - lastGeocodeAttemptMs > 4000L)

        if (cachedPlaceName.isBlank() && (now - lastGeocodeAttemptMs > 4000L) || shouldRetryOnline || movedSignificantly) {
            lastGeocodedLat = loc.latitude
            lastGeocodedLon = loc.longitude
            lastGeocodeAttemptMs = now
            resolvePlaceName(loc, providerLabel, forceOnline = hasInternet)
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = connectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun resolvePlaceName(
        loc: Location,
        providerLabel: String,
        forceOnline: Boolean
    ) {
        val scope = hubScope ?: return
        val lat = loc.latitude
        val lon = loc.longitude

        scope.launch(Dispatchers.IO) {
            // 1. Try Android native Geocoder first (fast if Google/system backend is available)
            val androidPlace = queryAndroidGeocoder(lat, lon)
            if (androidPlace != null && !cachedIsOnline) {
                applyResolvedPlace(androidPlace, providerLabel, isOnline = true)
            }

            // 2. If internet is available, query OpenStreetMap Nominatim (zoom=18 street/building level)
            if (forceOnline || isNetworkAvailable()) {
                val osmPlace = queryNominatimReverse(lat, lon)
                if (osmPlace != null) {
                    applyResolvedPlace(osmPlace, providerLabel, isOnline = true)
                    return@launch
                }
            }

            // 3. Ensure Android Geocoder result applies if OSM failed/offline
            if (androidPlace != null) {
                applyResolvedPlace(androidPlace, providerLabel, isOnline = isNetworkAvailable())
            }
        }
    }

    private fun applyResolvedPlace(
        resolved: ResolvedPlace,
        providerFallback: String,
        isOnline: Boolean
    ) {
        cachedPlaceName = resolved.primaryTitle
        cachedFullAddress = resolved.fullAddress
        cachedPlaceSource = resolved.source
        cachedIsOnline = isOnline

        val latest = lastLocation ?: return
        val acc = if (latest.hasAccuracy()) latest.accuracy else 25f
        val alt = if (latest.hasAltitude()) latest.altitude else 0.0
        val spd = if (latest.hasSpeed()) latest.speed else 0f

        sensorHub.updateGeodeticPosition(
            lat = latest.latitude,
            lon = latest.longitude,
            alt = alt,
            speed = spd,
            accuracy = acc,
            provider = lastProviderLabel.ifBlank { providerFallback },
            placeName = resolved.primaryTitle,
            placeFullAddress = resolved.fullAddress,
            placeSource = resolved.source,
            isOnlineGeocoded = isOnline
        )
    }

    private suspend fun queryAndroidGeocoder(lat: Double, lon: Double): ResolvedPlace? {
        if (!Geocoder.isPresent()) return null
        val locale = if (preferBangla) Locale.forLanguageTag("bn-BD") else Locale.ENGLISH
        val geocoder = Geocoder(context, locale)

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    try {
                        geocoder.getFromLocation(lat, lon, 1) { addresses ->
                            val formatted = addresses.firstOrNull()?.let {
                                ReverseGeocodeFormatter.formatAndroidAddress(it)
                            }
                            if (cont.isActive) cont.resume(formatted)
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(lat, lon, 1)
                addresses?.firstOrNull()?.let { ReverseGeocodeFormatter.formatAndroidAddress(it) }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryNominatimReverse(lat: Double, lon: Double): ResolvedPlace? {
        return try {
            val langHeader = if (preferBangla) "bn,en" else "en,bn"
            val url = String.format(
                Locale.US,
                "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.6f&lon=%.6f&zoom=18&addressdetails=1&accept-language=%s",
                lat,
                lon,
                langHeader
            )
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "OmniSense-Android/1.0")
                .header("Accept", "application/json")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                ReverseGeocodeFormatter.parseNominatimJson(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun refresh(scope: CoroutineScope) {
        cachedPlaceName = ""
        cachedFullAddress = ""
        cachedPlaceSource = ""
        cachedIsOnline = false
        lastGeocodeAttemptMs = 0L
        start(scope)
    }

    fun stop() {
        locationCallback?.let {
            try {
                fusedLocationClient.removeLocationUpdates(it)
            } catch (_: Exception) {}
        }
        locationCallback = null
        nativeListener?.let {
            try {
                locationManager?.removeUpdates(it)
            } catch (_: Exception) {}
        }
        nativeListener = null
        gnssCallback?.let {
            try {
                locationManager?.unregisterGnssStatusCallback(it)
            } catch (_: Exception) {}
        }
        gnssCallback = null
        gnssMeasurementsCallback?.let {
            try {
                locationManager?.unregisterGnssMeasurementsCallback(it)
            } catch (_: Exception) {}
        }
        gnssMeasurementsCallback = null
        networkCallback?.let {
            try {
                connectivityManager?.unregisterNetworkCallback(it)
            } catch (_: Exception) {}
        }
        networkCallback = null
    }
}
