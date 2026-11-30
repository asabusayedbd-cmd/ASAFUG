package com.example.data.mesh

import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow

/**
 * Pure-Kotlin binary codec, UTF-8 safe chunker, CRC-8 verifier, and multi-hop TTL reassembler
 * for Phone-Only Off-Grid BLE Mesh messaging (~100-400m per hop on Coded PHY, ~30-100m Legacy).
 *
 * Service UUID (16-bit 0xFFF1): "0000FFF1-0000-1000-8000-00805F9B34FB"
 * Legacy BLE AD budget: 3B Flags + 4B AD ServiceData16 Header = 7B overhead -> 24B payload max.
 */
object BleMeshPacketCodec {

    const val MESH_SERVICE_UUID_STRING = "0000FFF1-0000-1000-8000-00805F9B34FB"
    const val MAX_LEGACY_CHUNK_BYTES = 15 // 9B header + 15B UTF-8 = 24B exact
    const val MAX_LEGACY_CHUNKS = 15
    const val MAX_EXTENDED_PAYLOAD_BYTES = 180

    private const val TYPE_DATA_MASK = 0x80
    private const val FLAG_SOS = 0x20
    private const val FLAG_RELAYED = 0x10

    data class DecodedChunk(
        val msgId: Int,
        val senderId: String,
        val ttl: Int,
        val isSos: Boolean,
        val isRelayed: Boolean,
        val chunkIndex: Int,
        val totalChunks: Int,
        val payloadBytes: ByteArray
    )

    data class DecodedPresence(
        val senderId: String,
        val isTabOpen: Boolean,
        val isAccepterArmed: Boolean,
        val supportsCodedPhy: Boolean,
        val seq: Int,
        val callsign: String
    )

    data class ReassembledMessage(
        val msgKey: String,
        val msgId: Int,
        val senderId: String,
        val text: String,
        val isSos: Boolean,
        val isRelayed: Boolean,
        val ttlRemaining: Int
    )

    fun sanitizeNodeId(raw: String): String {
        val clean = raw.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
        return clean.take(4).padEnd(4, '0')
    }

