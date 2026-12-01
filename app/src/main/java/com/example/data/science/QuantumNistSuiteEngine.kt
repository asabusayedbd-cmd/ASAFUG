package com.example.data.science

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.sqrt

data class NistSuiteResult(
    val bitCount: Int = 0,
    val monobitPValue: Double = 0.0,
    val runsPValue: Double = 0.0,
    val blockChiSquarePValue: Double = 0.0,
    val lag1Autocorr: Double = 0.0,
    val minEntropyBitsPerByte: Double = 0.0,
    val onesFraction: Double = 0.5,
    val passedTests: Int = 0,
    val totalTests: Int = 3,
    val statusCode: String = "COLLECTING"
)

/**
 * Pure-Kotlin NIST SP 800-22 & SP 800-90B Statistical Randomness Audit Suite
 * operating on real debiased physical sensor noise bits (TRNG).
 */
object QuantumNistSuiteEngine {

    fun evaluateBitStream(bits: IntArray): NistSuiteResult {
        val n = bits.size
        if (n < 32) {
            return NistSuiteResult(bitCount = n, statusCode = "NEED_32_BITS ($n/32)")
        }

        // 1. NIST 2.1 Frequency (Monobit) Test
        var sumPm = 0
        var ones = 0
        for (b in bits) {
            val bit = if (b != 0) 1 else 0
            ones += bit
            sumPm += if (bit == 1) 1 else -1
        }
        val pi = ones.toDouble() / n.toDouble()
        val sObs = abs(sumPm).toDouble() / sqrt(n.toDouble())
        val pMonobit = erfc(sObs / sqrt(2.0)).coerceIn(0.0, 1.0)

        // 2. NIST 2.3 Runs Test
        val tau = 2.0 / sqrt(n.toDouble())
        val pRuns = if (abs(pi - 0.5) >= tau || pi <= 0.0 || pi >= 1.0) {
            0.0
        } else {
            var vObs = 1
            for (i in 0 until n - 1) {
                if ((bits[i] != 0) != (bits[i + 1] != 0)) {
                    vObs++
                }
            }
            val num = abs(vObs.toDouble() - 2.0 * n * pi * (1.0 - pi))
            val den = 2.0 * sqrt(2.0 * n) * pi * (1.0 - pi)
            if (den > 1e-12) erfc(num / den).coerceIn(0.0, 1.0) else 0.0
        }

        // 3. NIST 2.2 Block Frequency Chi-Square Test (M = 8 bits per block)
        val blockSize = 8
        val numBlocks = n / blockSize
        val pBlock = if (numBlocks >= 4) {
            var chiSq = 0.0
            for (blk in 0 until numBlocks) {
                var blkOnes = 0
                val start = blk * blockSize
                for (k in 0 until blockSize) {
                    if (bits[start + k] != 0) blkOnes++
                }
                val piBlk = blkOnes.toDouble() / blockSize
                val d = piBlk - 0.5
                chiSq += d * d
            }
            chiSq *= 4.0 * blockSize
            upperIncompleteGammaQ(numBlocks / 2.0, chiSq / 2.0).coerceIn(0.0, 1.0)
        } else 0.0

        // 4. Lag-1 Serial Autocorrelation
        var num = 0.0
        var den = 0.0
        for (i in 0 until n) {
            val xi = (if (bits[i] != 0) 1.0 else 0.0) - pi
            den += xi * xi
            if (i < n - 1) {
                val xNext = (if (bits[i + 1] != 0) 1.0 else 0.0) - pi
                num += xi * xNext
            }
        }
        val r1 = if (den > 1e-9) (num / den).coerceIn(-1.0, 1.0) else 0.0

        // 5. NIST SP 800-90B Min-Entropy over 4-bit nibbles -> scaled to bits/byte
        val nibbleCount = n / 4
        val minEntropyByte = if (nibbleCount > 0) {
            val counts = IntArray(16)
            for (i in 0 until nibbleCount) {
                val idx = i * 4
                val v = ((if (bits[idx] != 0) 1 else 0) shl 3) or
                    ((if (bits[idx + 1] != 0) 1 else 0) shl 2) or
                    ((if (bits[idx + 2] != 0) 1 else 0) shl 1) or
                    (if (bits[idx + 3] != 0) 1 else 0)
                counts[v]++
            }
            val pMax = (counts.maxOrNull() ?: 1).toDouble() / nibbleCount.toDouble()
            (-log2(pMax.coerceAtLeast(1e-6)) * 2.0).coerceIn(0.0, 8.0)
        } else 0.0

        var passed = 0
        if (pMonobit >= 0.01) passed++
        if (pRuns >= 0.01) passed++
        if (numBlocks >= 4 && pBlock >= 0.01) passed++

        val status = when {
            n < 64 -> "LOW_SAMPLE ($n bits)"
            passed == 3 && abs(r1) < 0.25 -> "NIST_PASS_QUANTUM"
            passed >= 2 -> "GOOD_ENTROPY"
            else -> "BIASED_SOURCE"
        }

        return NistSuiteResult(
            bitCount = n,
            monobitPValue = pMonobit,
            runsPValue = pRuns,
            blockChiSquarePValue = pBlock,
            lag1Autocorr = r1,
            minEntropyBitsPerByte = minEntropyByte,
            onesFraction = pi,
            passedTests = passed,
            totalTests = if (numBlocks >= 4) 3 else 2,
            statusCode = status
        )
    }

