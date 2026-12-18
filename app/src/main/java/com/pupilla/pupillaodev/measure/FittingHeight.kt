package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.IrisEyeAssignment
import com.pupilla.pupillaodev.vision.SubjectEye
import kotlin.math.abs
import kotlin.math.hypot

/** Why fitting height could not be computed. [messageTr] is shown to the user as-is. */
enum class FittingHeightError(val messageTr: String) {
    EYE_ASSIGNMENT_UNVERIFIED("Sağ ve sol göz ataması henüz doğrulanmadı."),
    IRIS_CENTERS_MISSING("İris merkezleri bulunamadı."),
    CARD_CALIBRATION_REQUIRED("Bu fotoğrafta geçerli bir kart veya iris ölçeği yok."),
    QUALITY_REJECTED("Fotoğraf kalite kontrolünde reddedildi."),
    FRAME_POINTS_MISSING("Çerçeve alt kenar noktaları henüz işaretlenmedi."),
    DIFFERENT_IMAGES("Ölçüm noktaları ve kalibrasyon aynı fotoğrafa ait değil."),
    IRIS_OUTSIDE_IMAGE("En az bir iris merkezi görüntünün dışında."),
    CALIBRATION_OUTSIDE_IMAGE("Kart kalibrasyon noktalarından en az biri görüntünün dışında."),
    FRAME_POINT_OUTSIDE_IMAGE("Çerçeve alt noktalarından en az biri görüntünün dışında."),
    INVALID_SCALE("Kalibrasyon ölçeği (mm/piksel) geçersiz."),
    DEGENERATE_FRAME_LINE("Çerçeve alt kenarındaki iki nokta aynı konumda; taban çizgisi tanımlanamadı."),
    INVALID_DISTANCE("Montaj yüksekliği mesafesi hesaplanamadı."),
}

/** Result for a single lens (right or left), in pixels and millimetres. */
sealed interface LensFittingHeightResult {
    data class Success(
        val heightPx: Double,
        val heightMm: Double,
        val frameLineLengthPx: Double,
    ) : LensFittingHeightResult

    data class Failure(val error: FittingHeightError) : LensFittingHeightResult
}

/** Combined right/left result for "Proje tanımına göre montaj yüksekliği" (PROJECT_SPEC §2.5). */
sealed interface FittingHeightResult {
    data class Success(
        val right: LensFittingHeightResult.Success,
        val left: LensFittingHeightResult.Success,
        val mmPerPx: Double,
    ) : FittingHeightResult

    data class Failure(val error: FittingHeightError) : FittingHeightResult
}

/**
 * Pure Kotlin "Proje tanımına göre montaj yüksekliği" geometry (PROJECT_SPEC §2.5, Ödev 2.6).
 * No Android or Compose dependencies.
 *
 * Definition: shortest perpendicular distance from the subject's iris center to the infinite line
 * passing through the two manually marked points on that lens's bottom rim, multiplied by the
 * same photo's calibrated `mmPerPx`. Because the bottom line follows the two marked points,
 * frame tilt in the 2D image plane is accounted for; this is NOT claimed to be identical to
 * traditional vertical boxing fitting height.
 *
 * Coordinate convention: all [ImagePoint] values use continuous unmirrored pixel coordinates from
 * top-left (`+x` right, `+y` down) in one shared EXIF-oriented [ImageSpace]. Selfie display
 * mirroring must never be applied to measurement coordinates.
 *
 * Symbolic first-order sensitivity (partial derivatives; no unmeasured numeric Δpx is assumed):
 * Let `h_px = |(x2 - x1)(yp - y1) - (y2 - y1)(xp - x1)| / L_frame` with `L_frame = hypot(x2 - x1, y2 - y1)`,
 * `s = W_card / L_card` (`mmPerPx`), `h_mm = h_px * s`, and `t = ((P - A) · (B - A)) / L_frame^2`.
 * - Pupil center shift `δP_⊥` perpendicular to `AB`: `∂h_mm / ∂P_⊥ = ±s` (bounded by `|δh_mm| <= s ||δP||`).
 * - Frame endpoint perpendicular shifts `δA_⊥`, `δB_⊥`:
 *   `∂h_mm / ∂A_⊥ = ∓s (1 - t)`, `∂h_mm / ∂B_⊥ = ∓s t`.
 * - Card-edge span error `δL_card`: `∂h_mm / ∂s = h_px` and `∂h_mm / ∂L_card = -h_mm / L_card`,
 *   so relative error `δh_mm / h_mm ≈ -δL_card / L_card` (card endpoint shifts perpendicular to the
 *   card edge contribute only second-order error `O(δ^2 / L_card)`).
 *
 * Physical limitation: card, frame front, and iris centers lie at different depths from the lens.
 * A single 2D `mmPerPx` scale cannot remove perspective or vertical parallax differences between
 * those planes.
 */
