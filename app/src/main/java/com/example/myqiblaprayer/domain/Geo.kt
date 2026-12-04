package com.example.myqiblaprayer.domain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.abs

object Geo {
    const val TRAVEL_DISTANCE_KM = 2.0

    private const val EARTH_RADIUS_KM = 6371.0

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun normalizeDegrees(angle: Double): Double {
        var value = angle % 360.0
        if (value < 0) value += 360.0
        return value
    }

    fun normalizeDegrees(angle: Float): Float = normalizeDegrees(angle.toDouble()).toFloat()

    /** Shortest signed turn from [current] to [target]. Positive means clockwise (right). */
    fun signedDelta(target: Double, current: Double): Double {
        var delta = (target - current) % 360.0
        if (delta > 180.0) delta -= 360.0
        if (delta <= -180.0) delta += 360.0
        return delta
    }

    fun smallestDifference(a: Double, b: Double): Double = abs(signedDelta(a, b))
}
