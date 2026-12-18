package com.pupilla.pupillaodev.ui.calibration

import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ViewToImageTransformTest {
    // 4000x3000 image in a 1000x1000 view: fitScale = min(0.25, 0.3333) = 0.25,
    // drawn 1000x750 with 125 px letterbox bars above and below.
    private val space = ImageSpace(4000, 3000)
    private fun fit() = ViewToImageTransform(space, 1000.0, 1000.0)
    private fun view(x: Double, y: Double) = ViewPoint(x, y)

    private fun assertView(expectedX: Double, expectedY: Double, actual: ViewPoint) {
        assertEquals(expectedX, actual.xPx, 1e-9)
        assertEquals(expectedY, actual.yPx, 1e-9)
    }

    private fun assertImage(expectedX: Double, expectedY: Double, actual: ImagePoint?) {
        assertNotNull(actual)
        assertEquals(expectedX, actual!!.xPx, 1e-9)
        assertEquals(expectedY, actual.yPx, 1e-9)
    }

    @Test fun fitLayoutIsLetterboxedAndCentred() {
        val t = fit()
        assertEquals(0.25, t.fitScale, 1e-12)
        assertView(0.0, 125.0, t.imageToView(0.0, 0.0))
        assertView(1000.0, 875.0, t.imageToView(4000.0, 3000.0))
        assertImage(2000.0, 1500.0, t.viewToImage(view(500.0, 500.0)))
        assertImage(0.0, 0.0, t.viewToImage(view(0.0, 125.0)))
        assertImage(4000.0, 3000.0, t.viewToImage(view(1000.0, 875.0)))
    }

    @Test fun touchesInTheLetterboxBarsAreOutsideTheImage() {
        val t = fit()
        assertNull(t.viewToImage(view(500.0, 100.0)))
        assertNull(t.viewToImage(view(500.0, 900.0)))
    }

    @Test fun zoomAndPanAnalyticValues() {
        // scale = 0.25 * 2 = 0.5; view = (500, 500) + (-300, 50) + 0.5 * (image - (2000, 1500))
        val t = ViewToImageTransform(space, 1000.0, 1000.0, ViewportState(2.0, -300.0, 50.0))
        assertEquals(0.5, t.scale, 1e-12)
        assertView(200.0, 550.0, t.imageToView(2000.0, 1500.0))
        assertView(-800.0, -200.0, t.imageToView(0.0, 0.0))
        assertImage(2000.0, 1500.0, t.viewToImage(view(200.0, 550.0)))
        // x = 2000 + (700 - 500 + 300) / 0.5 = 3000; y = 1500 + (800 - 500 - 50) / 0.5 = 2000
        assertImage(3000.0, 2000.0, t.viewToImage(view(700.0, 800.0)))
    }

    @Test fun portraitImageInPortraitView() {
        val portrait = ImageSpace(3000, 4000)
        val t = ViewToImageTransform(portrait, 1080.0, 1800.0)
        assertEquals(0.36, t.fitScale, 1e-12) // min(1080/3000, 1800/4000)
        assertView(0.0, 180.0, t.imageToView(0.0, 0.0)) // 1080 x 1440 drawn, 180 px bars
        assertImage(1500.0, 2000.0, t.viewToImage(view(540.0, 900.0)))
    }

    @Test fun storedPointRedrawsAtTheSameImageLocationAcrossZoomPanAndViewSizes() {
        val point = ImagePoint(1234.5, 987.25, space)
        val viewports = listOf(
            ViewportState.FIT,
            ViewportState(1.0, 0.0, 0.0),
            ViewportState(3.0, -420.0, 150.0),
            ViewportState(8.0, 1800.0, -900.0),
        )
        val sizes = listOf(1000.0 to 1000.0, 1080.0 to 1800.0, 2400.0 to 1080.0)
        for ((w, h) in sizes) for (vp in viewports) {
            val t = ViewToImageTransform(space, w, h, vp)
            val back = t.viewToImage(t.imageToView(point))
            assertImage(point.xPx, point.yPx, back)
            assertEquals(true, back!!.imageSpace === space)
        }
    }

    @Test fun sameViewTouchAtDifferentZoomsMarksTheSameImageCornerWhenAligned() {
        // A known image point (3000, 2000) is brought under the same finger position at two zoom levels.
        val target = ImagePoint(3000.0, 2000.0, space)
        for (zoom in listOf(1.0, 2.0, 5.0)) {
            val base = ViewToImageTransform(space, 1000.0, 1000.0, ViewportState(zoom, 0.0, 0.0))
            val at = base.imageToView(target)
            // Shift pan so the target lands exactly at view (640, 360), then tap there.
            val shifted = ViewToImageTransform(
                space, 1000.0, 1000.0,
                ViewportState(zoom, 640.0 - at.xPx, 360.0 - at.yPx),
            )
            assertImage(3000.0, 2000.0, shifted.viewToImage(view(640.0, 360.0)))
        }
    }

    @Test fun pinchKeepsTheImagePointUnderTheFocalPointFixed() {
        val t = fit()
        val focal = view(700.0, 400.0)
        val p = t.viewToImage(focal)!!
        assertImage(2800.0, 1100.0, p)
        for (factor in listOf(2.0, 100.0)) { // 100 is clamped to maxZoom 8
            val next = t.afterGesture(focal, view(0.0, 0.0), factor, 1.0, 8.0)
            val t2 = ViewToImageTransform(space, 1000.0, 1000.0, next)
            assertView(700.0, 400.0, t2.imageToView(p))
        }
        assertEquals(2.0, t.afterGesture(focal, view(0.0, 0.0), 2.0, 1.0, 8.0).zoom, 1e-12)
        assertEquals(8.0, t.afterGesture(focal, view(0.0, 0.0), 100.0, 1.0, 8.0).zoom, 1e-12)
    }

    @Test fun zoomCannotGoBelowMinimum() {
        val next = fit().afterGesture(view(500.0, 500.0), view(0.0, 0.0), 0.1, 1.0, 8.0)
        assertEquals(ViewportState.FIT, next)
    }

    @Test fun panIsClampedToTheImageEdges() {
        // At fit the image already fills the width and is shorter than the view: no pan allowed.
        assertEquals(ViewportState.FIT, fit().afterGesture(view(0.0, 0.0), view(100.0, 100.0), 1.0, 1.0, 8.0))
        // Zoom 2: scaled image 2000 x 1500 in a 1000 x 1000 view -> max pan (500, 250).
        val zoomed = ViewToImageTransform(space, 1000.0, 1000.0, ViewportState(2.0, 0.0, 0.0))
        val far = zoomed.afterGesture(view(0.0, 0.0), view(10000.0, -10000.0), 1.0, 1.0, 8.0)
        assertEquals(500.0, far.panXPx, 1e-9)
        assertEquals(-250.0, far.panYPx, 1e-9)
    }

    @Test fun invalidGestureFactorIsIgnored() {
        val zoomed = ViewToImageTransform(space, 1000.0, 1000.0, ViewportState(2.0, 10.0, 5.0))
        val next = zoomed.afterGesture(view(500.0, 500.0), view(0.0, 0.0), Double.NaN, 1.0, 8.0)
        assertEquals(2.0, next.zoom, 1e-12)
        assertEquals(10.0, next.panXPx, 1e-9)
        assertEquals(5.0, next.panYPx, 1e-9)
    }

    @Test fun pointOfAnotherImageIsRejected() {
        val foreign = ImagePoint(10.0, 10.0, ImageSpace(4000, 3000))
        assertThrows(IllegalArgumentException::class.java) { fit().imageToView(foreign) }
    }

    @Test fun invalidInputsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { ViewToImageTransform(space, 0.0, 100.0) }
        assertThrows(IllegalArgumentException::class.java) { ViewportState(0.0, 0.0, 0.0) }
        assertThrows(IllegalArgumentException::class.java) { ViewportState(1.0, Double.NaN, 0.0) }
    }

    @Test fun framePointPickedAfterPinchZoomAndPanStoresIdenticalImagePoint() {
        val rimPoint = ImagePoint(1650.25, 1980.75, space)
        val viewW = 1080.0
        val viewH = 1920.0
        val initial = ViewToImageTransform(space, viewW, viewH, ViewportState.FIT)

        val zoomPanStates = listOf(
            initial.viewport,
            initial.afterGesture(view(540.0, 960.0), view(120.0, -80.0), 2.5, 1.0, 8.0),
            initial.afterGesture(view(320.0, 1100.0), view(-210.0, 145.0), 5.2, 1.0, 8.0),
        )

        val storedPoints = zoomPanStates.map { vp ->
            val t = ViewToImageTransform(space, viewW, viewH, vp)
            val tappedViewPos = t.imageToView(rimPoint)
            t.viewToImage(tappedViewPos)!!
        }

        storedPoints.forEach { picked ->
            assertImage(rimPoint.xPx, rimPoint.yPx, picked)
            assertEquals(true, picked.imageSpace === space)
        }
    }
}
