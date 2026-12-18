package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.Config
import com.pupilla.pupillaodev.vision.ImageSpace
import com.pupilla.pupillaodev.vision.LandmarkMapper
import com.pupilla.pupillaodev.vision.NormalizedLandmark
import kotlin.math.hypot

sealed interface IrisCalibrationResult {
    data class Success(
        override val mmPerPx: Double,
        val meanDiameterPx: Double,
        val referenceDiameterMm: Double,
        override val imageSpace: ImageSpace,
    ) : IrisCalibrationResult, MeasurementScale {
        override val source: MeasurementScaleSource get() = MeasurementScaleSource.IRIS_ESTIMATE
    }

    data class Failure(val reason: String) : IrisCalibrationResult
}

/** Approximate scale from both iris contours in one oriented image. */
object IrisCalibration {
    // MediaPipe iris topology: horizontal edges are first and third in each four-point contour.
    private val contour468 = 469..472
    private val contour473 = 474..477

    fun calibrate(landmarks: List<NormalizedLandmark>, imageSpace: ImageSpace): IrisCalibrationResult {
        if (landmarks.size <= contour473.last) {
            return IrisCalibrationResult.Failure("İki irisin kenar noktaları bulunamadı.")
        }
        val diameter468Px = diameterPx(landmarks, contour468, imageSpace)
        val diameter473Px = diameterPx(landmarks, contour473, imageSpace)
        if (diameter468Px == null || diameter473Px == null) {
            return IrisCalibrationResult.Failure("İki irisin kenar noktaları geçerli değil.")
        }
        val meanDiameterPx = (diameter468Px + diameter473Px) / 2.0
        val referenceDiameterMm = Config.IRIS_REFERENCE_DIAMETER_MM
        val mmPerPx = referenceDiameterMm / meanDiameterPx
        if (!mmPerPx.isFinite() || mmPerPx <= 0.0) {
            return IrisCalibrationResult.Failure("İris çapından geçerli bir ölçek hesaplanamadı.")
        }
        return IrisCalibrationResult.Success(mmPerPx, meanDiameterPx, referenceDiameterMm, imageSpace)
    }

    private fun diameterPx(
        landmarks: List<NormalizedLandmark>,
        contour: IntRange,
        imageSpace: ImageSpace,
    ): Double? {
        val points = contour.map { index ->
            val landmark = landmarks[index]
            if (!landmark.x.isFinite() || !landmark.y.isFinite()) return null
            LandmarkMapper.toImagePoint(landmark, imageSpace).also {
                if (!it.isInsideImage) return null
            }
        }
        if (points.distinct().size != contour.count()) return null
        val edgeA = points[0]
        val edgeB = points[2]
        // Use the full pixel span between opposing edges, including its y component under roll.
        val diameterPx = hypot(edgeA.xPx - edgeB.xPx, edgeA.yPx - edgeB.yPx)
        return diameterPx.takeIf { it.isFinite() && it > 0.0 }
    }
}
