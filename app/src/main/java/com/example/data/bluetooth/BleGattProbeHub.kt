package com.example.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Parcelable
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class GattProbeReading(
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val targetAddress: String = "",
    val targetName: String = "",
    val bondStateLabel: String = "",
    val serviceSummary: String = "",
    val liveRssiDbm: Int? = null,
    val deviceGapName: String? = null,
    val manufacturerName: String? = null,
    val modelNumber: String? = null,
    val batteryPercent: Int? = null,
    val temperatureC: Float? = null,
    val humidityPercent: Float? = null,
    val pressureHpa: Float? = null,
    val heartRateBpm: Int? = null,
    val statusNote: String = ""
)

/**
 * Real Bluetooth Low Energy GATT & Classic Pairing/SDP Connection Bridge.
 * - Cancels interfering Classic inquiry prior to connecting
 * - Forces BluetoothDevice.TRANSPORT_LE on connectGatt to eliminate dual-mode error 133
 * - Always calls gatt.close() on disconnect/error to prevent client-slot exhaustion
 * - Auto-retries once on transient GATT status 133 / 8 and enforces a 12s connect timeout
 * - Supports OS-level Bluetooth bonding (createBond) & SDP service UUID inspection
 */
class BleGattProbeHub(private val context: Context) {

    private val bluetoothAdapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val _reading = MutableStateFlow(GattProbeReading())
    val reading: StateFlow<GattProbeReading> = _reading.asStateFlow()

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var connectTimeoutJob: Job? = null
    private var retryJob: Job? = null

    @Volatile
    private var activeGatt: BluetoothGatt? = null

    @Volatile
    private var currentSessionId: Long = 0L

    private val charQueue = ArrayDeque<BluetoothGattCharacteristic>()
    private var bondReceiver: BroadcastReceiver? = null

