package com.example.myqiblaprayer.ui.qibla

import android.app.Application
import android.hardware.GeomagneticField
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.myqiblaprayer.domain.QiblaCalculator
import com.example.myqiblaprayer.sensor.CompassController
import com.example.myqiblaprayer.sensor.CompassReading
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class QiblaUiState(
    val hasLocation: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val hasSensor: Boolean = true,
    val trueHeading: Double = 0.0,
    val qiblaBearing: Double = 0.0,
    val distanceKm: Double = 0.0,
    val aligned: Boolean = false,
    val accuracy: Int = CompassReading.UNKNOWN_ACCURACY,
    val magneticMicrotesla: Float = 0f,
    val hasMagneticReading: Boolean = false,
    val turnHint: String = "",
)

class QiblaViewModel(app: Application) : AndroidViewModel(app) {
    private val compass = CompassController(app)
    private val ui = MutableStateFlow(QiblaUiState())
    val state: StateFlow<QiblaUiState> = ui.asStateFlow()

    private var latitude: Double? = null
    private var longitude: Double? = null
    private var declination = 0f
    private var qiblaBearing = 0.0
    private var distanceKm = 0.0
    private var wasAligned = false
    private var reading = CompassReading()

    init {
        viewModelScope.launch {
            compass.readings.collect { next ->
                reading = next
                publish()
            }
        }
    }

    fun updateFix(latitude: Double, longitude: Double, altitudeMeters: Double) {
        this.latitude = latitude
        this.longitude = longitude
        val field = GeomagneticField(
            latitude.toFloat(),
            longitude.toFloat(),
            altitudeMeters.toFloat().coerceAtLeast(0f),
            System.currentTimeMillis(),
        )
        declination = field.declination
        qiblaBearing = QiblaCalculator.bearingDegrees(latitude, longitude)
        distanceKm = QiblaCalculator.distanceKm(latitude, longitude)
        publish()
    }

    fun start() = compass.start()

    fun stop() = compass.stop()

    override fun onCleared() {
        compass.stop()
        super.onCleared()
    }

    private fun publish() {
        val hasFix = latitude != null && longitude != null
        val heading = if (hasFix) {
            QiblaCalculator.trueHeading(reading.magneticHeading, declination).toDouble()
        } else {
            0.0
        }
        val aligned = hasFix && reading.sensorAvailable && reading.active &&
            QiblaCalculator.isFacingQibla(wasAligned, heading, qiblaBearing)
        wasAligned = aligned
        ui.value = QiblaUiState(
            hasLocation = hasFix,
            latitude = latitude,
            longitude = longitude,
            hasSensor = reading.sensorAvailable,
            trueHeading = heading,
            qiblaBearing = qiblaBearing,
            distanceKm = distanceKm,
            aligned = aligned,
            accuracy = reading.accuracy,
            magneticMicrotesla = reading.magneticMicrotesla,
            hasMagneticReading = reading.hasMagneticReading,
            turnHint = if (hasFix && reading.sensorAvailable && reading.active) {
                QiblaCalculator.turnHint(heading, qiblaBearing, aligned)
            } else {
                ""
            },
        )
    }
}
