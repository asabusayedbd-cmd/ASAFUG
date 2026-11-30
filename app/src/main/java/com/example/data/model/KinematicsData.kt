package com.example.data.model

data class KinematicsData(
    // Euler Angles (Degrees)
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val azimuthYawDeg: Float = 0f,

    // Quaternions
    val qW: Float = 1f,
    val qX: Float = 0f,
    val qY: Float = 0f,
    val qZ: Float = 0f,

    // Angular Velocity (Gyroscope rad/s)
    val gyroX: Float = 0f,
    val gyroY: Float = 0f,
    val gyroZ: Float = 0f,
    val angularVelocityMag: Float = 0f,

    // Linear Acceleration (m/s^2 without gravity)
    val linearAccX: Float = 0f,
    val linearAccY: Float = 0f,
    val linearAccZ: Float = 0f,
    val linearAccMag: Float = 0f,

    // Total Acceleration (m/s^2 including gravity)
    val rawAccX: Float = 0f,
    val rawAccY: Float = 0f,
    val rawAccZ: Float = 9.81f,
    val rawAccMag: Float = 9.81f,

    // Measured Gravity Magnitude
    val hasMeasuredGravity: Boolean = false,
    val measuredGravityMps2: Float = 0f,

    // G-Force
    val gForce: Float = 0f,
    val gForceStats: StatsSnapshot = StatsSnapshot(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0),

    // Jerk (da/dt in m/s^3)
    val jerkMag: Float = 0f,

    // Speed Check & Pedestrian Dead Reckoning (PDR)
    val fusedSpeedMps: Float = 0f,
    val gpsSpeedMps: Float = 0f,
    val pdrSpeedMps: Float = 0f,
    val verticalSpeedMps: Float = 0f,
    val maxSpeedMps: Float = 0f,
    val avgSpeedMps: Float = 0f,
    val totalDistanceMeters: Float = 0f,
    val localPosXMeters: Float = 0f,
    val localPosYMeters: Float = 0f,
    val hasDetectedStep: Boolean = false,
    val strideLengthMeters: Float = 0f,
    val kineticEnergyJoules: Float = 0f,
    val momentumKgMs: Float = 0f,
    val stoppingDistanceMeters: Float = 0f,
    val speedSourceLabel: String = "PDR", // GPS or PDR

    // Pedometer / Steps
    val sessionSteps: Int = 0,

    // Precision Spirit Level / Surface Grade
    val pitchTareDeg: Float = 0f,
    val rollTareDeg: Float = 0f,
    val surfaceSlopeDeg: Float = 0f,
    val surfaceGradePercent: Float = 0f,

    // Seismic, Micro-Vibrations & Mechanical RPM FFT (with 2x/3x Harmonics & STA/LTA)
    val peakGroundAccPgaG: Float = 0.0f,
    val modifiedMercalliIntensity: Float = 1.0f,
    val vibrationRmsMps2: Float = 0f,
    val vibrationPeakHz: Float = 0f,
    val vibSecondHarmonicHz: Float = 0f,
    val vibThirdHarmonicHz: Float = 0f,
    val vibrationRpm: Float = 0f,
    val staLtaRatio: Float = 1.0f,
    val seismicTriggerActive: Boolean = false,

    // Real Geolocation, GNSS Satellites, Raw L5/Multipath & Place
    val hasGpsFix: Boolean = false,
    val placeName: String = "",
    val placeFullAddress: String = "",
    val placeSource: String = "",
    val isOnlineGeocoded: Boolean = false,
    val locationProvider: String = "",
    val gpsAccuracyMeters: Float = 0f,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val altitudeGpsMeters: Double = 0.0,
    val speedMps: Float = 0f,
    val satellitesInView: Int = 0,
    val satellitesUsed: Int = 0,
    val avgCn0DbHz: Float = 0f,
    val gnssConstellations: String = "",
    val l5SatelliteCount: Int = 0,
    val multipathCount: Int = 0,
    val gnssClockBiasUncertaintyNs: Double = 0.0,

    // Geodetic Physics (WGS84 Somigliana)
    val theoreticalGravityMps2: Double = 9.80665,
    val gravityAnomalyMgals: Double = 0.0,
    val earthTangentialSpeedKmH: Double = 0.0,
    val coriolisParameterF: Double = 0.0
)
