package com.example.ui.components

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.sensor.FlickerAnalysisResult
import com.example.data.sensor.HardwareMetrologyEngine
import com.example.data.sensor.TrngEntropyResult
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.QuantumViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.Locale
import java.util.concurrent.Executors

/**
 * 100% Offline Quantum & Optical Hardware Metrology Card:
 * 1) Hardware True Random Number Generator (TRNG) using physical sensor LSB shot-noise + Von Neumann debiasing
 * 2) CameraX Rolling-Shutter AC Grid (50/60 Hz) & LED PWM Flicker Frequency Analyzer
 */
@Composable
fun HardwareMetrologyCard(
    trngState: TrngEntropyResult,
    hasCameraPermission: Boolean,
    isBangla: Boolean,
    onResetTrng: () -> Unit,
    onRequestCameraPermission: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }

    var isFlickerOpen by remember { mutableStateOf(false) }
    var flickerResult by remember { mutableStateOf(FlickerAnalysisResult()) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    FuturisticCard(
        title = if (isBangla) {
            "কোয়ান্টাম TRNG ও রোলিং-শাটার ফ্লিকার মিটার"
        } else {
            "QUANTUM SENSOR TRNG & FLICKER ANALYZER"
        },
        badgeText = "100% OFFLINE",
        badgeColor = QuantumViolet,
        borderColor = QuantumViolet.copy(alpha = 0.65f)
    ) {
        // 1. Hardware Physical Noise TRNG
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isBangla) {
                    "হার্ডওয়্যার শট-নয়েজ ট্রু র‍্যান্ডম কী (TRNG)"
                } else {
                    "TRUE RANDOM GENERATOR (VON NEUMANN LSB)"
                },
                style = MaterialTheme.typography.labelMedium,
                color = CyberCyan,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onResetTrng,
                colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyberCyan),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("trng_regen_btn")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isBangla) "নতুন কী" else "RESEED", style = MaterialTheme.typography.labelSmall)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(
                label = if (isBangla) "শ্যানন এন্ট্রপি" else "Shannon Entropy",
                value = String.format(Locale.US, "%.2f", trngState.shannonEntropyBitsPerByte),
                unit = "/ 8 bit",
                color = NeonEmerald,
                modifier = Modifier.weight(1f)
            )
            StatChip(
                label = if (isBangla) "সংগৃহীত বিট" else "Debiased Bits",
                value = "${trngState.debiasedBitsCount}",
                unit = "bits",
                color = QuantumViolet,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(SurfaceDark)
                .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (trngState.hexKey128Bit.isNotBlank()) {
                    "128-bit HW KEY: ${trngState.hexKey128Bit}"
                } else {
                    if (isBangla) "সেন্সর নয়েজ থেকে কোয়ান্টাম বিট সংগ্রহ চলছে..." else "Harvesting physical sensor LSB noise..."
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (trngState.hexKey128Bit.isNotBlank()) ElectricAmber else TextMuted
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. CameraX Rolling-Shutter Flicker Meter (50/60 Hz Grid + LED PWM)
        Text(
            text = if (isBangla) {
                "ক্যামেরা রোলিং-শাটার গ্রিড (50/60 Hz) ও LED PWM ফ্লিকার"
            } else {
                "ROLLING-SHUTTER 50/60 HZ MAINS & LED PWM METER"
            },
            style = MaterialTheme.typography.labelMedium,
            color = PlasmaMagenta
        )
        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = {
                if (!hasCameraPermission) {
                    onRequestCameraPermission()
                } else {
                    isFlickerOpen = !isFlickerOpen
                }
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isFlickerOpen) LaserCrimson.copy(alpha = 0.22f) else CyberCyan,
                contentColor = if (isFlickerOpen) LaserCrimson else VoidBlack
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("flicker_toggle_btn")
        ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = when {
                    !hasCameraPermission -> if (isBangla) "ক্যামেরা অনুমতি দিন" else "GRANT CAMERA"
                    isFlickerOpen -> if (isBangla) "ফ্লিকার স্ক্যান বন্ধ করুন" else "STOP FLICKER ANALYZER"
                    else -> if (isBangla) "লাইট ফ্লিকার ও PWM মাপুন" else "MEASURE LIGHT FLICKER / PWM"
                },
                style = MaterialTheme.typography.labelMedium
            )
        }

        if (isFlickerOpen && hasCameraPermission) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceDark)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            try {
                                val provider = future.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                analysis.setAnalyzer(analysisExecutor) { image ->
                                    try {
                                        val yPlane = image.planes[0]
                                        val buffer = yPlane.buffer
                                        val rowStride = yPlane.rowStride
                                        val pixelStride = yPlane.pixelStride
                                        val w = image.width
                                        val h = image.height

                                        val sampledRows = (h / 4).coerceAtLeast(1)
                                        val rowMeans = FloatArray(sampledRows)
                                        for (ri in 0 until sampledRows) {
                                            val y = ri * 4
                                            var sum = 0L
                                            var cnt = 0
                                            var x = 8
                                            while (x < w - 8) {
                                                val idx = y * rowStride + x * pixelStride
                                                if (idx < buffer.limit()) {
                                                    sum += (buffer.get(idx).toInt() and 0xFF)
                                                    cnt++
                                                }
                                                x += 8
                                            }
                                            rowMeans[ri] = if (cnt > 0) sum.toFloat() / cnt else 0f
                                        }
                                        val res = HardwareMetrologyEngine.analyzeRollingShutterFlicker(rowMeans)
                                        mainExecutor.execute { flickerResult = res }
                                    } catch (_: Exception) {
                                    } finally {
                                        image.close()
                                    }
                                }
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis
                                )
                            } catch (_: Exception) {}
                        }, mainExecutor)
                        previewView
                    },
                    onRelease = {
                        try {
                            ProcessCameraProvider.getInstance(context).get().unbindAll()
                        } catch (_: Exception) {}
                    },
                    modifier = Modifier.size(1.dp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBangla) flickerResult.classificationBn else flickerResult.classificationEn,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (flickerResult.modulationDepthPercent > 5f) ElectricAmber else NeonEmerald
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = String.format(
                            Locale.US,
                            "Peak: %.0f Hz • Ripple Depth: %.1f%%",
                            flickerResult.dominantFlickerHz,
                            flickerResult.modulationDepthPercent
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}
