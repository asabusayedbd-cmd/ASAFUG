package com.example.data.science

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

data class LorenzPoint3D(val x: Float, val y: Float, val z: Float)

data class LorenzSimulationResult(
    val primaryTrajectory: List<LorenzPoint3D>,
    val perturbedTrajectory: List<LorenzPoint3D>,
    val finalDivergence: Double
)

data class PendulumPhasePoint(val thetaRad: Float, val omegaRadS: Float)

data class QuantumTunnelingResult(
    val transmissionProb: Double,
    val reflectionProb: Double,
    val energyEv: Double,
    val barrierEv: Double,
    val waveProfile: FloatArray
)

data class HeatDiffusionResult(
    val snapshots: List<FloatArray>, // normalized 0..1 temperature at t0, t1, t2, t3
    val peakDecayRatio: Float
)

/**
 * Pure-Kotlin Numerical Computational Physics Engine:
 * 1) 4th-Order Runge-Kutta (RK4) Lorenz Chaotic Attractor + Butterfly Divergence
 * 2) RK4 Damped Driven Nonlinear Pendulum Phase Portrait
 * 3) 1D Quantum Rectangular Barrier Tunneling T(E) & Harmonic Oscillator |psi_n(x)|^2
 * 4) 1D Explicit Finite-Difference Heat/Diffusion PDE Solver
 */
object ComputationalPhysicsEngine {

    fun solveLorenzAttractor(
        rho: Double = 28.0,
        sigma: Double = 10.0,
        beta: Double = 8.0 / 3.0,
        steps: Int = 450,
        dt: Double = 0.012
    ): LorenzSimulationResult {
        fun deriv(s: DoubleArray): DoubleArray = doubleArrayOf(
            sigma * (s[1] - s[0]),
            s[0] * (rho - s[2]) - s[1],
            s[0] * s[1] - beta * s[2]
        )

        fun rk4Step(s: DoubleArray): DoubleArray {
            val k1 = deriv(s)
            val s2 = DoubleArray(3) { s[it] + 0.5 * dt * k1[it] }
            val k2 = deriv(s2)
            val s3 = DoubleArray(3) { s[it] + 0.5 * dt * k2[it] }
            val k3 = deriv(s3)
            val s4 = DoubleArray(3) { s[it] + dt * k3[it] }
            val k4 = deriv(s4)
            return DoubleArray(3) { s[it] + (dt / 6.0) * (k1[it] + 2.0 * k2[it] + 2.0 * k3[it] + k4[it]) }
        }

        var s1 = doubleArrayOf(1.0, 1.0, 1.0)
        var s2 = doubleArrayOf(1.0001, 1.0, 1.0) // Butterfly tiny delta = 1e-4
        val traj1 = ArrayList<LorenzPoint3D>(steps)
        val traj2 = ArrayList<LorenzPoint3D>(steps)

        repeat(steps) {
            traj1.add(LorenzPoint3D(s1[0].toFloat(), s1[1].toFloat(), s1[2].toFloat()))
            traj2.add(LorenzPoint3D(s2[0].toFloat(), s2[1].toFloat(), s2[2].toFloat()))
            s1 = rk4Step(s1)
            s2 = rk4Step(s2)
        }

        val div = sqrt(
            (s1[0] - s2[0]) * (s1[0] - s2[0]) +
                (s1[1] - s2[1]) * (s1[1] - s2[1]) +
                (s1[2] - s2[2]) * (s1[2] - s2[2])
        )
        return LorenzSimulationResult(traj1, traj2, div)
    }

    fun solveDrivenPendulumPhase(
        driveAmplitude: Double = 1.15,
        damping: Double = 0.5,
        driveFreq: Double = 2.0 / 3.0,
        steps: Int = 500,
        dt: Double = 0.04
    ): List<PendulumPhasePoint> {
        var theta = 0.2
        var omega = 0.0
        var t = 0.0
        val out = ArrayList<PendulumPhasePoint>(steps)

        fun accel(th: Double, om: Double, time: Double): Double =
            -damping * om - sin(th) + driveAmplitude * cos(driveFreq * time)

        repeat(steps) {
            // Wrap theta cleanly to [-PI, PI] for phase portrait plotting
            var wrapped = (theta + PI) % (2.0 * PI)
            if (wrapped < 0) wrapped += 2.0 * PI
            out.add(PendulumPhasePoint((wrapped - PI).toFloat(), omega.toFloat()))

            val k1Th = omega
            val k1Om = accel(theta, omega, t)

            val k2Th = omega + 0.5 * dt * k1Om
            val k2Om = accel(theta + 0.5 * dt * k1Th, omega + 0.5 * dt * k1Om, t + 0.5 * dt)

            val k3Th = omega + 0.5 * dt * k2Om
            val k3Om = accel(theta + 0.5 * dt * k2Th, omega + 0.5 * dt * k2Om, t + 0.5 * dt)

            val k4Th = omega + dt * k3Om
            val k4Om = accel(theta + dt * k3Th, omega + dt * k3Om, t + dt)

            theta += (dt / 6.0) * (k1Th + 2.0 * k2Th + 2.0 * k3Th + k4Th)
            omega += (dt / 6.0) * (k1Om + 2.0 * k2Om + 2.0 * k3Om + k4Om)
            t += dt
        }
        return out
    }