    companion object {
        private val UUID_DEVICE_NAME = UUID.fromString("00002a00-0000-1000-8000-00805f9b34fb")
        private val UUID_BATTERY_LEVEL = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
        private val UUID_MODEL_NUMBER = UUID.fromString("00002a24-0000-1000-8000-00805f9b34fb")
        private val UUID_MANUFACTURER = UUID.fromString("00002a29-0000-1000-8000-00805f9b34fb")
        private val UUID_ESS_TEMP = UUID.fromString("00002a6e-0000-1000-8000-00805f9b34fb")
        private val UUID_ESS_HUMIDITY = UUID.fromString("00002a6f-0000-1000-8000-00805f9b34fb")
        private val UUID_ESS_PRESSURE = UUID.fromString("00002a6d-0000-1000-8000-00805f9b34fb")
        private val UUID_HEART_RATE = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun bondLabel(bondState: Int): String = when (bondState) {
        BluetoothDevice.BOND_BONDED -> "PAIRED"
        BluetoothDevice.BOND_BONDING -> "PAIRING..."
        else -> "UNPAIRED"
    }

    @SuppressLint("MissingPermission")
    fun probeDevice(address: String, name: String) {
        if (!hasConnectPermission() || bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            _reading.value = GattProbeReading(
                targetAddress = address,
                targetName = name,
                statusNote = if (!hasConnectPermission()) "NEED_BT_CONNECT_PERM" else "BT_RADIO_OFF"
            )
            return
        }
        closeActiveGattOnly()
        connectTimeoutJob?.cancel()
        retryJob?.cancel()

        // Critical Android BT stability rule: Classic inquiry blocks BLE GATT connections (status 133)
        try {
            if (bluetoothAdapter.isDiscovering) {
                bluetoothAdapter.cancelDiscovery()
            }
        } catch (_: Exception) {}

        val device = try {
            bluetoothAdapter.getRemoteDevice(address)
        } catch (_: Exception) {
            _reading.value = GattProbeReading(targetAddress = address, targetName = name, statusNote = "INVALID_MAC")
            return
        }

        val sessionId = System.nanoTime()
        currentSessionId = sessionId

        _reading.value = GattProbeReading(
            isConnecting = true,
            targetAddress = address,
            targetName = name,
            bondStateLabel = try { bondLabel(device.bondState) } catch (_: Exception) { "" },
            statusNote = "CONNECTING_LE"
        )

        connectInternal(device, address, name, sessionId, allowRetry = true)
    }

    @SuppressLint("MissingPermission")
    private fun connectInternal(
        device: BluetoothDevice,
        address: String,
        name: String,
        sessionId: Long,
        allowRetry: Boolean
    ) {
        connectTimeoutJob?.cancel()
        connectTimeoutJob = ioScope.launch {
            delay(12_000L)
            if (currentSessionId == sessionId && _reading.value.isConnecting) {
                closeActiveGattOnly()
                _reading.update {
                    it.copy(
                        isConnecting = false,
                        isConnected = false,
                        statusNote = "CONN_TIMEOUT_12S"
                    )
                }
            }
        }

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (currentSessionId != sessionId) {
                    try { gatt.close() } catch (_: Exception) {}
                    return
                }

                if (status != BluetoothGatt.GATT_SUCCESS) {
                    connectTimeoutJob?.cancel()
                    try { gatt.close() } catch (_: Exception) {}
                    if (activeGatt === gatt) activeGatt = null

                    if (allowRetry && (status == 133 || status == 8 || status == 257)) {
                        _reading.update {
                            it.copy(
                                isConnecting = true,
                                isConnected = false,
                                statusNote = "RETRY_GATT_$status"
                            )
                        }
                        retryJob?.cancel()
                        retryJob = ioScope.launch {
                            delay(350L)
                            if (currentSessionId == sessionId) {
                                try {
                                    if (bluetoothAdapter?.isDiscovering == true) {
                                        bluetoothAdapter.cancelDiscovery()
                                    }
                                } catch (_: Exception) {}
                                connectInternal(device, address, name, sessionId, allowRetry = false)
                            }
                        }
                    } else {
                        _reading.update {
                            it.copy(
                                isConnecting = false,
                                isConnected = false,
                                statusNote = "GATT_ERR_$status"
                            )
                        }
                    }
                    return
                }

                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    connectTimeoutJob?.cancel()
                    _reading.update {
                        it.copy(
                            isConnecting = false,
                            isConnected = true,
                            statusNote = "DISCOVERING_SERVICES"
                        )
                    }
                    try {
                        gatt.discoverServices()
                    } catch (_: Exception) {
                        _reading.update { it.copy(statusNote = "DISCOVER_START_ERR") }
                    }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    connectTimeoutJob?.cancel()
                    try { gatt.close() } catch (_: Exception) {}
                    if (activeGatt === gatt) activeGatt = null
                    _reading.update {
                        it.copy(
                            isConnecting = false,
                            isConnected = false,
                            statusNote = "DISCONNECTED"
                        )
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (currentSessionId != sessionId) return
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    _reading.update { it.copy(statusNote = "DISCOVERY_FAIL_$status") }
                    return
                }
                val services = gatt.services ?: emptyList()
                val readableTargets = setOf(
                    UUID_DEVICE_NAME,
                    UUID_BATTERY_LEVEL,
                    UUID_MODEL_NUMBER,
                    UUID_MANUFACTURER,
                    UUID_ESS_TEMP,
                    UUID_ESS_HUMIDITY,
                    UUID_ESS_PRESSURE,
                    UUID_HEART_RATE
                )
                synchronized(charQueue) {
                    charQueue.clear()
                    val svcNames = mutableListOf<String>()
                    for (svc in services) {
                        svcNames.add(svc.uuid.toString().substring(4, 8).uppercase())
                        for (ch in svc.characteristics) {
                            if (ch.uuid in readableTargets &&
                                (ch.properties and BluetoothGattCharacteristic.PROPERTY_READ) != 0
                            ) {
                                charQueue.addLast(ch)
                            }
                        }
                    }
                    _reading.update {
                        it.copy(
                            serviceSummary = svcNames.distinct().take(8).joinToString(", "),
                            statusNote = "CONNECTED (${services.size} SVC)"
                        )
                    }
                }
                try {
                    gatt.readRemoteRssi()
                } catch (_: Exception) {}
                readNextCharacteristic(gatt)
            }

            override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
                if (currentSessionId == sessionId && status == BluetoothGatt.GATT_SUCCESS) {
                    _reading.update { it.copy(liveRssiDbm = rssi) }
                }
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (currentSessionId != sessionId) return
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    @Suppress("DEPRECATION")
                    decodeCharacteristic(characteristic.uuid, characteristic.value ?: byteArrayOf())
                }
                readNextCharacteristic(gatt)
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (currentSessionId != sessionId) return
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    decodeCharacteristic(characteristic.uuid, value)
                }
                readNextCharacteristic(gatt)
            }
        }

        activeGatt = try {
            device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: Exception) {
            connectTimeoutJob?.cancel()
            _reading.update {
                it.copy(
                    isConnecting = false,
                    isConnected = false,
                    statusNote = "CONNECT_EX_${e.javaClass.simpleName}"
                )
            }
            null
        }
    }

    /**
     * Initiates real OS Bluetooth pairing (createBond) & SDP service UUID inspection for any Classic or BLE peripheral.
     */
    @SuppressLint("MissingPermission")
    fun pairAndInspectDevice(address: String, name: String) {
        if (!hasConnectPermission() || bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            _reading.value = GattProbeReading(
                targetAddress = address,
                targetName = name,
                statusNote = if (!hasConnectPermission()) "NEED_BT_CONNECT_PERM" else "BT_RADIO_OFF"
            )
            return
        }
        registerBondReceiver()
        try {
            if (bluetoothAdapter.isDiscovering) bluetoothAdapter.cancelDiscovery()
        } catch (_: Exception) {}

        val device = try {
            bluetoothAdapter.getRemoteDevice(address)
        } catch (_: Exception) {
            _reading.value = GattProbeReading(targetAddress = address, targetName = name, statusNote = "INVALID_MAC")
            return
        }

        val currentBond = device.bondState
        val sdpUuids = try {
            device.uuids?.map { it.uuid.toString().substring(4, 8).uppercase() }?.distinct()?.joinToString(", ").orEmpty()
        } catch (_: Exception) { "" }

        if (currentBond == BluetoothDevice.BOND_BONDED) {
            try {
                device.fetchUuidsWithSdp()
            } catch (_: Exception) {}
            _reading.value = GattProbeReading(
                isConnected = true,
                targetAddress = address,
                targetName = name,
                bondStateLabel = "PAIRED",
                serviceSummary = sdpUuids.ifBlank { "Fetching SDP UUIDs..." },
                statusNote = "ALREADY_PAIRED"
            )
            return
        }

        val started = try {
            device.createBond()
        } catch (_: Exception) {
            false
        }
        _reading.value = GattProbeReading(
            isConnecting = started,
            targetAddress = address,
            targetName = name,
            bondStateLabel = if (started) "PAIRING..." else bondLabel(currentBond),
            serviceSummary = sdpUuids,
            statusNote = if (started) "BOND_REQUEST_SENT" else "BOND_REJECTED"
        )
    }

    private fun registerBondReceiver() {
        if (bondReceiver != null) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_UUID)
        }
        val recv = object : BroadcastReceiver() {
            @SuppressLint("MissingPermission")
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                val dev: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                if (dev == null || dev.address != _reading.value.targetAddress) return

                if (action == BluetoothDevice.ACTION_BOND_STATE_CHANGED) {
                    val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                    when (state) {
                        BluetoothDevice.BOND_BONDING -> _reading.update {
                            it.copy(isConnecting = true, bondStateLabel = "PAIRING...", statusNote = "PAIRING_IN_PROGRESS")
                        }
                        BluetoothDevice.BOND_BONDED -> {
                            try { if (hasConnectPermission()) dev.fetchUuidsWithSdp() } catch (_: Exception) {}
                            _reading.update {
                                it.copy(isConnecting = false, isConnected = true, bondStateLabel = "PAIRED", statusNote = "BONDED_OK")
                            }
                        }
                        BluetoothDevice.BOND_NONE -> _reading.update {
                            it.copy(isConnecting = false, isConnected = false, bondStateLabel = "UNPAIRED", statusNote = "PAIRING_CANCELLED")
                        }
                    }
                } else if (action == BluetoothDevice.ACTION_UUID) {
                    val parcels: Array<Parcelable>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID, Parcelable::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID)
                    }
                    val uuidStr = parcels
                        ?.mapNotNull { it.toString().takeIf { s -> s.length >= 8 }?.substring(4, 8)?.uppercase() }
                        ?.distinct()
                        ?.take(8)
                        ?.joinToString(", ")
                    if (!uuidStr.isNullOrBlank()) {
                        _reading.update { it.copy(serviceSummary = uuidStr) }
                    }
                }
            }
        }
        bondReceiver = recv
        try {
            ContextCompat.registerReceiver(context, recv, filter, ContextCompat.RECEIVER_EXPORTED)
        } catch (_: Exception) {}
    }

    @SuppressLint("MissingPermission")
    private fun readNextCharacteristic(gatt: BluetoothGatt) {
        while (true) {
            val next = synchronized(charQueue) { charQueue.removeFirstOrNull() } ?: return
            val started = try {
                gatt.readCharacteristic(next)
            } catch (_: Exception) {
                false
            }
            if (started) return
        }
    }

    private fun decodeCharacteristic(uuid: UUID, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        when (uuid) {
            UUID_DEVICE_NAME -> {
                val gapName = bytes.toString(Charsets.UTF_8).trim()
                if (gapName.isNotBlank()) _reading.update { it.copy(deviceGapName = gapName) }
            }
            UUID_BATTERY_LEVEL -> {
                val pct = (bytes[0].toInt() and 0xFF).coerceIn(0, 100)
                _reading.update { it.copy(batteryPercent = pct) }
            }
            UUID_ESS_TEMP -> if (bytes.size >= 2) {
                val raw = ((bytes[1].toInt() shl 8) or (bytes[0].toInt() and 0xFF)).toShort().toInt()
                _reading.update { it.copy(temperatureC = raw / 100f) }
            }
            UUID_ESS_HUMIDITY -> if (bytes.size >= 2) {
                val raw = ((bytes[1].toInt() and 0xFF) shl 8) or (bytes[0].toInt() and 0xFF)
                _reading.update { it.copy(humidityPercent = raw / 100f) }
            }
            UUID_ESS_PRESSURE -> if (bytes.size >= 4) {
                val raw = ((bytes[3].toLong() and 0xFF) shl 24) or
                    ((bytes[2].toLong() and 0xFF) shl 16) or
                    ((bytes[1].toLong() and 0xFF) shl 8) or
                    (bytes[0].toLong() and 0xFF)
                _reading.update { it.copy(pressureHpa = raw / 1000f) }
            }
            UUID_HEART_RATE -> if (bytes.size >= 2) {
                val flags = bytes[0].toInt() and 0xFF
                val bpm = if ((flags and 0x01) != 0 && bytes.size >= 3) {
                    ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)
                } else {
                    bytes[1].toInt() and 0xFF
                }
                _reading.update { it.copy(heartRateBpm = bpm) }
            }
            UUID_MANUFACTURER -> {
                val mfg = bytes.toString(Charsets.UTF_8).trim()
                if (mfg.isNotBlank()) {
                    _reading.update { it.copy(manufacturerName = mfg) }
                }
            }
            UUID_MODEL_NUMBER -> {
                val model = bytes.toString(Charsets.UTF_8).trim()
                if (model.isNotBlank()) {
                    _reading.update { it.copy(modelNumber = model) }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeActiveGattOnly() {
        synchronized(charQueue) { charQueue.clear() }
        val gatt = activeGatt
        activeGatt = null
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: Exception) {}
    }

    fun disconnect() {
        currentSessionId = 0L
        connectTimeoutJob?.cancel()
        retryJob?.cancel()
        closeActiveGattOnly()
        try {
            bondReceiver?.let { context.unregisterReceiver(it) }
        } catch (_: Exception) {}
        bondReceiver = null
        _reading.value = GattProbeReading()
    }
}
