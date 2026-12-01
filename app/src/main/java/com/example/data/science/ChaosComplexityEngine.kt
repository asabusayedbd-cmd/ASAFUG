package com.example.data.science

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class ChaosComplexityResult(
    val sampleCount: Int = 0,
    val sampleEntropy: Double = 0.0,
    val hurstExponent: Double = 0.5,
    val lyapunovProxy: Double = 0.0,
    val hjorthActivity: Double = 0.0,
    val hjorthMobility: Double = 0.0,
    val hjorthComplexity: Double = 0.0,
    val regimeEn: String = "Collecting samples...",
    val regimeBn: String = "নমুনা সংগ্রহ চলছে..."
)

/**
 * Pure-Kotlin Nonlinear Dynamics, Chaos & Statistical Complexity Analyzer:
 * 1) Sample Entropy (SampEn, m=2, r=0.2*sigma)
 * 2) Rescaled Range (R/S) Hurst Exponent H (long-memory vs mean-reverting vs Brownian)
 * 3) Maximal Lyapunov Divergence Proxy lambda_1
 * 4) Hjorth Time-Domain Activity, Mobility & Complexity
 */
object ChaosComplexityEngine {

    fun analyzeSeries(raw: DoubleArray): ChaosComplexityResult {
        val n = raw.size
        if (n < 24) {
            return ChaosComplexityResult(
                sampleCount = n,
                regimeEn = "Need >= 24 frames ($n/24)",
                regimeBn = "অন্তত ২৪টি নমুনা প্রয়োজন ($n/24)"
            )
        }

        val mean = raw.average()
        var varSum = 0.0
        for (v in raw) {
            val d = v - mean
            varSum += d * d
        }
        val variance = varSum / n
        val stdDev = sqrt(variance)
        if (stdDev < 1e-8) {
            return ChaosComplexityResult(
                sampleCount = n,
                sampleEntropy = 0.0,
                hurstExponent = 0.5,
                lyapunovProxy = 0.0,
                hjorthActivity = 0.0,
                hjorthMobility = 0.0,
                hjorthComplexity = 0.0,
                regimeEn = "Constant / Zero-Variance State",
                regimeBn = "স্থির / শূন্য-বিচ্যুতি অবস্থা"
            )
        }

        val norm = DoubleArray(n) { (raw[it] - mean) / stdDev }
        val sampEn = computeSampleEntropy(norm, m = 2, r = 0.25)
        val hurst = computeHurstExponent(raw)
        val lyapunov = computeLyapunovProxy(norm)

        // Hjorth parameters
        val d1 = DoubleArray(n - 1) { raw[it + 1] - raw[it] }
        val d2 = DoubleArray(n - 2) { d1[it + 1] - d1[it] }
        val var1 = d1.map { it * it }.average()
        val var2 = d2.map { it * it }.average()
        val mobility = if (variance > 1e-12) sqrt(var1 / variance) else 0.0
        val mob1 = if (var1 > 1e-12) sqrt(var2 / var1) else 0.0
        val complexity = if (mobility > 1e-12) mob1 / mobility else 0.0

        val (regEn, regBn) = when {
            lyapunov > 0.12 && sampEn > 0.85 ->
                "High-Chaos / Turbulent Dynamics" to "উচ্চ ক্যাওস / অরৈখিক অস্থিরতা"
            hurst > 0.68 ->
                "Persistent Long-Memory Trend (H > 0.68)" to "দীর্ঘ-মেয়াদী প্রবণতা / স্মৃতি (H > 0.68)"
            hurst < 0.35 ->
                "Anti-Persistent Mean-Reverting Oscillation" to "বিপরীতমুখী স্পন্দন / দ্রুত স্থিতি-প্রবণতা"
            sampEn < 0.35 ->
                "Quasi-Periodic / Laminar Order" to "নিয়মিত পর্যায়ক্রমিক / সুশৃঙ্খল দশা"
            else ->
                "Stochastic Thermal / Micro-Fluctuation" to "তাপীয় / স্টোকাস্টিক সূক্ষ্ম কম্পন"
        }

        return ChaosComplexityResult(
            sampleCount = n,
            sampleEntropy = sampEn,
            hurstExponent = hurst,
            lyapunovProxy = lyapunov,
            hjorthActivity = variance,
            hjorthMobility = mobility,
            hjorthComplexity = complexity,
            regimeEn = regEn,
            regimeBn = regBn
        )
    }

