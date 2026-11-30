package com.example.data.telemetry

import com.example.data.model.EnvironmentalData
import com.example.data.model.KinematicsData
import com.example.data.physics.AdvancedSignalMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class BlackBoxFrame(
    val timestampMs: Long,
    val hasGpsFix: Boolean,
    val lat: Double,
    val lon: Double,
    val altM: Double,
    val speedMps: Float,
    val headingDeg: Float,
    val pressureHpa: Float,
    val magUt: Float,
    val soundDb: Float,
    val vibRms: Float,
    val vibHz: Float,
    val pgaG: Float,
    val nearbyCount: Int
)

data class BlackBoxState(
    val isRecording: Boolean = false,
    val frameCount: Int = 0,
    val durationSec: Long = 0L,
    val sha256Seal: String = ""
)

/**
 * Tamper-Evident Multi-Sensor Black-Box Flight Recorder.
 * Logs synchronous sensor frames and exports CSV, GPX, and GeoJSON payloads sealed with SHA-256.
 */
class BlackBoxRecorder {

    private val frames = ArrayList<BlackBoxFrame>(512)
    private var startTimestampMs = 0L

    private val _state = MutableStateFlow(BlackBoxState())
    val state: StateFlow<BlackBoxState> = _state.asStateFlow()

    fun toggleRecording() {
        if (_state.value.isRecording) {
            stopRecording()
        } else {
            startRecording()
        }
    }

    fun startRecording() {
        frames.clear()
        startTimestampMs = System.currentTimeMillis()
        _state.value = BlackBoxState(isRecording = true, frameCount = 0, durationSec = 0L, sha256Seal = "")
    }

    fun stopRecording() {
        val seal = if (frames.isNotEmpty()) AdvancedSignalMath.computeSha256Hex(exportCsvBodyOnly()) else ""
        _state.value = _state.value.copy(isRecording = false, sha256Seal = seal)
    }

    fun clear() {
        frames.clear()
        _state.value = BlackBoxState()
    }

    fun recordFrame(env: EnvironmentalData, kin: KinematicsData, nearbyCount: Int) {
        if (!_state.value.isRecording) return
        if (frames.size >= 3600) frames.removeAt(0)

        val now = System.currentTimeMillis()
        frames.add(
            BlackBoxFrame(
                timestampMs = now,
                hasGpsFix = kin.hasGpsFix,
                lat = kin.latitude,
                lon = kin.longitude,
                altM = kin.altitudeGpsMeters,
                speedMps = kin.fusedSpeedMps,
                headingDeg = kin.azimuthYawDeg,
                pressureHpa = env.pressureHpa,
                magUt = env.totalMagneticFieldUf,
                soundDb = env.soundLevelDb,
                vibRms = kin.vibrationRmsMps2,
                vibHz = kin.vibrationPeakHz,
                pgaG = kin.peakGroundAccPgaG,
                nearbyCount = nearbyCount
            )
        )

        val dur = ((now - startTimestampMs) / 1000L).coerceAtLeast(0L)
        _state.value = _state.value.copy(
            frameCount = frames.size,
            durationSec = dur
        )
    }

    private fun exportCsvBodyOnly(): String {
        val sb = StringBuilder()
        sb.append("timestamp_ms,lat,lon,alt_m,speed_mps,heading_deg,pressure_hpa,mag_ut,sound_db,vib_rms,vib_hz,pga_g,nearby_devices\n")
        for (f in frames) {
            val latStr = if (f.hasGpsFix) String.format(Locale.US, "%.6f", f.lat) else ""
            val lonStr = if (f.hasGpsFix) String.format(Locale.US, "%.6f", f.lon) else ""
            sb.append(
                String.format(
                    Locale.US,
                    "%d,%s,%s,%.2f,%.3f,%.1f,%.2f,%.2f,%.1f,%.3f,%.1f,%.4f,%d\n",
                    f.timestampMs, latStr, lonStr, f.altM, f.speedMps, f.headingDeg,
                    f.pressureHpa, f.magUt, f.soundDb, f.vibRms, f.vibHz, f.pgaG, f.nearbyCount
                )
            )
        }
        return sb.toString()
    }

    fun exportSealedCsv(): String {
        val body = exportCsvBodyOnly()
        val sha = AdvancedSignalMath.computeSha256Hex(body)
        return "# OMNISENSE BLACK-BOX SESSION LOG\n# SHA-256: $sha\n# FRAMES: ${frames.size}\n$body"
    }

    fun exportGpx(): String {
        val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val trkpts = frames.filter { it.hasGpsFix }.joinToString("\n") { f ->
            val timeStr = isoFormat.format(Date(f.timestampMs))
            String.format(
                Locale.US,
                """      <trkpt lat="%.6f" lon="%.6f"><ele>%.2f</ele><time>%s</time><extensions><speed>%.2f</speed></extensions></trkpt>""",
                f.lat, f.lon, f.altM, timeStr, f.speedMps
            )
        }
        return """<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="OmniSense Physics Lab">
  <trk>
    <name>OmniSense Black-Box Track</name>
    <trkseg>
$trkpts
    </trkseg>
  </trk>
</gpx>"""
    }

    fun exportSecurityAuditReport(
        threats: List<com.example.data.spectrum.ClassifiedThreatItem>,
        cctvNodes: List<com.example.data.security.CctvLanNode>,
        lat: Double,
        lon: Double,
        hasGps: Boolean
    ): String {
        val sb = StringBuilder()
        sb.append("type,id,name,category,address,threat_level,freq_mhz,rssi_dbm,dist_m,details\n")
        for (t in threats) {
            sb.append(
                String.format(
                    Locale.US,
                    "THREAT,\"%s\",\"%s\",%s,\"%s\",%s,%.1f,%.1f,%.2f,\"%s\"\n",
                    t.id,
                    t.name.replace("\"", "'"),
                    t.category,
                    t.address,
                    t.threatLevel,
                    t.frequencyMhz,
                    t.rssi,
                    t.distanceMeters,
                    t.details.replace("\"", "'")
                )
            )
        }
        for (c in cctvNodes) {
            sb.append(
                String.format(
                    Locale.US,
                    "CCTV_LAN,\"%s\",\"%s\",%s,\"%s\",CONFIRMED_%s,0,0,0,\"Ports:%s | %s\"\n",
                    c.ipAddress,
                    c.vendorName.ifBlank { "LAN Node" }.replace("\"", "'"),
                    if (c.isConfirmedCamera) "CAMERA" else "LAN_HOST",
                    c.macAddress.ifBlank { c.ipAddress },
                    c.confidenceScore,
                    c.openCameraPorts.joinToString(";"),
                    c.bannerInfo.replace("\"", "'")
                )
            )
        }
        val body = sb.toString()
        val sha = AdvancedSignalMath.computeSha256Hex(body)
        val gpsLine = if (hasGps) String.format(Locale.US, "%.6f, %.6f", lat, lon) else "NO_GPS_FIX"
        return "# OMNISENSE SECURITY & CCTV AUDIT REPORT\n# TIMESTAMP_MS: ${System.currentTimeMillis()}\n# GPS: $gpsLine\n# SHA-256: $sha\n$body"
    }
}
