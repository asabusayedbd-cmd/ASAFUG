package com.example.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class GattProbeReading(
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val targetAddress: String = "",
    val targetName: String = "",
    val serviceSummary: String = "",
    val batteryPercent: Int? = null,
    val temperatureC: Float? = null,
    val humidityPercent: Float? = null,
    val pressureHpa: Float? = null,
    val heartRateBpm: Int? = null,
    val statusNote: String = ""
)

/**
 * Real Bluetooth Low Energy GATT External Probe Bridge.
 * Connects to discovered BLE peripherals and reads standardized Bluetooth SIG GATT services:
 * Battery (0x180F), Environmental Sensing (0x181A), Heart Rate (0x180D), and Device Information (0x180A).
 */
class BleGattProbeHub(private val context: Context) {

    private val bluetoothAdapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val _reading = MutableStateFlow(GattProbeReading())
    val reading: StateFlow<GattProbeReading> = _reading.asStateFlow()

    private var activeGatt: BluetoothGatt? = null
    private val charQueue = ArrayDeque<BluetoothGattCharacteristic>()

    companion object {
        private val UUID_BATTERY_LEVEL = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
        private val UUID_ESS_TEMP = UUID.fromString("00002a6e-0000-1000-8000-00805f9b34fb")
        private val UUID_ESS_HUMIDITY = UUID.fromString("00002a6f-0000-1000-8000-00805f9b34fb")
        private val UUID_ESS_PRESSURE = UUID.fromString("00002a6d-0000-1000-8000-00805f9b34fb")
        private val UUID_HEART_RATE = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        private val UUID_MANUFACTURER = UUID.fromString("00002a29-0000-1000-8000-00805f9b34fb")
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    @SuppressLint("MissingPermission")
    fun probeDevice(address: String, name: String) {
        if (!hasConnectPermission() || bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            _reading.value = GattProbeReading(statusNote = "BT_PERMISSION_OR_RADIO_OFF")
            return
        }
        disconnect()

        val device = try {
            bluetoothAdapter.getRemoteDevice(address)
        } catch (_: Exception) {
            _reading.value = GattProbeReading(statusNote = "INVALID_MAC")
            return
        }

        _reading.value = GattProbeReading(
            isConnecting = true,
            targetAddress = address,
            targetName = name,
            statusNote = "CONNECTING"
        )

        activeGatt = device.connectGatt(
            context,
            false,
            object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        _reading.value = _reading.value.copy(
                            isConnecting = false,
                            isConnected = true,
                            statusNote = "DISCOVERING_SERVICES"
                        )
                        gatt.discoverServices()
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        _reading.value = _reading.value.copy(
                            isConnecting = false,
                            isConnected = false,
                            statusNote = "DISCONNECTED"
                        )
                    }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        _reading.value = _reading.value.copy(statusNote = "DISCOVERY_FAILED")
                        return
                    }
                    val services = gatt.services ?: emptyList()
                    val readableTargets = setOf(
                        UUID_BATTERY_LEVEL,
                        UUID_ESS_TEMP,
                        UUID_ESS_HUMIDITY,
                        UUID_ESS_PRESSURE,
                        UUID_HEART_RATE,
                        UUID_MANUFACTURER
                    )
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
                    _reading.value = _reading.value.copy(
                        serviceSummary = svcNames.distinct().take(6).joinToString(", "),
                        statusNote = "SERVICES: ${services.size}"
                    )
                    readNextCharacteristic(gatt)
                }

                @Deprecated("Deprecated in API 33")
                override fun onCharacteristicRead(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    status: Int
                ) {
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
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        decodeCharacteristic(characteristic.uuid, value)
                    }
                    readNextCharacteristic(gatt)
                }
            }
        )
    }

    @SuppressLint("MissingPermission")
    private fun readNextCharacteristic(gatt: BluetoothGatt) {
        val next = charQueue.removeFirstOrNull() ?: return
        try {
            gatt.readCharacteristic(next)
        } catch (_: Exception) {}
    }

    private fun decodeCharacteristic(uuid: UUID, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val cur = _reading.value
        when (uuid) {
            UUID_BATTERY_LEVEL -> {
                val pct = bytes[0].toInt() and 0xFF
                _reading.value = cur.copy(batteryPercent = pct)
            }
            UUID_ESS_TEMP -> if (bytes.size >= 2) {
                val raw = ((bytes[1].toInt() shl 8) or (bytes[0].toInt() and 0xFF)).toShort().toInt()
                _reading.value = cur.copy(temperatureC = raw / 100f)
            }
            UUID_ESS_HUMIDITY -> if (bytes.size >= 2) {
                val raw = ((bytes[1].toInt() and 0xFF) shl 8) or (bytes[0].toInt() and 0xFF)
                _reading.value = cur.copy(humidityPercent = raw / 100f)
            }
            UUID_ESS_PRESSURE -> if (bytes.size >= 4) {
                val raw = ((bytes[3].toLong() and 0xFF) shl 24) or
                    ((bytes[2].toLong() and 0xFF) shl 16) or
                    ((bytes[1].toLong() and 0xFF) shl 8) or
                    (bytes[0].toLong() and 0xFF)
                _reading.value = cur.copy(pressureHpa = raw / 1000f)
            }
            UUID_HEART_RATE -> if (bytes.size >= 2) {
                val flags = bytes[0].toInt() and 0xFF
                val bpm = if ((flags and 0x01) != 0 && bytes.size >= 3) {
                    ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)
                } else {
                    bytes[1].toInt() and 0xFF
                }
                _reading.value = cur.copy(heartRateBpm = bpm)
            }
            UUID_MANUFACTURER -> {
                val mfg = bytes.toString(Charsets.UTF_8).trim()
                if (mfg.isNotBlank()) {
                    _reading.value = cur.copy(statusNote = "GATT: $mfg")
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        charQueue.clear()
        try {
            activeGatt?.disconnect()
            activeGatt?.close()
        } catch (_: Exception) {}
        activeGatt = null
        _reading.value = GattProbeReading()
    }
}
