package com.example.data.calibration

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class CalibrationState(
    // 3D Magnetometer Hard-Iron + Soft-Iron Ellipsoid Calibration
    val isMagCalibrated: Boolean = false,
    val isMagCalibrating: Boolean = false,
    val magCalibrationProgress: Float = 0f,
    val magOffsetX: Float = 0f,
    val magOffsetY: Float = 0f,
    val magOffsetZ: Float = 0f,
    val magScaleX: Float = 1f,
    val magScaleY: Float = 1f,
    val magScaleZ: Float = 1f,

    // Stationary Gyroscope Zero-Rate Bias
    val isGyroCalibrated: Boolean = false,
    val isGyroCalibrating: Boolean = false,
    val gyroBiasX: Float = 0f,
    val gyroBiasY: Float = 0f,
    val gyroBiasZ: Float = 0f,

    // Acoustic SPL Reference Offset (dB)
    val splOffsetDb: Float = 0f
)

/**
 * Real-time persistent sensor calibration engine (3D Magnetometer Hard/Soft-Iron Ellipsoid fit,
 * stationary Gyroscope zero-rate bias, and SPL meter reference offset).
 */
class CalibrationManager(context: Context) {

    private val prefs = context.getSharedPreferences("omnisense_calibration", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadSavedState())
    val state: StateFlow<CalibrationState> = _state.asStateFlow()

    // Mag calibration accumulators (min/max bounds + 8-octant coverage bitmask)
    private var minX = Float.MAX_VALUE
    private var minY = Float.MAX_VALUE
    private var minZ = Float.MAX_VALUE
    private var maxX = -Float.MAX_VALUE
    private var maxY = -Float.MAX_VALUE
    private var maxZ = -Float.MAX_VALUE
    private var octantMask = 0
    private var magSampleCount = 0
    private val magSamplesBuffer = ArrayList<FloatArray>(160)

    // Gyro zero-rate accumulator
    private var gyroSumX = 0.0
    private var gyroSumY = 0.0
    private var gyroSumZ = 0.0
    private var gyroSampleCount = 0

    private fun loadSavedState(): CalibrationState {
        return CalibrationState(
            isMagCalibrated = prefs.getBoolean("mag_cal", false),
            magOffsetX = prefs.getFloat("mag_ox", 0f),
            magOffsetY = prefs.getFloat("mag_oy", 0f),
            magOffsetZ = prefs.getFloat("mag_oz", 0f),
            magScaleX = prefs.getFloat("mag_sx", 1f),
            magScaleY = prefs.getFloat("mag_sy", 1f),
            magScaleZ = prefs.getFloat("mag_sz", 1f),
            isGyroCalibrated = prefs.getBoolean("gyro_cal", false),
            gyroBiasX = prefs.getFloat("gyro_bx", 0f),
            gyroBiasY = prefs.getFloat("gyro_by", 0f),
            gyroBiasZ = prefs.getFloat("gyro_bz", 0f),
            splOffsetDb = prefs.getFloat("spl_offset", 0f)
        )
    }

    fun startMagCalibration() {
        minX = Float.MAX_VALUE; minY = Float.MAX_VALUE; minZ = Float.MAX_VALUE
        maxX = -Float.MAX_VALUE; maxY = -Float.MAX_VALUE; maxZ = -Float.MAX_VALUE
        octantMask = 0
        magSampleCount = 0
        magSamplesBuffer.clear()
        _state.value = _state.value.copy(
            isMagCalibrating = true,
            magCalibrationProgress = 0f
        )
    }

    fun cancelMagCalibration() {
        magSamplesBuffer.clear()
        _state.value = _state.value.copy(isMagCalibrating = false, magCalibrationProgress = 0f)
    }

    fun recordMagSample(rawX: Float, rawY: Float, rawZ: Float) {
        if (!_state.value.isMagCalibrating) return

        if (rawX < minX) minX = rawX
        if (rawY < minY) minY = rawY
        if (rawZ < minZ) minZ = rawZ
        if (rawX > maxX) maxX = rawX
        if (rawY > maxY) maxY = rawY
        if (rawZ > maxZ) maxZ = rawZ
        magSampleCount++
        if (magSamplesBuffer.size >= 240) {
            magSamplesBuffer.removeAt(0)
        }
        magSamplesBuffer.add(floatArrayOf(rawX, rawY, rawZ))

        val cx = (maxX + minX) / 2f
        val cy = (maxY + minY) / 2f
        val cz = (maxZ + minZ) / 2f

        var recomputedMask = 0
        for (sample in magSamplesBuffer) {
            val oct =
                (if (sample[0] >= cx) 1 else 0) or
                    (if (sample[1] >= cy) 2 else 0) or
                    (if (sample[2] >= cz) 4 else 0)
            recomputedMask = recomputedMask or (1 shl oct)
        }
        octantMask = recomputedMask

        val octantsCovered = Integer.bitCount(octantMask)
        val spanX = maxX - minX
        val spanY = maxY - minY
        val spanZ = maxZ - minZ
        val minSpan = minOf(spanX, spanY, spanZ)

        val progress = ((octantsCovered / 7f) * 0.6f + (magSampleCount / 140f).coerceIn(0f, 1f) * 0.4f).coerceIn(0f, 1f)
        _state.value = _state.value.copy(magCalibrationProgress = progress)

        if (octantsCovered >= 7 && magSampleCount >= 120 && minSpan > 20f) {
            finalizeMagCalibration()
        }
    }

