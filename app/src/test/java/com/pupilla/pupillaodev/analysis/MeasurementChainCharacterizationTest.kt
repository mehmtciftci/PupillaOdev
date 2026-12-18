package com.pupilla.pupillaodev.analysis

import com.pupilla.pupillaodev.measure.BinocularPd
import com.pupilla.pupillaodev.measure.BinocularPdError
import com.pupilla.pupillaodev.measure.BinocularPdResult
import com.pupilla.pupillaodev.measure.CalibrationResult
import com.pupilla.pupillaodev.measure.CardCalibration
import com.pupilla.pupillaodev.measure.FittingHeight
import com.pupilla.pupillaodev.measure.FittingHeightError
import com.pupilla.pupillaodev.measure.FittingHeightResult
import com.pupilla.pupillaodev.measure.MonocularPd
import com.pupilla.pupillaodev.measure.MonocularPdError
import com.pupilla.pupillaodev.measure.MonocularPdResult
import com.pupilla.pupillaodev.measure.QualityVerdict
import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.IrisEyeAssignment
import com.pupilla.pupillaodev.vision.NormalizedLandmark
import com.pupilla.pupillaodev.vision.SubjectEye
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CHARACTERIZATION TEST. Inputs are ANALYTIC (hand-chosen so every expected value can be computed by
 * hand). They are NOT real K01/K02 data and no value here comes from a real participant or a real photo.
 *
 * Purpose: pin the current behaviour of the measurement chain (card scale -> binocular PD -> monocular PD
 * -> fitting height) so UI refactoring cannot silently change a formula. If this test turns red after a
 * change that was meant to touch only UI, the change touched the measurement core.
 *
 * Image is 1024x1024 so that every pixel coordinate / 1024 is exactly representable as a Float; the
 * landmark-based path therefore round-trips without float error.
 *
 * Hand calculation (mm/px s = 85.60 / 856 = 0.1):
 *  - Binocular PD: iris (300,400) and (902,400) -> 602 px -> 60.2 mm
 *  - Midline x = 590: right 290 px -> 29.0 mm, left 312 px -> 31.2 mm, sum 60.2 mm
 *  - Right lens bottom y = 640, iris y = 400 -> 240 px -> 24.0 mm
 *  - Left lens bottom (800,630)-(1000,650): dx=200, dy=20, cross = 200*(400-630) - 20*(902-800) = -48040,
 *    length = sqrt(40400) -> 48040 / sqrt(40400) = 239.0079330884394 px -> 23.90079330884394 mm
 */
class MeasurementChainCharacterizationTest {
    private val image = ImageSpace(1024, 1024)
    private fun p(x: Double, y: Double, space: ImageSpace = image) = ImagePoint(x, y, space)

    private val cardA = p(100.0, 900.0)
    private val cardB = p(956.0, 900.0)
    private val centers = IrisCenters(landmark468 = p(300.0, 400.0), landmark473 = p(902.0, 400.0))
    private val midlineA = p(590.0, 200.0)
    private val midlineB = p(590.0, 1000.0)
    private val rightBottomA = p(200.0, 640.0)
    private val rightBottomB = p(400.0, 640.0)
    private val leftBottomA = p(800.0, 630.0)
    private val leftBottomB = p(1000.0, 650.0)

    private val scale = CardCalibration.calibrate(cardA, cardB) as CalibrationResult.Success

    /** 478 landmarks; only 168 (nasion) and 152 (chin) matter for the midline. Others are inert. */
    private fun landmarksWithMidline(upper: ImagePoint, lower: ImagePoint): List<NormalizedLandmark> {
        val list = MutableList(478) { NormalizedLandmark(0.5f, 0.5f) }
        list[168] = NormalizedLandmark((upper.xPx / 1024.0).toFloat(), (upper.yPx / 1024.0).toFloat())
        list[152] = NormalizedLandmark((lower.xPx / 1024.0).toFloat(), (lower.yPx / 1024.0).toFloat())
        return list
    }

    @Test
    fun eyeAssignmentPrecondition_468IsSubjectRight() {
        // The expected right/left values below assume this verified assignment and an unmirrored image.
        assertEquals(SubjectEye.RIGHT, IrisEyeAssignment.eyeOfIndex468)
    }

