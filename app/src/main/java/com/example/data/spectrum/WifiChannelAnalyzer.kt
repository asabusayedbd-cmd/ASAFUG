package com.example.data.spectrum

import com.example.data.model.BleDevicePhysics
import com.example.data.model.DeviceCategory

data class WifiChannelScore(
    val channel: Int,
    val bandLabel: String,
    val apCount: Int,
    val strongestRssiDbm: Int,
    val congestionScore: Int // 0 (clean) .. 100 (heavily congested)
)

data class WifiSpectrumAudit(
    val totalWifiAps: Int,
    val count24Ghz: Int,
    val count5Ghz: Int,
    val best24GhzChannel: Int?,
    val best5GhzChannel: Int?,
    val channelScores: List<WifiChannelScore>
)

/**
 * Deterministic 2.4 GHz & 5 GHz Wi-Fi Channel Congestion & Overlap Analyzer.
 * Evaluates actual scanned AP frequencies and RSSI levels to identify clean RF channels.
 */
object WifiChannelAnalyzer {

    fun frequencyToChannel(freqMhz: Int): Int? = when {
        freqMhz == 2484 -> 14
        freqMhz in 2412..2472 -> ((freqMhz - 2412) / 5) + 1
        freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
        else -> null
    }

    fun analyze(devices: List<BleDevicePhysics>): WifiSpectrumAudit {
        val aps = devices.filter {
            (it.category == DeviceCategory.WIFI || it.category == DeviceCategory.WIFI_RTT) &&
                it.frequencyMhz > 2000f
        }

        val ch24List = listOf(1, 6, 11)
        val ch5List = listOf(36, 40, 44, 48, 149, 153, 157, 161)

        val scores = mutableListOf<WifiChannelScore>()

        for (targetCh in ch24List) {
            var load = 0
            var directCount = 0
            var maxRssi = -100
            for (ap in aps) {
                val apCh = frequencyToChannel(ap.frequencyMhz.toInt()) ?: continue
                if (apCh in 1..14) {
                    val delta = kotlin.math.abs(apCh - targetCh)
                    if (delta == 0) directCount++
                    if (delta <= 3) {
                        val overlapWeight = 1.0 - (delta * 0.25)
                        val rssiStrength = (ap.rawRssi + 100).coerceIn(5, 70)
                        load += (rssiStrength * overlapWeight * 0.45).toInt()
                        if (ap.rawRssi > maxRssi) maxRssi = ap.rawRssi
                    }
                }
            }
            scores.add(
                WifiChannelScore(
                    channel = targetCh,
                    bandLabel = "2.4G",
                    apCount = directCount,
                    strongestRssiDbm = maxRssi,
                    congestionScore = load.coerceIn(0, 100)
                )
            )
        }

        for (targetCh in ch5List) {
            var load = 0
            var directCount = 0
            var maxRssi = -100
            for (ap in aps) {
                val apCh = frequencyToChannel(ap.frequencyMhz.toInt()) ?: continue
                if (apCh == targetCh) {
                    directCount++
                    val rssiStrength = (ap.rawRssi + 100).coerceIn(5, 70)
                    load += (rssiStrength * 0.45).toInt()
                    if (ap.rawRssi > maxRssi) maxRssi = ap.rawRssi
                }
            }
            scores.add(
                WifiChannelScore(
                    channel = targetCh,
                    bandLabel = "5G",
                    apCount = directCount,
                    strongestRssiDbm = maxRssi,
                    congestionScore = load.coerceIn(0, 100)
                )
            )
        }

        val count24 = aps.count { it.frequencyMhz in 2400f..2500f }
        val count5 = aps.count { it.frequencyMhz in 5000f..5900f }
        val best24 = scores.filter { it.bandLabel == "2.4G" }.minByOrNull { it.congestionScore }?.channel
        val best5 = scores.filter { it.bandLabel == "5G" }.minByOrNull { it.congestionScore }?.channel

        return WifiSpectrumAudit(
            totalWifiAps = aps.size,
            count24Ghz = count24,
            count5Ghz = count5,
            best24GhzChannel = best24,
            best5GhzChannel = best5,
            channelScores = scores
        )
    }
}
