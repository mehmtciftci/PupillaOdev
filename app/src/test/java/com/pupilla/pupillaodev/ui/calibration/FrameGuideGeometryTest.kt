package com.pupilla.pupillaodev.ui.calibration

import com.pupilla.pupillaodev.Config
import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import kotlin.math.hypot

class FrameGuideGeometryTest {
    private val space = ImageSpace(2000, 1600)
    private fun point(x: Double, y: Double) = ImagePoint(x, y, space)

    @Test fun actualEyeAndFrameDimensionsPlaceSiteStyleTempleAndBottomGuides() {
        val pair = FrameGuideGeometry.fromMeasurements(
            rightIris = point(700.0, 800.0),
            leftIris = point(1300.0, 800.0),
            lensWidthMm = 50.0,
            bridgeWidthMm = 20.0,
            meanIrisDiameterPx = 23.4,
        )
        assertNotNull(pair)
        pair!!
        // 23.4 px / 11.7 mm = 2 px/mm. Outer sides = (50 + 20/2) mm from eye midpoint.
        assertEquals(880.0, pair.rightTempleAnchor.xPx, 1e-9)
        assertEquals(1120.0, pair.leftTempleAnchor.xPx, 1e-9)
        // Website-style vertical guide extends 26 mm upward and 5 mm downward at 2 px/mm.
        assertEquals(748.0, pair.rightTemple.start.yPx, 1e-9)
        assertEquals(810.0, pair.rightTemple.end.yPx, 1e-9)
        // Lower starter offset = (0.4 * 50 + 3) mm * 2 px/mm = 46 px.
        assertEquals(846.0, pair.rightBottom.start.yPx, 1e-9)
        assertEquals(846.0, pair.rightBottom.end.yPx, 1e-9)
        assertEquals(846.0, pair.leftBottom.start.yPx, 1e-9)
        assertEquals(846.0, pair.leftBottom.end.yPx, 1e-9)
        assertSame(space, pair.rightBottom.start.imageSpace)
    }

    @Test fun rolledEyeAxisRotatesVerticalAndBottomGuideLinesTogether() {
        val pair = FrameGuideGeometry.fromMeasurements(
            rightIris = point(700.0, 700.0), leftIris = point(1300.0, 900.0),
            lensWidthMm = 48.0, bridgeWidthMm = 18.0, meanIrisDiameterPx = 23.4,
        )
        assertNotNull(pair)
        pair!!
        val sideDx = pair.rightTemple.end.xPx - pair.rightTemple.start.xPx
        val sideDy = pair.rightTemple.end.yPx - pair.rightTemple.start.yPx
        val lowerDx = pair.rightBottom.end.xPx - pair.rightBottom.start.xPx
        val lowerDy = pair.rightBottom.end.yPx - pair.rightBottom.start.yPx
        assertEquals(0.0, sideDx * lowerDx + sideDy * lowerDy, 1e-8)
        val lineOffsetPx = hypot(lowerDx, lowerDy)
        val expectedSpanPx = (48.0 + 18.0 / 2.0) * (23.4 / Config.IRIS_REFERENCE_DIAMETER_MM) -
            Config.FRAME_GUIDE_BOTTOM_INNER_GAP_MM * (23.4 / Config.IRIS_REFERENCE_DIAMETER_MM)
        assertEquals(expectedSpanPx, lineOffsetPx, 1e-8)
    }

    @Test fun lowerGuideOuterEndFollowsUserAdjustedTempleAnchor() {
        val right = point(700.0, 800.0)
        val left = point(1300.0, 800.0)
        val initial = FrameGuideGeometry.fromMeasurements(right, left, 50.0, 20.0, 23.4)!!
        val adjustedAnchor = point(initial.rightTempleAnchor.xPx - 15.0, initial.rightTempleAnchor.yPx)
        val adjustedLines = FrameGuideGeometry.bottomLinesFromAnchors(
            right, left, adjustedAnchor, initial.leftTempleAnchor, 50.0, 23.4,
        )
        assertNotNull(adjustedLines)
        assertEquals(15.0, initial.rightBottom.end.xPx - adjustedLines!!.first.end.xPx, 1e-9)
        assertEquals(initial.rightBottom.start.xPx, adjustedLines.first.start.xPx, 1e-9)
    }

    @Test fun invalidDimensionsImageSpacesAndUnusableIrisCentersAreRejected() {
        val right = point(700.0, 800.0)
        val left = point(1300.0, 800.0)
        assertNull(FrameGuideGeometry.fromMeasurements(right, left, 0.0, 20.0, 23.4))
        assertNull(FrameGuideGeometry.fromMeasurements(right, left, 50.0, Double.NaN, 23.4))
        assertNull(FrameGuideGeometry.fromMeasurements(right, left, 50.0, 20.0, 0.0))
        assertNull(FrameGuideGeometry.fromMeasurements(right, ImagePoint(1300.0, 800.0, ImageSpace(2000, 1600)), 50.0, 20.0, 23.4))
        assertNull(FrameGuideGeometry.fromMeasurements(right, right, 50.0, 20.0, 23.4))
    }

    @Test fun translatingEditedLinePreservesImageCoordinatesAndRejectsOffPhotoMove() {
        val pair = FrameGuideGeometry.fromMeasurements(point(700.0, 800.0), point(1300.0, 800.0), 50.0, 20.0, 23.4)!!
        val moved = FrameGuideGeometry.translate(pair.rightBottom, 10.0, -25.0)
        assertNotNull(moved)
        assertEquals(pair.rightBottom.start.xPx + 10.0, moved!!.start.xPx, 0.0)
        assertEquals(pair.rightBottom.start.yPx - 25.0, moved.start.yPx, 0.0)
        assertNull(FrameGuideGeometry.translate(pair.rightBottom, -1000.0, 0.0))
    }
}