    /**
     * Exact 1D electron quantum barrier tunneling transmission T(E, V0, L_nm)
     * plus Harmonic Oscillator probability density |psi_n(x)|^2 (n = 0..4).
     */
    fun solveQuantumTunnelingAndState(
        electronEnergyEv: Double,
        barrierHeightEv: Double,
        barrierWidthNm: Double,
        quantumNumberN: Int
    ): QuantumTunnelingResult {
        val eJ = electronEnergyEv.coerceAtLeast(0.05) * 1.602176634e-19
        val v0J = barrierHeightEv.coerceAtLeast(0.1) * 1.602176634e-19
        val widthM = barrierWidthNm.coerceIn(0.05, 5.0) * 1e-9
        val mE = 9.1093837015e-31
        val hBar = 1.054571817e-34

        val transmission = if (eJ < v0J) {
            val kappa = sqrt(2.0 * mE * (v0J - eJ)) / hBar
            val arg = (kappa * widthM).coerceAtMost(40.0)
            val s = sinh(arg)
            val denom = 1.0 + (v0J * v0J * s * s) / (4.0 * eJ * (v0J - eJ))
            (1.0 / denom).coerceIn(0.0, 1.0)
        } else if (abs(eJ - v0J) < 1e-22) {
            val k = sqrt(2.0 * mE * eJ) / hBar
            (1.0 / (1.0 + (k * widthM * 0.5) * (k * widthM * 0.5))).coerceIn(0.0, 1.0)
        } else {
            val k2 = sqrt(2.0 * mE * (eJ - v0J)) / hBar
            val s = sin(k2 * widthM)
            val denom = 1.0 + (v0J * v0J * s * s) / (4.0 * eJ * (eJ - v0J))
            (1.0 / denom).coerceIn(0.0, 1.0)
        }

        // Compute Hermite-Gaussian |psi_n(u)|^2 on u in [-3.5, 3.5]
        val samples = 96
        val wave = FloatArray(samples)
        val nState = quantumNumberN.coerceIn(0, 4)
        var maxP = 1e-9
        val rawP = DoubleArray(samples)
        for (i in 0 until samples) {
            val u = -3.5 + 7.0 * (i.toDouble() / (samples - 1))
            val hermite = when (nState) {
                0 -> 1.0
                1 -> 2.0 * u
                2 -> 4.0 * u * u - 2.0
                3 -> 8.0 * u * u * u - 12.0 * u
                else -> 16.0 * u * u * u * u - 48.0 * u * u + 12.0
            }
            val psi = hermite * exp(-0.5 * u * u)
            val prob = psi * psi
            rawP[i] = prob
            if (prob > maxP) maxP = prob
        }
        for (i in 0 until samples) {
            wave[i] = (rawP[i] / maxP).toFloat()
        }

        return QuantumTunnelingResult(
            transmissionProb = transmission,
            reflectionProb = (1.0 - transmission).coerceIn(0.0, 1.0),
            energyEv = electronEnergyEv,
            barrierEv = barrierHeightEv,
            waveProfile = wave
        )
    }

    /**
     * Explicit 1D Heat Diffusion PDE (du/dt = alpha * d2u/dx2) with Dirichlet zero boundaries.
     */
    fun solveHeatDiffusionPde(diffusivityScale: Float = 0.35f): HeatDiffusionResult {
        val grid = 48
        val r = diffusivityScale.coerceIn(0.05f, 0.45f)
        var u = FloatArray(grid) { i ->
            val d = (i - grid / 2f) / 4.0f
            exp(-d * d)
        }
        val snapshots = ArrayList<FloatArray>(4)
        snapshots.add(u.copyOf())

        for (step in 1..90) {
            val next = FloatArray(grid)
            for (i in 1 until grid - 1) {
                next[i] = u[i] + r * (u[i + 1] - 2f * u[i] + u[i - 1])
            }
            u = next
            if (step == 15 || step == 45 || step == 90) {
                snapshots.add(u.copyOf())
            }
        }
        val peakDecay = u.maxOrNull() ?: 0f
        return HeatDiffusionResult(snapshots = snapshots, peakDecayRatio = peakDecay)
    }
}
