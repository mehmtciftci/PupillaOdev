package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.vision.ImageSpace
import com.pupilla.pupillaodev.vision.NormalizedLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EyeApertureTest {
    private fun landmarks(bGap: Float): MutableList<NormalizedLandmark> {
        val l = MutableList(478) { NormalizedLandmark(0f, 0f) }
        l[EyeAperture.EYE_A_CORNER_1] = NormalizedLandmark(0.30f, 0.50f)
        l[EyeAperture.EYE_A_CORNER_2] = NormalizedLandmark(0.40f, 0.50f)
        l[EyeAperture.EYE_A_UPPER] = NormalizedLandmark(0.35f, 0.48f)
        l[EyeAperture.EYE_A_LOWER] = NormalizedLandmark(0.35f, 0.52f)
        l[EyeAperture.EYE_B_CORNER_1] = NormalizedLandmark(0.60f, 0.50f)
        l[EyeAperture.EYE_B_CORNER_2] = NormalizedLandmark(0.70f, 0.50f)
        l[EyeAperture.EYE_B_UPPER] = NormalizedLandmark(0.65f, 0.50f - bGap / 2)
        l[EyeAperture.EYE_B_LOWER] = NormalizedLandmark(0.65f, 0.50f + bGap / 2)
        return l
    }

    @Test
    fun ratioUsesPixelsWithXTimesWidthAndYTimesHeight() {
        // 1000x500: A width = 0.10*1000 = 100 px, gap = 0.04*500 = 20 px -> 0.2; B gap 0.08*500 = 40 px -> 0.4.
        val r = EyeAperture.minApertureRatio(landmarks(bGap = 0.08f), ImageSpace(1000, 500))!!
        assertEquals(0.2, r, 1e-4)
    }

    @Test
    fun minPicksTheMoreClosedEye() {
        val r = EyeAperture.minApertureRatio(landmarks(bGap = 0.02f), ImageSpace(1000, 500))!! // B: 10/100
        assertEquals(0.1, r, 1e-4)
    }

    @Test
    fun missingLandmarksOrZeroWidthGiveNull() {
        assertNull(EyeAperture.minApertureRatio(List(100) { NormalizedLandmark(0f, 0f) }, ImageSpace(1000, 500)))
        assertNull(EyeAperture.minApertureRatio(List(478) { NormalizedLandmark(0.5f, 0.5f) }, ImageSpace(1000, 500)))
    }
}
