package com.pupilla.pupillaodev.ui.calibration

import com.pupilla.pupillaodev.Config
import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import kotlin.math.hypot

/** A visible guide line whose endpoints remain in the oriented photo's image-pixel space. */
data class FrameGuideLine(val start: ImagePoint, val end: ImagePoint) {
    init {
        require(start.imageSpace === end.imageSpace) { "Guide line endpoints must use one image space." }
        require(start != end) { "Guide line endpoints must differ." }
    }
}

data class FrameGuidePair(
    val rightTemple: FrameGuideLine,
    val leftTemple: FrameGuideLine,
    val rightTempleAnchor: ImagePoint,
    val leftTempleAnchor: ImagePoint,
    val rightBottom: FrameGuideLine,
    val leftBottom: FrameGuideLine,
)

/** Website-inspired initial overlays. They are editable suggestions, never frame detection. */
object FrameGuideGeometry {
    /**
     * Estimate guide positions from the real iris centers, measured mean iris diameter, and the
     * user's actual lens/bridge dimensions. The basis follows the eye axis, so camera roll does
     * not turn the horizontal lower guides into image-horizontal lines.
     */
    fun fromMeasurements(
        rightIris: ImagePoint,
        leftIris: ImagePoint,
        lensWidthMm: Double,
        bridgeWidthMm: Double,
        meanIrisDiameterPx: Double,
    ): FrameGuidePair? {
        val space = rightIris.imageSpace
        if (leftIris.imageSpace !== space || !rightIris.isInsideImage || !leftIris.isInsideImage) return null
        if (!lensWidthMm.isFinite() || lensWidthMm <= 0.0 ||
            !bridgeWidthMm.isFinite() || bridgeWidthMm <= 0.0 ||
            !meanIrisDiameterPx.isFinite() || meanIrisDiameterPx <= 0.0
        ) return null

        val eyeDx = leftIris.xPx - rightIris.xPx
        val eyeDy = leftIris.yPx - rightIris.yPx
        val eyeDistancePx = hypot(eyeDx, eyeDy)
        if (!eyeDistancePx.isFinite() || eyeDistancePx <= 0.0) return null
        val ux = eyeDx / eyeDistancePx
        val uy = eyeDy / eyeDistancePx
        // Image y grows downward; this normal points toward the lower rim for an upright face.
        val nx = -uy
        val ny = ux
        val centerX = (rightIris.xPx + leftIris.xPx) / 2.0
        val centerY = (rightIris.yPx + leftIris.yPx) / 2.0
        val pxPerMm = meanIrisDiameterPx / Config.IRIS_REFERENCE_DIAMETER_MM
        val outerOffsetPx = (lensWidthMm + bridgeWidthMm / 2.0) * pxPerMm
        val bottomOffsetPx = (Config.FRAME_GUIDE_BOTTOM_OFFSET_LENS_RATIO * lensWidthMm +
            Config.FRAME_GUIDE_BOTTOM_OFFSET_MM) * pxPerMm
        val innerOffsetPx = Config.FRAME_GUIDE_BOTTOM_INNER_GAP_MM * pxPerMm

        val rightOuterX = centerX - outerOffsetPx * ux
        val rightOuterY = centerY - outerOffsetPx * uy
        val leftOuterX = centerX + outerOffsetPx * ux
        val leftOuterY = centerY + outerOffsetPx * uy

        fun line(a: ImagePoint, b: ImagePoint): FrameGuideLine? {
            if (!a.isInsideImage || !b.isInsideImage || a == b) return null
            return FrameGuideLine(a, b)
        }
        fun point(x: Double, y: Double) = ImagePoint(x, y, space)

        val rightAnchor = point(rightOuterX, rightOuterY)
        val leftAnchor = point(leftOuterX, leftOuterY)
        val rightTemple = templeLine(rightIris, leftIris, rightAnchor, meanIrisDiameterPx) ?: return null
        val leftTemple = templeLine(rightIris, leftIris, leftAnchor, meanIrisDiameterPx) ?: return null

        fun lowerLine(sign: Double, outerX: Double, outerY: Double): FrameGuideLine? {
            val inner = point(centerX + sign * innerOffsetPx * ux + bottomOffsetPx * nx,
                centerY + sign * innerOffsetPx * uy + bottomOffsetPx * ny)
            val outer = point(outerX + bottomOffsetPx * nx, outerY + bottomOffsetPx * ny)
            return line(inner, outer)
        }
        val rightBottom = lowerLine(-1.0, rightOuterX, rightOuterY) ?: return null
        val leftBottom = lowerLine(1.0, leftOuterX, leftOuterY) ?: return null
        return FrameGuidePair(
            rightTemple, leftTemple,
            rightAnchor, leftAnchor,
            rightBottom, leftBottom,
        )
    }

