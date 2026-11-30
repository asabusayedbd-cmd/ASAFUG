package com.example.data.physics

import java.security.MessageDigest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class VibrationHarmonics(
    val rmsMps2: Float,
    val fundamentalHz: Float,
    val secondHarmonicHz: Float,
    val thirdHarmonicHz: Float,
    val estimatedRpm: Float
)

object AdvancedSignalMath {

    /**
     * Computes 64-point Hann-windowed AC-coupled accelerometer spectrum with parabolic peak interpolation
     * and extracts fundamental + 2x/3x mechanical harmonics.
     */
    fun computeVibrationHarmonics(
        samples: FloatArray,
        sampleRateHz: Float
    ): VibrationHarmonics {
        val n = 64
        if (samples.size < n || sampleRateHz <= 1f) {
            return VibrationHarmonics(0f, 0f, 0f, 0f, 0f)
        }

        var mean = 0.0
        for (i in 0 until n) mean += samples[i]
        mean /= n

        val real = DoubleArray(n)
        val imag = DoubleArray(n)
        var sumSq = 0.0
        for (i in 0 until n) {
            val ac = samples[i] - mean
            sumSq += ac * ac
            val hann = 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
            real[i] = ac * hann
        }
        val rms = sqrt(sumSq / n).toFloat()

        // Bit-reversal + iterative Cooley-Tukey radix-2 FFT (n=64)
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tmp = real[i]
                real[i] = real[j]
                real[j] = tmp
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wlenCos = cos(angle)
            val wlenSin = sin(angle)
            var i = 0
            while (i < n) {
                var wCos = 1.0
                var wSin = 0.0
                for (k in 0 until len / 2) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + len / 2] * wCos - imag[i + k + len / 2] * wSin
                    val vI = real[i + k + len / 2] * wSin + imag[i + k + len / 2] * wCos
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + len / 2] = uR - vR
                    imag[i + k + len / 2] = uI - vI
                    val nextCos = wCos * wlenCos - wSin * wlenSin
                    wSin = wCos * wlenSin + wSin * wlenCos
                    wCos = nextCos
                }
                i += len
            }
            len = len shl 1
        }

        val mags = DoubleArray(n / 2)
        var peakBin = 1
        var maxMag = -1.0
        for (bin in 1 until n / 2) {
            val mag = sqrt(real[bin] * real[bin] + imag[bin] * imag[bin])
            mags[bin] = mag
            if (mag > maxMag) {
                maxMag = mag
                peakBin = bin
            }
        }

        // Parabolic peak interpolation
        var binOffset = 0.0
        if (peakBin in 1 until (n / 2 - 1)) {
            val y1 = mags[peakBin - 1]
            val y2 = mags[peakBin]
            val y3 = mags[peakBin + 1]
            val denom = y1 - 2.0 * y2 + y3
            if (abs(denom) > 1e-9) {
                binOffset = (0.5 * (y1 - y3) / denom).coerceIn(-0.5, 0.5)
            }
        }

        val fundHz = if (rms > 0.015f) ((peakBin + binOffset) * sampleRateHz / n).toFloat().coerceAtLeast(0f) else 0f
        val secondHz = findNearestHarmonicPeakHz(mags, fundHz * 2f, sampleRateHz, n)
        val thirdHz = findNearestHarmonicPeakHz(mags, fundHz * 3f, sampleRateHz, n)
        val rpm = fundHz * 60f

        return VibrationHarmonics(
            rmsMps2 = rms,
            fundamentalHz = fundHz,
            secondHarmonicHz = secondHz,
            thirdHarmonicHz = thirdHz,
            estimatedRpm = rpm
        )
    }

    private fun findNearestHarmonicPeakHz(
        mags: DoubleArray,
        expectedHz: Float,
        sampleRateHz: Float,
        fftSize: Int
    ): Float {
        if (expectedHz <= 0f || expectedHz >= sampleRateHz / 2f) return 0f
        val centerBin = (expectedHz * fftSize / sampleRateHz).toInt()
        val low = (centerBin - 1).coerceAtLeast(1)
        val high = (centerBin + 1).coerceAtMost(mags.size - 1)
        var bestBin = centerBin.coerceIn(1, mags.size - 1)
        var bestMag = -1.0
        for (b in low..high) {
            if (mags[b] > bestMag) {
                bestMag = mags[b]
                bestBin = b
            }
        }
        return (bestBin.toFloat() * sampleRateHz / fftSize)
    }

    /**
     * Short-Term / Long-Term Average (STA/LTA) seismic event ratio.
     * Triggers on sharp P/S wave onset above background microseisms.
     */
    fun computeStaLtaRatio(sta: Float, lta: Float): Float {
        val safeLta = lta.coerceAtLeast(0.015f)
        return (sta / safeLta).coerceIn(0f, 50f)
    }

    /**
     * Gauss-Newton 2D trilateration solver given list of ((anchorX, anchorY), rangeMeters).
     * Requires at least 3 non-collinear anchors for stable convergence.
     */
    fun solve2DTrilateration(anchors: List<Pair<Pair<Float, Float>, Float>>): Pair<Float, Float>? {
        if (anchors.size < 3) return null
        var x = anchors.map { it.first.first }.average()
        var y = anchors.map { it.first.second }.average()

        repeat(20) {
            var h00 = 0.0
            var h01 = 0.0
            var h11 = 0.0
            var g0 = 0.0
            var g1 = 0.0

            for ((pos, rMeas) in anchors) {
                val dx = x - pos.first
                val dy = y - pos.second
                val dist = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-4)
                val err = dist - rMeas
                val jx = dx / dist
                val jy = dy / dist

                h00 += jx * jx
                h01 += jx * jy
                h11 += jy * jy
                g0 += jx * err
                g1 += jy * err
            }

            // Damped Levenberg-Marquardt step
            h00 += 1e-4
            h11 += 1e-4
            val det = h00 * h11 - h01 * h01
            if (abs(det) < 1e-9) return@repeat

            val stepX = (h11 * g0 - h01 * g1) / det
            val stepY = (-h01 * g0 + h00 * g1) / det
            x -= stepX
            y -= stepY
            if (abs(stepX) < 1e-4 && abs(stepY) < 1e-4) return x.toFloat() to y.toFloat()
        }
        return if (x.isFinite() && y.isFinite()) x.toFloat() to y.toFloat() else null
    }

    /**
     * Generates a Hann-windowed 18.5 kHz ultrasonic ping pulse (4 ms) so close-range reflections (>0.72 m)
     * arrive cleanly after the direct speaker-to-microphone bleed.
     */
    fun generateUltrasonicChirp(sampleRate: Int = 44100, durationMs: Int = 4, freqHz: Double = 18500.0): ShortArray {
        val numSamples = ((sampleRate * durationMs) / 1000).coerceAtLeast(64)
        return ShortArray(numSamples) { i ->
            val window = 0.5 * (1.0 - cos(2.0 * PI * i / (numSamples - 1)))
            val carrier = sin(2.0 * PI * freqHz * i / sampleRate)
            (18000.0 * window * carrier).toInt().toShort()
        }
    }

    /**
     * Cross-correlates recorded microphone PCM against transmitted chirp to find strongest acoustic reflection
     * after the initial direct-path speaker-to-mic bleed.
     */
    fun computeCrossCorrelationEchoMeters(
        recorded: ShortArray,
        count: Int,
        chirp: ShortArray,
        sampleRate: Int,
        speedOfSoundMps: Float = 343f
    ): Pair<Float, Float>? {
        if (count < chirp.size + 64 || sampleRate <= 0) return null

        // 1. Locate direct speaker-to-mic arrival peak first (t0)
        var directIdx = -1
        var directPeak = 0.0
        val searchStart = (count * 0.6).toInt().coerceAtMost(count - chirp.size)
        for (lag in 0 until searchStart step 2) {
            var corr = 0.0
            for (k in chirp.indices) {
                corr += recorded[lag + k].toDouble() * chirp[k].toDouble()
            }
            val absCorr = abs(corr)
            if (absCorr > directPeak) {
                directPeak = absCorr
                directIdx = lag
            }
        }
        if (directIdx < 0 || directPeak < 1e5) return null

        // 2. Search for echo peak corresponding to ~0.4m .. 5.5m round-trip after direct pulse ends
        val minEchoSamples = ((2.0 * 0.40 / speedOfSoundMps) * sampleRate).toInt().coerceAtLeast(chirp.size + 4)
        val maxEchoSamples = ((2.0 * 5.50 / speedOfSoundMps) * sampleRate).toInt()
        val endLag = (directIdx + maxEchoSamples).coerceAtMost(count - chirp.size - 1)
        val startLag = directIdx + minEchoSamples
        if (startLag >= endLag) return null

        var bestEchoLag = -1
        var bestEchoCorr = 0.0
        for (lag in startLag..endLag) {
            var corr = 0.0
            for (k in chirp.indices) {
                corr += recorded[lag + k].toDouble() * chirp[k].toDouble()
            }
            val absCorr = abs(corr)
            if (absCorr > bestEchoCorr) {
                bestEchoCorr = absCorr
                bestEchoLag = lag
            }
        }
        if (bestEchoLag < 0) return null

        val confidence = (bestEchoCorr / kotlin.math.max(directPeak, 1.0)).toFloat().coerceIn(0f, 1f)
        if (confidence < 0.005f) return null

        val deltaSamples = bestEchoLag - directIdx
        val roundTripSec = deltaSamples.toFloat() / sampleRate.toFloat()
        val distanceMeters = (roundTripSec * speedOfSoundMps) / 2f
        return distanceMeters to confidence
    }

    /**
     * Cryptographic SHA-256 hex digest for tamper-evident black-box telemetry logs.
     */
    fun computeSha256Hex(payload: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
