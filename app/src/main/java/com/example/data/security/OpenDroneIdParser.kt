package com.example.data.security

import java.util.Locale

data class OpenDroneIdPayload(
    val droneId: String = "",
    val uaType: String = "",
    val droneLat: Double? = null,
    val droneLon: Double? = null,
    val altitudeMeters: Float? = null,
    val speedMps: Float? = null,
    val headingDeg: Float? = null,
    val operatorLat: Double? = null,
    val operatorLon: Double? = null
) {
    fun toSummary(): String {
        val parts = mutableListOf<String>()
        if (droneId.isNotBlank()) parts.add("ID:$droneId")
        if (uaType.isNotBlank()) parts.add(uaType)
        if (droneLat != null && droneLon != null) {
            parts.add(String.format(Locale.US, "%.5f,%.5f", droneLat, droneLon))
        }
        if (altitudeMeters != null) parts.add("${altitudeMeters.toInt()}m")
        if (speedMps != null) parts.add(String.format(Locale.US, "%.1fm/s", speedMps))
        return parts.joinToString(" | ")
    }
}

/**
 * Real ASTM F3411 / OpenDroneID Remote ID Binary Frame Parser (BLE Service UUID 0xFFFA).
 * Each OpenDroneID message block is 25 bytes (1 byte header + 24 bytes payload).
 */
object OpenDroneIdParser {

    fun parseBleServiceData(rawBytes: ByteArray): OpenDroneIdPayload? {
        if (rawBytes.size < 25) return null
        // Some BLE implementations prepend 1-byte message counter before the 25-byte block
        val startOffset = if (rawBytes.size == 26 || (rawBytes.size > 26 && (rawBytes[0].toInt() and 0xF0) == 0xF0 && (rawBytes[1].toInt() and 0xF0) == 0xF0)) {
            0
        } else if (rawBytes.size == 26) {
            1
        } else {
            0
        }

        val firstType = (rawBytes[startOffset].toInt() ushr 4) and 0x0F
        if (firstType == 0x0F && rawBytes.size >= startOffset + 28) {
            // Message Pack (0xF): byte[1] = single message size (25), byte[2] = count
            val msgSize = rawBytes[startOffset + 1].toInt() and 0xFF
            val msgCount = (rawBytes[startOffset + 2].toInt() and 0xFF).coerceAtMost(9)
            if (msgSize != 25 || msgCount <= 0) return null
            var acc = OpenDroneIdPayload()
            for (idx in 0 until msgCount) {
                val off = startOffset + 3 + idx * 25
                if (off + 25 <= rawBytes.size) {
                    acc = parseSingleBlock(rawBytes, off, acc)
                }
            }
            return acc
        }

        if (rawBytes.size >= startOffset + 25) {
            return parseSingleBlock(rawBytes, startOffset, OpenDroneIdPayload())
        }
        return null
    }

    private fun parseSingleBlock(bytes: ByteArray, offset: Int, current: OpenDroneIdPayload): OpenDroneIdPayload {
        val msgType = (bytes[offset].toInt() ushr 4) and 0x0F
        return when (msgType) {
            0x0 -> parseBasicId(bytes, offset, current)
            0x1 -> parseLocationVector(bytes, offset, current)
            0x4 -> parseSystemMsg(bytes, offset, current)
            else -> current
        }
    }

    private fun parseBasicId(bytes: ByteArray, off: Int, cur: OpenDroneIdPayload): OpenDroneIdPayload {
        val uaTypeCode = bytes[off + 1].toInt() and 0x0F
        val uaType = when (uaTypeCode) {
            1 -> "Aeroplane"
            2 -> "Multirotor/Helicopter"
            3 -> "Gyroplane"
            4 -> "Hybrid Lift"
            7 -> "Glider"
            else -> "UAV"
        }
        val idBytes = bytes.copyOfRange(off + 2, off + 22)
        val rawId = String(idBytes, Charsets.US_ASCII).trim { it <= ' ' || it == '\u0000' }
        return cur.copy(
            droneId = rawId.ifBlank { cur.droneId },
            uaType = uaType
        )
    }

    private fun parseLocationVector(bytes: ByteArray, off: Int, cur: OpenDroneIdPayload): OpenDroneIdPayload {
        val speedFlags = bytes[off + 1].toInt() and 0xFF
        val dirByte = bytes[off + 2].toInt() and 0xFF
        val speedByte = bytes[off + 3].toInt() and 0xFF
        val ewFlag = (speedFlags and 0x02) != 0
        val speedMult = if ((speedFlags and 0x01) != 0) 0.75f else 0.25f

        val headingDeg = if (dirByte <= 180) {
            (dirByte + if (ewFlag) 180 else 0).toFloat()
        } else null
        val speedMps = if (speedByte < 255) {
            if ((speedFlags and 0x01) != 0) 63.75f + speedByte * speedMult else speedByte * speedMult
        } else null

        val latInt = readInt32LE(bytes, off + 5)
        val lonInt = readInt32LE(bytes, off + 9)
        val lat = if (latInt != 0) latInt * 1e-7 else null
        val lon = if (lonInt != 0) lonInt * 1e-7 else null
        val validCoords = lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0

        val geoAltRaw = readUInt16LE(bytes, off + 15)
        val altM = if (geoAltRaw != 0xFFFF && geoAltRaw != 0) geoAltRaw * 0.5f - 1000f else null

        return cur.copy(
            droneLat = if (validCoords) lat else cur.droneLat,
            droneLon = if (validCoords) lon else cur.droneLon,
            altitudeMeters = altM ?: cur.altitudeMeters,
            speedMps = speedMps ?: cur.speedMps,
            headingDeg = headingDeg ?: cur.headingDeg
        )
    }

    private fun parseSystemMsg(bytes: ByteArray, off: Int, cur: OpenDroneIdPayload): OpenDroneIdPayload {
        val latInt = readInt32LE(bytes, off + 2)
        val lonInt = readInt32LE(bytes, off + 6)
        val lat = if (latInt != 0) latInt * 1e-7 else null
        val lon = if (lonInt != 0) lonInt * 1e-7 else null
        val valid = lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0
        return cur.copy(
            operatorLat = if (valid) lat else cur.operatorLat,
            operatorLon = if (valid) lon else cur.operatorLon
        )
    }

    private fun readInt32LE(b: ByteArray, i: Int): Int {
        return (b[i].toInt() and 0xFF) or
            ((b[i + 1].toInt() and 0xFF) shl 8) or
            ((b[i + 2].toInt() and 0xFF) shl 16) or
            ((b[i + 3].toInt() and 0xFF) shl 24)
    }

    private fun readUInt16LE(b: ByteArray, i: Int): Int {
        return (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)
    }
}
