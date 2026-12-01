package com.example.data.security

import com.example.data.model.BleDevicePhysics
import com.example.data.model.DeviceCategory
import com.example.data.model.EnvironmentalData
import com.example.data.model.KinematicsData
import kotlin.math.abs

data class CyberPhysicalForensicsState(
    val gnssIntegrityScorePct: Int = 100,
    val speedMismatchMps: Float = 0f,
    val altMismatchMeters: Float = 0f,
    val spoofRiskLabelEn: String = "Nominal / Physically Consistent",
    val spoofRiskLabelBn: String = "স্বাভাবিক / সেন্সর-সমঞ্জস",
    val isSpoofSuspected: Boolean = false,
    val wifiRssiVarianceDb2: Float = 0f,
    val trackedWifiAps: Int = 0,
    val motionPerturbationDetected: Boolean = false,
    val perturbationLabelEn: String = "Calm RF Field (Low RSSI Variance)",
    val perturbationLabelBn: String = "শান্ত RF ক্ষেত্র (কোনো নড়াচড়া নেই)"
)

/**
 * Pure-Kotlin Cyber-Physical Security & Forensics Engine:
 * 1) GNSS-vs-Inertial/Barometer Physical Cross-Check (detects GPS spoofing / impossible jumps / clamp anomalies)
 * 2) Ambient Wi-Fi AP RSSI Temporal Variance Analyzer (passive Fresnel human-motion / through-wall perturbation sensing)
 */
class CyberPhysicalForensicsEngine {

    private val apRssiWindow = LinkedHashMap<String, ArrayDeque<Float>>()

    fun evaluate(
        devices: List<BleDevicePhysics>,
        kin: KinematicsData,
        env: EnvironmentalData
    ): CyberPhysicalForensicsState {
        // 1. Update real Wi-Fi AP RSSI temporal windows (up to 16 observations per AP)
        val wifiDevices = devices.filter { it.category == DeviceCategory.WIFI && it.hasSignalMetrics }
        for (ap in wifiDevices) {
            val queue = apRssiWindow.getOrPut(ap.address) { ArrayDeque(16) }
            if (queue.isEmpty() || abs(queue.last() - ap.filteredRssi) >= 0.01f || queue.size < 6) {
                if (queue.size >= 16) queue.removeFirst()
                queue.addLast(ap.filteredRssi)
            }
        }
        // Keep map bounded
        if (apRssiWindow.size > 40) {
            val firstKey = apRssiWindow.keys.firstOrNull()
            if (firstKey != null) apRssiWindow.remove(firstKey)
        }

        val variances = apRssiWindow.values.filter { it.size >= 4 }.map { q ->
            val mean = q.average()
            q.map { (it - mean) * (it - mean) }.average().toFloat()
        }
        val meanVariance = if (variances.isNotEmpty()) variances.average().toFloat() else 0f
        val motionPerturbed = variances.isNotEmpty() && meanVariance >= 3.8f

        val (pertEn, pertBn) = when {
            variances.isEmpty() ->
                "Sampling nearby Wi-Fi AP frames..." to "Wi-Fi AP সিগন্যাল অস্থিরতা মাপা হচ্ছে..."
            meanVariance >= 8.0f ->
                "Strong Fresnel / Human Motion Perturbation" to "তীব্র ফ্রেনেল / আশপাশে চলমান বস্তু শনাক্ত"
            meanVariance >= 3.8f ->
                "Moderate Ambient RF Disturbance" to "মাঝারি RF তরঙ্গ বিচ্যুতি (নড়াচড়া সম্ভব)"
            else ->
                "Calm RF Field (Low RSSI Variance)" to "শান্ত RF ক্ষেত্র (পরিবেশ স্থিতিশীল)"
        }

        // 2. GNSS vs IMU/PDR & Baro physical consistency check
        var integrity = 100
        var speedMismatch = 0f
        var altMismatch = 0f

        if (kin.hasGpsFix) {
            speedMismatch = abs(kin.gpsSpeedMps - kin.pdrSpeedMps)
            // If GPS claims > 8 m/s while phone IMU shows total stillness (no linear acc, no gyro, no steps)
            if (kin.gpsSpeedMps > 8.0f && kin.linearAccMag < 0.25f && kin.angularVelocityMag < 0.1f && kin.pdrSpeedMps < 0.2f) {
                integrity -= 25
            }
            if (env.hasBarometer && env.barometricAltitudeMeters != 0f) {
                altMismatch = abs(kin.altitudeGpsMeters.toFloat() - env.barometricAltitudeMeters)
                if (altMismatch > 220f) integrity -= 20
            }
            if (kin.multipathCount > 4) integrity -= 15
            if (kin.gpsAccuracyMeters > 80f) integrity -= 15
        }
        if (env.hasMagnetometer && env.magneticAnomalyDetected) {
            integrity -= 10
        }
        integrity = integrity.coerceIn(0, 100)
        val spoofSuspected = integrity < 65

        val (spoofEn, spoofBn) = when {
            !kin.hasGpsFix ->
                "Awaiting GNSS Fix for Cross-Check" to "যাচাইয়ের জন্য GNSS লকের অপেক্ষায়"
            spoofSuspected ->
                "Anomaly: Kinematic/Altitude Divergence!" to "সতর্কতা: GPS ও সেন্সর ডেটায় অমিল!"
            integrity < 85 ->
                "Minor Multipath / Magnetic Perturbation" to "হালকা মাল্টিপাথ বা চৌম্বকীয় বিচ্যুতি"
            else ->
                "Verified: GNSS-IMU-Baro Consistent" to "যাচাইকৃত: GPS, IMU ও ব্যারোমিটার সমঞ্জস"
        }

        return CyberPhysicalForensicsState(
            gnssIntegrityScorePct = integrity,
            speedMismatchMps = speedMismatch,
            altMismatchMeters = altMismatch,
            spoofRiskLabelEn = spoofEn,
            spoofRiskLabelBn = spoofBn,
            isSpoofSuspected = spoofSuspected,
            wifiRssiVarianceDb2 = meanVariance,
            trackedWifiAps = wifiDevices.size,
            motionPerturbationDetected = motionPerturbed,
            perturbationLabelEn = pertEn,
            perturbationLabelBn = pertBn
        )
    }
}
