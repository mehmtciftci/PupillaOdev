package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.IrisEyeAssignment
import com.pupilla.pupillaodev.vision.LandmarkMapper
import com.pupilla.pupillaodev.vision.NormalizedLandmark
import com.pupilla.pupillaodev.vision.SubjectEye
import kotlin.math.abs
import kotlin.math.hypot

/** Why monocular PD could not be computed. [messageTr] is shown to the user as-is. */
enum class MonocularPdError(val messageTr: String) {
    EYE_ASSIGNMENT_UNVERIFIED("Sağ ve sol göz ataması henüz doğrulanmadı."),
    MIDLINE_UNVERIFIED("Yüz orta hattı noktaları henüz doğrulanmadı."),
    IRIS_CENTERS_MISSING("İris merkezleri bulunamadı."),
    CARD_CALIBRATION_REQUIRED("Bu fotoğraf için geçerli bir kalibrasyon ölçeği yok."),
    QUALITY_REJECTED("Fotoğraf kalite kontrolünde reddedildi."),
    IRISES_NOT_ON_OPPOSITE_SIDES("İris merkezleri yüz orta hattının iki tarafında değil."),
    DIFFERENT_IMAGES("Ölçüm noktaları aynı fotoğrafa ait değil."),
    IRIS_OUTSIDE_IMAGE("En az bir iris merkezi görüntünün dışında."),
    MIDLINE_OUTSIDE_IMAGE("Yüz orta hattı noktalarından en az biri görüntünün dışında."),
    INVALID_SCALE("Kalibrasyon ölçeği (mm/piksel) geçersiz."),
    DEGENERATE_MIDLINE("Yüz orta hattı noktaları aynı konumda; orta hat tanımlanamadı."),
    COINCIDENT_IRIS_CENTERS("Sağ ve sol iris merkezleri aynı konumda."),
    INVALID_DISTANCE("Monoküler PD mesafesi hesaplanamadı."),
}

sealed interface MonocularPdResult {
    /**
     * Perpendicular distances from the subject's right and left iris centers to the facial midline,
     * along with the raw comparison against Euclidean binocular PD.
     *
     * No unverified consistency threshold or depth correction factor is applied.
     *
     * @property rightPdPx perpendicular distance from [rightIris] to the midline, in pixels.
     * @property leftPdPx perpendicular distance from [leftIris] to the midline, in pixels.
     * @property rightPdMm [rightPdPx] scaled by `mmPerPx`, in millimetres.
     * @property leftPdMm [leftPdPx] scaled by `mmPerPx`, in millimetres.
     * @property sumMonocularPdPx `rightPdPx + leftPdPx`, in pixels.
     * @property sumMonocularPdMm `rightPdMm + leftPdMm`, in millimetres.
     * @property binocularPdPx Euclidean distance between [rightIris] and [leftIris], in pixels.
     * @property binocularPdMm [binocularPdPx] scaled by `mmPerPx`, in millimetres.
     * @property sumMinusBinocularPx `sumMonocularPdPx - binocularPdPx`, in pixels.
     * @property sumMinusBinocularMm `sumMonocularPdMm - binocularPdMm`, in millimetres.
     * @property absDifferencePx `|sumMonocularPdPx - binocularPdPx|`, in pixels.
     * @property absDifferenceMm `|sumMonocularPdMm - binocularPdMm|`, in millimetres.
     * @property midlineLengthPx Euclidean span between the two midline points, in pixels.
     * @property irisesOnOppositeSidesOfMidline true iff the two iris centers lie on strictly opposite
     *   sides of the infinite line passing through the two midline points.
     */
    data class Success(
        val rightPdPx: Double,
        val leftPdPx: Double,
        val rightPdMm: Double,
        val leftPdMm: Double,
        val sumMonocularPdPx: Double,
        val sumMonocularPdMm: Double,
        val binocularPdPx: Double,
        val binocularPdMm: Double,
        val sumMinusBinocularPx: Double,
        val sumMinusBinocularMm: Double,
        val absDifferencePx: Double,
        val absDifferenceMm: Double,
        val midlineLengthPx: Double,
        val irisesOnOppositeSidesOfMidline: Boolean,
    ) : MonocularPdResult

    data class Failure(val error: MonocularPdError) : MonocularPdResult
}

/**
 * Pure Kotlin monocular PD geometry (PROJECT_SPEC §2.4, Ödev 2.5.5). No Android dependencies.
 *
 * Coordinate convention: all [ImagePoint] values use continuous pixel coordinates from top-left
 * (`+x` right, `+y` down) in one shared oriented [ImageSpace].
 */
