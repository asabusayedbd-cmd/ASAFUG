package com.example.data.security

enum class OuiCategory {
    CAMERA_CCTV,
    DRONE_UAV,
    IOT_MCU,
    UNKNOWN
}

data class OuiVendorMatch(
    val vendorName: String,
    val category: OuiCategory
)

/**
 * Offline IEEE OUI (24-bit MAC prefix) & BLE Advertising Fingerprint Lookup.
 * Used exclusively to identify real hardware manufacturers from captured BSSID/MAC bytes.
 */
object OuiVendorDatabase {

    private val ouiMap: Map<String, OuiVendorMatch> = mapOf(
        // Major CCTV / NVR / IP Camera Manufacturers
        "B4:A3:82" to OuiVendorMatch("Hikvision", OuiCategory.CAMERA_CCTV),
        "C0:56:E3" to OuiVendorMatch("Hikvision", OuiCategory.CAMERA_CCTV),
        "4C:BD:8F" to OuiVendorMatch("Hikvision", OuiCategory.CAMERA_CCTV),
        "28:57:BE" to OuiVendorMatch("Hikvision", OuiCategory.CAMERA_CCTV),
        "54:C4:15" to OuiVendorMatch("Hikvision", OuiCategory.CAMERA_CCTV),
        "BC:AD:28" to OuiVendorMatch("Hikvision", OuiCategory.CAMERA_CCTV),
        "44:19:B6" to OuiVendorMatch("Hikvision", OuiCategory.CAMERA_CCTV),
        "A4:14:37" to OuiVendorMatch("Hikvision", OuiCategory.CAMERA_CCTV),
        "3C:EF:8C" to OuiVendorMatch("Dahua Technology", OuiCategory.CAMERA_CCTV),
        "E0:50:8B" to OuiVendorMatch("Dahua Technology", OuiCategory.CAMERA_CCTV),
        "A0:BD:1D" to OuiVendorMatch("Dahua Technology", OuiCategory.CAMERA_CCTV),
        "90:02:A9" to OuiVendorMatch("Dahua Technology", OuiCategory.CAMERA_CCTV),
        "4C:11:BF" to OuiVendorMatch("Dahua Technology", OuiCategory.CAMERA_CCTV),
        "14:A7:8B" to OuiVendorMatch("Dahua Technology", OuiCategory.CAMERA_CCTV),
        "00:40:8C" to OuiVendorMatch("Axis Communications", OuiCategory.CAMERA_CCTV),
        "AC:CC:8E" to OuiVendorMatch("Axis Communications", OuiCategory.CAMERA_CCTV),
        "B8:A4:4F" to OuiVendorMatch("Axis Communications", OuiCategory.CAMERA_CCTV),
        "48:EA:63" to OuiVendorMatch("Uniview CCTV", OuiCategory.CAMERA_CCTV),
        "6C:F1:7E" to OuiVendorMatch("Uniview CCTV", OuiCategory.CAMERA_CCTV),
        "EC:71:DB" to OuiVendorMatch("Reolink Camera", OuiCategory.CAMERA_CCTV),
        "2C:AA:8E" to OuiVendorMatch("Wyze Cam", OuiCategory.CAMERA_CCTV),
        "7C:78:B2" to OuiVendorMatch("Wyze Cam", OuiCategory.CAMERA_CCTV),
        "34:3E:A4" to OuiVendorMatch("Ring Camera", OuiCategory.CAMERA_CCTV),
        "54:E0:19" to OuiVendorMatch("Ring Camera", OuiCategory.CAMERA_CCTV),
        "9C:D3:6D" to OuiVendorMatch("Arlo Camera", OuiCategory.CAMERA_CCTV),
        "E8:AB:FA" to OuiVendorMatch("Ezviz / ShenZhen Reecam", OuiCategory.CAMERA_CCTV),
        "9C:8E:CD" to OuiVendorMatch("Amcrest Camera", OuiCategory.CAMERA_CCTV),
        "00:62:6E" to OuiVendorMatch("Foscam IP Cam", OuiCategory.CAMERA_CCTV),
        "00:12:12" to OuiVendorMatch("Xiongmai / HiSilicon Cam", OuiCategory.CAMERA_CCTV),
        "00:0E:53" to OuiVendorMatch("AVTech DVR/CCTV", OuiCategory.CAMERA_CCTV),
        "00:1B:FE" to OuiVendorMatch("Vivotek IP Cam", OuiCategory.CAMERA_CCTV),
        "00:0F:7C" to OuiVendorMatch("ACTi IP Camera", OuiCategory.CAMERA_CCTV),

        // Drone / UAV Manufacturers
        "60:60:1F" to OuiVendorMatch("DJI Innovations", OuiCategory.DRONE_UAV),
        "34:D2:62" to OuiVendorMatch("DJI Innovations", OuiCategory.DRONE_UAV),
        "48:1C:B9" to OuiVendorMatch("DJI Innovations", OuiCategory.DRONE_UAV),
        "04:A8:5A" to OuiVendorMatch("DJI Innovations", OuiCategory.DRONE_UAV),
        "E4:7A:2C" to OuiVendorMatch("DJI Innovations", OuiCategory.DRONE_UAV),
        "EC:5B:73" to OuiVendorMatch("Autel Robotics", OuiCategory.DRONE_UAV),
        "90:03:B7" to OuiVendorMatch("Parrot Drone", OuiCategory.DRONE_UAV),
        "A0:14:3D" to OuiVendorMatch("Parrot Drone", OuiCategory.DRONE_UAV),
        "00:12:1C" to OuiVendorMatch("Parrot Drone", OuiCategory.DRONE_UAV),
        "00:26:7E" to OuiVendorMatch("Parrot Drone", OuiCategory.DRONE_UAV),
        "38:1D:14" to OuiVendorMatch("Skydio UAV", OuiCategory.DRONE_UAV),
        "E0:B6:F5" to OuiVendorMatch("Yuneec UAV", OuiCategory.DRONE_UAV),

        // Embedded IoT / DIY Pinhole Cam / Micro-Controller SoCs (ESP32-CAM, Raspberry Pi)
        "24:0A:C4" to OuiVendorMatch("Espressif ESP32", OuiCategory.IOT_MCU),
        "30:AE:A4" to OuiVendorMatch("Espressif ESP32", OuiCategory.IOT_MCU),
        "7C:9E:BD" to OuiVendorMatch("Espressif ESP32", OuiCategory.IOT_MCU),
        "A4:CF:12" to OuiVendorMatch("Espressif ESP8266/32", OuiCategory.IOT_MCU),
        "DC:4F:22" to OuiVendorMatch("Espressif ESP8266/32", OuiCategory.IOT_MCU),
        "EC:FA:BC" to OuiVendorMatch("Espressif ESP32", OuiCategory.IOT_MCU),
        "B8:27:EB" to OuiVendorMatch("Raspberry Pi", OuiCategory.IOT_MCU),
        "DC:A6:32" to OuiVendorMatch("Raspberry Pi", OuiCategory.IOT_MCU),
        "E4:5F:01" to OuiVendorMatch("Raspberry Pi", OuiCategory.IOT_MCU),
        "D8:3A:DD" to OuiVendorMatch("Raspberry Pi", OuiCategory.IOT_MCU)
    )

