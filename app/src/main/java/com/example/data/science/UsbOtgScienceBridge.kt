package com.example.data.science

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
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

data class UsbScientificDevice(
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val productLabel: String,
    val scientificRoleEn: String,
    val scientificRoleBn: String,
    val interfaceCount: Int,
    val endpointSummary: String,
    val hasPermission: Boolean
)

data class UsbOtgBridgeState(
    val isUsbHostSupported: Boolean = true,
    val attachedDevices: List<UsbScientificDevice> = emptyList(),
    val activeStreamDeviceName: String = "",
    val isReadingStream: Boolean = false,
    val totalBytesRead: Long = 0L,
    val lastHexPreview: String = "",
    val lastAsciiPreview: String = "",
    val statusNote: String = ""
)

/**
 * Real Android UsbManager Scientific Hardware Bridge:
 * Enumerates attached USB-OTG instruments (RTL-SDR, HackRF, Arduino/ESP32 UART, LoRa/Geiger Serial),
 * handles OS USB permission prompts safely across API 24-36, and reads raw bulk/CDC packets.
 */
class UsbOtgScienceBridge(private val context: Context) {

    private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val _state = MutableStateFlow(UsbOtgBridgeState(isUsbHostSupported = usbManager != null))
    val state: StateFlow<UsbOtgBridgeState> = _state.asStateFlow()

    private var readJob: Job? = null
    private var receiverRegistered = false

