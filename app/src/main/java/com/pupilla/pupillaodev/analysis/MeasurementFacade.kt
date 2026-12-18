package com.pupilla.pupillaodev.analysis

import com.pupilla.pupillaodev.measure.BinocularPd
import com.pupilla.pupillaodev.measure.BinocularPdResult
import com.pupilla.pupillaodev.measure.CalibrationResult
import com.pupilla.pupillaodev.measure.CardCalibration
import com.pupilla.pupillaodev.measure.FacialMidlineLandmarks
import com.pupilla.pupillaodev.measure.FittingHeight
import com.pupilla.pupillaodev.measure.FittingHeightResult
import com.pupilla.pupillaodev.measure.IrisCalibration
import com.pupilla.pupillaodev.measure.IrisCalibrationResult
import com.pupilla.pupillaodev.measure.MeasurementScale
import com.pupilla.pupillaodev.measure.MonocularPd
import com.pupilla.pupillaodev.measure.MonocularPdError
import com.pupilla.pupillaodev.measure.MonocularPdResult
import com.pupilla.pupillaodev.measure.QualityVerdict
import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.NormalizedLandmark

/**
 * Single entry point the UI uses to reach the measurement core in `measure/`.
 *
 * Contract: this object contains NO measurement mathematics and NO thresholds. Every function either
 * forwards to the existing `measure/` function unchanged, or reproduces, line for line, the gating
 * sequence that a screen used to perform inline before this facade existed (noted per function).
 * Pure Kotlin; no Android types, so it is covered by JVM unit tests.
 */
object MeasurementFacade {

    /** Forwards to [CardCalibration.calibrate] (card-edge scale, PROJECT_SPEC §2.3). */
    fun cardScale(pointA: ImagePoint, pointB: ImagePoint): CalibrationResult =
        CardCalibration.calibrate(pointA, pointB)

    /** Forwards to [CardCalibration.measureLengthMm] (independent length check on the calibrated photo). */
    fun cardLengthCheckMm(
        pointA: ImagePoint,
        pointB: ImagePoint,
        calibration: CalibrationResult.Success,
    ): Double? = CardCalibration.measureLengthMm(pointA, pointB, calibration)

    /** Forwards to [IrisCalibration.calibrate] (approximate backup scale). */
    fun irisScale(landmarks: List<NormalizedLandmark>, imageSpace: ImageSpace): IrisCalibrationResult =
        IrisCalibration.calibrate(landmarks, imageSpace)

    /** Forwards to [BinocularPd.measure]: a number only when [qualityVerdict] is ACCEPTED. */
    fun binocularPd(
        centers: IrisCenters,
        scale: MeasurementScale?,
        qualityVerdict: QualityVerdict?,
    ): BinocularPdResult = BinocularPd.measure(centers, scale, qualityVerdict)

    /** Forwards to [BinocularPd.calculateForValidation]: raw geometry, grants no quality approval. */
    fun binocularPdRaw(centers: IrisCenters, scale: MeasurementScale?): BinocularPdResult =
        BinocularPd.calculateForValidation(centers, scale)

    /**
     * Same selection `PdResultScreen` made inline: a REJECTED photo goes through the gated
     * [BinocularPd.measure] (no number); any other verdict shows the raw preliminary geometry.
     */
    fun binocularPdPreliminary(
        centers: IrisCenters,
        scale: MeasurementScale?,
        qualityVerdict: QualityVerdict?,
    ): BinocularPdResult =
        if (qualityVerdict == QualityVerdict.REJECTED) {
            BinocularPd.measure(centers, scale, qualityVerdict)
        } else {
            BinocularPd.calculateForValidation(centers, scale)
        }

    /**
     * Same gating sequence `PdResultScreen` ran inline, in the same order:
     * no iris centers -> quality REJECTED -> no scale -> scale from another photo -> midline landmarks
     * not extractable -> [MonocularPd.measureFromCenters] -> irises not on opposite sides of the midline.
     */
    fun monocularPd(
        centers: IrisCenters?,
        landmarks: List<NormalizedLandmark>?,
        imageSpace: ImageSpace,
        scale: MeasurementScale?,
        imageIsMirrored: Boolean,
        qualityVerdict: QualityVerdict?,
    ): MonocularPdResult = when {
        centers == null -> MonocularPdResult.Failure(MonocularPdError.IRIS_CENTERS_MISSING)
        qualityVerdict == QualityVerdict.REJECTED ->
            MonocularPdResult.Failure(MonocularPdError.QUALITY_REJECTED)
        scale == null ->
            MonocularPdResult.Failure(MonocularPdError.CARD_CALIBRATION_REQUIRED)
        scale.imageSpace !== imageSpace ->
            MonocularPdResult.Failure(MonocularPdError.DIFFERENT_IMAGES)
        else -> {
            val midline = landmarks?.let {
                FacialMidlineLandmarks.extractVerifiedMidline(it, imageSpace)
            }
            if (midline == null) {
                MonocularPdResult.Failure(MonocularPdError.MIDLINE_UNVERIFIED)
            } else {
                val measured = MonocularPd.measureFromCenters(
                    centers = centers,
                    midlinePointA = midline.first,
                    midlinePointB = midline.second,
                    mmPerPx = scale.mmPerPx,
                    imageIsMirrored = imageIsMirrored,
                )
                if (measured is MonocularPdResult.Success && !measured.irisesOnOppositeSidesOfMidline) {
                    MonocularPdResult.Failure(MonocularPdError.IRISES_NOT_ON_OPPOSITE_SIDES)
                } else {
                    measured
                }
            }
        }
    }

    /** Forwards to [FittingHeight.measureBoth] with the eye assignment default left untouched. */
    fun fittingHeight(
        centers: IrisCenters?,
        rightBottomA: ImagePoint?,
        rightBottomB: ImagePoint?,
        leftBottomA: ImagePoint?,
        leftBottomB: ImagePoint?,
        scale: MeasurementScale?,
        imageIsMirrored: Boolean,
        qualityVerdict: QualityVerdict?,
    ): FittingHeightResult = FittingHeight.measureBoth(
        centers = centers,
        rightFrameBottomPointA = rightBottomA,
        rightFrameBottomPointB = rightBottomB,
        leftFrameBottomPointA = leftBottomA,
        leftFrameBottomPointB = leftBottomB,
        calibration = scale,
        imageIsMirrored = imageIsMirrored,
        qualityVerdict = qualityVerdict,
    )
}
