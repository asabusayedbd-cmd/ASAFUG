package com.example

import com.example.data.model.EnvironmentalData
import com.example.data.model.KinematicsData
import com.example.data.model.RunningStats
import com.example.data.physics.AdvancedSignalMath
import com.example.data.physics.KalmanFilter1D
import com.example.data.physics.PhysicsCalculator
import com.example.data.spectrum.SpatialHeatmapEngine
import com.example.data.telemetry.BlackBoxRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

    @Test
    fun testAdvancedSignalMathHarmonicsTrilaterationSonarAndSha256() {
        // 1. Vibration harmonics (12 Hz fundamental + 24 Hz 2nd harmonic)
        val sr = 100f
        val samples = FloatArray(64) { i ->
            (9.81 + 1.4 * sin(2.0 * PI * 12.0 * i / sr) + 0.5 * sin(2.0 * PI * 24.0 * i / sr)).toFloat()
        }
        val harmonics = AdvancedSignalMath.computeVibrationHarmonics(samples, sr)
        assertEquals(12.0f, harmonics.fundamentalHz, 1.5f)
        assertEquals(24.0f, harmonics.secondHarmonicHz, 2.5f)
        assertTrue(AdvancedSignalMath.computeStaLtaRatio(0.4f, 0.1f) >= 3.9f)

        // 2. 2D Gauss-Newton Trilateration at target (3.0, 4.0)
        val anchors = listOf(
            (0f to 0f) to 5.0f,
            (6f to 0f) to 5.0f,
            (0f to 8f) to 5.0f
        )
        val solved = AdvancedSignalMath.solve2DTrilateration(anchors)
        assertNotNull(solved)
        assertEquals(3.0f, solved!!.first, 0.05f)
        assertEquals(4.0f, solved.second, 0.05f)

        // 3. Ultrasonic Chirp cross-correlation echo at 1.5m round-trip
        val audioSr = 44100
        val speedOfSound = 343f
        val chirp = AdvancedSignalMath.generateUltrasonicChirp(audioSr, durationMs = 4)
        val delaySamples = ((2.0 * 1.5 / speedOfSound) * audioSr).toInt()
        val rec = ShortArray(5000)
        val directStart = 200
        for (i in chirp.indices) {
            rec[directStart + i] = chirp[i]
            rec[directStart + delaySamples + i] = (rec[directStart + delaySamples + i] + (chirp[i] * 0.4).toInt()).toShort()
        }
        val echo = AdvancedSignalMath.computeCrossCorrelationEchoMeters(rec, rec.size, chirp, audioSr, speedOfSound)
        assertNotNull(echo)
        assertEquals(1.5f, echo!!.first, 0.08f)

        // 4. SHA-256 hex digest length = 64
        val hash = AdvancedSignalMath.computeSha256Hex("omnisense")
        assertEquals(64, hash.length)
    }

    @Test
    fun testSpatialHeatmapAndBlackBoxExports() {
        val heatmap = SpatialHeatmapEngine()
        heatmap.recordSample(0.1f, 0.1f, magDeltaUt = 5f, rfDbm = -60f, soundDb = 50f, lat = 23.75, lon = 90.39)
        heatmap.recordSample(0.2f, 0.1f, magDeltaUt = 15f, rfDbm = -50f, soundDb = 60f, lat = 23.75, lon = 90.39)
        assertEquals(1, heatmap.state.value.cells.size)
        assertEquals(10f, heatmap.state.value.cells.first().magDeltaUt, 0.01f)
        val geoJson = heatmap.exportGeoJson(23.75, 90.39, hasGpsOrigin = true)
        assertTrue(geoJson.contains("FeatureCollection"))
        assertTrue(geoJson.contains("omnisense_sha256"))

        val blackBox = BlackBoxRecorder()
        blackBox.startRecording()
        blackBox.recordFrame(
            env = EnvironmentalData(pressureHpa = 1012f, totalMagneticFieldUf = 44f, soundLevelDb = 55f),
            kin = KinematicsData(hasGpsFix = true, latitude = 23.75, longitude = 90.39, fusedSpeedMps = 1.5f),
            nearbyCount = 4
        )
        blackBox.stopRecording()
        assertEquals(1, blackBox.state.value.frameCount)
        assertEquals(64, blackBox.state.value.sha256Seal.length)
        assertTrue(blackBox.exportSealedCsv().contains("# SHA-256:"))
        assertTrue(blackBox.exportGpx().contains("<trkpt lat=\"23.750000\""))
    }

    @Test
    fun testHighSecurityOuiOpenDroneIdStalkerAndRfAudit() {
        // 1. Real IEEE OUI lookup (Hikvision CCTV + DJI Drone + Randomized MAC check)
        val hik = com.example.data.security.OuiVendorDatabase.lookupMac("B4:A3:82:11:22:33")
        assertNotNull(hik)
        assertEquals("Hikvision", hik!!.vendorName)
        assertEquals(com.example.data.security.OuiCategory.CAMERA_CCTV, hik.category)

        val dji = com.example.data.security.OuiVendorDatabase.lookupMac("60:60:1F:AA:BB:CC")
        assertNotNull(dji)
        assertEquals(com.example.data.security.OuiCategory.DRONE_UAV, dji!!.category)
        assertTrue(com.example.data.security.OuiVendorDatabase.isRandomizedMac("DA:11:22:33:44:55"))

        // 2. Real ASTM F3411 / OpenDroneID binary frame parsing (Basic ID 0x0 + Location 0x1 pack 0xF)
        val pack = ByteArray(3 + 25 * 2)
        pack[0] = 0xF0.toByte() // Message Pack
        pack[1] = 25.toByte()
        pack[2] = 2.toByte()
        // Block 0: Basic ID (type 0x0), Multirotor (0x2), ID "UAV123456"
        pack[3] = 0x00.toByte()
        pack[4] = 0x02.toByte()
        "UAV123456".toByteArray(Charsets.US_ASCII).copyInto(pack, 5)
        // Block 1: Location (type 0x1), lat=23.7500000, lon=90.3900000, geoAlt=150m
        val blk1 = 3 + 25
        pack[blk1] = 0x10.toByte()
        pack[blk1 + 2] = 90.toByte()
        pack[blk1 + 3] = 20.toByte() // 5.0 m/s
        val latInt = 237_500_000
        val lonInt = 903_900_000
        pack[blk1 + 5] = (latInt and 0xFF).toByte()
        pack[blk1 + 6] = ((latInt ushr 8) and 0xFF).toByte()
        pack[blk1 + 7] = ((latInt ushr 16) and 0xFF).toByte()
        pack[blk1 + 8] = ((latInt ushr 24) and 0xFF).toByte()
        pack[blk1 + 9] = (lonInt and 0xFF).toByte()
        pack[blk1 + 10] = ((lonInt ushr 8) and 0xFF).toByte()
        pack[blk1 + 11] = ((lonInt ushr 16) and 0xFF).toByte()
        pack[blk1 + 12] = ((lonInt ushr 24) and 0xFF).toByte()
        val parsed = com.example.data.security.OpenDroneIdParser.parseBleServiceData(pack)
        assertNotNull(parsed)
        assertEquals("UAV123456", parsed!!.droneId)
        assertEquals(23.75, parsed.droneLat!!, 0.0001)
        assertEquals(90.39, parsed.droneLon!!, 0.0001)
        assertEquals(5.0f, parsed.speedMps!!, 0.01f)

        // 3. Anti-Stalker persistence tracker across >150m displacement
        val tracker = com.example.data.security.StalkerPersistenceTracker()
        tracker.observe("fp_airtag_1", "Hidden Tag", "AA:BB:CC:11:22:33", "Apple Find My", -58f, true, 23.7500, 90.3900, 1000L)
        tracker.observe("fp_airtag_1", "Hidden Tag", "AA:BB:CC:44:55:66", "Apple Find My", -55f, true, 23.7530, 90.3900, 12 * 60_000L)
        val alerts = tracker.getActiveFollowAlerts(12 * 60_000L)
        assertEquals(1, alerts.size)
        assertTrue(alerts.first().followDistanceMeters > 300f)
        assertTrue(alerts.first().followScorePercent >= 50)

        // 4. Relative steering zone classification
        assertEquals(com.example.data.security.SteeringZone.FRONT, com.example.data.security.TargetLockHomingEngine.classifySteeringZone(10f))
        assertEquals(com.example.data.security.SteeringZone.HARD_LEFT, com.example.data.security.TargetLockHomingEngine.classifySteeringZone(-95f))
        assertEquals(com.example.data.security.SteeringZone.SLIGHT_RIGHT, com.example.data.security.TargetLockHomingEngine.classifySteeringZone(40f))
        assertEquals(com.example.data.security.SteeringZone.BEHIND, com.example.data.security.TargetLockHomingEngine.classifySteeringZone(170f))

        // 5. Evil-Twin Wi-Fi audit
        val evilDevices = listOf(
            com.example.data.model.BleDevicePhysics(
                address = "11:22:33:44:55:01",
                name = "OfficeNet",
                category = com.example.data.model.DeviceCategory.WIFI,
                rawRssi = -60,
                filteredRssi = -60f,
                estimatedDistanceMeters = 5f,
                minDistanceMeters = 4f,
                maxDistanceMeters = 6f,
                sphericalWaveAreaM2 = 0f,
                circularFootprintAreaM2 = 0f,
                uncertaintyRingAreaM2 = 0f,
                spatialVolumeM3 = 0f,
                powerFluxDensityUwM2 = 0f,
                electricFieldMvM = 0f,
                fresnelZoneRadiusMeters = 0f,
                fsplDb = 0f,
                wifiCapabilities = "WPA2"
            ),
            com.example.data.model.BleDevicePhysics(
                address = "11:22:33:44:55:02",
                name = "OfficeNet",
                category = com.example.data.model.DeviceCategory.WIFI,
                rawRssi = -42,
                filteredRssi = -42f,
                estimatedDistanceMeters = 1.5f,
                minDistanceMeters = 1f,
                maxDistanceMeters = 2f,
                sphericalWaveAreaM2 = 0f,
                circularFootprintAreaM2 = 0f,
                uncertaintyRingAreaM2 = 0f,
                spatialVolumeM3 = 0f,
                powerFluxDensityUwM2 = 0f,
                electricFieldMvM = 0f,
                fresnelZoneRadiusMeters = 0f,
                fsplDb = 0f,
                wifiCapabilities = "Open"
            )
        )
        val audits = com.example.data.security.RfAuditEngine.auditSpectrum(evilDevices)
        assertEquals(1, audits.size)
        assertEquals("EVIL_TWIN_WIFI", audits.first().category)
    }

    @Test
    fun testUniverseEphemerisRelativityBlackHolesAndIssLookAngles() {
        // 1. J2000.0 epoch Julian Date: 2000-01-01T12:00:00Z = 946728000000L ms -> JD 2451545.0
        val jd2000 = com.example.data.universe.UniversePhysicsEngine.computeJulianDate(946_728_000_000L)
        assertEquals(2_451_545.0, jd2000, 0.0001)

        // 2. Solar & Lunar telemetry for Dhaka (23.75 N, 90.39 E) at June Solstice noon UTC (~06:00 UTC = 12:00 BST)
        // 2025-06-21T06:00:00Z = 1750485600000L
        val cosmicEast = com.example.data.universe.UniversePhysicsEngine.computeCosmicTelemetry(
            utcMillis = 1_750_485_600_000L,
            latDeg = 23.75,
            lonDeg = 90.39,
            altitudeMeters = 2000.0,
            speedMps = 20.0f,
            headingDeg = 90.0f, // Eastward
            pitchDeg = -45.0f
        )
        assertTrue("Solar elevation at Dhaka noon on June solstice should be near zenith (>75 deg)", cosmicEast.solarElevationDeg > 75f)
        assertTrue("Moon phase percentage must be 0..100", cosmicEast.moonPhasePercent in 0f..100f)
        assertTrue("Air mass near zenith should be ~1.0..1.1", (cosmicEast.solarAirMass ?: 99f) in 1.0f..1.1f)
        assertTrue("GR altitude time dilation at 2000m should be positive", cosmicEast.gravitationalTimeDilationNsDay > 0.0)
        assertTrue("Eötvös delta g moving East should be negative (lighter)", cosmicEast.eotvosGravityDeltaMgal < 0.0)

        val cosmicWest = com.example.data.universe.UniversePhysicsEngine.computeCosmicTelemetry(
            utcMillis = 1_750_485_600_000L,
            latDeg = 23.75,
            lonDeg = 90.39,
            altitudeMeters = 2000.0,
            speedMps = 20.0f,
            headingDeg = 270.0f, // Westward
            pitchDeg = -45.0f
        )
        assertTrue("Eötvös delta g moving West should be > moving East", cosmicWest.eotvosGravityDeltaMgal > cosmicEast.eotvosGravityDeltaMgal)

        // 3. Schwarzschild Radius of the Sun (~2953 m) & Hawking Temp (~6.17e-8 K)
        val sunRs = com.example.data.universe.UniversePhysicsEngine.calculateSchwarzschildRadiusMeters(
            com.example.data.universe.UniversePhysicsEngine.SOLAR_MASS_KG
        )
        assertEquals(2953.0, sunRs, 10.0)
        val sunHawking = com.example.data.universe.UniversePhysicsEngine.calculateHawkingTemperatureKelvin(
            com.example.data.universe.UniversePhysicsEngine.SOLAR_MASS_KG
        )
        assertTrue("Solar Hawking temperature ~6.17e-8 K", sunHawking in 5.5e-8..7.0e-8)

        // 4. Lorentz Factor & Hubble Distance
        assertEquals(1.0, com.example.data.universe.UniversePhysicsEngine.calculateLorentzFactor(0.0), 0.0001)
        assertEquals(2.294, com.example.data.universe.UniversePhysicsEngine.calculateLorentzFactor(0.9), 0.01)
        assertTrue("Hubble distance at z=1 should be > 2000 Mpc", com.example.data.universe.UniversePhysicsEngine.calculateHubbleDistanceMpc(1.0) > 2000.0)

        // 5. 3D ECEF ISS Look-Angle Solver: directly overhead at 420 km -> slant ~420 km, elevation ~90 deg
        val zenithPass = com.example.data.universe.SpaceWeatherHub.computeSatelliteLookAngles(
            obsLat = 23.75,
            obsLon = 90.39,
            satLat = 23.75,
            satLon = 90.39,
            satAltKm = 420.0
        )
        assertEquals(420.0, zenithPass.first, 0.5)
        assertEquals(90.0f, zenithPass.third, 0.5f)
    }

    @Test
    fun testPlanetaryEphemerisJplCadAndWifiChannelAnalyzer() {
        // 1. Keplerian planets at Dhaka: verify all 5 planets produce valid distances & light travel times
        val nowMs = 1_750_485_600_000L
        val planets = com.example.data.universe.PlanetaryEphemerisEngine.computeVisiblePlanets(nowMs, 23.75, 90.39)
        assertEquals(5, planets.size)
        val jupiter = planets.first { it.id == "jupiter" }
        assertTrue("Jupiter distance should be ~4..6.5 AU", jupiter.distanceAu in 3.8..6.8)
        assertTrue("Jupiter light time should be >30 min", jupiter.lightTimeMinutes > 30.0)

        // 2. Solar twilight & cosmic orbital speed (~29.2..30.3 km/s)
        val twilight = com.example.data.universe.PlanetaryEphemerisEngine.computeSolarTwilightAndCosmicSpeed(nowMs, 23.75, 90.39)
        assertTrue("Daylight on June solstice at 23.75N should be >13h", twilight.daylightHours in 13.0..14.0)
        assertTrue("Earth solar orbital speed should be ~29..30.5 km/s", twilight.earthSolarOrbitalSpeedKmS in 29.0..30.5)
        assertTrue("Sun light travel time should be ~8.1..8.5 min", twilight.sunLightTravelMinutes in 8.1..8.5)

        // 3. Sky-aim matcher exactly centered on Polaris (~2.53h, +89.264 deg)
        val match = com.example.data.universe.PlanetaryEphemerisEngine.findClosestSkyTarget(2.53, 89.264, planets)
        assertTrue(match.nameEn.contains("Polaris"))
        assertEquals(0.0f, match.angularSeparationDeg, 0.2f)

        // 4. Wi-Fi channel frequency converter & congestion scoring
        assertEquals(1, com.example.data.spectrum.WifiChannelAnalyzer.frequencyToChannel(2412))
        assertEquals(6, com.example.data.spectrum.WifiChannelAnalyzer.frequencyToChannel(2437))
        assertEquals(149, com.example.data.spectrum.WifiChannelAnalyzer.frequencyToChannel(5745))
        val sampleAps = listOf(
            com.example.data.model.BleDevicePhysics(
                address = "00:11:22:33:44:01",
                name = "BusyRouter",
                category = com.example.data.model.DeviceCategory.WIFI,
                frequencyMhz = 2412f,
                rawRssi = -45,
                filteredRssi = -45f,
                estimatedDistanceMeters = 2f,
                minDistanceMeters = 1.5f,
                maxDistanceMeters = 2.5f,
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
        val audit = com.example.data.spectrum.WifiChannelAnalyzer.analyze(sampleAps)
        assertEquals(1, audit.totalWifiAps)
        assertTrue("Channel 6 or 11 should be cleaner than Ch 1", audit.best24GhzChannel != 1)
    }

    @Test
    fun testDeepSkyCatalogAndHardwareMetrology() {
        // 1. Offline Deep-Sky Catalog (30 Nebulae/Galaxies/Clusters/Stars) + Galactic Plane + Lunar Perigee/Apogee
        assertTrue("Deep sky catalog should contain >= 30 objects", com.example.data.universe.DeepSkyCatalogEngine.catalog.size >= 30)
        val nowMs = 1_750_485_600_000L
        val deepPts = com.example.data.universe.DeepSkyCatalogEngine.computeVisibleDeepSky(nowMs, 23.75, 90.39)
        assertEquals(com.example.data.universe.DeepSkyCatalogEngine.catalog.size, deepPts.size)
        val galacticArc = com.example.data.universe.DeepSkyCatalogEngine.computeGalacticPlaneArc(nowMs, 23.75, 90.39)
        assertEquals(24, galacticArc.size)

        val m42Match = com.example.data.universe.DeepSkyCatalogEngine.findClosestDeepSkyOrPlanet(5.588, -5.391, emptyList())
        assertTrue("Aiming at M42 should lock Orion Nebula", m42Match.nameEn.contains("M42"))
        assertEquals(0.0f, m42Match.angularSeparationDeg, 0.2f)

        val lunar = com.example.data.universe.DeepSkyCatalogEngine.computeLunarGeometry(nowMs)
        assertTrue("Moon distance must be 350,000..410,000 km", lunar.distanceKm in 350_000.0..410_000.0)
        assertTrue("Moon angular diameter must be 28..34 arcmin", lunar.angularDiameterArcmin in 28.0f..34.0f)

        // 2. Narrowband 19,000 Hz Ultrasonic Covert Beacon Sniffer
        val sr = 44100
        val signal = ShortArray(2048) { i ->
            (8000.0 * sin(2.0 * PI * 19_000.0 * i / sr)).toInt().toShort()
        }
        val beacon = com.example.data.sensor.HardwareMetrologyEngine.detectUltrasonicBeacon(signal, signal.size, sr)
        assertTrue("19 kHz pure tone should trigger ultrasonic beacon detector", beacon.isBeaconDetected)
        assertEquals(19_000f, beacon.peakFreqHz, 300f)

        // 3. CameraX Rolling-Shutter 100 Hz Flicker (50 Hz AC mains full-wave optical ripple)
        val rows = FloatArray(240) { y ->
            val t = (y.toDouble() / 240.0) * 0.022 // 22ms readout
            (128.0 + 35.0 * sin(2.0 * PI * 100.0 * t)).toFloat()
        }
        val flicker = com.example.data.sensor.HardwareMetrologyEngine.analyzeRollingShutterFlicker(rows, 22.0)
        assertEquals(100f, flicker.dominantFlickerHz, 12f)
        assertTrue("Modulation depth should be ~27%", flicker.modulationDepthPercent > 15f)

        // 4. Quantum Sensor TRNG Von Neumann Debiaser
        val trng = com.example.data.sensor.HardwareMetrologyEngine.QuantumSensorTrng()
        for (k in 0 until 200) {
            trng.feedSensorSample(
                9.81f + (k % 7) * 0.00137f,
                0.012f + ((k * 3) % 11) * 0.00091f,
                43.2f + ((k * 5) % 13) * 0.0021f
            )
        }
        val snap = trng.getCurrentSnapshot()
        assertTrue("TRNG should accumulate debiased bits", snap.debiasedBitsCount > 0)
        if (snap.hexKey128Bit.isNotBlank()) {
            assertTrue(snap.shannonEntropyBitsPerByte > 0.0)
        }
    }

    @Test
    fun testBleOffGridMeshCodecAndReassembly() {
        // 1. Legacy multi-chunk encoding of bilingual Bangla + English message (<= 24 bytes per BLE AD frame)
        val banglaEng = "জরুরি সাহায্য লাগবে! Meet at Dhaka Gate Lat:23.7512, Lon:90.3910 OK"
        val chunks = com.example.data.mesh.BleMeshPacketCodec.encodeLegacyChunks(
            msgId = 4123,
            senderId = "AB12",
            text = banglaEng,
            isSos = true,
            ttl = 4
        )
        assertTrue("Message must produce multiple <=24B chunks", chunks.size >= 4)
        assertTrue("Every Legacy BLE ServiceData chunk must fit within 24 bytes", chunks.all { it.size <= 24 })

        // 2. Reassemble out-of-order chunks on receiver node "XY99" & verify duplicate suppression
        val reassembler = com.example.data.mesh.BleMeshReassembler(localNodeId = "XY99")
        var result: com.example.data.mesh.BleMeshPacketCodec.ReassembledMessage? = null
        for (raw in chunks.reversed()) {
            val decoded = com.example.data.mesh.BleMeshPacketCodec.decodePacket(raw)
                as? com.example.data.mesh.BleMeshPacketCodec.DecodedChunk
            assertNotNull(decoded)
            val candidate = reassembler.ingest(decoded!!)
            if (candidate != null) result = candidate
        }
        assertNotNull("Reassembled message must not be null", result)
        assertEquals(banglaEng, result!!.text)
        assertTrue(result.isSos)
        assertEquals(4, result.ttlRemaining)

        // Second ingest of same chunk must be deduplicated cleanly
        val dupChunk = com.example.data.mesh.BleMeshPacketCodec.decodePacket(chunks.first())
            as com.example.data.mesh.BleMeshPacketCodec.DecodedChunk
        assertEquals(null, reassembler.ingest(dupChunk))

        // 3. Bit-flip CRC-8 corruption must be rejected
        val corrupted = chunks.first().copyOf()
        corrupted[corrupted.size - 1] = (corrupted[corrupted.size - 1].toInt() xor 0xFF).toByte()
        assertEquals(null, com.example.data.mesh.BleMeshPacketCodec.decodePacket(corrupted))

        // 4. Extended Single-Frame Coded PHY (100-400m) encode/decode round-trip
        val extBytes = com.example.data.mesh.BleMeshPacketCodec.encodeExtendedSingleFrame(
            msgId = 8891,
            senderId = "CD34",
            text = banglaEng,
            isSos = false,
            ttl = 3
        )
        val extDecoded = com.example.data.mesh.BleMeshPacketCodec.decodePacket(extBytes)
            as? com.example.data.mesh.BleMeshPacketCodec.DecodedChunk
        assertNotNull(extDecoded)
        val extMsg = reassembler.ingest(extDecoded!!)
        assertNotNull(extMsg)
        assertEquals(banglaEng, extMsg!!.text)

        // 5. Same-Time Tab-Open Presence Heartbeat round-trip
        val hbBytes = com.example.data.mesh.BleMeshPacketCodec.encodePresenceHeartbeat(
            senderId = "EF56",
            isTabOpen = true,
            isAccepterArmed = true,
            supportsCodedPhy = true,
            seq = 17,
            callsign = "Dhaka-01"
        )
        val hb = com.example.data.mesh.BleMeshPacketCodec.decodePacket(hbBytes)
            as? com.example.data.mesh.BleMeshPacketCodec.DecodedPresence
        assertNotNull(hb)
        assertEquals("EF56", hb!!.senderId)
        assertTrue(hb.isTabOpen)
        assertTrue(hb.isAccepterArmed)
        assertTrue(hb.supportsCodedPhy)
        assertEquals("Dhaka-01", hb.callsign)
    }

    @Test
    fun testFrontierScienceMetrologyParticlesAndSindy() {
        // 1. GNSS Allan Deviation sigma_y(tau) & L1-L5 Dispersive Ionospheric STEC
        val metrology = com.example.data.science.GnssFrontierMetrology()
        var lastState: com.example.data.science.GnssMetrologyState? = null
        for (i in 0 until 40) {
            val jitter = if (i % 2 == 0) 5.0 else -5.0
            val dual = listOf(
                com.example.data.science.DualBandCarrierSample("GPS:12", 1_575_420_000.0, 100.0 + i * 0.01, 100.0),
                com.example.data.science.DualBandCarrierSample("GPS:12", 1_176_450_000.0, 95.0 + i * 0.005, 95.0)
            )
            lastState = metrology.recordEpoch(
                clockDriftNsPerSec = 120.0 + jitter,
                dualSamples = dual,
                timestampMs = 1_750_000_000_000L + i * 1000L
            )
        }
        assertNotNull(lastState?.allanDev1s)
        assertNotNull(lastState?.allanDev4s)
        assertNotNull(lastState?.allanDev16s)
        assertEquals(1, lastState!!.dualFreqL1L5Pairs)
        assertTrue("STEC must be positive when L1 > L5 ADR", lastState.relativeStecTecu > 0.0)

        // 2. Topological Dark-Frame Particle Spectroscopy (Muon vs Radon Alpha)
        val muonTrackPixels = listOf(
            Triple(10, 10, 90),
            Triple(12, 12, 110),
            Triple(14, 14, 105),
            Triple(16, 16, 95),
            Triple(18, 18, 88)
        )
        val alphaBlobPixels = listOf(
            Triple(50, 50, 180),
            Triple(51, 50, 175),
            Triple(50, 51, 178),
            Triple(51, 51, 185)
        )
        val events = com.example.data.science.ParticleTrackClassifier.extractAndClassifyFrameHits(
            muonTrackPixels + alphaBlobPixels
        )
        assertEquals(2, events.size)
        val muonEv = events.first { it.particleClass == com.example.data.science.IonizingParticleClass.COSMIC_MUON }
        val alphaEv = events.first { it.particleClass == com.example.data.science.IonizingParticleClass.ALPHA_RADON }
        assertTrue("Linear muon track eccentricity must be > 0.85", muonEv.eccentricity > 0.85f)
        assertTrue("Symmetric alpha core eccentricity must be < 0.3", alphaEv.eccentricity < 0.3f)

        // 3. Offline SINDy STLSQ Differential Equation Discovery: y(t) = 10 * exp(-0.5 * t) -> dy/dt = -0.5 * y
        val observations = (0 until 40).map { k ->
            val t = k * 0.1
            val y = 45.0 + 10.0 * kotlin.math.exp(-0.5 * t)
            com.example.data.science.TelemetryObservation(
                tSec = t,
                pressureHpa = 1013.25,
                magUt = y,
                accMagMps2 = 9.81,
                batteryTempC = 32.0,
                soundDb = 40.0
            )
        }
        val sindy = com.example.data.science.OfflineDiscoveryEngine.discoverFromObservations(
            observations = observations,
            channel = com.example.data.science.DiscoveryTargetChannel.MAGNETIC
        )
        assertTrue("SINDy fit R^2 on clean exponential ODE should exceed 0.95 (was ${sindy.rSquared})", sindy.rSquared > 0.95)
        assertTrue("Discovered equation must contain linear relaxation term '- 0.5' or 'x': ${sindy.discoveredEquation}", sindy.discoveredEquation.contains("x"))
    }
}
