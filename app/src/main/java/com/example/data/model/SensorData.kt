package com.example.data.model

import java.util.concurrent.ConcurrentLinkedDeque
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Thread-safe rolling statistics accumulator for high-rate physical sensor streams.
 */
class RunningStats(private val windowSize: Int = 120) {
    private val buffer = ConcurrentLinkedDeque<Float>()

    fun add(value: Float) {
        if (value.isNaN() || value.isInfinite()) return
        buffer.add(value)
        while (buffer.size > windowSize) {
            buffer.poll()
        }
    }

    fun getSnapshot(): StatsSnapshot {
        val list = buffer.toList()
        if (list.isEmpty()) {
            return StatsSnapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0)
        }
        var minVal = Float.MAX_VALUE
        var maxVal = -Float.MAX_VALUE
        var sum = 0.0
        var sumSq = 0.0
        val current = list.last()

        for (v in list) {
            minVal = min(minVal, v)
            maxVal = max(maxVal, v)
            sum += v
            sumSq += (v * v)
        }
        val n = list.size
        val mean = (sum / n).toFloat()
        val variance = max(0.0, (sumSq / n) - (mean * mean)).toFloat()
        val stdDev = sqrt(variance)
        val peakToPeak = maxVal - minVal
        val rms = sqrt(sumSq / n).toFloat()

        return StatsSnapshot(
            current = current,
            min = minVal,
            max = maxVal,
            mean = mean,
            stdDev = stdDev,
            peakToPeak = peakToPeak,
            rms = rms,
            sampleCount = n
        )
    }

    fun clear() {
        buffer.clear()
    }
}

data class StatsSnapshot(
    val current: Float,
    val min: Float,
    val max: Float,
    val mean: Float,
    val stdDev: Float,
    val peakToPeak: Float,
    val rms: Float,
    val sampleCount: Int
)

data class EnvironmentalData(
    // Barometer
    val pressureHpa: Float = 0f,
    val pressureStats: StatsSnapshot = StatsSnapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0),
    val barometricAltitudeMeters: Float = 0f,
    val hasBaroReference: Boolean = false,
    val baroReferenceHpa: Float = 0f,
    val relativeAltitudeDeltaM: Float = 0f,
    val solvedQnhHpa: Float = 0f,
    val airDensityKgM3: Float = 1.225f,
    val weatherTrend: WeatherTrend = WeatherTrend.STABLE,

    // Light Sensor
    val illuminanceLux: Float = 0f,
    val lightStats: StatsSnapshot = StatsSnapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0),
    val exposureValueEv: Float = 0f,
    val opticalIrradianceWm2: Float = 0f,

    // Magnetometer
    val magX: Float = 0f,
    val magY: Float = 0f,
    val magZ: Float = 0f,
    val totalMagneticFieldUf: Float = 0f,
    val magStats: StatsSnapshot = StatsSnapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0),
    val magneticInclinationDeg: Float = 0f,
    val magneticAnomalyDetected: Boolean = false,
    val hasWmmCalibration: Boolean = false,
    val wmmExpectedFieldUt: Float = 0f,
    val magneticDeclinationDeg: Float = 0f,
    val magBaselineTareUt: Float? = null,

    // Proximity
    val proximityCm: Float = 0f,
    val isObjectNear: Boolean = false,

    // Ambient Temperature & Humidity
    val ambientTempCelsius: Float = 0f,
    val relativeHumidityPercent: Float = 0f,
    val dewPointCelsius: Float = 0f,
    val vaporPressureHpa: Float = 0f,

    // Real Battery Thermal & Electrical Telemetry
    val batteryTempCelsius: Float = 0f,
    val batteryVoltageV: Float = 0f,
    val batteryCurrentMa: Float = 0f,
    val batteryPowerWatts: Float = 0f,
    val batteryPercent: Int = 0,

    // Acoustic / Sound Level + FFT + Ultrasonic Covert Beacon Sniffer
    val soundLevelDb: Float = 0f,
    val soundDbfs: Float = -96f,
    val soundStats: StatsSnapshot = StatsSnapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0),
    val dominantFreqHz: Float = 0f,
    val soundWavelengthM: Float = 0f,
    val ultrasonicPeakHz: Float = 0f,
    val ultrasonicSnrDb: Float = 0f,
    val micPermissionGranted: Boolean = false,

    // Hardware Sensor presence flags
    val hasBarometer: Boolean = false,
    val hasLight: Boolean = false,
    val hasMagnetometer: Boolean = false,
    val hasProximity: Boolean = false,
    val hasThermometer: Boolean = false,
    val hasHygrometer: Boolean = false
)

enum class WeatherTrend(val labelBn: String, val labelEn: String) {
    RISING_FAST("দ্রুত উচ্চচাপ (পরিষ্কার আকাশ)", "Rapid High Pressure (Clear)"),
    RISING_SLOW("ধীরে চাপ বৃদ্ধি (ভালো আবহাওয়া)", "Rising Slowly (Fair)"),
    STABLE("স্থিতিশীল বায়ুমণ্ডল", "Steady Atmospheric Field"),
    FALLING_SLOW("চাপ হ্রাস পাচ্ছে (মেঘলা হতে পারে)", "Slow Depression (Cloudy)"),
    FALLING_FAST("ঝড়ের পূর্বাভাস (দ্রুত নিম্নচাপ)", "Storm Front Approaching")
}

data class HardwareSensorInfo(
    val name: String,
    val vendor: String,
    val typeNameBn: String,
    val typeNameEn: String,
    val maxRange: Float,
    val resolution: Float,
    val powerMa: Float,
    val isPresent: Boolean
)