object MonocularPd {
    /**
     * Computes perpendicular distances from [rightIris] and [leftIris] to the infinite line passing
     * through [midlinePointA] and [midlinePointB], scaled by [mmPerPx] (mm/pixel).
     *
     * Perpendicular distance for point `P` to line `AB`:
     * `|dx * (P.y - A.y) - dy * (P.x - A.x)| / hypot(dx, dy)` where `(dx, dy) = (B.x - A.x, B.y - A.y)`.
     * This is invariant under 2D in-plane rotation (head roll) and independent of midline point order.
     */
    fun measure(
        rightIris: ImagePoint,
        leftIris: ImagePoint,
        midlinePointA: ImagePoint,
        midlinePointB: ImagePoint,
        mmPerPx: Double,
    ): MonocularPdResult {
        val space = rightIris.imageSpace
        if (leftIris.imageSpace !== space ||
            midlinePointA.imageSpace !== space ||
            midlinePointB.imageSpace !== space
        ) {
            return MonocularPdResult.Failure(MonocularPdError.DIFFERENT_IMAGES)
        }
        if (!rightIris.isInsideImage || !leftIris.isInsideImage) {
            return MonocularPdResult.Failure(MonocularPdError.IRIS_OUTSIDE_IMAGE)
        }
        if (!midlinePointA.isInsideImage || !midlinePointB.isInsideImage) {
            return MonocularPdResult.Failure(MonocularPdError.MIDLINE_OUTSIDE_IMAGE)
        }
        if (!mmPerPx.isFinite() || mmPerPx <= 0.0) {
            return MonocularPdResult.Failure(MonocularPdError.INVALID_SCALE)
        }

        val dx = midlinePointB.xPx - midlinePointA.xPx
        val dy = midlinePointB.yPx - midlinePointA.yPx
        val midlineLengthPx = hypot(dx, dy)
        if (!midlineLengthPx.isFinite() || midlineLengthPx == 0.0) {
            return MonocularPdResult.Failure(MonocularPdError.DEGENERATE_MIDLINE)
        }

        val binocularPdPx = hypot(rightIris.xPx - leftIris.xPx, rightIris.yPx - leftIris.yPx)
        if (!binocularPdPx.isFinite() || binocularPdPx == 0.0) {
            return MonocularPdResult.Failure(MonocularPdError.COINCIDENT_IRIS_CENTERS)
        }

        val signedRightPx = signedPerpendicularOffsetPx(rightIris, midlinePointA, dx, dy, midlineLengthPx)
        val signedLeftPx = signedPerpendicularOffsetPx(leftIris, midlinePointA, dx, dy, midlineLengthPx)
        val rightPdPx = abs(signedRightPx)
        val leftPdPx = abs(signedLeftPx)

        val rightPdMm = rightPdPx * mmPerPx
        val leftPdMm = leftPdPx * mmPerPx
        val sumMonocularPdPx = rightPdPx + leftPdPx
        val sumMonocularPdMm = rightPdMm + leftPdMm
        val binocularPdMm = binocularPdPx * mmPerPx
        val sumMinusBinocularPx = sumMonocularPdPx - binocularPdPx
        val sumMinusBinocularMm = sumMonocularPdMm - binocularPdMm
        val absDifferencePx = abs(sumMinusBinocularPx)
        val absDifferenceMm = abs(sumMinusBinocularMm)

        if (!rightPdPx.isFinite() || !leftPdPx.isFinite() ||
            !rightPdMm.isFinite() || !leftPdMm.isFinite() ||
            !sumMonocularPdPx.isFinite() || !sumMonocularPdMm.isFinite() ||
            !binocularPdMm.isFinite() ||
            !sumMinusBinocularPx.isFinite() || !sumMinusBinocularMm.isFinite()
        ) {
            return MonocularPdResult.Failure(MonocularPdError.INVALID_DISTANCE)
        }

        val oppositeSides =
            (signedRightPx > 0.0 && signedLeftPx < 0.0) || (signedRightPx < 0.0 && signedLeftPx > 0.0)

        return MonocularPdResult.Success(
            rightPdPx = rightPdPx,
            leftPdPx = leftPdPx,
            rightPdMm = rightPdMm,
            leftPdMm = leftPdMm,
            sumMonocularPdPx = sumMonocularPdPx,
            sumMonocularPdMm = sumMonocularPdMm,
            binocularPdPx = binocularPdPx,
            binocularPdMm = binocularPdMm,
            sumMinusBinocularPx = sumMinusBinocularPx,
            sumMinusBinocularMm = sumMinusBinocularMm,
            absDifferencePx = absDifferencePx,
            absDifferenceMm = absDifferenceMm,
            midlineLengthPx = midlineLengthPx,
            irisesOnOppositeSidesOfMidline = oppositeSides,
        )
    }

