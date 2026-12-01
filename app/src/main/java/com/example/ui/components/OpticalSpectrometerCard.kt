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
import androidx.compose.material.icons.filled.Colorize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.sensor.OpticalSpectrometerEngine
import com.example.data.sensor.OpticalSpectrometerReading
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.Locale
import java.util.concurrent.Executors

@Composable
fun OpticalSpectrometerCard(
    hasCameraPermission: Boolean,
    isBangla: Boolean,
    onRequestCameraPermission: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }

    var isActive by remember { mutableStateOf(false) }
    var whiteRefI0 by remember { mutableStateOf<Float?>(null) }
    var reading by remember { mutableStateOf(OpticalSpectrometerReading()) }
    var boundProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { executor.shutdown() }
    }

    FuturisticCard(
        title = if (isBangla) {
            "অপটিক্যাল CIE বর্ণালিমাপক ও বিয়ার-ল্যাম্বার্ট শোষণ"
        } else {
            "OPTICAL CIE SPECTROMETER & BEER-LAMBERT"
        },
        badgeText = if (isActive) "${reading.correlatedColorTempK} K" else "PHOTONICS",
        badgeColor = ElectricAmber,
        borderColor = ElectricAmber.copy(alpha = 0.55f)
    ) {
        Text(
            text = if (isBangla) {
                "ক্যামেরার কেন্দ্র ROI থেকে CIE 1931 (x,y), ব্ল্যাকবডি তাপমাত্রা (K), অনুমিত তরঙ্গদৈর্ঘ্য (nm) ও বিয়ার-ল্যাম্বার্ট শোষণ (A = -log₁₀ I/I₀) মাপে।"
            } else {
                "Measures real CIE 1931 (x,y) chromaticity, McCamy CCT (Kelvin), dominant nm & Beer-Lambert absorbance (A = -log10 I/I0)."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (!hasCameraPermission) {
                        onRequestCameraPermission()
                    } else {
                        isActive = !isActive
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isActive) LaserCrimson.copy(alpha = 0.22f) else CyberCyan,
                    contentColor = if (isActive) LaserCrimson else VoidBlack
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("spectrometer_toggle_btn")
            ) {
                Icon(Icons.Default.Colorize, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        !hasCameraPermission -> if (isBangla) "ক্যামেরা অনুমতি" else "GRANT CAM"
                        isActive -> if (isBangla) "বন্ধ করুন" else "STOP SPEC"
                        else -> if (isBangla) "স্পেকট্রোমিটার চালু" else "START SPEC"
                    },
                    style = MaterialTheme.typography.labelSmall
                )
            }

            if (isActive) {
                Button(
                    onClick = { whiteRefI0 = reading.intensityI.coerceAtLeast(10f) },
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = NeonEmerald),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("spectrometer_ref_btn")
                ) {
                    Text(if (isBangla) "সাদা রেফ I₀" else "SET REF I₀", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (isActive && hasCameraPermission) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceDark)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                            val out = OpticalSpectrometerEngine.analyzeRgbSample(
                                                rMean = rgb.first,
                                                gMean = rgb.second,
                                                bMean = rgb.third,
                                                referenceI0 = whiteRefI0
                                            )
                                            mainExecutor.execute { reading = out }
                                        }
                                    } catch (_: Exception) {
                                    } finally {
                                        image.close()
                                    }
                                }
                                provider.unbindAll()
                                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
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
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(6.dp))
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(reading.meanRed, reading.meanGreen, reading.meanBlue))
                                .border(1.dp, BorderSubtle, RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = "RGB(${reading.meanRed}, ${reading.meanGreen}, ${reading.meanBlue})",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = String.format(
                            Locale.US,
                            "CIE (%.3f, %.3f) • ~%d nm • %d K",
                            reading.cieX, reading.cieY, reading.estimatedWavelengthNm, reading.correlatedColorTempK
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricAmber
                    )
                    Text(
                        text = if (reading.hasWhiteReference) {
                            String.format(Locale.US, "Absorbance A = %.3f AU (T = %.1f%%)", reading.beerLambertAbsorbance, reading.transmittancePct)
                        } else {
                            if (isBangla) "বিয়ার-ল্যাম্বার্ট মাপতে সাদা কাগজে 'সাদা রেফ I₀' চাপুন" else "Point at white reference & tap SET REF I₀ for absorbance"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (reading.hasWhiteReference) NeonEmerald else TextMuted
                    )
                }
            }
        }
    }
}
