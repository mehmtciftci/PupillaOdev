package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.SubjectEye
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FittingHeightTest {
    private val image = ImageSpace(1000, 800)
    private val calibration = CardCalibration.calibrate(
        ImagePoint(100.0, 100.0, image),
        ImagePoint(528.0, 100.0, image), // 428 px -> 85.60 / 428 = 0.20 mm/px
    ) as CalibrationResult.Success

    @Test
    fun horizontalBottomLineComputesExactPerpendicularHeightInPxAndMm() {
        val iris = ImagePoint(300.0, 260.0, image)
        val a = ImagePoint(220.0, 350.0, image) // 90 px below iris -> 18.0 mm
        val b = ImagePoint(380.0, 350.0, image)

        val result = FittingHeight.measureLens(iris, a, b, calibration) as LensFittingHeightResult.Success
        assertEquals(90.0, result.heightPx, 1e-10)
        assertEquals(18.0, result.heightMm, 1e-10)
        assertEquals(160.0, result.frameLineLengthPx, 1e-10)

        // Endpoint order does not change perpendicular distance.
        assertEquals(result, FittingHeight.measureLens(iris, b, a, calibration))
    }

    @Test
    fun obliqueBottomLineAccountsForFrameTiltAnalytically() {
        // 3-4-5 tilted rim bottom line: A=(200, 400), B=(360, 520) -> dx=160, dy=120, length=200.
        // Unit normal toward upper-right: (dy/L, -dx/L) = (0.6, -0.8).
        // Base point at midpoint (280, 460) shifted by 100 px along (0.6, -0.8) -> (340, 380).
        val a = ImagePoint(200.0, 400.0, image)
        val b = ImagePoint(360.0, 520.0, image)
        val iris = ImagePoint(340.0, 380.0, image)

        val result = FittingHeight.measureLens(iris, a, b, calibration) as LensFittingHeightResult.Success
        assertEquals(200.0, result.frameLineLengthPx, 1e-9)
        assertEquals(100.0, result.heightPx, 1e-9)
        assertEquals(20.0, result.heightMm, 1e-9)
    }

    @Test
    fun rightAndLeftLensesAreMeasuredIndependentlyWithoutCrossContamination() {
        // Subject right = 468, subject left = 473 when unmirrored.
        val centers = IrisCenters(
            landmark468 = ImagePoint(300.0, 260.0, image),
            landmark473 = ImagePoint(700.0, 250.0, image),
        )
        // Right bottom line at y = 340 -> 80 px -> 16.0 mm.
        val rA = ImagePoint(220.0, 340.0, image)
        val rB = ImagePoint(380.0, 340.0, image)
        // Left bottom line at y = 365 -> 115 px -> 23.0 mm.
        val lA = ImagePoint(620.0, 365.0, image)
        val lB = ImagePoint(780.0, 365.0, image)

        val result = FittingHeight.measureBoth(
            centers = centers,
            rightFrameBottomPointA = rA,
            rightFrameBottomPointB = rB,
            leftFrameBottomPointA = lA,
            leftFrameBottomPointB = lB,
            calibration = calibration,
            imageIsMirrored = false,
            eyeOf468 = SubjectEye.RIGHT,
        ) as FittingHeightResult.Success

        assertEquals(80.0, result.right.heightPx, 1e-10)
        assertEquals(16.0, result.right.heightMm, 1e-10)
        assertEquals(115.0, result.left.heightPx, 1e-10)
        assertEquals(23.0, result.left.heightMm, 1e-10)
        assertNotEquals(result.right.heightMm, result.left.heightMm, 1e-6)
        assertEquals(0.20, result.mmPerPx, 1e-12)

        // When mirrored input is passed, IrisEyeAssignment swaps 468/473 as expected.
        val mirrored = FittingHeight.measureBoth(
            centers = centers,
            rightFrameBottomPointA = rA,
            rightFrameBottomPointB = rB,
            leftFrameBottomPointA = lA,
            leftFrameBottomPointB = lB,
            calibration = calibration,
            imageIsMirrored = true,
            eyeOf468 = SubjectEye.RIGHT,
        ) as FittingHeightResult.Success
        assertEquals(90.0, mirrored.right.heightPx, 1e-10) // |250 - 340|
        assertEquals(18.0, mirrored.right.heightMm, 1e-10)
        assertEquals(105.0, mirrored.left.heightPx, 1e-10) // |260 - 365|
        assertEquals(21.0, mirrored.left.heightMm, 1e-10)
    }

    @Test
    fun rejectsPointsFromAnotherImageSpaceEvenWithIdenticalDimensions() {
        val otherImage = ImageSpace(image.width, image.height)
        val iris = ImagePoint(300.0, 260.0, image)
        val a = ImagePoint(220.0, 350.0, image)
        val b = ImagePoint(380.0, 350.0, image)

        assertEquals(
            LensFittingHeightResult.Failure(FittingHeightError.DIFFERENT_IMAGES),
            FittingHeight.measureLens(iris.copy(imageSpace = otherImage), a, b, calibration),
        )
        assertEquals(
            LensFittingHeightResult.Failure(FittingHeightError.DIFFERENT_IMAGES),
            FittingHeight.measureLens(iris, a.copy(imageSpace = otherImage), b, calibration),
        )
        assertEquals(
            LensFittingHeightResult.Failure(FittingHeightError.DIFFERENT_IMAGES),
            FittingHeight.measureLens(iris, a, b.copy(imageSpace = otherImage), calibration),
        )

        val otherCal = CardCalibration.calibrate(
            ImagePoint(100.0, 100.0, otherImage),
            ImagePoint(528.0, 100.0, otherImage),
        ) as CalibrationResult.Success
        assertEquals(
            LensFittingHeightResult.Failure(FittingHeightError.DIFFERENT_IMAGES),
            FittingHeight.measureLens(iris, a, b, otherCal),
        )
    }

    @Test
    fun rejectsDegenerateFrameLineOutOfBoundsPointsAndInvalidScale() {
        val iris = ImagePoint(300.0, 260.0, image)
        val a = ImagePoint(220.0, 350.0, image)
        val b = ImagePoint(380.0, 350.0, image)

        assertEquals(
            LensFittingHeightResult.Failure(FittingHeightError.DEGENERATE_FRAME_LINE),
            FittingHeight.measureLens(iris, a, a, calibration),
        )
        assertEquals(
            LensFittingHeightResult.Failure(FittingHeightError.IRIS_OUTSIDE_IMAGE),
            FittingHeight.measureLens(iris.copy(xPx = -1.0), a, b, calibration),
        )
        assertEquals(
            LensFittingHeightResult.Failure(FittingHeightError.FRAME_POINT_OUTSIDE_IMAGE),
            FittingHeight.measureLens(iris, a, b.copy(yPx = 801.0), calibration),
        )
        assertEquals(
            LensFittingHeightResult.Failure(FittingHeightError.CALIBRATION_OUTSIDE_IMAGE),
            FittingHeight.measureLens(
                iris,
                a,
                b,
                calibration.copy(pointA = calibration.pointA.copy(xPx = -5.0)),
            ),
        )

        for (badScale in listOf(0.0, -0.2, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertEquals(
                LensFittingHeightResult.Failure(FittingHeightError.INVALID_SCALE),
                FittingHeight.measureLens(iris, a, b, calibration.copy(mmPerPx = badScale)),
            )
        }
        assertEquals(
            LensFittingHeightResult.Failure(FittingHeightError.INVALID_DISTANCE),
            FittingHeight.measureLens(iris, a, b, calibration.copy(mmPerPx = Double.MAX_VALUE)),
        )
    }

    @Test
    fun irisEstimateCanScaleProjectDefinedHeightWithoutPretendingItIsCardCalibration() {
        val estimate = IrisCalibrationResult.Success(
            mmPerPx = 0.5,
            meanDiameterPx = 23.4,
            referenceDiameterMm = 11.7,
            imageSpace = image,
        )
        val result = FittingHeight.measureLens(
            irisCenter = ImagePoint(300.0, 260.0, image),
            frameBottomPointA = ImagePoint(220.0, 350.0, image),
            frameBottomPointB = ImagePoint(380.0, 350.0, image),
            calibration = estimate,
        ) as LensFittingHeightResult.Success
        assertEquals(45.0, result.heightMm, 1e-10)
        assertEquals(MeasurementScaleSource.IRIS_ESTIMATE, estimate.source)
    }

    @Test
    fun measureBothRejectsMissingOrRejectedInputsWithoutInventingValues() {
        val centers = IrisCenters(
            ImagePoint(300.0, 260.0, image),
            ImagePoint(700.0, 260.0, image),
        )
        val a = ImagePoint(220.0, 340.0, image)
        val b = ImagePoint(380.0, 340.0, image)
        val c = ImagePoint(620.0, 340.0, image)
        val d = ImagePoint(780.0, 340.0, image)

        assertEquals(
            FittingHeightResult.Failure(FittingHeightError.QUALITY_REJECTED),
            FittingHeight.measureBoth(centers, a, b, c, d, calibration, false, qualityVerdict = QualityVerdict.REJECTED),
        )
        assertEquals(
            FittingHeightResult.Failure(FittingHeightError.IRIS_CENTERS_MISSING),
            FittingHeight.measureBoth(null, a, b, c, d, calibration, false),
        )
        assertEquals(
            FittingHeightResult.Failure(FittingHeightError.CARD_CALIBRATION_REQUIRED),
            FittingHeight.measureBoth(centers, a, b, c, d, null, false),
        )
        assertEquals(
            FittingHeightResult.Failure(FittingHeightError.FRAME_POINTS_MISSING),
            FittingHeight.measureBoth(centers, a, b, c, null, calibration, false),
        )
        assertEquals(
            FittingHeightResult.Failure(FittingHeightError.EYE_ASSIGNMENT_UNVERIFIED),
            FittingHeight.measureBoth(centers, a, b, c, d, calibration, false, eyeOf468 = null),
        )
    }
}
