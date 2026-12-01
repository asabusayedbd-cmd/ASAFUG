package com.example.data.sensor

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

data class AcousticsResearchResult(
    val isMeasuring: Boolean = false,
    val hasResult: Boolean = false,
    val rt60Seconds: Float = 0f,
    val dampingRatioZeta: Float = 0f,
    val spectralCentroidHz: Float = 0f,
    val spectralFlatness: Float = 0f,
    val impulsePeakFreqHz: Float = 0f,
    val materialHintEn: String = "Tap surface or clap once after pressing Capture",
    val materialHintBn: String = "ক্যাপচার চেপে ১ বার হাততালি দিন বা টেবিল/দেয়ালে টোকা দিন"
)

/**
 * Real Microphone Impulse-Response & Material Elasticity Research Engine:
 * 1) Schroeder Backward-Integration RT60 Reverberation Time (extrapolated T20 -> RT60)
 * 2) Damping Ratio (zeta) & Tap Resonance Frequency (discriminates Wood/Metal/Concrete/Hollow)
 * 3) Spectral Centroid (Hz) & Wiener Entropy Spectral Flatness
 */
class AcousticsResearchEngine(private val context: Context) {

    private val _result = MutableStateFlow(AcousticsResearchResult())
    val result: StateFlow<AcousticsResearchResult> = _result.asStateFlow()

    @SuppressLint("MissingPermission")
    fun captureImpulseAnalysis(scope: CoroutineScope) {
        if (_result.value.isMeasuring) return
        val granted = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            _result.value = _result.value.copy(
                materialHintEn = "Microphone permission required",
                materialHintBn = "মাইক্রোফোন অনুমতি প্রয়োজন"
            )
            return
        }