    @Test
    fun cardScaleIsExactlyZeroPointOneMmPerPx() {
        assertEquals(856.0, scale.distancePx, 1e-12)
        assertEquals(0.1, scale.mmPerPx, 1e-12)
    }

    @Test
    fun binocularPdIs60Point2Mm() {
        val result = BinocularPd.calculateForValidation(centers, scale) as BinocularPdResult.Success
        assertEquals(602.0, result.pdPx, 1e-9)
        assertEquals(60.2, result.pdMm, 1e-9)
    }

    @Test
    fun binocularPdQualityGateBehaviourIsPinned() {
        val rejected = BinocularPd.measure(centers, scale, QualityVerdict.REJECTED) as BinocularPdResult.Failure
        val undetermined = BinocularPd.measure(centers, scale, QualityVerdict.UNDETERMINED) as BinocularPdResult.Failure
        val missing = BinocularPd.measure(centers, scale, null) as BinocularPdResult.Failure
        assertEquals(BinocularPdError.QUALITY_REJECTED, rejected.error)
        assertEquals(BinocularPdError.QUALITY_UNDETERMINED, undetermined.error)
        assertEquals(BinocularPdError.QUALITY_UNDETERMINED, missing.error)
        val accepted = BinocularPd.measure(centers, scale, QualityVerdict.ACCEPTED) as BinocularPdResult.Success
        assertEquals(60.2, accepted.pdMm, 1e-9)
    }

    @Test
    fun monocularPdIs29And31Point2MmAndSumsToBinocular() {
        val result = MonocularPd.measureFromCenters(
            centers = centers,
            midlinePointA = midlineA,
            midlinePointB = midlineB,
            mmPerPx = scale.mmPerPx,
            imageIsMirrored = false,
        ) as MonocularPdResult.Success
        assertEquals(290.0, result.rightPdPx, 1e-9)
        assertEquals(312.0, result.leftPdPx, 1e-9)
        assertEquals(29.0, result.rightPdMm, 1e-9)
        assertEquals(31.2, result.leftPdMm, 1e-9)
        assertEquals(60.2, result.sumMonocularPdMm, 1e-9)
        assertEquals(0.0, result.absDifferenceMm, 1e-9)
        assertTrue(result.irisesOnOppositeSidesOfMidline)
    }

    @Test
    fun fittingHeightRightFlatLeftTilted() {
        val result = FittingHeight.measureBoth(
            centers = centers,
            rightFrameBottomPointA = rightBottomA,
            rightFrameBottomPointB = rightBottomB,
            leftFrameBottomPointA = leftBottomA,
            leftFrameBottomPointB = leftBottomB,
            calibration = scale,
            imageIsMirrored = false,
            qualityVerdict = QualityVerdict.ACCEPTED,
        ) as FittingHeightResult.Success
        assertEquals(240.0, result.right.heightPx, 1e-9)
        assertEquals(24.0, result.right.heightMm, 1e-9)
        // 48040 / sqrt(40400)
        assertEquals(239.0079330884394, result.left.heightPx, 1e-9)
        assertEquals(23.90079330884394, result.left.heightMm, 1e-9)
        assertEquals(0.1, result.mmPerPx, 1e-12)
    }

    // ---- Facade equivalence: same inputs must give exactly the same results as the direct calls. ----

    @Test
    fun facadeMatchesDirectCallsOnTheChain() {
        assertEquals(CardCalibration.calibrate(cardA, cardB), MeasurementFacade.cardScale(cardA, cardB))
        assertEquals(
            CardCalibration.measureLengthMm(cardA, cardB, scale),
            MeasurementFacade.cardLengthCheckMm(cardA, cardB, scale),
        )
        for (verdict in listOf(null, QualityVerdict.ACCEPTED, QualityVerdict.UNDETERMINED, QualityVerdict.REJECTED)) {
            assertEquals(
                BinocularPd.measure(centers, scale, verdict),
                MeasurementFacade.binocularPd(centers, scale, verdict),
            )
        }
        assertEquals(
            BinocularPd.calculateForValidation(centers, scale),
            MeasurementFacade.binocularPdRaw(centers, scale),
        )
        assertEquals(
            FittingHeight.measureBoth(
                centers, rightBottomA, rightBottomB, leftBottomA, leftBottomB, scale, false,
                qualityVerdict = QualityVerdict.UNDETERMINED,
            ),
            MeasurementFacade.fittingHeight(
                centers, rightBottomA, rightBottomB, leftBottomA, leftBottomB, scale, false,
                QualityVerdict.UNDETERMINED,
            ),
        )
    }

