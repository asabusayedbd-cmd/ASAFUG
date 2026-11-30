package com.example.data.sensor

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.data.physics.PhysicsCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

data class AcousticSample(
    val decibelsSpl: Float,
    val dbfs: Float,
    val dominantFreqHz: Float,
    val ultrasonicPeakHz: Float = 0f,
    val ultrasonicSnrDb: Float = 0f,
    val permissionGranted: Boolean
)

class AudioAcousticMeter(private val context: Context) {

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private val sampleRate = 44100
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private val bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat).coerceAtLeast(4096)

    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope, onUpdate: (AcousticSample) -> Unit) {
        if (recordingJob?.isActive == true) return

        if (!hasPermission()) {
            onUpdate(AcousticSample(0f, -96f, 0f, permissionGranted = false))
            return
        }

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                bufferSize
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                audioRecord?.release()
                audioRecord = null
                onUpdate(AcousticSample(0f, -96f, 0f, permissionGranted = true))
                return
            }

            audioRecord?.startRecording()

            recordingJob = scope.launch(Dispatchers.IO) {
                val buffer = ShortArray(2048)
                while (isActive && audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val readCount = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    if (readCount > 0) {
                        var sumSq = 0.0
                        for (i in 0 until readCount) {
                            sumSq += (buffer[i] * buffer[i]).toDouble()
                        }
                        val rms = sqrt(sumSq / readCount)
                        val decibels = PhysicsCalculator.calculateDecibels(rms, referencePressure = 3.0)
                        val dbfs = PhysicsCalculator.calculateDbfs(rms)
                        val dominantFreq = if (readCount >= 1024 && rms > 10.0) {
                            PhysicsCalculator.computeFftDominantFrequencyHz(buffer, readCount, sampleRate)
                        } else {
                            0f
                        }
                        val ultra = if (readCount >= 1024) {
                            HardwareMetrologyEngine.detectUltrasonicBeacon(buffer, readCount, sampleRate)
                        } else UltrasonicBeaconReading()
                        onUpdate(
                            AcousticSample(
                                decibelsSpl = decibels,
                                dbfs = dbfs,
                                dominantFreqHz = dominantFreq,
                                ultrasonicPeakHz = ultra.peakFreqHz,
                                ultrasonicSnrDb = ultra.snrDb,
                                permissionGranted = true
                            )
                        )
                    }
                    delay(80)
                }
            }
        } catch (_: Exception) {
            audioRecord?.release()
            audioRecord = null
        }
    }

    fun stop() {
        recordingJob?.cancel()
        recordingJob = null
        try {
            if (audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                audioRecord?.stop()
            }
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
    }
}