    fun computeCrc8(bytes: ByteArray): Int {
        var crc = 0x00
        for (b in bytes) {
            crc = crc xor (b.toInt() and 0xFF)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x80) != 0) {
                    ((crc shl 1) xor 0x07) and 0xFF
                } else {
                    (crc shl 1) and 0xFF
                }
            }
        }
        return crc and 0xFF
    }

    /**
     * Splits UTF-8 text cleanly along Unicode codepoint boundaries so Bangla/multi-byte text
     * never breaks across BLE advertisement chunks.
     */
    fun splitUtf8Safe(text: String, maxBytesPerChunk: Int = MAX_LEGACY_CHUNK_BYTES): List<ByteArray> {
        if (text.isEmpty()) return listOf(ByteArray(0))
        val chunks = mutableListOf<ByteArray>()
        val current = StringBuilder()
        var currentByteLen = 0

        var idx = 0
        while (idx < text.length) {
            val cp = text.codePointAt(idx)
            val charCount = Character.charCount(cp)
            val piece = text.substring(idx, idx + charCount)
            val pieceBytes = piece.toByteArray(StandardCharsets.UTF_8).size

            if (currentByteLen + pieceBytes > maxBytesPerChunk && current.isNotEmpty()) {
                chunks.add(current.toString().toByteArray(StandardCharsets.UTF_8))
                current.clear()
                currentByteLen = 0
                if (chunks.size >= MAX_LEGACY_CHUNKS) break
            }
            if (pieceBytes <= maxBytesPerChunk) {
                current.append(piece)
                currentByteLen += pieceBytes
            }
            idx += charCount
        }
        if (current.isNotEmpty() && chunks.size < MAX_LEGACY_CHUNKS) {
            chunks.add(current.toString().toByteArray(StandardCharsets.UTF_8))
        }
        return if (chunks.isEmpty()) listOf(ByteArray(0)) else chunks
    }

    /**
     * Encodes a message into 1..15 Legacy BLE ServiceData frames (each <= 24 bytes).
     */
    fun encodeLegacyChunks(
        msgId: Int,
        senderId: String,
        text: String,
        isSos: Boolean,
        ttl: Int,
        isRelayed: Boolean = false
    ): List<ByteArray> {
        val safeSender = sanitizeNodeId(senderId).toByteArray(StandardCharsets.US_ASCII)
        val clampedTtl = ttl.coerceIn(0, 7)
        val header = TYPE_DATA_MASK or
            (if (isSos) FLAG_SOS else 0) or
            (if (isRelayed) FLAG_RELAYED else 0) or
            clampedTtl

        val slices = splitUtf8Safe(text, MAX_LEGACY_CHUNK_BYTES)
        val total = slices.size.coerceIn(1, MAX_LEGACY_CHUNKS)

        return slices.mapIndexed { chunkIdx, slice ->
            val idHi = (msgId ushr 8) and 0xFF
            val idLo = msgId and 0xFF
            val chunkMeta = ((chunkIdx and 0x0F) shl 4) or (total and 0x0F)

            val crcInput = ByteArray(8 + slice.size)
            crcInput[0] = header.toByte()
            crcInput[1] = idHi.toByte()
            crcInput[2] = idLo.toByte()
            crcInput[3] = chunkMeta.toByte()
            System.arraycopy(safeSender, 0, crcInput, 4, 4)
            System.arraycopy(slice, 0, crcInput, 8, slice.size)
            val crc = computeCrc8(crcInput)

            ByteArray(9 + slice.size).apply {
                this[0] = header.toByte()
                this[1] = idHi.toByte()
                this[2] = idLo.toByte()
                this[3] = chunkMeta.toByte()
                this[4] = crc.toByte()
                System.arraycopy(safeSender, 0, this, 5, 4)
                System.arraycopy(slice, 0, this, 9, slice.size)
            }
        }
    }

    /**
     * Encodes a single-shot Extended Advertising frame (for BLE 5.0 LE Coded PHY 100-400m).
     */
    fun encodeExtendedSingleFrame(
        msgId: Int,
        senderId: String,
        text: String,
        isSos: Boolean,
        ttl: Int,
        isRelayed: Boolean = false
    ): ByteArray {
        val safeSender = sanitizeNodeId(senderId).toByteArray(StandardCharsets.US_ASCII)
        val clampedTtl = ttl.coerceIn(0, 7)
        val header = 0xE0 or
            (if (isSos) 0x10 else 0x00) or
            (if (isRelayed) 0x08 else 0x00) or
            clampedTtl

        val rawBytes = text.toByteArray(StandardCharsets.UTF_8)
        val payload = if (rawBytes.size > MAX_EXTENDED_PAYLOAD_BYTES) {
            splitUtf8Safe(text, MAX_EXTENDED_PAYLOAD_BYTES).first()
        } else rawBytes

        val idHi = (msgId ushr 8) and 0xFF
        val idLo = msgId and 0xFF

        val crcInput = ByteArray(7 + payload.size)
        crcInput[0] = header.toByte()
        crcInput[1] = idHi.toByte()
        crcInput[2] = idLo.toByte()
        System.arraycopy(safeSender, 0, crcInput, 3, 4)
        System.arraycopy(payload, 0, crcInput, 7, payload.size)
        val crc = computeCrc8(crcInput)

        return ByteArray(8 + payload.size).apply {
            this[0] = header.toByte()
            this[1] = idHi.toByte()
            this[2] = idLo.toByte()
            this[3] = crc.toByte()
            System.arraycopy(safeSender, 0, this, 4, 4)
            System.arraycopy(payload, 0, this, 8, payload.size)
        }
    }

    fun encodePresenceHeartbeat(
        senderId: String,
        isTabOpen: Boolean,
        isAccepterArmed: Boolean,
        supportsCodedPhy: Boolean,
        seq: Int,
        callsign: String
    ): ByteArray {
        val safeSender = sanitizeNodeId(senderId).toByteArray(StandardCharsets.US_ASCII)
        val header = 0xC0 or
            (if (isTabOpen) 0x01 else 0x00) or
            (if (isAccepterArmed) 0x02 else 0x00) or
            (if (supportsCodedPhy) 0x04 else 0x00)

        val labelBytes = splitUtf8Safe(callsign.trim(), 12).firstOrNull() ?: ByteArray(0)
        val crcInput = ByteArray(6 + labelBytes.size)
        crcInput[0] = header.toByte()
        System.arraycopy(safeSender, 0, crcInput, 1, 4)
        crcInput[5] = (seq and 0xFF).toByte()
        System.arraycopy(labelBytes, 0, crcInput, 6, labelBytes.size)
        val crc = computeCrc8(crcInput)

        return ByteArray(7 + labelBytes.size).apply {
            this[0] = header.toByte()
            this[1] = crc.toByte()
            System.arraycopy(safeSender, 0, this, 2, 4)
            this[6] = (seq and 0xFF).toByte()
            System.arraycopy(labelBytes, 0, this, 7, labelBytes.size)
        }
    }

    fun decodePacket(bytes: ByteArray): Any? {
        if (bytes.size < 7) return null
        val header = bytes[0].toInt() and 0xFF
        val topNibble = header and 0xF0

        // 1. Presence Heartbeat (0xC0..0xC7)
        if ((header and 0xF8) == 0xC0) {
            val crcRecv = bytes[1].toInt() and 0xFF
            val senderBytes = bytes.copyOfRange(2, 6)
            val seq = bytes[6].toInt() and 0xFF
            val labelBytes = bytes.copyOfRange(7, bytes.size)

            val crcInput = ByteArray(6 + labelBytes.size)
            crcInput[0] = header.toByte()
            System.arraycopy(senderBytes, 0, crcInput, 1, 4)
            crcInput[5] = seq.toByte()
            System.arraycopy(labelBytes, 0, crcInput, 6, labelBytes.size)
            if (computeCrc8(crcInput) != crcRecv) return null

            return DecodedPresence(
                senderId = String(senderBytes, StandardCharsets.US_ASCII),
                isTabOpen = (header and 0x01) != 0,
                isAccepterArmed = (header and 0x02) != 0,
                supportsCodedPhy = (header and 0x04) != 0,
                seq = seq,
                callsign = String(labelBytes, StandardCharsets.UTF_8).ifBlank {
                    String(senderBytes, StandardCharsets.US_ASCII)
                }
            )
        }

        // 2. Extended Single Frame (0xE0..0xFF)
        if ((header and 0xE0) == 0xE0) {
            if (bytes.size < 8) return null
            val msgId = ((bytes[1].toInt() and 0xFF) shl 8) or (bytes[2].toInt() and 0xFF)
            val crcRecv = bytes[3].toInt() and 0xFF
            val senderBytes = bytes.copyOfRange(4, 8)
            val payload = bytes.copyOfRange(8, bytes.size)

            val crcInput = ByteArray(7 + payload.size)
            crcInput[0] = header.toByte()
            crcInput[1] = bytes[1]
            crcInput[2] = bytes[2]
            System.arraycopy(senderBytes, 0, crcInput, 3, 4)
            System.arraycopy(payload, 0, crcInput, 7, payload.size)
            if (computeCrc8(crcInput) != crcRecv) return null

            return DecodedChunk(
                msgId = msgId,
                senderId = String(senderBytes, StandardCharsets.US_ASCII),
                ttl = header and 0x07,
                isSos = (header and 0x10) != 0,
                isRelayed = (header and 0x08) != 0,
                chunkIndex = 0,
                totalChunks = 1,
                payloadBytes = payload
            )
        }

        // 3. Legacy Chunked Packet (top 2 bits == 0b10 -> 0x80..0xBF)
        if ((header and 0xC0) == TYPE_DATA_MASK) {
            if (bytes.size < 9) return null
            val msgId = ((bytes[1].toInt() and 0xFF) shl 8) or (bytes[2].toInt() and 0xFF)
            val chunkMeta = bytes[3].toInt() and 0xFF
            val chunkIndex = (chunkMeta ushr 4) and 0x0F
            val totalChunks = chunkMeta and 0x0F
            if (totalChunks !in 1..MAX_LEGACY_CHUNKS || chunkIndex >= totalChunks) return null

            val crcRecv = bytes[4].toInt() and 0xFF
            val senderBytes = bytes.copyOfRange(5, 9)
            val payload = bytes.copyOfRange(9, bytes.size)

            val crcInput = ByteArray(8 + payload.size)
            crcInput[0] = header.toByte()
            crcInput[1] = bytes[1]
            crcInput[2] = bytes[2]
            crcInput[3] = bytes[3]
            System.arraycopy(senderBytes, 0, crcInput, 4, 4)
            System.arraycopy(payload, 0, crcInput, 8, payload.size)
            if (computeCrc8(crcInput) != crcRecv) return null

            return DecodedChunk(
                msgId = msgId,
                senderId = String(senderBytes, StandardCharsets.US_ASCII),
                ttl = header and 0x07,
                isSos = (header and FLAG_SOS) != 0,
                isRelayed = (header and FLAG_RELAYED) != 0,
                chunkIndex = chunkIndex,
                totalChunks = totalChunks,
                payloadBytes = payload
            )
        }

        return null
    }

    /**
     * Outdoor log-distance BLE path-loss estimate tailored for mesh hop telemetry.
     */
    fun estimateHopDistanceMeters(rssiDbm: Int, isCodedPhy: Boolean = false): Float {
        val txAt1m = if (isCodedPhy) -52f else -58f
        val n = if (isCodedPhy) 2.2f else 2.6f
        val exp = ((txAt1m - rssiDbm) / (10f * n)).toDouble()
        return 10.0.pow(exp).toFloat().coerceIn(0.3f, 500f)
    }
}

