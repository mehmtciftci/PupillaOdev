package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.vision.IrisCenters
import kotlin.math.hypot

enum class BinocularPdError(val messageTr: String) {
    QUALITY_REJECTED("Fotoğraf kalite kontrolünde reddedildi."),
    QUALITY_UNDETERMINED("Fotoğraf kalitesi doğrulanmadı."),
    CARD_CALIBRATION_REQUIRED("Bu fotoğrafta geçerli bir kart veya iris ölçeği yok."),
    DIFFERENT_IMAGES("Kalibrasyon ölçeği ve iris merkezleri farklı fotoğraflara ait."),
    IRIS_OUTSIDE_IMAGE("En az bir iris merkezi görüntünün dışında."),
    COINCIDENT_CENTERS("İki iris merkezi aynı konumda."),
    INVALID_SCALE("Kalibrasyon ölçeği geçersiz."),
    INVALID_DISTANCE("İris merkezleri arasındaki mesafe hesaplanamadı."),
}

sealed interface BinocularPdResult {
    data class Success(val pdPx: Double, val pdMm: Double) : BinocularPdResult
    data class Failure(val error: BinocularPdError) : BinocularPdResult
}

/** Euclidean distance between iris centers in the oriented photo, scaled by its own photo calibration. */
object BinocularPd {
    fun measure(
        centers: IrisCenters,
        card: MeasurementScale?,
        quality: QualityVerdict?,
    ): BinocularPdResult {
        when (quality) {
            QualityVerdict.REJECTED -> return BinocularPdResult.Failure(BinocularPdError.QUALITY_REJECTED)
            QualityVerdict.UNDETERMINED, null ->
                return BinocularPdResult.Failure(BinocularPdError.QUALITY_UNDETERMINED)
            QualityVerdict.ACCEPTED -> Unit
        }
        return calculateForValidation(centers, card)
    }

    /** Raw geometry for reference comparison only. This function does not grant quality approval. */
    fun calculateForValidation(
        centers: IrisCenters,
        card: MeasurementScale?,
    ): BinocularPdResult {
        if (card == null) return BinocularPdResult.Failure(BinocularPdError.CARD_CALIBRATION_REQUIRED)
        val a = centers.landmark468
        val b = centers.landmark473
        if (card.imageSpace !== a.imageSpace ||
            (card is CalibrationResult.Success && card.pointB.imageSpace !== a.imageSpace)
        ) {
            return BinocularPdResult.Failure(BinocularPdError.DIFFERENT_IMAGES)
        }
        if (!centers.bothInsideImage) return BinocularPdResult.Failure(BinocularPdError.IRIS_OUTSIDE_IMAGE)
        if (!card.mmPerPx.isFinite() || card.mmPerPx <= 0.0) {
            return BinocularPdResult.Failure(BinocularPdError.INVALID_SCALE)
        }
        val pdPx = hypot(a.xPx - b.xPx, a.yPx - b.yPx)
        if (pdPx == 0.0) return BinocularPdResult.Failure(BinocularPdError.COINCIDENT_CENTERS)
        val pdMm = pdPx * card.mmPerPx
        if (!pdPx.isFinite() || !pdMm.isFinite() || pdMm <= 0.0) {
            return BinocularPdResult.Failure(BinocularPdError.INVALID_DISTANCE)
        }
        return BinocularPdResult.Success(pdPx, pdMm)
    }
}
