package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.vision.ImageSpace
import com.pupilla.pupillaodev.vision.NormalizedLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class IrisCalibrationTest {
    private val space = ImageSpace(128, 64)

    @Test
    fun averagesOpposingHorizontalEdgeDistancesInImagePixels() {
        val result = IrisCalibration.calibrate(landmarks(), space) as IrisCalibrationResult.Success
        // First pair is a 6-8-10 triangle in pixels; the second pair is 14 px wide.
        assertEquals(12.0, result.meanDiameterPx, 1e-10)
        assertEquals(11.7, result.referenceDiameterMm, 1e-10)
        assertEquals(0.975, result.mmPerPx, 1e-10)
        assertSame(space, result.imageSpace)
    }

    @Test
    fun rejectsMissingContourPoints() {
        assertTrue(IrisCalibration.calibrate(landmarks().dropLast(1), space) is IrisCalibrationResult.Failure)
    }

    @Test
    fun rejectsNonFiniteAndOutOfBoundsCoordinatesEvenOnVerticalEdges() {
        val input = landmarks()
        input[470] = NormalizedLandmark(0.2f, Float.NaN)
        assertTrue(IrisCalibration.calibrate(input, space) is IrisCalibrationResult.Failure)
        input[470] = NormalizedLandmark(0.2f, 1.01f)
        assertTrue(IrisCalibration.calibrate(input, space) is IrisCalibrationResult.Failure)
    }

    @Test
    fun rejectsCoincidentDiameterEndpointsInEitherEye() {
        for ((a, b) in listOf(469 to 471, 474 to 476)) {
            val input = landmarks()
            input[a] = input[b]
            assertTrue(IrisCalibration.calibrate(input, space) is IrisCalibrationResult.Failure)
        }
    }

    private fun landmarks() = MutableList(478) { NormalizedLandmark(0f, 0f) }.apply {
        this[469] = point(36, 36)
        this[470] = point(34, 26)
        this[471] = point(30, 28)
        this[472] = point(32, 38)
        this[474] = point(94, 32)
        this[475] = point(87, 25)
        this[476] = point(80, 32)
        this[477] = point(87, 39)
    }

    private fun point(xPx: Int, yPx: Int) = NormalizedLandmark(xPx / 128f, yPx / 64f)
}
