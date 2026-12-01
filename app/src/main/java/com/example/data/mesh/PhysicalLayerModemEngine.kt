package com.example.data.mesh

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class AcousticModemBand(val f0Hz: Double, val f1Hz: Double, val syncHz: Double, val labelEn: String, val labelBn: String) {
    ULTRASONIC(18_200.0, 19_200.0, 17_400.0, "Ultrasonic (18.2/19.2 kHz)", "আল্ট্রাসনিক (নীরব তরঙ্গ)"),
    AUDIBLE_ROBUST(2_400.0, 3_200.0, 1_800.0, "Audible Lab (2.4/3.2 kHz)", "শ্রবণযোগ্য টেস্ট (২.৪/৩.২ kHz)")
}

data class PhysicalModemState(
    val selectedBand: AcousticModemBand = AcousticModemBand.ULTRASONIC,
    val isAcousticTxActive: Boolean = false,
    val isAcousticRxListening: Boolean = false,
    val lastAcousticRxMessage: String = "",
    val lastAcousticCrcOk: Boolean = false,
    val acousticRxFrameCount: Int = 0,
    val isLiFiTxActive: Boolean = false,
    val liFiTxProgress: Float = 0f,
    val isLiFiRxActive: Boolean = false,
    val liFiDecodedText: String = "",
    val liFiBaselineLux: Float = 0f,
    val statusNote: String = ""
)

/**
 * Pure Hardware Physical-Layer Off-Grid Modems (Zero Internet, Zero Bluetooth, Zero Wi-Fi):
 * 1) Acoustic BFSK Modem: Encodes UTF-8 payloads with Sync Preamble + Length + CRC-8 over Speaker -> Mic via Goertzel DFT.
 * 2) Optical Li-Fi Flashlight Torch Modem: Blinks Morse/OOK pulses via CameraManager Torch LED and decodes via Photodiode Lux.
 */
class PhysicalLayerModemEngine(private val context: Context) {

    private val _state = MutableStateFlow(PhysicalModemState())
    val state: StateFlow<PhysicalModemState> = _state.asStateFlow()

    private var acousticTxJob: Job? = null
    private var acousticRxJob: Job? = null
    private var liFiTxJob: Job? = null

    // Li-Fi Receiver state fed from SensorManagerHub TYPE_LIGHT
    private var liFiBaselineLux = 10f
    private var liFiPulseHigh = false
    private var liFiEdgeStartMs = 0L
    private var liFiLastGapMs = 0L
    private val currentMorseSymbol = StringBuilder()
    private val decodedLiFiBuffer = StringBuilder()

    fun setBand(band: AcousticModemBand) {
        _state.value = _state.value.copy(selectedBand = band)
    }

