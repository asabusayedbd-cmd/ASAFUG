package com.example.data.security

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.data.model.BleDevicePhysics
import com.example.data.physics.AdvancedSignalMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

enum class SteeringZone(val labelBn: String, val labelEn: String) {
    FRONT("সোজা সামনে", "DEAD AHEAD"),
    SLIGHT_LEFT("বামে ঘুরুন", "SLIGHT LEFT"),
    HARD_LEFT("তীব্র বামে", "HARD LEFT"),
    SLIGHT_RIGHT("ডানে ঘুরুন", "SLIGHT RIGHT"),
    HARD_RIGHT("তীব্র ডানে", "HARD RIGHT"),
    BEHIND("পেছনে", "BEHIND YOU"),
    CALIBRATING("ফোন ঘোরান/হাঁটুন", "SWEEP / WALK")
}

data class TargetHomingState(
    val targetAddress: String? = null,
    val targetName: String = "",
    val currentDistanceMeters: Float = 0f,
    val filteredRssi: Float = -100f,
    val bearingDeg: Float? = null,
    val relativeAngleDeg: Float? = null, // -180..+180 relative to phone nose
    val steeringZone: SteeringZone = SteeringZone.CALIBRATING,
    val anchorCount: Int = 0,
    val solvedTargetX: Float? = null,
    val solvedTargetY: Float? = null,
    val solvedRangeFromCurrentM: Float? = null,
    val hapticGeigerEnabled: Boolean = false
)

/**
 * Real Synthetic-Aperture 2D Trilateration & Left/Right/Front Homing Lock Engine.
 * Logs real phone spatial anchors (localPosX, localPosY, rangeMeters) as user moves,
 * solves 2D target coordinates with Gauss-Newton trilateration, and computes true
 * relative steering angle vs phone compass heading.
 */
class TargetLockHomingEngine(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val _state = MutableStateFlow(TargetHomingState())
    val state: StateFlow<TargetHomingState> = _state.asStateFlow()

    private val anchors = mutableListOf<Pair<Pair<Float, Float>, Float>>()
    private var lastAnchorX = Float.NaN
    private var lastAnchorY = Float.NaN
    private var lastPulseMs = 0L

    fun lockTarget(device: BleDevicePhysics) {
        if (_state.value.targetAddress != device.address) {
            anchors.clear()
            lastAnchorX = Float.NaN
            lastAnchorY = Float.NaN
        }
        _state.value = _state.value.copy(
            targetAddress = device.address,
            targetName = device.name,
            currentDistanceMeters = device.estimatedDistanceMeters,
            filteredRssi = device.filteredRssi
        )
    }

    fun clearLock() {
        anchors.clear()
        lastAnchorX = Float.NaN
        lastAnchorY = Float.NaN
        _state.value = TargetHomingState()
    }

    fun toggleGeigerHaptic() {
        _state.value = _state.value.copy(hapticGeigerEnabled = !_state.value.hapticGeigerEnabled)
    }

    fun update(
        devices: List<BleDevicePhysics>,
        phoneX: Float,
        phoneY: Float,
        phoneHeadingDeg: Float
    ) {
        val lockedAddr = _state.value.targetAddress ?: return
        val target = devices.find { it.address == lockedAddr } ?: return
        if (!target.hasSignalMetrics) return

        // Record new spatial anchor whenever user moves >= 0.65m from last anchor
        if (lastAnchorX.isNaN() || hypot2d(phoneX - lastAnchorX, phoneY - lastAnchorY) >= 0.65f) {
            anchors.add((phoneX to phoneY) to target.estimatedDistanceMeters)
            if (anchors.size > 24) anchors.removeAt(0)
            lastAnchorX = phoneX
            lastAnchorY = phoneY
        }

        val solved = if (anchors.size >= 3) AdvancedSignalMath.solve2DTrilateration(anchors) else null
        var solvedBearing: Float? = null
        var solvedRange: Float? = null
        if (solved != null) {
            val dx = solved.first - phoneX
            val dy = solved.second - phoneY
            solvedRange = hypot2d(dx, dy)
            // North = +Y, East = +X
            val mathAngleDeg = Math.toDegrees(atan2(dx.toDouble(), dy.toDouble())).toFloat()
            solvedBearing = ((mathAngleDeg % 360f) + 360f) % 360f
        }

        val effectiveBearing = solvedBearing ?: if (target.isBearingCalibrated) target.rawBearingDegrees else null
        val relAngle = effectiveBearing?.let { b -> normalizeSignedDeg(b - phoneHeadingDeg) }
        val zone = classifySteeringZone(relAngle)

        _state.value = _state.value.copy(
            targetName = target.name,
            currentDistanceMeters = target.estimatedDistanceMeters,
            filteredRssi = target.filteredRssi,
            bearingDeg = effectiveBearing,
            relativeAngleDeg = relAngle,
            steeringZone = zone,
            anchorCount = anchors.size,
            solvedTargetX = solved?.first,
            solvedTargetY = solved?.second,
            solvedRangeFromCurrentM = solvedRange
        )

        if (_state.value.hapticGeigerEnabled) {
            emitGeigerPulse(target.estimatedDistanceMeters, relAngle)
        }
    }

    private fun emitGeigerPulse(distM: Float, relAngle: Float?) {
        val now = System.currentTimeMillis()
        val frontBonus = if (relAngle != null && abs(relAngle) <= 25f) 0.65f else 1.0f
        val intervalMs = ((distM * 110f) * frontBonus).toLong().coerceIn(140L, 1200L)
        if (now - lastPulseMs < intervalMs) return
        lastPulseMs = now

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = (255 - (distM * 18f).toInt()).coerceIn(40, 255)
                vibrator?.vibrate(VibrationEffect.createOneShot(28L, amp))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(28L)
            }
        } catch (_: Exception) {}
    }

    companion object {
        fun normalizeSignedDeg(deg: Float): Float {
            var d = ((deg % 360f) + 360f) % 360f
            if (d > 180f) d -= 360f
            return d
        }

        fun classifySteeringZone(relAngle: Float?): SteeringZone {
            if (relAngle == null) return SteeringZone.CALIBRATING
            val absA = abs(relAngle)
            return when {
                absA <= 22f -> SteeringZone.FRONT
                absA >= 135f -> SteeringZone.BEHIND
                relAngle < -65f -> SteeringZone.HARD_LEFT
                relAngle < -22f -> SteeringZone.SLIGHT_LEFT
                relAngle > 65f -> SteeringZone.HARD_RIGHT
                else -> SteeringZone.SLIGHT_RIGHT
            }
        }

        private fun hypot2d(dx: Float, dy: Float): Float = sqrt(dx * dx + dy * dy)
    }
}
