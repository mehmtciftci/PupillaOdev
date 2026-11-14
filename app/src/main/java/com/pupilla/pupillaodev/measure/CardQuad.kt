package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.Config
import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * The four corners of a card in one image, in clockwise order on screen: top-left, top-right, bottom-right,
 * bottom-left. "Top"/"bottom" are the two LONG (85.60 mm) edges; left/right are the short (53.98 mm) edges.
 */
data class CardQuad(
    val topLeft: ImagePoint,
    val topRight: ImagePoint,
    val bottomRight: ImagePoint,
    val bottomLeft: ImagePoint,
) {
    init {
        require(corners.all { it.imageSpace === topLeft.imageSpace }) { "Corners must share one image space." }
    }

    val imageSpace: ImageSpace get() = topLeft.imageSpace
    val corners: List<ImagePoint> get() = listOf(topLeft, topRight, bottomRight, bottomLeft)

    /** Copy with corner [index] (0 = top-left, clockwise) replaced. */
    fun withCorner(index: Int, point: ImagePoint): CardQuad = when (index) {
        0 -> copy(topLeft = point)
        1 -> copy(topRight = point)
        2 -> copy(bottomRight = point)
        3 -> copy(bottomLeft = point)
        else -> throw IllegalArgumentException("Corner index must be 0..3.")
    }

    /** Signed shoelace area in px² (positive for clockwise on screen). */
    fun signedAreaPx2(): Double {
        val c = corners
        var sum = 0.0
        for (i in c.indices) {
            val a = c[i]
            val b = c[(i + 1) % 4]
            sum += a.xPx * b.yPx - b.xPx * a.yPx
        }
        return sum / 2.0
    }

    /** True when all four corner turns have the same, non-zero direction. */
    fun isConvex(): Boolean {
        val c = corners
        var sign = 0
        for (i in c.indices) {
            val a = c[i]
            val b = c[(i + 1) % 4]
            val d = c[(i + 2) % 4]
            val cross = (b.xPx - a.xPx) * (d.yPx - b.yPx) - (b.yPx - a.yPx) * (d.xPx - b.xPx)
            val s = if (cross > 0.0) 1 else if (cross < 0.0) -1 else return false
            if (sign == 0) sign = s else if (s != sign) return false
        }
        return true
    }

    companion object {
        /**
         * Orders four unordered points (e.g. tapped or detected) around their centroid and rotates the result so
         * the first edge is a long side. Returns null for a wrong count, mixed images, or a non-convex/degenerate shape.
         */
        fun fromUnordered(points: List<ImagePoint>): CardQuad? {
            if (points.size != 4) return null
            val space = points[0].imageSpace
            if (points.any { it.imageSpace !== space }) return null
            val cx = points.sumOf { it.xPx } / 4.0
            val cy = points.sumOf { it.yPx } / 4.0
            var p = points.sortedBy { atan2(it.yPx - cy, it.xPx - cx) } // clockwise on screen (y down)
            fun len(a: ImagePoint, b: ImagePoint) = hypot(b.xPx - a.xPx, b.yPx - a.yPx)
            val firstPair = len(p[0], p[1]) + len(p[2], p[3])
            val secondPair = len(p[1], p[2]) + len(p[3], p[0])
            if (firstPair < secondPair) p = p.drop(1) + p.first()
            if ((p[0].yPx + p[1].yPx) > (p[2].yPx + p[3].yPx)) p = p.drop(2) + p.take(2)
            val quad = CardQuad(p[0], p[1], p[2], p[3])
            return if (quad.isConvex() && quad.signedAreaPx2() > 0.0) quad else null
        }
    }
}

/** Card calibration from the four marked or detected card corners. Pure Kotlin. */
object CardQuadCalibration {
    /**
     * Scale along the card's centre line: `mmPerPx = cardWidthMm / |midpoint(left edge) - midpoint(right edge)|`
     * (the same formula as [CardCalibration.calibrate], so perspective affects it only to second order).
     * The short centre line must then measure [cardHeightMm] within [aspectTolerance]; this independent
     * check rejects wrong corners (never silently accepts a distorted or mis-ordered quad).
     *
     * Fails with OUTSIDE_IMAGE, DEGENERATE_QUAD (non-convex or zero area) or ASPECT_MISMATCH instead of guessing.
     */
    fun calibrate(
        quad: CardQuad,
        cardWidthMm: Double = Config.ID1_CARD_WIDTH_MM,
        cardHeightMm: Double = Config.ID1_CARD_HEIGHT_MM,
        aspectTolerance: Double = Config.CARD_QUAD_ASPECT_TOLERANCE,
    ): CalibrationResult {
        require(cardHeightMm.isFinite() && cardHeightMm > 0.0) { "Card height must be finite and positive." }
        require(aspectTolerance.isFinite() && aspectTolerance >= 0.0) { "Tolerance must be finite and >= 0." }
        if (quad.corners.any { !it.isInsideImage }) {
            return CalibrationResult.Failure(CalibrationError.OUTSIDE_IMAGE)
        }
        if (!quad.isConvex() || quad.signedAreaPx2() <= 0.0) {
            return CalibrationResult.Failure(CalibrationError.DEGENERATE_QUAD)
        }
        val space = quad.imageSpace
        fun mid(a: ImagePoint, b: ImagePoint) = ImagePoint((a.xPx + b.xPx) / 2.0, (a.yPx + b.yPx) / 2.0, space)
        val midLeft = mid(quad.topLeft, quad.bottomLeft)
        val midRight = mid(quad.topRight, quad.bottomRight)
        val base = CardCalibration.calibrate(midLeft, midRight, cardWidthMm)
        if (base !is CalibrationResult.Success) return base
        val midTop = mid(quad.topLeft, quad.topRight)
        val midBottom = mid(quad.bottomLeft, quad.bottomRight)
        val heightMm = hypot(midBottom.xPx - midTop.xPx, midBottom.yPx - midTop.yPx) * base.mmPerPx
        if (!heightMm.isFinite() || abs(heightMm / cardHeightMm - 1.0) > aspectTolerance) {
            return CalibrationResult.Failure(CalibrationError.ASPECT_MISMATCH)
        }
        return base.copy(quad = quad)
    }
}
