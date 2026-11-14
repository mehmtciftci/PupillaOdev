package com.pupilla.pupillaodev.vision

import android.graphics.Bitmap
import com.pupilla.pupillaodev.Config
import com.pupilla.pupillaodev.camera.OrientedImage
import com.pupilla.pupillaodev.measure.CardQuad
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Card corners found automatically; [refined] is true when sub-pixel edge fitting succeeded. */
data class DetectedCard(val quad: CardQuad, val refined: Boolean)

/** Builds [LuminanceImage] from an Android bitmap, row by row (no full-size int array). */
object BitmapLuminance {
    fun from(bitmap: Bitmap): LuminanceImage {
        val w = bitmap.width
        val h = bitmap.height
        val data = ByteArray(w * h)
        val row = IntArray(w)
        for (y in 0 until h) {
            bitmap.getPixels(row, 0, w, 0, y, w, 1)
            val base = y * w
            for (x in 0 until w) {
                val c = row[x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                data[base + x] = ((299 * r + 587 * g + 114 * b + 500) / 1000).toByte()
            }
        }
        return LuminanceImage(w, h, data)
    }
}

/**
 * Coarse card finder (OpenCV: blur, Otsu-scaled Canny, contours, 4-vertex polygons) followed by pure-Kotlin
 * sub-pixel edge fitting ([CardEdgeRefiner]). It only proposes corners: anything unclear returns null and the
 * user marks the corners by hand, and every proposal still passes the calibration aspect-ratio gate.
 * Call from a background thread.
 */
object CardDetector {
    @Volatile private var openCvReady: Boolean? = null

    private fun ensureOpenCv(): Boolean {
        openCvReady?.let { return it }
        val ok = try {
            OpenCVLoader.initLocal()
        } catch (_: Throwable) {
            false
        }
        openCvReady = ok
        return ok
    }

    fun detect(image: OrientedImage, luma: LuminanceImage): DetectedCard? {
        if (!ensureOpenCv()) return null
        val space = image.imageSpace
        val bitmap = image.bitmap
        val scale = min(1.0, Config.CARD_DETECT_MAX_SIDE_PX.toDouble() / max(bitmap.width, bitmap.height))
        val small = if (scale < 1.0) {
            Bitmap.createScaledBitmap(
                bitmap, (bitmap.width * scale).roundToInt(), (bitmap.height * scale).roundToInt(), true,
            )
        } else bitmap
        val sx = small.width.toDouble() / bitmap.width
        val sy = small.height.toDouble() / bitmap.height

        val rgba = Mat()
        val gray = Mat()
        val blurred = Mat()
        val otsuOut = Mat()
        val edges = Mat()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
        val hierarchy = Mat()
        val contours = ArrayList<MatOfPoint>()
        try {
            Utils.bitmapToMat(small, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)
            val otsu = Imgproc.threshold(blurred, otsuOut, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
            Imgproc.Canny(blurred, edges, 0.5 * otsu, otsu)
            Imgproc.dilate(edges, edges, kernel)
            Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)

            val imageArea = small.width.toDouble() * small.height
            val idealRatio = Config.ID1_CARD_WIDTH_MM / Config.ID1_CARD_HEIGHT_MM
            var best: CardQuad? = null
            var bestScore = 0.0
            for (contour in contours) {
                val area = Imgproc.contourArea(contour)
                if (area < Config.CARD_DETECT_MIN_AREA_FRACTION * imageArea || area > 0.95 * imageArea) continue
                val curve = MatOfPoint2f(*contour.toArray())
                val approx = MatOfPoint2f()
                try {
                    Imgproc.approxPolyDP(curve, approx, 0.02 * Imgproc.arcLength(curve, true), true)
                    if (approx.total() != 4L) continue
                    val points = approx.toArray().map { p ->
                        ImagePoint((p.x + 0.5) / sx, (p.y + 0.5) / sy, space)
                    }
                    val quad = CardQuad.fromUnordered(points) ?: continue
                    fun len(a: ImagePoint, b: ImagePoint) = hypot(b.xPx - a.xPx, b.yPx - a.yPx)
                    val longSide = (len(quad.topLeft, quad.topRight) + len(quad.bottomLeft, quad.bottomRight)) / 2.0
                    val shortSide = (len(quad.topLeft, quad.bottomLeft) + len(quad.topRight, quad.bottomRight)) / 2.0
                    if (shortSide <= 0.0) continue
                    val deviation = abs(longSide / shortSide / idealRatio - 1.0)
                    if (deviation > Config.CARD_DETECT_ASPECT_TOLERANCE) continue
                    val score = area * (1.0 - deviation)
                    if (score > bestScore) { bestScore = score; best = quad }
                } finally {
                    curve.release()
                    approx.release()
                }
            }
            val coarse = best ?: return null

            val radius = max(Config.CARD_REFINE_SEARCH_RADIUS_PX, 4.0 / min(sx, sy))
            val first = CardEdgeRefiner.refine(luma, coarse, radius)
            val second = first?.let { CardEdgeRefiner.refine(luma, it, Config.CARD_REFINE_SECOND_PASS_RADIUS_PX) }
            val result = second ?: first
            return if (result != null && result.corners.all { it.isInsideImage }) {
                DetectedCard(result, refined = true)
            } else {
                DetectedCard(coarse, refined = false)
            }
        } finally {
            rgba.release(); gray.release(); blurred.release(); otsuOut.release()
            edges.release(); kernel.release(); hierarchy.release()
            contours.forEach { it.release() }
            if (small !== bitmap) small.recycle()
        }
    }
}
