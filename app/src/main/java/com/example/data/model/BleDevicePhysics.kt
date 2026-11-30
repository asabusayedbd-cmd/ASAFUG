package com.example.data.model

import kotlin.math.pow
import kotlin.math.sqrt

enum class DeviceCategory(val labelBn: String, val labelEn: String, val badgeColorHex: Long) {
    BLE("BLE", "BLE", 0xFF00F0FF),
    CLASSIC_BT("ব্লুটুথ", "Classic BT", 0xFF00FF88),
    WIFI("ওয়াই-ফাই", "Wi-Fi", 0xFFFFB703),
    WIFI_RTT("Wi-Fi RTT", "Wi-Fi RTT", 0xFFFF9E00),
    LAN_NSD("নেটওয়ার্ক/টিভি", "LAN/mDNS", 0xFFD946EF),
    CELL_TOWER("সেল টাওয়ার", "Cell Tower", 0xFFFF2A6D)
}

data class BleDevicePhysics(
    val address: String,
    val name: String,
    val transportType: String = "BLE",
    val category: DeviceCategory = DeviceCategory.BLE,
    val frequencyMhz: Float = 2440f,
    val channelInfo: String = "",
    val manufacturerOrSpec: String = "",
    val ipAddress: String = "",
    val hasSignalMetrics: Boolean = true,
    val rawRssi: Int,
    val filteredRssi: Float,
    val txPower: Int = -59,
    val pathLossExponent: Float = 2.6f,
    val estimatedDistanceMeters: Float,
    val minDistanceMeters: Float,
    val maxDistanceMeters: Float,
    val sphericalWaveAreaM2: Float,
    val circularFootprintAreaM2: Float,
    val uncertaintyRingAreaM2: Float,
    val spatialVolumeM3: Float,
    val powerFluxDensityUwM2: Float,
    val electricFieldMvM: Float,
    val fresnelZoneRadiusMeters: Float,
    val fsplDb: Float,
    val rawBearingDegrees: Float? = null,
    val isBearingCalibrated: Boolean = false,
    val lastSeenTimestampMs: Long = System.currentTimeMillis(),
    val rssiHistory: List<Float> = emptyList(),
    val vendorOuiName: String = "",
    val bleCompanyId: Int? = null,
    val bleFingerprint: String = "",
    val serviceUuidsHex: List<String> = emptyList(),
    val wifiCapabilities: String = "",
    val openDroneIdSummary: String = ""
) {
    val proximityZone: ProximityZone
        get() = when {
            !hasSignalMetrics -> ProximityZone.LAN_LOCAL
            estimatedDistanceMeters < 1.0f -> ProximityZone.IMMEDIATE
            estimatedDistanceMeters < 4.0f -> ProximityZone.NEAR
            estimatedDistanceMeters < 10.0f -> ProximityZone.MID
            else -> ProximityZone.FAR
        }

    val signalStabilityPercent: Float
        get() {
            if (!hasSignalMetrics || rssiHistory.size < 2) return 0f
            val mean = rssiHistory.average().toFloat()
            val variance = rssiHistory.map { (it - mean).pow(2) }.average().toFloat()
            val std = sqrt(variance)
            return (100f - (std * 6f)).coerceIn(10f, 99f)
        }
}

enum class ProximityZone(val labelBn: String, val labelEn: String, val colorHex: Long) {
    IMMEDIATE("অতি নিকটবর্তী (<১ মি)", "Immediate (<1m)", 0xFF00FF88),
    NEAR("কাছাকাছি (১-৪ মি)", "Near Field (1-4m)", 0xFF00F0FF),
    MID("মধ্যম দূরত্ব (৪-১০ মি)", "Mid Range (4-10m)", 0xFFFFB703),
    FAR("দূরবর্তী (>১০ মি)", "Perimeter (>10m)", 0xFFFF2A6D),
    LAN_LOCAL("একই ল্যান নেটওয়ার্ক", "Same Local Network", 0xFFD946EF)
}

data class RfEnvironmentConfig(
    val pathLossExponent: Float = 2.6f,
    val referenceTxPower: Int = -59,
    val frequencyGhz: Float = 2.44f,
    val radarMaxRangeMeters: Float = 20f
)
