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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.science.IonizingParticleClass
import com.example.data.science.ParticleTrackClassifier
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Real CMOS Dark-Frame Cosmic-Ray Muon & Ionizing Particle Counter.
 * Arms ONLY when camera lens is physically covered in total darkness (mean luminance Y < 8.0),
 * masks static CMOS hot pixels across consecutive frames, and counts isolated transient ionizing pixel spikes.
 */
@Composable
fun CosmicMuonDetectorCard(
    hasCameraPermission: Boolean,
    baroAltitudeMeters: Float,
    isBangla: Boolean,
    onRequestCameraPermission: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }

    var isDetectorActive by remember { mutableStateOf(false) }
    var meanLumaY by remember { mutableFloatStateOf(0f) }
    var isDarkArmed by remember { mutableStateOf(false) }
    var muonHitCount by remember { mutableIntStateOf(0) }
    var alphaHitCount by remember { mutableIntStateOf(0) }
    var gammaHitCount by remember { mutableIntStateOf(0) }
    var framesAnalyzed by remember { mutableIntStateOf(0) }
    var lastHitLog by remember { mutableStateOf("") }
    var maskedHotPixels by remember { mutableIntStateOf(0) }
    var boundCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    FuturisticCard(
        title = if (isBangla) {
            "CMOS ডার্ক-ফ্রেম কসমিক মিউয়ন কাউন্টার"
        } else {
            "DARK-FRAME COSMIC MUON DETECTOR"
        },
        badgeText = when {
            !isDetectorActive -> "STANDBY"
            isDarkArmed -> "ARMED · $muonHitCount HITS"
            else -> "LIGHT LEAK"
        },
        badgeColor = when {
            !isDetectorActive -> CyberCyan
            isDarkArmed -> NeonEmerald
            else -> ElectricAmber
        },
        borderColor = if (isDarkArmed) NeonEmerald.copy(alpha = 0.7f) else BorderSubtle
    ) {
        Text(
            text = if (isBangla) {
                "পেছনের ক্যামেরা লেন্স কালো টেপ বা হাত দিয়ে সম্পূর্ণ অন্ধকারে ঢেকে রাখুন (Mean Y < 8)। উচ্চ-শক্তির কসমিক রশ্মি বা আয়োনাইজিং কণা CMOS সেন্সরে আঘাত করলে রিয়েল ডার্ক-ফ্রেম স্পাইক গণনা করে।"
            } else {
                "Cover rear camera lens completely in darkness (Mean Y < 8). Masks static CMOS hot pixels and counts genuine transient cosmic-ray muon / ionizing particle hits on silicon."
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
                        isDetectorActive = !isDetectorActive
                        if (!isDetectorActive) {
                            isDarkArmed = false
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDetectorActive) LaserCrimson.copy(alpha = 0.22f) else CyberCyan,
                    contentColor = if (isDetectorActive) LaserCrimson else VoidBlack
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).testTag("muon_toggle_btn")
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        !hasCameraPermission -> if (isBangla) "ক্যামেরা অনুমতি দিন" else "GRANT CAMERA"
                        isDetectorActive -> if (isBangla) "ডিটেক্টর বন্ধ করুন" else "STOP DETECTOR"
                        else -> if (isBangla) "ডার্ক-ফ্রেম ডিটেক্টর চালু" else "ARM MUON DETECTOR"
                    },
                    style = MaterialTheme.typography.labelMedium
                )
            }

            Button(
                onClick = {
                    muonHitCount = 0
                    alphaHitCount = 0
                    gammaHitCount = 0
                    framesAnalyzed = 0
                    lastHitLog = ""
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = SurfaceElevated,
                    contentColor = CyberCyan
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("muon_reset_btn")
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = if (isBangla) "রিসেট" else "Reset", modifier = Modifier.size(16.dp))
            }
        }

        if (isDetectorActive && hasCameraPermission) {
            Spacer(modifier = Modifier.height(10.dp))

            // Minimal 1x1 hidden PreviewView bound cleanly alongside ImageAnalysis (real CameraX sensor stream)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceDark)
                    .border(
                        1.dp,
                        if (isDarkArmed) NeonEmerald.copy(alpha = 0.6f) else ElectricAmber.copy(alpha = 0.6f),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val providerFuture = ProcessCameraProvider.getInstance(ctx)
                        val hitStreakByPixel = HashMap<Long, Int>()
                        val permanentHotMask = HashSet<Long>()
                        var frameCounter = 0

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
                                        frameCounter++

                                        var sumY = 0L
                                        var sampleCount = 0
                                        var y = 8
                                        while (y < h - 8) {
                                            var x = 8
                                            while (x < w - 8) {
                                                val idx = y * rowStride + x * pixelStride
                                                if (idx in 0 until buffer.limit()) {
                                                    sumY += (buffer.get(idx).toInt() and 0xFF)
                                                    sampleCount++
                                                }
                                                x += 6
                                            }
                                            y += 6
                                        }

                                        val avgY = if (sampleCount > 0) sumY.toFloat() / sampleCount else 255f
                                        val darkCalibrated = avgY < 8.0f
                                        var newTransientHits = 0
                                        var maxSpike = 0

                                        var frameTransientPixels: ArrayList<Triple<Int, Int, Int>>? = null

                                        if (darkCalibrated) {
                                            val currentFrameHot = HashSet<Long>()
                                            val transientList = ArrayList<Triple<Int, Int, Int>>()
                                            var ry = 8
                                            while (ry < h - 8) {
                                                var rx = 8
                                                while (rx < w - 8) {
                                                    val idx = ry * rowStride + rx * pixelStride
                                                    if (idx in 0 until buffer.limit()) {
                                                        val luma = buffer.get(idx).toInt() and 0xFF
                                                        if (luma >= 48 && (luma - avgY) >= 40f) {
                                                            val key = (rx.toLong() shl 16) or ry.toLong()
                                                            currentFrameHot.add(key)
                                                            if (!permanentHotMask.contains(key)) {
                                                                val streak = (hitStreakByPixel[key] ?: 0) + 1
                                                                hitStreakByPixel[key] = streak
                                                                if (streak >= 3) {
                                                                    permanentHotMask.add(key)
                                                                } else if (streak == 1) {
                                                                    newTransientHits++
                                                                    transientList.add(Triple(rx, ry, luma))
                                                                    if (luma > maxSpike) maxSpike = luma
                                                                }
                                                            }
                                                        }
                                                    }
                                                    rx += 3
                                                }
                                                ry += 3
                                            }
                                            frameTransientPixels = transientList
                                            // Prune transient pixels no longer glowing in next frame
                                            val iter = hitStreakByPixel.keys.iterator()
                                            while (iter.hasNext()) {
                                                val k = iter.next()
                                                if (!currentFrameHot.contains(k) && !permanentHotMask.contains(k)) {
                                                    iter.remove()
                                                }
                                            }
                                        }

                                        val classifiedEvents = if (frameTransientPixels != null && frameTransientPixels.isNotEmpty()) {
                                            ParticleTrackClassifier.extractAndClassifyFrameHits(frameTransientPixels)
                                        } else emptyList()

                                        var addMuons = 0
                                        var addAlpha = 0
                                        var addGamma = 0
                                        for (ev in classifiedEvents) {
                                            when (ev.particleClass) {
                                                IonizingParticleClass.COSMIC_MUON -> addMuons++
                                                IonizingParticleClass.ALPHA_RADON -> addAlpha++
                                                IonizingParticleClass.COMPTON_ELECTRON -> addGamma++
                                            }
                                        }

                                        val tsText = if (classifiedEvents.isNotEmpty()) {
                                            val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
                                            val top = classifiedEvents.maxByOrNull { it.totalEnergyY }!!
                                            val species = if (isBangla) top.particleClass.labelBn else top.particleClass.labelEn
                                            "${sdf.format(Date())} · $species (E=${String.format(Locale.US, "%.2f", top.eccentricity)}, θ=${String.format(Locale.US, "%.0f°", top.estimatedZenithDeg)})"
                                        } else null

                                        mainExecutor.execute {
                                            meanLumaY = avgY
                                            isDarkArmed = darkCalibrated
                                            framesAnalyzed = frameCounter
                                            maskedHotPixels = permanentHotMask.size
                                            if (classifiedEvents.isNotEmpty()) {
                                                muonHitCount += addMuons
                                                alphaHitCount += addAlpha
                                                gammaHitCount += addGamma
                                                if (tsText != null) lastHitLog = tsText
                                            }
                                        }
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
                                boundCameraProvider = provider
                            } catch (_: Exception) {}
                        }, mainExecutor)

                        previewView
                    },
                    onRelease = {
                        try {
                            boundCameraProvider?.unbindAll()
                        } catch (_: Exception) {}
                        boundCameraProvider = null
                    },
                    modifier = Modifier.size(1.dp)
                )

                Text(
                    text = if (isDarkArmed) {
                        if (isBangla) {
                            "অন্ধকার ক্যালিব্রেশন OK (Y=${String.format(Locale.US, "%.1f", meanLumaY)}) · মিউয়ন ফ্রেম স্ক্যান চলছে..."
                        } else {
                            "DARK FRAME LOCKED (Mean Y=${String.format(Locale.US, "%.1f", meanLumaY)}) · Scanning silicon for cosmic hits..."
                        }
                    } else {
                        if (isBangla) {
                            "আলো ঢুকছে (Y=${String.format(Locale.US, "%.1f", meanLumaY)})! পেছনের ক্যামেরা সম্পূর্ণ অন্ধকারে ঢেকে দিন।"
                        } else {
                            "LIGHT DETECTED (Mean Y=${String.format(Locale.US, "%.1f", meanLumaY)}) — Cover rear camera lens completely."
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isDarkArmed) NeonEmerald else ElectricAmber
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip(
                    label = if (isBangla) "মিউয়ন (ট্র্যাক)" else "Muons",
                    value = "$muonHitCount",
                    unit = "",
                    color = if (muonHitCount > 0) PlasmaMagenta else NeonEmerald,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = if (isBangla) "আলফা (রেডন)" else "Alpha",
                    value = "$alphaHitCount",
                    unit = "",
                    color = ElectricAmber,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = if (isBangla) "গামা (e⁻)" else "Compton γ",
                    value = "$gammaHitCount",
                    unit = "",
                    color = CyberCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isBangla) {
                    "স্ক্যান ডার্ক ফ্রেম: $framesAnalyzed • হট-পিক্সেল মাস্ক: $maskedHotPixels px"
                } else {
                    "Dark Frames Scanned: $framesAnalyzed • Masked Hot Pixels: $maskedHotPixels px"
                },
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )

            if (lastHitLog.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isBangla) "সর্বশেষ কণা আঘাত: $lastHitLog" else "Last Hit: $lastHitLog",
                    style = MaterialTheme.typography.labelSmall,
                    color = PlasmaMagenta
                )
            }
        }
    }
}
