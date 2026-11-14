package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CardCalibrationTest {
    private val space = ImageSpace(4000, 3000)

    private fun success(r: CalibrationResult): CalibrationResult.Success {
        assertTrue("Expected Success but was $r", r is CalibrationResult.Success)
        return r as CalibrationResult.Success
    }

    private fun failure(r: CalibrationResult): CalibrationError {
        assertTrue("Expected Failure but was $r", r is CalibrationResult.Failure)
        return (r as CalibrationResult.Failure).error
    }

    @Test fun horizontalHundredPixelsGivesCardWidthOver100() {
        val r = success(CardCalibration.calibrate(ImagePoint(0.0, 0.0, space), ImagePoint(100.0, 0.0, space)))
        assertEquals(100.0, r.distancePx, 1e-12)
        assertEquals(0.856, r.mmPerPx, 1e-12) // 85.60 mm / 100 px
        assertEquals(85.60, r.cardWidthMm, 0.0)
    }

    @Test fun rotatedCardUsesEuclideanDistance() {
        // 3-4-5 triangle scaled by 20: dx = 60, dy = 80 -> 100 px.
        val r = success(CardCalibration.calibrate(ImagePoint(10.0, 20.0, space), ImagePoint(70.0, 100.0, space)))
        assertEquals(100.0, r.distancePx, 1e-12)
        assertEquals(0.856, r.mmPerPx, 1e-12)
    }

    @Test fun scaleTimesDistanceReturnsCardWidth() {
        val r = success(CardCalibration.calibrate(ImagePoint(1000.5, 700.25, space), ImagePoint(1600.5, 700.25, space)))
        assertEquals(600.0, r.distancePx, 1e-12)
        assertEquals(85.60, r.distancePx * r.mmPerPx, 1e-9)
    }

    @Test fun customWidthAndArgumentOrderDoNotMatter() {
        val a = ImagePoint(0.0, 0.0, space)
        val b = ImagePoint(200.0, 0.0, space)
        val ab = success(CardCalibration.calibrate(a, b, cardWidthMm = 100.0))
        val ba = success(CardCalibration.calibrate(b, a, cardWidthMm = 100.0))
        assertEquals(0.5, ab.mmPerPx, 1e-12) // 100 mm / 200 px
        assertEquals(ab.mmPerPx, ba.mmPerPx, 0.0)
    }

    @Test fun successKeepsTheImagePoints() {
        val a = ImagePoint(0.0, 0.0, space)
        val b = ImagePoint(10.0, 0.0, space)
        val r = success(CardCalibration.calibrate(a, b))
        assertSame(a, r.pointA)
        assertSame(b, r.pointB)
        assertSame(space, r.imageSpace)
    }

    @Test fun pointsFromDifferentImagesAreRejectedEvenWithSameSize() {
        val other = ImageSpace(4000, 3000)
        val e = failure(CardCalibration.calibrate(ImagePoint(0.0, 0.0, space), ImagePoint(100.0, 0.0, other)))
        assertEquals(CalibrationError.DIFFERENT_IMAGES, e)
    }

    @Test fun identicalPointsAreRejected() {
        val e = failure(CardCalibration.calibrate(ImagePoint(5.0, 6.0, space), ImagePoint(5.0, 6.0, space)))
        assertEquals(CalibrationError.COINCIDENT_POINTS, e)
    }

    @Test fun scaleThatOverflowsIsRejected() {
        // 85.60 / 1e-320 is +Infinity.
        val e = failure(CardCalibration.calibrate(ImagePoint(0.0, 0.0, space), ImagePoint(1e-320, 0.0, space)))
        assertEquals(CalibrationError.INVALID_DISTANCE, e)
    }

    @Test fun distanceThatOverflowsIsRejected() {
        val e = failure(CardCalibration.calibrate(ImagePoint(-1e308, 0.0, space), ImagePoint(1e308, 0.0, space)))
        assertEquals(CalibrationError.INVALID_DISTANCE, e)
    }

    @Test fun invalidCardWidthIsAProgrammingError() {
        val a = ImagePoint(0.0, 0.0, space)
        val b = ImagePoint(100.0, 0.0, space)
        assertThrows(IllegalArgumentException::class.java) { CardCalibration.calibrate(a, b, 0.0) }
        assertThrows(IllegalArgumentException::class.java) { CardCalibration.calibrate(a, b, -85.6) }
        assertThrows(IllegalArgumentException::class.java) { CardCalibration.calibrate(a, b, Double.NaN) }
    }
}