    /** Create the first-step side guide at a user-adjustable temple anchor. */
    fun templeLine(
        rightIris: ImagePoint,
        leftIris: ImagePoint,
        anchor: ImagePoint,
        meanIrisDiameterPx: Double,
    ): FrameGuideLine? {
        if (rightIris.imageSpace !== leftIris.imageSpace || anchor.imageSpace !== rightIris.imageSpace ||
            !rightIris.isInsideImage || !leftIris.isInsideImage || !anchor.isInsideImage ||
            !meanIrisDiameterPx.isFinite() || meanIrisDiameterPx <= 0.0
        ) return null
        val dx = leftIris.xPx - rightIris.xPx
        val dy = leftIris.yPx - rightIris.yPx
        val distance = hypot(dx, dy)
        if (!distance.isFinite() || distance <= 0.0) return null
        val nx = -dy / distance
        val ny = dx / distance
        val pxPerMm = meanIrisDiameterPx / Config.IRIS_REFERENCE_DIAMETER_MM
        val requestedTop = Config.FRAME_GUIDE_TEMPLE_TOP_MM * pxPerMm
        val requestedBottom = Config.FRAME_GUIDE_TEMPLE_BOTTOM_MM * pxPerMm
        val spanTop = minOf(requestedTop, maxRayDistancePx(anchor, -nx, -ny))
        val spanBottom = minOf(requestedBottom, maxRayDistancePx(anchor, nx, ny))
        if (spanTop + spanBottom <= 0.0) return null
        val start = ImagePoint(anchor.xPx - nx * spanTop, anchor.yPx - ny * spanTop, anchor.imageSpace)
        val end = ImagePoint(anchor.xPx + nx * spanBottom, anchor.yPx + ny * spanBottom, anchor.imageSpace)
        if (!start.isInsideImage || !end.isInsideImage || start == end) return null
        return FrameGuideLine(start, end)
    }

    private fun maxRayDistancePx(point: ImagePoint, dx: Double, dy: Double): Double {
        val space = point.imageSpace
        val xLimit = when {
            dx > 0.0 -> (space.width - point.xPx) / dx
            dx < 0.0 -> point.xPx / -dx
            else -> Double.POSITIVE_INFINITY
        }
        val yLimit = when {
            dy > 0.0 -> (space.height - point.yPx) / dy
            dy < 0.0 -> point.yPx / -dy
            else -> Double.POSITIVE_INFINITY
        }
        return minOf(xLimit, yLimit).coerceAtLeast(0.0)
    }

    /** Lower guide endpoints follow the two editable outer-side anchors. */
    fun bottomLinesFromAnchors(
        rightIris: ImagePoint,
        leftIris: ImagePoint,
        rightAnchor: ImagePoint,
        leftAnchor: ImagePoint,
        lensWidthMm: Double,
        meanIrisDiameterPx: Double,
    ): Pair<FrameGuideLine, FrameGuideLine>? {
        val space = rightIris.imageSpace
        if (leftIris.imageSpace !== space || rightAnchor.imageSpace !== space || leftAnchor.imageSpace !== space ||
            !rightIris.isInsideImage || !leftIris.isInsideImage ||
            !rightAnchor.isInsideImage || !leftAnchor.isInsideImage ||
            !lensWidthMm.isFinite() || lensWidthMm <= 0.0 ||
            !meanIrisDiameterPx.isFinite() || meanIrisDiameterPx <= 0.0
        ) return null
        val dx = leftIris.xPx - rightIris.xPx
        val dy = leftIris.yPx - rightIris.yPx
        val eyeDistance = hypot(dx, dy)
        if (!eyeDistance.isFinite() || eyeDistance <= 0.0) return null
        val ux = dx / eyeDistance
        val uy = dy / eyeDistance
        val nx = -uy
        val ny = ux
        val centerX = (rightIris.xPx + leftIris.xPx) / 2.0
        val centerY = (rightIris.yPx + leftIris.yPx) / 2.0
        val offsetPx = (Config.FRAME_GUIDE_BOTTOM_OFFSET_LENS_RATIO * lensWidthMm +
            Config.FRAME_GUIDE_BOTTOM_OFFSET_MM) * meanIrisDiameterPx / Config.IRIS_REFERENCE_DIAMETER_MM
        val innerGapPx = Config.FRAME_GUIDE_BOTTOM_INNER_GAP_MM * meanIrisDiameterPx / Config.IRIS_REFERENCE_DIAMETER_MM
        val rightStart = ImagePoint(centerX - innerGapPx * ux + offsetPx * nx,
            centerY - innerGapPx * uy + offsetPx * ny, space)
        val rightEnd = ImagePoint(rightAnchor.xPx + offsetPx * nx, rightAnchor.yPx + offsetPx * ny, space)
        val leftStart = ImagePoint(centerX + innerGapPx * ux + offsetPx * nx,
            centerY + innerGapPx * uy + offsetPx * ny, space)
        val leftEnd = ImagePoint(leftAnchor.xPx + offsetPx * nx, leftAnchor.yPx + offsetPx * ny, space)
        if (listOf(rightStart, rightEnd, leftStart, leftEnd).any { !it.isInsideImage } ||
            rightStart == rightEnd || leftStart == leftEnd
        ) return null
        return FrameGuideLine(rightStart, rightEnd) to FrameGuideLine(leftStart, leftEnd)
    }

    /** Translate an editable line without changing its angle or length; reject off-image moves. */
    fun translate(line: FrameGuideLine, dxPx: Double, dyPx: Double): FrameGuideLine? {
        if (!dxPx.isFinite() || !dyPx.isFinite()) return null
        val space: ImageSpace = line.start.imageSpace
        val start = ImagePoint(line.start.xPx + dxPx, line.start.yPx + dyPx, space)
        val end = ImagePoint(line.end.xPx + dxPx, line.end.yPx + dyPx, space)
        if (!start.isInsideImage || !end.isInsideImage) return null
        return FrameGuideLine(start, end)
    }
}
