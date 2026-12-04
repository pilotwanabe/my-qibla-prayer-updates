package com.example.myqiblaprayer.domain

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

object QiblaCalculator {
    const val KAABA_LATITUDE = 21.422487
    const val KAABA_LONGITUDE = 39.826206
    const val ALIGN_ENTER_DEGREES = 3.0
    const val ALIGN_EXIT_DEGREES = 5.0

    /**
     * Initial great-circle bearing from [latitude]/[longitude] to the Kaaba, degrees clockwise from true north.
     */
    fun bearingDegrees(latitude: Double, longitude: Double): Double {
        val lat1 = Math.toRadians(latitude)
        val lat2 = Math.toRadians(KAABA_LATITUDE)
        val dLon = Math.toRadians(KAABA_LONGITUDE - longitude)
        val y = sin(dLon)
        val x = cos(lat1) * tan(lat2) - sin(lat1) * cos(dLon)
        return Geo.normalizeDegrees(Math.toDegrees(atan2(y, x)))
    }

    fun distanceKm(latitude: Double, longitude: Double): Double {
        return Geo.distanceKm(latitude, longitude, KAABA_LATITUDE, KAABA_LONGITUDE)
    }

    /** Magnetic heading plus geomagnetic declination (east positive) is true heading. */
    fun trueHeading(magneticDegrees: Float, declinationDegrees: Float): Float {
        return Geo.normalizeDegrees(magneticDegrees + declinationDegrees)
    }

    fun isFacingQibla(wasAligned: Boolean, trueHeading: Double, qiblaBearing: Double): Boolean {
        val difference = Geo.smallestDifference(trueHeading, qiblaBearing)
        val limit = if (wasAligned) ALIGN_EXIT_DEGREES else ALIGN_ENTER_DEGREES
        return difference <= limit
    }

    fun turnHint(trueHeading: Double, qiblaBearing: Double, aligned: Boolean): String {
        if (aligned) return "Facing the Qibla"
        val delta = Geo.signedDelta(qiblaBearing, trueHeading)
        val degrees = abs(delta).toInt().coerceAtLeast(1)
        return if (delta > 0) "Turn right $degrees°" else "Turn left $degrees°"
    }
}
