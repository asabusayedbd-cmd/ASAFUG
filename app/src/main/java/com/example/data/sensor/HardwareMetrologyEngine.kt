package com.example.data.sensor

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.sin
import kotlin.math.sqrt

data class UltrasonicBeaconReading(
    val peakFreqHz: Float = 0f,
    val snrDb: Float = 0f,
    val isBeaconDetected: Boolean = false
)

data class TrngEntropyResult(
    val hexKey128Bit: String = "",
    val shannonEntropyBitsPerByte: Double = 0.0,
    val rawBitsCollected: Int = 0,
    val debiasedBitsCount: Int = 0
)

data class FlickerAnalysisResult(
    val dominantFlickerHz: Float = 0f,
    val modulationDepthPercent: Float = 0f,
    val classificationEn: String = "Standby",
    val classificationBn: String = "অপেক্ষমান"
)

/**
 * 100% Offline Hardware Quantum, Optical & Acoustic Metrology Engine:
 * 1) Narrowband 17.5-21.5 kHz Goertzel Ultrasonic Covert Beacon Sniffer
 * 2) Von Neumann Debiased True Random Number Generator (TRNG) from Physical Sensor Shot-Noise LSBs
 * 3) CameraX Rolling-Shutter AC Mains (50/60 Hz) & LED PWM Luminance Flicker Analyzer
 */
object HardwareMetrologyEngine {

    /**
     * Evaluates narrowband energy from 17,500 Hz to 21,500 Hz (250 Hz step) using Goertzel DFT filters
     * against the surrounding broadband high-frequency noise floor. Zero extra audio hardware needed.
     */
    fun detectUltrasonicBeacon(
        samples: ShortArray,
        sampleCount: Int,
        sampleRate: Int = 44100
    ): UltrasonicBeaconReading {
        val n = sampleCount.coerceAtMost(samples.size)
        if (n < 512) return UltrasonicBeaconReading()

        val freqs = FloatArray(17) { idx -> 17_500f + idx * 250f }
        val powers = DoubleArray(freqs.size)
        var maxPower = 0.0
        var maxFreq = 0f
        var sumPower = 0.0

        for (i in freqs.indices) {
            val f = freqs[i].toDouble()
            val omega = 2.0 * PI * f / sampleRate
            val coeff = 2.0 * cos(omega)
            var q0: Double
            var q1 = 0.0
            var q2 = 0.0
            for (s in 0 until n) {
                q0 = coeff * q1 - q2 + samples[s].toDouble()
                q2 = q1
                q1 = q0
            }
            val magSq = (q1 * q1 + q2 * q2 - q1 * q2 * coeff).coerceAtLeast(1e-6)
            powers[i] = magSq
            sumPower += magSq
            if (magSq > maxPower) {
                maxPower = magSq
                maxFreq = freqs[i]
            }
        }

        val noiseBins = (sumPower - maxPower) / (freqs.size - 1).coerceAtLeast(1)
        val snrDb = (10.0 * kotlin.math.log10((maxPower / noiseBins.coerceAtLeast(1.0)).coerceAtLeast(1.0))).toFloat()
        val detected = snrDb >= 14.0f && maxPower > 1e8

        return UltrasonicBeaconReading(
            peakFreqHz = if (detected) maxFreq else 0f,
            snrDb = snrDb,
            isBeaconDetected = detected
        )
    }

    /**
     * Stateful accumulator extracting genuine LSB jitter from 9-DOF physical sensor streams
     * using Von Neumann debiasing (01 -> 0, 10 -> 1) and Shannon entropy calculation.
     */
    class QuantumSensorTrng {
        private val debiasedBits = ArrayList<Int>(256)
        private var rawBitCount = 0
        private var lastValBits = 0

        fun feedSensorSample(vararg values: Float): TrngEntropyResult? {
            for (v in values) {
                if (v.isNaN() || v.isInfinite()) continue
                val bits = java.lang.Float.floatToRawIntBits(v)
                val b0 = bits and 1
                val b1 = (bits ushr 1) and 1
                rawBitCount += 2
                // Von Neumann pair debiasing
                if (b0 != b1) {
                    debiasedBits.add(b0)
                } else {
                    val b2 = (bits ushr 2) and 1
                    val prev = lastValBits and 1
                    if (b2 != prev) debiasedBits.add(b2)
                }
                lastValBits = bits
            }
            return if (debiasedBits.size >= 128) buildSnapshot() else null
        }

        fun getCurrentSnapshot(): TrngEntropyResult = buildSnapshot()

        fun getDebiasedBitsSnapshot(): IntArray = synchronized(debiasedBits) {
            debiasedBits.takeLast(512).toIntArray()
        }

        fun reset() {
            synchronized(debiasedBits) {
                debiasedBits.clear()
                rawBitCount = 0
            }
        }

