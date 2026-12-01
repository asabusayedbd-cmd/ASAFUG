package com.example

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import android.net.Uri
import android.widget.Toast
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.bluetooth.BleGattProbeHub
import com.example.data.bluetooth.BleScannerHub
import com.example.data.location.InertialNavSlamEngine
import com.example.data.location.LocationProviderHub
import com.example.data.mesh.BleOffGridMeshHub
import com.example.data.mesh.PhysicalLayerModemEngine
import com.example.data.science.NistSuiteResult
import com.example.data.science.OfflineDiscoveryEngine
import com.example.data.science.QuantumNistSuiteEngine
import com.example.data.science.TelemetryObservation
import com.example.data.science.UsbOtgScienceBridge
import com.example.data.security.CctvLanScanner
import com.example.data.security.CyberPhysicalForensicsEngine
import com.example.data.security.CyberPhysicalForensicsState
import com.example.data.security.StalkerPersistenceTracker
import com.example.data.security.TargetLockHomingEngine
import com.example.data.sensor.AcousticsResearchEngine
import com.example.data.sensor.SeismoGeoPhysicsEngine
import com.example.data.sensor.SeismoHvsrResult
import com.example.data.sensor.SensorManagerHub
import com.example.data.sensor.UltrasonicSonarEngine
import com.example.data.spectrum.NearbySpectrumHub
import com.example.data.spectrum.SpatialHeatmapEngine
import com.example.data.spectrum.TacticalSecurityScanner
import com.example.data.spectrum.WifiAwareMeshHub
import com.example.data.telemetry.BlackBoxRecorder
import com.example.data.universe.SpaceWeatherHub
import com.example.data.universe.UniversePhysicsEngine
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.i18n.UiStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import com.example.ui.screens.BleMeshScreen
import com.example.ui.screens.EnvironmentScreen
import com.example.ui.screens.KinematicsScreen
import com.example.ui.screens.PhysicsLabScreen
import com.example.ui.screens.RadarScreen
import com.example.ui.screens.TelemetryScreen
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VoidBlack
import java.util.Locale

