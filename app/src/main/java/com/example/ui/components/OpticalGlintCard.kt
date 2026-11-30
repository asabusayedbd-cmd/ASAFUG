package com.example.ui.components

import androidx.camera.core.Camera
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashlightOn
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.concurrent.Executors

data class OpticalGlintPoint(
    val normX: Float,
    val normY: Float,
    val contrastDelta: Int
)

/**
 * Real Optical Pinhole Lens Glint Detector using CameraX + Torch.
 * Analyzes real Y-plane luminance frames for high-contrast pinpoint specular retro-reflections
 * surrounded by darker neighbors (characteristic of glass camera optics under coaxial torch illumination).
 */
@Composable
fun OpticalGlintCard(
    hasCameraPermission: Boolean,
    isBangla: Boolean,
    onRequestCameraPermission: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isFinderOpen by remember { mutableStateOf(false) }
    var isTorchOn by remember { mutableStateOf(true) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var glints by remember { mutableStateOf<List<OpticalGlintPoint>>(emptyList()) }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    FuturisticCard(
        title = if (isBangla) "অপটিক্যাল গোপন ক্যামেরা লেন্স গ্লিন্ট স্ক্যানার" else "OPTICAL PINHOLE LENS GLINT DETECTOR",
        badgeText = if (isFinderOpen) "${glints.size} GLINTS" else "CAMERA2",
        badgeColor = if (glints.isNotEmpty() && isFinderOpen) LaserCrimson else CyberCyan,
        borderColor = if (glints.isNotEmpty() && isFinderOpen) LaserCrimson else BorderSubtle
    ) {
        Text(
            text = if (isBangla) {
                "ইন্টারনেট বা ওয়াই-ফাই ছাড়াই ফোনের ফ্ল্যাশ ও ক্যামেরা ব্যবহার করে অন্ধকার ঘরে লুকানো পিনহোল ক্যামেরা লেন্সের উজ্জ্বল প্রতিফলন (Glint) শনাক্ত করে।"
            } else {
                "Uses real CameraX luminance contrast + coaxial Torch illumination to isolate pinpoint glass lens retro-reflections in dark rooms (finds non-RF wired pinhole cameras)."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (!hasCameraPermission) {
                        onRequestCameraPermission()
                    } else {
                        isFinderOpen = !isFinderOpen
                        if (!isFinderOpen) {
                            glints = emptyList()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isFinderOpen) LaserCrimson.copy(alpha = 0.22f) else CyberCyan,
                    contentColor = if (isFinderOpen) LaserCrimson else VoidBlack
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("optical_glint_toggle_btn")
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        !hasCameraPermission -> if (isBangla) "ক্যামেরা অনুমতি দিন" else "ENABLE CAMERA"
                        isFinderOpen -> if (isBangla) "স্ক্যানার বন্ধ করুন" else "CLOSE LENS SCANNER"
                        else -> if (isBangla) "লেন্স গ্লিন্ট স্ক্যানার চালু" else "OPEN LENS SCANNER"
                    },
                    style = MaterialTheme.typography.labelMedium
                )
            }

            if (isFinderOpen && hasCameraPermission) {
                Button(
                    onClick = {
                        isTorchOn = !isTorchOn
                        try {
                            cameraRef?.cameraControl?.enableTorch(isTorchOn)
                        } catch (_: Exception) {}
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isTorchOn) ElectricAmber else SurfaceElevated,
                        contentColor = if (isTorchOn) VoidBlack else CyberCyan
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("optical_torch_btn")
                ) {
                    Icon(Icons.Default.FlashlightOn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isTorchOn) "TORCH ON" else "TORCH OFF", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (isFinderOpen && hasCameraPermission) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceDark)
                    .border(1.dp, CyberCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            ) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val providerFuture = ProcessCameraProvider.getInstance(ctx)
                        providerFuture.addListener({
                            try {
                                val provider = providerFuture.get()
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
                                        val detected = mutableListOf<OpticalGlintPoint>()

                                        // Stride-sample interior pixels looking for sharp pinpoint specular hotspots
                                        val step = 12
                                        val ring = 14
                                        var y = ring
                                        while (y < h - ring) {
                                            var x = ring
                                            while (x < w - ring) {
                                                val centerIdx = y * rowStride + x * pixelStride
                                                if (centerIdx < buffer.limit()) {
                                                    val centerLuma = buffer.get(centerIdx).toInt() and 0xFF
                                                    if (centerLuma >= 235) {
                                                        val n1 = buffer.get((y - ring) * rowStride + x * pixelStride).toInt() and 0xFF
                                                        val n2 = buffer.get((y + ring) * rowStride + x * pixelStride).toInt() and 0xFF
                                                        val n3 = buffer.get(y * rowStride + (x - ring) * pixelStride).toInt() and 0xFF
                                                        val n4 = buffer.get(y * rowStride + (x + ring) * pixelStride).toInt() and 0xFF
                                                        val avgRing = (n1 + n2 + n3 + n4) / 4
                                                        val contrast = centerLuma - avgRing
                                                        if (contrast >= 85 && detected.size < 8) {
                                                            detected.add(
                                                                OpticalGlintPoint(
                                                                    normX = x.toFloat() / w.toFloat(),
                                                                    normY = y.toFloat() / h.toFloat(),
                                                                    contrastDelta = contrast
                                                                )
                                                            )
                                                        }
                                                    }
                                                }
                                                x += step
                                            }
                                            y += step
                                        }
                                        glints = detected
                                    } catch (_: Exception) {
                                    } finally {
                                        image.close()
                                    }
                                }

                                provider.unbindAll()
                                val cam = provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis
                                )
                                cameraRef = cam
                                cam.cameraControl.enableTorch(isTorchOn)
                            } catch (_: Exception) {}
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    for (g in glints) {
                        val cx = g.normX * size.width
                        val cy = g.normY * size.height
                        drawCircle(
                            color = LaserCrimson,
                            radius = 18.dp.toPx(),
                            center = Offset(cx, cy),
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = NeonEmerald,
                            radius = 4.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isBangla) {
                    "লাল বৃত্ত = উচ্চ-কনট্রাস্ট পিনপয়েন্ট প্রতিফলন (সন্দেহভাজন কাঁচ/লেন্স পরীক্ষা করুন)"
                } else {
                    "Red reticles mark sharp pinpoint specular glints—inspect vents, clocks, and mirrors closely."
                },
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}