    fun finalizeMagCalibration(): Boolean {
        val rx = (maxX - minX) / 2f
        val ry = (maxY - minY) / 2f
        val rz = (maxZ - minZ) / 2f
        if (rx < 5f || ry < 5f || rz < 5f) return false

        val ox = (maxX + minX) / 2f
        val oy = (maxY + minY) / 2f
        val oz = (maxZ + minZ) / 2f

        val avgR = (rx + ry + rz) / 3f
        val sx = (avgR / rx).coerceIn(0.6f, 1.6f)
        val sy = (avgR / ry).coerceIn(0.6f, 1.6f)
        val sz = (avgR / rz).coerceIn(0.6f, 1.6f)

        prefs.edit()
            .putBoolean("mag_cal", true)
            .putFloat("mag_ox", ox)
            .putFloat("mag_oy", oy)
            .putFloat("mag_oz", oz)
            .putFloat("mag_sx", sx)
            .putFloat("mag_sy", sy)
            .putFloat("mag_sz", sz)
            .apply()

        _state.value = _state.value.copy(
            isMagCalibrated = true,
            isMagCalibrating = false,
            magCalibrationProgress = 1f,
            magOffsetX = ox,
            magOffsetY = oy,
            magOffsetZ = oz,
            magScaleX = sx,
            magScaleY = sy,
            magScaleZ = sz
        )
        return true
    }

    fun applyMagCalibration(rawX: Float, rawY: Float, rawZ: Float): Triple<Float, Float, Float> {
        val st = _state.value
        if (!st.isMagCalibrated) return Triple(rawX, rawY, rawZ)
        return Triple(
            (rawX - st.magOffsetX) * st.magScaleX,
            (rawY - st.magOffsetY) * st.magScaleY,
            (rawZ - st.magOffsetZ) * st.magScaleZ
        )
    }

    fun startGyroZeroing() {
        gyroSumX = 0.0; gyroSumY = 0.0; gyroSumZ = 0.0
        gyroSampleCount = 0
        _state.value = _state.value.copy(isGyroCalibrating = true)
    }

    fun recordGyroSample(gx: Float, gy: Float, gz: Float, linearAccMag: Float) {
        if (!_state.value.isGyroCalibrating) return
        // Only accumulate stationary frames (< 0.35 m/s² linear acceleration and < 0.25 rad/s rotation)
        if (linearAccMag < 0.35f && abs(gx) < 0.25f && abs(gy) < 0.25f && abs(gz) < 0.25f) {
            gyroSumX += gx
            gyroSumY += gy
            gyroSumZ += gz
            gyroSampleCount++
        }
        if (gyroSampleCount >= 40) {
            val bx = (gyroSumX / gyroSampleCount).toFloat()
            val by = (gyroSumY / gyroSampleCount).toFloat()
            val bz = (gyroSumZ / gyroSampleCount).toFloat()
            prefs.edit()
                .putBoolean("gyro_cal", true)
                .putFloat("gyro_bx", bx)
                .putFloat("gyro_by", by)
                .putFloat("gyro_bz", bz)
                .apply()
            _state.value = _state.value.copy(
                isGyroCalibrated = true,
                isGyroCalibrating = false,
                gyroBiasX = bx,
                gyroBiasY = by,
                gyroBiasZ = bz
            )
        }
    }

    fun applyGyroBias(gx: Float, gy: Float, gz: Float): Triple<Float, Float, Float> {
        val st = _state.value
        if (!st.isGyroCalibrated) return Triple(gx, gy, gz)
        return Triple(gx - st.gyroBiasX, gy - st.gyroBiasY, gz - st.gyroBiasZ)
    }

    fun setSplOffsetDb(offsetDb: Float) {
        val clamped = offsetDb.coerceIn(-15f, 15f)
        prefs.edit().putFloat("spl_offset", clamped).apply()
        _state.value = _state.value.copy(splOffsetDb = clamped)
    }

    fun resetAll() {
        prefs.edit().clear().apply()
        _state.value = CalibrationState()
    }
}
