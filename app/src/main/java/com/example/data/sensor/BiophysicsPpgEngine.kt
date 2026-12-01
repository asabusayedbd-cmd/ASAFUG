package com.example.data.sensor

import kotlin.math.abs
import kotlin.math.sqrt

data class PpgBiophysicsState(
    val isFingerDetected: Boolean = false,
    val heartRateBpm: Int = 0,
    val lastIbiMs: Int = 0,
    val rmssdMs: Float = 0f,
    val sdnnMs: Float = 0f,
    val pnn50Pct: Float = 0f,
    val sampleCount: Int = 0,
    val waveformNormalized: List<Float> = emptyList(),
    val qualityLabelEn: String = "Place fingertip over rear camera + flash",
    val qualityLabelBn: String = "আঙুলের ডগা পেছনের ক্যামেরা ও ফ্ল্যাশে রাখুন"
)

/**
 * Pure-Kotlin CameraX Optical Photoplethysmography (PPG) & Heart Rate Variability (HRV) Engine.
 * Tracks fingertip red-channel absorption pulses at ~30 fps, applies DC removal + moving average bandpass,
 * detects systolic peaks, and computes clinical research HRV metrics (RMSSD, SDNN, pNN50).
 */
class BiophysicsPpgEngine {

    data class PpgSample(val tMs: Long, val redValue: Double)

    private val rawSamples = ArrayList<PpgSample>(320)
    private val ibiHistoryMs = ArrayList<Double>(32)

    fun reset() {
        rawSamples.clear()
        ibiHistoryMs.clear()
    }

    fun pushRgbFrame(
        rMean: Float,
        gMean: Float,
        bMean: Float,
        timestampMs: Long = System.currentTimeMillis()
    ): PpgBiophysicsState {
        // Fingertip covering flash produces strong red saturation over green/blue
        val fingerPresent = rMean >= 115f && (rMean > gMean * 1.35f || rMean > bMean * 1.45f)
        if (!fingerPresent) {
            if (rawSamples.isNotEmpty()) rawSamples.clear()
            if (ibiHistoryMs.isNotEmpty()) ibiHistoryMs.clear()
            return PpgBiophysicsState(
                isFingerDetected = false,
                qualityLabelEn = "No finger contact (Red=${rMean.toInt()}). Press gently on camera.",
                qualityLabelBn = "আঙুলের সংস্পর্শ নেই (Red=${rMean.toInt()})। ক্যামেরায় হালকা চাপ দিন।"
            )
        }

        rawSamples.add(PpgSample(timestampMs, rMean.toDouble()))
        if (rawSamples.size > 240) {
            rawSamples.removeAt(0)
        }

        return computeMetricsFromBuffer(rawSamples, ibiHistoryMs)
    }

