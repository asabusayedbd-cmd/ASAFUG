package com.example.data.physics

/**
 * 1D Kalman Filter to filter out high-frequency RF multipath fading and sensor noise.
 *
 * @param q Process noise covariance (internal model uncertainty)
 * @param r Measurement noise covariance (sensor reading uncertainty)
 */
class KalmanFilter1D(
    private val q: Float = 0.08f,
    private val r: Float = 4.0f,
    initialState: Float = -65f
) {
    private var x: Float = initialState // Estimated state
    private var p: Float = 1.0f         // Estimation error covariance

    fun update(measurement: Float): Float {
        // Prediction step
        p += q

        // Measurement update step
        val k = p / (p + r) // Kalman gain
        x += k * (measurement - x)
        p *= (1f - k)

        return x
    }

    fun getState(): Float = x

    fun reset(initialState: Float) {
        x = initialState
        p = 1.0f
    }
}
