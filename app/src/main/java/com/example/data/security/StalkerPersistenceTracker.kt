package com.example.data.security

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class StalkerFollowAlert(
    val fingerprintKey: String,
    val displayName: String,
    val latestAddress: String,
    val trackerType: String,
    val checkpointCount: Int,
    val followDistanceMeters: Float,
    val followDurationMin: Float,
    val followScorePercent: Int,
    val latestRssi: Float
)

private data class TrackerBreadcrumb(
    val lat: Double,
    val lon: Double,
    val timestampMs: Long
)

private data class TrackedFingerprintRecord(
    val fingerprintKey: String,
    var displayName: String,
    var latestAddress: String,
    var trackerType: String,
    var latestRssi: Float,
    val firstSeenMs: Long,
    var lastSeenMs: Long,
    val checkpoints: MutableList<TrackerBreadcrumb> = mutableListOf()
)

/**
 * Real Anti-Stalker & Rotating-MAC Follow Tracker.
 * Correlates BLE tracker payload fingerprints across real GPS displacement checkpoints
 * to detect devices physically moving with the user.
 */
class StalkerPersistenceTracker {

    private val trackedRecords = ConcurrentHashMap<String, TrackedFingerprintRecord>()

    fun observe(
        fingerprintKey: String,
        displayName: String,
        address: String,
        trackerType: String,
        rssi: Float,
        hasGpsFix: Boolean,
        lat: Double,
        lon: Double,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (fingerprintKey.isBlank()) return
        val record = trackedRecords.getOrPut(fingerprintKey) {
            TrackedFingerprintRecord(
                fingerprintKey = fingerprintKey,
                displayName = displayName,
                latestAddress = address,
                trackerType = trackerType,
                latestRssi = rssi,
                firstSeenMs = nowMs,
                lastSeenMs = nowMs
            )
        }
        record.displayName = displayName
        record.latestAddress = address
        record.trackerType = trackerType
        record.latestRssi = rssi
        record.lastSeenMs = nowMs

        if (hasGpsFix && lat != 0.0 && lon != 0.0) {
            val lastCp = record.checkpoints.lastOrNull()
            if (lastCp == null) {
                record.checkpoints.add(TrackerBreadcrumb(lat, lon, nowMs))
            } else {
                val movedM = haversineMeters(lastCp.lat, lastCp.lon, lat, lon)
                if (movedM >= 45.0) {
                    record.checkpoints.add(TrackerBreadcrumb(lat, lon, nowMs))
                    if (record.checkpoints.size > 20) record.checkpoints.removeAt(0)
                }
            }
        }
    }

    fun getActiveFollowAlerts(nowMs: Long = System.currentTimeMillis()): List<StalkerFollowAlert> {
        val alerts = mutableListOf<StalkerFollowAlert>()
        val iterator = trackedRecords.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val rec = entry.value
            if (nowMs - rec.lastSeenMs > 20 * 60_000L) {
                iterator.remove()
                continue
            }
            if (rec.checkpoints.size >= 2) {
                val first = rec.checkpoints.first()
                val last = rec.checkpoints.last()
                val displacementM = haversineMeters(first.lat, first.lon, last.lat, last.lon).toFloat()
                val durMin = ((rec.lastSeenMs - rec.firstSeenMs) / 60_000f).coerceAtLeast(0f)

                if (displacementM >= 100f) {
                    val distScore = (displacementM / 500f * 50f).coerceIn(0f, 50f)
                    val cpScore = ((rec.checkpoints.size - 1) * 15f).coerceIn(0f, 35f)
                    val durScore = (durMin / 15f * 15f).coerceIn(0f, 15f)
                    val totalScore = (distScore + cpScore + durScore).toInt().coerceIn(25, 100)

                    alerts.add(
                        StalkerFollowAlert(
                            fingerprintKey = rec.fingerprintKey,
                            displayName = rec.displayName,
                            latestAddress = rec.latestAddress,
                            trackerType = rec.trackerType,
                            checkpointCount = rec.checkpoints.size,
                            followDistanceMeters = displacementM,
                            followDurationMin = durMin,
                            followScorePercent = totalScore,
                            latestRssi = rec.latestRssi
                        )
                    )
                }
            }
        }
        return alerts.sortedByDescending { it.followScorePercent }
    }

    companion object {
        fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return r * c
        }
    }
}
