package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.science.ComputationalPhysicsEngine
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.QuantumViolet
import com.example.ui.theme.TextSecondary
import java.util.Locale

private enum class CompSimMode(val labelEn: String, val labelBn: String) {
    LORENZ("Lorenz Chaos", "লরেন্জ ক্যাওস"),
    PENDULUM("Driven Pendulum", "অরৈখিক দোলক"),
    QUANTUM("Quantum Tunneling", "কোয়ান্টাম টানেলিং"),
    HEAT_PDE("1D Heat PDE", "তাপ পরিবহন PDE")
}

@Composable
fun ComputationalPhysicsLabCard(isBangla: Boolean) {
    var mode by remember { mutableStateOf(CompSimMode.LORENZ) }
    var lorenzRho by remember { mutableFloatStateOf(28f) }
    var pendDrive by remember { mutableFloatStateOf(1.15f) }
    var qEnergyEv by remember { mutableFloatStateOf(3.2f) }
    var qBarrierEv by remember { mutableFloatStateOf(5.0f) }
    var qNumberN by remember { mutableIntStateOf(2) }
    var heatDiff by remember { mutableFloatStateOf(0.35f) }

    val lorenzRes = remember(mode, lorenzRho) {
        if (mode == CompSimMode.LORENZ) ComputationalPhysicsEngine.solveLorenzAttractor(rho = lorenzRho.toDouble()) else null
    }
    val pendulumRes = remember(mode, pendDrive) {
        if (mode == CompSimMode.PENDULUM) ComputationalPhysicsEngine.solveDrivenPendulumPhase(driveAmplitude = pendDrive.toDouble()) else null
    }
    val quantumRes = remember(mode, qEnergyEv, qBarrierEv, qNumberN) {
        if (mode == CompSimMode.QUANTUM) {
            ComputationalPhysicsEngine.solveQuantumTunnelingAndState(
                electronEnergyEv = qEnergyEv.toDouble(),
                barrierHeightEv = qBarrierEv.toDouble(),
                barrierWidthNm = 0.25,
                quantumNumberN = qNumberN
            )
        } else null
    }
    val heatRes = remember(mode, heatDiff) {
        if (mode == CompSimMode.HEAT_PDE) ComputationalPhysicsEngine.solveHeatDiffusionPde(heatDiff) else null
    }

    FuturisticCard(
        title = if (isBangla) {
            "কম্পিউটেশনাল ফিজিক্স ও RK4 ক্যাওস সিমুলেটর"
        } else {
            "NUMERICAL RK4 CHAOS, QUANTUM & PDE LAB"
        },
        badgeText = "RK4 / FDM",
        badgeColor = QuantumViolet,
        borderColor = QuantumViolet.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompSimMode.entries.forEach { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = { mode = m },
                    label = { Text(if (isBangla) m.labelBn else m.labelEn, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = QuantumViolet.copy(alpha = 0.25f),
                        selectedLabelColor = QuantumViolet
                    ),
                    modifier = Modifier.testTag("comp_mode_${m.name}")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(165.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DeepSpace)
                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                when (mode) {
                    CompSimMode.LORENZ -> lorenzRes?.let { sim ->
                        val pts1 = sim.primaryTrajectory
                        val pts2 = sim.perturbedTrajectory
                        val minX = pts1.minOf { it.x }; val maxX = pts1.maxOf { it.x }
                        val minZ = pts1.minOf { it.z }; val maxZ = pts1.maxOf { it.z }
                        val spanX = (maxX - minX).coerceAtLeast(1f)
                        val spanZ = (maxZ - minZ).coerceAtLeast(1f)

                        val p1 = Path()
                        pts1.forEachIndexed { idx, pt ->
                            val px = ((pt.x - minX) / spanX) * size.width
                            val py = size.height - ((pt.z - minZ) / spanZ) * size.height
                            if (idx == 0) p1.moveTo(px, py) else p1.lineTo(px, py)
                        }
                        drawPath(p1, color = CyberCyan, style = Stroke(width = 1.6.dp.toPx()))

                        val p2 = Path()
                        pts2.forEachIndexed { idx, pt ->
                            val px = ((pt.x - minX) / spanX) * size.width
                            val py = size.height - ((pt.z - minZ) / spanZ) * size.height
                            if (idx == 0) p2.moveTo(px, py) else p2.lineTo(px, py)
                        }
                        drawPath(p2, color = PlasmaMagenta.copy(alpha = 0.75f), style = Stroke(width = 1.2.dp.toPx()))
                    }

                    CompSimMode.PENDULUM -> pendulumRes?.let { pts ->
                        val maxOm = pts.maxOf { kotlin.math.abs(it.omegaRadS) }.coerceAtLeast(1.5f)
                        pts.forEach { pt ->
                            val px = ((pt.thetaRad + Math.PI.toFloat()) / (2f * Math.PI.toFloat())) * size.width
                            val py = size.height * 0.5f - (pt.omegaRadS / maxOm) * (size.height * 0.44f)
                            drawCircle(color = ElectricAmber, radius = 2.dp.toPx(), center = Offset(px, py))
                        }
                    }

                    CompSimMode.QUANTUM -> quantumRes?.let { q ->
                        val wave = q.waveProfile
                        val path = Path()
                        val dx = size.width / (wave.size - 1).coerceAtLeast(1)
                        wave.forEachIndexed { idx, p ->
                            val px = idx * dx
                            val py = size.height * (0.92f - p * 0.82f)
                            if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        drawPath(path, color = NeonEmerald, style = Stroke(width = 2.dp.toPx()))
                    }

                    CompSimMode.HEAT_PDE -> heatRes?.let { h ->
                        val colors = listOf(LaserCrimson, ElectricAmber, CyberCyan, NeonEmerald)
                        h.snapshots.forEachIndexed { sIdx, arr ->
                            val path = Path()
                            val dx = size.width / (arr.size - 1).coerceAtLeast(1)
                            arr.forEachIndexed { idx, u ->
                                val px = idx * dx
                                val py = size.height * (0.94f - u.coerceIn(0f, 1f) * 0.86f)
                                if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(path, color = colors[sIdx % colors.size], style = Stroke(width = 1.8.dp.toPx()))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        when (mode) {
            CompSimMode.LORENZ -> {
                Text(
                    text = String.format(
                        Locale.US,
                        "Rayleigh ρ = %.1f • Butterfly Divergence Δ(t) = %.2f",
                        lorenzRho,
                        lorenzRes?.finalDivergence ?: 0.0
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan
                )
                Slider(
                    value = lorenzRho,
                    onValueChange = { lorenzRho = it },
                    valueRange = 14f..45f,
                    colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan)
                )
            }

            CompSimMode.PENDULUM -> {
                Text(
                    text = String.format(Locale.US, "Drive Amplitude F = %.2f", pendDrive),
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricAmber
                )
                Slider(
                    value = pendDrive,
                    onValueChange = { pendDrive = it },
                    valueRange = 0.2f..1.5f,
                    colors = SliderDefaults.colors(thumbColor = ElectricAmber, activeTrackColor = ElectricAmber)
                )
            }

            CompSimMode.QUANTUM -> {
                Text(
                    text = String.format(
                        Locale.US,
                        "E=%.1f eV / V₀=%.1f eV • T=%.3f%% • State |ψ_%d|²",
                        qEnergyEv,
                        qBarrierEv,
                        (quantumRes?.transmissionProb ?: 0.0) * 100.0,
                        qNumberN
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonEmerald
                )
                Slider(
                    value = qEnergyEv,
                    onValueChange = { qEnergyEv = it },
                    valueRange = 0.5f..8.0f,
                    colors = SliderDefaults.colors(thumbColor = NeonEmerald, activeTrackColor = NeonEmerald)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0..4).forEach { n ->
                        FilterChip(
                            selected = qNumberN == n,
                            onClick = { qNumberN = n },
                            label = { Text("n=$n", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            CompSimMode.HEAT_PDE -> {
                Text(
                    text = String.format(
                        Locale.US,
                        "Courant Stability r = %.2f • Residual Peak = %.2f%%",
                        heatDiff,
                        (heatRes?.peakDecayRatio ?: 0f) * 100f
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Slider(
                    value = heatDiff,
                    onValueChange = { heatDiff = it },
                    valueRange = 0.08f..0.45f,
                    colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan)
                )
            }
        }
    }
}
