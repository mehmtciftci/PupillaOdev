package com.pupilla.pupillaodev.vision

import com.pupilla.pupillaodev.Config
import com.pupilla.pupillaodev.measure.CardQuad
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** 8-bit luminance image, row-major. Continuous coordinates match [ImagePoint]: pixel i spans i..i+1, centre i+0.5. */
class LuminanceImage(val width: Int, val height: Int, private val data: ByteArray) {
    init {
        require(width > 0 && height > 0 && data.size == width * height) { "Luminance size mismatch." }
    }

    private fun px(x: Int, y: Int): Int = data[y.coerceIn(0, height - 1) * width + x.coerceIn(0, width - 1)].toInt() and 0xFF

    /** Bilinear luminance at a continuous coordinate (edge-clamped). */
    fun sample(xPx: Double, yPx: Double): Double {
        val fx = xPx - 0.5
        val fy = yPx - 0.5
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val tx = fx - x0
        val ty = fy - y0
        val top = px(x0, y0) * (1 - tx) + px(x0 + 1, y0) * tx
        val bottom = px(x0, y0 + 1) * (1 - tx) + px(x0 + 1, y0 + 1) * tx
        return top * (1 - ty) + bottom * ty
    }
}

/**
 * Sub-pixel refinement of card corners: along each side of an approximate quad it finds the edge position
 * (strongest, nearest luminance gradient across the side), fits a robust straight line per side and
 * intersects adjacent lines. The intersection of the straight sides is the card's geometric corner even
 * when the printed corner is rounded. Returns null (never a guess) if any side has too little edge evidence.
 */
object CardEdgeRefiner {
    private class Line(val cx: Double, val cy: Double, val ux: Double, val uy: Double)

    fun refine(
        luma: LuminanceImage,
        approx: CardQuad,
        searchRadiusPx: Double = Config.CARD_REFINE_SEARCH_RADIUS_PX,
    ): CardQuad? {
        require(searchRadiusPx > 0.0) { "Search radius must be positive." }
        val c = approx.corners
        val lines = ArrayList<Line>(4)
        for (i in 0 until 4) {
            lines += fitSide(luma, c[i], c[(i + 1) % 4], searchRadiusPx) ?: return null
        }
        val refined = ArrayList<ImagePoint>(4)
        for (i in 0 until 4) {
            val prev = lines[(i + 3) % 4]
            val next = lines[i]
            val cross = prev.ux * next.uy - prev.uy * next.ux
            if (abs(cross) < 0.5) return null // adjacent sides must meet at a real corner (>= 30 degrees)
            val t = ((next.cx - prev.cx) * next.uy - (next.cy - prev.cy) * next.ux) / cross
            val x = prev.cx + t * prev.ux
            val y = prev.cy + t * prev.uy
            if (!x.isFinite() || !y.isFinite()) return null
            if (hypot(x - c[i].xPx, y - c[i].yPx) > 3.0 * searchRadiusPx) return null
            refined += ImagePoint(x, y, approx.imageSpace)
        }
        return CardQuad(refined[0], refined[1], refined[2], refined[3])
    }

    private fun fitSide(luma: LuminanceImage, a: ImagePoint, b: ImagePoint, radius: Double): Line? {
        val dx = b.xPx - a.xPx
        val dy = b.yPx - a.yPx
        val length = hypot(dx, dy)
        if (length < 1.0) return null
        val ux = dx / length
        val uy = dy / length
        val nx = -uy
        val ny = ux
        val samples = Config.CARD_REFINE_SAMPLES_PER_EDGE
        val margin = Config.CARD_REFINE_EDGE_MARGIN_FRACTION
        val step = 0.25
        val steps = (radius / step).toInt()
        val xs = ArrayList<Double>()
        val ys = ArrayList<Double>()
        for (k in 0 until samples) {
            val t = margin + (1.0 - 2.0 * margin) * (k + 0.5) / samples
            val px = a.xPx + t * dx
            val py = a.yPx + t * dy
            // Gradient across the side: difference of luminance 1 px apart along the normal.
            val g = DoubleArray(2 * steps + 1) { j ->
                val s = (j - steps) * step
                luma.sample(px + (s + 0.5) * nx, py + (s + 0.5) * ny) - luma.sample(px + (s - 0.5) * nx, py + (s - 0.5) * ny)
            }
            var best = -1
            var bestScore = 0.0
            for (j in g.indices) {
                val s = (j - steps) * step
                val score = abs(g[j]) * (1.0 - 0.5 * abs(s) / radius) // prefer strong edges near the approximation
                if (score > bestScore) { bestScore = score; best = j }
            }
            if (best < 0 || abs(g[best]) < Config.CARD_REFINE_MIN_CONTRAST) continue
            // Gradient-weighted centroid within +-1 px of the peak gives the sub-sample edge position.
            var wSum = 0.0
            var sSum = 0.0
            for (j in max(0, best - 4)..min(g.size - 1, best + 4)) {
                if (g[j] * g[best] <= 0.0) continue
                val w = abs(g[j])
                wSum += w
                sSum += w * (j - steps) * step
            }
            val s = sSum / wSum
            xs += px + s * nx
            ys += py + s * ny
        }
        return robustLine(xs, ys, ux, uy)
    }

    private fun robustLine(xs: List<Double>, ys: List<Double>, ux0: Double, uy0: Double): Line? {
        val minCount = max(8, (Config.CARD_REFINE_MIN_INLIER_FRACTION * Config.CARD_REFINE_SAMPLES_PER_EDGE).toInt())
        var idx = xs.indices.toList()
        var line: Line? = null
        repeat(4) {
            if (idx.size < minCount) return null
            line = totalLeastSquares(idx.map { xs[it] }, idx.map { ys[it] })
            val l = line!!
            val res = idx.map { abs((xs[it] - l.cx) * -l.uy + (ys[it] - l.cy) * l.ux) }
            val median = res.sorted()[res.size / 2]
            val limit = max(Config.CARD_REFINE_MIN_INLIER_PX, 3.0 * median)
            idx = idx.filterIndexed { n, _ -> res[n] <= limit }
        }
        if (idx.size < minCount) return null
        val l = totalLeastSquares(idx.map { xs[it] }, idx.map { ys[it] })
        if (abs(l.ux * ux0 + l.uy * uy0) < cos(Math.toRadians(Config.CARD_REFINE_MAX_ANGLE_DEG))) return null
        return l
    }

    private fun totalLeastSquares(xs: List<Double>, ys: List<Double>): Line {
        val n = xs.size
        val mx = xs.sum() / n
        val my = ys.sum() / n
        var sxx = 0.0; var syy = 0.0; var sxy = 0.0
        for (i in 0 until n) {
            val ddx = xs[i] - mx
            val ddy = ys[i] - my
            sxx += ddx * ddx; syy += ddy * ddy; sxy += ddx * ddy
        }
        val angle = 0.5 * atan2(2.0 * sxy, sxx - syy)
        return Line(mx, my, cos(angle), sin(angle))
    }
}
