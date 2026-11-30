package com.example.data.security

import com.example.data.model.BleDevicePhysics
import com.example.data.model.DeviceCategory

data class RfAuditAnomaly(
    val id: String,
    val category: String, // "EVIL_TWIN_WIFI" or "CELL_ANOMALY"
    val title: String,
    val detail: String,
    val severity: String, // "HIGH" or "MEDIUM"
    val frequencyMhz: Float,
    val rssi: Float,
    val distanceMeters: Float
)

/**
 * Real RF Security Auditor:
 *  1) Wi-Fi Evil-Twin / Security Downgrade Detector (same SSID across mismatched BSSID security modes e.g. WPA2/WPA3 vs Open)
 *  2) Cellular IMSI-Catcher / Downgrade Heuristic (unexpected 2G GSM carrier drop or abnormal macro cell signal)
 */
object RfAuditEngine {

    fun auditSpectrum(devices: List<BleDevicePhysics>): List<RfAuditAnomaly> {
        val anomalies = mutableListOf<RfAuditAnomaly>()

        // 1. Wi-Fi Evil-Twin / Open Spoof Audit
        val wifiBySsid = devices
            .filter { (it.category == DeviceCategory.WIFI || it.category == DeviceCategory.WIFI_RTT) && !it.name.startsWith("Hidden Wi-Fi") }
            .groupBy { it.name.trim() }

        for ((ssid, aps) in wifiBySsid) {
            if (aps.size >= 2) {
                val hasSecured = aps.any { it.wifiCapabilities.contains("WPA") || it.wifiCapabilities.contains("SAE") }
                val hasOpen = aps.any { it.wifiCapabilities == "Open" }
                if (hasSecured && hasOpen) {
                    val spoof = aps.first { it.wifiCapabilities == "Open" }
                    anomalies.add(
                        RfAuditAnomaly(
                            id = "EVILTWIN:${spoof.address}",
                            category = "EVIL_TWIN_WIFI",
                            title = "Evil-Twin AP Risk: $ssid",
                            detail = "Same SSID broadcasts both Encrypted and OPEN (${spoof.address}) modes.",
                            severity = "HIGH",
                            frequencyMhz = spoof.frequencyMhz,
                            rssi = spoof.filteredRssi,
                            distanceMeters = spoof.estimatedDistanceMeters
                        )
                    )
                }
            }
        }

        // 2. Cellular 2G GSM Downgrade / Rogue Base Station Indicator
        val cells = devices.filter { it.category == DeviceCategory.CELL_TOWER }
        val has4gOr5g = cells.any { it.transportType.contains("4G") || it.transportType.contains("5G") }
        val gsmCells = cells.filter { it.transportType.contains("2G") }
        for (gsm in gsmCells) {
            // Unusually strong 2G GSM (-65 dBm or stronger) while LTE/5G is present can indicate an active IMSI-catcher downgrade
            if (gsm.filteredRssi >= -65f || !has4gOr5g) {
                anomalies.add(
                    RfAuditAnomaly(
                        id = "CELLANOM:${gsm.address}",
                        category = "CELL_ANOMALY",
                        title = "2G GSM Downgrade Carrier (${gsm.address})",
                        detail = if (gsm.filteredRssi >= -65f) {
                            "Unusually strong unencrypted 2G GSM signal (${gsm.filteredRssi.toInt()} dBm) detected."
                        } else {
                            "Device only observes 2G GSM cellular radio (reduced ciphering protection)."
                        },
                        severity = if (gsm.filteredRssi >= -65f) "HIGH" else "MEDIUM",
                        frequencyMhz = gsm.frequencyMhz,
                        rssi = gsm.filteredRssi,
                        distanceMeters = gsm.estimatedDistanceMeters
                    )
                )
            }
        }

        return anomalies
    }
}
