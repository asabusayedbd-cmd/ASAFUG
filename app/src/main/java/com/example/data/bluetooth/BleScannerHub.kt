package com.example.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.data.model.BleDevicePhysics
import com.example.data.model.DeviceCategory
import com.example.data.model.RfEnvironmentConfig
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
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlin.math.sqrt

class BleScannerHub(private val context: Context) {

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private var bleScanner: BluetoothLeScanner? = null

    private val _rfConfig = MutableStateFlow(RfEnvironmentConfig())
    val rfConfig: StateFlow<RfEnvironmentConfig> = _rfConfig.asStateFlow()

    private val _detectedDevices = MutableStateFlow<List<BleDevicePhysics>>(emptyList())
    val detectedDevices: StateFlow<List<BleDevicePhysics>> = _detectedDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _isBluetoothEnabled = MutableStateFlow(bluetoothAdapter?.isEnabled == true)
    val isBluetoothEnabled: StateFlow<Boolean> = _isBluetoothEnabled.asStateFlow()

    private val _hasBluetoothPermission = MutableStateFlow(false)
    val hasBluetoothPermission: StateFlow<Boolean> = _hasBluetoothPermission.asStateFlow()

    private val _isLocationEnabled = MutableStateFlow(checkLocationServiceEnabled())
    val isLocationEnabled: StateFlow<Boolean> = _isLocationEnabled.asStateFlow()

    private val _scanErrorNote = MutableStateFlow("")
    val scanErrorNote: StateFlow<String> = _scanErrorNote.asStateFlow()

    // Thread-safe device registry, Kalman filters, RSSI buffers, and Synthetic Aperture Compass RSSI sectors
    private val deviceMap = ConcurrentHashMap<String, BleDevicePhysics>()
    private val kalmanFilters = ConcurrentHashMap<String, KalmanFilter1D>()
    private val deviceHistory = ConcurrentHashMap<String, MutableList<Float>>()
    // 24 compass bins (15 deg each) storing average RSSI seen while phone faces that heading
    private val azimuthRssiBins = ConcurrentHashMap<String, FloatArray>()
    private val azimuthSampleCounts = ConcurrentHashMap<String, IntArray>()

    @Volatile
    private var currentPhoneHeadingDeg: Float = 0f

    @Volatile
    private var lastBleStartMs: Long = 0L

    @Volatile
    private var lastClassicBurstMs: Long = 0L

    @Volatile
    var shouldSuppressClassicInquiry: () -> Boolean = { false }

    @Volatile
    private var forceLegacyBleScanOnly: Boolean = false

    private var scanCallback: ScanCallback? = null
    private var classicReceiver: BroadcastReceiver? = null
    private var stateReceiver: BroadcastReceiver? = null
    private var statusPollJob: Job? = null
    private var classicBurstJob: Job? = null
    private var hubScope: CoroutineScope? = null

    fun updatePhoneHeading(headingDeg: Float) {
        currentPhoneHeadingDeg = headingDeg
    }

