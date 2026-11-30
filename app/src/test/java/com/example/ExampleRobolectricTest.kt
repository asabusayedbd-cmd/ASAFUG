package com.example

import android.content.Context
import android.location.Address
import androidx.test.core.app.ApplicationProvider
import com.example.data.calibration.CalibrationManager
import com.example.data.location.ReverseGeocodeFormatter
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("OmniSense", appName)
  }

  @Test
  fun `parse nominatim reverse json produces detailed street and area name`() {
    val json = """
      {
        "name": "Science Lab Intersection",
        "display_name": "House 12, Mirpur Road, Dhanmondi, Dhaka, 1205, Bangladesh",
        "address": {
          "house_number": "12",
          "road": "Mirpur Road",
          "neighbourhood": "Dhanmondi",
          "city": "Dhaka",
          "state": "Dhaka Division",
          "postcode": "1205",
          "country": "Bangladesh"
        }
      }
    """.trimIndent()

    val resolved = ReverseGeocodeFormatter.parseNominatimJson(json)
    assertNotNull(resolved)
    assertEquals("Science Lab Intersection, 12 Mirpur Road, Dhanmondi", resolved!!.primaryTitle)
    assertTrue(resolved.fullAddress.contains("Dhaka"))
    assertTrue(resolved.fullAddress.contains("1205"))
    assertTrue(resolved.fullAddress.contains("Bangladesh"))
    assertEquals("OSM", resolved.source)
  }

  @Test
  fun `format android address includes street number and road`() {
    val addr = Address(Locale.ENGLISH).apply {
      subThoroughfare = "42"
      thoroughfare = "Satmasjid Road"
      subLocality = "Dhanmondi"
      locality = "Dhaka"
      postalCode = "1209"
      countryName = "Bangladesh"
    }

    val resolved = ReverseGeocodeFormatter.formatAndroidAddress(addr)
    assertNotNull(resolved)
    assertEquals("42 Satmasjid Road, Dhanmondi, Dhaka", resolved!!.primaryTitle)
    assertTrue(resolved.fullAddress.contains("1209"))
  }

  @Test
  fun `calibration manager persists mag ellipsoid offset and spl offset`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = CalibrationManager(context)
    manager.startMagCalibration()
    val signs = listOf(-1f, 1f)
    for (sx in signs) {
      for (sy in signs) {
        for (sz in signs) {
          repeat(20) {
            manager.recordMagSample(10f + sx * 40f, -5f + sy * 40f, 2f + sz * 40f)
          }
        }
      }
    }
    manager.setSplOffsetDb(3.5f)

    val reloaded = CalibrationManager(context)
    val st = reloaded.state.value
    assertTrue(st.isMagCalibrated)
    assertEquals(10f, st.magOffsetX, 0.5f)
    assertEquals(-5f, st.magOffsetY, 0.5f)
    assertEquals(2f, st.magOffsetZ, 0.5f)
    assertEquals(3.5f, st.splOffsetDb, 0.01f)

    val (cx, cy, cz) = reloaded.applyMagCalibration(50f, -5f, 2f)
    assertEquals(40f, cx, 0.5f)
    assertEquals(0f, cy, 0.5f)
    assertEquals(0f, cz, 0.5f)
  }

  @Test
  fun `tactical scanner produces zero fake devices when environment is empty`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val scanner = com.example.data.spectrum.TacticalSecurityScanner(context)
    val threats = scanner.scanTacticalThreats(emptyList(), emptyList(), emptyList())
    assertTrue("Tactical scanner must return empty list with zero simulated devices", threats.isEmpty())
  }

  @Test
  fun `target lock homing engine solves 2d position across three anchors`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val engine = com.example.data.security.TargetLockHomingEngine(context)
    fun devAt(dist: Float) = com.example.data.model.BleDevicePhysics(
      address = "B4:A3:82:00:00:01",
      name = "Hikvision Cam",
      rawRssi = -55,
      filteredRssi = -55f,
      estimatedDistanceMeters = dist,
      minDistanceMeters = dist - 0.5f,
      maxDistanceMeters = dist + 0.5f,
      sphericalWaveAreaM2 = 0f,
      circularFootprintAreaM2 = 0f,
      uncertaintyRingAreaM2 = 0f,
      spatialVolumeM3 = 0f,
      powerFluxDensityUwM2 = 0f,
      electricFieldMvM = 0f,
      fresnelZoneRadiusMeters = 0f,
      fsplDb = 0f
    )
    engine.lockTarget(devAt(5f))
    // Target is at (3, 4) -> distances: from (0,0)=5, from (6,0)=5, from (0,8)=5
    engine.update(listOf(devAt(5f)), phoneX = 0f, phoneY = 0f, phoneHeadingDeg = 0f)
    engine.update(listOf(devAt(5f)), phoneX = 6f, phoneY = 0f, phoneHeadingDeg = 0f)
    engine.update(listOf(devAt(5f)), phoneX = 0f, phoneY = 8f, phoneHeadingDeg = 0f)
    val state = engine.state.value
    assertEquals(3, state.anchorCount)
    assertNotNull(state.solvedTargetX)
    assertEquals(3.0f, state.solvedTargetX!!, 0.1f)
    assertEquals(4.0f, state.solvedTargetY!!, 0.1f)
  }

  @Test
  fun `parse jpl near earth asteroid close approach json`() {
    val sampleCad = """
      {
        "signature": {"version":"1.5"},
        "fields": ["des","orbit_id","jd","cd","dist","dist_min","dist_max","v_rel","v_inf","t_sigma_f","h"],
        "data": [["2025 AB1","12","2460848.5","2025-Jun-22 14:30","0.00514","0.0050","0.0052","14.2","14.1","00:05","23.4"]]
      }
    """.trimIndent()
    val neo = com.example.data.universe.SpaceWeatherHub.parseJplCadJson(sampleCad)
    assertNotNull(neo)
    assertEquals("2025 AB1", neo!!.designation)
    assertTrue("0.00514 AU should be ~2.0 Lunar Distances", neo.missDistanceLunarDistances in 1.8..2.2)
    assertEquals(14.2, neo.relativeVelocityKmS, 0.01)
  }

  @Test
  fun `ble mesh room database saves and deduplicates accepted offline messages`() = kotlinx.coroutines.test.runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(
      context,
      com.example.data.mesh.OmniSenseMeshDatabase::class.java
    ).allowMainThreadQueries().build()
    try {
      val repo = com.example.data.mesh.BleMeshRepository(db.meshMessageDao())
      val msg = com.example.data.mesh.SavedMeshMessageEntity(
        msgKey = "AB12:9001",
        senderId = "AB12",
        senderCallsign = "OM-AB12",
        body = "Test offline mesh message",
        isOutgoing = false,
        isSos = false,
        rssiDbm = -72,
        distanceMeters = 18.5f,
        ttlRemaining = 2,
        phyMode = "LE_CODED_LR",
        savedWhileBothTabOpen = true,
        timestampMs = 1_750_000_000_000L
      )
      repo.saveMessage(msg)
      // Duplicate msgKey should be ignored cleanly
      repo.saveMessage(msg.copy(body = "Duplicate overwrite attempt"))
      val list = repo.savedMessages.first()
      assertEquals(1, list.size)
      assertEquals("Test offline mesh message", list.first().body)
      assertTrue(list.first().savedWhileBothTabOpen)
    } finally {
      db.close()
    }
  }
}