import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private lateinit var sensorHub: SensorManagerHub
    private lateinit var bleHub: BleScannerHub
    private lateinit var spectrumHub: NearbySpectrumHub
    private lateinit var locationHub: LocationProviderHub
    private lateinit var sonarEngine: UltrasonicSonarEngine
    private lateinit var heatmapEngine: SpatialHeatmapEngine
    private lateinit var wifiAwareMeshHub: WifiAwareMeshHub
    private lateinit var bleGattProbeHub: BleGattProbeHub
    private lateinit var blackBoxRecorder: BlackBoxRecorder
    private lateinit var tacticalScanner: TacticalSecurityScanner
    private lateinit var cctvLanScanner: CctvLanScanner
    private lateinit var stalkerTracker: StalkerPersistenceTracker
    private lateinit var targetHomingEngine: TargetLockHomingEngine
    private lateinit var spaceWeatherHub: SpaceWeatherHub
    private lateinit var bleOffGridMeshHub: BleOffGridMeshHub
    private lateinit var offlineDiscoveryEngine: OfflineDiscoveryEngine
    private lateinit var usbOtgBridge: UsbOtgScienceBridge
    private lateinit var physicalLayerModem: PhysicalLayerModemEngine
    private lateinit var acousticsResearchEngine: AcousticsResearchEngine
    private lateinit var inertialSlamEngine: InertialNavSlamEngine
    private lateinit var cyberForensicsEngine: CyberPhysicalForensicsEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        sensorHub = SensorManagerHub(applicationContext)
        bleHub = BleScannerHub(applicationContext)
        spectrumHub = NearbySpectrumHub(applicationContext)
        locationHub = LocationProviderHub(applicationContext, sensorHub)
        sonarEngine = UltrasonicSonarEngine(applicationContext)
        heatmapEngine = SpatialHeatmapEngine()
        wifiAwareMeshHub = WifiAwareMeshHub(applicationContext)
        bleGattProbeHub = BleGattProbeHub(applicationContext)
        blackBoxRecorder = BlackBoxRecorder()
        tacticalScanner = TacticalSecurityScanner(applicationContext)
        cctvLanScanner = CctvLanScanner(applicationContext)
        stalkerTracker = StalkerPersistenceTracker()
        targetHomingEngine = TargetLockHomingEngine(applicationContext)
        spaceWeatherHub = SpaceWeatherHub()
        bleOffGridMeshHub = BleOffGridMeshHub(applicationContext)
        bleHub.shouldSuppressClassicInquiry = {
            bleGattProbeHub.reading.value.isConnecting ||
                bleGattProbeHub.reading.value.isConnected ||
                bleOffGridMeshHub.state.value.isMeshTabOpen
        }
        offlineDiscoveryEngine = OfflineDiscoveryEngine()
        usbOtgBridge = UsbOtgScienceBridge(applicationContext)
        physicalLayerModem = PhysicalLayerModemEngine(applicationContext)
        acousticsResearchEngine = AcousticsResearchEngine(applicationContext)
        inertialSlamEngine = InertialNavSlamEngine()
        cyberForensicsEngine = CyberPhysicalForensicsEngine()

        setContent {
            MyApplicationTheme {
                OmniSenseApp(
                    sensorHub = sensorHub,
                    bleHub = bleHub,
                    spectrumHub = spectrumHub,
                    locationHub = locationHub,
                    sonarEngine = sonarEngine,
                    heatmapEngine = heatmapEngine,
                    wifiAwareMeshHub = wifiAwareMeshHub,
                    bleGattProbeHub = bleGattProbeHub,
                    blackBoxRecorder = blackBoxRecorder,
                    tacticalScanner = tacticalScanner,
                    cctvLanScanner = cctvLanScanner,
                    stalkerTracker = stalkerTracker,
                    targetHomingEngine = targetHomingEngine,
                    spaceWeatherHub = spaceWeatherHub,
                    bleOffGridMeshHub = bleOffGridMeshHub,
                    offlineDiscoveryEngine = offlineDiscoveryEngine,
                    usbOtgBridge = usbOtgBridge,
                    physicalLayerModem = physicalLayerModem,
                    acousticsResearchEngine = acousticsResearchEngine,
                    inertialSlamEngine = inertialSlamEngine,
                    cyberForensicsEngine = cyberForensicsEngine
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        sensorHub.stop()
        bleHub.stop()
        spectrumHub.stop()
        locationHub.stop()
        wifiAwareMeshHub.stop()
        bleGattProbeHub.disconnect()
        cctvLanScanner.stopScan()
        bleOffGridMeshHub.stop()
        usbOtgBridge.stop()
        physicalLayerModem.stopAll()
    }
}

enum class OmniSenseTab(
    val icon: ImageVector,
    val testTag: String
) {
    RADAR(Icons.Default.Radar, "tab_radar"),
    MESH(Icons.Default.Hub, "tab_mesh"),
    ENVIRONMENT(Icons.Default.Sensors, "tab_environment"),
    KINEMATICS(Icons.Default.Speed, "tab_kinematics"),
    PHYSICS_LAB(Icons.Default.Calculate, "tab_physics_lab"),
    TELEMETRY(Icons.Default.Timeline, "tab_telemetry");

    fun label(strings: UiStrings): String = when (this) {
        RADAR -> strings.tabRadar
        MESH -> strings.tabMesh
        ENVIRONMENT -> strings.tabEnvironment
        KINEMATICS -> strings.tabKinematics
        PHYSICS_LAB -> strings.tabPhysicsLab
        TELEMETRY -> strings.tabTelemetry
    }
}

@Composable
fun OmniSenseApp(
    sensorHub: SensorManagerHub,
    bleHub: BleScannerHub,
    spectrumHub: NearbySpectrumHub,
    locationHub: LocationProviderHub,
    sonarEngine: UltrasonicSonarEngine,
    heatmapEngine: SpatialHeatmapEngine,
    wifiAwareMeshHub: WifiAwareMeshHub,
    bleGattProbeHub: BleGattProbeHub,
    blackBoxRecorder: BlackBoxRecorder,
    tacticalScanner: TacticalSecurityScanner,
    cctvLanScanner: CctvLanScanner,
    stalkerTracker: StalkerPersistenceTracker,
    targetHomingEngine: TargetLockHomingEngine,
    spaceWeatherHub: SpaceWeatherHub,
    bleOffGridMeshHub: BleOffGridMeshHub,
    offlineDiscoveryEngine: OfflineDiscoveryEngine,
    usbOtgBridge: UsbOtgScienceBridge,
    physicalLayerModem: PhysicalLayerModemEngine,
    acousticsResearchEngine: AcousticsResearchEngine,
    inertialSlamEngine: InertialNavSlamEngine,
    cyberForensicsEngine: CyberPhysicalForensicsEngine
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentTab by remember { mutableStateOf(OmniSenseTab.RADAR) }
    var currentLanguage by remember { mutableStateOf(AppLanguage.BANGLA) }
    val strings = AppStrings.forLanguage(currentLanguage)

    val envData by sensorHub.environmentalData.collectAsStateWithLifecycle()
    val kinematicsData by sensorHub.kinematicsData.collectAsStateWithLifecycle()
    val hardwareSensors by sensorHub.hardwareSensors.collectAsStateWithLifecycle()
    val telemetryStream by sensorHub.telemetryStream.collectAsStateWithLifecycle()
    val calibrationState by sensorHub.calibrationState.collectAsStateWithLifecycle()
    val trngState by sensorHub.trngState.collectAsStateWithLifecycle()
    val sonarResult by sonarEngine.result.collectAsStateWithLifecycle()
    val heatmapState by heatmapEngine.state.collectAsStateWithLifecycle()
    val meshState by wifiAwareMeshHub.state.collectAsStateWithLifecycle()
    val gattReading by bleGattProbeHub.reading.collectAsStateWithLifecycle()
    val blackBoxState by blackBoxRecorder.state.collectAsStateWithLifecycle()
    val cctvScanState by cctvLanScanner.state.collectAsStateWithLifecycle()
    val targetHomingState by targetHomingEngine.state.collectAsStateWithLifecycle()
    val gnssSatellites by locationHub.gnssSatellites.collectAsStateWithLifecycle()
    val gnssMetrology by locationHub.metrologyState.collectAsStateWithLifecycle()
    val sindyResult by offlineDiscoveryEngine.result.collectAsStateWithLifecycle()
    val spaceWeatherState by spaceWeatherHub.state.collectAsStateWithLifecycle()
    val bleMeshState by bleOffGridMeshHub.state.collectAsStateWithLifecycle()
    val usbState by usbOtgBridge.state.collectAsStateWithLifecycle()
    val physicalModemState by physicalLayerModem.state.collectAsStateWithLifecycle()
    val acousticsResult by acousticsResearchEngine.result.collectAsStateWithLifecycle()
    val slamState by inertialSlamEngine.state.collectAsStateWithLifecycle()
    val savedMeshMessagesFlow = remember(bleOffGridMeshHub) {
        bleOffGridMeshHub.ensureSavedMessages(scope)
    }
    val savedMeshMessages by savedMeshMessagesFlow.collectAsStateWithLifecycle()
    var cosmicTickSec by remember { mutableStateOf(System.currentTimeMillis() / 1000L) }
    var discoveryBufferCount by remember { mutableStateOf(0) }
    var discoveryObservations by remember { mutableStateOf<List<TelemetryObservation>>(emptyList()) }
    var hvsrState by remember { mutableStateOf(SeismoHvsrResult()) }
    var forensicsState by remember { mutableStateOf(CyberPhysicalForensicsState()) }
    val nistResult = remember(trngState.debiasedBitsCount) {
        QuantumNistSuiteEngine.evaluateBitStream(sensorHub.getDebiasedTrngBits())
    }

    val cosmicTelemetry = remember(
        kinematicsData.latitude,
        kinematicsData.longitude,
        kinematicsData.altitudeGpsMeters,
        kinematicsData.fusedSpeedMps,
        kinematicsData.azimuthYawDeg,
        kinematicsData.pitchDeg,
        cosmicTickSec
    ) {
        UniversePhysicsEngine.computeCosmicTelemetry(
            utcMillis = System.currentTimeMillis(),
            latDeg = kinematicsData.latitude,
            lonDeg = kinematicsData.longitude,
            altitudeMeters = kinematicsData.altitudeGpsMeters,
            speedMps = kinematicsData.fusedSpeedMps,
            headingDeg = kinematicsData.azimuthYawDeg,
            pitchDeg = kinematicsData.pitchDeg
        )
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val rfConfig by bleHub.rfConfig.collectAsStateWithLifecycle()
    val bleDevices by bleHub.detectedDevices.collectAsStateWithLifecycle()
    val spectrumDevices by spectrumHub.extraDetectedDevices.collectAsStateWithLifecycle()
    val isScanning by bleHub.isScanning.collectAsStateWithLifecycle()
    val isBluetoothEnabled by bleHub.isBluetoothEnabled.collectAsStateWithLifecycle()
    val hasBluetoothPermission by bleHub.hasBluetoothPermission.collectAsStateWithLifecycle()
    val isBleLocationEnabled by bleHub.isLocationEnabled.collectAsStateWithLifecycle()
    val bleScanErrorNote by bleHub.scanErrorNote.collectAsStateWithLifecycle()
    val hasFineLocationPermission by spectrumHub.hasFineLocationPermission.collectAsStateWithLifecycle()
    val isSpectrumLocationEnabled by spectrumHub.isLocationServiceEnabled.collectAsStateWithLifecycle()
    val isWifiEnabled by spectrumHub.isWifiEnabled.collectAsStateWithLifecycle()
    val hasLocationPermission by locationHub.hasPermission.collectAsStateWithLifecycle()
    val isLocationServiceEnabled = isBleLocationEnabled && isSpectrumLocationEnabled

    // Merge all detected nearby devices (BLE, Classic BT, Wi-Fi, Wi-Fi RTT, LAN/mDNS, Cell Towers)
    val allNearbyDevices = remember(bleDevices, spectrumDevices) {
        (bleDevices + spectrumDevices).sortedWith(
            compareBy<com.example.data.model.BleDevicePhysics> { !it.hasSignalMetrics }
                .thenBy { it.estimatedDistanceMeters }
        )
    }

    val followAlerts = remember(allNearbyDevices, kinematicsData.hasGpsFix, kinematicsData.latitude, kinematicsData.longitude) {
        for (dev in bleDevices) {
            val fp = dev.bleFingerprint.ifBlank { dev.address }
            val spec = dev.manufacturerOrSpec.lowercase()
            if (spec.contains("airtag") || spec.contains("find my") || spec.contains("smarttag") ||
                spec.contains("tile") || spec.contains("fmd") || dev.name.contains("tag", ignoreCase = true)
            ) {
                stalkerTracker.observe(
                    fingerprintKey = fp,
                    displayName = dev.name,
                    address = dev.address,
                    trackerType = dev.manufacturerOrSpec.ifBlank { "BLE Tracker" },
                    rssi = dev.filteredRssi,
                    hasGpsFix = kinematicsData.hasGpsFix,
                    lat = kinematicsData.latitude,
                    lon = kinematicsData.longitude
                )
            }
        }
        stalkerTracker.getActiveFollowAlerts()
    }

    val tacticalThreats = remember(allNearbyDevices, cctvScanState.detectedNodes, followAlerts) {
        tacticalScanner.scanTacticalThreats(
            currentDevices = allNearbyDevices,
            cctvNodes = cctvScanState.detectedNodes,
            followAlerts = followAlerts
        )
    }

    LaunchedEffect(kinematicsData.azimuthYawDeg) {
        bleHub.updatePhoneHeading(kinematicsData.azimuthYawDeg)
        spectrumHub.updatePhoneHeading(kinematicsData.azimuthYawDeg)
    }

    LaunchedEffect(rfConfig.pathLossExponent) {
        spectrumHub.updatePathLossExponent(rfConfig.pathLossExponent)
    }

    LaunchedEffect(currentLanguage) {
        locationHub.setPreferredLanguage(currentLanguage == AppLanguage.BANGLA)
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        bleHub.checkPermissions()
        bleHub.startScanning()
        bleOffGridMeshHub.refreshCapabilitiesAndPermissions()
        spectrumHub.refreshNow()
        locationHub.checkPermission()
        locationHub.start(scope)
        sensorHub.refreshAcousticPermission()
        wifiAwareMeshHub.start(scope)
        hasCameraPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        bleHub.checkPermissions()
        bleHub.startScanning()
        bleOffGridMeshHub.refreshCapabilitiesAndPermissions()
    }

    fun requestAllSensorPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.RECORD_AUDIO
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
            permissions.add(Manifest.permission.BLUETOOTH_ADVERTISE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        permissionsLauncher.launch(permissions.toTypedArray())
    }

    LaunchedEffect(envData.illuminanceLux) {
        physicalLayerModem.feedPhotodiodeLux(envData.illuminanceLux)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                bleHub.checkPermissions()
                bleHub.startScanning()
                bleOffGridMeshHub.refreshCapabilitiesAndPermissions()
                spectrumHub.refreshNow()
                locationHub.checkPermission()
                sensorHub.refreshAcousticPermission()
                usbOtgBridge.refreshDevices()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        requestAllSensorPermissions()
        sensorHub.start(scope)
        bleHub.start(scope)
        spectrumHub.start(scope)
        locationHub.start(scope)
        wifiAwareMeshHub.start(scope)
        bleOffGridMeshHub.start(scope)
        usbOtgBridge.startMonitoring()
    }

    LaunchedEffect(currentTab) {
        bleOffGridMeshHub.setMeshTabOpen(currentTab == OmniSenseTab.MESH)
    }

    // Periodic 2 Hz Spatial Heatmap, Wi-Fi Aware Mesh telemetry, & Black-Box Recorder sampler
    LaunchedEffect(Unit) {
        while (isActive) {
            val env = sensorHub.environmentalData.value
            val kin = sensorHub.kinematicsData.value
            val nearby = bleHub.detectedDevices.value + spectrumHub.extraDetectedDevices.value

            val magRef = env.magBaselineTareUt ?: if (env.hasWmmCalibration) env.wmmExpectedFieldUt else 0f
            val magDelta = if (env.hasMagnetometer && magRef > 0f) abs(env.totalMagneticFieldUf - magRef) else 0f
            val strongestRf = nearby.filter { it.hasSignalMetrics }.maxOfOrNull { it.filteredRssi }

            heatmapEngine.recordSample(
                xMeters = kin.localPosXMeters,
                yMeters = kin.localPosYMeters,
                magDeltaUt = magDelta,
                rfDbm = strongestRf,
                soundDb = if (env.micPermissionGranted) env.soundLevelDb else null,
                lat = if (kin.hasGpsFix) kin.latitude else null,
                lon = if (kin.hasGpsFix) kin.longitude else null
            )

            wifiAwareMeshHub.updateLocalTelemetry(
                headingDeg = kin.azimuthYawDeg,
                speedKmh = kin.fusedSpeedMps * 3.6f,
                pressureHpa = env.pressureHpa
            )

            blackBoxRecorder.recordFrame(env = env, kin = kin, nearbyCount = nearby.size)
            offlineDiscoveryEngine.addObservation(
                timestampMs = System.currentTimeMillis(),
                pressureHpa = env.pressureHpa,
                magUt = env.totalMagneticFieldUf,
                accMagMps2 = kin.rawAccMag,
                batteryTempC = env.batteryTempCelsius,
                soundDb = env.soundLevelDb
            )
            discoveryBufferCount = offlineDiscoveryEngine.getBufferSize()
            discoveryObservations = offlineDiscoveryEngine.getObservationsSnapshot()
            inertialSlamEngine.recordState(
                posX = kin.localPosXMeters,
                posY = kin.localPosYMeters,
                linearAccMag = kin.linearAccMag,
                gyroMag = kin.angularVelocityMag,
                magX = env.magX,
                magY = env.magY,
                magZ = env.magZ,
                totalB = env.totalMagneticFieldUf
            )
            val (acc3, accSr) = sensorHub.getRecentAcc3Axis()
            hvsrState = SeismoGeoPhysicsEngine.computeNakamuraHvsr(
                axSamples = acc3.first,
                aySamples = acc3.second,
                azSamples = acc3.third,
                sampleRateHz = accSr,
                tempC = env.ambientTempCelsius,
                dewPointC = env.dewPointCelsius,
                pressureHpa = env.pressureHpa,
                hasThermoHygro = env.hasThermometer && env.hasHygrometer
            )
            forensicsState = cyberForensicsEngine.evaluate(nearby, kin, env)

            targetHomingEngine.update(
                devices = nearby,
                phoneX = kin.localPosXMeters,
                phoneY = kin.localPosYMeters,
                phoneHeadingDeg = kin.azimuthYawDeg
            )
            cosmicTickSec = System.currentTimeMillis() / 1000L
            delay(500)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            sensorHub.stop()
            bleHub.stop()
            spectrumHub.stop()
            locationHub.stop()
            wifiAwareMeshHub.stop()
            bleGattProbeHub.disconnect()
            cctvLanScanner.stopScan()
            bleOffGridMeshHub.stop()
            usbOtgBridge.stop()
            physicalLayerModem.stopAll()
        }
    }

    if (currentTab != OmniSenseTab.RADAR) {
        BackHandler {
            currentTab = OmniSenseTab.RADAR
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack),
        topBar = {
            OmniSenseTopBar(
                strings = strings,
                language = currentLanguage,
                speedKmh = kinematicsData.fusedSpeedMps * 3.6f,
                headingDeg = kinematicsData.azimuthYawDeg,
                onToggleLanguage = {
                    currentLanguage = if (currentLanguage == AppLanguage.BANGLA) {
                        AppLanguage.ENGLISH
                    } else {
                        AppLanguage.BANGLA
                    }
                }
            )
        },
        bottomBar = {
            OmniSenseBottomNavigation(
                selectedTab = currentTab,
                strings = strings,
                onTabSelected = { currentTab = it }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                OmniSenseTab.RADAR -> RadarScreen(
                    scannerHub = bleHub,
                    rfConfig = rfConfig,
                    devices = allNearbyDevices,
                    isScanning = isScanning,
                    isBluetoothEnabled = isBluetoothEnabled,
                    hasBluetoothPermission = hasBluetoothPermission,
                    hasFineLocationPermission = hasFineLocationPermission,
                    isLocationServiceEnabled = isLocationServiceEnabled,
                    isWifiEnabled = isWifiEnabled,
                    bleScanErrorNote = bleScanErrorNote,
                    kinematics = kinematicsData,
                    environmentalData = envData,
                    heatmapState = heatmapState,
                    meshState = meshState,
                    gattReading = gattReading,
                    tacticalThreats = tacticalThreats,
                    cctvScanState = cctvScanState,
                    targetHomingState = targetHomingState,
                    usbState = usbState,
                    forensicsState = forensicsState,
                    hasCameraPermission = hasCameraPermission,
                    strings = strings,
                    language = currentLanguage,
                    onRequestBluetoothPermission = { requestAllSensorPermissions() },
                    onRequestEnableBluetooth = {
                        try {
                            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                        } catch (_: Exception) {}
                    },
                    onOpenLocationSettings = {
                        try {
                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        } catch (_: Exception) {}
                    },
                    onOpenWifiSettings = {
                        try {
                            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                        } catch (_: Exception) {}
                    },
                    onRefreshSpectrum = {
                        locationHub.checkPermission()
                        spectrumHub.refreshNow()
                        bleHub.rescanNow(scope)
                    },
                    onTareMagnetic = { sensorHub.tareMagneticBaseline() },
                    onClearHeatmap = { heatmapEngine.clear() },
                    onExportHeatmapGeoJson = {
                        val geoJson = heatmapEngine.exportGeoJson(
                            originLat = kinematicsData.latitude,
                            originLon = kinematicsData.longitude,
                            hasGpsOrigin = kinematicsData.hasGpsFix
                        )
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/geo+json"
                            putExtra(Intent.EXTRA_SUBJECT, "OmniSense Spatial Heatmap GeoJSON")
                            putExtra(Intent.EXTRA_TEXT, geoJson)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, strings.exportGeoJsonBtn))
                    },
                    onStartWifiMesh = { wifiAwareMeshHub.start(scope) },
                    onProbeBleGatt = { address, name -> bleGattProbeHub.probeDevice(address, name) },
                    onPairBtDevice = { address, name -> bleGattProbeHub.pairAndInspectDevice(address, name) },
                    onDisconnectBleGatt = { bleGattProbeHub.disconnect() },
                    onStartCctvScan = {
                        val lanIps = allNearbyDevices.mapNotNull { it.ipAddress.takeIf { ip -> ip.isNotBlank() } }
                        cctvLanScanner.startScan(scope, lanIps)
                    },
                    onStopCctvScan = { cctvLanScanner.stopScan() },
                    onLockTarget = { dev -> targetHomingEngine.lockTarget(dev) },
                    onToggleGeigerHaptic = { targetHomingEngine.toggleGeigerHaptic() },
                    onClearTargetLock = { targetHomingEngine.clearLock() },
                    onRequestCameraPermission = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onExportSecurityLog = {
                        val report = blackBoxRecorder.exportSecurityAuditReport(
                            threats = tacticalThreats,
                            cctvNodes = cctvScanState.detectedNodes,
                            lat = kinematicsData.latitude,
                            lon = kinematicsData.longitude,
                            hasGps = kinematicsData.hasGpsFix
                        )
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_SUBJECT, "OmniSense Security & CCTV Audit (SHA-256)")
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Export Security Report"))
                    },
                    onRefreshUsb = { usbOtgBridge.refreshDevices() },
                    onRequestUsbPermission = { devName -> usbOtgBridge.requestPermission(devName) },
                    onToggleUsbStream = { devName ->
                        if (usbState.isReadingStream) usbOtgBridge.stopStream()
                        else usbOtgBridge.startBulkOrSerialRead(scope, devName)
                    }
                )

                OmniSenseTab.MESH -> BleMeshScreen(
                    meshState = bleMeshState,
                    savedMessages = savedMeshMessages,
                    kinematics = kinematicsData,
                    physicalModemState = physicalModemState,
                    micGranted = envData.micPermissionGranted,
                    hasLightSensor = envData.hasLight,
                    currentLux = envData.illuminanceLux,
                    language = currentLanguage,
                    onRequestPermissions = { requestAllSensorPermissions() },
                    onRequestEnableBluetooth = {
                        try {
                            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                        } catch (_: Exception) {}
                    },
                    onToggleReceiver = { bleOffGridMeshHub.setReceiverEnabled(it) },
                    onToggleAccepter = { bleOffGridMeshHub.setAccepterArmed(it) },
                    onToggleAutoSave = { bleOffGridMeshHub.setAutoSaveWhenBothOpen(it) },
                    onToggleRequirePeerOpen = { bleOffGridMeshHub.setRequirePeerTabOpenForAutoSave(it) },
                    onToggleRelay = { bleOffGridMeshHub.setMeshRelayEnabled(it) },
                    onAcceptPending = { bleOffGridMeshHub.acceptPendingMessage(it) },
                    onRejectPending = { bleOffGridMeshHub.rejectPendingMessage(it) },
                    onDeleteSaved = { bleOffGridMeshHub.deleteSavedMessage(it) },
                    onClearAllSaved = { bleOffGridMeshHub.clearSavedMessages() },
                    onChangeProfile = { bleOffGridMeshHub.setRangeProfile(it) },
                    onChangeCallsign = { bleOffGridMeshHub.setCallsign(it) },
                    onBroadcastBle = { text, isSos, ttl -> bleOffGridMeshHub.broadcastMessage(text, isSos, ttl) },
                    onStopBroadcast = { bleOffGridMeshHub.stopBroadcast() },
                    onSendCarrierSms = { phone, body ->
                        val smsUri = Uri.parse("smsto:${Uri.encode(phone)}")
                        val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                            putExtra("sms_body", body)
                        }
                        try {
                            context.startActivity(smsIntent)
                        } catch (_: Exception) {
                            Toast.makeText(
                                context,
                                if (currentLanguage == AppLanguage.BANGLA) "এই ডিভাইসে SMS অ্যাপ পাওয়া যায়নি" else "No SMS app found on this device",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onSelectModemBand = { physicalLayerModem.setBand(it) },
                    onTransmitAcoustic = { physicalLayerModem.transmitAcousticPacket(scope, it) },
                    onToggleAcousticRx = { physicalLayerModem.toggleAcousticRx(scope) },
                    onTransmitLiFi = { physicalLayerModem.transmitLiFiMorse(scope, it) },
                    onToggleLiFiRx = { physicalLayerModem.setLiFiRxEnabled(it, envData.illuminanceLux) }
                )

                OmniSenseTab.ENVIRONMENT -> EnvironmentScreen(
                    environmentalData = envData,
                    hardwareSensors = hardwareSensors,
                    calibrationState = calibrationState,
                    sonarResult = sonarResult,
                    trngState = trngState,
                    nistResult = nistResult,
                    acousticsResult = acousticsResult,
                    hasCameraPermission = hasCameraPermission,
                    strings = strings,
                    language = currentLanguage,
                    onRequestMicPermission = {
                        permissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                    },
                    onTareBaroAltitude = { sensorHub.tareBarometerAltitude() },
                    onStartMagCalibration = { sensorHub.calibrationManager.startMagCalibration() },
                    onStartGyroZeroing = { sensorHub.calibrationManager.startGyroZeroing() },
                    onSetSplOffset = { sensorHub.calibrationManager.setSplOffsetDb(it) },
                    onResetCalibration = { sensorHub.calibrationManager.resetAll() },
                    onTriggerSonarPing = {
                        val temp = if (envData.hasThermometer) envData.ambientTempCelsius else 22f
                        sonarEngine.triggerSonarPing(scope, temp)
                    },
                    onCaptureAcousticsImpulse = { acousticsResearchEngine.captureImpulseAnalysis(scope) },
                    onResetTrng = { sensorHub.resetTrngEntropy() },
                    onRequestCameraPermission = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                )

                OmniSenseTab.KINEMATICS -> KinematicsScreen(
                    kinematics = kinematicsData,
                    gnssSatellites = gnssSatellites,
                    gnssMetrology = gnssMetrology,
                    cosmicTelemetry = cosmicTelemetry,
                    spaceWeatherState = spaceWeatherState,
                    slamState = slamState,
                    hvsrState = hvsrState,
                    utcTickSec = cosmicTickSec,
                    baroAltitudeMeters = envData.barometricAltitudeMeters,
                    hasCameraPermission = hasCameraPermission,
                    strings = strings,
                    language = currentLanguage,
                    hasLocationPermission = hasLocationPermission,
                    onRequestLocationRefresh = {
                        if (!locationHub.checkPermission()) {
                            permissionsLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else {
                            locationHub.refresh(scope)
                        }
                    },
                    onRefreshSpaceWeather = {
                        spaceWeatherHub.refresh(
                            scope = scope,
                            userLat = kinematicsData.latitude,
                            userLon = kinematicsData.longitude,
                            hasGpsFix = kinematicsData.hasGpsFix
                        )
                    },
                    onRequestCameraPermission = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onResetTripStats = {
                        sensorHub.resetTripSpeedStats()
                    },
                    onResetSlam = {
                        inertialSlamEngine.reset()
                    },
                    onTareTilt = { sensorHub.tareTilt() }
                )

                OmniSenseTab.PHYSICS_LAB -> PhysicsLabScreen(
                    strings = strings,
                    language = currentLanguage
                )

                OmniSenseTab.TELEMETRY -> TelemetryScreen(
                    telemetryStream = telemetryStream,
                    environmentalData = envData,
                    kinematics = kinematicsData,
                    blackBoxState = blackBoxState,
                    sindyResult = sindyResult,
                    discoveryObservations = discoveryObservations,
                    discoveryBufferSize = discoveryBufferCount,
                    language = currentLanguage,
                    strings = strings,
                    onToggleBlackBox = { blackBoxRecorder.toggleRecording() },
                    onClearBlackBox = { blackBoxRecorder.clear() },
                    onGetSealedCsv = { blackBoxRecorder.exportSealedCsv() },
                    onGetGpx = { blackBoxRecorder.exportGpx() },
                    onRunSindyDiscovery = { ch -> offlineDiscoveryEngine.runDiscovery(ch) },
                    onClearSindyBuffer = {
                        offlineDiscoveryEngine.clear()
                        discoveryBufferCount = 0
                        discoveryObservations = emptyList()
                    }
                )
            }
        }
    }
}

@Composable
fun OmniSenseTopBar(
    strings: UiStrings,
    language: AppLanguage,
    speedKmh: Float,
    headingDeg: Float,
    onToggleLanguage: () -> Unit
) {
    Surface(
        color = SurfaceDark,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .border(1.dp, BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(NeonEmerald)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = strings.appTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = CyberCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = strings.appSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1fkm/h %03.0f°", speedKmh, headingDeg),
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ElectricAmber.copy(alpha = 0.15f))
                        .border(1.dp, ElectricAmber.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                        .clickable { onToggleLanguage() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("language_toggle_button")
                ) {
                    Text(
                        text = if (language == AppLanguage.BANGLA) "বাংলা | EN" else "EN | বাং",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricAmber
                    )
                }
            }
        }
    }
}

@Composable
fun OmniSenseBottomNavigation(
    selectedTab: OmniSenseTab,
    strings: UiStrings,
    onTabSelected: (OmniSenseTab) -> Unit
) {
    NavigationBar(
        containerColor = SurfaceDark,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .border(1.dp, BorderSubtle)
    ) {
        OmniSenseTab.values().forEach { tab ->
            val isSelected = selectedTab == tab
            val tabLabel = tab.label(strings)
            NavigationBarItem(
                selected = isSelected,
                onClick = { onTabSelected(tab) },
                icon = {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tabLabel,
                        modifier = Modifier.size(20.dp)
                    )
                },
                label = {
                    Text(
                        text = tabLabel,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = VoidBlack,
                    selectedTextColor = CyberCyan,
                    indicatorColor = CyberCyan,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted
                ),
                modifier = Modifier.testTag(tab.testTag)
            )
        }
    }
}
