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
    val hasDetectedStep: Boolean = false,
    val strideLengthMeters: Float = 0f,
    val kineticEnergyJoules: Float = 0f,
    val momentumKgMs: Float = 0f,
    val stoppingDistanceMeters: Float = 0f,
    val speedSourceLabel: String = "PDR", // GPS or PDR

    // Pedometer / Steps
    val sessionSteps: Int = 0,

    // Seismic & Micro-Vibrations
    val peakGroundAccPgaG: Float = 0.0f,
    val modifiedMercalliIntensity: Float = 1.0f,

    // Real Geolocation & Place
    val hasGpsFix: Boolean = false,
    val placeName: String = "",
    val locationProvider: String = "",
    val gpsAccuracyMeters: Float = 0f,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val altitudeGpsMeters: Double = 0.0,
    val speedMps: Float = 0f,

    // Geodetic Physics (WGS84 Somigliana)
    val theoreticalGravityMps2: Double = 9.80665,
    val gravityAnomalyMgals: Double = 0.0,
    val earthTangentialSpeedKmH: Double = 0.0,
    val coriolisParameterF: Double = 0.0
)
