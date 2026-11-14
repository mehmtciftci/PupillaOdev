package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class CardQuadTest {
    private val space = ImageSpace(1200, 1200)
    private fun p(x: Double, y: Double) = ImagePoint(x, y, space)

    // 10 px per mm: 856 x 539.8 px is exactly an ID-1 card.
    private fun card(x0: Double = 100.0, y0: Double = 100.0, w: Double = 856.0, h: Double = 539.8) =
        CardQuad(p(x0, y0), p(x0 + w, y0), p(x0 + w, y0 + h), p(x0, y0 + h))

    private fun success(r: CalibrationResult): CalibrationResult.Success {
        assertTrue("Expected Success but was $r", r is CalibrationResult.Success)
        return r as CalibrationResult.Success
    }

    private fun error(r: CalibrationResult): CalibrationError {
        assertTrue("Expected Failure but was $r", r is CalibrationResult.Failure)
        return (r as CalibrationResult.Failure).error
    }

    @Test fun exactCardGivesTenthMmPerPixel() {
        val q = card()
        val r = success(CardQuadCalibration.calibrate(q))
        assertEquals(0.1, r.mmPerPx, 1e-12)
        assertEquals(856.0, r.distancePx, 1e-9)
        assertSame(q, r.quad)
    }

    @Test fun rotationDoesNotChangeTheScale() {
        val a = Math.toRadians(30.0)
        val cx = 600.0
        val cy = 600.0
        fun rot(x: Double, y: Double) =
            p(cx + (x - cx) * cos(a) - (y - cy) * sin(a), cy + (x - cx) * sin(a) + (y - cy) * cos(a))
        val base = card(172.0, 330.1) // centre (600, 600)
        val q = CardQuad(rot(base.topLeft.xPx, base.topLeft.yPx), rot(base.topRight.xPx, base.topRight.yPx),
            rot(base.bottomRight.xPx, base.bottomRight.yPx), rot(base.bottomLeft.xPx, base.bottomLeft.yPx))
        assertEquals(0.1, success(CardQuadCalibration.calibrate(q)).mmPerPx, 1e-9)
    }

    @Test fun shortSideOutsideToleranceIsRejected() {
        // 539.8 -> 560 px is +3.7 % on the short side (> 3 %).
        assertEquals(CalibrationError.ASPECT_MISMATCH, error(CardQuadCalibration.calibrate(card(h = 560.0))))
        // 539.8 -> 550 px is +1.9 % (< 3 %): accepted.
        success(CardQuadCalibration.calibrate(card(h = 550.0)))
    }

    @Test fun swappedWidthAndHeightIsRejected() {
        val portrait = CardQuad(p(100.0, 100.0), p(639.8, 100.0), p(639.8, 956.0), p(100.0, 956.0))
        assertEquals(CalibrationError.ASPECT_MISMATCH, error(CardQuadCalibration.calibrate(portrait)))
    }

    @Test fun strongTrapezoidIsRejected() {
        val q = CardQuad(p(150.0, 100.0), p(906.0, 100.0), p(956.0, 640.0), p(100.0, 640.0))
        assertEquals(CalibrationError.ASPECT_MISMATCH, error(CardQuadCalibration.calibrate(q)))
    }

    @Test fun outsideAndDegenerateQuadsAreRejected() {
        assertEquals(CalibrationError.OUTSIDE_IMAGE, error(CardQuadCalibration.calibrate(card(x0 = 500.0))))
        val bowtie = CardQuad(p(100.0, 100.0), p(956.0, 100.0), p(100.0, 639.8), p(956.0, 639.8))
        assertEquals(CalibrationError.DEGENERATE_QUAD, error(CardQuadCalibration.calibrate(bowtie)))
    }

    @Test fun cornersFromDifferentImagesAreRejected() {
        val other = ImageSpace(1200, 1200)
        assertThrows(IllegalArgumentException::class.java) {
            CardQuad(p(0.0, 0.0), p(10.0, 0.0), p(10.0, 10.0), ImagePoint(0.0, 10.0, other))
        }
    }

    @Test fun fromUnorderedSortsLandscapeCorners() {
        val tl = p(100.0, 100.0); val tr = p(956.0, 100.0); val br = p(956.0, 639.8); val bl = p(100.0, 639.8)
        val q = assertNotNull(CardQuad.fromUnordered(listOf(br, tl, bl, tr)))
        assertEquals(listOf(tl, tr, br, bl), q.corners)
        assertEquals(0.1, success(CardQuadCalibration.calibrate(q)).mmPerPx, 1e-12)
    }

    @Test fun fromUnorderedMakesTheLongSidesFirstForAPortraitCard() {
        val tl = p(100.0, 100.0); val tr = p(639.8, 100.0); val br = p(639.8, 956.0); val bl = p(100.0, 956.0)
        val q = CardQuad.fromUnordered(listOf(tl, tr, br, bl))!!
        // Long (vertical) sides are now "top"/"bottom"; the clockwise order is preserved.
        assertEquals(listOf(tr, br, bl, tl), q.corners)
        assertEquals(0.1, success(CardQuadCalibration.calibrate(q)).mmPerPx, 1e-12)
    }

    @Test fun fromUnorderedRejectsBadInput() {
        assertNull(CardQuad.fromUnordered(listOf(p(0.0, 0.0), p(1.0, 0.0), p(1.0, 1.0))))
        assertNull(CardQuad.fromUnordered(listOf(p(0.0, 0.0), p(1.0, 1.0), p(2.0, 2.0), p(3.0, 3.0)))) // collinear
        val other = ImagePoint(0.0, 1.0, ImageSpace(1200, 1200))
        assertNull(CardQuad.fromUnordered(listOf(p(0.0, 0.0), p(1.0, 0.0), p(1.0, 1.0), other)))
    }

    @Test fun withCornerReplacesOnlyThatCorner() {
        val q = card()
        val moved = q.withCorner(2, p(900.0, 600.0))
        assertEquals(p(900.0, 600.0), moved.bottomRight)
        assertEquals(q.topLeft, moved.topLeft)
        assertEquals(q.bottomLeft, moved.bottomLeft)
    }

    private fun <T : Any> assertNotNull(v: T?): T {
        org.junit.Assert.assertNotNull(v)
        return v!!
    }
}
