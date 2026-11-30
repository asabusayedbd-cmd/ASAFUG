package com.example.data.spectrum

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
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

class NearbySpectrumHub(private val context: Context) {

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiRttManager: WifiRttManager? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        context.getSystemService(Context.WIFI_RTT_RANGING_SERVICE) as? WifiRttManager
    } else null

    private val _extraDetectedDevices = MutableStateFlow<List<BleDevicePhysics>>(emptyList())
    val extraDetectedDevices: StateFlow<List<BleDevicePhysics>> = _extraDetectedDevices.asStateFlow()

    private val _isWifiEnabled = MutableStateFlow(wifiManager?.isWifiEnabled == true)
    val isWifiEnabled: StateFlow<Boolean> = _isWifiEnabled.asStateFlow()

    private val kalmanFilters = ConcurrentHashMap<String, KalmanFilter1D>()
    private val deviceMap = ConcurrentHashMap<String, BleDevicePhysics>()
    private val nsdListeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val azimuthRssiBins = ConcurrentHashMap<String, FloatArray>()
    private val azimuthSampleCounts = ConcurrentHashMap<String, IntArray>()

    @Volatile
    private var currentPhoneHeadingDeg: Float = 0f

    private var wifiReceiver: BroadcastReceiver? = null
    private var pollJob: Job? = null
    private var pathLossExponent: Float = 2.6f

    fun updatePhoneHeading(headingDeg: Float) {
        currentPhoneHeadingDeg = headingDeg
    }

    fun updatePathLossExponent(n: Float) {
        pathLossExponent = n.coerceIn(1.5f, 4.5f)
        emitAll()
    }

    fun start(scope: CoroutineScope) {
        registerWifiReceiver()
        startNsdDiscovery()

        pollJob?.cancel()
        pollJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                _isWifiEnabled.value = wifiManager?.isWifiEnabled == true
                scanWifiNow()
                scanCellTowers()
                emitAll()
                delay(4000)
            }
        }
    }

    fun refreshNow() {
        scanWifiNow()
        scanCellTowers()
        emitAll()
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
        try {
            wifiReceiver?.let { context.unregisterReceiver(it) }
        } catch (_: Exception) {}
        wifiReceiver = null
        stopNsdDiscovery()
    }

    private fun hasWifiScanPermission(): Boolean {
        val hasFine = ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasNearbyWifi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        } else false
        return hasFine || hasNearbyWifi
    }

    private fun registerWifiReceiver() {
        if (wifiReceiver != null) return
        wifiReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                    readWifiResults()
                }
            }
        }
        try {
            context.registerReceiver(wifiReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
        } catch (_: Exception) {}
    }

    @SuppressLint("MissingPermission")
    private fun scanWifiNow() {
        if (!hasWifiScanPermission() || wifiManager == null) return
        try {
            @Suppress("DEPRECATION")
            wifiManager.startScan()
        } catch (_: Exception) {}
        readWifiResults()
    }

    private fun estimateBearingFromCompassGradient(key: String, filteredRssi: Float): Pair<Float?, Boolean> {
        val bins = azimuthRssiBins.getOrPut(key) { FloatArray(24) { -120f } }
        val counts = azimuthSampleCounts.getOrPut(key) { IntArray(24) { 0 } }
        val binIdx = (((currentPhoneHeadingDeg % 360f) + 360f) % 360f / 15f).toInt().coerceIn(0, 23)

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

    @SuppressLint("MissingPermission")
    private fun readWifiResults() {
        if (!hasWifiScanPermission() || wifiManager == null) return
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
                val filteredRssi = kf.update(rawRssi.toFloat())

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
        val serviceTypes = listOf(
            "_googlecast._tcp." to "Cast / Smart TV",
            "_airplay._tcp." to "AirPlay Device",
            "_ipp._tcp." to "Network Printer",
            "_http._tcp." to "LAN Web / IoT Hub"
        )

        for ((serviceType, typeLabel) in serviceTypes) {
            try {
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String?) {}
                    override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                        serviceInfo ?: return
                        resolveNsdService(serviceInfo, typeLabel)
                    }
                    override fun onServiceLost(serviceInfo: NsdServiceInfo?) {}
                    override fun onDiscoveryStopped(serviceType: String?) {}
                    override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {}
                    override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
                }
                nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                nsdListeners.add(listener)
            } catch (_: Exception) {}
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveNsdService(info: NsdServiceInfo, typeLabel: String) {
        try {
            nsdManager?.resolveService(
                info,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {}
                    override fun onServiceResolved(resolved: NsdServiceInfo?) {
                        resolved ?: return
                        val host = resolved.host?.hostAddress ?: return
                        val name = resolved.serviceName?.takeIf { it.isNotBlank() } ?: typeLabel
                        val key = "NSD:$host:${resolved.port}"
                        // mDNS resolves real IP & port on the LAN but does not provide RF RSSI or physical range.
                        // Mark hasSignalMetrics = false instead of inventing fake RSSI or fake meters.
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
            )
        } catch (_: Exception) {}
    }

    private fun stopNsdDiscovery() {
        for (l in nsdListeners) {
            try {
                nsdManager?.stopServiceDiscovery(l)
            } catch (_: Exception) {}
        }
        nsdListeners.clear()
    }

    @SuppressLint("MissingPermission")
    private fun scanCellTowers() {
        val hasFine = ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine || telephonyManager == null) return

        try {
            val cells = telephonyManager.allCellInfo ?: return
            for (cell in cells.take(6)) {
                var towerId = ""
                var radioType = ""
                var rssiDbm = -100
                var freqMhz = 1800f

                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cell is CellInfoNr -> {
                        val strength = cell.cellSignalStrength as? CellSignalStrengthNr
                        rssiDbm = strength?.ssRsrp ?: Int.MIN_VALUE
                        radioType = "5G NR"
                        freqMhz = 3500f
                        towerId = "NR-${cell.cellIdentity.hashCode() and 0xFFF}"
                    }
                    cell is CellInfoLte -> {
                        rssiDbm = cell.cellSignalStrength.dbm
                        radioType = "4G LTE"
                        freqMhz = 1800f
                        val pci = cell.cellIdentity.pci
                        towerId = "LTE-PCI:$pci"
                    }
                    cell is CellInfoWcdma -> {
                        rssiDbm = cell.cellSignalStrength.dbm
                        radioType = "3G WCDMA"
                        freqMhz = 2100f
                        towerId = "3G-PSC:${cell.cellIdentity.psc}"
                    }
                    cell is CellInfoGsm -> {
                        rssiDbm = cell.cellSignalStrength.dbm
                        radioType = "2G GSM"
                        freqMhz = 900f
                        towerId = "GSM-CID:${cell.cellIdentity.cid}"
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
                        lastSeenTimestampMs = System.currentTimeMillis()
                    )
                }
            }
        } catch (_: Exception) {}
    }

    private fun emitAll() {
        val now = System.currentTimeMillis()
        val active = deviceMap.values
            .filter { (now - it.lastSeenTimestampMs) < 90_000L }
            .sortedWith(compareBy<BleDevicePhysics> { !it.hasSignalMetrics }.thenBy { it.estimatedDistanceMeters })
        _extraDetectedDevices.value = active
    }
}
