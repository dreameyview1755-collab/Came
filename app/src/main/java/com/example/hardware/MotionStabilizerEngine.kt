package com.example.hardware

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.core.StabilizationMode
import com.example.core.StabilizationOffset
import com.example.core.StabilizationStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Honest lightweight software video stabilization using timestamped gyroscope & accelerometer
 * sensor fusion with high-pass jitter compensation and safe crop margins.
 * Explicitly NOT hardware OIS, EIS, or gimbal stabilization.
 */
class MotionStabilizerEngine(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyroSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var mode: StabilizationMode = StabilizationMode.LIGHT
    private var active = false

    private var lastGyroTsNs = 0L
    private var filteredX = 0f
    private var filteredY = 0f
    private var filteredRot = 0f

    private var driftX = 0f
    private var driftY = 0f
    private var driftRot = 0f

    private val _offset = MutableStateFlow(StabilizationOffset(status = computeStatus()))
    val offset: StateFlow<StabilizationOffset> = _offset.asStateFlow()

    private val _levelRollDeg = MutableStateFlow(0f)
    val levelRollDeg: StateFlow<Float> = _levelRollDeg.asStateFlow()

    private fun computeStatus(): StabilizationStatus = when {
        gyroSensor != null && accelSensor != null -> StabilizationStatus.ACTIVE
        accelSensor != null -> StabilizationStatus.PARTIALLY_ACTIVE
        else -> StabilizationStatus.UNAVAILABLE
    }

    fun setMode(newMode: StabilizationMode) {
        mode = newMode
        if (newMode == StabilizationMode.OFF) {
            filteredX = 0f
            filteredY = 0f
            filteredRot = 0f
            driftX = 0f
            driftY = 0f
            driftRot = 0f
            _offset.value = StabilizationOffset(status = computeStatus())
        }
    }

    fun start() {
        if (active) return
        active = true
        lastGyroTsNs = 0L
        gyroSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        _offset.value = StabilizationOffset(status = computeStatus())
    }

    fun stop() {
        if (!active) return
        active = false
        sensorManager.unregisterListener(this)
        _offset.value = StabilizationOffset(status = computeStatus())
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> {
                if (lastGyroTsNs == 0L) {
                    lastGyroTsNs = event.timestamp
                    return
                }
                val dt = ((event.timestamp - lastGyroTsNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastGyroTsNs = event.timestamp
                if (mode == StabilizationMode.OFF) return

                val maxShift = mode.cropMargin * 0.85f
                val alpha = mode.smoothingAlpha

                // Integrate angular velocity (rad/s) into short-term offset, then leak back to center
                driftX = (driftX + event.values[1] * dt * 0.35f) * 0.88f
                driftY = (driftY - event.values[0] * dt * 0.35f) * 0.88f
                driftRot = (driftRot + Math.toDegrees((event.values[2] * dt).toDouble()).toFloat() * 0.45f) * 0.86f

                filteredX += alpha * (driftX - filteredX)
                filteredY += alpha * (driftY - filteredY)
                filteredRot += alpha * (driftRot - filteredRot)

                _offset.value = StabilizationOffset(
                    shiftXRatio = (-filteredX).coerceIn(-maxShift, maxShift),
                    shiftYRatio = (-filteredY).coerceIn(-maxShift, maxShift),
                    rotationDeg = (-filteredRot).coerceIn(-2.2f, 2.2f),
                    status = computeStatus()
                )
            }

            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val gMag = sqrt(ax * ax + ay * ay + az * az)
                if (gMag > 3f) {
                    val rawRoll = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                    _levelRollDeg.value = _levelRollDeg.value * 0.82f + rawRoll * 0.18f
                }

                // Fallback partial stabilization if device has no gyroscope
                if (gyroSensor == null && mode != StabilizationMode.OFF) {
                    val maxShift = mode.cropMargin * 0.55f
                    val jitterX = (ax / 9.81f) * 0.03f
                    val jitterY = ((ay - 9.81f) / 9.81f) * 0.03f
                    filteredX = filteredX * 0.78f + jitterX * 0.22f
                    filteredY = filteredY * 0.78f + jitterY * 0.22f
                    _offset.value = StabilizationOffset(
                        shiftXRatio = (-filteredX).coerceIn(-maxShift, maxShift),
                        shiftYRatio = (-filteredY).coerceIn(-maxShift, maxShift),
                        rotationDeg = 0f,
                        status = StabilizationStatus.PARTIALLY_ACTIVE
                    )
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
