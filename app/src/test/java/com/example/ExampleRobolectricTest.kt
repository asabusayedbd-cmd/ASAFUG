package com.example

import android.content.Context
import android.location.Address
import androidx.test.core.app.ApplicationProvider
import com.example.data.calibration.CalibrationManager
import com.example.data.location.ReverseGeocodeFormatter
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
}