    /**
     * Sample Entropy SampEn(m, r, N) on standardized series (sigma = 1).
     */
    fun computeSampleEntropy(x: DoubleArray, m: Int = 2, r: Double = 0.25): Double {
        val n = x.size
        if (n <= m + 2) return 0.0
        var countM = 0L
        var countM1 = 0L
        val limit = n - m
        for (i in 0 until limit) {
            for (j in i + 1 until limit) {
                var maxDiff = 0.0
                for (k in 0 until m) {
                    val d = abs(x[i + k] - x[j + k])
                    if (d > maxDiff) maxDiff = d
                    if (maxDiff > r) break
                }
                if (maxDiff <= r) {
                    countM++
                    if (abs(x[i + m] - x[j + m]) <= r) {
                        countM1++
                    }
                }
            }
        }
        return if (countM > 0 && countM1 > 0) {
            -ln(countM1.toDouble() / countM.toDouble()).coerceAtLeast(0.0)
        } else if (countM > 0) {
            ln(countM.toDouble()).coerceIn(0.0, 3.5)
        } else {
            0.0
        }
    }

    /**
     * Rescaled Range (R/S) Hurst Exponent H via log-log slope over dyadic chunk sizes.
     */
    fun computeHurstExponent(series: DoubleArray): Double {
        val n = series.size
        if (n < 16) return 0.5
        val sizes = listOf(8, 16, 32, 64, 128).filter { it <= n }
        if (sizes.size < 2) return 0.5

        val logN = ArrayList<Double>(sizes.size)
        val logRs = ArrayList<Double>(sizes.size)

        for (w in sizes) {
            val chunks = n / w
            if (chunks < 1) continue
            var rsSum = 0.0
            var validChunks = 0
            for (c in 0 until chunks) {
                val start = c * w
                var mean = 0.0
                for (i in 0 until w) mean += series[start + i]
                mean /= w

                var cum = 0.0
                var minC = 0.0
                var maxC = 0.0
                var ss = 0.0
                for (i in 0 until w) {
                    val dev = series[start + i] - mean
                    cum += dev
                    if (cum < minC) minC = cum
                    if (cum > maxC) maxC = cum
                    ss += dev * dev
                }
                val std = sqrt(ss / w)
                if (std > 1e-9) {
                    rsSum += (maxC - minC) / std
                    validChunks++
                }
            }
            if (validChunks > 0) {
                val avgRs = rsSum / validChunks
                if (avgRs > 1e-9) {
                    logN.add(ln(w.toDouble()))
                    logRs.add(ln(avgRs))
                }
            }
        }

        if (logN.size < 2) return 0.5
        val mx = logN.average()
        val my = logRs.average()
        var num = 0.0
        var den = 0.0
        for (i in logN.indices) {
            val dx = logN[i] - mx
            num += dx * (logRs[i] - my)
            den += dx * dx
        }
        return if (den > 1e-9) (num / den).coerceIn(0.05, 0.98) else 0.5
    }

    /**
     * Rosenstein-style 2D delay-embedding maximal Lyapunov divergence proxy per step.
     */
    private fun computeLyapunovProxy(x: DoubleArray): Double {
        val n = x.size
        if (n < 20) return 0.0
        val horizon = 4
        var sumSlope = 0.0
        var count = 0
        for (i in 0 until n - horizon - 2) {
            var bestJ = -1
            var bestD0 = Double.MAX_VALUE
            for (j in 0 until n - horizon - 2) {
                if (abs(i - j) <= 4) continue
                val d0 = sqrt(
                    (x[i] - x[j]) * (x[i] - x[j]) +
                        (x[i + 1] - x[j + 1]) * (x[i + 1] - x[j + 1])
                )
                if (d0 in 1e-4..bestD0) {
                    bestD0 = d0
                    bestJ = j
                }
            }
            if (bestJ >= 0) {
                val dh = sqrt(
                    (x[i + horizon] - x[bestJ + horizon]) * (x[i + horizon] - x[bestJ + horizon]) +
                        (x[i + horizon + 1] - x[bestJ + horizon + 1]) * (x[i + horizon + 1] - x[bestJ + horizon + 1])
                ).coerceAtLeast(1e-5)
                sumSlope += ln(dh / bestD0) / horizon.toDouble()
                count++
            }
        }
        return if (count > 0) (sumSlope / count).coerceIn(-1.5, 2.0) else 0.0
    }
}