    fun transmitAcousticPacket(scope: CoroutineScope, message: String) {
        val clean = message.trim().take(48)
        if (clean.isEmpty()) return
        acousticTxJob?.cancel()
        val band = _state.value.selectedBand
        acousticTxJob = scope.launch(Dispatchers.IO) {
            val sr = 44100
            val pcm = encodeFskPacketToPcm(clean.toByteArray(Charsets.UTF_8), band, sr)
            _state.value = _state.value.copy(
                isAcousticTxActive = true,
                statusNote = "TX ${clean.length}B @ ${band.f0Hz.toInt()}/${band.f1Hz.toInt()} Hz"
            )
            var track: AudioTrack? = null
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    sr,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(pcm.size * 2)

                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(minBuf, pcm.size * 2))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()
                val durationMs = (pcm.size * 1000L) / sr
                delay(durationMs + 120L)
            } catch (e: Exception) {
                _state.value = _state.value.copy(statusNote = e.message ?: "AudioTrack TX error")
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Exception) {}
                _state.value = _state.value.copy(isAcousticTxActive = false)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun toggleAcousticRx(scope: CoroutineScope) {
        if (acousticRxJob?.isActive == true) {
            stopAcousticRx()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            _state.value = _state.value.copy(statusNote = "Mic permission required for Acoustic RX")
            return
        }

        acousticRxJob = scope.launch(Dispatchers.IO) {
            val sr = 44100
            val bitSamples = (sr * BIT_DURATION_MS) / 1000 // ~45 ms = 1984 samples
            val minBuf = AudioRecord.getMinBufferSize(
                sr,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(bitSamples * 4)

            var rec: AudioRecord? = null
            try {
                rec = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sr,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec.release()
                    _state.value = _state.value.copy(statusNote = "AudioRecord unavailable")
                    return@launch
                }
                rec.startRecording()
                _state.value = _state.value.copy(isAcousticRxListening = true, statusNote = "Listening FSK preamble...")

                val frameBuf = ShortArray(bitSamples)
                val bitStream = ArrayList<Int>(512)
                var synced = false
                var syncStreak = 0

                while (isActive && rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val band = _state.value.selectedBand
                    val read = rec.read(frameBuf, 0, frameBuf.size)
                    if (read < bitSamples / 2) continue

                    val pSync = goertzelPower(frameBuf, read, band.syncHz, sr)
                    val p0 = goertzelPower(frameBuf, read, band.f0Hz, sr)
                    val p1 = goertzelPower(frameBuf, read, band.f1Hz, sr)

                    if (!synced) {
                        if (pSync > maxOf(p0, p1) * 2.2 && pSync > 1e7) {
                            syncStreak++
                            if (syncStreak >= 2) {
                                synced = true
                                bitStream.clear()
                                _state.value = _state.value.copy(statusNote = "FSK Sync locked! Receiving bits...")
                            }
                        } else {
                            syncStreak = 0
                        }
                    } else {
                        bitStream.add(if (p1 >= p0) 1 else 0)
                        if (bitStream.size >= 16) {
                            val expectedLen = bitsToByte(bitStream, 0)
                            if (expectedLen in 1..48) {
                                val totalNeededBits = (expectedLen + 2) * 8 // len + payload + crc8
                                if (bitStream.size >= totalNeededBits) {
                                    val packetBytes = ByteArray(expectedLen + 2) { bIdx ->
                                        bitsToByte(bitStream, bIdx * 8).toByte()
                                    }
                                    val msg = decodeFskPacketBytes(packetBytes)
                                    if (msg != null) {
                                        _state.value = _state.value.copy(
                                            lastAcousticRxMessage = msg,
                                            lastAcousticCrcOk = true,
                                            acousticRxFrameCount = _state.value.acousticRxFrameCount + 1,
                                            statusNote = "Decoded FSK CRC-8 OK"
                                        )
                                    } else {
                                        _state.value = _state.value.copy(
                                            lastAcousticCrcOk = false,
                                            statusNote = "FSK CRC-8 mismatch"
                                        )
                                    }
                                    synced = false
                                    syncStreak = 0
                                    bitStream.clear()
                                }
                            } else if (bitStream.size > 24) {
                                synced = false
                                syncStreak = 0
                                bitStream.clear()
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(statusNote = e.message ?: "RX error")
            } finally {
                try {
                    rec?.stop()
                    rec?.release()
                } catch (_: Exception) {}
                _state.value = _state.value.copy(isAcousticRxListening = false)
            }
        }
    }

    fun stopAcousticRx() {
        acousticRxJob?.cancel()
        acousticRxJob = null
        _state.value = _state.value.copy(isAcousticRxListening = false)
    }

    // --- Optical Li-Fi Flashlight Morse TX & Photodiode RX ---
    fun transmitLiFiMorse(scope: CoroutineScope, message: String) {
        val clean = message.trim().uppercase().take(24)
        if (clean.isEmpty()) return
        liFiTxJob?.cancel()

        val camManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        val torchCameraId = try {
            camManager.cameraIdList.firstOrNull { id ->
                camManager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        } ?: run {
            _state.value = _state.value.copy(statusNote = "No hardware Torch LED found")
            return
        }

        liFiTxJob = scope.launch(Dispatchers.Default) {
            val unitMs = 95L
            _state.value = _state.value.copy(isLiFiTxActive = true, liFiTxProgress = 0f, statusNote = "Li-Fi Torch TX: $clean")
            try {
                clean.forEachIndexed { charIdx, ch ->
                    if (!isActive) return@launch
                    val code = MORSE_MAP[ch]
                    if (ch == ' ') {
                        delay(unitMs * 4)
                    } else if (code != null) {
                        for (sym in code) {
                            camManager.setTorchMode(torchCameraId, true)
                            delay(if (sym == '-') unitMs * 3 else unitMs)
                            camManager.setTorchMode(torchCameraId, false)
                            delay(unitMs)
                        }
                        delay(unitMs * 2)
                    }
                    _state.value = _state.value.copy(liFiTxProgress = (charIdx + 1).toFloat() / clean.length.toFloat())
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(statusNote = e.message ?: "Torch access blocked")
            } finally {
                try {
                    camManager.setTorchMode(torchCameraId, false)
                } catch (_: Exception) {}
                _state.value = _state.value.copy(isLiFiTxActive = false, liFiTxProgress = 0f)
            }
        }
    }

    fun setLiFiRxEnabled(enabled: Boolean, currentLux: Float) {
        if (enabled) {
            liFiBaselineLux = currentLux.coerceAtLeast(1f)
            liFiPulseHigh = false
            liFiEdgeStartMs = System.currentTimeMillis()
            liFiLastGapMs = System.currentTimeMillis()
            currentMorseSymbol.clear()
            decodedLiFiBuffer.clear()
            _state.value = _state.value.copy(
                isLiFiRxActive = true,
                liFiBaselineLux = liFiBaselineLux,
                liFiDecodedText = ""
            )
        } else {
            _state.value = _state.value.copy(isLiFiRxActive = false)
        }
    }

    fun feedPhotodiodeLux(lux: Float, timestampMs: Long = System.currentTimeMillis()) {
        if (!_state.value.isLiFiRxActive) return
        val threshold = maxOf(liFiBaselineLux * 2.2f, liFiBaselineLux + 45f)
        val isHigh = lux >= threshold

        if (isHigh && !liFiPulseHigh) {
            val gapMs = timestampMs - liFiLastGapMs
            if (gapMs > 230L && currentMorseSymbol.isNotEmpty()) {
                flushMorseSymbol()
                if (gapMs > 560L) {
                    decodedLiFiBuffer.append(' ')
                }
            }
            liFiPulseHigh = true
            liFiEdgeStartMs = timestampMs
        } else if (!isHigh && liFiPulseHigh) {
            val pulseMs = timestampMs - liFiEdgeStartMs
            liFiPulseHigh = false
            liFiLastGapMs = timestampMs
            if (pulseMs >= 35L) {
                currentMorseSymbol.append(if (pulseMs >= 190L) '-' else '.')
            }
        } else if (!isHigh && currentMorseSymbol.isNotEmpty()) {
            val idleMs = timestampMs - liFiLastGapMs
            if (idleMs > 340L) {
                flushMorseSymbol()
            }
        }

        if (!isHigh) {
            liFiBaselineLux = liFiBaselineLux * 0.96f + lux * 0.04f
        }
    }

    private fun flushMorseSymbol() {
        val sym = currentMorseSymbol.toString()
        currentMorseSymbol.clear()
        val decodedChar = REVERSE_MORSE_MAP[sym] ?: return
        decodedLiFiBuffer.append(decodedChar)
        if (decodedLiFiBuffer.length > 64) {
            decodedLiFiBuffer.delete(0, decodedLiFiBuffer.length - 64)
        }
        _state.value = _state.value.copy(liFiDecodedText = decodedLiFiBuffer.toString())
    }

    fun stopAll() {
        acousticTxJob?.cancel()
        acousticRxJob?.cancel()
        liFiTxJob?.cancel()
    }

    companion object {
        const val BIT_DURATION_MS = 45

        private val MORSE_MAP = mapOf(
            'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".",
            'F' to "..-.", 'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---",
            'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---",
            'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-",
            'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--",
            'Z' to "--..", '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--",
            '4' to "....-", '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----."
        )
        private val REVERSE_MORSE_MAP = MORSE_MAP.entries.associate { (k, v) -> v to k }

        fun crc8(bytes: ByteArray, length: Int = bytes.size): Int {
            var crc = 0x3A
            for (i in 0 until length) {
                crc = crc xor (bytes[i].toInt() and 0xFF)
                repeat(8) {
                    crc = if ((crc and 0x80) != 0) ((crc shl 1) xor 0x07) and 0xFF else (crc shl 1) and 0xFF
                }
            }
            return crc and 0xFF
        }

        fun encodeFskPacketToPcm(payload: ByteArray, band: AcousticModemBand, sampleRate: Int = 44100): ShortArray {
            val len = payload.size.coerceIn(1, 48)
            val pkt = ByteArray(len + 2)
            pkt[0] = len.toByte()
            payload.copyInto(pkt, destinationOffset = 1, startIndex = 0, endIndex = len)
            pkt[len + 1] = crc8(pkt, len + 1).toByte()

            val bitSamples = (sampleRate * BIT_DURATION_MS) / 1000
            val syncBits = 3
            val totalBits = syncBits + pkt.size * 8
            val out = ShortArray(totalBits * bitSamples)

            fun writeTone(slotIndex: Int, freqHz: Double) {
                val offset = slotIndex * bitSamples
                for (i in 0 until bitSamples) {
                    val env = if (i < 48) i / 48.0 else if (i > bitSamples - 48) (bitSamples - i) / 48.0 else 1.0
                    out[offset + i] = (14000.0 * env * sin(2.0 * PI * freqHz * i / sampleRate)).toInt().toShort()
                }
            }

            for (s in 0 until syncBits) writeTone(s, band.syncHz)
            var bitPos = syncBits
            for (b in pkt) {
                val v = b.toInt() and 0xFF
                for (bit in 7 downTo 0) {
                    val isOne = ((v ushr bit) and 1) == 1
                    writeTone(bitPos++, if (isOne) band.f1Hz else band.f0Hz)
                }
            }
            return out
        }

        fun decodeFskPacketBytes(packet: ByteArray): String? {
            if (packet.size < 3) return null
            val len = packet[0].toInt() and 0xFF
            if (len !in 1..48 || packet.size != len + 2) return null
            val expectedCrc = crc8(packet, len + 1)
            val actualCrc = packet[len + 1].toInt() and 0xFF
            if (expectedCrc != actualCrc) return null
            return String(packet, 1, len, Charsets.UTF_8)
        }

        /**
         * Unit-testable end-to-end Goertzel demodulation of an encoded FSK PCM buffer.
         */
        fun demodulatePcmForTest(pcm: ShortArray, band: AcousticModemBand, sampleRate: Int = 44100): String? {
            val bitSamples = (sampleRate * BIT_DURATION_MS) / 1000
            val totalSlots = pcm.size / bitSamples
            if (totalSlots < 6) return null
            val syncSlots = 3
            val bits = ArrayList<Int>(totalSlots)
            for (s in syncSlots until totalSlots) {
                val slice = pcm.copyOfRange(s * bitSamples, (s + 1) * bitSamples)
                val p0 = goertzelPower(slice, slice.size, band.f0Hz, sampleRate)
                val p1 = goertzelPower(slice, slice.size, band.f1Hz, sampleRate)
                bits.add(if (p1 >= p0) 1 else 0)
            }
            if (bits.size < 16) return null
            val len = bitsToByte(bits, 0)
            if (len !in 1..48 || bits.size < (len + 2) * 8) return null
            val pkt = ByteArray(len + 2) { bIdx -> bitsToByte(bits, bIdx * 8).toByte() }
            return decodeFskPacketBytes(pkt)
        }

        fun goertzelPower(samples: ShortArray, count: Int, freqHz: Double, sampleRate: Int): Double {
            val omega = 2.0 * PI * freqHz / sampleRate
            val coeff = 2.0 * cos(omega)
            var q1 = 0.0
            var q2 = 0.0
            for (i in 0 until count.coerceAtMost(samples.size)) {
                val q0 = coeff * q1 - q2 + samples[i].toDouble()
                q2 = q1
                q1 = q0
            }
            return (q1 * q1 + q2 * q2 - q1 * q2 * coeff).coerceAtLeast(0.0)
        }

        private fun bitsToByte(bits: List<Int>, start: Int): Int {
            var v = 0
            for (i in 0 until 8) {
                v = (v shl 1) or (bits[start + i] and 1)
            }
            return v
        }
    }
}
