package com.example.myqiblaprayer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QiblaCalculatorTest {
    @Test
    fun bearingDueSouthWhenNorthOfTheKaaba() {
        val bearing = QiblaCalculator.bearingDegrees(
            latitude = QiblaCalculator.KAABA_LATITUDE + 10.0,
            longitude = QiblaCalculator.KAABA_LONGITUDE,
        )
        assertEquals(180.0, bearing, 0.05)
    }

    @Test
    fun bearingDueNorthWhenSouthOfTheKaaba() {
        val bearing = QiblaCalculator.bearingDegrees(
            latitude = QiblaCalculator.KAABA_LATITUDE - 10.0,
            longitude = QiblaCalculator.KAABA_LONGITUDE,
        )
        assertEquals(0.0, bearing, 0.05)
    }

    @Test
    fun singaporeBearingIsWestNorthWest() {
        val bearing = QiblaCalculator.bearingDegrees(1.3521, 103.8198)
        assertTrue("bearing was $bearing", bearing in 290.0..296.0)
    }

    @Test
    fun oneDegreeNorthIsAboutOneHundredElevenKilometres() {
        val distance = QiblaCalculator.distanceKm(
            QiblaCalculator.KAABA_LATITUDE + 1.0,
            QiblaCalculator.KAABA_LONGITUDE,
        )
        assertTrue("distance was $distance", distance in 110.0..112.5)
    }

    @Test
    fun distanceAtTheKaabaIsZero() {
        val distance = QiblaCalculator.distanceKm(
            QiblaCalculator.KAABA_LATITUDE,
            QiblaCalculator.KAABA_LONGITUDE,
        )
        assertEquals(0.0, distance, 0.001)
    }

    @Test
    fun declinationConvertsMagneticHeadingToTrueHeading() {
        assertEquals(5f, QiblaCalculator.trueHeading(350f, 15f), 0.01f)
        assertEquals(350f, QiblaCalculator.trueHeading(10f, -20f), 0.01f)
    }

    @Test
    fun alignmentUsesThreeDegreesAndWrapsAtNorth() {
        assertTrue(QiblaCalculator.isFacingQibla(wasAligned = false, trueHeading = 1.0, qiblaBearing = 359.0))
        assertTrue(!QiblaCalculator.isFacingQibla(wasAligned = false, trueHeading = 10.0, qiblaBearing = 359.0))
        assertTrue(QiblaCalculator.isFacingQibla(wasAligned = true, trueHeading = 4.5, qiblaBearing = 0.0))
        assertTrue(!QiblaCalculator.isFacingQibla(wasAligned = true, trueHeading = 6.0, qiblaBearing = 0.0))
    }

    @Test
    fun turnHintTakesTheShortWay() {
        assertEquals("Turn right 20°", QiblaCalculator.turnHint(350.0, 10.0, aligned = false))
        assertEquals("Turn left 15°", QiblaCalculator.turnHint(15.0, 0.0, aligned = false))
        assertEquals("Facing the Qibla", QiblaCalculator.turnHint(10.0, 12.0, aligned = true))
    }
}