    /**
     * Complementary error function erfc(x) via Abramowitz & Stegun 7.1.26 (max error 1.5e-7).
     */
    fun erfc(x: Double): Double {
        if (x < 0.0) return 2.0 - erfc(-x)
        val p = 0.3275911
        val a1 = 0.254829592
        val a2 = -0.284496736
        val a3 = 1.421413741
        val a4 = -1.453152027
        val a5 = 1.061405429
        val t = 1.0 / (1.0 + p * x)
        val poly = (((((a5 * t + a4) * t) + a3) * t + a2) * t + a1) * t
        return (poly * exp(-x * x)).coerceIn(0.0, 1.0)
    }

    /**
     * Regularized upper incomplete gamma Q(a, x) for Chi-Square p-value.
     */
    private fun upperIncompleteGammaQ(a: Double, x: Double): Double {
        if (x <= 0.0) return 1.0
        if (a <= 0.0) return 0.0
        return if (x < a + 1.0) {
            // Series representation for P(a, x) -> Q = 1 - P
            var ap = a
            var sum = 1.0 / a
            var del = sum
            val gln = lnGamma(a)
            for (n in 1..100) {
                ap += 1.0
                del *= x / ap
                sum += del
                if (abs(del) < abs(sum) * 1e-10) break
            }
            val pVal = sum * exp(-x + a * ln(x) - gln)
            (1.0 - pVal).coerceIn(0.0, 1.0)
        } else {
            // Continued fraction (Lentz's method) for Q(a, x)
            val gln = lnGamma(a)
            var b = x + 1.0 - a
            var c = 1.0 / 1e-30
            var d = 1.0 / b
            var h = d
            for (i in 1..100) {
                val an = -i * (i - a)
                b += 2.0
                d = an * d + b
                if (abs(d) < 1e-30) d = 1e-30
                c = b + an / c
                if (abs(c) < 1e-30) c = 1e-30
                d = 1.0 / d
                val del = d * c
                h *= del
                if (abs(del - 1.0) < 1e-10) break
            }
            (exp(-x + a * ln(x) - gln) * h).coerceIn(0.0, 1.0)
        }
    }

    private fun lnGamma(z: Double): Double {
        val cof = doubleArrayOf(
            76.18009172947146, -86.50532032941677, 24.01409824083091,
            -1.231739572450155, 0.1208650973866179e-2, -0.5395239384953e-5
        )
        var x = z
        var y = z
        var tmp = x + 5.5
        tmp -= (x + 0.5) * ln(tmp)
        var ser = 1.000000000190015
        for (j in cof.indices) {
            y += 1.0
            ser += cof[j] / y
        }
        return -tmp + ln(2.5066282746310005 * ser / x)
    }
}