    fun lookupMac(macAddress: String): OuiVendorMatch? {
        val normalized = macAddress.trim().uppercase()
        if (normalized.length < 8) return null
        val prefix = normalized.substring(0, 8)
        return ouiMap[prefix]
    }

    /**
     * Checks if the 2nd hex nibble indicates a Locally Administered (Randomized) MAC address.
     */
    fun isRandomizedMac(macAddress: String): Boolean {
        val clean = macAddress.trim().uppercase()
        if (clean.length < 2) return false
        val secondChar = clean[1]
        val digit = secondChar.digitToIntOrNull(16) ?: return false
        return (digit and 0x2) != 0
    }

    /**
     * Classifies real BLE tracker beacons from Service UUIDs and Manufacturer Specific Data.
     */
    fun classifyBleTrackerType(
        companyId: Int?,
        mfgDataFirstByte: Int?,
        serviceUuidsHex: List<String>
    ): String? {
        val upperUuids = serviceUuidsHex.map { it.uppercase() }
        if (upperUuids.any { it.contains("FFFA") }) return "OpenDroneID Broadcast"
        if (upperUuids.any { it.contains("FD5A") }) return "Samsung SmartTag"
        if (upperUuids.any { it.contains("FEED") }) return "Tile Tracker"
        if (upperUuids.any { it.contains("FE2C") || it.contains("FEAA") }) return "Google FMD / Eddystone Tag"
        if (upperUuids.any { it.contains("FD6F") }) return "BLE Exposure / Tracking Beacon"
        if (companyId == 0x004C && mfgDataFirstByte == 0x12) return "Apple Find My / AirTag"
        if (companyId == 0x004C && mfgDataFirstByte == 0x07) return "Apple Proximity Accessory"
        if (companyId == 0x02E5) return "Espressif ESP32 BLE Node"
        return null
    }
}
