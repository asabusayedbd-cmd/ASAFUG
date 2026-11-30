package com.example.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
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
import java.util.Locale

class LocationProviderHub(
    private val context: Context,
    private val sensorHub: SensorManagerHub
) {
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)
    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val _hasPermission = MutableStateFlow(false)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private var locationCallback: LocationCallback? = null
    private var nativeListener: LocationListener? = null
    private var gnssCallback: GnssStatus.Callback? = null
    private var hubScope: CoroutineScope? = null

    private var lastGeocodedLat = 0.0
    private var lastGeocodedLon = 0.0
    private var cachedPlaceName = ""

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

                    for (i in 0 until count) {
                        if (status.usedInFix(i)) used++
                        cn0Sum += status.getCn0DbHz(i)
                        when (status.getConstellationType(i)) {
                            GnssStatus.CONSTELLATION_GPS -> gps++
                            GnssStatus.CONSTELLATION_GALILEO -> gal++
                            GnssStatus.CONSTELLATION_GLONASS -> glo++
                            GnssStatus.CONSTELLATION_BEIDOU -> bds++
                            else -> other++
                        }
                    }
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
    }

    private fun handleLocationUpdate(loc: Location, providerLabel: String) {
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
            placeName = cachedPlaceName
        )

        // Reverse geocode if moved > ~100 meters or no cached place yet
        val dLat = kotlin.math.abs(loc.latitude - lastGeocodedLat)
        val dLon = kotlin.math.abs(loc.longitude - lastGeocodedLon)
        if (cachedPlaceName.isBlank() || dLat > 0.001 || dLon > 0.001) {
            lastGeocodedLat = loc.latitude
            lastGeocodedLon = loc.longitude
            resolvePlaceName(loc.latitude, loc.longitude, alt, speed, accuracy, providerLabel)
        }
    }

    private fun resolvePlaceName(
        lat: Double,
        lon: Double,
        alt: Double,
        speed: Float,
        accuracy: Float,
        provider: String
    ) {
        if (!Geocoder.isPresent()) return
        val geocoder = Geocoder(context, Locale.getDefault())

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                geocoder.getFromLocation(lat, lon, 1) { addresses ->
                    val name = formatAddress(addresses)
                    if (name.isNotBlank()) {
                        cachedPlaceName = name
                        sensorHub.updateGeodeticPosition(lat, lon, alt, speed, accuracy, provider, name)
                    }
                }
            } catch (_: Exception) {}
        } else {
            hubScope?.launch(Dispatchers.IO) {
                try {
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocation(lat, lon, 1)
                    val name = formatAddress(addresses)
                    if (name.isNotBlank()) {
                        cachedPlaceName = name
                        sensorHub.updateGeodeticPosition(lat, lon, alt, speed, accuracy, provider, name)
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private fun formatAddress(addresses: List<Address>?): String {
        val addr = addresses?.firstOrNull() ?: return ""
        val parts = listOfNotNull(
            addr.subLocality?.takeIf { it.isNotBlank() },
            addr.locality?.takeIf { it.isNotBlank() },
            addr.subAdminArea?.takeIf { it.isNotBlank() && it != addr.locality },
            addr.adminArea?.takeIf { it.isNotBlank() },
            addr.countryName?.takeIf { it.isNotBlank() }
        ).distinct()
        return parts.take(3).joinToString(", ")
    }

    fun refresh(scope: CoroutineScope) {
        cachedPlaceName = ""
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
    }
}
