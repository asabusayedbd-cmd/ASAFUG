package com.example.data.spectrum

import android.content.Context
import com.example.data.model.BleDevicePhysics
import com.example.data.model.DeviceCategory
import com.example.data.security.CctvLanNode
import com.example.data.security.OuiCategory
import com.example.data.security.OuiVendorDatabase
import com.example.data.security.RfAuditEngine
import com.example.data.security.StalkerFollowAlert

data class ClassifiedThreatItem(
    val id: String,
    val name: String,
    val category: String, // "CAMERA", "DRONE_RF", "BLE_TRACKER", "EVIL_TWIN_WIFI", "CELL_ANOMALY"
    val address: String,
    val rssi: Float,
    val distanceMeters: Float,
    val frequencyMhz: Float,
    val threatLevel: String, // "HIGH", "MEDIUM", "LOW"
    val details: String
)

/**
 * Real-Hardware Tactical Counter-Surveillance & Threat Classifier (Zero Simulated Data).
 * Combines:
 *  - Real IEEE OUI hardware vendor matching (Hikvision, Dahua, Axis, ESP32-CAM, DJI, Autel, Parrot)
 *  - Real ASTM F3411 / OpenDroneID BLE service frames (0xFFFA)
 *  - Real BLE tracker payload identification (Find My/AirTag, SmartTag, Tile, Google FMD)
 *  - Real ONVIF / RTSP / CCTV LAN probe confirmations
 *  - Real Anti-Stalker GPS-displacement follow alerts
 *  - Real Evil-Twin Wi-Fi & 2G Cellular downgrade audits
 */
class TacticalSecurityScanner(@Suppress("unused") private val context: Context) {