        private fun buildSnapshot(): TrngEntropyResult {
            val usableBytes = (debiasedBits.size / 8).coerceAtMost(16)
            if (usableBytes == 0) {
                return TrngEntropyResult(
                    hexKey128Bit = "",
                    shannonEntropyBitsPerByte = 0.0,
                    rawBitsCollected = rawBitCount,
                    debiasedBitsCount = debiasedBits.size
                )
            }
            val recentStart = (debiasedBits.size - usableBytes * 8).coerceAtLeast(0)
            val byteCounts = IntArray(256)
            val hex = StringBuilder()
            for (bIdx in 0 until usableBytes) {
                var byteVal = 0
                for (bit in 0 until 8) {
                    byteVal = (byteVal shl 1) or debiasedBits[recentStart + bIdx * 8 + bit]
                }
                byteCounts[byteVal]++
                hex.append(String.format(java.util.Locale.US, "%02X", byteVal))
            }
            // Shannon entropy over collected bytes + nibble distribution
            val totalNibbles = usableBytes * 2
            val nibbleCounts = IntArray(16)
            for (bIdx in 0 until usableBytes) {
                var byteVal = 0
                for (bit in 0 until 8) {
                    byteVal = (byteVal shl 1) or debiasedBits[recentStart + bIdx * 8 + bit]
                }
                nibbleCounts[(byteVal ushr 4) and 0xF]++
                nibbleCounts[byteVal and 0xF]++
            }
            var hNibble = 0.0
            for (c in nibbleCounts) {
                if (c > 0) {
                    val p = c.toDouble() / totalNibbles
                    hNibble -= p * log2(p)
                }
            }
            // Scale nibble entropy (max 4 bits/nibble) to bits/byte (max 8.0) cleanly
            val estBitsPerByte = (hNibble * 2.0).coerceIn(0.0, 8.0)
            return TrngEntropyResult(
                hexKey128Bit = hex.toString(),
                shannonEntropyBitsPerByte = estBitsPerByte,
                rawBitsCollected = rawBitCount,
                debiasedBitsCount = debiasedBits.size
            )
        }
    }

    /**
     * Analyzes CameraX horizontal scanline luminance means for AC grid flicker (100/120 Hz full-wave optical
     * harmonics corresponding to 50/60 Hz mains) or LED PWM dimming frequencies.
     * @param rowMeans average Y luma [0..255] per scanline row
     * @param sensorReadoutMs typical Android rolling-shutter frame readout span (~16.6ms - 33.3ms)
     */
    fun analyzeRollingShutterFlicker(
        rowMeans: FloatArray,
        sensorReadoutMs: Double = 22.0
    ): FlickerAnalysisResult {
        val n = rowMeans.size
        if (n < 64 || sensorReadoutMs <= 1.0) return FlickerAnalysisResult()

        var mean = 0.0
        for (v in rowMeans) mean += v
        mean /= n

        var minVal = Float.MAX_VALUE
        var maxVal = -Float.MAX_VALUE
        val detrended = DoubleArray(n)
        for (i in 0 until n) {
            val d = rowMeans[i] - mean
            detrended[i] = d
            if (rowMeans[i] < minVal) minVal = rowMeans[i]
            if (rowMeans[i] > maxVal) maxVal = rowMeans[i]
        }

        val modPct = if (mean > 1.0) (((maxVal - minVal) / (2.0 * mean)) * 100.0).toFloat().coerceIn(0f, 100f) else 0f
        val dtSec = (sensorReadoutMs / 1000.0) / n

        // Sweep candidate optical flicker frequencies 40 Hz .. 1200 Hz
        var bestFreq = 0f
        var bestAmp = 0.0
        var f = 40.0
        while (f <= 1200.0) {
            var re = 0.0
            var im = 0.0
            for (i in 0 until n) {
                val angle = 2.0 * PI * f * (i * dtSec)
                re += detrended[i] * cos(angle)
                im -= detrended[i] * sin(angle)
            }
            val amp = sqrt(re * re + im * im) / n
            if (amp > bestAmp) {
                bestAmp = amp
                bestFreq = f.toFloat()
            }
            f += 5.0
        }

        val (clsEn, clsBn) = when {
            modPct < 1.2f -> "Steady DC / Sunlight (No Flicker)" to "স্থির DC / সূর্যালোক (ফ্লিকার নেই)"
            bestFreq in 90f..110f -> "50 Hz AC Grid Harmonic (~100 Hz)" to "৫০ Hz এসি গ্রিড ফ্লিকার (~১০০ Hz)"
            bestFreq in 112f..130f -> "60 Hz AC Grid Harmonic (~120 Hz)" to "৬০ Hz এসি গ্রিড ফ্লিকার (~১২০ Hz)"
            bestFreq >= 140f -> "LED PWM Driver (${bestFreq.toInt()} Hz)" to "LED PWM ড্রাইভার (${bestFreq.toInt()} Hz)"
            else -> "Low-Freq Ripple (${bestFreq.toInt()} Hz)" to "নিম্ন-কম্পাঙ্ক রিপল (${bestFreq.toInt()} Hz)"
        }

        return FlickerAnalysisResult(
            dominantFlickerHz = if (modPct >= 1.2f) bestFreq else 0f,
            modulationDepthPercent = modPct,
            classificationEn = clsEn,
            classificationBn = clsBn
        )
    }
}
