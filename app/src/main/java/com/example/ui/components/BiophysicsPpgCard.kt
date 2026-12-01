package com.example.ui.components

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.sensor.BiophysicsPpgEngine
import com.example.data.sensor.OpticalSpectrometerEngine
import com.example.data.sensor.PpgBiophysicsState
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.Locale
import java.util.concurrent.Executors

@Composable
fun BiophysicsPpgCard(
    hasCameraPermission: Boolean,
    isBangla: Boolean,
    onRequestCameraPermission: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }

    var isPpgActive by remember { mutableStateOf(false) }
    var enableFlashTorch by remember { mutableStateOf(true) }
    var ppgState by remember { mutableStateOf(PpgBiophysicsState()) }
    var boundProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    val ppgEngine = remember { BiophysicsPpgEngine() }
    val executor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { executor.shutdown() }
    }

    FuturisticCard(
        title = if (isBangla) {
            "বায়ো-ফিজিক্স অপটিক্যাল PPG ও HRV (RMSSD / SDNN)"
        } else {
            "BIOPHYSICS OPTICAL PPG & HRV LAB"
        },
        badgeText = if (ppgState.heartRateBpm > 0) "${ppgState.heartRateBpm} BPM" else "PPG-HRV",
        badgeColor = if (ppgState.heartRateBpm > 0) LaserCrimson else CyberCyan,
        borderColor = LaserCrimson.copy(alpha = 0.55f)
    ) {
        Text(
            text = if (isBangla) {
                "আঙুলের ডগা পেছনের ক্যামেরা ও ফ্ল্যাশে রাখুন—লাল আলোর রক্ত-শোষণ তরঙ্গ বিশ্লেষণ করে রিয়েল হার্ট রেট (BPM), IBI (ms), RMSSD ও SDNN মাপে।"
            } else {
                "Place fingertip over rear camera + torch to extract optical arterial pulse wave, BPM, Inter-Beat Interval, RMSSD, SDNN & pNN50."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    if (!hasCameraPermission) {
                        onRequestCameraPermission()
                    } else {
                        if (!isPpgActive) ppgEngine.reset()
                        isPpgActive = !isPpgActive
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isPpgActive) LaserCrimson.copy(alpha = 0.25f) else CyberCyan,
                    contentColor = if (isPpgActive) LaserCrimson else VoidBlack
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("ppg_toggle_btn")
            ) {
                Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        !hasCameraPermission -> if (isBangla) "ক্যামেরা অনুমতি" else "GRANT CAM"
                        isPpgActive -> if (isBangla) "PPG বন্ধ করুন" else "STOP PPG"
                        else -> if (isBangla) "PPG পালস মাপুন" else "MEASURE PPG / HRV"
                    },
                    style = MaterialTheme.typography.labelSmall
                )
            }

            FilterChip(
                selected = enableFlashTorch,
                onClick = { enableFlashTorch = !enableFlashTorch },
                label = { Text(if (isBangla) "ফ্ল্যাশ" else "Torch", style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ElectricAmber.copy(alpha = 0.22f),
                    selectedLabelColor = ElectricAmber
                )
            )
        }

        if (isPpgActive && hasCameraPermission) {
            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(DeepSpace)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                    .padding(6.dp)
            ) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            try {
                                val provider = future.get()
                                boundProvider = provider
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                analysis.setAnalyzer(executor) { image ->
                                    try {
                                        if (image.planes.size >= 3) {
                                            val rgb = OpticalSpectrometerEngine.extractCenterRoiRgbFromYuv(
                                                yBuf = image.planes[0].buffer,
                                                uBuf = image.planes[1].buffer,
                                                vBuf = image.planes[2].buffer,
                                                yRowStride = image.planes[0].rowStride,
                                                uvRowStride = image.planes[1].rowStride,
                                                uvPixelStride = image.planes[1].pixelStride,
                                                width = image.width,
                                                height = image.height
                                            )
                                            val state = ppgEngine.pushRgbFrame(rgb.first, rgb.second, rgb.third)
                                            mainExecutor.execute { ppgState = state }
                                        }
                                    } catch (_: Exception) {
                                    } finally {
                                        image.close()
                                    }
                                }
                                provider.unbindAll()
                                val camera = provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis
                                )
                                camera.cameraControl.enableTorch(enableFlashTorch)
                            } catch (_: Exception) {}
                        }, mainExecutor)
                        previewView
                    },
                    onRelease = {
                        try {
                            boundProvider?.unbindAll()
                            boundProvider = null
                        } catch (_: Exception) {}
                    },
                    modifier = Modifier.size(1.dp)
                )

                val wave = ppgState.waveformNormalized
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (wave.size >= 2) {
                        val path = Path()
                        val stepX = size.width / (wave.size - 1).coerceAtLeast(1)
                        wave.forEachIndexed { idx, v ->
                            val px = idx * stepX
                            val py = size.height * (0.9f - v * 0.8f)
                            if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        drawPath(path, color = LaserCrimson, style = Stroke(width = 2.dp.toPx()))
                    } else {
                        drawLine(
                            color = TextMuted.copy(alpha = 0.4f),
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isBangla) ppgState.qualityLabelBn else ppgState.qualityLabelEn,
                style = MaterialTheme.typography.labelSmall,
                color = if (ppgState.heartRateBpm > 0) NeonEmerald else ElectricAmber
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip(
                    label = if (isBangla) "হৃদস্পন্দন" else "Heart Rate",
                    value = if (ppgState.heartRateBpm > 0) "${ppgState.heartRateBpm}" else "---",
                    unit = "BPM",
                    color = LaserCrimson,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "RMSSD",
                    value = if (ppgState.rmssdMs > 0f) String.format(Locale.US, "%.1f", ppgState.rmssdMs) else "---",
                    unit = "ms",
                    color = CyberCyan,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "SDNN / pNN50",
                    value = if (ppgState.sdnnMs > 0f) String.format(Locale.US, "%.0f / %.0f%%", ppgState.sdnnMs, ppgState.pnn50Pct) else "---",
                    unit = "",
                    color = PlasmaMagenta,
                    modifier = Modifier.weight(1.2f)
                )
            }
        }
    }
}
