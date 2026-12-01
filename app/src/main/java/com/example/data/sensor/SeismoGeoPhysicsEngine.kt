package com.example.data.sensor

import com.example.data.physics.PhysicsCalculator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class SeismoHvsrResult(
    val predominantFreqHz: Float = 0f,
    val hvsrAmplificationA0: Float = 1.0f,
    val polarizationRatio: Float = 0f,
    val horizontalRmsMps2: Float = 0f,
    val verticalRmsMps2: Float = 0f,
    val lclCloudBaseMeters: Float = 0f,
    val convectiveInstabilityProxy: String = "STABLE",
    val groundClassEn: String = "Collecting 3-Axis Samples...",
    val groundClassBn: String = "৩-অক্ষের সিসমিক নমুনা সংগ্রহ চলছে..."
)

/**
 * Pure-Kotlin Geophysics, Site-Effect Nakamura HVSR Seismology & Boundary-Layer Meteorology Engine:
 * 1) 3-Axis Nakamura H/V Spectral Ratio (HVSR) = sqrt((Sx^2 + Sy^2)/2) / Sz -> Soil/Building resonance f0 & A0
 * 2) Espy / Bolton Psychrometric Lifted Condensation Level (LCL Cloud Base Height) & CAPE Instability Index
 */
object SeismoGeoPhysicsEngine {

    fun computeNakamuraHvsr(
        axSamples: FloatArray,
        aySamples: FloatArray,
        azSamples: FloatArray,
        sampleRateHz: Float,
        tempC: Float,
        dewPointC: Float,
        pressureHpa: Float,
        hasThermoHygro: Boolean = true
    ): SeismoHvsrResult {
        val lclMeters = if (hasThermoHygro && tempC > -40f && dewPointC > -50f && tempC >= dewPointC) {
            125.0f * (tempC - dewPointC)
        } else 0f

        val instability = when {
            !hasThermoHygro -> "NO THERMO/HYGRO"
            lclMeters in 50f..700f && pressureHpa in 950f..1006f -> "CONVECTIVE / STORM RISK"
            lclMeters in 50f..1200f -> "HUMID BOUNDARY LAYER"
            else -> "STABLE TROPOSPHERE"
        }

        val n = minOf(axSamples.size, aySamples.size, azSamples.size)
        if (n < 32 || sampleRateHz <= 1f) {
            return SeismoHvsrResult(
                lclCloudBaseMeters = lclMeters,
                convectiveInstabilityProxy = instability
            )
        }

        val meanX = axSamples.take(n).average()
        val meanY = aySamples.take(n).average()
        val meanZ = azSamples.take(n).average()

        var sumH = 0.0
        var sumV = 0.0
        val dx = DoubleArray(n) { (axSamples[it] - meanX).also { d -> sumH += d * d * 0.5 } }
        val dy = DoubleArray(n) { (aySamples[it] - meanY).also { d -> sumH += d * d * 0.5 } }
        val dz = DoubleArray(n) { (azSamples[it] - meanZ).also { d -> sumV += d * d } }

        val hRms = sqrt(sumH / n).toFloat()
        val vRms = sqrt(sumV / n).toFloat()
        val polRatio = if (vRms > 1e-4f) (hRms / vRms).coerceIn(0f, 20f) else 1.0f

        // Compute DFT H/V spectral ratio over 0.5 Hz .. min(15 Hz, Nyquist)
        val maxF = minOf(15.0, sampleRateHz * 0.45)
        val freqs = mutableListOf<Double>()
        val hRaw = mutableListOf<Double>()
        val vRaw = mutableListOf<Double>()
        var f = 0.5
        while (f <= maxF) {
            val sx = dftMagnitude(dx, f, sampleRateHz.toDouble())
            val sy = dftMagnitude(dy, f, sampleRateHz.toDouble())
            val sz = dftMagnitude(dz, f, sampleRateHz.toDouble())
            freqs.add(f)
            hRaw.add(sqrt(0.5 * (sx * sx + sy * sy)))
            vRaw.add(sz)
            f += 0.5
        }

        val hPeak = hRaw.maxOrNull()?.coerceAtLeast(1e-5) ?: 1e-5
        val vWaterLevel = (vRms * 0.08).coerceAtLeast(1e-4)
        var bestFreq = 0f
        var maxHv = 0.0
        for (i in freqs.indices) {
            // 3-bin triangular smoothing (0.25, 0.5, 0.25) per SESAME HVSR stabilization
            val hPrev = hRaw[(i - 1).coerceAtLeast(0)]
            val hCurr = hRaw[i]
            val hNext = hRaw[(i + 1).coerceAtMost(freqs.lastIndex)]
            val hSmooth = 0.25 * hPrev + 0.5 * hCurr + 0.25 * hNext

            val vPrev = vRaw[(i - 1).coerceAtLeast(0)]
            val vCurr = vRaw[i]
            val vNext = vRaw[(i + 1).coerceAtMost(freqs.lastIndex)]
            val vSmooth = (0.25 * vPrev + 0.5 * vCurr + 0.25 * vNext).coerceAtLeast(vWaterLevel)

            // Guard against DFT sidelobe zeros where horizontal energy itself is negligible
            if (hSmooth < 0.15 * hPeak) continue

            val hv = hSmooth / vSmooth
            if (hv > maxHv) {
                maxHv = hv
                bestFreq = freqs[i].toFloat()
            }
        }

        val amp = maxHv.toFloat().coerceIn(0.1f, 30f)
        val (clsEn, clsBn) = when {
            bestFreq <= 0f || hRms < 0.008f ->
                "Quiet Bedrock / Micro-Floor" to "শান্ত ভূ-পৃষ্ঠ (অল্প কম্পন)"
            bestFreq < 1.5f && amp > 2.5f ->
                "Deep Soft Alluvium / Tall-Structure Sway (f₀ < 1.5 Hz)" to "গভীর পলিমাটি / উঁচু কাঠামো দোলন (<১.৫ Hz)"
            bestFreq in 1.5f..5.0f && amp > 2.0f ->
                "Sedimentary Resonance Zone (f₀ ≈ ${bestFreq.toInt()} Hz)" to "পাললিক অনুনাদ অঞ্চল (~${bestFreq.toInt()} Hz)"
            else ->
                "Stiff Ground / High-Freq Mechanical Mode" to "শক্ত ভূ-স্তর / উচ্চ-কম্পাঙ্ক কম্পন"
        }

        return SeismoHvsrResult(
            predominantFreqHz = bestFreq,
            hvsrAmplificationA0 = amp,
            polarizationRatio = polRatio,
            horizontalRmsMps2 = hRms,
            verticalRmsMps2 = vRms,
            lclCloudBaseMeters = lclMeters,
            convectiveInstabilityProxy = instability,
            groundClassEn = clsEn,
            groundClassBn = clsBn
        )
    }

    private fun dftMagnitude(x: DoubleArray, freqHz: Double, sr: Double): Double {
        var re = 0.0
        var im = 0.0
        val n = x.size
        for (i in 0 until n) {
            val hann = 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
            val angle = 2.0 * PI * freqHz * i / sr
            val s = x[i] * hann
            re += s * cos(angle)
            im -= s * sin(angle)
        }
        return sqrt(re * re + im * im) / n
    }
}
