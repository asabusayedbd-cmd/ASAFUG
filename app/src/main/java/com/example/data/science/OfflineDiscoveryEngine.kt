package com.example.data.science

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

enum class DiscoveryTargetChannel(val labelEn: String, val labelBn: String, val unit: String) {
    PRESSURE("Barometric Pressure", "বায়ুচাপ (hPa)", "hPa"),
    MAGNETIC("Geomagnetic |B|", "চৌম্বক ক্ষেত্র (μT)", "μT"),
    VERTICAL_ACC("Vibration |a|", "কম্পন (m/s²)", "m/s²"),
    THERMAL("Battery Temp", "ব্যাটারি তাপ (°C)", "°C")
}

data class TelemetryObservation(
    val tSec: Double,
    val pressureHpa: Double,
    val magUt: Double,
    val accMagMps2: Double,
    val batteryTempC: Double,
    val soundDb: Double
)

data class SindyDiscoveryResult(
    val targetChannel: DiscoveryTargetChannel = DiscoveryTargetChannel.MAGNETIC,
    val sampleCount: Int = 0,
    val discoveredEquation: String = "Need >= 15 live frames...",
    val rSquared: Double = 0.0,
    val ar1Autocorr: Double = 0.0,
    val varianceRatio: Double = 1.0,
    val criticalSlowingWarning: Boolean = false,
    val airGroundAdmittance: Double = 0.0,
    val sourceRegime: String = "INSUFFICIENT_DATA"
)

/**
 * Pure-Kotlin Offline Differential-Equation & Phase-Transition Discovery Engine:
 * Runs Sparse Identification of Nonlinear Dynamics (SINDy via STLSQ ridge regression)
 * plus Statistical Physics Critical Slowing Down (AR-1 + variance scaling) and
 * Coupled Atmospheric-Seismic Admittance Y = sigma(a)/sigma(p).
 */
class OfflineDiscoveryEngine {

    private val buffer = ArrayList<TelemetryObservation>(300)
    private var t0Ms = 0L

    private val _result = MutableStateFlow(SindyDiscoveryResult())
    val result: StateFlow<SindyDiscoveryResult> = _result.asStateFlow()

    fun addObservation(
        timestampMs: Long,
        pressureHpa: Float,
        magUt: Float,
        accMagMps2: Float,
        batteryTempC: Float,
        soundDb: Float
    ) {
        if (t0Ms == 0L) t0Ms = timestampMs
        val obs = TelemetryObservation(
            tSec = (timestampMs - t0Ms) / 1000.0,
            pressureHpa = pressureHpa.toDouble(),
            magUt = magUt.toDouble(),
            accMagMps2 = accMagMps2.toDouble(),
            batteryTempC = batteryTempC.toDouble(),
            soundDb = soundDb.toDouble()
        )
        synchronized(buffer) {
            if (buffer.size >= 300) buffer.removeAt(0)
            buffer.add(obs)
        }
    }

    fun getBufferSize(): Int = synchronized(buffer) { buffer.size }

    fun getObservationsSnapshot(): List<TelemetryObservation> = synchronized(buffer) { buffer.toList() }

    fun clear() {
        synchronized(buffer) {
            buffer.clear()
            t0Ms = 0L
        }
        _result.value = SindyDiscoveryResult()
    }

    fun runDiscovery(channel: DiscoveryTargetChannel): SindyDiscoveryResult {
        val snap = synchronized(buffer) { buffer.toList() }
        val res = discoverFromObservations(snap, channel)
        _result.value = res
        return res
    }