    private val actionUsbPermission = "${context.packageName}.USB_PERMISSION"

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent == null) return
            when (intent.action) {
                actionUsbPermission,
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED -> refreshDevices()
            }
        }
    }

    fun startMonitoring() {
        if (!receiverRegistered && usbManager != null) {
            val filter = IntentFilter().apply {
                addAction(actionUsbPermission)
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            }
            ContextCompat.registerReceiver(context, usbReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
        refreshDevices()
    }

    fun stop() {
        readJob?.cancel()
        readJob = null
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(usbReceiver)
            } catch (_: Exception) {}
            receiverRegistered = false
        }
    }

    fun refreshDevices() {
        val manager = usbManager ?: run {
            _state.value = UsbOtgBridgeState(isUsbHostSupported = false)
            return
        }
        val list = try {
            manager.deviceList.values.map { dev -> mapDevice(manager, dev) }
        } catch (_: Exception) {
            emptyList()
        }
        _state.value = _state.value.copy(
            isUsbHostSupported = true,
            attachedDevices = list
        )
    }

    fun requestPermission(deviceName: String) {
        val manager = usbManager ?: return
        val dev = manager.deviceList.values.firstOrNull { it.deviceName == deviceName } ?: return
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val permIntent = Intent(actionUsbPermission).apply {
            setPackage(context.packageName)
        }
        val pi = PendingIntent.getBroadcast(context, 0, permIntent, flags)
        manager.requestPermission(dev, pi)
    }

    fun startBulkOrSerialRead(scope: CoroutineScope, deviceName: String) {
        val manager = usbManager ?: return
        val dev = manager.deviceList.values.firstOrNull { it.deviceName == deviceName } ?: return
        if (!manager.hasPermission(dev)) {
            requestPermission(deviceName)
            return
        }

        readJob?.cancel()
        readJob = scope.launch(Dispatchers.IO) {
            var connection: android.hardware.usb.UsbDeviceConnection? = null
            try {
                connection = manager.openDevice(dev)
                if (connection == null) {
                    _state.value = _state.value.copy(isReadingStream = false, statusNote = "Failed to open USB handle")
                    return@launch
                }
                var targetIface: android.hardware.usb.UsbInterface? = null
                var inEndpoint: android.hardware.usb.UsbEndpoint? = null
                for (i in 0 until dev.interfaceCount) {
                    val iface = dev.getInterface(i)
                    for (e in 0 until iface.endpointCount) {
                        val ep = iface.getEndpoint(e)
                        if (ep.direction == UsbConstants.USB_DIR_IN &&
                            (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK || ep.type == UsbConstants.USB_ENDPOINT_XFER_INT)
                        ) {
                            targetIface = iface
                            inEndpoint = ep
                            break
                        }
                    }
                    if (inEndpoint != null) break
                }

                if (targetIface == null || inEndpoint == null) {
                    _state.value = _state.value.copy(isReadingStream = false, statusNote = "No Bulk/INT IN endpoint found")
                    return@launch
                }

                connection.claimInterface(targetIface, true)
                val buf = ByteArray(inEndpoint.maxPacketSize.coerceIn(64, 4096))
                var totalBytes = 0L
                _state.value = _state.value.copy(
                    activeStreamDeviceName = dev.deviceName,
                    isReadingStream = true,
                    totalBytesRead = 0L,
                    statusNote = "Streaming endpoint 0x${inEndpoint.address.toString(16)}"
                )

                while (isActive) {
                    val n = connection.bulkTransfer(inEndpoint, buf, buf.size, 300)
                    if (n > 0) {
                        totalBytes += n
                        val hex = buf.take(minOf(n, 24)).joinToString(" ") { String.format(Locale.US, "%02X", it) }
                        val ascii = buf.take(minOf(n, 48)).map { b ->
                            val c = b.toInt() and 0xFF
                            if (c in 32..126) c.toChar() else '.'
                        }.joinToString("")
                        _state.value = _state.value.copy(
                            totalBytesRead = totalBytes,
                            lastHexPreview = hex,
                            lastAsciiPreview = ascii
                        )
                    } else {
                        delay(50)
                    }
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isReadingStream = false,
                    statusNote = e.message ?: "USB stream closed"
                )
            } finally {
                try {
                    connection?.close()
                } catch (_: Exception) {}
                _state.value = _state.value.copy(isReadingStream = false)
            }
        }
    }

    fun stopStream() {
        readJob?.cancel()
        readJob = null
        _state.value = _state.value.copy(isReadingStream = false)
    }

    private fun mapDevice(manager: UsbManager, dev: UsbDevice): UsbScientificDevice {
        val (roleEn, roleBn) = identifyScientificRole(dev.vendorId, dev.productId, dev.deviceClass)
        val eps = buildString {
            var epCount = 0
            for (i in 0 until dev.interfaceCount) {
                epCount += dev.getInterface(i).endpointCount
            }
            append("${dev.interfaceCount} IF / $epCount EP")
        }
        val prodName = dev.productName ?: dev.manufacturerName ?: String.format(Locale.US, "USB %04X:%04X", dev.vendorId, dev.productId)
        return UsbScientificDevice(
            deviceName = dev.deviceName,
            vendorId = dev.vendorId,
            productId = dev.productId,
            productLabel = prodName,
            scientificRoleEn = roleEn,
            scientificRoleBn = roleBn,
            interfaceCount = dev.interfaceCount,
            endpointSummary = eps,
            hasPermission = manager.hasPermission(dev)
        )
    }

    companion object {
        fun identifyScientificRole(vid: Int, pid: Int, devClass: Int): Pair<String, String> {
            return when {
                vid == 0x0BDA && (pid == 0x2838 || pid == 0x2832) ->
                    "RTL-SDR Wideband RF Receiver (24–1766 MHz)" to "RTL-SDR ওয়াইডব্যান্ড রেডিও রিসিভার"
                vid == 0x1D50 && pid == 0x6089 ->
                    "HackRF One Wideband Transceiver (1 MHz–6 GHz)" to "হ্যাকআরএফ ওয়ান (১ MHz–৬ GHz)"
                vid == 0x1D50 && pid == 0x6002 ->
                    "Ubertooth One 2.4 GHz Protocol Analyzer" to "উবারটুথ ২.৪ GHz প্রোটোকল বিশ্লেষক"
                vid == 0x1A86 && (pid == 0x7523 || pid == 0x55D4) ->
                    "CH340/CH9102 Serial Bridge (Arduino/LoRa/Geiger)" to "CH340 সিরিয়াল ব্রিজ (Arduino/LoRa)"
                vid == 0x10C4 && pid == 0xEA60 ->
                    "CP210x UART Bridge (ESP32/Meshtastic LoRa)" to "CP210x সিরিয়াল (ESP32/Meshtastic)"
                vid == 0x0403 ->
                    "FTDI Precision Serial Lab Instrument" to "FTDI ল্যাব সিরিয়াল ইনস্ট্রুমেন্ট"
                vid == 0x2341 || vid == 0x239A ->
                    "Arduino / Adafruit USB CDC Microcontroller" to "আরডুইনো / মাইক্রোকন্ট্রোলার সেন্সর"
                devClass == UsbConstants.USB_CLASS_COMM ->
                    "USB CDC-ACM Telemetry Port" to "USB CDC সিরিয়াল পোর্ট"
                else ->
                    "Generic USB OTG Peripheral (Class $devClass)" to "জেনেরিক USB-OTG ডিভাইস"
            }
        }
    }
}
