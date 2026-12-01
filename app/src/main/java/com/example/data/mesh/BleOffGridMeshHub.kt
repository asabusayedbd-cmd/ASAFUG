package com.example.data.mesh

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.AdvertisingSetParameters
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.provider.Settings
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

enum class BleRangeProfile {
    HYBRID_AUTO,      // Alternates Coded PHY Long Range (100-400m) + Legacy Universal
    CODED_LONG_RANGE, // BLE 5.0 LE_CODED 125kbps (100-400m on supported phones)
    LEGACY_UNIVERSAL  // Standard 31B BLE Advertising (all Android phones)
}

data class MeshOpenPeer(
    val nodeId: String,
    val callsign: String,
    val rssiDbm: Int,
    val estimatedDistanceMeters: Float,
    val isAccepterArmed: Boolean,
    val supportsCodedPhy: Boolean,
    val lastSeenMs: Long
)

data class PendingIncomingMeshMessage(
    val msgKey: String,
    val msgId: Int,
    val senderId: String,
    val senderCallsign: String,
    val text: String,
    val isSos: Boolean,
    val isRelayed: Boolean,
    val ttlRemaining: Int,
    val rssiDbm: Int,
    val estimatedDistanceMeters: Float,
    val phyMode: String,
    val peerTabWasOpen: Boolean,
    val receivedAtMs: Long
)

data class BleMeshUiState(
    val localNodeId: String = "NODE",
    val localCallsign: String = "OMNI",
    val isBluetoothEnabled: Boolean = false,
    val hasScanPermission: Boolean = false,
    val hasAdvertisePermission: Boolean = false,
    val isLocationServiceEnabled: Boolean = true,
    val supportsCodedPhy: Boolean = false,
    val supportsExtendedAdv: Boolean = false,
    val selectedProfile: BleRangeProfile = BleRangeProfile.HYBRID_AUTO,
    val isMeshTabOpen: Boolean = false,
    val isReceiverOn: Boolean = true,
    val isAccepterArmed: Boolean = true,
    val autoSaveWhenBothOpen: Boolean = true,
    val requirePeerTabOpenForAutoSave: Boolean = true,
    val meshRelayEnabled: Boolean = true,
    val isScanningAir: Boolean = false,
    val isTransmitting: Boolean = false,
    val isSosBeaconActive: Boolean = false,
    val txStatusLabel: String = "IDLE",
    val txProgressFraction: Float = 0f,
    val nearbyOpenPeers: List<MeshOpenPeer> = emptyList(),
    val pendingMessages: List<PendingIncomingMeshMessage> = emptyList(),
    val packetsRxCount: Int = 0,
    val packetsTxCount: Int = 0,
    val packetsRelayedCount: Int = 0
)

class BleOffGridMeshHub(private val context: Context) {

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val meshServiceUuid = ParcelUuid.fromString(BleMeshPacketCodec.MESH_SERVICE_UUID_STRING)

    private val repository = BleMeshRepository(
        OmniSenseMeshDatabase.getInstance(context).meshMessageDao()
    )

    private val localNodeId: String = deriveHardwareNodeId(context)
    private val reassembler = BleMeshReassembler(localNodeId)
    private val presenceSeq = AtomicInteger(0)

    private val _state = MutableStateFlow(
        BleMeshUiState(
            localNodeId = localNodeId,
            localCallsign = "OM-$localNodeId"
        )
    )
    val state: StateFlow<BleMeshUiState> = _state.asStateFlow()

    lateinit var savedMessages: StateFlow<List<SavedMeshMessageEntity>>
        private set

    private val peerMap = ConcurrentHashMap<String, MeshOpenPeer>()
    private val pendingMap = ConcurrentHashMap<String, PendingIncomingMeshMessage>()

    private var scanner: BluetoothLeScanner? = null
    private var scanCallback: ScanCallback? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var activeLegacyCallback: AdvertiseCallback? = null
    private var activeAdvSetCallback: AdvertisingSetCallback? = null
    private val advMutex = Mutex()

    @Volatile
    private var forceLegacyBleScanOnly: Boolean = false

    private var hubScope: CoroutineScope? = null
    private var loopJob: Job? = null
    private var txJob: Job? = null