    companion object {
        fun computeMetricsFromBuffer(
            samples: List<PpgSample>,
            ibiAccumulator: MutableList<Double>? = null
        ): PpgBiophysicsState {
            if (samples.size < 35) {
                return PpgBiophysicsState(
                    isFingerDetected = true,
                    sampleCount = samples.size,
                    qualityLabelEn = "Stabilizing optical pulse (${samples.size}/35)...",
                    qualityLabelBn = "অপটিক্যাল পালস স্থির হচ্ছে (${samples.size}/35)..."
                )
            }

            // 1. Sliding bandpass: subtract 15-sample local mean and smooth over 3 samples
            val n = samples.size
            val ac = DoubleArray(n)
            for (i in 0 until n) {
                val lo = maxOf(0, i - 7)
                val hi = minOf(n - 1, i + 7)
                var sum = 0.0
                for (k in lo..hi) sum += samples[k].redValue
                val localMean = sum / (hi - lo + 1)
                ac[i] = samples[i].redValue - localMean
            }
            val smooth = DoubleArray(n)
            for (i in 0 until n) {
                val p0 = ac[maxOf(0, i - 1)]
                val p1 = ac[i]
                val p2 = ac[minOf(n - 1, i + 1)]
                smooth[i] = (p0 + 2.0 * p1 + p2) / 4.0
            }

            // Normalize recent 72 frames for waveform graph
            val waveSlice = smooth.takeLast(minOf(72, n))
            val minW = waveSlice.minOrNull() ?: 0.0
            val maxW = waveSlice.maxOrNull() ?: 1.0
            val span = (maxW - minW).coerceAtLeast(1e-4)
            val normWave = waveSlice.map { ((it - minW) / span).toFloat().coerceIn(0f, 1f) }

            // 2. Adaptive peak detection with refractory period >= 320 ms (~187 BPM max)
            val std = sqrt(smooth.map { it * it }.average()).coerceAtLeast(1e-4)
            val threshold = std * 0.45
            val peakTimes = ArrayList<Long>()
            var lastPeakMs = 0L

            for (i in 2 until n - 2) {
                val v = smooth[i]
                if (v > threshold && v >= smooth[i - 1] && v >= smooth[i + 1] && v >= smooth[i - 2] && v >= smooth[i + 2]) {
                    val t = samples[i].tMs
                    if (lastPeakMs == 0L || (t - lastPeakMs) >= 320L) {
                        peakTimes.add(t)
                        lastPeakMs = t
                    }
                }
            }

            val ibis = ArrayList<Double>()
            for (i in 1 until peakTimes.size) {
                val dt = (peakTimes[i] - peakTimes[i - 1]).toDouble()
                if (dt in 320.0..1600.0) { // 37..187 BPM physiological range
                    ibis.add(dt)
                }
            }

            if (ibiAccumulator != null && ibis.isNotEmpty()) {
                ibiAccumulator.clear()
                ibiAccumulator.addAll(ibis.takeLast(24))
            }

            if (ibis.size < 2) {
                return PpgBiophysicsState(
                    isFingerDetected = true,
                    sampleCount = n,
                    waveformNormalized = normWave,
                    qualityLabelEn = "Tracking pulse waves...",
                    qualityLabelBn = "হৃদস্পন্দন তরঙ্গ শনাক্ত হচ্ছে..."
                )
            }

            val meanIbi = ibis.average()
            val bpm = (60_000.0 / meanIbi).toInt().coerceIn(38, 195)
            val sdnn = sqrt(ibis.map { (it - meanIbi) * (it - meanIbi) }.average()).toFloat()

            var diffSqSum = 0.0
            var nn50 = 0
            for (i in 1 until ibis.size) {
                val d = abs(ibis[i] - ibis[i - 1])
                diffSqSum += d * d
                if (d > 50.0) nn50++
            }
            val rmssd = sqrt(diffSqSum / (ibis.size - 1).coerceAtLeast(1)).toFloat()
            val pnn50 = (nn50 * 100f) / (ibis.size - 1).coerceAtLeast(1)

            return PpgBiophysicsState(
                isFingerDetected = true,
                heartRateBpm = bpm,
                lastIbiMs = ibis.last().toInt(),
                rmssdMs = rmssd,
                sdnnMs = sdnn,
                pnn50Pct = pnn50,
                sampleCount = n,
                waveformNormalized = normWave,
                qualityLabelEn = "Optical Pulse Locked (${ibis.size} beats)",
                qualityLabelBn = "অপটিক্যাল পালস লকড (${ibis.size} বিট)"
            )
        }

        /**
         * Pure-function unit test helper that passes synthetic timestamps and red intensities.
         */
        fun analyzeSyntheticRedSeries(timestampsMs: LongArray, redValues: FloatArray): PpgBiophysicsState {
            val n = minOf(timestampsMs.size, redValues.size)
            val list = (0 until n).map { PpgSample(timestampsMs[it], redValues[it].toDouble()) }
            return computeMetricsFromBuffer(list, null)
        }
    }
}
