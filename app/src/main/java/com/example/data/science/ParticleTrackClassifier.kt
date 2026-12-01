package com.example.data.science

import kotlin.math.atan
import kotlin.math.max
import kotlin.math.sqrt

enum class IonizingParticleClass(val code: String, val labelEn: String, val labelBn: String) {
    COSMIC_MUON("MUON", "Cosmic Muon Track", "কসমিক মিউয়ন ট্র্যাক"),
    ALPHA_RADON("ALPHA", "Alpha (Radon Core)", "আলফা কণা (রেডন)"),
    COMPTON_ELECTRON("GAMMA", "Compton e⁻ (Gamma)", "কম্পটন ইলেকট্রন (গামা)")
}

data class ParticleEventSummary(
    val particleClass: IonizingParticleClass,
    val pixelCount: Int,
    val totalEnergyY: Int,
    val peakY: Int,
    val eccentricity: Float,
    val estimatedZenithDeg: Float
)

/**
 * Pure-Kotlin 2D Spatial Connected-Component & Covariance Eigenvalue Solver
 * for CMOS dark-frame solid-state radiation particle spectroscopy.
 */
object ParticleTrackClassifier {

    /**
     * Classifies a sparse list of energized dark-frame pixels [(x, y, intensityY)]
     * into Connected-Component particle tracks using 2x2 PCA covariance eigenvalues.
     */
    fun classifyCluster(
        pixels: List<Triple<Int, Int, Int>>,
        siliconDepletionThicknessPx: Float = 4.0f
    ): ParticleEventSummary? {
        if (pixels.isEmpty()) return null
        var sumW = 0.0
        var meanX = 0.0
        var meanY = 0.0
        var peakY = 0
        var totalE = 0

        for ((x, y, intensity) in pixels) {
            val w = intensity.toDouble().coerceAtLeast(1.0)
            sumW += w
            meanX += x * w
            meanY += y * w
            totalE += intensity
            if (intensity > peakY) peakY = intensity
        }
        meanX /= sumW
        meanY /= sumW

        var sxx = 0.0
        var syy = 0.0
        var sxy = 0.0
        for ((x, y, intensity) in pixels) {
            val w = intensity.toDouble().coerceAtLeast(1.0) / sumW
            val dx = x - meanX
            val dy = y - meanY
            sxx += w * dx * dx
            syy += w * dy * dy
            sxy += w * dx * dy
        }

        // Exact 2x2 symmetric eigenvalue solution:
        // lambda = 0.5 * ((sxx + syy) +/- sqrt((sxx - syy)^2 + 4*sxy^2))
        val trace = sxx + syy
        val diff = sxx - syy
        val disc = sqrt(max(0.0, diff * diff + 4.0 * sxy * sxy))
        val lambda1 = 0.5 * (trace + disc)
        val lambda2 = max(0.0, 0.5 * (trace - disc))

        val eccentricity = if (lambda1 > 1e-6) {
            (1.0 - (lambda2 / lambda1)).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }

        // Track length L ~ sqrt(12 * lambda1) -> zenith angle theta = atan(L / depletion_depth)
        val trackLenPx = sqrt(12.0 * lambda1).toFloat()
        val zenithDeg = Math.toDegrees(atan((trackLenPx / siliconDepletionThicknessPx).toDouble())).toFloat()
            .coerceIn(0f, 89.5f)

        val particleClass = when {
            pixels.size >= 4 && eccentricity >= 0.78f -> IonizingParticleClass.COSMIC_MUON
            peakY >= 120 && eccentricity < 0.55f -> IonizingParticleClass.ALPHA_RADON
            else -> IonizingParticleClass.COMPTON_ELECTRON
        }

        return ParticleEventSummary(
            particleClass = particleClass,
            pixelCount = pixels.size,
            totalEnergyY = totalE,
            peakY = peakY,
            eccentricity = eccentricity,
            estimatedZenithDeg = zenithDeg
        )
    }

    /**
     * Extracts connected pixel clusters (within Chebyshev radius <= stepRadius) from sparse transient hits.
     */
    fun extractAndClassifyFrameHits(
        hits: List<Triple<Int, Int, Int>>,
        neighborRadius: Int = 4
    ): List<ParticleEventSummary> {
        if (hits.isEmpty()) return emptyList()
        val visited = BooleanArray(hits.size)
        val summaries = ArrayList<ParticleEventSummary>()

        for (i in hits.indices) {
            if (visited[i]) continue
            val cluster = ArrayList<Triple<Int, Int, Int>>()
            val queue = ArrayDeque<Int>()
            visited[i] = true
            queue.add(i)

            while (queue.isNotEmpty()) {
                val currIdx = queue.removeFirst()
                val curr = hits[currIdx]
                cluster.add(curr)
                for (j in hits.indices) {
                    if (!visited[j]) {
                        val other = hits[j]
                        if (kotlin.math.abs(curr.first - other.first) <= neighborRadius &&
                            kotlin.math.abs(curr.second - other.second) <= neighborRadius
                        ) {
                            visited[j] = true
                            queue.add(j)
                        }
                    }
                }
            }
            classifyCluster(cluster)?.let { summaries.add(it) }
        }
        return summaries
    }
}
