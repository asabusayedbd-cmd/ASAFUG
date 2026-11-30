package com.example.data.sensor

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.data.physics.AdvancedSignalMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SonarEchoResult(
    val isMeasuring: Boolean = false,
    val echoDistanceMeters: Float? = null,
    val confidence: Float = 0f,
    val speedOfSoundMps: Float = 343f,
    val statusNote: String = ""
)

/**
 * Active Acoustic Ultrasonic Echo Rangefinder (18.5 kHz chirp via AudioTrack + cross-correlated AudioRecord echo).
 * Only triggers explicitly on user tap; uses real speed of sound adjusted for ambient temperature.
 */
class UltrasonicSonarEngine(private val context: Context) {

    private val _result = MutableStateFlow(SonarEchoResult())
    val result: StateFlow<SonarEchoResult> = _result.asStateFlow()

    @SuppressLint("MissingPermission")
    fun triggerSonarPing(scope: CoroutineScope, ambientTempC: Float = 22f) {
        if (_result.value.isMeasuring) return
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _result.value = SonarEchoResult(statusNote = "MIC_PERMISSION_REQUIRED")
            return
        }

        _result.value = _result.value.copy(isMeasuring = true, statusNote = "PINGING")

        scope.launch(Dispatchers.IO) {
            val sampleRate = 44100
            val speedOfSound = (331.3 + 0.606 * ambientTempC).toFloat()
            val chirp = AdvancedSignalMath.generateUltrasonicChirp(sampleRate = sampleRate, durationMs = 4, freqHz = 18500.0)

            var audioRecord: AudioRecord? = null
            var audioTrack: AudioTrack? = null
            try {
                val recBufBytes = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(sampleRate / 2)

                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    recBufBytes
                )

                val trackBufBytes = (chirp.size * 2).coerceAtLeast(
                    AudioTrack.getMinBufferSize(
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT
                    )
                )

                audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(trackBufBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                audioTrack.write(chirp, 0, chirp.size)

                val totalRecSamples = (sampleRate * 0.14).toInt() // 140 ms capture window (~24m max path)
                val recorded = ShortArray(totalRecSamples)

                audioRecord.startRecording()
                Thread.sleep(15)
                audioTrack.play()

                var offset = 0
                while (offset < totalRecSamples) {
                    val read = audioRecord.read(recorded, offset, totalRecSamples - offset)
                    if (read <= 0) break
                    offset += read
                }

                val echo = AdvancedSignalMath.computeCrossCorrelationEchoMeters(
                    recorded = recorded,
                    count = offset,
                    chirp = chirp,
                    sampleRate = sampleRate,
                    speedOfSoundMps = speedOfSound
                )

                _result.value = if (echo != null) {
                    SonarEchoResult(
                        isMeasuring = false,
                        echoDistanceMeters = echo.first,
                        confidence = echo.second,
                        speedOfSoundMps = speedOfSound,
                        statusNote = "ECHO_LOCKED"
                    )
                } else {
                    SonarEchoResult(
                        isMeasuring = false,
                        echoDistanceMeters = null,
                        confidence = 0f,
                        speedOfSoundMps = speedOfSound,
                        statusNote = "NO_CLEAR_ECHO"
                    )
                }
            } catch (_: Exception) {
                _result.value = SonarEchoResult(
                    isMeasuring = false,
                    speedOfSoundMps = speedOfSound,
                    statusNote = "AUDIO_HW_ERROR"
                )
            } finally {
                try { audioTrack?.stop(); audioTrack?.release() } catch (_: Exception) {}
                try { audioRecord?.stop(); audioRecord?.release() } catch (_: Exception) {}
            }
        }
    }
}
