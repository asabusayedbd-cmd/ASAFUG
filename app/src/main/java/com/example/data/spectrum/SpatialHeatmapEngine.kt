package com.example.data.spectrum

import com.example.data.physics.AdvancedSignalMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt

enum class HeatmapLayer(val labelBn: String, val labelEn: String) {
    MAGNETIC_DELTA("চৌম্বক ΔB (μT)", "Magnetic ΔB (μT)"),
    RF_RSSI("আরএফ সিগন্যাল (dBm)", "RF Signal (dBm)"),
    ACOUSTIC_DB("শব্দ তীব্রতা (dB)", "Acoustic (dB)")
}

data class SpatialGridCell(
    val gridX: Int,
    val gridY: Int,
    val centerXMeters: Float,
    val centerYMeters: Float,
    val magDeltaUt: Float,
    val rfDbm: Float,
    val soundDb: Float,
    val sampleCount: Int,
    val lat: Double?,
    val lon: Double?
)

data class SpatialHeatmapState(
    val cells: List<SpatialGridCell> = emptyList(),
    val currentXMeters: Float = 0f,
    val currentYMeters: Float = 0f,
    val totalSamples: Int = 0
)

/**
 * 2D Meter-Resolution Spatial Field Heatmap Engine driven by real PDR/GPS displacement
 * and real Magnetometer ΔB, RF RSSI, and Acoustic dB measurements.
 */
class SpatialHeatmapEngine {

    private val gridResolutionMeters = 0.75f
    private val cellMap = LinkedHashMap<Long, SpatialGridCell>()
    private var totalSampleCount = 0

    private val _state = MutableStateFlow(SpatialHeatmapState())
    val state: StateFlow<SpatialHeatmapState> = _state.asStateFlow()

    fun recordSample(
        xMeters: Float,
        yMeters: Float,
        magDeltaUt: Float,
        rfDbm: Float?,
        soundDb: Float?,
        lat: Double?,
        lon: Double?
    ) {
        val gx = (xMeters / gridResolutionMeters).roundToInt()
        val gy = (yMeters / gridResolutionMeters).roundToInt()
        val key = (gx.toLong() shl 32) or (gy.toLong() and 0xFFFFFFFFL)

        val existing = cellMap[key]
        val validRf = rfDbm?.takeIf { it in -120f..-10f } ?: existing?.rfDbm ?: -95f
        val validSound = soundDb?.takeIf { it > 0f } ?: existing?.soundDb ?: 0f

        val updated = if (existing == null) {
            if (cellMap.size >= 400) {
                val oldestKey = cellMap.keys.firstOrNull()
                if (oldestKey != null) cellMap.remove(oldestKey)
            }
            SpatialGridCell(
                gridX = gx,
                gridY = gy,
                centerXMeters = gx * gridResolutionMeters,
                centerYMeters = gy * gridResolutionMeters,
                magDeltaUt = magDeltaUt,
                rfDbm = validRf,
                soundDb = validSound,
                sampleCount = 1,
                lat = lat,
                lon = lon
            )
        } else {
            val n = existing.sampleCount + 1
            existing.copy(
                magDeltaUt = ((existing.magDeltaUt * existing.sampleCount) + magDeltaUt) / n,
                rfDbm = ((existing.rfDbm * existing.sampleCount) + validRf) / n,
                soundDb = ((existing.soundDb * existing.sampleCount) + validSound) / n,
                sampleCount = n,
                lat = lat ?: existing.lat,
                lon = lon ?: existing.lon
            )
        }
        cellMap[key] = updated
        totalSampleCount++

        _state.value = SpatialHeatmapState(
            cells = cellMap.values.toList(),
            currentXMeters = xMeters,
            currentYMeters = yMeters,
            totalSamples = totalSampleCount
        )
    }

    fun clear() {
        cellMap.clear()
        totalSampleCount = 0
        _state.value = SpatialHeatmapState()
    }

    fun exportGeoJson(originLat: Double, originLon: Double, hasGpsOrigin: Boolean): String {
        val cells = _state.value.cells
        val features = cells.joinToString(",\n") { c ->
            val pointLat = c.lat ?: if (hasGpsOrigin) originLat + (c.centerYMeters / 111320.0) else c.centerYMeters.toDouble()
            val pointLon = c.lon ?: if (hasGpsOrigin) {
                val cosLat = cos(Math.toRadians(originLat)).coerceAtLeast(0.01)
                originLon + (c.centerXMeters / (111320.0 * cosLat))
            } else {
                c.centerXMeters.toDouble()
            }
            String.format(
                Locale.US,
                """    {
      "type": "Feature",
      "geometry": { "type": "Point", "coordinates": [%.6f, %.6f] },
      "properties": {
        "local_x_m": %.2f,
        "local_y_m": %.2f,
        "mag_delta_ut": %.2f,
        "rf_rssi_dbm": %.1f,
        "sound_spl_db": %.1f,
        "samples": %d
      }
    }""",
                pointLon,
                pointLat,
                c.centerXMeters,
                c.centerYMeters,
                c.magDeltaUt,
                c.rfDbm,
                c.soundDb,
                c.sampleCount
            )
        }
        val body = """
{
  "type": "FeatureCollection",
  "features": [
$features
  ]
}""".trimIndent()
        val sha = AdvancedSignalMath.computeSha256Hex(body)
        return """
{
  "omnisense_sha256": "$sha",
  "grid_resolution_m": $gridResolutionMeters,
  "feature_collection": $body
}""".trimIndent()
    }
}
