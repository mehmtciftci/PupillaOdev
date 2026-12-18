package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.IrisEyeAssignment
import com.pupilla.pupillaodev.vision.IrisMappingResult
import com.pupilla.pupillaodev.vision.LandmarkMapper
import com.pupilla.pupillaodev.vision.NormalizedLandmark
import com.pupilla.pupillaodev.vision.SubjectEye
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class MonocularPdTest {
    private val image = ImageSpace(1000, 800)
    private val scale = 0.25 // 0.25 mm/px

    @Test
    fun verticalMidlineComputesExactRightLeftDistancesAndZeroDifference() {
        val midlineTop = ImagePoint(500.0, 150.0, image)
        val midlineBottom = ImagePoint(500.0, 650.0, image)
        val rightIris = ImagePoint(380.0, 320.0, image) // 120 px -> 30.0 mm
        val leftIris = ImagePoint(636.0, 320.0, image) // 136 px -> 34.0 mm

        val result = MonocularPd.measure(rightIris, leftIris, midlineTop, midlineBottom, scale)
            as MonocularPdResult.Success

        assertEquals(120.0, result.rightPdPx, 1e-10)
        assertEquals(136.0, result.leftPdPx, 1e-10)
        assertEquals(30.0, result.rightPdMm, 1e-10)
        assertEquals(34.0, result.leftPdMm, 1e-10)
        assertEquals(256.0, result.sumMonocularPdPx, 1e-10)
        assertEquals(64.0, result.sumMonocularPdMm, 1e-10)
        assertEquals(256.0, result.binocularPdPx, 1e-10)
        assertEquals(64.0, result.binocularPdMm, 1e-10)
        assertEquals(0.0, result.sumMinusBinocularPx, 1e-10)
        assertEquals(0.0, result.sumMinusBinocularMm, 1e-10)
        assertEquals(0.0, result.absDifferenceMm, 1e-10)
        assertEquals(500.0, result.midlineLengthPx, 1e-10)
        assertTrue(result.irisesOnOppositeSidesOfMidline)

        // Swapping midline endpoint order must not change magnitudes or differences.
        val reversedMidline = MonocularPd.measure(rightIris, leftIris, midlineBottom, midlineTop, scale)
        assertEquals(result, reversedMidline)
    }

    @Test
    fun obliqueMidlineComputesExactPerpendicularDistanceAndDifferenceVsBinocular() {
        // 3-4-5 midline: dx = 300, dy = 400, length = 500, unit tangent (0.6, 0.8), unit normal (-0.8, 0.6).
        val a = ImagePoint(200.0, 100.0, image)
        val b = ImagePoint(500.0, 500.0, image)
        // Base point on midline at t = 250 from A: (200 + 150, 100 + 200) = (350, 300).
        // Right iris offset +100 px along normal (-0.8, 0.6) -> (270, 360).
        val rightIris = ImagePoint(270.0, 360.0, image)
        // Left iris offset -150 px along normal -> (470, 210), plus +100 px along tangent (0.6, 0.8) -> (530, 290).
        val leftIris = ImagePoint(530.0, 290.0, image)

        val result = MonocularPd.measure(rightIris, leftIris, a, b, scale)
            as MonocularPdResult.Success

        assertEquals(100.0, result.rightPdPx, 1e-9)
        assertEquals(150.0, result.leftPdPx, 1e-9)
        assertEquals(25.0, result.rightPdMm, 1e-9)
        assertEquals(37.5, result.leftPdMm, 1e-9)
        assertEquals(250.0, result.sumMonocularPdPx, 1e-9)
        assertEquals(62.5, result.sumMonocularPdMm, 1e-9)

        val expectedBinocularPx = hypot(-260.0, 70.0) // sqrt(72500)
        assertEquals(expectedBinocularPx, result.binocularPdPx, 1e-9)
        assertEquals(expectedBinocularPx * scale, result.binocularPdMm, 1e-9)
        assertEquals(250.0 - expectedBinocularPx, result.sumMinusBinocularPx, 1e-9)
        assertEquals((250.0 - expectedBinocularPx) * scale, result.sumMinusBinocularMm, 1e-9)
        assertEquals(expectedBinocularPx - 250.0, result.absDifferencePx, 1e-9)
        assertTrue(result.irisesOnOppositeSidesOfMidline)
    }

    @Test
    fun rigidHeadRollPreservesMonocularPdAndDifferenceWithBinocularPd() {
        val pivot = ImagePoint(500.0, 400.0, image)
        val a0 = ImagePoint(500.0, 180.0, image)
        val b0 = ImagePoint(500.0, 620.0, image)
        // Deliberately asymmetric monocular PDs (124 px and 132 px) and slight vertical offset (6 px)
        // so sum != binocular is also verified to remain invariant under 2D roll.
        val r0 = ImagePoint(376.0, 360.0, image)
        val l0 = ImagePoint(632.0, 366.0, image)
        val baseline = MonocularPd.measure(r0, l0, a0, b0, scale) as MonocularPdResult.Success

        for (rollDeg in listOf(18.5, -31.0, 90.0)) {
            val aRot = rotateAround(a0, pivot, rollDeg)
            val bRot = rotateAround(b0, pivot, rollDeg)
            val rRot = rotateAround(r0, pivot, rollDeg)
            val lRot = rotateAround(l0, pivot, rollDeg)

            val rolled = MonocularPd.measure(rRot, lRot, aRot, bRot, scale) as MonocularPdResult.Success
            assertEquals(baseline.rightPdPx, rolled.rightPdPx, 1e-9)
            assertEquals(baseline.leftPdPx, rolled.leftPdPx, 1e-9)
            assertEquals(baseline.rightPdMm, rolled.rightPdMm, 1e-9)
            assertEquals(baseline.leftPdMm, rolled.leftPdMm, 1e-9)
            assertEquals(baseline.sumMonocularPdMm, rolled.sumMonocularPdMm, 1e-9)
            assertEquals(baseline.binocularPdMm, rolled.binocularPdMm, 1e-9)
            assertEquals(baseline.sumMinusBinocularMm, rolled.sumMinusBinocularMm, 1e-9)
            assertTrue(rolled.irisesOnOppositeSidesOfMidline)
        }
    }

    @Test
    fun rejectsZeroLengthMidlineAndCoincidentIrisCenters() {
        val a = ImagePoint(500.0, 200.0, image)
        val r = ImagePoint(380.0, 320.0, image)
        val l = ImagePoint(620.0, 320.0, image)

        assertEquals(
            MonocularPdResult.Failure(MonocularPdError.DEGENERATE_MIDLINE),
            MonocularPd.measure(r, l, a, a, scale),
        )
        assertEquals(
            MonocularPdResult.Failure(MonocularPdError.COINCIDENT_IRIS_CENTERS),
            MonocularPd.measure(r, r, a, ImagePoint(500.0, 600.0, image), scale),
        )
    }

    @Test
    fun rejectsPointsFromDifferentImageSpacesEvenWithIdenticalDimensions() {
        val otherImage = ImageSpace(image.width, image.height)
        val a = ImagePoint(500.0, 150.0, image)
        val b = ImagePoint(500.0, 650.0, image)
        val r = ImagePoint(380.0, 320.0, image)
        val l = ImagePoint(620.0, 320.0, image)

        assertEquals(
            MonocularPdResult.Failure(MonocularPdError.DIFFERENT_IMAGES),
            MonocularPd.measure(r, l.copy(imageSpace = otherImage), a, b, scale),
        )
        assertEquals(
            MonocularPdResult.Failure(MonocularPdError.DIFFERENT_IMAGES),
            MonocularPd.measure(r, l, a.copy(imageSpace = otherImage), b, scale),
        )
        assertEquals(
            MonocularPdResult.Failure(MonocularPdError.DIFFERENT_IMAGES),
            MonocularPd.measure(r, l, a, b.copy(imageSpace = otherImage), scale),
        )

        val otherCard = CardCalibration.calibrate(
            ImagePoint(100.0, 500.0, otherImage),
            ImagePoint(442.4, 500.0, otherImage),
        ) as CalibrationResult.Success
        assertEquals(
            MonocularPdResult.Failure(MonocularPdError.DIFFERENT_IMAGES),
            MonocularPd.measure(r, l, a, b, otherCard),
        )
    }

    @Test
    fun rejectsOutOfBoundsPointsAndInvalidScale() {
        val a = ImagePoint(500.0, 150.0, image)
        val b = ImagePoint(500.0, 650.0, image)
        val r = ImagePoint(380.0, 320.0, image)
        val l = ImagePoint(620.0, 320.0, image)

        assertEquals(
            MonocularPdResult.Failure(MonocularPdError.IRIS_OUTSIDE_IMAGE),
            MonocularPd.measure(r.copy(xPx = -0.1), l, a, b, scale),
        )
        assertEquals(
            MonocularPdResult.Failure(MonocularPdError.MIDLINE_OUTSIDE_IMAGE),
            MonocularPd.measure(r, l, a, b.copy(yPx = 800.1), scale),
        )

        for (badScale in listOf(0.0, -0.25, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertEquals(
                MonocularPdResult.Failure(MonocularPdError.INVALID_SCALE),
                MonocularPd.measure(r, l, a, b, badScale),
            )
        }

        assertEquals(
            MonocularPdResult.Failure(MonocularPdError.INVALID_DISTANCE),
            MonocularPd.measure(r, l, a, b, Double.MAX_VALUE),
        )
    }

    @Test
    fun usesVisuallyVerifiedDefaultAndStillHonorsMirrorMapping() {
        assertEquals(SubjectEye.RIGHT, IrisEyeAssignment.eyeOfIndex468)

        val centers = IrisCenters(
            landmark468 = ImagePoint(380.0, 320.0, image), // 120 px from x=500
            landmark473 = ImagePoint(636.0, 320.0, image), // 136 px from x=500
        )
        val a = ImagePoint(500.0, 150.0, image)
        val b = ImagePoint(500.0, 650.0, image)

        assertEquals(
            MonocularPdResult.Failure(MonocularPdError.EYE_ASSIGNMENT_UNVERIFIED),
            MonocularPd.measureFromCenters(
                centers, a, b, scale, imageIsMirrored = false, eyeOf468 = null,
            ),
        )

        // The verified default is used for an unmirrored photo; mirroring swaps the labels.
        val unmirrored = MonocularPd.measureFromCenters(
            centers, a, b, scale, imageIsMirrored = false,
        ) as MonocularPdResult.Success
        assertEquals(30.0, unmirrored.rightPdMm, 1e-10)
        assertEquals(34.0, unmirrored.leftPdMm, 1e-10)

        val mirrored = MonocularPd.measureFromCenters(
            centers, a, b, scale, imageIsMirrored = true,
        ) as MonocularPdResult.Success
        assertEquals(34.0, mirrored.rightPdMm, 1e-10)
        assertEquals(30.0, mirrored.leftPdMm, 1e-10)
    }

    @Test
    fun midlineLandmarkExtractionUsesConfirmed168And152InSharedImageSpace() {
        assertEquals(168, FacialMidlineLandmarks.verifiedUpperIndex)
        assertEquals(152, FacialMidlineLandmarks.verifiedLowerIndex)

        val landmarks = MutableList(478) { NormalizedLandmark(0.5f, 0.5f) }
        landmarks[168] = NormalizedLandmark(0.5f, 0.25f)
        landmarks[152] = NormalizedLandmark(0.5f, 0.75f)
        landmarks[10] = NormalizedLandmark(0.1f, 0.1f) // ignored by verified midline extraction

        val pair = FacialMidlineLandmarks.extractVerifiedMidline(landmarks, image)!!
        assertSame(image, pair.first.imageSpace)
        assertSame(image, pair.second.imageSpace)
        assertEquals(500.0, pair.first.xPx, 0.0)
        assertEquals(200.0, pair.first.yPx, 0.0)
        assertEquals(500.0, pair.second.xPx, 0.0)
        assertEquals(600.0, pair.second.yPx, 0.0)

        assertNull(
            FacialMidlineLandmarks.extractVerifiedMidline(landmarks, image, upperIndex = null),
        )
        assertNull(
            FacialMidlineLandmarks.extractVerifiedMidline(landmarks, image, lowerIndex = null),
        )
    }

    @Test
    fun verified168To152MidlineMeasuresRightLeftAndDifferenceInOriginalImageSpace() {
        val landmarks = MutableList(478) { NormalizedLandmark(0.5f, 0.5f) }
        // Vertical 168-152 midline at x = 500 px; unmirrored measurement coordinates for 468/473.
        landmarks[168] = NormalizedLandmark(0.5f, 0.25f)
        landmarks[152] = NormalizedLandmark(0.5f, 0.75f)
        landmarks[468] = NormalizedLandmark(0.375f, 0.375f) // 375 px -> 125 px from x=500 -> 31.25 mm
        landmarks[473] = NormalizedLandmark(0.625f, 0.375f) // 625 px -> 125 px from x=500 -> 31.25 mm

        val midline = FacialMidlineLandmarks.extractVerifiedMidline(landmarks, image)!!
        val centers = (LandmarkMapper.irisCenters(landmarks, image) as IrisMappingResult.Success).centers
        assertSame(image, centers.landmark468.imageSpace)
        assertSame(image, centers.landmark473.imageSpace)
        assertSame(image, midline.first.imageSpace)
        assertSame(image, midline.second.imageSpace)

        val result = MonocularPd.measureFromCenters(
            centers = centers,
            midlinePointA = midline.first,
            midlinePointB = midline.second,
            mmPerPx = scale,
            imageIsMirrored = false,
        ) as MonocularPdResult.Success

        assertEquals(125.0, result.rightPdPx, 0.0)
        assertEquals(125.0, result.leftPdPx, 0.0)
        assertEquals(31.25, result.rightPdMm, 0.0)
        assertEquals(31.25, result.leftPdMm, 0.0)
        assertEquals(62.5, result.sumMonocularPdMm, 0.0)
        assertEquals(62.5, result.binocularPdMm, 0.0)
        assertEquals(0.0, result.sumMinusBinocularMm, 0.0)
        assertEquals(0.0, result.absDifferenceMm, 0.0)
        assertTrue(result.irisesOnOppositeSidesOfMidline)
    }

    @Test
    fun oblique168To152MidlineMeasuresAnalyticalRightLeftAndSumMinusBinocularDifference() {
        val landmarks = MutableList(478) { NormalizedLandmark(0.5f, 0.5f) }
        // Oblique 3-4-5 line in 1000x800 image: (200, 100) -> (500, 500), length = 500 px.
        landmarks[168] = NormalizedLandmark(0.2f, 0.125f)
        landmarks[152] = NormalizedLandmark(0.5f, 0.625f)
        // Right iris (468): (270, 360) -> exact 100 px perpendicular to 168-152.
        landmarks[468] = NormalizedLandmark(0.27f, 0.45f)
        // Left iris (473): (530, 290) -> exact 150 px perpendicular to 168-152.
        landmarks[473] = NormalizedLandmark(0.53f, 0.3625f)

        val midline = FacialMidlineLandmarks.extractVerifiedMidline(landmarks, image)!!
        val centers = (LandmarkMapper.irisCenters(landmarks, image) as IrisMappingResult.Success).centers
        val result = MonocularPd.measureFromCenters(
            centers = centers,
            midlinePointA = midline.first,
            midlinePointB = midline.second,
            mmPerPx = scale,
            imageIsMirrored = false,
        ) as MonocularPdResult.Success

        assertEquals(100.0, result.rightPdPx, 1e-4)
        assertEquals(150.0, result.leftPdPx, 1e-4)
        assertEquals(25.0, result.rightPdMm, 1e-4)
        assertEquals(37.5, result.leftPdMm, 1e-4)
        assertEquals(62.5, result.sumMonocularPdMm, 1e-4)

        val expectedBinocularPx = hypot(-260.0, 70.0)
        assertEquals(expectedBinocularPx * scale, result.binocularPdMm, 1e-4)
        assertEquals((250.0 - expectedBinocularPx) * scale, result.sumMinusBinocularMm, 1e-4)
        assertEquals((expectedBinocularPx - 250.0) * scale, result.absDifferenceMm, 1e-4)
        assertTrue(result.irisesOnOppositeSidesOfMidline)
    }

    @Test
    fun detectsSameSideIrisesWithoutClampingOrCorrectingSum() {
        val a = ImagePoint(500.0, 150.0, image)
        val b = ImagePoint(500.0, 650.0, image)
        val r = ImagePoint(540.0, 320.0, image) // 40 px right of midline
        val l = ImagePoint(640.0, 320.0, image) // 140 px right of midline

        val result = MonocularPd.measure(r, l, a, b, scale) as MonocularPdResult.Success
        assertFalse(result.irisesOnOppositeSidesOfMidline)
        assertEquals(180.0, result.sumMonocularPdPx, 1e-10)
        assertEquals(100.0, result.binocularPdPx, 1e-10)
        assertEquals(80.0, result.sumMinusBinocularPx, 1e-10)
        assertEquals(20.0, result.sumMinusBinocularMm, 1e-10)
    }

    private fun rotateAround(point: ImagePoint, pivot: ImagePoint, angleDeg: Double): ImagePoint {
        val rad = Math.toRadians(angleDeg)
        val cosA = cos(rad)
        val sinA = sin(rad)
        val dx = point.xPx - pivot.xPx
        val dy = point.yPx - pivot.yPx
        return ImagePoint(
            xPx = pivot.xPx + dx * cosA - dy * sinA,
            yPx = pivot.yPx + dx * sinA + dy * cosA,
            imageSpace = point.imageSpace,
        )
    }
}
