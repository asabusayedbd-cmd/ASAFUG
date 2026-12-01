package com.example.data.science

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sqrt

data class GnssMetrologyState(
    val sampleCount: Int = 0,
    val fractionalFreqPpb: Double = 0.0,
    val clockDriftNsPerSec: Double = 0.0,
    val allanDev1s: Double? = null,
    val allanDev4s: Double? = null,
    val allanDev16s: Double? = null,
    val noiseRegimeLabel: String = "COLLECTING",
    val dualFreqL1L5Pairs: Int = 0,
    val relativeStecTecu: Double = 0.0,
    val stecRateTecuPerSec: Double = 0.0,
    val ionoAnomalyDetected: Boolean = false
)

data class DualBandCarrierSample(
    val key: String, // e.g. "GPS:12" or "GAL:05"
    val freqHz: Double,
    val adrMeters: Double,
    val pseudorangeMeters: Double
)

/**
 * Pure-Kotlin Offline Frontier Metrology Engine:
 * 1. Computes Overlapping Two-Sample Allan Deviation sigma_y(tau) from raw GNSS atomic-clock vs TCXO drift.
 * 2. Solves geometry-free dispersive ionospheric plasma STEC from dual-band L1 (1575.42 MHz) - L5 (1176.45 MHz) carrier phases.
 */
class GnssFrontierMetrology {

    private val freqHistoryY = ArrayList<Double>(512)
    private var prevDualStecMean: Double? = null
    private var prevDualTimestampMs: Long = 0L

    private val _state = MutableStateFlow(GnssMetrologyState())
    val state: StateFlow<GnssMetrologyState> = _state.asStateFlow()

    fun reset() {
        freqHistoryY.clear()
        prevDualStecMean = null
        prevDualTimestampMs = 0L
        _state.value = GnssMetrologyState()
    }

    fun recordEpoch(
        clockDriftNsPerSec: Double?,
        dualSamples: List<DualBandCarrierSample>,
        timestampMs: Long = System.currentTimeMillis()
    ): GnssMetrologyState {
        // 1. Fractional frequency y = (df/f) = -drift_ns_per_s * 1e-9
        if (clockDriftNsPerSec != null && !clockDriftNsPerSec.isNaN() && !clockDriftNsPerSec.isInfinite()) {
            val y = clockDriftNsPerSec * 1e-9
            freqHistoryY.add(y)
            if (freqHistoryY.size > 512) freqHistoryY.removeAt(0)
        }

        val yLatest = freqHistoryY.lastOrNull() ?: 0.0
        val adev1 = computeAllanDeviation(freqHistoryY, m = 1)
        val adev4 = computeAllanDeviation(freqHistoryY, m = 4)
        val adev16 = computeAllanDeviation(freqHistoryY, m = 16)

        val regime = classifyNoiseRegime(adev1, adev4, adev16)

        // 2. Geometry-Free L1 - L5 Dispersive Ionospheric STEC
        val iono = solveGeometryFreeL1L5Stec(dualSamples)
        var rateTecuPerSec = _state.value.stecRateTecuPerSec
        var anomaly = false

        if (iono.matchedPairs > 0) {
            val prev = prevDualStecMean
            if (prev != null && prevDualTimestampMs > 0L && timestampMs > prevDualTimestampMs) {
                val dtSec = (timestampMs - prevDualTimestampMs) / 1000.0
                if (dtSec > 0.1) {
                    rateTecuPerSec = (iono.meanStecTecu - prev) / dtSec
                    anomaly = abs(rateTecuPerSec) > 0.25 // Sudden TID / Flare disturbance threshold
                }
            }
            prevDualStecMean = iono.meanStecTecu
            prevDualTimestampMs = timestampMs
        }

        val updated = GnssMetrologyState(
            sampleCount = freqHistoryY.size,
            fractionalFreqPpb = yLatest * 1e9,
            clockDriftNsPerSec = clockDriftNsPerSec ?: 0.0,
            allanDev1s = adev1,
            allanDev4s = adev4,
            allanDev16s = adev16,
            noiseRegimeLabel = regime,
            dualFreqL1L5Pairs = iono.matchedPairs,
            relativeStecTecu = iono.meanStecTecu,
            stecRateTecuPerSec = rateTecuPerSec,
            ionoAnomalyDetected = anomaly
        )
        _state.value = updated
        return updated
    }

