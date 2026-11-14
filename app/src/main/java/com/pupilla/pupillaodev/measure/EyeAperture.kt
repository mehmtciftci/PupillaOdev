package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.vision.ImageSpace
import com.pupilla.pupillaodev.vision.LandmarkMapper
import com.pupilla.pupillaodev.vision.NormalizedLandmark
import kotlin.math.hypot

/**
 * Eyelid aperture ratio = |upper-lower eyelid| / |eye corner-corner|, in PIXELS (x*width, y*height).
 * Groups are named A/B on purpose: they carry NO subject right/left meaning.
 * Indices come from common FaceMesh usage and are UNVERIFIED in this repo.
 */
object EyeAperture {
    const val EYE_A_CORNER_1 = 33
    const val EYE_A_CORNER_2 = 133
    const val EYE_A_UPPER = 159
    const val EYE_A_LOWER = 145
    const val EYE_B_CORNER_1 = 362
    const val EYE_B_CORNER_2 = 263
    const val EYE_B_UPPER = 386
    const val EYE_B_LOWER = 374

    /** Smaller of the two eyes' ratios; null if landmarks are missing/non-finite/degenerate. */
    fun minApertureRatio(landmarks: List<NormalizedLandmark>, imageSpace: ImageSpace): Double? {
        val a = ratio(landmarks, imageSpace, EYE_A_CORNER_1, EYE_A_CORNER_2, EYE_A_UPPER, EYE_A_LOWER) ?: return null
        val b = ratio(landmarks, imageSpace, EYE_B_CORNER_1, EYE_B_CORNER_2, EYE_B_UPPER, EYE_B_LOWER) ?: return null
        return minOf(a, b)
    }

    private fun ratio(
        landmarks: List<NormalizedLandmark>, space: ImageSpace, c1: Int, c2: Int, up: Int, lo: Int,
    ): Double? {
        if (landmarks.size <= maxOf(c1, c2, up, lo)) return null
        if (listOf(c1, c2, up, lo).any { !landmarks[it].x.isFinite() || !landmarks[it].y.isFinite() }) return null
        val p = { i: Int -> LandmarkMapper.toImagePoint(landmarks[i], space) }
        fun dist(i: Int, j: Int) = hypot(p(i).xPx - p(j).xPx, p(i).yPx - p(j).yPx)
        val width = dist(c1, c2)
        if (width <= 0.0) return null
        return dist(up, lo) / width
    }
}