/**
 * Stateful multi-chunk reassembler with duplicate message suppression so mesh broadcasts
 * never re-trigger infinite loops or duplicate vault entries.
 */
class BleMeshReassembler(private val localNodeId: String) {

    private data class AssemblyBuffer(
        val totalChunks: Int,
        val isSos: Boolean,
        val isRelayed: Boolean,
        val ttl: Int,
        val chunks: MutableMap<Int, ByteArray> = mutableMapOf(),
        val createdAtMs: Long = System.currentTimeMillis()
    )

    private val pendingBuffers = ConcurrentHashMap<String, AssemblyBuffer>()
    private val completedMsgKeys = ConcurrentHashMap<String, Long>()

    fun ingest(chunk: BleMeshPacketCodec.DecodedChunk): BleMeshPacketCodec.ReassembledMessage? {
        if (chunk.senderId.equals(localNodeId, ignoreCase = true)) {
            return null // Ignore echoes of our own node broadcasts
        }

        val msgKey = "${chunk.senderId}:${chunk.msgId}"
        val now = System.currentTimeMillis()
        // Prune stale buffers > 90s and completed cache > 5 minutes
        pendingBuffers.entries.removeIf { (now - it.value.createdAtMs) > 90_000L }
        completedMsgKeys.entries.removeIf { (now - it.value) > 300_000L }

        if (completedMsgKeys.containsKey(msgKey)) {
            return null
        }

        if (chunk.totalChunks == 1) {
            completedMsgKeys[msgKey] = now
            val text = String(chunk.payloadBytes, StandardCharsets.UTF_8)
            return BleMeshPacketCodec.ReassembledMessage(
                msgKey = msgKey,
                msgId = chunk.msgId,
                senderId = chunk.senderId,
                text = text,
                isSos = chunk.isSos,
                isRelayed = chunk.isRelayed,
                ttlRemaining = chunk.ttl
            )
        }

        val buf = pendingBuffers.getOrPut(msgKey) {
            AssemblyBuffer(
                totalChunks = chunk.totalChunks,
                isSos = chunk.isSos,
                isRelayed = chunk.isRelayed,
                ttl = chunk.ttl
            )
        }
        buf.chunks[chunk.chunkIndex] = chunk.payloadBytes

        if (buf.chunks.size >= buf.totalChunks) {
            val totalSize = (0 until buf.totalChunks).sumOf { buf.chunks[it]?.size ?: 0 }
            val merged = ByteArray(totalSize)
            var offset = 0
            for (i in 0 until buf.totalChunks) {
                val part = buf.chunks[i] ?: return null
                System.arraycopy(part, 0, merged, offset, part.size)
                offset += part.size
            }
            pendingBuffers.remove(msgKey)
            completedMsgKeys[msgKey] = now

            return BleMeshPacketCodec.ReassembledMessage(
                msgKey = msgKey,
                msgId = chunk.msgId,
                senderId = chunk.senderId,
                text = String(merged, StandardCharsets.UTF_8),
                isSos = buf.isSos,
                isRelayed = buf.isRelayed,
                ttlRemaining = buf.ttl
            )
        }

        return null
    }
}