    private fun checkLocationServiceEnabled(): Boolean {
        val lm = locationManager ?: return true
        return try {
            LocationManagerCompat.isLocationEnabled(lm)
        } catch (_: Exception) {
            true
        }
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun checkPermissions(): Boolean {
        val scanGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
        _hasBluetoothPermission.value = scanGranted
        _isBluetoothEnabled.value = try {
            bluetoothAdapter?.isEnabled == true
        } catch (_: Exception) {
            false
        }
        _isLocationEnabled.value = checkLocationServiceEnabled()
        return scanGranted
    }

    fun start(scope: CoroutineScope) {
        hubScope = scope
        registerBluetoothStateReceiver()
        checkPermissions()
        startScanning()

        statusPollJob?.cancel()
        statusPollJob = scope.launch(Dispatchers.Default) {
            var tick = 0
            while (isActive) {
                val permOk = checkPermissions()
                val btOn = _isBluetoothEnabled.value
                val now = System.currentTimeMillis()

                // Auto-recover scanning if permissions or BT/Location were turned on after launch, or if scan failed
                if (permOk && btOn && !_isScanning.value && (now - lastBleStartMs) > 4_000L) {
                    startScanning()
                }

                // Refresh connected BLE peripherals (e.g. watches/earbuds that stop advertising while connected)
                if (permOk && btOn) {
                    collectConnectedBleDevices()
                }

                // Staggered Classic BT BR/EDR inquiry every ~36s (suppressed while GATT or BLE Mesh is active!)
                if (permOk && btOn && tick >= 2 && (now - lastClassicBurstMs) > 36_000L && !shouldSuppressClassicInquiry()) {
                    triggerClassicDiscoveryBurst()
                }

                // Purge stale real devices not seen in > 45 seconds
                var removed = false
                val iter = deviceMap.entries.iterator()
                while (iter.hasNext()) {
                    val entry = iter.next()
                    if ((now - entry.value.lastSeenTimestampMs) >= 45_000L) {
                        iter.remove()
                        removed = true
                    }
                }
                if (removed) {
                    emitDevices()
                }

                tick++
                delay(2000)
            }
        }
    }

    fun rescanNow(scope: CoroutineScope? = hubScope) {
        if (scope != null) hubScope = scope
        checkPermissions()
        val now = System.currentTimeMillis()
        if ((now - lastBleStartMs) > 2500L) {
            stopScanning()
            startScanning()
        }
        collectConnectedBleDevices()
        if (!shouldSuppressClassicInquiry()) {
            triggerClassicDiscoveryBurst(force = true)
        }
    }

    fun stop() {
        classicBurstJob?.cancel()
        classicBurstJob = null
        stopScanning()
        unregisterReceivers()
        statusPollJob?.cancel()
        statusPollJob = null
    }

    private fun registerBluetoothStateReceiver() {
        if (stateReceiver != null) return
        stateReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    _isBluetoothEnabled.value = (state == BluetoothAdapter.STATE_ON)
                    if (state == BluetoothAdapter.STATE_ON) {
                        _scanErrorNote.value = ""
                        forceLegacyBleScanOnly = false
                        startScanning()
                    } else if (state == BluetoothAdapter.STATE_OFF) {
                        stopScanning()
                    }
                }
            }
        }
        try {
            ContextCompat.registerReceiver(
                context,
                stateReceiver,
                IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (_: Exception) {}
    }

    private fun unregisterReceivers() {
        try {
            stateReceiver?.let { context.unregisterReceiver(it) }
        } catch (_: Exception) {}
        stateReceiver = null
        try {
            classicReceiver?.let { context.unregisterReceiver(it) }
        } catch (_: Exception) {}
        classicReceiver = null
    }

    fun setPathLossExponent(n: Float) {
        _rfConfig.value = _rfConfig.value.copy(pathLossExponent = n.coerceIn(1.5f, 4.5f))
        recalculateAllDevices()
    }

    fun setReferenceTxPower(txPower: Int) {
        _rfConfig.value = _rfConfig.value.copy(referenceTxPower = txPower.coerceIn(-80, -35))
        recalculateAllDevices()
    }

    fun setRadarMaxRange(rangeMeters: Float) {
        _rfConfig.value = _rfConfig.value.copy(radarMaxRangeMeters = rangeMeters.coerceIn(3f, 150f))
    }

    @SuppressLint("MissingPermission")
    fun startScanning() {
        if (!checkPermissions()) {
            _isScanning.value = false
            return
        }
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            _isBluetoothEnabled.value = false
            _isScanning.value = false
            return
        }
        _isBluetoothEnabled.value = true
        if (_isScanning.value && scanCallback != null) return

        // Start Low-Latency Aggressive BLE Scanner (both Legacy + BLE 5.0 Extended/Coded PHY when supported)
        try {
            bleScanner = bluetoothAdapter.bluetoothLeScanner
            if (bleScanner == null) {
                _isScanning.value = false
                _scanErrorNote.value = "BLE_SCANNER_UNAVAILABLE"
                return
            }

            val settingsBuilder = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
                .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
                .setReportDelay(0L)

            if (!forceLegacyBleScanOnly &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                bluetoothAdapter.isLeExtendedAdvertisingSupported
            ) {
                settingsBuilder.setLegacy(false)
                settingsBuilder.setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
            }

            val cb = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult?) {
                    result?.let { processBleScanResult(it) }
                }

                override fun onBatchScanResults(results: MutableList<ScanResult>?) {
                    results?.forEach { processBleScanResult(it) }
                }

                override fun onScanFailed(errorCode: Int) {
                    if (errorCode != SCAN_FAILED_ALREADY_STARTED) {
                        scanCallback = null
                        _isScanning.value = false
                        // Auto-fallback to universal Legacy BLE scan if extended PHY HAL rejects settings
                        if (!forceLegacyBleScanOnly) {
                            forceLegacyBleScanOnly = true
                            _scanErrorNote.value = ""
                            startScanning()
                        } else {
                            _scanErrorNote.value = "BLE_SCAN_ERR_$errorCode"
                        }
                    }
                }
            }

            scanCallback = cb
            lastBleStartMs = System.currentTimeMillis()
            bleScanner?.startScan(null, settingsBuilder.build(), cb)
            _scanErrorNote.value = ""
            _isScanning.value = true
        } catch (e: Exception) {
            scanCallback = null
            _isScanning.value = false
            if (!forceLegacyBleScanOnly) {
                forceLegacyBleScanOnly = true
                startScanning()
            } else {
                _scanErrorNote.value = e.javaClass.simpleName
            }
        }

        collectConnectedBleDevices()
    }

    @SuppressLint("MissingPermission")
    private fun triggerClassicDiscoveryBurst(force: Boolean = false) {
        if (!hasConnectPermission() || bluetoothAdapter == null || !bluetoothAdapter.isEnabled || shouldSuppressClassicInquiry()) return
        val now = System.currentTimeMillis()
        if (!force && (now - lastClassicBurstMs) < 30_000L) return
        lastClassicBurstMs = now

        try {
            if (classicReceiver == null) {
                classicReceiver = object : BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, intent: Intent?) {
                        if (intent?.action == BluetoothDevice.ACTION_FOUND) {
                            val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                            } else {
                                @Suppress("DEPRECATION")
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                            }
                            val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                            if (device != null && rssi != Short.MIN_VALUE.toInt()) {
                                val devName = try {
                                    if (hasConnectPermission()) {
                                        device.name ?: "BT Device ${device.address.takeLast(5)}"
                                    } else {
                                        "BT Device ${device.address.takeLast(5)}"
                                    }
                                } catch (_: Exception) {
                                    "BT Device ${device.address.takeLast(5)}"
                                }
                                updateDevice(
                                    address = device.address,
                                    name = devName,
                                    transportType = "CLASSIC",
                                    manufacturerOrSpec = "Bluetooth BR/EDR",
                                    rawRssi = rssi,
                                    txPower = _rfConfig.value.referenceTxPower
                                )
                            }
                        }
                    }
                }
                ContextCompat.registerReceiver(
                    context,
                    classicReceiver,
                    IntentFilter(BluetoothDevice.ACTION_FOUND),
                    ContextCompat.RECEIVER_EXPORTED
                )
            }

            if (bluetoothAdapter.isDiscovering) {
                if (!force) return
                bluetoothAdapter.cancelDiscovery()
            }
            bluetoothAdapter.startDiscovery()

            // Stop Classic inquiry after 9s so the shared 2.4 GHz radio returns full bandwidth to BLE
            classicBurstJob?.cancel()
            classicBurstJob = hubScope?.launch(Dispatchers.Default) {
                delay(9_000L)
                try {
                    if (hasConnectPermission() && bluetoothAdapter.isDiscovering) {
                        bluetoothAdapter.cancelDiscovery()
                    }
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    @SuppressLint("MissingPermission")
    private fun collectConnectedBleDevices() {
        if (!hasConnectPermission() || bluetoothManager == null || bluetoothAdapter?.isEnabled != true) return
        try {
            val gattDevs = bluetoothManager.getConnectedDevices(BluetoothProfile.GATT)
            val gattServerDevs = bluetoothManager.getConnectedDevices(BluetoothProfile.GATT_SERVER)
            insertConnectedProfileDevices(gattDevs, isClassicAudio = false)
            insertConnectedProfileDevices(gattServerDevs, isClassicAudio = false)

            // Also inspect active connected Classic Bluetooth Audio (A2DP / HFP) links
            for (profile in listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)) {
                if (bluetoothAdapter.getProfileConnectionState(profile) == BluetoothAdapter.STATE_CONNECTED) {
                    bluetoothAdapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                        override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                            try {
                                insertConnectedProfileDevices(proxy.connectedDevices, isClassicAudio = true)
                            } catch (_: Exception) {
                            } finally {
                                bluetoothAdapter.closeProfileProxy(p, proxy)
                            }
                        }

                        override fun onServiceDisconnected(p: Int) {}
                    }, profile)
                }
            }
        } catch (_: Exception) {}
    }

    @SuppressLint("MissingPermission")
    private fun insertConnectedProfileDevices(connected: List<BluetoothDevice>, isClassicAudio: Boolean) {
        val now = System.currentTimeMillis()
        var added = false
        for (dev in connected) {
            val addr = dev.address ?: continue
            val existing = deviceMap[addr]
            if (existing == null || !existing.hasSignalMetrics) {
                val devName = try {
                    dev.name?.takeIf { it.isNotBlank() }
                        ?: if (isClassicAudio) "BT Audio ${addr.takeLast(5)}" else "Connected BLE ${addr.takeLast(5)}"
                } catch (_: Exception) {
                    "Connected BT ${addr.takeLast(5)}"
                }
                val ouiMatch = com.example.data.security.OuiVendorDatabase.lookupMac(addr)
                deviceMap[addr] = BleDevicePhysics(
                    address = addr,
                    name = devName,
                    transportType = if (isClassicAudio) "CLASSIC Connected" else "BLE Connected",
                    category = if (isClassicAudio) DeviceCategory.CLASSIC_BT else DeviceCategory.BLE,
                    frequencyMhz = 2440f,
                    channelInfo = if (isClassicAudio) "Active A2DP/HFP Audio" else "Active GATT Link",
                    manufacturerOrSpec = ouiMatch?.vendorName
                        ?: if (isClassicAudio) "Connected BT Audio" else "Connected Peripheral",
                    hasSignalMetrics = false,
                    rawRssi = 0,
                    filteredRssi = 0f,
                    txPower = _rfConfig.value.referenceTxPower,
                    pathLossExponent = _rfConfig.value.pathLossExponent,
                    estimatedDistanceMeters = 1.0f,
                    minDistanceMeters = 0.5f,
                    maxDistanceMeters = 2.0f,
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
                    lastSeenTimestampMs = now,
                    vendorOuiName = ouiMatch?.vendorName.orEmpty()
                )
                added = true
            }
        }
        if (added) emitDevices()
    }

    @SuppressLint("MissingPermission")
    fun stopScanning() {
        try {
            if (scanCallback != null && bleScanner != null) {
                bleScanner?.stopScan(scanCallback)
            }
        } catch (_: Exception) {}
        try {
            if (hasConnectPermission() && bluetoothAdapter?.isDiscovering == true) {
                bluetoothAdapter.cancelDiscovery()
            }
        } catch (_: Exception) {}
        scanCallback = null
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    private fun processBleScanResult(result: ScanResult) {
        val device = result.device ?: return
        val address = device.address ?: return
        val scanRecord = result.scanRecord
        val name = try {
            val fromRecord = scanRecord?.deviceName?.takeIf { it.isNotBlank() }
            val fromDevice = if (hasConnectPermission()) device.name?.takeIf { it.isNotBlank() } else null
            fromRecord ?: fromDevice ?: "BLE Node ${address.takeLast(5)}"
        } catch (_: Exception) {
            "BLE Node ${address.takeLast(5)}"
        }

        val rawRssi = result.rssi
        val txPower = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && result.txPower != ScanResult.TX_POWER_NOT_PRESENT) {
            result.txPower.coerceIn(-75, -35)
        } else {
            _rfConfig.value.referenceTxPower
        }

        val serviceUuidsHex = try {
            scanRecord?.serviceUuids?.map { it.uuid.toString().uppercase(Locale.US) } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        var openDroneSummary = ""
        try {
            val sData = scanRecord?.serviceData
            if (sData != null) {
                for ((uuid, bytes) in sData) {
                    if (uuid.uuid.toString().uppercase(Locale.US).contains("FFFA") && bytes != null) {
                        val parsed = com.example.data.security.OpenDroneIdParser.parseBleServiceData(bytes)
                        if (parsed != null) {
                            openDroneSummary = parsed.toSummary()
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        var companyId: Int? = null
        var mfgFirstByte: Int? = null
        var mfgPrefixHex = ""
        val mfgSpec = try {
            val msd = scanRecord?.manufacturerSpecificData
            if (msd != null && msd.size() > 0) {
                companyId = msd.keyAt(0)
                val data = msd.valueAt(0)
                if (data != null && data.isNotEmpty()) {
                    mfgFirstByte = data[0].toInt() and 0xFF
                    mfgPrefixHex = data.take(3).joinToString("") { String.format(Locale.US, "%02X", it) }
                }
                PhysicsCalculator.identifyBleCompany(companyId) ?: ""
            } else ""
        } catch (_: Exception) {
            ""
        }

        val trackerClass = com.example.data.security.OuiVendorDatabase.classifyBleTrackerType(
            companyId = companyId,
            mfgDataFirstByte = mfgFirstByte,
            serviceUuidsHex = serviceUuidsHex
        )
        val combinedSpec = listOfNotNull(
            mfgSpec.takeIf { it.isNotBlank() },
            trackerClass
        ).distinct().joinToString(" • ")

        val fpSource = "${companyId ?: 0}|$mfgPrefixHex|${serviceUuidsHex.sorted().joinToString(",")}|$txPower"
        val bleFingerprint = if (companyId != null || serviceUuidsHex.isNotEmpty()) {
            com.example.data.physics.AdvancedSignalMath.computeSha256Hex(fpSource).take(16)
        } else {
            address
        }

        updateDevice(
            address = address,
            name = name,
            transportType = "BLE",
            manufacturerOrSpec = combinedSpec,
            rawRssi = rawRssi,
            txPower = txPower,
            bleCompanyId = companyId,
            bleFingerprint = bleFingerprint,
            serviceUuidsHex = serviceUuidsHex,
            openDroneIdSummary = openDroneSummary
        )
    }

    private fun updateDevice(
        address: String,
        name: String,
        transportType: String,
        manufacturerOrSpec: String,
        rawRssi: Int,
        txPower: Int,
        bleCompanyId: Int? = null,
        bleFingerprint: String = "",
        serviceUuidsHex: List<String> = emptyList(),
        openDroneIdSummary: String = ""
    ) {
        val config = _rfConfig.value

        // 1. 1D Kalman Filter update
        val filter = kalmanFilters.getOrPut(address) { KalmanFilter1D(initialState = rawRssi.toFloat()) }
        val filteredRssi = synchronized(filter) { filter.update(rawRssi.toFloat()) }

        // 2. Rolling RSSI history & Standard Deviation (sigma)
        val history = deviceHistory.getOrPut(address) { mutableListOf() }
        val historySnapshot: List<Float>
        val rssiStdDev: Float
        synchronized(history) {
            history.add(filteredRssi)
            if (history.size > 25) history.removeAt(0)
            historySnapshot = history.toList()
            rssiStdDev = if (history.size >= 3) {
                val mean = history.average().toFloat()
                val varSum = history.map { (it - mean).pow(2) }.average().toFloat()
                sqrt(varSum).coerceIn(1.2f, 8.0f)
            } else {
                3.0f
            }
        }

        // 3. Synthetic Aperture Azimuth-RSSI Gradient Bearing Estimator
        val bins = azimuthRssiBins.getOrPut(address) { FloatArray(24) { -120f } }
        val counts = azimuthSampleCounts.getOrPut(address) { IntArray(24) }
        val binIdx = (((currentPhoneHeadingDeg % 360f) + 360f) % 360f / 15f).toInt().coerceIn(0, 23)

        val bearing: Float?
        val isBearingCalibrated: Boolean
        synchronized(bins) {
            if (counts[binIdx] == 0) {
                bins[binIdx] = filteredRssi
            } else {
                bins[binIdx] = bins[binIdx] * 0.7f + filteredRssi * 0.3f
            }
            counts[binIdx]++

            val populatedBins = counts.count { it > 0 }
            isBearingCalibrated = populatedBins >= 4
            bearing = if (isBearingCalibrated) {
                var bestBin = 0
                var bestRssi = -999f
                for (b in 0 until 24) {
                    if (counts[b] > 0 && bins[b] > bestRssi) {
                        bestRssi = bins[b]
                        bestBin = b
                    }
                }
                (bestBin * 15f) + 7.5f
            } else {
                null
            }
        }

        // 4. Full RF Spatial Physics Calculations
        val distance = PhysicsCalculator.calculateDistanceMeters(filteredRssi, txPower, config.pathLossExponent)
        val minDist = PhysicsCalculator.calculateDistanceMeters(filteredRssi + rssiStdDev, txPower, config.pathLossExponent)
        val maxDist = PhysicsCalculator.calculateDistanceMeters(filteredRssi - rssiStdDev, txPower, config.pathLossExponent)
        val sphericalArea = PhysicsCalculator.calculateSphericalWaveArea(distance)
        val circularArea = PhysicsCalculator.calculateCircularFootprintArea(distance)
        val uncertaintyArea = PhysicsCalculator.calculateAnnulusAreaM2(minDist, maxDist)
        val volumeM3 = PhysicsCalculator.calculateSpatialVolumeM3(distance)
        val powerDensity = PhysicsCalculator.calculatePowerFluxDensity(distance, 0f)
        val electricField = PhysicsCalculator.calculateElectricFieldMvM(distance, 0f)
        val fresnelRadius = PhysicsCalculator.calculateFresnelZoneRadius(distance, config.frequencyGhz)
        val fspl = PhysicsCalculator.calculateFspl(distance, config.frequencyGhz * 1000f)

        val ouiMatch = com.example.data.security.OuiVendorDatabase.lookupMac(address)

        deviceMap[address] = BleDevicePhysics(
            address = address,
            name = name,
            transportType = transportType,
            category = if (transportType == "CLASSIC") DeviceCategory.CLASSIC_BT else DeviceCategory.BLE,
            frequencyMhz = 2440f,
            channelInfo = "2.44 GHz ISM",
            manufacturerOrSpec = manufacturerOrSpec,
            hasSignalMetrics = true,
            rawRssi = rawRssi,
            filteredRssi = filteredRssi,
            txPower = txPower,
            pathLossExponent = config.pathLossExponent,
            estimatedDistanceMeters = distance,
            minDistanceMeters = minDist,
            maxDistanceMeters = maxDist,
            sphericalWaveAreaM2 = sphericalArea,
            circularFootprintAreaM2 = circularArea,
            uncertaintyRingAreaM2 = uncertaintyArea,
            spatialVolumeM3 = volumeM3,
            powerFluxDensityUwM2 = powerDensity,
            electricFieldMvM = electricField,
            fresnelZoneRadiusMeters = fresnelRadius,
            fsplDb = fspl,
            rawBearingDegrees = bearing,
            isBearingCalibrated = isBearingCalibrated,
            lastSeenTimestampMs = System.currentTimeMillis(),
            rssiHistory = historySnapshot,
            vendorOuiName = ouiMatch?.vendorName.orEmpty(),
            bleCompanyId = bleCompanyId,
            bleFingerprint = bleFingerprint,
            serviceUuidsHex = serviceUuidsHex,
            openDroneIdSummary = openDroneIdSummary
        )
        emitDevices()
    }

    private fun emitDevices() {
        _detectedDevices.value = deviceMap.values.sortedWith(
            compareBy<BleDevicePhysics> { !it.hasSignalMetrics }
                .thenBy { it.estimatedDistanceMeters }
        )
    }

    private fun recalculateAllDevices() {
        val config = _rfConfig.value
        for ((key, dev) in deviceMap) {
            if (!dev.hasSignalMetrics) continue
            val distance = PhysicsCalculator.calculateDistanceMeters(dev.filteredRssi, config.referenceTxPower, config.pathLossExponent)
            val minDist = PhysicsCalculator.calculateDistanceMeters(dev.filteredRssi + 2.5f, config.referenceTxPower, config.pathLossExponent)
            val maxDist = PhysicsCalculator.calculateDistanceMeters(dev.filteredRssi - 2.5f, config.referenceTxPower, config.pathLossExponent)

            deviceMap[key] = dev.copy(
                txPower = config.referenceTxPower,
                pathLossExponent = config.pathLossExponent,
                estimatedDistanceMeters = distance,
                minDistanceMeters = minDist,
                maxDistanceMeters = maxDist,
                sphericalWaveAreaM2 = PhysicsCalculator.calculateSphericalWaveArea(distance),
                circularFootprintAreaM2 = PhysicsCalculator.calculateCircularFootprintArea(distance),
                uncertaintyRingAreaM2 = PhysicsCalculator.calculateAnnulusAreaM2(minDist, maxDist),
                spatialVolumeM3 = PhysicsCalculator.calculateSpatialVolumeM3(distance),
                powerFluxDensityUwM2 = PhysicsCalculator.calculatePowerFluxDensity(distance, 0f),
                electricFieldMvM = PhysicsCalculator.calculateElectricFieldMvM(distance, 0f),
                fresnelZoneRadiusMeters = PhysicsCalculator.calculateFresnelZoneRadius(distance, config.frequencyGhz),
                fsplDb = PhysicsCalculator.calculateFspl(distance, config.frequencyGhz * 1000f)
            )
        }
        emitDevices()
    }
}