    companion object {
        /**
         * Pure-function SINDy + Critical Slowing Down + Air-Ground Admittance solver (unit-testable).
         */
        fun discoverFromObservations(
            observations: List<TelemetryObservation>,
            channel: DiscoveryTargetChannel
        ): SindyDiscoveryResult {
            val n = observations.size
            if (n < 15) {
                return SindyDiscoveryResult(
                    targetChannel = channel,
                    sampleCount = n,
                    discoveredEquation = "Need >= 15 samples (have $n)",
                    sourceRegime = "BUFFERING ($n/15)"
                )
            }

            fun extractTarget(o: TelemetryObservation): Double = when (channel) {
                DiscoveryTargetChannel.PRESSURE -> o.pressureHpa
                DiscoveryTargetChannel.MAGNETIC -> o.magUt
                DiscoveryTargetChannel.VERTICAL_ACC -> o.accMagMps2
                DiscoveryTargetChannel.THERMAL -> o.batteryTempC
            }

            val yRaw = observations.map { extractTarget(it) }
            val yMean = yRaw.average()
            // Mean-center state x = y - mean(y) so SINDy handles large baselines (e.g., 1013 hPa) cleanly
            val x = DoubleArray(n) { yRaw[it] - yMean }
            val pCentered = DoubleArray(n) { observations[it].pressureHpa - observations.map { o -> o.pressureHpa }.average() }
            val bCentered = DoubleArray(n) { observations[it].magUt - observations.map { o -> o.magUt }.average() }
            val aCentered = DoubleArray(n) { observations[it].accMagMps2 - observations.map { o -> o.accMagMps2 }.average() }

            // Central finite-difference derivative dx/dt
            val rows = n - 2
            val dxDt = DoubleArray(rows)
            val featureNames = arrayOf("1", "x", "x²", "ΔP", "ΔB", "Δa")
            val theta = Array(rows) { DoubleArray(6) }

            for (i in 1 until n - 1) {
                val r = i - 1
                val dt = (observations[i + 1].tSec - observations[i - 1].tSec).coerceAtLeast(0.05)
                dxDt[r] = (x[i + 1] - x[i - 1]) / dt
                theta[r][0] = 1.0
                theta[r][1] = x[i]
                theta[r][2] = x[i] * x[i]
                theta[r][3] = pCentered[i]
                theta[r][4] = bCentered[i]
                theta[r][5] = aCentered[i]
            }

            // SINDy Sequential Thresholded Ridge Regression (STLSQ)
            val coeffs = solveStlsq(theta, dxDt, ridgeLambda = 1e-4, threshold = 1e-3, iterations = 4)

            // R^2 goodness of fit
            val meanDeriv = dxDt.average()
            var ssTot = 0.0
            var ssRes = 0.0
            for (r in 0 until rows) {
                var pred = 0.0
                for (c in coeffs.indices) pred += coeffs[c] * theta[r][c]
                val err = dxDt[r] - pred
                ssRes += err * err
                val tot = dxDt[r] - meanDeriv
                ssTot += tot * tot
            }
            val r2 = if (ssTot > 1e-12) (1.0 - (ssRes / ssTot)).coerceIn(0.0, 1.0) else 1.0

            val terms = buildList {
                for (c in coeffs.indices) {
                    if (abs(coeffs[c]) >= 1e-4) {
                        val sign = if (coeffs[c] >= 0) "+" else "-"
                        val mag = String.format(Locale.US, "%.4f", abs(coeffs[c]))
                        val term = if (featureNames[c] == "1") mag else "$mag·${featureNames[c]}"
                        add(if (isEmpty() && sign == "+") term else "$sign $term")
                    }
                }
            }
            val eq = if (terms.isEmpty()) "dx/dt ≈ 0 (Static Equilibrium)" else "dx/dt = ${terms.joinToString(" ")}"

            // Statistical Physics Critical Slowing Down: Lag-1 AR(1) + Half-Split Variance Ratio
            val ar1 = computeLag1Autocorr(x)
            val half = n / 2
            val varFirst = computeVariance(x.sliceArray(0 until half))
            val varSecond = computeVariance(x.sliceArray(half until n))
            val varRatio = if (varFirst > 1e-9) (varSecond / varFirst).coerceIn(0.0, 99.0) else 1.0
            val csdWarning = ar1 > 0.85 && varRatio > 1.8

            // Coupled Air-Ground Admittance Y = std(acc) / std(pressure)
            val stdAcc = sqrt(computeVariance(aCentered))
            val stdPresPa = sqrt(computeVariance(pCentered)) * 100.0 // 1 hPa = 100 Pa
            val admittance = if (stdPresPa > 0.2) (stdAcc * 1000.0) / stdPresPa else 0.0 // mm/s^2 per Pa
            val regime = when {
                csdWarning -> "CRITICAL_SLOWING_DOWN"
                stdPresPa > 2.0 && admittance > 0.05 -> "AIR_GROUND_COUPLED"
                stdAcc > 0.15 && stdPresPa < 0.5 -> "SUBSURFACE_MECHANICAL"
                else -> "QUASI_STATIONARY"
            }

            return SindyDiscoveryResult(
                targetChannel = channel,
                sampleCount = n,
                discoveredEquation = eq,
                rSquared = r2,
                ar1Autocorr = ar1,
                varianceRatio = varRatio,
                criticalSlowingWarning = csdWarning,
                airGroundAdmittance = admittance,
                sourceRegime = regime
            )
        }

        private fun solveStlsq(
            theta: Array<DoubleArray>,
            y: DoubleArray,
            ridgeLambda: Double,
            threshold: Double,
            iterations: Int
        ): DoubleArray {
            val cols = theta[0].size
            var activeMask = BooleanArray(cols) { true }
            var coeffs = DoubleArray(cols)

            repeat(iterations) {
                coeffs = solveMaskedRidge(theta, y, activeMask, ridgeLambda)
                var changed = false
                for (c in 0 until cols) {
                    if (activeMask[c] && abs(coeffs[c]) < threshold) {
                        activeMask[c] = false
                        coeffs[c] = 0.0
                        changed = true
                    }
                }
                if (!changed) return coeffs
            }
            return coeffs
        }

        private fun solveMaskedRidge(
            theta: Array<DoubleArray>,
            y: DoubleArray,
            mask: BooleanArray,
            lambda: Double
        ): DoubleArray {
            val activeCols = mask.indices.filter { mask[it] }
            val k = activeCols.size
            val out = DoubleArray(mask.size)
            if (k == 0) return out

            val ata = Array(k) { DoubleArray(k) }
            val aty = DoubleArray(k)

            for (r in theta.indices) {
                for (i in 0 until k) {
                    val ci = activeCols[i]
                    val vi = theta[r][ci]
                    aty[i] += vi * y[r]
                    for (j in 0 until k) {
                        ata[i][j] += vi * theta[r][activeCols[j]]
                    }
                }
            }
            for (i in 0 until k) {
                ata[i][i] += lambda
            }

            val solved = gaussianElimination(ata, aty)
            for (i in 0 until k) {
                out[activeCols[i]] = solved[i]
            }
            return out
        }

        private fun gaussianElimination(a: Array<DoubleArray>, b: DoubleArray): DoubleArray {
            val n = b.size
            val mat = Array(n) { r -> a[r].copyOf() }
            val rhs = b.copyOf()

            for (p in 0 until n) {
                var maxRow = p
                for (r in p + 1 until n) {
                    if (abs(mat[r][p]) > abs(mat[maxRow][p])) maxRow = r
                }
                val tmp = mat[p]; mat[p] = mat[maxRow]; mat[maxRow] = tmp
                val t = rhs[p]; rhs[p] = rhs[maxRow]; rhs[maxRow] = t

                val pivot = mat[p][p]
                if (abs(pivot) < 1e-12) continue

                for (r in p + 1 until n) {
                    val factor = mat[r][p] / pivot
                    rhs[r] -= factor * rhs[p]
                    for (c in p until n) {
                        mat[r][c] -= factor * mat[p][c]
                    }
                }
            }

            val x = DoubleArray(n)
            for (i in n - 1 downTo 0) {
                if (abs(mat[i][i]) < 1e-12) {
                    x[i] = 0.0
                    continue
                }
                var sum = rhs[i]
                for (j in i + 1 until n) {
                    sum -= mat[i][j] * x[j]
                }
                x[i] = sum / mat[i][i]
            }
            return x
        }

        fun computeLag1Autocorr(x: DoubleArray): Double {
            if (x.size < 4) return 0.0
            val mean = x.average()
            var num = 0.0
            var den = 0.0
            for (i in 0 until x.size - 1) {
                val d0 = x[i] - mean
                val d1 = x[i + 1] - mean
                num += d0 * d1
                den += d0 * d0
            }
            return if (den > 1e-12) (num / den).coerceIn(-1.0, 1.0) else 0.0
        }

        fun computeVariance(x: DoubleArray): Double {
            if (x.isEmpty()) return 0.0
            val m = x.average()
            var s = 0.0
            for (v in x) {
                val d = v - m
                s += d * d
            }
            return s / x.size
        }
    }
}
