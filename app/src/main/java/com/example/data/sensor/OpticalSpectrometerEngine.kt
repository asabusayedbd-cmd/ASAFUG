package com.example.data.sensor

import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow

data class OpticalSpectrometerReading(
    val meanRed: Int = 0,
    val meanGreen: Int = 0,
    val meanBlue: Int = 0,
    val cieX: Float = 0.3127f,
    val cieY: Float = 0.3290f,
    val correlatedColorTempK: Int = 6500,
    val estimatedWavelengthNm: Int = 550,
    val intensityI: Float = 0f,
    val beerLambertAbsorbance: Float = 0f,
    val transmittancePct: Float = 100f,
    val hasWhiteReference: Boolean = false
)

/**
 * Pure-Kotlin CameraX Optical Colorimeter, CIE 1931 Chromaticity, McCamy Blackbody CCT (Kelvin),
 * Dominant Wavelength Estimator, and Beer-Lambert Absorbance (A = -log10(I / I0)) Engine.
 */
object OpticalSpectrometerEngine {

    fun analyzeRgbSample(
        rMean: Float,
        gMean: Float,
        bMean: Float,
        referenceI0: Float? = null
    ): OpticalSpectrometerReading {
        val rNorm = (rMean / 255.0).coerceIn(0.0, 1.0)
        val gNorm = (gMean / 255.0).coerceIn(0.0, 1.0)
        val bNorm = (bMean / 255.0).coerceIn(0.0, 1.0)

        fun linearize(c: Double): Double =
            if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

        val rLin = linearize(rNorm)
        val gLin = linearize(gNorm)
        val bLin = linearize(bNorm)

        // sRGB D65 -> CIE 1931 XYZ
        val xCap = 0.4124564 * rLin + 0.3575761 * gLin + 0.1804375 * bLin
        val yCap = 0.2126729 * rLin + 0.7151522 * gLin + 0.0721750 * bLin
        val zCap = 0.0193339 * rLin + 0.1191920 * gLin + 0.9503041 * bLin
        val sum = (xCap + yCap + zCap).coerceAtLeast(1e-6)

        val cieX = (xCap / sum).toFloat()
        val cieY = (yCap / sum).toFloat()

        // McCamy's Formula for Correlated Color Temperature (CCT) in Kelvin
        val rawDenom = 0.1858 - cieY
        val safeDenom = if (kotlin.math.abs(rawDenom) < 1e-4) {
            if (rawDenom >= 0.0) 1e-4 else -1e-4
        } else {
            rawDenom
        }
        val nVal = (cieX - 0.3320) / safeDenom
        val cct = (449.0 * nVal * nVal * nVal + 3525.0 * nVal * nVal + 6823.3 * nVal + 5520.33)
            .toInt().coerceIn(1500, 25000)

        // Dominant visible wavelength heuristic via RGB spectral centroid [440..660 nm]
        val wSum = (rNorm + gNorm + bNorm).coerceAtLeast(1e-5)
        val domNm = ((645.0 * rNorm + 532.0 * gNorm + 455.0 * bNorm) / wSum).toInt().coerceIn(430, 680)

        val intensity = ((0.299 * rMean + 0.587 * gMean + 0.114 * bMean)).toFloat().coerceAtLeast(0.5f)
        val absorbance: Float
        val transmittancePct: Float
        if (referenceI0 != null && referenceI0 > 2f) {
            val ratio = (intensity / referenceI0).coerceIn(0.001f, 1.0f)
            absorbance = (-log10(ratio.toDouble())).toFloat().coerceAtLeast(0f)
            transmittancePct = (ratio * 100f).coerceIn(0.1f, 100f)
        } else {
            absorbance = 0f
            transmittancePct = 100f
        }

        return OpticalSpectrometerReading(
            meanRed = rMean.toInt().coerceIn(0, 255),
            meanGreen = gMean.toInt().coerceIn(0, 255),
            meanBlue = bMean.toInt().coerceIn(0, 255),
            cieX = cieX,
            cieY = cieY,
            correlatedColorTempK = cct,
            estimatedWavelengthNm = domNm,
            intensityI = intensity,
            beerLambertAbsorbance = absorbance,
            transmittancePct = transmittancePct,
            hasWhiteReference = referenceI0 != null
        )
    }

    /**
     * Converts Android CameraX YUV_420_888 center ROI planes into mean (R, G, B) in [0..255].
     */
    fun extractCenterRoiRgbFromYuv(
        yBuf: java.nio.ByteBuffer,
        uBuf: java.nio.ByteBuffer,
        vBuf: java.nio.ByteBuffer,
        yRowStride: Int,
        uvRowStride: Int,
        uvPixelStride: Int,
        width: Int,
        height: Int
    ): Triple<Float, Float, Float> {
        val xStart = (width * 3) / 8
        val xEnd = (width * 5) / 8
        val yStart = (height * 3) / 8
        val yEnd = (height * 5) / 8

        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var count = 0

        var y = yStart
        while (y < yEnd) {
            var x = xStart
            while (x < xEnd) {
                val yIdx = y * yRowStride + x
                val uvIdx = (y / 2) * uvRowStride + (x / 2) * uvPixelStride
                if (yIdx in 0 until yBuf.limit() && uvIdx in 0 until uBuf.limit() && uvIdx in 0 until vBuf.limit()) {
                    val yVal = (yBuf.get(yIdx).toInt() and 0xFF).toDouble()
                    val uVal = (uBuf.get(uvIdx).toInt() and 0xFF) - 128.0
                    val vVal = (vBuf.get(uvIdx).toInt() and 0xFF) - 128.0

                    val r = (yVal + 1.402 * vVal).coerceIn(0.0, 255.0)
                    val g = (yVal - 0.344136 * uVal - 0.714136 * vVal).coerceIn(0.0, 255.0)
                    val b = (yVal + 1.772 * uVal).coerceIn(0.0, 255.0)

                    sumR += r
                    sumG += g
                    sumB += b
                    count++
                }
                x += 4
            }
            y += 4
        }
        return if (count > 0) {
            Triple((sumR / count).toFloat(), (sumG / count).toFloat(), (sumB / count).toFloat())
        } else {
            Triple(0f, 0f, 0f)
        }
    }
}
