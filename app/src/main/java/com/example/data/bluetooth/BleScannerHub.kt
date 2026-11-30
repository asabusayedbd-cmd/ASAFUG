package com.example.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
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
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlin.math.sqrt

class BleScannerHub(private val context: Context) {

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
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

    // Per-device Kalman filters, RSSI buffers, and Synthetic Aperture Compass RSSI sectors
    private val kalmanFilters = ConcurrentHashMap<String, KalmanFilter1D>()
    private val deviceHistory = ConcurrentHashMap<String, MutableList<Float>>()
    // 24 compass bins (15 deg each) storing average RSSI seen while phone faces that heading
    private val azimuthRssiBins = ConcurrentHashMap<String, FloatArray>()
    private val azimuthSampleCounts = ConcurrentHashMap<String, IntArray>()

    @Volatile
    private var currentPhoneHeadingDeg: Float = 0f

    private var scanCallback: ScanCallback? = null
    private var classicReceiver: BroadcastReceiver? = null
    private var stateReceiver: BroadcastReceiver? = null
    private var statusPollJob: Job? = null

    fun updatePhoneHeading(headingDeg: Float) {
        currentPhoneHeadingDeg = headingDeg
    }

    fun checkPermissions(): Boolean {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
        _hasBluetoothPermission.value = granted
        _isBluetoothEnabled.value = bluetoothAdapter?.isEnabled == true
        return granted
    }

    fun start(scope: CoroutineScope) {
        registerBluetoothStateReceiver()
        checkPermissions()
        startScanning()

        statusPollJob?.cancel()
        statusPollJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val enabled = bluetoothAdapter?.isEnabled == true
                _isBluetoothEnabled.value = enabled
                checkPermissions()
                // Purge stale real devices not seen in > 45 seconds
                val now = System.currentTimeMillis()
                val activeList = _detectedDevices.value.filter {
                    (now - it.lastSeenTimestampMs) < 45_000L
                }
                if (activeList.size != _detectedDevices.value.size) {
                    _detectedDevices.value = activeList
                }
                delay(2000)
            }
        }
    }

    fun stop() {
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
                        startScanning()
                    } else if (state == BluetoothAdapter.STATE_OFF) {
                        stopScanning()
                    }
                }
            }
        }
        try {
            context.registerReceiver(stateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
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
        if (_isScanning.value) return

        // 1. Start Low-Latency BLE Scanner
        try {
            bleScanner = bluetoothAdapter.bluetoothLeScanner
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()

            scanCallback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult?) {
                    result?.let { processBleScanResult(it) }
                }

                override fun onBatchScanResults(results: MutableList<ScanResult>?) {
                    results?.forEach { processBleScanResult(it) }
                }

                override fun onScanFailed(errorCode: Int) {
                    // Wait for next scan cycle
                }
            }

            bleScanner?.startScan(null, settings, scanCallback)
            _isScanning.value = true
        } catch (_: Exception) {
            _isScanning.value = false
        }

        // 2. Also run Classic Bluetooth discovery to detect headphones, speakers, laptops & phones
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
                                    device.name ?: "BT Device ${device.address.takeLast(5)}"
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
                context.registerReceiver(classicReceiver, IntentFilter(BluetoothDevice.ACTION_FOUND))
            }
            if (!bluetoothAdapter.isDiscovering) {
                bluetoothAdapter.startDiscovery()
            }
        } catch (_: Exception) {}
    }

    @SuppressLint("MissingPermission")
    fun stopScanning() {
        try {
            if (scanCallback != null && bleScanner != null) {
                bleScanner?.stopScan(scanCallback)
            }
        } catch (_: Exception) {}
        try {
            if (bluetoothAdapter?.isDiscovering == true) {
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
            scanRecord?.deviceName ?: device.name ?: "BLE Node ${address.takeLast(5)}"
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
            scanRecord?.serviceUuids?.map { it.uuid.toString().uppercase() } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        var openDroneSummary = ""
        try {
            val sData = scanRecord?.serviceData
            if (sData != null) {
                for ((uuid, bytes) in sData) {
                    if (uuid.uuid.toString().uppercase().contains("FFFA") && bytes != null) {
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
                    mfgPrefixHex = data.take(3).joinToString("") { "%02X".format(it) }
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
        val filteredRssi = filter.update(rawRssi.toFloat())

        // 2. Rolling RSSI history & Standard Deviation (sigma)
        val history = deviceHistory.getOrPut(address) { mutableListOf() }
        history.add(filteredRssi)
        if (history.size > 25) history.removeAt(0)

        val rssiStdDev = if (history.size >= 3) {
            val mean = history.average().toFloat()
            val varSum = history.map { (it - mean).pow(2) }.average().toFloat()
            sqrt(varSum).coerceIn(1.2f, 8.0f)
        } else {
            3.0f
        }

        // 3. Synthetic Aperture Azimuth-RSSI Gradient Bearing Estimator
        // Tracks real signal strength per 15-deg compass bin as user turns holding the phone.
        // Remains null (uncalibrated) until >= 4 distinct azimuth bins are sampled.
        val bins = azimuthRssiBins.getOrPut(address) { FloatArray(24) { -120f } }
        val counts = azimuthSampleCounts.getOrPut(address) { IntArray(24) { 0 } }
        val binIdx = (((currentPhoneHeadingDeg % 360f) + 360f) % 360f / 15f).toInt().coerceIn(0, 23)

        if (counts[binIdx] == 0) {
            bins[binIdx] = filteredRssi
        } else {
            bins[binIdx] = bins[binIdx] * 0.7f + filteredRssi * 0.3f
        }
        counts[binIdx]++

        val populatedBins = counts.count { it > 0 }
        val isBearingCalibrated = populatedBins >= 4
        val bearing: Float? = if (isBearingCalibrated) {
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

        val updatedDevice = BleDevicePhysics(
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
            rssiHistory = history.toList(),
            vendorOuiName = ouiMatch?.vendorName.orEmpty(),
            bleCompanyId = bleCompanyId,
            bleFingerprint = bleFingerprint,
            serviceUuidsHex = serviceUuidsHex,
            openDroneIdSummary = openDroneIdSummary
        )

        val currentList = _detectedDevices.value.toMutableList()
        val index = currentList.indexOfFirst { it.address == address }
        if (index >= 0) {
            currentList[index] = updatedDevice
        } else {
            currentList.add(updatedDevice)
        }
        currentList.sortBy { it.estimatedDistanceMeters }
        _detectedDevices.value = currentList
    }

    private fun recalculateAllDevices() {
        val config = _rfConfig.value
        val updated = _detectedDevices.value.map { dev ->
            val distance = PhysicsCalculator.calculateDistanceMeters(dev.filteredRssi, config.referenceTxPower, config.pathLossExponent)
            val minDist = PhysicsCalculator.calculateDistanceMeters(dev.filteredRssi + 2.5f, config.referenceTxPower, config.pathLossExponent)
            val maxDist = PhysicsCalculator.calculateDistanceMeters(dev.filteredRssi - 2.5f, config.referenceTxPower, config.pathLossExponent)

            dev.copy(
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
        }.sortedBy { it.estimatedDistanceMeters }

        _detectedDevices.value = updated
    }
}