    fun ensureSavedMessages(scope: CoroutineScope): StateFlow<List<SavedMeshMessageEntity>> {
        if (!::savedMessages.isInitialized) {
            savedMessages = repository.savedMessages.stateIn(
                scope = scope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )
        }
        return savedMessages
    }

    fun start(scope: CoroutineScope) {
        hubScope = scope
        ensureSavedMessages(scope)
        refreshCapabilitiesAndPermissions()
        syncRadioLifecycle()

        loopJob?.cancel()
        loopJob = scope.launch(Dispatchers.Default) {
            var tick = 0
            while (isActive) {
                refreshCapabilitiesAndPermissions()
                pruneStalePeers()
                syncRadioLifecycle()

                // While this tab is open, emit Presence Heartbeat every ~2.0s unless active message TX owns the slot
                val cur = _state.value
                if (cur.isMeshTabOpen &&
                    cur.isBluetoothEnabled &&
                    cur.hasAdvertisePermission &&
                    !cur.isTransmitting &&
                    !cur.isSosBeaconActive &&
                    (tick % 2 == 0)
                ) {
                    emitSinglePresenceBurst()
                }
                tick++
                delay(1000L)
            }
        }
    }

    fun stop() {
        loopJob?.cancel()
        loopJob = null
        txJob?.cancel()
        txJob = null
        stopAdvertisingInternal()
        stopScanningInternal()
    }

    fun setMeshTabOpen(isOpen: Boolean) {
        if (_state.value.isMeshTabOpen == isOpen) return
        _state.value = _state.value.copy(isMeshTabOpen = isOpen)
        refreshCapabilitiesAndPermissions()
        syncRadioLifecycle()
    }

    fun setCallsign(raw: String) {
        val cleaned = raw.trim().take(12).ifBlank { "OM-$localNodeId" }
        _state.value = _state.value.copy(localCallsign = cleaned)
    }

    fun setRangeProfile(profile: BleRangeProfile) {
        _state.value = _state.value.copy(selectedProfile = profile)
    }

