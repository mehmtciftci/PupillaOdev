package com.pupilla.pupillaodev.vision

data class NormalizedLandmark(val x: Float, val y: Float)

enum class SubjectEye { RIGHT, LEFT }

/** Two MediaPipe iris centers, retaining index identity and one shared source image space. */
data class IrisCenters(val landmark468: ImagePoint, val landmark473: ImagePoint) {
    init {
        require(landmark468.imageSpace === landmark473.imageSpace) {
            "Iris centers must belong to the same image."
        }
    }

    /** M3 quality gate must reject these centers if either one lies outside the source image. */
    val bothInsideImage: Boolean
        get() = landmark468.isInsideImage && landmark473.isInsideImage
}

/**
 * Human-confirmed assignment of index 468 to the subject's own right or left eye.
 * It remains null until checked against a real photo using the debug overlay.
 */
object IrisEyeAssignment {
    val eyeOfIndex468: SubjectEye? = SubjectEye.RIGHT

    /**
     * [imageIsMirrored] describes the actual oriented bitmap relative to the subject. It must be
     * provided explicitly and must not be inferred from EXIF alone until the capture path is
     * verified with a real image.
     */
    fun subjectRightIris(
        centers: IrisCenters,
        eyeOf468: SubjectEye? = eyeOfIndex468,
        imageIsMirrored: Boolean
    ): ImagePoint? {
        val verifiedEye = eyeOf468 ?: return null
        val effectiveEye = if (imageIsMirrored) verifiedEye.opposite() else verifiedEye
        return if (effectiveEye == SubjectEye.RIGHT) centers.landmark468 else centers.landmark473
    }

    fun subjectLeftIris(
        centers: IrisCenters,
        eyeOf468: SubjectEye? = eyeOfIndex468,
        imageIsMirrored: Boolean
    ): ImagePoint? {
        val verifiedEye = eyeOf468 ?: return null
        val effectiveEye = if (imageIsMirrored) verifiedEye.opposite() else verifiedEye
        return if (effectiveEye == SubjectEye.LEFT) centers.landmark468 else centers.landmark473
    }

    private fun SubjectEye.opposite(): SubjectEye =
        if (this == SubjectEye.RIGHT) SubjectEye.LEFT else SubjectEye.RIGHT
}

sealed interface IrisMappingResult {
    data class Success(val centers: IrisCenters) : IrisMappingResult
    data class Failure(val reason: String) : IrisMappingResult
}

/** Converts MediaPipe normalized coordinates to the exact oriented image's pixel space. */
object LandmarkMapper {
    /**
     * Multiplies normalized x by image width and y by image height. Coordinates slightly outside
     * [0, 1] are retained instead of clamped; [ImagePoint.isInsideImage] reports whether they fit.
     */
    fun toImagePoint(landmark: NormalizedLandmark, imageSpace: ImageSpace): ImagePoint {
        require(landmark.x.isFinite() && landmark.y.isFinite()) {
            "Landmark coordinates must be finite."
        }
        return ImagePoint(
            xPx = landmark.x.toDouble() * imageSpace.width,
            yPx = landmark.y.toDouble() * imageSpace.height,
            imageSpace = imageSpace
        )
    }

    fun irisCenters(landmarks: List<NormalizedLandmark>, imageSpace: ImageSpace): IrisMappingResult {
        val requiredCount = IRIS_CENTER_473 + 1
        if (landmarks.size < requiredCount) {
            return IrisMappingResult.Failure(
                "İris noktaları yok: ${landmarks.size} landmark geldi, en az $requiredCount gerekir."
            )
        }
        val raw468 = landmarks[IRIS_CENTER_468]
        val raw473 = landmarks[IRIS_CENTER_473]
        if (!raw468.x.isFinite() || !raw468.y.isFinite() || !raw473.x.isFinite() || !raw473.y.isFinite()) {
            return IrisMappingResult.Failure("İris landmark koordinatı geçersiz.")
        }
        return IrisMappingResult.Success(
            IrisCenters(toImagePoint(raw468, imageSpace), toImagePoint(raw473, imageSpace))
        )
    }

    const val IRIS_CENTER_468 = 468
    const val IRIS_CENTER_473 = 473
}
