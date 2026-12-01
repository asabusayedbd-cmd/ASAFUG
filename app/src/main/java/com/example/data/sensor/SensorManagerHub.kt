package com.example.data.sensor

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.BatteryManager
import com.example.data.calibration.CalibrationManager
import com.example.data.model.EnvironmentalData
import com.example.data.model.HardwareSensorInfo
import com.example.data.model.KinematicsData
import com.example.data.model.RunningStats
import com.example.data.model.WeatherTrend
import com.example.data.physics.AdvancedSignalMath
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
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

class SensorManagerHub(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    private val audioMeter = AudioAcousticMeter(context)
    val calibrationManager = CalibrationManager(context)
    val calibrationState = calibrationManager.state

    private val _environmentalData = MutableStateFlow(EnvironmentalData())
    val environmentalData: StateFlow<EnvironmentalData> = _environmentalData.asStateFlow()

    private val _kinematicsData = MutableStateFlow(KinematicsData())
    val kinematicsData: StateFlow<KinematicsData> = _kinematicsData.asStateFlow()

    private val _hardwareSensors = MutableStateFlow<List<HardwareSensorInfo>>(emptyList())
    val hardwareSensors: StateFlow<List<HardwareSensorInfo>> = _hardwareSensors.asStateFlow()

    private val _telemetryStream = MutableStateFlow<List<FloatArray>>(emptyList())
    val telemetryStream: StateFlow<List<FloatArray>> = _telemetryStream.asStateFlow()

    private val quantumTrng = HardwareMetrologyEngine.QuantumSensorTrng()
    private val _trngState = MutableStateFlow(TrngEntropyResult())
    val trngState: StateFlow<TrngEntropyResult> = _trngState.asStateFlow()

    // Rolling statistics accumulators
    private val pressureStats = RunningStats(120)
    private val lightStats = RunningStats(120)
    private val magStats = RunningStats(120)
    private val soundStats = RunningStats(120)
    private val gForceStats = RunningStats(120)
    private val speedStats = RunningStats(300)

    // Hardware availability
    private var hasBarometer = false
    private var hasLight = false
    private var hasMagnetometer = false
    private var hasProximity = false
    private var hasThermometer = false
    private var hasHygrometer = false
    private var hasGravitySensor = false

    private var lastAccTimeNs: Long = 0
    private var lastAccX: Float = 0f
    private var lastAccY: Float = 0f
    private var lastAccZ: Float = 9.81f

    // PDR & Speed tracking state
    private var stepAccMin: Float = 9.81f
    private var stepAccMax: Float = 9.81f
    private var lastStepTimestampMs: Long = 0L
    private var currentPdrSpeedMps: Float = 0f
    private var currentStrideMeters: Float = 0.72f
    private var tripDistanceMeters: Float = 0f
    private var maxSpeedMps: Float = 0f
    private var lastBaroAltitudeM: Float? = null
    private var lastBaroAltTimeMs: Long = 0L
    private var lastGpsLat: Double? = null
    private var lastGpsLon: Double? = null
    private var lastTickTimeMs: Long = System.currentTimeMillis()

    private var previousPressureHpa: Float = 0f
    private var lastPressureUpdateTime: Long = 0L
    private var initialStepCount: Int = -1

    // High-precision vibration FFT ring buffer & STA/LTA seismic envelope
    private val vibAccSamples = ArrayDeque<Float>(64)
    private val accXSamples = ArrayDeque<Float>(64)
    private val accYSamples = ArrayDeque<Float>(64)
    private val accZSamples = ArrayDeque<Float>(64)
    private var lastSampleRateHz: Float = 50f
    private var vibWindowStartNs: Long = 0L
    private var staEnvelope: Float = 0.02f
    private var ltaEnvelope: Float = 0.02f
    private var pdrPosX: Float = 0f
    private var pdrPosY: Float = 0f

    private var hubScope: CoroutineScope? = null
    private var tickerJob: Job? = null

    init {
        detectHardwareSensors()
    }

    private fun detectHardwareSensors() {
        val infoList = mutableListOf<HardwareSensorInfo>()

        hasBarometer = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE) != null
        hasLight = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT) != null
        hasMagnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null
        hasProximity = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null
        hasThermometer = sensorManager.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE) != null
        hasHygrometer = sensorManager.getDefaultSensor(Sensor.TYPE_RELATIVE_HUMIDITY) != null
        hasGravitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY) != null

        val checkedTypes = listOf(
            Triple(Sensor.TYPE_ACCELEROMETER, "ত্রি-অক্ষীয় অ্যাক্সেলেরোমিটার", "Tri-Axial Accelerometer"),
            Triple(Sensor.TYPE_GYROSCOPE, "৩-অক্ষীয় জাইরোস্কোপ", "3-Axis Gyroscope"),
            Triple(Sensor.TYPE_MAGNETIC_FIELD, "চৌম্বক ক্ষেত্র ম্যাগনেটোমিটার", "Geomagnetic Magnetometer"),
            Triple(Sensor.TYPE_PRESSURE, "বায়ুচাপ ব্যারোমিটার", "Barometric Pressure Sensor"),
            Triple(Sensor.TYPE_LIGHT, "আলো ফটোডায়োড সেন্সর", "Ambient Light Photodiode"),
            Triple(Sensor.TYPE_PROXIMITY, "ইনফ্রারেড প্রক্সিমিটি সেন্সর", "Proximity Range Detector"),
            Triple(Sensor.TYPE_GRAVITY, "অভিকর্ষজ ভেক্টর সেন্সর", "Planetary Gravity Vector"),
            Triple(Sensor.TYPE_LINEAR_ACCELERATION, "রৈখিক ত্বরণ সেন্সর", "Linear Acceleration Sensor"),
            Triple(Sensor.TYPE_ROTATION_VECTOR, "৩ডি ঘূর্ণন ভেক্টর", "Attitude Rotation Vector"),
            Triple(Sensor.TYPE_STEP_COUNTER, "পদক্ষেপ গণনা (Pedometer)", "Hardware Step Counter"),
            Triple(Sensor.TYPE_STEP_DETECTOR, "তাৎক্ষণিক ধাপ শনাক্তকারী", "Hardware Step Detector"),
            Triple(Sensor.TYPE_AMBIENT_TEMPERATURE, "পরিবেশ তাপমাত্রা সেন্সর", "Ambient Thermometer"),
            Triple(Sensor.TYPE_RELATIVE_HUMIDITY, "আপেক্ষিক আর্দ্রতা সেন্সর", "Relative Humidity Hygrometer")
        )

        for ((type, bnName, enName) in checkedTypes) {
            val sensor = sensorManager.getDefaultSensor(type)
            if (sensor != null) {
                infoList.add(
                    HardwareSensorInfo(
                        name = sensor.name,
                        vendor = sensor.vendor,
                        typeNameBn = bnName,
                        typeNameEn = enName,
                        maxRange = sensor.maximumRange,
                        resolution = sensor.resolution,
                        powerMa = sensor.power,
                        isPresent = true
                    )
                )
            } else {
                infoList.add(
                    HardwareSensorInfo(
                        name = "হার্ডওয়্যার অনুপস্থিত",
                        vendor = "-",
                        typeNameBn = bnName,
                        typeNameEn = enName,
                        maxRange = 0f,
                        resolution = 0f,
                        powerMa = 0f,
                        isPresent = false
                    )
                )
            }
        }
        _hardwareSensors.value = infoList

        _environmentalData.value = _environmentalData.value.copy(
            hasBarometer = hasBarometer,
            hasLight = hasLight,
            hasMagnetometer = hasMagnetometer,
            hasProximity = hasProximity,
            hasThermometer = hasThermometer,
            hasHygrometer = hasHygrometer,
            micPermissionGranted = audioMeter.hasPermission()
        )
    }

    fun start(scope: CoroutineScope) {
        hubScope = scope
        lastTickTimeMs = System.currentTimeMillis()
        registerSensors()
        startAcousticMeter(scope)

        tickerJob?.cancel()
        tickerJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                readBatteryPhysics()
                updateSpeedKinematics()

                val env = _environmentalData.value
                val kin = _kinematicsData.value

                val sample = floatArrayOf(
                    kin.rawAccMag,
                    kin.angularVelocityMag,
                    env.totalMagneticFieldUf,
                    when {
                        hasBarometer && env.pressureHpa > 0f -> env.pressureHpa - 1000f
                        env.micPermissionGranted && env.soundLevelDb > 0f -> env.soundLevelDb - 40f
                        else -> 0f
                    }
                )
                val stream = _telemetryStream.value.toMutableList()
                stream.add(sample)
                if (stream.size > 80) stream.removeAt(0)
                _telemetryStream.value = stream

                delay(100) // 10 Hz update tick
            }
        }
    }

    fun resetTrngEntropy() {
        quantumTrng.reset()
        _trngState.value = quantumTrng.getCurrentSnapshot()
    }

    fun getDebiasedTrngBits(): IntArray = quantumTrng.getDebiasedBitsSnapshot()

    fun getRecentAcc3Axis(): Pair<Triple<FloatArray, FloatArray, FloatArray>, Float> = synchronized(accXSamples) {
        Triple(accXSamples.toFloatArray(), accYSamples.toFloatArray(), accZSamples.toFloatArray()) to lastSampleRateHz
    }

    fun resetTripSpeedStats() {
        maxSpeedMps = 0f
        tripDistanceMeters = 0f
        pdrPosX = 0f
        pdrPosY = 0f
        speedStats.clear()
        _kinematicsData.value = _kinematicsData.value.copy(
            maxSpeedMps = 0f,
            avgSpeedMps = 0f,
            totalDistanceMeters = 0f,
            localPosXMeters = 0f,
            localPosYMeters = 0f
        )
    }

    fun tareBarometerAltitude() {
        val currentP = _environmentalData.value.pressureHpa
        if (hasBarometer && currentP > 300f) {
            _environmentalData.value = _environmentalData.value.copy(
                hasBaroReference = true,
                baroReferenceHpa = currentP,
                relativeAltitudeDeltaM = 0f
            )
        }
    }

    fun tareMagneticBaseline() {
        val currentB = _environmentalData.value.totalMagneticFieldUf
        if (hasMagnetometer && currentB > 0f) {
            _environmentalData.value = _environmentalData.value.copy(
                magBaselineTareUt = currentB
            )
        }
    }

    fun tareTilt() {
        val kin = _kinematicsData.value
        _kinematicsData.value = kin.copy(
            pitchTareDeg = kin.pitchDeg,
            rollTareDeg = kin.rollDeg,
            surfaceSlopeDeg = 0f,
            surfaceGradePercent = 0f
        )
    }

    fun updateGnssStatus(inView: Int, used: Int, avgCn0DbHz: Float, constellations: String) {
        _kinematicsData.value = _kinematicsData.value.copy(
            satellitesInView = inView,
            satellitesUsed = used,
            avgCn0DbHz = avgCn0DbHz,
            gnssConstellations = constellations
        )
    }

    fun updateGnssMeasurements(l5Count: Int, multipathCount: Int, clockBiasUncNs: Double) {
        _kinematicsData.value = _kinematicsData.value.copy(
            l5SatelliteCount = l5Count,
            multipathCount = multipathCount,
            gnssClockBiasUncertaintyNs = clockBiasUncNs
        )
    }

    private fun updateSpeedKinematics() {
        val now = System.currentTimeMillis()
        val dt = ((now - lastTickTimeMs) / 1000f).coerceIn(0.01f, 0.5f)
        lastTickTimeMs = now

        // ZUPT (Zero-Velocity Update): decay PDR speed if no step detected recently
        if (now - lastStepTimestampMs > 1800L) {
            currentPdrSpeedMps = (currentPdrSpeedMps * 0.6f).let { if (it < 0.08f) 0f else it }
        }

        val kin = _kinematicsData.value
        val gpsSpeed = if (kin.hasGpsFix) kin.gpsSpeedMps else 0f

        val (fusedSpeed, source) = if (kin.hasGpsFix && gpsSpeed > 0.35f) {
            gpsSpeed to "GPS"
        } else {
            currentPdrSpeedMps to "PDR"
        }

        if (fusedSpeed > 0.05f) {
            speedStats.add(fusedSpeed)
        }
        if (fusedSpeed > maxSpeedMps) {
            maxSpeedMps = fusedSpeed
        }
        if (source == "PDR" && fusedSpeed > 0.1f) {
            tripDistanceMeters += fusedSpeed * dt
        }

        val avgSpeed = speedStats.getSnapshot().mean
        val kineticEnergy = PhysicsCalculator.calculateKineticEnergyJoules(fusedSpeed, 70f)
        val momentum = PhysicsCalculator.calculateMomentumKgMs(fusedSpeed, 70f)
        val stoppingDist = PhysicsCalculator.calculateStoppingDistanceMeters(fusedSpeed, 0.7f)

        _kinematicsData.value = kin.copy(
            fusedSpeedMps = fusedSpeed,
            pdrSpeedMps = currentPdrSpeedMps,
            maxSpeedMps = maxSpeedMps,
            avgSpeedMps = avgSpeed,
            totalDistanceMeters = tripDistanceMeters,
            hasDetectedStep = lastStepTimestampMs > 0L,
            strideLengthMeters = if (lastStepTimestampMs > 0L) currentStrideMeters else 0f,
            kineticEnergyJoules = kineticEnergy,
            momentumKgMs = momentum,
            stoppingDistanceMeters = stoppingDist,
            speedSourceLabel = source
        )
    }

    fun refreshAcousticPermission() {
        hubScope?.let { startAcousticMeter(it) }
    }

    private fun startAcousticMeter(scope: CoroutineScope) {
        audioMeter.stop()
        audioMeter.start(scope) { sample ->
            val env = _environmentalData.value
            if (!sample.permissionGranted) {
                _environmentalData.value = env.copy(micPermissionGranted = false)
                return@start
            }
            val calibratedSpl = (sample.decibelsSpl + calibrationManager.state.value.splOffsetDb).coerceIn(10f, 130f)
            if (calibratedSpl > 0f) {
                soundStats.add(calibratedSpl)
            }
            val wavelength = PhysicsCalculator.calculateAcousticWavelength(
                sample.dominantFreqHz,
                if (env.hasThermometer) env.ambientTempCelsius else env.batteryTempCelsius.coerceIn(10f, 40f)
            )
            _environmentalData.value = env.copy(
                soundLevelDb = calibratedSpl,
                soundDbfs = sample.dbfs,
                soundStats = soundStats.getSnapshot(),
                dominantFreqHz = sample.dominantFreqHz,
                soundWavelengthM = wavelength,
                ultrasonicPeakHz = sample.ultrasonicPeakHz,
                ultrasonicSnrDb = sample.ultrasonicSnrDb,
                micPermissionGranted = true
            )
        }
    }

    private fun readBatteryPhysics() {
        try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent != null) {
                val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
                val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)

                val tempC = tempTenths / 10f
                val voltageV = voltageMv / 1000f
                val currentUa = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
                val currentMa = abs(currentUa) / 1000f
                val powerW = voltageV * (currentMa / 1000f)
                val pct = (level * 100) / scale

                val env = _environmentalData.value
                _environmentalData.value = env.copy(
                    batteryTempCelsius = tempC,
                    batteryVoltageV = voltageV,
                    batteryCurrentMa = currentMa,
                    batteryPowerWatts = powerW,
                    batteryPercent = pct
                )
            }
        } catch (_: Exception) {}
    }

    private fun registerSensors() {
        val sensorTypes = listOf(
            Sensor.TYPE_ACCELEROMETER,
            Sensor.TYPE_LINEAR_ACCELERATION,
            Sensor.TYPE_GYROSCOPE,
            Sensor.TYPE_MAGNETIC_FIELD,
            Sensor.TYPE_PRESSURE,
            Sensor.TYPE_LIGHT,
            Sensor.TYPE_PROXIMITY,
            Sensor.TYPE_ROTATION_VECTOR,
            Sensor.TYPE_GRAVITY,
            Sensor.TYPE_STEP_COUNTER,
            Sensor.TYPE_STEP_DETECTOR,
            Sensor.TYPE_AMBIENT_TEMPERATURE,
            Sensor.TYPE_RELATIVE_HUMIDITY
        )

        for (type in sensorTypes) {
            val sensor = sensorManager.getDefaultSensor(type)
            if (sensor != null) {
                sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        audioMeter.stop()
        tickerJob?.cancel()
        tickerJob = null
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val totalMag = sqrt(ax * ax + ay * ay + az * az)

                stepAccMin = min(stepAccMin, totalMag)
                stepAccMax = max(stepAccMax, totalMag)

                val currentTime = event.timestamp
                var jerk = 0f
                if (lastAccTimeNs != 0L) {
                    val dt = (currentTime - lastAccTimeNs) / 1e9f
                    if (dt > 0.001f) {
                        val dax = ax - lastAccX
                        val day = ay - lastAccY
                        val daz = az - lastAccZ
                        jerk = sqrt(dax * dax + day * day + daz * daz) / dt
                    }
                }
                lastAccTimeNs = currentTime
                lastAccX = ax
                lastAccY = ay
                lastAccZ = az

                val g = totalMag / 9.80665f
                gForceStats.add(g)

                val pgaG = abs(g - 1.0f)
                val mmi = PhysicsCalculator.calculateMercalliIntensity(pgaG)

                val currentKin = _kinematicsData.value
                val measuredG = if (hasGravitySensor || pgaG >= 0.03f) {
                    currentKin.measuredGravityMps2
                } else {
                    totalMag
                }
                val hasGravity = currentKin.hasMeasuredGravity || (!hasGravitySensor && pgaG < 0.03f)
                val anomalyMgals = if (currentKin.hasGpsFix && hasGravity) {
                    (measuredG.toDouble() - currentKin.theoreticalGravityMps2) * 100_000.0
                } else 0.0

                // STA/LTA Seismic Trigger envelope
                val dynamicAcc = abs(totalMag - 9.80665f)
                staEnvelope = 0.15f * dynamicAcc + 0.85f * staEnvelope
                ltaEnvelope = 0.01f * dynamicAcc + 0.99f * ltaEnvelope
                val staLta = AdvancedSignalMath.computeStaLtaRatio(staEnvelope, ltaEnvelope)
                val seismicTriggered = staLta >= 3.2f && pgaG > 0.008f

                // 64-sample Accelerometer FFT for Mechanical Vibration Harmonics (1x, 2x, 3x) & RPM
                if (vibAccSamples.isEmpty()) vibWindowStartNs = currentTime
                if (vibAccSamples.size >= 64) vibAccSamples.removeFirst()
                vibAccSamples.addLast(totalMag)
                synchronized(accXSamples) {
                    if (accXSamples.size >= 64) {
                        accXSamples.removeFirst()
                        accYSamples.removeFirst()
                        accZSamples.removeFirst()
                    }
                    accXSamples.addLast(ax)
                    accYSamples.addLast(ay)
                    accZSamples.addLast(az)
                    if (accXSamples.size >= 16 && currentTime > vibWindowStartNs) {
                        val durSec = (currentTime - vibWindowStartNs) / 1e9f
                        if (durSec > 0.05f) {
                            lastSampleRateHz = (accXSamples.size / durSec).coerceIn(10f, 400f)
                        }
                    }
                }

                var vibRms = currentKin.vibrationRmsMps2
                var vibHz = currentKin.vibrationPeakHz
                var vibH2 = currentKin.vibSecondHarmonicHz
                var vibH3 = currentKin.vibThirdHarmonicHz
                var vibRpm = currentKin.vibrationRpm
                if (vibAccSamples.size == 64 && currentTime > vibWindowStartNs) {
                    val elapsedSec = (currentTime - vibWindowStartNs) / 1e9f
                    if (elapsedSec > 0.1f) {
                        val sampleRateHz = 63f / elapsedSec
                        val harmonics = AdvancedSignalMath.computeVibrationHarmonics(
                            vibAccSamples.toFloatArray(),
                            sampleRateHz
                        )
                        vibRms = harmonics.rmsMps2
                        vibHz = harmonics.fundamentalHz
                        vibH2 = harmonics.secondHarmonicHz
                        vibH3 = harmonics.thirdHarmonicHz
                        vibRpm = harmonics.estimatedRpm
                    }
                    vibWindowStartNs = currentTime
                    // Keep sliding 32 samples overlap
                    repeat(32) { if (vibAccSamples.isNotEmpty()) vibAccSamples.removeFirst() }
                }

                _kinematicsData.value = currentKin.copy(
                    rawAccX = ax,
                    rawAccY = ay,
                    rawAccZ = az,
                    rawAccMag = totalMag,
                    hasMeasuredGravity = hasGravity,
                    measuredGravityMps2 = measuredG,
                    gravityAnomalyMgals = anomalyMgals,
                    gForce = g,
                    gForceStats = gForceStats.getSnapshot(),
                    jerkMag = jerk,
                    peakGroundAccPgaG = pgaG,
                    modifiedMercalliIntensity = mmi,
                    vibrationRmsMps2 = vibRms,
                    vibrationPeakHz = vibHz,
                    vibSecondHarmonicHz = vibH2,
                    vibThirdHarmonicHz = vibH3,
                    vibrationRpm = vibRpm,
                    staLtaRatio = staLta,
                    seismicTriggerActive = seismicTriggered
                )
            }

            Sensor.TYPE_STEP_DETECTOR -> {
                val now = System.currentTimeMillis()
                val accDelta = (stepAccMax - stepAccMin).coerceAtLeast(0.5f)
                currentStrideMeters = PhysicsCalculator.calculateWeinbergStrideMeters(accDelta)
                stepAccMin = 9.81f
                stepAccMax = 9.81f

                if (lastStepTimestampMs > 0L) {
                    val stepIntervalSec = ((now - lastStepTimestampMs) / 1000f).coerceIn(0.25f, 2.0f)
                    val instantSpeed = (currentStrideMeters / stepIntervalSec).coerceIn(0.3f, 6.5f)
                    currentPdrSpeedMps = if (currentPdrSpeedMps == 0f) instantSpeed else (currentPdrSpeedMps * 0.55f + instantSpeed * 0.45f)
                } else {
                    currentPdrSpeedMps = currentStrideMeters
                }
                lastStepTimestampMs = now

                val headingRad = Math.toRadians(_kinematicsData.value.azimuthYawDeg.toDouble())
                pdrPosX += (currentStrideMeters * sin(headingRad)).toFloat()
                pdrPosY += (currentStrideMeters * cos(headingRad)).toFloat()
                _kinematicsData.value = _kinematicsData.value.copy(
                    localPosXMeters = pdrPosX,
                    localPosYMeters = pdrPosY
                )
            }

            Sensor.TYPE_GRAVITY -> {
                val gx = event.values[0]
                val gy = event.values[1]
                val gz = event.values[2]
                val gMag = sqrt(gx * gx + gy * gy + gz * gz)
                val currentKin = _kinematicsData.value
                val anomalyMgals = if (currentKin.hasGpsFix) {
                    (gMag.toDouble() - currentKin.theoreticalGravityMps2) * 100_000.0
                } else 0.0
                _kinematicsData.value = currentKin.copy(
                    hasMeasuredGravity = true,
                    measuredGravityMps2 = gMag,
                    gravityAnomalyMgals = anomalyMgals
                )
            }

            Sensor.TYPE_LINEAR_ACCELERATION -> {
                val lx = event.values[0]
                val ly = event.values[1]
                val lz = event.values[2]
                val mag = sqrt(lx * lx + ly * ly + lz * lz)
                _kinematicsData.value = _kinematicsData.value.copy(
                    linearAccX = lx,
                    linearAccY = ly,
                    linearAccZ = lz,
                    linearAccMag = mag
                )
            }

            Sensor.TYPE_GYROSCOPE -> {
                val rawGx = event.values[0]
                val rawGy = event.values[1]
                val rawGz = event.values[2]
                calibrationManager.recordGyroSample(rawGx, rawGy, rawGz, _kinematicsData.value.linearAccMag)
                val (gx, gy, gz) = calibrationManager.applyGyroBias(rawGx, rawGy, rawGz)
                val mag = sqrt(gx * gx + gy * gy + gz * gz)
                _kinematicsData.value = _kinematicsData.value.copy(
                    gyroX = gx,
                    gyroY = gy,
                    gyroZ = gz,
                    angularVelocityMag = mag
                )
            }

            Sensor.TYPE_ROTATION_VECTOR -> {
                val rotationMatrix = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                val orientationAngles = FloatArray(3)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                val q = FloatArray(4)
                SensorManager.getQuaternionFromVector(q, event.values)

                val magneticYaw = Math.toDegrees(orientationAngles[0].toDouble()).toFloat().let {
                    if (it < 0) it + 360f else it
                }
                val declination = _environmentalData.value.magneticDeclinationDeg
                val trueAzimuth = (magneticYaw + declination + 360f) % 360f

                val pitchDeg = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
                val rollDeg = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()

                val currentKin = _kinematicsData.value
                val relPitch = pitchDeg - currentKin.pitchTareDeg
                val relRoll = rollDeg - currentKin.rollTareDeg
                val slopeDeg = sqrt(relPitch * relPitch + relRoll * relRoll).coerceAtMost(89.9f)
                val gradePct = (tan(Math.toRadians(slopeDeg.toDouble())) * 100.0).toFloat()

                _kinematicsData.value = currentKin.copy(
                    pitchDeg = pitchDeg,
                    rollDeg = rollDeg,
                    azimuthYawDeg = trueAzimuth,
                    qW = q[0],
                    qX = q[1],
                    qY = q[2],
                    qZ = q[3],
                    surfaceSlopeDeg = slopeDeg,
                    surfaceGradePercent = gradePct
                )
            }

            Sensor.TYPE_STEP_COUNTER -> {
                val totalSteps = event.values[0].toInt()
                if (initialStepCount < 0) {
                    initialStepCount = totalSteps
                }
                _kinematicsData.value = _kinematicsData.value.copy(
                    sessionSteps = (totalSteps - initialStepCount).coerceAtLeast(0)
                )
            }

            Sensor.TYPE_MAGNETIC_FIELD -> {
                val rawMx = event.values[0]
                val rawMy = event.values[1]
                val rawMz = event.values[2]
                calibrationManager.recordMagSample(rawMx, rawMy, rawMz)
                val (mx, my, mz) = calibrationManager.applyMagCalibration(rawMx, rawMy, rawMz)
                val totalB = sqrt(mx * mx + my * my + mz * mz)
                magStats.add(totalB)

                val horizontalB = sqrt(mx * mx + my * my)
                val inclination = Math.toDegrees(atan2(mz.toDouble(), horizontalB.toDouble())).toFloat()

                val currentEnv = _environmentalData.value
                val anomaly = when {
                    currentEnv.magBaselineTareUt != null -> abs(totalB - currentEnv.magBaselineTareUt) > 12f
                    currentEnv.hasWmmCalibration -> abs(totalB - currentEnv.wmmExpectedFieldUt) > 18f || totalB < 18f
                    else -> totalB < 18f || totalB > 80f
                }

                _environmentalData.value = currentEnv.copy(
                    magX = mx,
                    magY = my,
                    magZ = mz,
                    totalMagneticFieldUf = totalB,
                    magStats = magStats.getSnapshot(),
                    magneticInclinationDeg = inclination,
                    magneticAnomalyDetected = anomaly
                )
                quantumTrng.feedSensorSample(
                    lastAccX, lastAccY, lastAccZ,
                    mx, my, mz
                )?.let { snap ->
                    _trngState.value = snap
                }
            }

            Sensor.TYPE_PRESSURE -> {
                val p = event.values[0]
                pressureStats.add(p)
                val currentEnv = _environmentalData.value
                val currentKin = _kinematicsData.value
                val refP = if (currentEnv.hasBaroReference) currentEnv.baroReferenceHpa else p
                val relAltDelta = if (currentEnv.hasBaroReference) {
                    PhysicsCalculator.calculateBarometricAltitude(p, refP)
                } else 0f
                val solvedQnh = if (currentKin.hasGpsFix && currentKin.gpsAccuracyMeters <= 40f) {
                    PhysicsCalculator.calculateQnhSeaLevelPressure(p, currentKin.altitudeGpsMeters)
                } else currentEnv.solvedQnhHpa

                val qnhForAlt = if (solvedQnh > 800f) solvedQnh else PhysicsCalculator.STANDARD_SEA_LEVEL_PRESSURE_HPA.toFloat()
                val alt = PhysicsCalculator.calculateBarometricAltitude(p, qnhForAlt)
                val tempForDensity = if (hasThermometer) currentEnv.ambientTempCelsius else 22f
                val density = PhysicsCalculator.calculateAirDensity(p, tempForDensity)

                // Compute vertical climb/descent speed (m/s)
                val now = System.currentTimeMillis()
                val prevAlt = lastBaroAltitudeM
                if (prevAlt != null && now - lastBaroAltTimeMs >= 1000L) {
                    val vSpeed = (alt - prevAlt) / ((now - lastBaroAltTimeMs) / 1000f)
                    _kinematicsData.value = currentKin.copy(
                        verticalSpeedMps = vSpeed.coerceIn(-30f, 30f)
                    )
                    lastBaroAltitudeM = alt
                    lastBaroAltTimeMs = now
                } else if (prevAlt == null) {
                    lastBaroAltitudeM = alt
                    lastBaroAltTimeMs = now
                }

                val trend = if (previousPressureHpa == 0f) {
                    previousPressureHpa = p
                    lastPressureUpdateTime = now
                    WeatherTrend.STABLE
                } else if (now - lastPressureUpdateTime > 5000) {
                    val deltaP = p - previousPressureHpa
                    previousPressureHpa = p
                    lastPressureUpdateTime = now
                    when {
                        deltaP > 0.8f -> WeatherTrend.RISING_FAST
                        deltaP > 0.2f -> WeatherTrend.RISING_SLOW
                        deltaP < -0.8f -> WeatherTrend.FALLING_FAST
                        deltaP < -0.2f -> WeatherTrend.FALLING_SLOW
                        else -> WeatherTrend.STABLE
                    }
                } else {
                    currentEnv.weatherTrend
                }

                _environmentalData.value = currentEnv.copy(
                    pressureHpa = p,
                    pressureStats = pressureStats.getSnapshot(),
                    barometricAltitudeMeters = alt,
                    hasBaroReference = currentEnv.hasBaroReference || true,
                    baroReferenceHpa = if (currentEnv.hasBaroReference) currentEnv.baroReferenceHpa else p,
                    relativeAltitudeDeltaM = relAltDelta,
                    solvedQnhHpa = solvedQnh,
                    airDensityKgM3 = density,
                    weatherTrend = trend
                )
            }

            Sensor.TYPE_LIGHT -> {
                val lux = event.values[0]
                lightStats.add(lux)
                val currentEnv = _environmentalData.value
                val ev = PhysicsCalculator.calculateExposureValue(lux)
                val irr = PhysicsCalculator.calculateOpticalIrradianceWm2(lux)
                _environmentalData.value = currentEnv.copy(
                    illuminanceLux = lux,
                    lightStats = lightStats.getSnapshot(),
                    exposureValueEv = ev,
                    opticalIrradianceWm2 = irr
                )
            }

            Sensor.TYPE_PROXIMITY -> {
                val distCm = event.values[0]
                val maxRange = event.sensor.maximumRange
                val isNear = distCm < maxRange && distCm < 5f
                _environmentalData.value = _environmentalData.value.copy(
                    proximityCm = distCm,
                    isObjectNear = isNear
                )
            }

            Sensor.TYPE_AMBIENT_TEMPERATURE -> {
                val temp = event.values[0]
                val currentEnv = _environmentalData.value
                val dew = if (hasHygrometer && currentEnv.relativeHumidityPercent > 0f) {
                    PhysicsCalculator.calculateDewPoint(temp, currentEnv.relativeHumidityPercent)
                } else 0f
                val vp = if (hasHygrometer && currentEnv.relativeHumidityPercent > 0f) {
                    PhysicsCalculator.calculateVaporPressure(temp, currentEnv.relativeHumidityPercent)
                } else 0f
                _environmentalData.value = currentEnv.copy(
                    ambientTempCelsius = temp,
                    dewPointCelsius = dew,
                    vaporPressureHpa = vp
                )
            }

            Sensor.TYPE_RELATIVE_HUMIDITY -> {
                val rh = event.values[0]
                val currentEnv = _environmentalData.value
                val dew = if (hasThermometer) {
                    PhysicsCalculator.calculateDewPoint(currentEnv.ambientTempCelsius, rh)
                } else 0f
                val vp = if (hasThermometer) {
                    PhysicsCalculator.calculateVaporPressure(currentEnv.ambientTempCelsius, rh)
                } else 0f
                _environmentalData.value = currentEnv.copy(
                    relativeHumidityPercent = rh,
                    dewPointCelsius = dew,
                    vaporPressureHpa = vp
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    fun updateGeodeticPosition(
        lat: Double,
        lon: Double,
        alt: Double,
        speed: Float,
        accuracy: Float,
        provider: String,
        placeName: String,
        placeFullAddress: String = "",
        placeSource: String = "",
        isOnlineGeocoded: Boolean = false
    ) {
        val theoreticalG = PhysicsCalculator.calculateTheoreticalGravity(lat, alt)
        val earthTangential = PhysicsCalculator.calculateEarthTangentialSpeed(lat)
        val coriolis = PhysicsCalculator.calculateCoriolisParameter(lat)

        // Accumulate GPS distance when accuracy is reasonable (< 35m)
        val prevLat = lastGpsLat
        val prevLon = lastGpsLon
        if (prevLat != null && prevLon != null && accuracy <= 35f && speed > 0.35f) {
            val results = FloatArray(1)
            Location.distanceBetween(prevLat, prevLon, lat, lon, results)
            if (results[0] in 0.5f..500f) {
                tripDistanceMeters += results[0]
            }
        }
        lastGpsLat = lat
        lastGpsLon = lon

        val wmm = GeomagneticField(
            lat.toFloat(),
            lon.toFloat(),
            alt.toFloat(),
            System.currentTimeMillis()
        )
        val expectedUt = wmm.fieldStrength / 1000f
        val declination = wmm.declination

        _environmentalData.value = _environmentalData.value.copy(
            hasWmmCalibration = true,
            wmmExpectedFieldUt = expectedUt,
            magneticDeclinationDeg = declination
        )

        val currentKin = _kinematicsData.value
        val measuredG = currentKin.measuredGravityMps2.toDouble()
        val anomalyMgals = if (currentKin.hasMeasuredGravity) {
            (measuredG - theoreticalG) * 100_000.0
        } else 0.0

        _kinematicsData.value = currentKin.copy(
            hasGpsFix = true,
            placeName = placeName.ifBlank { currentKin.placeName },
            placeFullAddress = placeFullAddress.ifBlank { currentKin.placeFullAddress },
            placeSource = placeSource.ifBlank { currentKin.placeSource },
            isOnlineGeocoded = isOnlineGeocoded || currentKin.isOnlineGeocoded,
            locationProvider = provider,
            gpsAccuracyMeters = accuracy,
            latitude = lat,
            longitude = lon,
            altitudeGpsMeters = alt,
            speedMps = speed,
            gpsSpeedMps = speed,
            totalDistanceMeters = tripDistanceMeters,
            theoreticalGravityMps2 = theoreticalG,
            gravityAnomalyMgals = anomalyMgals,
            earthTangentialSpeedKmH = earthTangential,
            coriolisParameterF = coriolis
        )
    }
}