    /** Convenience overload validating that [card] belongs to the same [ImageSpace] as the points. */
    fun measure(
        rightIris: ImagePoint,
        leftIris: ImagePoint,
        midlinePointA: ImagePoint,
        midlinePointB: ImagePoint,
        card: CalibrationResult.Success,
    ): MonocularPdResult {
        if (card.imageSpace !== rightIris.imageSpace || card.pointB.imageSpace !== rightIris.imageSpace) {
            return MonocularPdResult.Failure(MonocularPdError.DIFFERENT_IMAGES)
        }
        return measure(rightIris, leftIris, midlinePointA, midlinePointB, card.mmPerPx)
    }

    /**
     * Resolves subject right/left iris centers via [IrisEyeAssignment] before measuring monocular PD.
     * Because [IrisEyeAssignment.eyeOfIndex468] is currently `null` until verified against a real photo
     * in code, calling with the default assignment returns [MonocularPdError.EYE_ASSIGNMENT_UNVERIFIED]
     * rather than producing a labeled result.
     */
    fun measureFromCenters(
        centers: IrisCenters,
        midlinePointA: ImagePoint,
        midlinePointB: ImagePoint,
        mmPerPx: Double,
        imageIsMirrored: Boolean,
        eyeOf468: SubjectEye? = IrisEyeAssignment.eyeOfIndex468,
    ): MonocularPdResult {
        val rightIris = IrisEyeAssignment.subjectRightIris(centers, eyeOf468, imageIsMirrored)
            ?: return MonocularPdResult.Failure(MonocularPdError.EYE_ASSIGNMENT_UNVERIFIED)
        val leftIris = IrisEyeAssignment.subjectLeftIris(centers, eyeOf468, imageIsMirrored)
            ?: return MonocularPdResult.Failure(MonocularPdError.EYE_ASSIGNMENT_UNVERIFIED)
        return measure(rightIris, leftIris, midlinePointA, midlinePointB, mmPerPx)
    }

    private fun signedPerpendicularOffsetPx(
        point: ImagePoint,
        lineOrigin: ImagePoint,
        dx: Double,
        dy: Double,
        lineLengthPx: Double,
    ): Double = (dx * (point.yPx - lineOrigin.yPx) - dy * (point.xPx - lineOrigin.xPx)) / lineLengthPx
}

/**
 * MediaPipe Face Landmarker midline indices from the canonical face mesh topology
 * (`google-ai-edge/mediapipe`: `canonical_face_model.obj` / `FACE_LANDMARKS_NOSE`).
 *
 * Phone verification (2026-12-17): On the real diagnostic overlay, 168 (nasal bridge/root) and
 * 152 (chin tip) aligned with the facial midline; 10 (upper forehead) sat close to the hairline
 * and was excluded.
 *
 * Physical limitations: 152 can shift with jaw/expression movement or facial asymmetry, and 168/152
 * lie in different depth planes than the iris centers. Quality thresholds remain unverified.
 */
object FacialMidlineLandmarks {
    /** Visually confirmed on a real phone face photo (2026-12-17): 168 (nasion) and 152 (chin). */
    val verifiedUpperIndex: Int? = PROPOSED_NASION_INDEX
    val verifiedLowerIndex: Int? = PROPOSED_CHIN_INDEX

    /** Canonical-topology indices used in diagnostic overlay and verified midline selection. */
    const val PROPOSED_NASION_INDEX = 168
    const val PROPOSED_FOREHEAD_INDEX = 10
    const val PROPOSED_CHIN_INDEX = 152

    /**
     * Converts verified midline landmark indices into [ImagePoint]s using the oriented [imageSpace].
     * Returns `null` when either index is `null` (unverified), invalid, out of range, or non-finite.
     */
    fun extractVerifiedMidline(
        landmarks: List<NormalizedLandmark>,
        imageSpace: ImageSpace,
        upperIndex: Int? = verifiedUpperIndex,
        lowerIndex: Int? = verifiedLowerIndex,
    ): Pair<ImagePoint, ImagePoint>? {
        val up = upperIndex ?: return null
        val low = lowerIndex ?: return null
        if (up < 0 || low < 0 || up == low) return null
        if (landmarks.size <= maxOf(up, low)) return null
        val rawUp = landmarks[up]
        val rawLow = landmarks[low]
        if (!rawUp.x.isFinite() || !rawUp.y.isFinite() || !rawLow.x.isFinite() || !rawLow.y.isFinite()) {
            return null
        }
        return LandmarkMapper.toImagePoint(rawUp, imageSpace) to
            LandmarkMapper.toImagePoint(rawLow, imageSpace)
    }
}
