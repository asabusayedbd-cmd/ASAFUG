package com.example.data.spectrum

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.aware.AttachCallback
import android.net.wifi.aware.DiscoverySessionCallback
import android.net.wifi.aware.PeerHandle
import android.net.wifi.aware.PublishConfig
import android.net.wifi.aware.PublishDiscoverySession
import android.net.wifi.aware.SubscribeConfig
import android.net.wifi.aware.SubscribeDiscoverySession
import android.net.wifi.aware.WifiAwareManager
import android.net.wifi.aware.WifiAwareSession
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import android.os.Handler
import android.os.Looper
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
import java.util.concurrent.ConcurrentHashMap

data class MeshPeerNode(
    val peerId: Int,
    val deviceLabel: String,
    val headingDeg: Float,
    val speedKmh: Float,
    val pressureHpa: Float,
    val rttDistanceMeters: Float?,
    val lastSeenMs: Long
)

data class WifiAwareMeshState(
    val isSupported: Boolean = false,
    val isEnabled: Boolean = false,
    val isAttached: Boolean = false,
    val statusText: String = "IDLE",
    val peers: List<MeshPeerNode> = emptyList()
)

/**
 * Real Peer-to-Peer Wi-Fi Aware (NAN) Spatial Mesh Hub.
 * Discovers nearby OmniSense phones directly without internet/cloud, exchanges physical heading/speed/pressure
 * telemetry packets, and measures peer RTT distance on supported Wi-Fi Aware + RTT devices.
 */
class WifiAwareMeshHub(private val context: Context) {