    fun scanTacticalThreats(
        currentDevices: List<BleDevicePhysics>,
        cctvNodes: List<CctvLanNode> = emptyList(),
        followAlerts: List<StalkerFollowAlert> = emptyList()
    ): List<ClassifiedThreatItem> {
        val list = mutableListOf<ClassifiedThreatItem>()

        // 1. Confirmed ONVIF / RTSP / NVR CCTV Nodes from active LAN scan
        for (cam in cctvNodes) {
            if (!cam.isConfirmedCamera && cam.confidenceScore < 45) continue
            val portsText = if (cam.openCameraPorts.isNotEmpty()) {
                "Ports: ${cam.openCameraPorts.joinToString(",")}"
            } else "UDP Discovery"
            val vendor = cam.vendorName.ifBlank { "IP Camera / NVR" }
            list.add(
                ClassifiedThreatItem(
                    id = "CCTV:${cam.ipAddress}",
                    name = "$vendor (${cam.ipAddress})",
                    category = "CAMERA",
                    address = cam.macAddress.ifBlank { cam.ipAddress },
                    rssi = 0f,
                    distanceMeters = 0f,
                    frequencyMhz = 0f,
                    threatLevel = if (cam.confidenceScore >= 70) "HIGH" else "MEDIUM",
                    details = "${cam.protocolSummary} • $portsText${if (cam.bannerInfo.isNotBlank()) " • ${cam.bannerInfo}" else ""}"
                )
            )
        }

        // 2. Active Stalker Follow Alerts (rotating-MAC tracker moving with user across GPS checkpoints)
        for (alert in followAlerts) {
            list.add(
                ClassifiedThreatItem(
                    id = "STALKER:${alert.fingerprintKey}",
                    name = "FOLLOW ALERT: ${alert.displayName}",
                    category = "BLE_TRACKER",
                    address = alert.latestAddress,
                    rssi = alert.latestRssi,
                    distanceMeters = 0f,
                    frequencyMhz = 2440f,
                    threatLevel = "HIGH",
                    details = "${alert.trackerType} followed %.0fm across %d GPS checkpoints (Score %d%%)".format(
                        alert.followDistanceMeters,
                        alert.checkpointCount,
                        alert.followScorePercent
                    )
                )
            )
        }

        // 3. Real RF Spectrum Forensics (BLE + Wi-Fi + LAN + Cell)
        for (dev in currentDevices) {
            val nameLower = dev.name.lowercase()
            val mfgLower = dev.manufacturerOrSpec.lowercase()
            val ouiMatch = OuiVendorDatabase.lookupMac(dev.address)

            val isOpenDroneId = dev.openDroneIdSummary.isNotBlank() ||
                dev.serviceUuidsHex.any { it.contains("FFFA") }

            val isCameraOui = ouiMatch?.category == OuiCategory.CAMERA_CCTV
            val isIotCamOui = ouiMatch?.category == OuiCategory.IOT_MCU
            val isCamera = isCameraOui ||
                nameLower.contains("ipcam") || nameLower.contains("hikvision") ||
                nameLower.contains("dahua") || nameLower.contains("rtsp") ||
                nameLower.contains("onvif") || nameLower.contains("esp32-cam") ||
                nameLower.contains("reolink") || nameLower.contains("ezviz") ||
                nameLower.contains("tapo") || nameLower.contains("yi-cam") ||
                (isIotCamOui && (nameLower.contains("cam") || nameLower.contains("stream"))) ||
                mfgLower.contains("hikvision") || mfgLower.contains("dahua")

            val isDrone = isOpenDroneId ||
                ouiMatch?.category == OuiCategory.DRONE_UAV ||
                nameLower.contains("drone") || nameLower.contains("uav") ||
                nameLower.contains("dji-") || nameLower.contains("mavic") ||
                nameLower.contains("autel") || nameLower.contains("skydio") ||
                nameLower.contains("parrot")

            val isTracker = mfgLower.contains("airtag") || mfgLower.contains("find my") ||
                mfgLower.contains("smarttag") || mfgLower.contains("tile tracker") ||
                mfgLower.contains("fmd") ||
                nameLower.contains("airtag") || nameLower.contains("smarttag") ||
                nameLower.contains("tile")

            if (!isCamera && !isDrone && !isTracker) continue

            val category = when {
                isDrone -> "DRONE_RF"
                isCamera -> "CAMERA"
                else -> "BLE_TRACKER"
            }

            val threatLevel = when {
                isOpenDroneId -> "HIGH"
                isDrone && dev.estimatedDistanceMeters < 35f -> "HIGH"
                isCamera && (isCameraOui || dev.estimatedDistanceMeters < 10f) -> "HIGH"
                isTracker && dev.estimatedDistanceMeters < 5f -> "HIGH"
                else -> "MEDIUM"
            }

            val detail = when (category) {
                "DRONE_RF" -> if (dev.openDroneIdSummary.isNotBlank()) {
                    "ASTM F3411 Remote ID: ${dev.openDroneIdSummary}"
                } else {
                    "UAV RF telemetry/OUI signature (${ouiMatch?.vendorName ?: dev.transportType})"
                }
                "CAMERA" -> "Hardware OUI / Stream signature matched (${ouiMatch?.vendorName ?: dev.manufacturerOrSpec.ifBlank { dev.transportType }})"
                else -> "Tracker payload signature (${dev.manufacturerOrSpec.ifBlank { "BLE Tag" }})"
            }

            list.add(
                ClassifiedThreatItem(
                    id = "${category}:${dev.address}",
                    name = dev.name,
                    category = category,
                    address = dev.address,
                    rssi = dev.filteredRssi,
                    distanceMeters = dev.estimatedDistanceMeters,
                    frequencyMhz = dev.frequencyMhz,
                    threatLevel = threatLevel,
                    details = detail
                )
            )
        }

        // 4. Real Wi-Fi Evil-Twin & Cellular 2G Downgrade Audits
        for (audit in RfAuditEngine.auditSpectrum(currentDevices)) {
            list.add(
                ClassifiedThreatItem(
                    id = audit.id,
                    name = audit.title,
                    category = audit.category,
                    address = audit.id,
                    rssi = audit.rssi,
                    distanceMeters = audit.distanceMeters,
                    frequencyMhz = audit.frequencyMhz,
                    threatLevel = audit.severity,
                    details = audit.detail
                )
            )
        }

        return list.distinctBy { it.id }.sortedWith(
            compareBy<ClassifiedThreatItem> {
                when (it.threatLevel) {
                    "HIGH" -> 0
                    "MEDIUM" -> 1
                    else -> 2
                }
            }.thenBy { if (it.distanceMeters > 0f) it.distanceMeters else Float.MAX_VALUE }
        )
    }
}