object FittingHeight {
    /**
     * Computes "Proje tanımına göre montaj yüksekliği" for one lens using one iris center, two
     * frame bottom points ([frameBottomPointA], [frameBottomPointB]), and [calibration].
     */
    fun measureLens(
        irisCenter: ImagePoint,
        frameBottomPointA: ImagePoint,
        frameBottomPointB: ImagePoint,
        calibration: MeasurementScale,
    ): LensFittingHeightResult {
        val space = calibration.imageSpace
        if (irisCenter.imageSpace !== space ||
            frameBottomPointA.imageSpace !== space ||
            frameBottomPointB.imageSpace !== space
        ) {
            return LensFittingHeightResult.Failure(FittingHeightError.DIFFERENT_IMAGES)
        }
        if (calibration is CalibrationResult.Success &&
            (calibration.pointA.imageSpace !== space || calibration.pointB.imageSpace !== space)
        ) {
            return LensFittingHeightResult.Failure(FittingHeightError.DIFFERENT_IMAGES)
        }
        if (calibration is CalibrationResult.Success &&
            (!calibration.pointA.isInsideImage || !calibration.pointB.isInsideImage)
        ) {
            return LensFittingHeightResult.Failure(FittingHeightError.CALIBRATION_OUTSIDE_IMAGE)
        }
        if (!irisCenter.isInsideImage) {
            return LensFittingHeightResult.Failure(FittingHeightError.IRIS_OUTSIDE_IMAGE)
        }
        if (!frameBottomPointA.isInsideImage || !frameBottomPointB.isInsideImage) {
            return LensFittingHeightResult.Failure(FittingHeightError.FRAME_POINT_OUTSIDE_IMAGE)
        }
        if (!calibration.mmPerPx.isFinite() || calibration.mmPerPx <= 0.0) {
            return LensFittingHeightResult.Failure(FittingHeightError.INVALID_SCALE)
        }

        val dx = frameBottomPointB.xPx - frameBottomPointA.xPx
        val dy = frameBottomPointB.yPx - frameBottomPointA.yPx
        val frameLineLengthPx = hypot(dx, dy)
        if (!frameLineLengthPx.isFinite() || frameLineLengthPx == 0.0) {
            return LensFittingHeightResult.Failure(FittingHeightError.DEGENERATE_FRAME_LINE)
        }

        val cross2 = dx * (irisCenter.yPx - frameBottomPointA.yPx) -
            dy * (irisCenter.xPx - frameBottomPointA.xPx)
        val heightPx = abs(cross2) / frameLineLengthPx
        val heightMm = heightPx * calibration.mmPerPx
        if (!heightPx.isFinite() || !heightMm.isFinite()) {
            return LensFittingHeightResult.Failure(FittingHeightError.INVALID_DISTANCE)
        }

        return LensFittingHeightResult.Success(
            heightPx = heightPx,
            heightMm = heightMm,
            frameLineLengthPx = frameLineLengthPx,
        )
    }

    /**
     * Resolves subject right/left iris centers via [IrisEyeAssignment] on the oriented measurement
     * photo and computes "Proje tanımına göre montaj yüksekliği" independently for each lens.
     *
     * Returns [FittingHeightResult.Failure] (never a guessed number) if quality is rejected,
     * eye assignment is unverified, calibration is missing, or either lens geometry is invalid.
     */
    fun measureBoth(
        centers: IrisCenters?,
        rightFrameBottomPointA: ImagePoint?,
        rightFrameBottomPointB: ImagePoint?,
        leftFrameBottomPointA: ImagePoint?,
        leftFrameBottomPointB: ImagePoint?,
        calibration: MeasurementScale?,
        imageIsMirrored: Boolean,
        eyeOf468: SubjectEye? = IrisEyeAssignment.eyeOfIndex468,
        qualityVerdict: QualityVerdict? = QualityVerdict.UNDETERMINED,
    ): FittingHeightResult {
        if (qualityVerdict == QualityVerdict.REJECTED) {
            return FittingHeightResult.Failure(FittingHeightError.QUALITY_REJECTED)
        }
        if (centers == null) {
            return FittingHeightResult.Failure(FittingHeightError.IRIS_CENTERS_MISSING)
        }
        if (calibration == null) {
            return FittingHeightResult.Failure(FittingHeightError.CARD_CALIBRATION_REQUIRED)
        }
        if (rightFrameBottomPointA == null ||
            rightFrameBottomPointB == null ||
            leftFrameBottomPointA == null ||
            leftFrameBottomPointB == null
        ) {
            return FittingHeightResult.Failure(FittingHeightError.FRAME_POINTS_MISSING)
        }

        val rightIris = IrisEyeAssignment.subjectRightIris(centers, eyeOf468, imageIsMirrored)
            ?: return FittingHeightResult.Failure(FittingHeightError.EYE_ASSIGNMENT_UNVERIFIED)
        val leftIris = IrisEyeAssignment.subjectLeftIris(centers, eyeOf468, imageIsMirrored)
            ?: return FittingHeightResult.Failure(FittingHeightError.EYE_ASSIGNMENT_UNVERIFIED)

        val rightResult = measureLens(
            irisCenter = rightIris,
            frameBottomPointA = rightFrameBottomPointA,
            frameBottomPointB = rightFrameBottomPointB,
            calibration = calibration,
        )
        if (rightResult is LensFittingHeightResult.Failure) {
            return FittingHeightResult.Failure(rightResult.error)
        }

        val leftResult = measureLens(
            irisCenter = leftIris,
            frameBottomPointA = leftFrameBottomPointA,
            frameBottomPointB = leftFrameBottomPointB,
            calibration = calibration,
        )
        if (leftResult is LensFittingHeightResult.Failure) {
            return FittingHeightResult.Failure(leftResult.error)
        }

        return FittingHeightResult.Success(
            right = rightResult as LensFittingHeightResult.Success,
            left = leftResult as LensFittingHeightResult.Success,
            mmPerPx = calibration.mmPerPx,
        )
    }
}