    fun setReceiverEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(isReceiverOn = enabled)
        syncRadioLifecycle()
    }

    fun setAccepterArmed(armed: Boolean) {
        _state.value = _state.value.copy(isAccepterArmed = armed)
    }

    fun setAutoSaveWhenBothOpen(enabled: Boolean) {
        _state.value = _state.value.copy(autoSaveWhenBothOpen = enabled)
    }

    fun setRequirePeerTabOpenForAutoSave(required: Boolean) {
        _state.value = _state.value.copy(requirePeerTabOpenForAutoSave = required)
    }

    fun setMeshRelayEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(meshRelayEnabled = enabled)
    }

    fun refreshCapabilitiesAndPermissions() {
        val btOn = bluetoothAdapter?.isEnabled == true
        val scanPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
        val advPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_ADVERTISE) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val coded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bluetoothAdapter != null) {
            try {
                bluetoothAdapter.isLeCodedPhySupported
            } catch (_: Exception) { false }
        } else false
        val ext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bluetoothAdapter != null) {
            try {
                bluetoothAdapter.isLeExtendedAdvertisingSupported
            } catch (_: Exception) { false }
        } else false

        val locEnabled = try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            if (lm != null) LocationManagerCompat.isLocationEnabled(lm) else true
        } catch (_: Exception) {
            true
        }

        _state.value = _state.value.copy(
            isBluetoothEnabled = btOn,
            hasScanPermission = scanPerm,
            hasAdvertisePermission = advPerm,
            isLocationServiceEnabled = locEnabled,
            supportsCodedPhy = coded,
            supportsExtendedAdv = ext
        )
    }

    private fun syncRadioLifecycle() {
        val cur = _state.value
        val shouldScan = cur.isMeshTabOpen && cur.isReceiverOn && cur.isBluetoothEnabled && cur.hasScanPermission
        if (shouldScan && scanCallback == null) {
            startScanningInternal()
        } else if (!shouldScan && scanCallback != null) {
            stopScanningInternal()
        }
    }

    /**
     * Transmits an off-grid message or continuous SOS beacon over real BLE radio waves
     * and stores our outbound copy in Room DB.
     */
    fun broadcastMessage(text: String, isSos: Boolean, ttl: Int) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val scope = hubScope ?: return

        refreshCapabilitiesAndPermissions()
        val cur = _state.value
        if (!cur.isBluetoothEnabled || !cur.hasAdvertisePermission) {
            _state.value = cur.copy(txStatusLabel = if (!cur.hasAdvertisePermission) "NO_ADVERTISE_PERM" else "BT_OFF")
            return
        }

        val msgId = Random.nextInt(1, 65535)
        val clampedTtl = ttl.coerceIn(1, 5)
        val msgKey = "$localNodeId:$msgId"
        val usePhyLabel = when {
            cur.selectedProfile == BleRangeProfile.CODED_LONG_RANGE && cur.supportsCodedPhy -> "LE_CODED_LR"
            cur.selectedProfile == BleRangeProfile.HYBRID_AUTO && cur.supportsCodedPhy -> "HYBRID_LR"
            else -> "BLE_LEGACY"
        }

        // Persist outgoing message to local Room Vault
        scope.launch(Dispatchers.IO) {
            repository.saveMessage(
                SavedMeshMessageEntity(
                    msgKey = msgKey,
                    senderId = localNodeId,
                    senderCallsign = cur.localCallsign,
                    body = trimmed,
                    isOutgoing = true,
                    isSos = isSos,
                    rssiDbm = 0,
                    distanceMeters = 0f,
                    ttlRemaining = clampedTtl,
                    phyMode = usePhyLabel,
                    savedWhileBothTabOpen = cur.nearbyOpenPeers.isNotEmpty(),
                    timestampMs = System.currentTimeMillis()
                )
            )
        }

        txJob?.cancel()
        txJob = scope.launch(Dispatchers.Default) {
            val legacyChunks = BleMeshPacketCodec.encodeLegacyChunks(
                msgId = msgId,
                senderId = localNodeId,
                text = trimmed,
                isSos = isSos,
                ttl = clampedTtl,
                isRelayed = false
            )
            val extFrame = BleMeshPacketCodec.encodeExtendedSingleFrame(
                msgId = msgId,
                senderId = localNodeId,
                text = trimmed,
                isSos = isSos,
                ttl = clampedTtl,
                isRelayed = false
            )

            val rounds = if (isSos) 120 else 6 // SOS stays active longer (continuous beacon) or until Stop
            _state.value = _state.value.copy(
                isTransmitting = true,
                isSosBeaconActive = isSos,
                txStatusLabel = if (isSos) "TX_SOS_BEACON" else "TX_CHUNKS_${legacyChunks.size}",
                txProgressFraction = 0.05f
            )

            try {
                for (r in 0 until rounds) {
                    if (!isActive || (!_state.value.isTransmitting && !_state.value.isSosBeaconActive)) break

                    // Cycle presence heartbeat so receiver confirms this tab is open at the same time
                    val presence = buildPresenceBytes()
                    transmitSingleSlot(presence, preferCoded = false, holdMs = 160L)

                    val profile = _state.value.selectedProfile
                    val canCoded = _state.value.supportsCodedPhy && _state.value.supportsExtendedAdv

                    if ((profile == BleRangeProfile.CODED_LONG_RANGE || profile == BleRangeProfile.HYBRID_AUTO) && canCoded) {
                        transmitSingleSlot(extFrame, preferCoded = true, holdMs = 260L)
                    }

                    if (profile == BleRangeProfile.LEGACY_UNIVERSAL || profile == BleRangeProfile.HYBRID_AUTO || !canCoded) {
                        for (chunk in legacyChunks) {
                            if (!isActive) break
                            transmitSingleSlot(chunk, preferCoded = false, holdMs = 220L)
                        }
                    }

                    _state.value = _state.value.copy(
                        txProgressFraction = ((r + 1f) / rounds.toFloat()).coerceIn(0f, 1f),
                        packetsTxCount = _state.value.packetsTxCount + 1
                    )
                }
            } finally {
                stopAdvertisingInternal()
                _state.value = _state.value.copy(
                    isTransmitting = false,
                    isSosBeaconActive = false,
                    txStatusLabel = "TX_COMPLETE",
                    txProgressFraction = 0f
                )
            }
        }
    }

    fun stopBroadcast() {
        txJob?.cancel()
        txJob = null
        stopAdvertisingInternal()
        _state.value = _state.value.copy(
            isTransmitting = false,
            isSosBeaconActive = false,
            txStatusLabel = "IDLE",
            txProgressFraction = 0f
        )
    }

    fun acceptPendingMessage(msgKey: String) {
        val pending = pendingMap.remove(msgKey) ?: return
        publishPendingList()
        val scope = hubScope ?: return
        scope.launch(Dispatchers.IO) {
            repository.saveMessage(
                SavedMeshMessageEntity(
                    msgKey = pending.msgKey,
                    senderId = pending.senderId,
                    senderCallsign = pending.senderCallsign,
                    body = pending.text,
                    isOutgoing = false,
                    isSos = pending.isSos,
                    rssiDbm = pending.rssiDbm,
                    distanceMeters = pending.estimatedDistanceMeters,
                    ttlRemaining = pending.ttlRemaining,
                    phyMode = pending.phyMode,
                    savedWhileBothTabOpen = pending.peerTabWasOpen && _state.value.isMeshTabOpen,
                    timestampMs = pending.receivedAtMs
                )
            )
        }
        maybeRelayMessage(pending)
    }

    fun rejectPendingMessage(msgKey: String) {
        pendingMap.remove(msgKey)
        publishPendingList()
    }

    fun deleteSavedMessage(id: Long) {
        hubScope?.launch(Dispatchers.IO) {
            repository.deleteById(id)
        }
    }

    fun clearSavedMessages() {
        hubScope?.launch(Dispatchers.IO) {
            repository.clearAll()
        }
    }

    private fun maybeRelayMessage(item: PendingIncomingMeshMessage) {
        val cur = _state.value
        if (!cur.meshRelayEnabled || item.ttlRemaining <= 1 || cur.isTransmitting) return
        val scope = hubScope ?: return

        val nextTtl = item.ttlRemaining - 1
        scope.launch(Dispatchers.Default) {
            val relayChunks = BleMeshPacketCodec.encodeLegacyChunks(
                msgId = item.msgId,
                senderId = item.senderId,
                text = item.text,
                isSos = item.isSos,
                ttl = nextTtl,
                isRelayed = true
            )
            for (chunk in relayChunks) {
                if (!isActive) break
                transmitSingleSlot(chunk, preferCoded = false, holdMs = 200L)
            }
            stopAdvertisingInternal()
            _state.value = _state.value.copy(
                packetsRelayedCount = _state.value.packetsRelayedCount + 1
            )
        }
    }

    private fun emitSinglePresenceBurst() {
        hubScope?.launch(Dispatchers.Default) {
            if (_state.value.isTransmitting || advMutex.isLocked) return@launch
            val bytes = buildPresenceBytes()
            transmitSingleSlot(bytes, preferCoded = false, holdMs = 200L)
            stopAdvertisingWithLock()
        }
    }

    private fun buildPresenceBytes(): ByteArray {
        val cur = _state.value
        return BleMeshPacketCodec.encodePresenceHeartbeat(
            senderId = localNodeId,
            isTabOpen = cur.isMeshTabOpen,
            isAccepterArmed = cur.isAccepterArmed,
            supportsCodedPhy = cur.supportsCodedPhy,
            seq = presenceSeq.incrementAndGet() and 0xFF,
            callsign = cur.localCallsign
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun transmitSingleSlot(payload: ByteArray, preferCoded: Boolean, holdMs: Long) {
        advMutex.withLock {
            val adapter = bluetoothAdapter ?: return
            if (!adapter.isEnabled || !_state.value.hasAdvertisePermission) return
            advertiser = adapter.bluetoothLeAdvertiser ?: run {
                _state.value = _state.value.copy(txStatusLabel = "NO_BLE_ADVERTISER_HW")
                return
            }
            stopAdvertisingInternal()
            delay(25L) // Let Android Bluetooth HAL release previous advertiser handle cleanly

            val advData = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .setIncludeTxPowerLevel(false)
                .addServiceData(meshServiceUuid, payload)
                .build()

            var startedExtended = false
            if (preferCoded && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                adapter.isLeCodedPhySupported && adapter.isLeExtendedAdvertisingSupported
            ) {
                try {
                    val params = AdvertisingSetParameters.Builder()
                        .setLegacyMode(false)
                        .setConnectable(false)
                        .setInterval(AdvertisingSetParameters.INTERVAL_LOW)
                        .setTxPowerLevel(AdvertisingSetParameters.TX_POWER_HIGH)
                        .setPrimaryPhy(BluetoothDevice.PHY_LE_CODED)
                        .setSecondaryPhy(BluetoothDevice.PHY_LE_CODED)
                        .build()
                    val cb = object : AdvertisingSetCallback() {
                        override fun onAdvertisingSetStarted(set: AdvertisingSet?, txPower: Int, status: Int) {
                            if (status != AdvertisingSetCallback.ADVERTISE_SUCCESS) {
                                _state.value = _state.value.copy(txStatusLabel = "CODED_TX_ERR_$status")
                            }
                        }
                    }
                    activeAdvSetCallback = cb
                    advertiser?.startAdvertisingSet(params, advData, null, null, null, cb)
                    startedExtended = true
                } catch (_: Exception) {
                    activeAdvSetCallback = null
                }
            }

            if (!startedExtended) {
                try {
                    val settings = AdvertiseSettings.Builder()
                        .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                        .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                        .setConnectable(false)
                        .setTimeout(0)
                        .build()
                    val cb = object : AdvertiseCallback() {
                        override fun onStartFailure(errorCode: Int) {
                            _state.value = _state.value.copy(txStatusLabel = "ADV_ERR_$errorCode")
                        }
                    }
                    activeLegacyCallback = cb
                    advertiser?.startAdvertising(settings, advData, cb)
                } catch (e: Exception) {
                    activeLegacyCallback = null
                    _state.value = _state.value.copy(txStatusLabel = "ADV_EX_${e.javaClass.simpleName}")
                }
            }

            delay(holdMs)
        }
    }

    private suspend fun stopAdvertisingWithLock() {
        advMutex.withLock {
            stopAdvertisingInternal()
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopAdvertisingInternal() {
        try {
            activeLegacyCallback?.let { advertiser?.stopAdvertising(it) }
        } catch (_: Exception) {}
        activeLegacyCallback = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                activeAdvSetCallback?.let { advertiser?.stopAdvertisingSet(it) }
            } catch (_: Exception) {}
        }
        activeAdvSetCallback = null
    }

    @SuppressLint("MissingPermission")
    private fun startScanningInternal() {
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled || !_state.value.hasScanPermission || scanCallback != null) return
        try {
            scanner = adapter.bluetoothLeScanner
            if (scanner == null) {
                _state.value = _state.value.copy(isScanningAir = false, txStatusLabel = "NO_BLE_SCANNER")
                return
            }
            val settingsBuilder = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            if (!forceLegacyBleScanOnly &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                adapter.isLeExtendedAdvertisingSupported
            ) {
                settingsBuilder.setLegacy(false)
                settingsBuilder.setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
            }

            val cb = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult?) {
                    result?.let { handleScanResult(it) }
                }

                override fun onBatchScanResults(results: MutableList<ScanResult>?) {
                    results?.forEach { handleScanResult(it) }
                }

                override fun onScanFailed(errorCode: Int) {
                    if (errorCode != SCAN_FAILED_ALREADY_STARTED) {
                        scanCallback = null
                        _state.value = _state.value.copy(isScanningAir = false)
                        if (!forceLegacyBleScanOnly) {
                            forceLegacyBleScanOnly = true
                            startScanningInternal()
                        } else {
                            _state.value = _state.value.copy(txStatusLabel = "MESH_SCAN_ERR_$errorCode")
                        }
                    }
                }
            }
            scanCallback = cb
            scanner?.startScan(null, settingsBuilder.build(), cb)
            _state.value = _state.value.copy(isScanningAir = true)
        } catch (_: Exception) {
            scanCallback = null
            _state.value = _state.value.copy(isScanningAir = false)
            if (!forceLegacyBleScanOnly) {
                forceLegacyBleScanOnly = true
                startScanningInternal()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScanningInternal() {
        try {
            scanCallback?.let { scanner?.stopScan(it) }
        } catch (_: Exception) {}
        scanCallback = null
        _state.value = _state.value.copy(isScanningAir = false)
    }

    private fun handleScanResult(result: ScanResult) {
        val serviceData = result.scanRecord?.getServiceData(meshServiceUuid) ?: return
        val decoded = BleMeshPacketCodec.decodePacket(serviceData) ?: return
        val rssi = result.rssi
        val isCoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            result.primaryPhy == BluetoothDevice.PHY_LE_CODED || result.secondaryPhy == BluetoothDevice.PHY_LE_CODED
        } else false
        val distMeters = BleMeshPacketCodec.estimateHopDistanceMeters(rssi, isCoded)

        when (decoded) {
            is BleMeshPacketCodec.DecodedPresence -> {
                if (decoded.senderId.equals(localNodeId, ignoreCase = true)) return
                peerMap[decoded.senderId] = MeshOpenPeer(
                    nodeId = decoded.senderId,
                    callsign = decoded.callsign,
                    rssiDbm = rssi,
                    estimatedDistanceMeters = distMeters,
                    isAccepterArmed = decoded.isAccepterArmed,
                    supportsCodedPhy = decoded.supportsCodedPhy,
                    lastSeenMs = System.currentTimeMillis()
                )
                publishPeersList()
            }

            is BleMeshPacketCodec.DecodedChunk -> {
                _state.value = _state.value.copy(packetsRxCount = _state.value.packetsRxCount + 1)
                val reassembled = reassembler.ingest(decoded) ?: return
                val now = System.currentTimeMillis()
                val peerInfo = peerMap[reassembled.senderId]
                val peerOpenRecently = peerInfo != null && (now - peerInfo.lastSeenMs) < 35_000L
                val phyLabel = if (isCoded) "LE_CODED_LR" else "BLE_LEGACY"

                val item = PendingIncomingMeshMessage(
                    msgKey = reassembled.msgKey,
                    msgId = reassembled.msgId,
                    senderId = reassembled.senderId,
                    senderCallsign = peerInfo?.callsign ?: "Node-${reassembled.senderId}",
                    text = reassembled.text,
                    isSos = reassembled.isSos,
                    isRelayed = reassembled.isRelayed,
                    ttlRemaining = reassembled.ttlRemaining,
                    rssiDbm = rssi,
                    estimatedDistanceMeters = distMeters,
                    phyMode = phyLabel,
                    peerTabWasOpen = peerOpenRecently,
                    receivedAtMs = now
                )

                val cur = _state.value
                val canAutoSave = cur.isMeshTabOpen &&
                    cur.isAccepterArmed &&
                    cur.autoSaveWhenBothOpen &&
                    (!cur.requirePeerTabOpenForAutoSave || peerOpenRecently)

                if (canAutoSave) {
                    hubScope?.launch(Dispatchers.IO) {
                        repository.saveMessage(
                            SavedMeshMessageEntity(
                                msgKey = item.msgKey,
                                senderId = item.senderId,
                                senderCallsign = item.senderCallsign,
                                body = item.text,
                                isOutgoing = false,
                                isSos = item.isSos,
                                rssiDbm = item.rssiDbm,
                                distanceMeters = item.estimatedDistanceMeters,
                                ttlRemaining = item.ttlRemaining,
                                phyMode = item.phyMode,
                                savedWhileBothTabOpen = peerOpenRecently,
                                timestampMs = item.receivedAtMs
                            )
                        )
                    }
                    maybeRelayMessage(item)
                } else {
                    pendingMap[item.msgKey] = item
                    publishPendingList()
                }
            }
        }
    }

    private fun pruneStalePeers() {
        val now = System.currentTimeMillis()
        val removed = peerMap.entries.removeIf { (now - it.value.lastSeenMs) > 35_000L }
        if (removed || peerMap.isNotEmpty()) {
            publishPeersList()
        }
    }

    private fun publishPeersList() {
        val sorted = peerMap.values.sortedByDescending { it.lastSeenMs }
        _state.value = _state.value.copy(nearbyOpenPeers = sorted)
    }

    private fun publishPendingList() {
        val sorted = pendingMap.values.sortedByDescending { it.receivedAtMs }
        _state.value = _state.value.copy(pendingMessages = sorted)
    }

    companion object {
        @SuppressLint("HardwareIds")
        private fun deriveHardwareNodeId(context: Context): String {
            return try {
                val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
                val clean = (androidId ?: Build.MODEL).uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
                clean.takeLast(4).padStart(4, 'X')
            } catch (_: Exception) {
                "M001"
            }
        }
    }
}
