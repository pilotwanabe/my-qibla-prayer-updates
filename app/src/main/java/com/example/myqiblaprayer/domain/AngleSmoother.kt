package com.example.myqiblaprayer.domain

import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Exponential smoothing that takes the short way around 0°/360°.
 */
class AngleSmoother(private val alpha: Float = 0.12f) {
    private var hasValue = false
    private var value = 0f

    fun smooth(sample: Float): Float {
        val normalized = Geo.normalizeDegrees(sample)
        if (!hasValue) {
            value = normalized
            hasValue = true
            return value
        }
        value = Geo.normalizeDegrees(value + alpha * wrapDelta(normalized - value))
        return value
    }

    fun reset() {
        hasValue = false
    }

    private fun wrapDelta(delta: Float): Float {
        var wrapped = delta % 360f
        if (wrapped > 180f) wrapped -= 360f
        if (wrapped < -180f) wrapped += 360f
        return wrapped
    }
}

/**
 * Heading of the phone's forward axis. Flat phones use the top edge; upright phones use the
 * direction out of the back of the device. Hysteresis keeps the choice from flickering at 45°.
 * Returns heading degrees clockwise from magnetic north, and whether the back axis was used.
 */
fun headingFromRotationMatrix(
    rotationMatrix: FloatArray,
    previousUseBack: Boolean,
): Pair<Float, Boolean> {
    val topEast = rotationMatrix[1]
    val topNorth = rotationMatrix[4]
    val backEast = -rotationMatrix[2]
    val backNorth = -rotationMatrix[5]
    val topHorizontal = hypot(topEast, topNorth)
    val backHorizontal = hypot(backEast, backNorth)
    val useBack = if (previousUseBack) {
        backHorizontal > topHorizontal * 0.8f
    } else {
        backHorizontal > topHorizontal * 1.25f
    }
    val east = if (useBack) backEast else topEast
    val north = if (useBack) backNorth else topNorth
    val degrees = Math.toDegrees(atan2(east.toDouble(), north.toDouble())).toFloat()
    return Geo.normalizeDegrees(degrees) to useBack
}
