package com.example.data.location

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sqrt

data class SlamPathNode(
    val xMeters: Float,
    val yMeters: Float,
    val magX: Float,
    val magY: Float,
    val magZ: Float,
    val totalB: Float,
    val timestampMs: Long
)

data class InertialSlamState(
    val trajectory: List<SlamPathNode> = emptyList(),
    val isZuptStance: Boolean = true,
    val zuptStanceCount: Int = 0,
    val loopClosuresDetected: Int = 0,
    val lastClosureDistanceM: Float? = null,
    val pathSpanMeters: Float = 0f
)

/**
 * Pure-Kotlin ZUPT (Zero-Velocity Update) Stance Detector & Magnetic Fingerprinting SLAM Engine.
 * Tracks pedestrian local (x, y) dead-reckoning trajectory and matches live 3-axis geomagnetic anomalies
 * [Bx, By, Bz] against earlier nodes (>8 nodes back) to detect physical corridor loop closures offline.
 */
class InertialNavSlamEngine {

    private val nodes = ArrayList<SlamPathNode>(250)
    private var lastX = Float.NaN
    private var lastY = Float.NaN
    private var stanceCount = 0
    private var loopClosures = 0
    private var lastClosureMs = 0L

    private val _state = MutableStateFlow(InertialSlamState())
    val state: StateFlow<InertialSlamState> = _state.asStateFlow()

    fun reset() {
        nodes.clear()
        lastX = Float.NaN
        lastY = Float.NaN
        stanceCount = 0
        loopClosures = 0
        lastClosureMs = 0L
        _state.value = InertialSlamState()
    }

    fun recordState(
        posX: Float,
        posY: Float,
        linearAccMag: Float,
        gyroMag: Float,
        magX: Float,
        magY: Float,
        magZ: Float,
        totalB: Float,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val isStance = linearAccMag < 0.42f && gyroMag < 0.22f
        if (isStance) stanceCount++

        val movedDist = if (lastX.isNaN()) {
            999f
        } else {
            val dx = posX - lastX
            val dy = posY - lastY
            sqrt(dx * dx + dy * dy)
        }

        var closureDist: Float? = _state.value.lastClosureDistanceM
        if (movedDist >= 0.45f) {
            lastX = posX
            lastY = posY
            val newNode = SlamPathNode(posX, posY, magX, magY, magZ, totalB, timestampMs)

            // Check magnetic loop closure against historical nodes at least 10 steps prior
            if (nodes.size >= 12 && (timestampMs - lastClosureMs) > 6000L && totalB > 5f) {
                var bestMatch: SlamPathNode? = null
                var bestMagDiff = Float.MAX_VALUE
                for (i in 0 until nodes.size - 10) {
                    val past = nodes[i]
                    val spatialDist = sqrt((posX - past.xMeters) * (posX - past.xMeters) + (posY - past.yMeters) * (posY - past.yMeters))
                    val magDiff = abs(totalB - past.totalB) +
                        0.5f * sqrt((magX - past.magX) * (magX - past.magX) + (magY - past.magY) * (magY - past.magY))
                    if (spatialDist < 4.5f && magDiff < 3.2f && magDiff < bestMagDiff) {
                        bestMagDiff = magDiff
                        bestMatch = past
                    }
                }
                if (bestMatch != null) {
                    loopClosures++
                    lastClosureMs = timestampMs
                    closureDist = sqrt(
                        (posX - bestMatch.xMeters) * (posX - bestMatch.xMeters) +
                            (posY - bestMatch.yMeters) * (posY - bestMatch.yMeters)
                    )
                }
            }

            nodes.add(newNode)
            if (nodes.size > 240) nodes.removeAt(0)
        }

        val span = if (nodes.size >= 2) {
            val minX = nodes.minOf { it.xMeters }; val maxX = nodes.maxOf { it.xMeters }
            val minY = nodes.minOf { it.yMeters }; val maxY = nodes.maxOf { it.yMeters }
            sqrt((maxX - minX) * (maxX - minX) + (maxY - minY) * (maxY - minY))
        } else 0f

        _state.value = InertialSlamState(
            trajectory = nodes.toList(),
            isZuptStance = isStance,
            zuptStanceCount = stanceCount,
            loopClosuresDetected = loopClosures,
            lastClosureDistanceM = closureDist,
            pathSpanMeters = span
        )
    }
}