    private val serviceName = "omnisense_mesh_v1"
    private val wifiAwareManager: WifiAwareManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)
        ) {
            context.getSystemService(Context.WIFI_AWARE_SERVICE) as? WifiAwareManager
        } else null

    private val wifiRttManager: WifiRttManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)
        ) {
            context.getSystemService(Context.WIFI_RTT_RANGING_SERVICE) as? WifiRttManager
        } else null

    private val _state = MutableStateFlow(
        WifiAwareMeshState(
            isSupported = wifiAwareManager != null,
            isEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && wifiAwareManager?.isAvailable == true,
            statusText = if (wifiAwareManager == null) "HARDWARE_UNSUPPORTED" else "READY"
        )
    )
    val state: StateFlow<WifiAwareMeshState> = _state.asStateFlow()

    private var session: WifiAwareSession? = null
    private var publishSession: PublishDiscoverySession? = null
    private var subscribeSession: SubscribeDiscoverySession? = null
    private val peerHandles = ConcurrentHashMap<Int, PeerHandle>()
    private val peerNodes = ConcurrentHashMap<Int, MeshPeerNode>()
    private var heartbeatJob: Job? = null

    @Volatile private var localHeadingDeg = 0f
    @Volatile private var localSpeedKmh = 0f
    @Volatile private var localPressureHpa = 0f

    fun updateLocalTelemetry(headingDeg: Float, speedKmh: Float, pressureHpa: Float) {
        localHeadingDeg = headingDeg
        localSpeedKmh = speedKmh
        localPressureHpa = pressureHpa
    }

    private fun hasMeshPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun start(scope: CoroutineScope) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || wifiAwareManager == null) {
            _state.value = WifiAwareMeshState(
                isSupported = false,
                isEnabled = false,
                statusText = "HARDWARE_UNSUPPORTED"
            )
            return
        }
        if (!hasMeshPermission()) {
            _state.value = _state.value.copy(
                isSupported = true,
                isEnabled = wifiAwareManager.isAvailable,
                statusText = "PERMISSION_REQUIRED"
            )
            return
        }
        if (!wifiAwareManager.isAvailable) {
            _state.value = _state.value.copy(
                isSupported = true,
                isEnabled = false,
                statusText = "WIFI_DISABLED"
            )
            return
        }
        if (session != null) return

        try {
            wifiAwareManager.attach(
                object : AttachCallback() {
                    override fun onAttached(awareSession: WifiAwareSession) {
                        session = awareSession
                        _state.value = _state.value.copy(
                            isSupported = true,
                            isEnabled = true,
                            isAttached = true,
                            statusText = "MESH_ACTIVE"
                        )
                        startPublishAndSubscribe(awareSession)
                    }

                    override fun onAttachFailed() {
                        _state.value = _state.value.copy(
                            isAttached = false,
                            statusText = "ATTACH_FAILED"
                        )
                    }
                },
                Handler(Looper.getMainLooper())
            )
        } catch (_: Exception) {
            _state.value = _state.value.copy(statusText = "ATTACH_ERROR")
        }

        heartbeatJob?.cancel()
        heartbeatJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(3000)
                broadcastTelemetryToPeers()
                pruneAndEmit()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startPublishAndSubscribe(awareSession: WifiAwareSession) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val pubConfig = PublishConfig.Builder().setServiceName(serviceName).build()
            awareSession.publish(
                pubConfig,
                object : DiscoverySessionCallback() {
                    override fun onPublishStarted(session: PublishDiscoverySession) {
                        publishSession = session
                    }

                    override fun onMessageReceived(peerHandle: PeerHandle, message: ByteArray) {
                        handlePeerMessage(peerHandle, message)
                    }
                },
                Handler(Looper.getMainLooper())
            )

            val subConfig = SubscribeConfig.Builder().setServiceName(serviceName).build()
            awareSession.subscribe(
                subConfig,
                object : DiscoverySessionCallback() {
                    override fun onSubscribeStarted(session: SubscribeDiscoverySession) {
                        subscribeSession = session
                    }

                    override fun onServiceDiscovered(
                        peerHandle: PeerHandle,
                        serviceSpecificInfo: ByteArray?,
                        matchFilter: MutableList<ByteArray>?
                    ) {
                        val id = peerHandle.hashCode()
                        peerHandles[id] = peerHandle
                        if (!peerNodes.containsKey(id)) {
                            peerNodes[id] = MeshPeerNode(
                                peerId = id,
                                deviceLabel = "Node-${id.toString(16).takeLast(4).uppercase()}",
                                headingDeg = 0f,
                                speedKmh = 0f,
                                pressureHpa = 0f,
                                rttDistanceMeters = null,
                                lastSeenMs = System.currentTimeMillis()
                            )
                        }
                        sendPacket(peerHandle)
                        measurePeerRtt(peerHandle)
                        pruneAndEmit()
                    }

                    override fun onMessageReceived(peerHandle: PeerHandle, message: ByteArray) {
                        handlePeerMessage(peerHandle, message)
                    }
                },
                Handler(Looper.getMainLooper())
            )
        } catch (_: Exception) {}
    }

    private fun handlePeerMessage(peerHandle: PeerHandle, message: ByteArray) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val id = peerHandle.hashCode()
        peerHandles[id] = peerHandle
        val text = message.toString(Charsets.UTF_8)
        val parts = text.split("|")
        if (parts.size >= 4 && parts[0] == "OMNI1") {
            val h = parts[1].toFloatOrNull() ?: 0f
            val s = parts[2].toFloatOrNull() ?: 0f
            val p = parts[3].toFloatOrNull() ?: 0f
            val prev = peerNodes[id]
            peerNodes[id] = MeshPeerNode(
                peerId = id,
                deviceLabel = "Node-${id.toString(16).takeLast(4).uppercase()}",
                headingDeg = h,
                speedKmh = s,
                pressureHpa = p,
                rttDistanceMeters = prev?.rttDistanceMeters,
                lastSeenMs = System.currentTimeMillis()
            )
            pruneAndEmit()
        }
    }

    private fun sendPacket(peerHandle: PeerHandle) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val payload = String.format(
            Locale.US,
            "OMNI1|%.1f|%.1f|%.2f",
            localHeadingDeg,
            localSpeedKmh,
            localPressureHpa
        ).toByteArray(Charsets.UTF_8)
        try {
            subscribeSession?.sendMessage(peerHandle, 1, payload)
                ?: publishSession?.sendMessage(peerHandle, 1, payload)
        } catch (_: Exception) {}
    }

    private fun broadcastTelemetryToPeers() {
        for (handle in peerHandles.values) {
            sendPacket(handle)
            measurePeerRtt(handle)
        }
    }

    @SuppressLint("MissingPermission")
    private fun measurePeerRtt(peerHandle: PeerHandle) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || wifiRttManager == null || !wifiRttManager.isAvailable) {
            return
        }
        try {
            val req = RangingRequest.Builder().addWifiAwarePeer(peerHandle).build()
            wifiRttManager.startRanging(
                req,
                context.mainExecutor,
                object : RangingResultCallback() {
                    override fun onRangingFailure(code: Int) {}
                    override fun onRangingResults(results: MutableList<RangingResult>) {
                        val res = results.firstOrNull() ?: return
                        if (res.status == RangingResult.STATUS_SUCCESS) {
                            val distM = (res.distanceMm / 1000f).coerceAtLeast(0.05f)
                            val id = peerHandle.hashCode()
                            val existing = peerNodes[id] ?: return
                            peerNodes[id] = existing.copy(
                                rttDistanceMeters = distM,
                                lastSeenMs = System.currentTimeMillis()
                            )
                            pruneAndEmit()
                        }
                    }
                }
            )
        } catch (_: Exception) {}
    }

    private fun pruneAndEmit() {
        val now = System.currentTimeMillis()
        val active = peerNodes.values.filter { (now - it.lastSeenMs) < 30_000L }
        _state.value = _state.value.copy(peers = active)
    }

    fun stop() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try { publishSession?.close() } catch (_: Exception) {}
            try { subscribeSession?.close() } catch (_: Exception) {}
            try { session?.close() } catch (_: Exception) {}
        }
        publishSession = null
        subscribeSession = null
        session = null
        peerHandles.clear()
        peerNodes.clear()
        _state.value = _state.value.copy(isAttached = false, peers = emptyList())
    }
}
