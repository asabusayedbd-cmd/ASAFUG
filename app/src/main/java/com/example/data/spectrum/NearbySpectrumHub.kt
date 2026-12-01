package com.example.data.spectrum

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.data.model.BleDevicePhysics
import com.example.data.model.DeviceCategory
import com.example.data.physics.KalmanFilter1D
import com.example.data.physics.PhysicsCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

class NearbySpectrumHub(private val context: Context) {

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val connectivityManager = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiRttManager: WifiRttManager? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        context.getSystemService(Context.WIFI_RTT_RANGING_SERVICE) as? WifiRttManager
    } else null

    private val _extraDetectedDevices = MutableStateFlow<List<BleDevicePhysics>>(emptyList())
    val extraDetectedDevices: StateFlow<List<BleDevicePhysics>> = _extraDetectedDevices.asStateFlow()

    private val _isWifiEnabled = MutableStateFlow(wifiManager?.isWifiEnabled == true)
    val isWifiEnabled: StateFlow<Boolean> = _isWifiEnabled.asStateFlow()

    private val _hasFineLocationPermission = MutableStateFlow(checkFineLocationGranted())
    val hasFineLocationPermission: StateFlow<Boolean> = _hasFineLocationPermission.asStateFlow()

    private val _isLocationServiceEnabled = MutableStateFlow(checkLocationServiceEnabled())
    val isLocationServiceEnabled: StateFlow<Boolean> = _isLocationServiceEnabled.asStateFlow()

    private val kalmanFilters = ConcurrentHashMap<String, KalmanFilter1D>()
    private val deviceMap = ConcurrentHashMap<String, BleDevicePhysics>()
    private val nsdListeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val nsdResolveQueue = ConcurrentLinkedQueue<Pair<NsdServiceInfo, String>>()
    private val isResolvingNsd = AtomicBoolean(false)
    private val azimuthRssiBins = ConcurrentHashMap<String, FloatArray>()
    private val azimuthSampleCounts = ConcurrentHashMap<String, IntArray>()

    @Volatile
    private var currentPhoneHeadingDeg: Float = 0f

    @Volatile
    private var lastWifiStartScanMs: Long = 0L

    @Volatile
    private var lastCellRefreshMs: Long = 0L

    @Volatile
    private var latestConnectedWifiInfo: WifiInfo? = null

    private var wifiReceiver: BroadcastReceiver? = null
    private var wifiStateReceiver: BroadcastReceiver? = null
    private var wifiNetCallback: ConnectivityManager.NetworkCallback? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var pollJob: Job? = null
    private var pathLossExponent: Float = 2.6f

    private fun checkFineLocationGranted(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun checkLocationServiceEnabled(): Boolean {
        val lm = locationManager ?: return true
        return try {
            LocationManagerCompat.isLocationEnabled(lm)
        } catch (_: Exception) {
            true
        }
    }

    fun updatePhoneHeading(headingDeg: Float) {
        currentPhoneHeadingDeg = headingDeg
    }

    fun updatePathLossExponent(n: Float) {
        pathLossExponent = n.coerceIn(1.5f, 4.5f)
        emitAll()
    }

    fun start(scope: CoroutineScope) {
        registerWifiReceivers()
        registerConnectedWifiCallback()
        startNsdDiscovery()

        pollJob?.cancel()
        pollJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                updateDiagnostics()
                scanWifi(forceStartScan = false)
                scanCellTowers(forceModemQuery = false)
                if (_isWifiEnabled.value && nsdListeners.isEmpty()) {
                    startNsdDiscovery()
                }
                emitAll()
                delay(4000)
            }
        }
    }

    fun refreshNow() {
        updateDiagnostics()
        scanWifi(forceStartScan = true)
        scanCellTowers(forceModemQuery = true)
        if (nsdListeners.isEmpty()) {
            startNsdDiscovery()
        }
        emitAll()
    }

    private fun updateDiagnostics() {
        _hasFineLocationPermission.value = checkFineLocationGranted()
        _isLocationServiceEnabled.value = checkLocationServiceEnabled()
        _isWifiEnabled.value = try {
            wifiManager?.isWifiEnabled == true
        } catch (_: Exception) {
            false
        }
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
        try {
            wifiReceiver?.let { context.unregisterReceiver(it) }
        } catch (_: Exception) {}
        wifiReceiver = null
        try {
            wifiStateReceiver?.let { context.unregisterReceiver(it) }
        } catch (_: Exception) {}
        wifiStateReceiver = null
        wifiNetCallback?.let {
            try {
                connectivityManager?.unregisterNetworkCallback(it)
            } catch (_: Exception) {}
        }
        wifiNetCallback = null
        stopNsdDiscovery()
    }

    private fun registerWifiReceivers() {
        if (wifiReceiver == null) {
            wifiReceiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action == WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                        readWifiResults()
                        emitAll()
                    }
                }
            }
            try {
                context.registerReceiver(wifiReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
            } catch (_: Exception) {}
        }
        if (wifiStateReceiver == null) {
            wifiStateReceiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action == WifiManager.WIFI_STATE_CHANGED_ACTION) {
                        val state = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN)
                        _isWifiEnabled.value = (state == WifiManager.WIFI_STATE_ENABLED)
                        if (state == WifiManager.WIFI_STATE_ENABLED) {
                            scanWifi(forceStartScan = true)
                            startNsdDiscovery()
                        }
                    }
                }
            }
            try {
                context.registerReceiver(wifiStateReceiver, IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION))
            } catch (_: Exception) {}
        }
    }

    private fun registerConnectedWifiCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || connectivityManager == null || wifiNetCallback != null) return
        try {
            val cb = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    val info = networkCapabilities.transportInfo as? WifiInfo
                    if (info != null) {
                        latestConnectedWifiInfo = info
                        readConnectedWifiAp()
                        emitAll()
                    }
                }

                override fun onLost(network: Network) {
                    latestConnectedWifiInfo = null
                }
            }
            wifiNetCallback = cb
            val request = android.net.NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            connectivityManager.registerNetworkCallback(request, cb)
        } catch (_: Exception) {}
    }

    @SuppressLint("MissingPermission")
    private fun scanWifi(forceStartScan: Boolean) {
        if (wifiManager == null) return
        val hasFine = checkFineLocationGranted()
        if (hasFine) {
            val now = System.currentTimeMillis()
            // Android 9+ throttles foreground WifiManager.startScan() to 4 per 2 minutes (every ~30s)
            val minIntervalMs = if (forceStartScan) 12_000L else 30_000L
            if ((now - lastWifiStartScanMs) >= minIntervalMs) {
                lastWifiStartScanMs = now
                try {
                    @Suppress("DEPRECATION")
                    wifiManager.startScan()
                } catch (_: Exception) {}
            }
            readWifiResults()
        }
        readConnectedWifiAp()
    }

    @SuppressLint("MissingPermission")
    private fun readConnectedWifiAp() {
        if (!checkFineLocationGranted() || wifiManager == null) return
        try {
            @Suppress("DEPRECATION")
            val info = latestConnectedWifiInfo ?: wifiManager.connectionInfo ?: return
            @Suppress("DEPRECATION")
            val bssid = info.bssid?.takeIf { it.isNotBlank() && it != "02:00:00:00:00:00" } ?: return
            val rssi = info.rssi
            if (rssi !in -120..-10) return

            val key = "WIFI:$bssid"
            // Only populate or update from WifiInfo if scanResults hasn't updated this AP in last 6s
            val existing = deviceMap[key]
            val now = System.currentTimeMillis()
            if (existing != null && (now - existing.lastSeenTimestampMs) < 6_000L) return

            @Suppress("DEPRECATION")
            val rawSsid = info.ssid?.removeSurrounding("\"")
            val ssid = rawSsid?.takeIf { it.isNotBlank() && !it.equals("<unknown ssid>", ignoreCase = true) }
                ?: existing?.name
                ?: "Connected Wi-Fi (${bssid.takeLast(5)})"

            val freqMhz = info.frequency.toFloat().coerceAtLeast(2412f)
            val freqGhz = freqMhz / 1000f
            val channelBand = when {
                freqMhz < 2500f -> "2.4 GHz"
                freqMhz < 5900f -> "5 GHz"
                else -> "6 GHz"
            }
            val txRef1m = if (freqGhz > 4.5f) -45 else -41
            val kf = kalmanFilters.getOrPut(key) { KalmanFilter1D(initialState = rssi.toFloat()) }
            val filteredRssi = synchronized(kf) { kf.update(rssi.toFloat()) }
            val dist = PhysicsCalculator.calculateDistanceMeters(filteredRssi, txRef1m, pathLossExponent)
            val minD = PhysicsCalculator.calculateDistanceMeters(filteredRssi + 2.5f, txRef1m, pathLossExponent)
            val maxD = PhysicsCalculator.calculateDistanceMeters(filteredRssi - 2.5f, txRef1m, pathLossExponent)
            val ouiMatch = com.example.data.security.OuiVendorDatabase.lookupMac(bssid)
            val spec = listOfNotNull(
                "Connected AP (${info.linkSpeed} Mbps)".takeIf { info.linkSpeed > 0 },
                ouiMatch?.vendorName
            ).joinToString(" • ")

            deviceMap[key] = BleDevicePhysics(
                address = bssid,
                name = ssid,
                transportType = "Wi-Fi $channelBand",
                category = DeviceCategory.WIFI,
                frequencyMhz = freqMhz,
                channelInfo = "$channelBand (${info.frequency} MHz)",
                manufacturerOrSpec = spec,
                hasSignalMetrics = true,
                rawRssi = rssi,
                filteredRssi = filteredRssi,
                txPower = txRef1m,
                pathLossExponent = pathLossExponent,
                estimatedDistanceMeters = dist,
                minDistanceMeters = minD,
                maxDistanceMeters = maxD,
                sphericalWaveAreaM2 = PhysicsCalculator.calculateSphericalWaveArea(dist),
                circularFootprintAreaM2 = PhysicsCalculator.calculateCircularFootprintArea(dist),
                uncertaintyRingAreaM2 = PhysicsCalculator.calculateAnnulusAreaM2(minD, maxD),
                spatialVolumeM3 = PhysicsCalculator.calculateSpatialVolumeM3(dist),
                powerFluxDensityUwM2 = PhysicsCalculator.calculatePowerFluxDensity(dist, 20f),
                electricFieldMvM = PhysicsCalculator.calculateElectricFieldMvM(dist, 20f),
                fresnelZoneRadiusMeters = PhysicsCalculator.calculateFresnelZoneRadius(dist, freqGhz),
                fsplDb = PhysicsCalculator.calculateFspl(dist, freqMhz),
                rawBearingDegrees = existing?.rawBearingDegrees,
                isBearingCalibrated = existing?.isBearingCalibrated ?: false,
                lastSeenTimestampMs = now,
                rssiHistory = ((existing?.rssiHistory ?: emptyList()) + filteredRssi).takeLast(20),
                vendorOuiName = ouiMatch?.vendorName.orEmpty(),
                wifiCapabilities = existing?.wifiCapabilities.orEmpty()
            )
        } catch (_: Exception) {}
    }

    private fun estimateBearingFromCompassGradient(key: String, filteredRssi: Float): Pair<Float?, Boolean> {
        val bins = azimuthRssiBins.getOrPut(key) { FloatArray(24) { -120f } }
        val counts = azimuthSampleCounts.getOrPut(key) { IntArray(24) }
        val binIdx = (((currentPhoneHeadingDeg % 360f) + 360f) % 360f / 15f).toInt().coerceIn(0, 23)

        synchronized(bins) {
            if (counts[binIdx] == 0) {
                bins[binIdx] = filteredRssi
            } else {
                bins[binIdx] = bins[binIdx] * 0.7f + filteredRssi * 0.3f
            }
            counts[binIdx]++

            return if (counts.count { it > 0 } >= 4) {
                var bestBin = 0
                var bestRssi = -999f
                for (b in 0 until 24) {
                    if (counts[b] > 0 && bins[b] > bestRssi) {
                        bestRssi = bins[b]
                        bestBin = b
                    }
                }
                ((bestBin * 15f) + 7.5f) to true
            } else {
                null to false
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun readWifiResults() {
        if (!checkFineLocationGranted() || wifiManager == null) return
        try {
            val results = wifiManager.scanResults ?: return
            val rttResponders = mutableListOf<ScanResult>()

            for (sr in results) {
                val bssid = sr.BSSID ?: continue
                @Suppress("DEPRECATION")
                val ssid = sr.SSID?.takeIf { it.isNotBlank() } ?: "Hidden Wi-Fi (${bssid.takeLast(5)})"
                val freqMhz = sr.frequency.toFloat().coerceAtLeast(2400f)
                val freqGhz = freqMhz / 1000f
                val channelBand = when {
                    freqMhz < 2500f -> "2.4 GHz"
                    freqMhz < 5900f -> "5 GHz"
                    else -> "6 GHz"
                }

                val txRef1m = if (freqGhz > 4.5f) -45 else -41
                val rawRssi = sr.level
                val key = "WIFI:$bssid"
                val kf = kalmanFilters.getOrPut(key) { KalmanFilter1D(initialState = rawRssi.toFloat()) }
                val filteredRssi = synchronized(kf) { kf.update(rawRssi.toFloat()) }

                val dist = PhysicsCalculator.calculateDistanceMeters(filteredRssi, txRef1m, pathLossExponent)
                val minD = PhysicsCalculator.calculateDistanceMeters(filteredRssi + 2.5f, txRef1m, pathLossExponent)
                val maxD = PhysicsCalculator.calculateDistanceMeters(filteredRssi - 2.5f, txRef1m, pathLossExponent)

                val isRtt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && sr.is80211mcResponder
                if (isRtt) rttResponders.add(sr)

                val existing = deviceMap[key]
                val history = ((existing?.rssiHistory ?: emptyList()) + filteredRssi).takeLast(20)
                val (bearing, bearingCalibrated) = estimateBearingFromCompassGradient(key, filteredRssi)

                val specParts = mutableListOf<String>()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val stdName = when (sr.wifiStandard) {
                        ScanResult.WIFI_STANDARD_LEGACY -> "802.11a/b/g"
                        ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (11n)"
                        ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (11ac)"
                        ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6 (11ax)"
                        ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7 (11be)"
                        else -> ""
                    }
                    if (stdName.isNotEmpty()) specParts.add(stdName)
                }
                val bwMhz = when (sr.channelWidth) {
                    ScanResult.CHANNEL_WIDTH_20MHZ -> "20 MHz"
                    ScanResult.CHANNEL_WIDTH_40MHZ -> "40 MHz"
                    ScanResult.CHANNEL_WIDTH_80MHZ -> "80 MHz"
                    ScanResult.CHANNEL_WIDTH_160MHZ -> "160 MHz"
                    ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> "80+80 MHz"
                    else -> ""
                }
                if (bwMhz.isNotEmpty()) specParts.add(bwMhz)
                val caps = sr.capabilities ?: ""
                val securityLabel = when {
                    caps.contains("SAE") || caps.contains("WPA3") -> "WPA3"
                    caps.contains("WPA2") -> "WPA2"
                    caps.contains("WPA") -> "WPA"
                    caps.contains("ESS") -> "Open"
                    else -> ""
                }
                if (securityLabel.isNotEmpty()) specParts.add(securityLabel)

                val ouiMatch = com.example.data.security.OuiVendorDatabase.lookupMac(bssid)
                if (ouiMatch != null) specParts.add(ouiMatch.vendorName)

                deviceMap[key] = BleDevicePhysics(
                    address = bssid,
                    name = ssid,
                    transportType = if (isRtt) "Wi-Fi RTT" else "Wi-Fi $channelBand",
                    category = if (isRtt) DeviceCategory.WIFI_RTT else DeviceCategory.WIFI,
                    frequencyMhz = freqMhz,
                    channelInfo = "$channelBand (${sr.frequency} MHz)",
                    manufacturerOrSpec = specParts.joinToString(" • "),
                    hasSignalMetrics = true,
                    rawRssi = rawRssi,
                    filteredRssi = filteredRssi,
                    txPower = txRef1m,
                    pathLossExponent = pathLossExponent,
                    estimatedDistanceMeters = dist,
                    minDistanceMeters = minD,
                    maxDistanceMeters = maxD,
                    sphericalWaveAreaM2 = PhysicsCalculator.calculateSphericalWaveArea(dist),
                    circularFootprintAreaM2 = PhysicsCalculator.calculateCircularFootprintArea(dist),
                    uncertaintyRingAreaM2 = PhysicsCalculator.calculateAnnulusAreaM2(minD, maxD),
                    spatialVolumeM3 = PhysicsCalculator.calculateSpatialVolumeM3(dist),
                    powerFluxDensityUwM2 = PhysicsCalculator.calculatePowerFluxDensity(dist, 20f),
                    electricFieldMvM = PhysicsCalculator.calculateElectricFieldMvM(dist, 20f),
                    fresnelZoneRadiusMeters = PhysicsCalculator.calculateFresnelZoneRadius(dist, freqGhz),
                    fsplDb = PhysicsCalculator.calculateFspl(dist, freqMhz),
                    rawBearingDegrees = bearing,
                    isBearingCalibrated = bearingCalibrated,
                    lastSeenTimestampMs = System.currentTimeMillis(),
                    rssiHistory = history,
                    vendorOuiName = ouiMatch?.vendorName.orEmpty(),
                    wifiCapabilities = securityLabel
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                rttResponders.isNotEmpty() &&
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT) &&
                wifiRttManager?.isAvailable == true
            ) {
                runWifiRttRanging(rttResponders.take(8))
            }
        } catch (_: Exception) {}
    }

    @SuppressLint("MissingPermission")
    private fun runWifiRttRanging(responders: List<ScanResult>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || wifiRttManager == null) return
        try {
            val req = RangingRequest.Builder().addAccessPoints(responders).build()
            wifiRttManager.startRanging(
                req,
                context.mainExecutor,
                object : RangingResultCallback() {
                    override fun onRangingFailure(code: Int) {}
                    override fun onRangingResults(results: MutableList<RangingResult>) {
                        for (res in results) {
                            if (res.status == RangingResult.STATUS_SUCCESS) {
                                val mac = res.macAddress?.toString() ?: continue
                                val key = "WIFI:$mac"
                                val existing = deviceMap[key] ?: continue
                                val distM = (res.distanceMm / 1000f).coerceAtLeast(0.05f)
                                val stdM = (res.distanceStdDevMm / 1000f).coerceAtLeast(0.1f)
                                val minD = (distM - stdM).coerceAtLeast(0.05f)
                                val maxD = distM + stdM

                                deviceMap[key] = existing.copy(
                                    category = DeviceCategory.WIFI_RTT,
                                    transportType = "Wi-Fi RTT ToF",
                                    hasSignalMetrics = true,
                                    estimatedDistanceMeters = distM,
                                    minDistanceMeters = minD,
                                    maxDistanceMeters = maxD,
                                    sphericalWaveAreaM2 = PhysicsCalculator.calculateSphericalWaveArea(distM),
                                    circularFootprintAreaM2 = PhysicsCalculator.calculateCircularFootprintArea(distM),
                                    uncertaintyRingAreaM2 = PhysicsCalculator.calculateAnnulusAreaM2(minD, maxD),
                                    spatialVolumeM3 = PhysicsCalculator.calculateSpatialVolumeM3(distM),
                                    lastSeenTimestampMs = System.currentTimeMillis()
                                )
                            }
                        }
                        emitAll()
                    }
                }
            )
        } catch (_: Exception) {}
    }

    private fun startNsdDiscovery() {
        if (nsdManager == null || nsdListeners.isNotEmpty()) return
        try {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("omnisense_nsd")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        } catch (_: Exception) {}

        val serviceTypes = listOf(
            "_googlecast._tcp." to "Cast / Smart TV",
            "_airplay._tcp." to "AirPlay Device",
            "_ipp._tcp." to "Network Printer",
            "_http._tcp." to "LAN Web / IoT Hub",
            "_rtsp._tcp." to "RTSP Camera Stream",
            "_smb._tcp." to "LAN File Share"
        )

        for ((serviceType, typeLabel) in serviceTypes) {
            try {
                lateinit var listener: NsdManager.DiscoveryListener
                listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String?) {}
                    override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                        serviceInfo ?: return
                        enqueueNsdResolve(serviceInfo, typeLabel)
                    }
                    override fun onServiceLost(serviceInfo: NsdServiceInfo?) {}
                    override fun onDiscoveryStopped(serviceType: String?) {}
                    override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                        synchronized(nsdListeners) {
                            nsdListeners.remove(listener)
                        }
                    }
                    override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
                }
                nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                synchronized(nsdListeners) {
                    nsdListeners.add(listener)
                }
            } catch (_: Exception) {}
        }
    }

    private fun enqueueNsdResolve(info: NsdServiceInfo, typeLabel: String) {
        nsdResolveQueue.add(info to typeLabel)
        drainNsdResolveQueue()
    }

    @Suppress("DEPRECATION")
    private fun drainNsdResolveQueue() {
        if (!isResolvingNsd.compareAndSet(false, true)) return
        val next = nsdResolveQueue.poll()
        if (next == null) {
            isResolvingNsd.set(false)
            return
        }
        val (info, typeLabel) = next
        try {
            nsdManager?.resolveService(
                info,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
                        isResolvingNsd.set(false)
                        drainNsdResolveQueue()
                    }

                    override fun onServiceResolved(resolved: NsdServiceInfo?) {
                        try {
                            if (resolved != null) {
                                val host = resolved.host?.hostAddress
                                if (host != null) {
                                    val name = resolved.serviceName?.takeIf { it.isNotBlank() } ?: typeLabel
                                    val key = "NSD:$host:${resolved.port}"
                                    deviceMap[key] = BleDevicePhysics(
                                        address = "$host:${resolved.port}",
                                        name = "$name ($typeLabel)",
                                        transportType = "LAN mDNS",
                                        category = DeviceCategory.LAN_NSD,
                                        frequencyMhz = 0f,
                                        channelInfo = "LAN IP: $host:${resolved.port}",
                                        ipAddress = host,
                                        hasSignalMetrics = false,
                                        rawRssi = 0,
                                        filteredRssi = 0f,
                                        txPower = 0,
                                        pathLossExponent = pathLossExponent,
                                        estimatedDistanceMeters = 0f,
                                        minDistanceMeters = 0f,
                                        maxDistanceMeters = 0f,
                                        sphericalWaveAreaM2 = 0f,
                                        circularFootprintAreaM2 = 0f,
                                        uncertaintyRingAreaM2 = 0f,
                                        spatialVolumeM3 = 0f,
                                        powerFluxDensityUwM2 = 0f,
                                        electricFieldMvM = 0f,
                                        fresnelZoneRadiusMeters = 0f,
                                        fsplDb = 0f,
                                        rawBearingDegrees = null,
                                        isBearingCalibrated = false,
                                        lastSeenTimestampMs = System.currentTimeMillis()
                                    )
                                    emitAll()
                                }
                            }
                        } finally {
                            isResolvingNsd.set(false)
                            drainNsdResolveQueue()
                        }
                    }
                }
            )
        } catch (_: Exception) {
            isResolvingNsd.set(false)
            drainNsdResolveQueue()
        }
    }

    private fun stopNsdDiscovery() {
        nsdResolveQueue.clear()
        isResolvingNsd.set(false)
        synchronized(nsdListeners) {
            for (l in nsdListeners) {
                try {
                    nsdManager?.stopServiceDiscovery(l)
                } catch (_: Exception) {}
            }
            nsdListeners.clear()
        }
        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Exception) {}
        multicastLock = null
    }

    @SuppressLint("MissingPermission")
    private fun scanCellTowers(forceModemQuery: Boolean) {
        if (!checkFineLocationGranted() || telephonyManager == null) return

        try {
            telephonyManager.allCellInfo?.let { processCellInfoList(it) }

            val now = System.currentTimeMillis()
            val interval = if (forceModemQuery) 4_000L else 12_000L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && (now - lastCellRefreshMs) >= interval) {
                lastCellRefreshMs = now
                telephonyManager.requestCellInfoUpdate(
                    context.mainExecutor,
                    object : TelephonyManager.CellInfoCallback() {
                        override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                            processCellInfoList(cellInfo)
                            emitAll()
                        }
                    }
                )
            }
        } catch (_: Exception) {}
    }

    private fun processCellInfoList(cells: List<CellInfo>) {
        val now = System.currentTimeMillis()
        for (cell in cells.take(8)) {
            var towerId = ""
            var radioType = ""
            var rssiDbm = Int.MIN_VALUE
            var freqMhz = 1800f

            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cell is CellInfoNr -> {
                    val strength = cell.cellSignalStrength as? CellSignalStrengthNr
                    val rsrp = strength?.ssRsrp ?: Int.MAX_VALUE
                    rssiDbm = if (rsrp in -140..-30) rsrp else (strength?.dbm ?: Int.MIN_VALUE)
                    radioType = "5G NR"
                    freqMhz = 3500f
                    towerId = "NR-${cell.cellIdentity.hashCode() and 0xFFF}"
                }
                cell is CellInfoLte -> {
                    rssiDbm = cell.cellSignalStrength.dbm
                    radioType = "4G LTE"
                    freqMhz = 1800f
                    val pci = cell.cellIdentity.pci
                    towerId = if (pci != CellInfo.UNAVAILABLE) "LTE-PCI:$pci" else "LTE-CELL"
                }
                cell is CellInfoWcdma -> {
                    rssiDbm = cell.cellSignalStrength.dbm
                    radioType = "3G WCDMA"
                    freqMhz = 2100f
                    val psc = cell.cellIdentity.psc
                    towerId = if (psc != CellInfo.UNAVAILABLE) "3G-PSC:$psc" else "3G-CELL"
                }
                cell is CellInfoGsm -> {
                    rssiDbm = cell.cellSignalStrength.dbm
                    radioType = "2G GSM"
                    freqMhz = 900f
                    val cid = cell.cellIdentity.cid
                    towerId = if (cid != CellInfo.UNAVAILABLE) "GSM-CID:$cid" else "GSM-CELL"
                }
            }

            if (towerId.isNotEmpty() && rssiDbm in -140..-30) {
                val dist = PhysicsCalculator.calculateDistanceMeters(rssiDbm.toFloat(), 25, 3.0f).coerceIn(15f, 5000f)
                val minD = dist * 0.7f
                val maxD = dist * 1.4f
                val key = "CELL:$towerId"

                deviceMap[key] = BleDevicePhysics(
                    address = towerId,
                    name = "$radioType Base Station",
                    transportType = radioType,
                    category = DeviceCategory.CELL_TOWER,
                    frequencyMhz = freqMhz,
                    channelInfo = "$radioType (${freqMhz.toInt()} MHz)",
                    hasSignalMetrics = true,
                    rawRssi = rssiDbm,
                    filteredRssi = rssiDbm.toFloat(),
                    txPower = 25,
                    pathLossExponent = 3.0f,
                    estimatedDistanceMeters = dist,
                    minDistanceMeters = minD,
                    maxDistanceMeters = maxD,
                    sphericalWaveAreaM2 = PhysicsCalculator.calculateSphericalWaveArea(dist),
                    circularFootprintAreaM2 = PhysicsCalculator.calculateCircularFootprintArea(dist),
                    uncertaintyRingAreaM2 = PhysicsCalculator.calculateAnnulusAreaM2(minD, maxD),
                    spatialVolumeM3 = PhysicsCalculator.calculateSpatialVolumeM3(dist),
                    powerFluxDensityUwM2 = PhysicsCalculator.calculatePowerFluxDensity(dist, 43f),
                    electricFieldMvM = PhysicsCalculator.calculateElectricFieldMvM(dist, 43f),
                    fresnelZoneRadiusMeters = PhysicsCalculator.calculateFresnelZoneRadius(dist, freqMhz / 1000f),
                    fsplDb = PhysicsCalculator.calculateFspl(dist, freqMhz),
                    rawBearingDegrees = null,
                    isBearingCalibrated = false,
                    lastSeenTimestampMs = now
                )
            }
        }
    }

    private fun emitAll() {
        val now = System.currentTimeMillis()
        val active = deviceMap.values
            .filter { (now - it.lastSeenTimestampMs) < 90_000L }
            .sortedWith(compareBy<BleDevicePhysics> { !it.hasSignalMetrics }.thenBy { it.estimatedDistanceMeters })
        _extraDetectedDevices.value = active
    }
}
