package com.example.myqiblaprayer.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.myqiblaprayer.domain.AngleSmoother
import com.example.myqiblaprayer.domain.headingFromRotationMatrix
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

data class CompassReading(
    val magneticHeading: Float = 0f,
    val accuracy: Int = UNKNOWN_ACCURACY,
    val sensorAvailable: Boolean = true,
    val active: Boolean = false,
    val magneticMicrotesla: Float = 0f,
    val hasMagneticReading: Boolean = false,
) {
    companion object {
        const val UNKNOWN_ACCURACY = -1
    }
}

class CompassController(context: Context) {
    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetometer = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val smoother = AngleSmoother(alpha = 0.12f)
    private val readingsFlow = MutableStateFlow(CompassReading())

    val readings: StateFlow<CompassReading> = readingsFlow.asStateFlow()

    private var gravity: FloatArray? = null
    private var magnetic: FloatArray? = null
    private var useBack = false
    private var accuracy = CompassReading.UNKNOWN_ACCURACY
    private var magneticUt = 0f
    private var hasMagnetic = false
    private var hasHeading = false
    private var lastEmit = 0L
    private var started = false

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val values = event.values.copyOf()
            when (event.sensor.type) {
                Sensor.TYPE_ROTATION_VECTOR -> handleRotation(values)
                Sensor.TYPE_ACCELEROMETER -> gravity = lowPass(values, gravity)
                Sensor.TYPE_MAGNETIC_FIELD -> {
                    if (values.size >= 3) {
                        val x = values[0]
                        val y = values[1]
                        val z = values[2]
                        magneticUt = sqrt(x * x + y * y + z * z)
                        hasMagnetic = true
                    }
                    magnetic = lowPass(values, magnetic)
                    accuracy = event.accuracy
                    if (rotationSensor == null) {
                        updateFromAccelMag()
                    } else if (hasHeading) {
                        emit(readingsFlow.value.magneticHeading)
                    }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor, newAccuracy: Int) {
            if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD || sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                accuracy = newAccuracy
                if (hasHeading) emit(readingsFlow.value.magneticHeading, force = true)
            }
        }
    }

    fun start() {
        val manager = sensorManager ?: run {
            readingsFlow.value = CompassReading(sensorAvailable = false)
            return
        }
        if (started) return
        val available = rotationSensor != null || (accelerometer != null && magnetometer != null)
        if (!available) {
            readingsFlow.value = CompassReading(sensorAvailable = false)
            return
        }
        started = true
        hasHeading = false
        hasMagnetic = false
        magneticUt = 0f
        smoother.reset()
        rotationSensor?.let {
            manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
        }
        if (rotationSensor == null) {
            accelerometer?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        }
        magnetometer?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        if (!started) return
        sensorManager?.unregisterListener(listener)
        started = false
    }

    private fun handleRotation(values: FloatArray) {
        val matrix = FloatArray(9)
        try {
            SensorManager.getRotationMatrixFromVector(matrix, values)
        } catch (_: IllegalArgumentException) {
            return
        }
        val (heading, back) = headingFromRotationMatrix(matrix, useBack)
        useBack = back
        emit(smoother.smooth(heading))
    }

    private fun updateFromAccelMag() {
        val gravityValues = gravity ?: return
        val magneticValues = magnetic ?: return
        val matrix = FloatArray(9)
        val success = SensorManager.getRotationMatrix(matrix, null, gravityValues, magneticValues)
        if (!success) return
        val (heading, back) = headingFromRotationMatrix(matrix, useBack)
        useBack = back
        emit(smoother.smooth(heading))
    }

    private fun emit(heading: Float, force: Boolean = false) {
        hasHeading = true
        val now = android.os.SystemClock.elapsedRealtime()
        if (!force && now - lastEmit < 32L) return
        lastEmit = now
        readingsFlow.value = CompassReading(
            magneticHeading = heading,
            accuracy = accuracy,
            sensorAvailable = true,
            active = true,
            magneticMicrotesla = magneticUt,
            hasMagneticReading = hasMagnetic,
        )
    }

    private fun lowPass(input: FloatArray, previous: FloatArray?): FloatArray {
        if (previous == null || previous.size != input.size) return input.copyOf()
        for (index in input.indices) {
            previous[index] = previous[index] + 0.15f * (input[index] - previous[index])
        }
        return previous
    }
}
