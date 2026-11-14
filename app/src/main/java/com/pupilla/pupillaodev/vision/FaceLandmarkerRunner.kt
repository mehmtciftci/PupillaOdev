package com.pupilla.pupillaodev.vision

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark as MpLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker

sealed interface LandmarkRunResult {
    data class Success(
        val landmarks: List<NormalizedLandmark>,
        /** Flattened 4x4 matrix of face 0; null if the model returned none. Layout is NOT assumed here. */
        val facialTransformationMatrix: List<Float>? = null,
        /** Faces returned by MediaPipe (numFaces=1 => at most 1). */
        val faceCount: Int = 1,
    ) : LandmarkRunResult
    data object NoFace : LandmarkRunResult
    data class Error(val reason: String) : LandmarkRunResult
}

/**
 * Runs the official face_landmarker.task model on ONE upright bitmap (RunningMode.IMAGE).
 * The bitmap must already have its EXIF orientation applied (see OrientedImageLoader).
 * Output landmarks are normalized to that same bitmap. Confidence thresholds are the library
 * defaults (NOT tuned; M3 will decide). numFaces = 1, so a second face is silently ignored here.
 */
class FaceLandmarkerRunner(private val appContext: Context) : AutoCloseable {
    private var landmarker: FaceLandmarker? = null

    @Synchronized
    fun detect(bitmap: Bitmap): LandmarkRunResult {
        val engine = try {
            landmarker ?: create().also { landmarker = it }
        } catch (e: Exception) {
            return LandmarkRunResult.Error("Yüz modeli yüklenemedi (assets/$MODEL_ASSET_PATH var mı?): ${e.message}")
        }
        // MPImage.close() releases its wrapped bitmap storage. Keep the loader's bitmap alive for
        // the verification overlay by giving MediaPipe a separate copy.
        val inferenceBitmap = try {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
                ?: return LandmarkRunResult.Error("Fotoğraf MediaPipe için kopyalanamadı.")
        } catch (e: Exception) {
            return LandmarkRunResult.Error("Fotoğraf MediaPipe için kopyalanamadı: ${e.message}")
        }
        val mpImage = try {
            BitmapImageBuilder(inferenceBitmap).build() // requires ARGB_8888; the loader decodes as such
        } catch (e: Exception) {
            if (!inferenceBitmap.isRecycled) inferenceBitmap.recycle()
            return LandmarkRunResult.Error("Fotoğraf MediaPipe girdisine çevrilemedi: ${e.message}")
        }
        return try {
            val result = engine.detect(mpImage)
            val faces = result.faceLandmarks()
            if (faces.isEmpty()) {
                LandmarkRunResult.NoFace
            } else {
                val matrix = result.facialTransformationMatrixes().orElse(null)?.firstOrNull()?.toList()
                LandmarkRunResult.Success(
                    landmarks = faces[0].map { p: MpLandmark -> NormalizedLandmark(p.x(), p.y()) },
                    facialTransformationMatrix = matrix,
                    faceCount = faces.size,
                )
            }
        } catch (e: Exception) {
            LandmarkRunResult.Error("Yüz tespiti çalışmadı: ${e.message}")
        } finally {
            mpImage.close()
            if (!inferenceBitmap.isRecycled) inferenceBitmap.recycle()
        }
    }

    private fun create(): FaceLandmarker {
        val base = BaseOptions.builder().setModelAssetPath(MODEL_ASSET_PATH).build()
        val options = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.IMAGE)
            .setNumFaces(1)
            .setOutputFacialTransformationMatrixes(true)
            .build()
        return FaceLandmarker.createFromOptions(appContext, options)
    }

    @Synchronized
    override fun close() {
        landmarker?.close()
        landmarker = null
    }

    private companion object {
        const val MODEL_ASSET_PATH = "face_landmarker.task"
    }
}