        scope.launch(Dispatchers.IO) {
            _result.value = _result.value.copy(
                isMeasuring = true,
                materialHintEn = "Listening 2.2s for clap or surface tap...",
                materialHintBn = "হাততালি বা টোকার শব্দের জন্য ২.২ সেকেন্ড অপেক্ষা..."
            )
            val sr = 44100
            val captureSamples = (sr * 2.2).toInt()
            val bufSize = AudioRecord.getMinBufferSize(
                sr,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(8192)

            var rec: AudioRecord? = null
            try {
                rec = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sr,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec.release()
                    _result.value = _result.value.copy(isMeasuring = false)
                    return@launch
                }
                rec.startRecording()
                val recorded = ShortArray(captureSamples)
                var offset = 0
                while (offset < captureSamples) {
                    val r = rec.read(recorded, offset, minOf(2048, captureSamples - offset))
                    if (r > 0) offset += r else break
                }
                _result.value = analyzeImpulseBuffer(recorded, offset, sr)
            } catch (_: Exception) {
                _result.value = _result.value.copy(isMeasuring = false)
            } finally {
                try {
                    rec?.stop()
                    rec?.release()
                } catch (_: Exception) {}
            }
        }
    }

    companion object {
        fun analyzeImpulseBuffer(
            samples: ShortArray,
            count: Int,
            sampleRate: Int = 44100
        ): AcousticsResearchResult {
            val n = count.coerceAtMost(samples.size)
            if (n < 4096) {
                return AcousticsResearchResult(
                    isMeasuring = false,
                    materialHintEn = "Insufficient audio captured",
                    materialHintBn = "পর্যাপ্ত শব্দ পাওয়া যায়নি"
                )
            }

            // 1. Find impulse peak index
            var peakIdx = 0
            var maxAbs = 0
            for (i in 0 until n) {
                val a = kotlin.math.abs(samples[i].toInt())
                if (a > maxAbs) {
                    maxAbs = a
                    peakIdx = i
                }
            }

            if (maxAbs < 350) {
                return AcousticsResearchResult(
                    isMeasuring = false,
                    materialHintEn = "Impulse too quiet (tap louder or clap clearly)",
                    materialHintBn = "শব্দ খুবই কম (একটু জোরে টোকা বা হাততালি দিন)"
                )
            }

            // 2. Schroeder backward energy decay curve starting at peakIdx for up to 1.2s
            val decayLen = minOf(n - peakIdx, (sampleRate * 1.2).toInt()).coerceAtLeast(512)
            val energy = DoubleArray(decayLen)
            var cum = 0.0
            for (i in decayLen - 1 downTo 0) {
                val s = samples[peakIdx + i].toDouble()
                cum += s * s
                energy[i] = cum
            }
            val totalE = energy[0].coerceAtLeast(1.0)
            // Find T5 (-5 dB) and T25 (-25 dB) points for standard T20 -> RT60 = 3 * (t25 - t5)
            var t5Sec = 0.0
            var t25Sec = 0.0
            var foundT5 = false
            var foundT25 = false
            for (i in 0 until decayLen) {
                val db = 10.0 * log10((energy[i] / totalE).coerceAtLeast(1e-8))
                if (!foundT5 && db <= -5.0) {
                    t5Sec = i.toDouble() / sampleRate
                    foundT5 = true
                }
                if (!foundT25 && db <= -25.0) {
                    t25Sec = i.toDouble() / sampleRate
                    foundT25 = true
                    break
                }
            }
            val rt60 = if (foundT5 && foundT25 && t25Sec > t5Sec) {
                (3.0 * (t25Sec - t5Sec)).toFloat().coerceIn(0.04f, 6.0f)
            } else {
                // Fallback direct half-decay approximation
                val halfEnergyDbIdx = (0 until decayLen).firstOrNull { i ->
                    10.0 * log10((energy[i] / totalE).coerceAtLeast(1e-8)) <= -10.0
                } ?: (decayLen / 4)
                (6.0 * halfEnergyDbIdx.toDouble() / sampleRate).toFloat().coerceIn(0.05f, 4.0f)
            }

            // 3. 512-point Hann FFT starting just at impulse onset
            val fftN = 512
            val fftStart = (peakIdx - 32).coerceAtLeast(0).coerceAtMost(n - fftN)
            val real = DoubleArray(fftN)
            val imag = DoubleArray(fftN)
            for (i in 0 until fftN) {
                val hann = 0.5 * (1.0 - cos(2.0 * PI * i / (fftN - 1)))
                real[i] = samples[fftStart + i].toDouble() * hann
            }
            radix2Fft(real, imag)

            val half = fftN / 2
            var weightedFreqSum = 0.0
            var magSum = 0.0
            var logMagSum = 0.0
            var peakMag = -1.0
            var peakBin = 1
            for (b in 1 until half) {
                val mag = sqrt(real[b] * real[b] + imag[b] * imag[b]).coerceAtLeast(1e-6)
                val freq = b.toDouble() * sampleRate / fftN
                weightedFreqSum += freq * mag
                magSum += mag
                logMagSum += ln(mag)
                if (mag > peakMag) {
                    peakMag = mag
                    peakBin = b
                }
            }
            val centroidHz = if (magSum > 1e-6) (weightedFreqSum / magSum).toFloat() else 0f
            val geomMean = exp(logMagSum / (half - 1).coerceAtLeast(1))
            val arithMean = magSum / (half - 1).coerceAtLeast(1)
            val flatness = if (arithMean > 1e-9) (geomMean / arithMean).toFloat().coerceIn(0f, 1f) else 0f
            val peakFreqHz = (peakBin.toFloat() * sampleRate / fftN)

            // Damping ratio zeta ~ 6.91 / (2 * pi * f0 * RT60)
            val zeta = if (peakFreqHz > 20f && rt60 > 0.02f) {
                (6.91 / (2.0 * PI * peakFreqHz * rt60)).toFloat().coerceIn(0.0005f, 0.9f)
            } else 0.05f

            val (hintEn, hintBn) = when {
                rt60 < 0.28f && centroidHz < 900f ->
                    "Dead / Damped Acoustic Space or Solid Wood" to "উচ্চ-শোষক কক্ষ বা কঠিন কাঠের অনুরণন"
                rt60 > 0.85f ->
                    "Live Reverberant Room (Hard Reflective Walls)" to "প্রতিধ্বনিযুক্ত বড় বা শক্ত দেয়ালের কক্ষ"
                peakFreqHz > 1800f && zeta < 0.015f ->
                    "Metallic / Glass High-Q Ringing" to "ধাতব / কাঁচের উচ্চ-Q অনুরণন"
                else ->
                    "Balanced Acoustic / Structural Cavity" to "সাধারণ অ্যাকুস্টিক / ফাঁপা কাঠামো"
            }

            return AcousticsResearchResult(
                isMeasuring = false,
                hasResult = true,
                rt60Seconds = rt60,
                dampingRatioZeta = zeta,
                spectralCentroidHz = centroidHz,
                spectralFlatness = flatness,
                impulsePeakFreqHz = peakFreqHz,
                materialHintEn = hintEn,
                materialHintBn = hintBn
            )
        }

        private fun radix2Fft(real: DoubleArray, imag: DoubleArray) {
            val n = real.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    val tr = real[i]; real[i] = real[j]; real[j] = tr
                    val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
                }
            }
            var len = 2
            while (len <= n) {
                val ang = -2.0 * PI / len
                val wCos = cos(ang)
                val wSin = sin(ang)
                var i = 0
                while (i < n) {
                    var c = 1.0
                    var s = 0.0
                    for (k in 0 until len / 2) {
                        val uR = real[i + k]; val uI = imag[i + k]
                        val vR = real[i + k + len / 2] * c - imag[i + k + len / 2] * s
                        val vI = real[i + k + len / 2] * s + imag[i + k + len / 2] * c
                        real[i + k] = uR + vR; imag[i + k] = uI + vI
                        real[i + k + len / 2] = uR - vR; imag[i + k + len / 2] = uI - vI
                        val nc = c * wCos - s * wSin
                        s = c * wSin + s * wCos
                        c = nc
                    }
                    i += len
                }
                len = len shl 1
            }
        }
    }
}
