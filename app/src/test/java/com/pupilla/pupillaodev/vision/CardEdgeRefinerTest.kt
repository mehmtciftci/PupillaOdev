package com.pupilla.pupillaodev.vision

import com.pupilla.pupillaodev.measure.CardQuad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class CardEdgeRefinerTest {
    private val space = ImageSpace(600, 500)
    private fun p(x: Double, y: Double) = ImagePoint(x, y, space)

    private fun rotated(cx: Double, cy: Double, w: Double, h: Double, deg: Double): CardQuad {
        val a = Math.toRadians(deg)
        fun at(dx: Double, dy: Double) = p(cx + dx * cos(a) - dy * sin(a), cy + dx * sin(a) + dy * cos(a))
        return CardQuad(at(-w / 2, -h / 2), at(w / 2, -h / 2), at(w / 2, h / 2), at(-w / 2, h / 2))
    }

    /** Anti-aliased render (6x6 supersampling) of a convex quad: 220 inside, 40 outside. */
    private fun render(q: CardQuad, inside: Int = 220, outside: Int = 40): LuminanceImage {
        val c = q.corners
        fun covered(x: Double, y: Double): Boolean {
            for (i in 0 until 4) {
                val a = c[i]; val b = c[(i + 1) % 4]
                if ((b.xPx - a.xPx) * (y - a.yPx) - (b.yPx - a.yPx) * (x - a.xPx) < 0.0) return false
            }
            return true
        }
        val n = 6
        val data = ByteArray(space.width * space.height)
        for (y in 0 until space.height) for (x in 0 until space.width) {
            var hits = 0
            for (sy in 0 until n) for (sx in 0 until n) {
                if (covered(x + (sx + 0.5) / n, y + (sy + 0.5) / n)) hits++
            }
            data[y * space.width + x] = (outside + (inside - outside) * hits / (n * n).toDouble()).toInt().toByte()
        }
        return LuminanceImage(space.width, space.height, data)
    }

    private fun assertCornersClose(expected: CardQuad, actual: CardQuad, tolPx: Double) {
        for (i in 0 until 4) {
            val d = hypot(expected.corners[i].xPx - actual.corners[i].xPx, expected.corners[i].yPx - actual.corners[i].yPx)
            assertEquals("corner $i off by $d px", 0.0, d, tolPx)
        }
    }

    private fun perturb(q: CardQuad, d: List<Pair<Double, Double>>): CardQuad = CardQuad(
        p(q.topLeft.xPx + d[0].first, q.topLeft.yPx + d[0].second),
        p(q.topRight.xPx + d[1].first, q.topRight.yPx + d[1].second),
        p(q.bottomRight.xPx + d[2].first, q.bottomRight.yPx + d[2].second),
        p(q.bottomLeft.xPx + d[3].first, q.bottomLeft.yPx + d[3].second),
    )

    @Test fun sampleIsBilinearInContinuousCoordinates() {
        val img = LuminanceImage(2, 1, byteArrayOf(0, 100))
        assertEquals(0.0, img.sample(0.5, 0.5), 1e-12)
        assertEquals(50.0, img.sample(1.0, 0.5), 1e-12)
        assertEquals(100.0, img.sample(1.5, 0.5), 1e-12)
    }

    @Test fun axisAlignedCardCornersAreRecoveredFromPerturbedStart() {
        val truth = rotated(300.0, 250.0, 340.0, 214.0, 0.0)
        val start = perturb(truth, listOf(2.5 to -1.5, -2.0 to 2.0, 1.5 to 2.5, -2.5 to -2.0))
        val refined = requireQuad(CardEdgeRefiner.refine(render(truth), start))
        assertCornersClose(truth, refined, 0.15)
    }

    @Test fun rotatedCardCornersAreRecoveredFromPerturbedStart() {
        val truth = rotated(300.0, 250.0, 340.0, 214.0, 12.0)
        val start = perturb(truth, listOf(3.0 to 2.0, -2.5 to 1.0, 2.0 to -3.0, -1.0 to -2.5))
        val refined = requireQuad(CardEdgeRefiner.refine(render(truth), start))
        assertCornersClose(truth, refined, 0.2)
    }

    @Test fun darkCardOnLightBackgroundWorksToo() {
        val truth = rotated(300.0, 250.0, 300.0, 190.0, -7.0)
        val start = perturb(truth, listOf(2.0 to 2.0, 2.0 to -2.0, -2.0 to 2.0, -2.0 to -2.0))
        val refined = requireQuad(CardEdgeRefiner.refine(render(truth, inside = 50, outside = 210), start))
        assertCornersClose(truth, refined, 0.2)
    }

    @Test fun noEdgeNearTheApproximationGivesNull() {
        val truth = rotated(300.0, 250.0, 340.0, 214.0, 0.0)
        val far = perturb(truth, listOf(40.0 to 40.0, 40.0 to 40.0, 40.0 to 40.0, 40.0 to 40.0))
        assertNull(CardEdgeRefiner.refine(render(truth), far))
        val flat = LuminanceImage(space.width, space.height, ByteArray(space.width * space.height) { 128.toByte() })
        assertNull(CardEdgeRefiner.refine(flat, truth))
    }

    private fun requireQuad(q: CardQuad?): CardQuad {
        org.junit.Assert.assertNotNull("Refinement returned null", q)
        return q!!
    }
}