    data class IonoSolution(val matchedPairs: Int, val meanStecTecu: Double)

    companion object {
        private const val L1_HZ = 1_575_420_000.0
        private const val L5_HZ = 1_176_450_000.0
        // TECU scale factor: 1 TECU = 1e16 electrons/m^2, I = 40.3 * STEC / f^2
        private const val STEC_SCALE_TECU_PER_METER =
            (L1_HZ * L1_HZ * L5_HZ * L5_HZ) / (40.3e16 * (L1_HZ * L1_HZ - L5_HZ * L5_HZ))

        /**
         * Overlapping Allan Deviation sigma_y(tau = m * tau0) from fractional frequency series y_i.
         */
        fun computeAllanDeviation(seriesY: List<Double>, m: Int): Double? {
            if (m < 1 || seriesY.size < 2 * m + 1) return null
            val blockMeans = ArrayList<Double>(seriesY.size - m + 1)
            var windowSum = 0.0
            for (i in seriesY.indices) {
                windowSum += seriesY[i]
                if (i >= m) windowSum -= seriesY[i - m]
                if (i >= m - 1) {
                    blockMeans.add(windowSum / m.toDouble())
                }
            }
            // Non-adjacent step by m so blocks represent disjoint intervals of duration tau = m * tau0
            var sqSum = 0.0
            var count = 0
            for (i in 0 until (blockMeans.size - m)) {
                val diff = blockMeans[i + m] - blockMeans[i]
                sqSum += diff * diff
                count++
            }
            if (count <= 0) return null
            return sqrt(sqSum / (2.0 * count))
        }

        fun classifyNoiseRegime(a1: Double?, a4: Double?, a16: Double?): String {
            if (a1 == null || a4 == null || a1 == 0.0) return "COLLECTING"
            val ratio = a4 / a1
            return when {
                ratio < 0.4 -> "WHITE_PM (τ⁻¹)"
                ratio < 0.72 -> "WHITE_FM (τ⁻¹/²)"
                ratio <= 1.25 -> "FLICKER_FLOOR (τ⁰)"
                a16 != null && a16 > a4 * 1.3 -> "THERMAL_RW (τ⁺¹/²)"
                else -> "DRIFT_DOMINATED"
            }
        }

        /**
         * Matches L1 & L5 carrier-phase measurements from the same satellite SVID and extracts
         * relative Slant Total Electron Content (STEC in TECU, modulo integer phase ambiguity).
         */
        fun solveGeometryFreeL1L5Stec(samples: List<DualBandCarrierSample>): IonoSolution {
            if (samples.isEmpty()) return IonoSolution(0, 0.0)
            val grouped = samples.groupBy { it.key }
            var matched = 0
            var stecSum = 0.0

            for ((_, bands) in grouped) {
                val l1 = bands.firstOrNull { it.freqHz in 1.55e9..1.61e9 }
                val l5 = bands.firstOrNull { it.freqHz in 1.15e9..1.21e9 }
                if (l1 != null && l5 != null) {
                    val phiDiffMeters = if (l1.adrMeters != 0.0 && l5.adrMeters != 0.0) {
                        l1.adrMeters - l5.adrMeters
                    } else {
                        l5.pseudorangeMeters - l1.pseudorangeMeters
                    }
                    // Modulo fractional phase wrap if large offset; keeps relative delta-STEC clean
                    val stec = (phiDiffMeters * STEC_SCALE_TECU_PER_METER)
                    if (!stec.isNaN() && !stec.isInfinite()) {
                        stecSum += stec
                        matched++
                    }
                }
            }
            return if (matched > 0) IonoSolution(matched, stecSum / matched) else IonoSolution(0, 0.0)
        }
    }
}
