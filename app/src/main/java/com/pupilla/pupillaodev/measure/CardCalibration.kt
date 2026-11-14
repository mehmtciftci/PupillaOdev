package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.Config
import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import kotlin.math.hypot

/** Why a card calibration could not be computed. [messageTr] is shown to the user as-is. */
enum class CalibrationError(val messageTr: String) {
    DIFFERENT_IMAGES("İki nokta aynı fotoğrafa ait değil."),
    OUTSIDE_IMAGE("Kart ucu fotoğrafın dışında; noktaları fotoğraf içinde işaretleyin."),
    COINCIDENT_POINTS("İki nokta aynı yerde; kartın iki farklı ucunu işaretleyin."),
    INVALID_DISTANCE("Nokta mesafesi geçersiz; ölçek hesaplanamadı."),
    DEGENERATE_QUAD("Dört köşe geçerli bir dörtgen oluşturmuyor."),
    ASPECT_MISMATCH("Dörtgen kart oranına (85,60 × 53,98 mm) uymuyor; köşeleri kontrol edin."),
}

sealed interface CalibrationResult {
    /**
     * @property mmPerPx millimetres per image pixel (mm/px), always finite and > 0.
     * @property distancePx Euclidean distance between the two card-edge points, in image pixels.
     * @property cardWidthMm real-world distance the two points represent, in millimetres.
     * @property pointA first card-edge point (same image space as [pointB]).
     * @property pointB second card-edge point.
     * @property quad the four card corners this scale came from, or null for a two-point calibration.
     */
    data class Success(
        val mmPerPx: Double,
        val distancePx: Double,
        val cardWidthMm: Double,
        val pointA: ImagePoint,
        val pointB: ImagePoint,
        val quad: CardQuad? = null,
    ) : CalibrationResult {
        /** The oriented image whose pixel space this scale is valid for. */
        val imageSpace: ImageSpace get() = pointA.imageSpace
    }

    data class Failure(val error: CalibrationError) : CalibrationResult
}

/** Card-edge calibration (PROJECT_SPEC §2.3, primary method). Pure Kotlin, no Android types. */
object CardCalibration {
    /**
     * Scale from two points marked on the two short edges (left/right ends) of the long side of an ID-1 card:
     * `mmPerPx = cardWidthMm / distancePx`.
     *
     * Units and axes: both points are image-edge coordinates in pixels, origin top-left, +x right, +y down.
     * The distance is Euclidean, so a card that is rotated in the image still calibrates correctly as long as
     * the two points are the two ends of the same long edge.
     *
     * Returns a [CalibrationResult.Failure] (never a guessed scale) when the points belong to different
     * images (compared by [ImageSpace] identity), lie outside the image, coincide, or the resulting scale is not a finite positive number.
     * Argument order does not matter.
     *
     * @param cardWidthMm real card width; default is the ISO/IEC 7810 ID-1 value from [Config].
     * @throws IllegalArgumentException if [cardWidthMm] is not finite and > 0 (programming error).
     */
    fun calibrate(
        pointA: ImagePoint,
        pointB: ImagePoint,
        cardWidthMm: Double = Config.ID1_CARD_WIDTH_MM,
    ): CalibrationResult {
        require(cardWidthMm.isFinite() && cardWidthMm > 0.0) { "Card width must be finite and positive." }
        if (pointA.imageSpace !== pointB.imageSpace) {
            return CalibrationResult.Failure(CalibrationError.DIFFERENT_IMAGES)
        }
        if (!pointA.isInsideImage || !pointB.isInsideImage) {
            return CalibrationResult.Failure(CalibrationError.OUTSIDE_IMAGE)
        }
        val distancePx = hypot(pointB.xPx - pointA.xPx, pointB.yPx - pointA.yPx)
        if (distancePx == 0.0) return CalibrationResult.Failure(CalibrationError.COINCIDENT_POINTS)
        if (!distancePx.isFinite()) return CalibrationResult.Failure(CalibrationError.INVALID_DISTANCE)
        val mmPerPx = cardWidthMm / distancePx
        if (!mmPerPx.isFinite() || mmPerPx <= 0.0) {
            return CalibrationResult.Failure(CalibrationError.INVALID_DISTANCE)
        }
        return CalibrationResult.Success(mmPerPx, distancePx, cardWidthMm, pointA, pointB)
    }

    /**
     * Independent length check on the calibrated photo: Euclidean distance of two image points times
     * [CalibrationResult.Success.mmPerPx], in millimetres. Returns null (never a guess) if either point belongs
     * to another image than the calibration, lies outside the image, the points coincide, or the value is not finite.
     */
    fun measureLengthMm(pointA: ImagePoint, pointB: ImagePoint, calibration: CalibrationResult.Success): Double? {
        if (pointA.imageSpace !== calibration.imageSpace || pointB.imageSpace !== calibration.imageSpace) return null
        if (!pointA.isInsideImage || !pointB.isInsideImage) return null
        val distancePx = hypot(pointB.xPx - pointA.xPx, pointB.yPx - pointA.yPx)
        if (!distancePx.isFinite() || distancePx == 0.0) return null
        val lengthMm = distancePx * calibration.mmPerPx
        return if (lengthMm.isFinite()) lengthMm else null
    }
}