    @Test
    fun preliminaryBinocularPdKeepsTheScreensSelectionRule() {
        // REJECTED -> gated measure (no number); everything else -> raw preliminary geometry.
        val rejected = MeasurementFacade.binocularPdPreliminary(centers, scale, QualityVerdict.REJECTED)
        assertEquals(BinocularPdError.QUALITY_REJECTED, (rejected as BinocularPdResult.Failure).error)
        for (verdict in listOf(null, QualityVerdict.UNDETERMINED, QualityVerdict.ACCEPTED)) {
            val r = MeasurementFacade.binocularPdPreliminary(centers, scale, verdict) as BinocularPdResult.Success
            assertEquals(60.2, r.pdMm, 1e-9)
        }
    }

    @Test
    fun facadeMonocularReproducesTheInlineGatingSequence() {
        val landmarks = landmarksWithMidline(midlineA, midlineB)

        // Happy path through landmarks 168/152: same numbers as the explicit-midline calculation.
        val ok = MeasurementFacade.monocularPd(centers, landmarks, image, scale, false, QualityVerdict.UNDETERMINED)
            as MonocularPdResult.Success
        assertEquals(29.0, ok.rightPdMm, 1e-9)
        assertEquals(31.2, ok.leftPdMm, 1e-9)

        fun failure(r: MonocularPdResult) = (r as MonocularPdResult.Failure).error
        assertEquals(
            MonocularPdError.IRIS_CENTERS_MISSING,
            failure(MeasurementFacade.monocularPd(null, landmarks, image, scale, false, null)),
        )
        assertEquals(
            MonocularPdError.QUALITY_REJECTED,
            failure(MeasurementFacade.monocularPd(centers, landmarks, image, scale, false, QualityVerdict.REJECTED)),
        )
        assertEquals(
            MonocularPdError.CARD_CALIBRATION_REQUIRED,
            failure(MeasurementFacade.monocularPd(centers, landmarks, image, null, false, null)),
        )
        assertEquals(
            MonocularPdError.DIFFERENT_IMAGES,
            failure(MeasurementFacade.monocularPd(centers, landmarks, ImageSpace(1024, 1024), scale, false, null)),
        )
        assertEquals(
            MonocularPdError.MIDLINE_UNVERIFIED,
            failure(MeasurementFacade.monocularPd(centers, null, image, scale, false, null)),
        )
        // Midline left of both irises -> both on the same side -> rejected by the opposite-sides check.
        val sameSide = landmarksWithMidline(p(100.0, 200.0), p(100.0, 1000.0))
        assertEquals(
            MonocularPdError.IRISES_NOT_ON_OPPOSITE_SIDES,
            failure(MeasurementFacade.monocularPd(centers, sameSide, image, scale, false, null)),
        )
    }

    @Test
    fun facadeFittingHeightPropagatesFailuresUnchanged() {
        val noScale = MeasurementFacade.fittingHeight(
            centers, rightBottomA, rightBottomB, leftBottomA, leftBottomB, null, false, QualityVerdict.ACCEPTED,
        )
        assertEquals(FittingHeightError.CARD_CALIBRATION_REQUIRED, (noScale as FittingHeightResult.Failure).error)
        val missingPoint = MeasurementFacade.fittingHeight(
            centers, rightBottomA, rightBottomB, null, leftBottomB, scale, false, QualityVerdict.ACCEPTED,
        )
        assertEquals(FittingHeightError.FRAME_POINTS_MISSING, (missingPoint as FittingHeightResult.Failure).error)
        val rejected = MeasurementFacade.fittingHeight(
            centers, rightBottomA, rightBottomB, leftBottomA, leftBottomB, scale, false, QualityVerdict.REJECTED,
        )
        assertEquals(FittingHeightError.QUALITY_REJECTED, (rejected as FittingHeightResult.Failure).error)
        assertNull(
            MeasurementFacade.cardLengthCheckMm(cardA, cardA, scale), // coincident points -> null, never a guess
        )
    }
}
