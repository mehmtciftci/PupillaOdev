package com.pupilla.pupillaodev.vision

import android.graphics.Bitmap
import com.pupilla.pupillaodev.measure.EyeAperture
import com.pupilla.pupillaodev.measure.FacePoseEstimator
import com.pupilla.pupillaodev.measure.ImageQualityMetrics
import com.pupilla.pupillaodev.measure.LumaImage
import com.pupilla.pupillaodev.measure.QualityGate
import com.pupilla.pupillaodev.measure.QualityMeasurements
import com.pupilla.pupillaodev.measure.QualityReport
import com.pupilla.pupillaodev.measure.QualityThresholds
import kotlin.math.ceil
import kotlin.math.floor

data class QualityAnalysis(val measurements: QualityMeasurements, val report: QualityReport)

/** Android glue: collects measurements from one oriented bitmap + landmark run, then applies the gate. */
object FaceQualityAnalyzer {
    fun analyze(
        bitmap: Bitmap,
        imageSpace: ImageSpace,
        run: LandmarkRunResult.Success,
        thresholds: QualityThresholds,
    ): QualityAnalysis {
        val iris = (LandmarkMapper.irisCenters(run.landmarks, imageSpace) as? IrisMappingResult.Success)?.centers
        val region = faceRegionLuma(bitmap, run.landmarks)
        val measurements = QualityMeasurements(
            faceCount = run.faceCount,
            pose = run.facialTransformationMatrix?.let { FacePoseEstimator.fromMatrix(it) },
            irisBothInsideImage = iris?.bothInsideImage,
            minEyeApertureRatio = EyeAperture.minApertureRatio(run.landmarks, imageSpace),
            meanLuma = region?.let { ImageQualityMetrics.meanLuma(it) },
            laplacianVariance = region?.let { ImageQualityMetrics.laplacianVariance(it) },
        )
        return QualityAnalysis(measurements, QualityGate.evaluate(measurements, thresholds))
    }

    /** Luma of the bounding box of all landmarks (pixels). Null on bad input or out-of-memory. */
    private fun faceRegionLuma(bitmap: Bitmap, landmarks: List<NormalizedLandmark>): LumaImage? {
        if (landmarks.isEmpty() || landmarks.any { !it.x.isFinite() || !it.y.isFinite() }) return null
        val w = bitmap.width
        val h = bitmap.height
        val x0 = floor(landmarks.minOf { it.x } * w).toInt().coerceIn(0, w)
        val x1 = ceil(landmarks.maxOf { it.x } * w).toInt().coerceIn(0, w)
        val y0 = floor(landmarks.minOf { it.y } * h).toInt().coerceIn(0, h)
        val y1 = ceil(landmarks.maxOf { it.y } * h).toInt().coerceIn(0, h)
        val rw = x1 - x0
        val rh = y1 - y0
        if (rw < 3 || rh < 3) return null
        return try {
            val pixels = IntArray(rw * rh)
            bitmap.getPixels(pixels, 0, rw, x0, y0, rw, rh)
            LumaImage(rw, rh, FloatArray(pixels.size) { ImageQualityMetrics.lumaOfArgb(pixels[it]) })
        } catch (e: OutOfMemoryError) {
            null // metrics stay "not measured" -> verdict UNDETERMINED, never a silent pass
        }
    }
}
