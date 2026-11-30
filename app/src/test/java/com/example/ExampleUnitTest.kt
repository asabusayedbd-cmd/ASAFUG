package com.example

import com.example.data.model.RunningStats
import com.example.data.physics.KalmanFilter1D
import com.example.data.physics.PhysicsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class ExampleUnitTest {

    @Test
    fun testLogDistancePathLossCalculation() {
        val d1m = PhysicsCalculator.calculateDistanceMeters(rssi = -59f, txPower = -59, pathLossExponent = 2.0f)
        assertEquals(1.0f, d1m, 0.05f)

        val d10m = PhysicsCalculator.calculateDistanceMeters(rssi = -79f, txPower = -59, pathLossExponent = 2.0f)
        assertEquals(10.0f, d10m, 0.1f)
    }

    @Test
    fun testWaveAreaAndSpatialVolumeCalculations() {
        val dist = 2.0f
        assertEquals((4.0 * PI * dist * dist).toFloat(), PhysicsCalculator.calculateSphericalWaveArea(dist), 0.01f)
        assertEquals((PI * dist * dist).toFloat(), PhysicsCalculator.calculateCircularFootprintArea(dist), 0.01f)
        assertEquals(((4.0 / 3.0) * PI * dist * dist * dist).toFloat(), PhysicsCalculator.calculateSpatialVolumeM3(dist), 0.01f)

        // Uncertainty ring area between 2m and 3m = PI * (9 - 4) = 5 * PI
        assertEquals((5.0 * PI).toFloat(), PhysicsCalculator.calculateAnnulusAreaM2(2.0f, 3.0f), 0.01f)
    }

    @Test
    fun testElectricFieldAndFluxDensity() {
        val flux = PhysicsCalculator.calculatePowerFluxDensity(1.0f, 0f)
        assertTrue("Flux density at 1m for 0 dBm (1mW) should be ~79.57 uW/m^2", flux in 78f..81f)

        val eField = PhysicsCalculator.calculateElectricFieldMvM(1.0f, 0f)
        assertTrue("Electric field at 1m for 0 dBm should be ~173 mV/m", eField in 165f..180f)
    }

    @Test
    fun testFftDominantFrequencyDetection() {
        val sampleRate = 44100
        val targetFreq = 1000.0
        val samples = ShortArray(2048) { i ->
            (10000.0 * sin(2.0 * PI * targetFreq * i / sampleRate)).toInt().toShort()
        }
        val detectedFreq = PhysicsCalculator.computeFftDominantFrequencyHz(samples, 2048, sampleRate)
        // Parabolic-interpolated 2048-pt FFT achieves sub-Hz accuracy
        assertEquals(targetFreq.toFloat(), detectedFreq, 2.0f)
    }

    @Test
    fun testBarometricAltitudeCalculation() {
        val seaLevelAlt = PhysicsCalculator.calculateBarometricAltitude(1013.25f)
        assertEquals(0.0f, seaLevelAlt, 1.0f)

        val highAlt = PhysicsCalculator.calculateBarometricAltitude(900.0f)
        assertTrue("Altitude at 900 hPa should be above 900 meters", highAlt > 900f)

        val solvedQnh = PhysicsCalculator.calculateQnhSeaLevelPressure(1001.28f, 100.0)
        assertEquals(1013.25f, solvedQnh, 0.3f)
    }

    @Test
    fun testKalmanFilterNoiseReduction() {
        val kalman = KalmanFilter1D(q = 0.05f, r = 4.0f, initialState = -60f)
        var filtered = -60f
        for (i in 0 until 10) {
            val noisyVal = if (i % 2 == 0) -55f else -65f
            filtered = kalman.update(noisyVal)
        }
        assertTrue("Kalman filter smoothed output should be close to -60", kotlin.math.abs(filtered - (-60f)) < 3.0f)
    }

    @Test
    fun testRunningStatsComputation() {
        val stats = RunningStats(10)
        listOf(10f, 20f, 30f, 40f, 50f).forEach { stats.add(it) }
        val snapshot = stats.getSnapshot()

        assertEquals(30.0f, snapshot.mean, 0.01f)
        assertEquals(10.0f, snapshot.min, 0.01f)
        assertEquals(50.0f, snapshot.max, 0.01f)
        assertEquals(40.0f, snapshot.peakToPeak, 0.01f)
        assertEquals(5, snapshot.sampleCount)
    }

    @Test
    fun testSpeedAndMotionPhysics() {
        val stride = PhysicsCalculator.calculateWeinbergStrideMeters(accPeakToPeak = 8.0f)
        assertTrue("Weinberg stride should be realistic (0.5m..1.0m)", stride in 0.5f..1.0f)

        val ke = PhysicsCalculator.calculateKineticEnergyJoules(speedMps = 10f, massKg = 70f)
        assertEquals(3500f, ke, 0.1f)

        val momentum = PhysicsCalculator.calculateMomentumKgMs(speedMps = 10f, massKg = 70f)
        assertEquals(700f, momentum, 0.1f)

        val stopDist = PhysicsCalculator.calculateStoppingDistanceMeters(speedMps = 10f, frictionMu = 0.7f)
        assertTrue("Stopping distance at 10 m/s should be ~7.28m", stopDist in 7.0f..7.6f)
    }

    @Test
    fun testDbfsVibrationAndBleCompanyLookup() {
        val dbfsHalf = PhysicsCalculator.calculateDbfs(16384.0)
        assertEquals(-6.02f, dbfsHalf, 0.05f)

        val sampleRate = 100f
        val targetHz = 25.0
        val vibSamples = FloatArray(64) { i ->
            (9.81 + 1.5 * sin(2.0 * PI * targetHz * i / sampleRate)).toFloat()
        }
        val (rms, peakHz) = PhysicsCalculator.computeVibrationSpectrum(vibSamples, sampleRate)
        assertTrue("AC-coupled RMS should be close to 1.5 / sqrt(2) = 1.06", rms in 0.9f..1.2f)
        assertEquals(25.0f, peakHz, 1.5f)

        assertEquals("Apple Inc.", PhysicsCalculator.identifyBleCompany(0x004C))
        assertEquals("Samsung Electronics", PhysicsCalculator.identifyBleCompany(0x0075))
        assertEquals("Google LLC", PhysicsCalculator.identifyBleCompany(0x00E0))
    }
}
