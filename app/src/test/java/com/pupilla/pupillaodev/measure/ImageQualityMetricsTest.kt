package com.pupilla.pupillaodev.measure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageQualityMetricsTest {
    @Test
    fun meanLumaOfKnownPixels() {
        val img = LumaImage(2, 2, floatArrayOf(0f, 100f, 200f, 100f))
        assertEquals(100.0, ImageQualityMetrics.meanLuma(img), 1e-9)
    }

    @Test
    fun lumaOfArgbUsesBt601Weights() {
        assertEquals(255.0, ImageQualityMetrics.lumaOfArgb(0xFFFFFFFF.toInt()).toDouble(), 1e-3)
        assertEquals(0.299 * 255, ImageQualityMetrics.lumaOfArgb(0xFFFF0000.toInt()).toDouble(), 1e-3)
        assertEquals(0.0, ImageQualityMetrics.lumaOfArgb(0xFF000000.toInt()).toDouble(), 0.0)
    }

    @Test
    fun uniformImageHasZeroLaplacianVariance() {
        val img = LumaImage(5, 5, FloatArray(25) { 77f })
        assertEquals(0.0, ImageQualityMetrics.laplacianVariance(img)!!, 1e-12)
    }

    @Test
    fun laplacianVarianceMatchesHandComputation() {
        // 4x3, only (x=1,y=1)=10. Interior pixels: (1,1) -> -40, (2,1) -> +10. Mean -15, population var 625.
        val luma = FloatArray(12)
        luma[1 * 4 + 1] = 10f
        assertEquals(625.0, ImageQualityMetrics.laplacianVariance(LumaImage(4, 3, luma))!!, 1e-9)
    }

    @Test
    fun tooSmallImageHasNoLaplacianVariance() {
        assertNull(ImageQualityMetrics.laplacianVariance(LumaImage(2, 2, FloatArray(4))))
    }
}
