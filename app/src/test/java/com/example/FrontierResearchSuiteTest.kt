package com.example

import com.example.data.location.InertialNavSlamEngine
import com.example.data.mesh.AcousticModemBand
import com.example.data.mesh.PhysicalLayerModemEngine
import com.example.data.model.BleDevicePhysics
import com.example.data.model.DeviceCategory
import com.example.data.model.EnvironmentalData
import com.example.data.model.KinematicsData
import com.example.data.science.ChaosComplexityEngine
import com.example.data.science.ComputationalPhysicsEngine
import com.example.data.science.QuantumNistSuiteEngine
import com.example.data.security.CyberPhysicalForensicsEngine
import com.example.data.sensor.AcousticsResearchEngine
import com.example.data.sensor.BiophysicsPpgEngine
import com.example.data.sensor.OpticalSpectrometerEngine
import com.example.data.sensor.SeismoGeoPhysicsEngine
import com.example.data.universe.Sgp4SatelliteEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class FrontierResearchSuiteTest {

    @Test
    fun testQuantumNistSuiteEngine() {
        val rng = Random(42L)
        val balancedBits = IntArray(256) { if (rng.nextBoolean()) 1 else 0 }
        val passRes = QuantumNistSuiteEngine.evaluateBitStream(balancedBits)
        assertEquals(256, passRes.bitCount)
        assertTrue("Uniform bits should pass Monobit (p >= 0.01)", passRes.monobitPValue >= 0.01)
        assertTrue("Uniform bits should pass Runs (p >= 0.01)", passRes.runsPValue >= 0.01)
        assertTrue("Min-entropy should be > 4 bits/byte", passRes.minEntropyBitsPerByte > 4.0)
        assertTrue(passRes.passedTests >= 2)

        val allZeros = IntArray(128) { 0 }
        val failRes = QuantumNistSuiteEngine.evaluateBitStream(allZeros)
        assertEquals("BIASED_SOURCE", failRes.statusCode)
        assertEquals(0, failRes.passedTests)
    }

    @Test
    fun testChaosComplexityEngine() {
        val periodic = DoubleArray(96) { i -> sin(2.0 * PI * i / 16.0) }
        val resPeriodic = ChaosComplexityEngine.analyzeSeries(periodic)
        assertEquals(96, resPeriodic.sampleCount)
        assertTrue("Periodic sine should have low Sample Entropy (< 0.45)", resPeriodic.sampleEntropy < 0.45)

        val rng = Random(7L)
        var acc = 0.0
        val persistent = DoubleArray(128) {
            acc += 0.25 + (rng.nextDouble() - 0.5) * 0.2
            acc
        }
        val resPersistent = ChaosComplexityEngine.analyzeSeries(persistent)
        assertTrue("Trending walk should have Hurst H > 0.65 (was ${resPersistent.hurstExponent})", resPersistent.hurstExponent > 0.65)
    }

    @Test
    fun testComputationalPhysicsEngine() {
        val lorenz = ComputationalPhysicsEngine.solveLorenzAttractor(steps = 450, dt = 0.012)
        assertEquals(450, lorenz.primaryTrajectory.size)
        assertEquals(450, lorenz.perturbedTrajectory.size)
        assertTrue("Butterfly perturbation should remain finite and non-negative", lorenz.finalDivergence >= 0.0 && lorenz.finalDivergence.isFinite())

        val pendulum = ComputationalPhysicsEngine.solveDrivenPendulumPhase(steps = 200)
        assertEquals(200, pendulum.size)
        assertTrue(pendulum.all { it.thetaRad in -3.2f..3.2f })

        val tunnel = ComputationalPhysicsEngine.solveQuantumTunnelingAndState(
            electronEnergyEv = 3.0,
            barrierHeightEv = 5.0,
            barrierWidthNm = 0.25,
            quantumNumberN = 2
        )
        assertTrue("Tunneling probability must be in (0, 1)", tunnel.transmissionProb > 0.0 && tunnel.transmissionProb < 1.0)
        assertEquals(1.0, tunnel.transmissionProb + tunnel.reflectionProb, 1e-6)
        assertEquals(96, tunnel.waveProfile.size)

        val heat = ComputationalPhysicsEngine.solveHeatDiffusionPde(diffusivityScale = 0.35f)
        assertEquals(4, heat.snapshots.size)
        assertTrue("Heat peak must decay below initial normalized 1.0", heat.peakDecayRatio in 0.05f..0.95f)
    }

    @Test
    fun testSgp4SatelliteEngine() {
        val nowMs = 1_750_485_600_000L
        val sats = Sgp4SatelliteEngine.propagateAll(nowMs, obsLatDeg = 23.75, obsLonDeg = 90.39, obsAltMeters = 15.0)
        assertEquals(6, sats.size)

        val iss = sats.first { it.def.noradId == 25544 }
        assertTrue("ISS altitude ~380..460 km (was ${iss.altitudeKm})", iss.altitudeKm in 350.0..480.0)
        assertTrue("ISS orbital speed ~7.5..7.9 km/s", iss.orbitalSpeedKmS in 7.3..8.0)
        assertTrue(iss.azimuthDeg in 0f..360f)
        assertTrue(iss.elevationDeg in -90f..90f)
        assertTrue(iss.slantRangeKm > 300.0)

        val gps = sats.first { it.def.noradId == 28474 }
        assertTrue("GPS MEO altitude ~19,500..21,000 km", gps.altitudeKm in 19_000.0..21_500.0)
    }

    @Test
    fun testPhysicalLayerAcousticFskModemRoundTrip() {
        val message = "OMNI-73"
        val pcmUltra = PhysicalLayerModemEngine.encodeFskPacketToPcm(
            payload = message.toByteArray(Charsets.UTF_8),
            band = AcousticModemBand.ULTRASONIC,
            sampleRate = 44100
        )
        val decodedUltra = PhysicalLayerModemEngine.demodulatePcmForTest(pcmUltra, AcousticModemBand.ULTRASONIC, 44100)
        assertEquals(message, decodedUltra)

        val banglaMsg = "SOS 23.75"
        val pcmAudible = PhysicalLayerModemEngine.encodeFskPacketToPcm(
            payload = banglaMsg.toByteArray(Charsets.UTF_8),
            band = AcousticModemBand.AUDIBLE_ROBUST,
            sampleRate = 44100
        )
        val decodedAudible = PhysicalLayerModemEngine.demodulatePcmForTest(pcmAudible, AcousticModemBand.AUDIBLE_ROBUST, 44100)
        assertEquals(banglaMsg, decodedAudible)
    }

    @Test
    fun testSeismoGeoPhysicsEngine() {
        val sr = 40f
        val n = 64
        // Strong 5 Hz horizontal resonance vs weak vertical motion
        val ax = FloatArray(n) { i -> (0.8 * sin(2.0 * PI * 5.0 * i / sr)).toFloat() }
        val ay = FloatArray(n) { i -> (0.6 * sin(2.0 * PI * 5.0 * i / sr)).toFloat() }
        val az = FloatArray(n) { i -> (9.81 + 0.05 * sin(2.0 * PI * 5.0 * i / sr)).toFloat() }

        val res = SeismoGeoPhysicsEngine.computeNakamuraHvsr(
            axSamples = ax,
            aySamples = ay,
            azSamples = az,
            sampleRateHz = sr,
            tempC = 30f,
            dewPointC = 26f,
            pressureHpa = 1002f
        )
        assertEquals(5.0f, res.predominantFreqHz, 1.0f)
        assertTrue("HVSR amplification A0 must exceed 2.0 (was ${res.hvsrAmplificationA0})", res.hvsrAmplificationA0 > 2.0f)
        assertEquals(500.0f, res.lclCloudBaseMeters, 1.0f)
        assertEquals("CONVECTIVE / STORM RISK", res.convectiveInstabilityProxy)
    }

    @Test
    fun testOpticalSpectrometerEngine() {
        val d65 = OpticalSpectrometerEngine.analyzeRgbSample(255f, 255f, 255f, referenceI0 = null)
        assertTrue("D65 white CCT should be near 6500K (was ${d65.correlatedColorTempK})", d65.correlatedColorTempK in 6000..7000)
        assertEquals(0.3127f, d65.cieX, 0.01f)
        assertEquals(0.3290f, d65.cieY, 0.01f)
        assertFalse(d65.hasWhiteReference)

        val attenuated = OpticalSpectrometerEngine.analyzeRgbSample(127.5f, 127.5f, 127.5f, referenceI0 = d65.intensityI)
        assertTrue(attenuated.hasWhiteReference)
        assertEquals(0.301f, attenuated.beerLambertAbsorbance, 0.02f)
        assertEquals(50.0f, attenuated.transmittancePct, 1.5f)
    }

    @Test
    fun testBiophysicsPpgEngine() {
        // 72 BPM = 1.2 Hz pulse @ 30 fps over 6 seconds (180 frames)
        val n = 180
        val timestamps = LongArray(n) { i -> 1_000_000L + i * 33L }
        val red = FloatArray(n) { i ->
            val tSec = (i * 33.0) / 1000.0
            (210.0 + 4.5 * sin(2.0 * PI * 1.2 * tSec)).toFloat()
        }
        val res = BiophysicsPpgEngine.analyzeSyntheticRedSeries(timestamps, red)
        assertTrue(res.isFingerDetected)
        assertEquals(72.0, res.heartRateBpm.toDouble(), 5.0)
        assertTrue(res.waveformNormalized.isNotEmpty())
        assertTrue(res.lastIbiMs in 700..950)
    }

    @Test
    fun testAcousticsResearchEngine() {
        val sr = 44100
        val count = sr * 2
        val samples = ShortArray(count)
        // Impulse at 0.2s decaying by 60 dB in 0.6s -> RT60 ~ 0.6s, tone at 860 Hz
        val onset = (sr * 0.2).toInt()
        for (i in onset until count) {
            val t = (i - onset).toDouble() / sr
            val env = exp(-6.9078 * t / 0.6)
            samples[i] = (20000.0 * env * sin(2.0 * PI * 860.0 * t)).toInt().toShort()
        }
        val res = AcousticsResearchEngine.analyzeImpulseBuffer(samples, count, sr)
        assertTrue(res.hasResult)
        assertEquals(0.6f, res.rt60Seconds, 0.12f)
        assertEquals(860f, res.impulsePeakFreqHz, 120f)
    }

    @Test
    fun testInertialNavSlamAndCyberPhysicalForensics() {
        val slam = InertialNavSlamEngine()
        // Walk a 14-node loop returning near origin with matching magnetic vector
        for (i in 0 until 15) {
            val x = if (i < 13) i * 0.8f else 0.2f
            val y = if (i < 13) (i % 3) * 0.5f else 0.1f
            slam.recordState(
                posX = x,
                posY = y,
                linearAccMag = if (i % 2 == 0) 0.1f else 1.5f,
                gyroMag = 0.05f,
                magX = 28.0f,
                magY = -12.0f,
                magZ = 34.0f,
                totalB = 45.6f,
                timestampMs = 10_000L + i * 1000L
            )
        }
        assertTrue("SLam trajectory should record stepped nodes", slam.state.value.trajectory.size >= 10)
        assertTrue("Loop closure should trigger when revisiting origin with identical B", slam.state.value.loopClosuresDetected >= 1)

        val forensics = CyberPhysicalForensicsEngine()
        val spoofedKin = KinematicsData(
            hasGpsFix = true,
            gpsSpeedMps = 25.0f,
            pdrSpeedMps = 0.0f,
            linearAccMag = 0.02f,
            angularVelocityMag = 0.01f,
            altitudeGpsMeters = 1200.0,
            gpsAccuracyMeters = 120f,
            multipathCount = 6
        )
        val baroEnv = EnvironmentalData(hasBarometer = true, barometricAltitudeMeters = 20f)
        val apList = listOf(
            BleDevicePhysics(
                address = "AA:BB:CC:DD:EE:FF",
                name = "LabAP",
                category = DeviceCategory.WIFI,
                rawRssi = -55,
                filteredRssi = -55f,
                estimatedDistanceMeters = 3f,
                minDistanceMeters = 2f,
                maxDistanceMeters = 4f,
                sphericalWaveAreaM2 = 0f,
                circularFootprintAreaM2 = 0f,
                uncertaintyRingAreaM2 = 0f,
                spatialVolumeM3 = 0f,
                powerFluxDensityUwM2 = 0f,
                electricFieldMvM = 0f,
                fresnelZoneRadiusMeters = 0f,
                fsplDb = 0f
            )
        )
        val fState = forensics.evaluate(apList, spoofedKin, baroEnv)
        assertTrue("Spoofed GPS + baro/kinematic mismatch must reduce integrity < 65", fState.isSpoofSuspected)
        assertNotNull(fState.spoofRiskLabelEn)
    }
}
