package com.pupilla.pupillaodev.ui.calibration

import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.ImageSpace
import kotlin.math.max
import kotlin.math.min

/** A position in the picker view, in view pixels (origin top-left of the view, +x right, +y down). */
data class ViewPoint(val xPx: Double, val yPx: Double) {
    init {
        require(xPx.isFinite() && yPx.isFinite()) { "View coordinates must be finite." }
    }
}

/**
 * User pan/zoom on top of the "fit inside, centred" (letterbox) layout.
 * [zoom] 1.0 = whole image visible; [panXPx]/[panYPx] translate the zoomed image in view pixels.
 */
data class ViewportState(val zoom: Double, val panXPx: Double, val panYPx: Double) {
    init {
        require(zoom.isFinite() && zoom > 0.0) { "Zoom must be finite and positive." }
        require(panXPx.isFinite() && panYPx.isFinite()) { "Pan must be finite." }
    }

    companion object {
        val FIT = ViewportState(zoom = 1.0, panXPx = 0.0, panYPx = 0.0)
    }
}

/**
 * Pure mapping between view pixels and image pixels. With `I` = image centre, `C` = view centre:
 *
 *     view = C + pan + scale * (image - I)        scale = fitScale * zoom
 *     fitScale = min(viewWidth / imageWidth, viewHeight / imageHeight)   (ContentScale.Fit)
 *
 * At zoom 1 / pan 0 this is exactly the letterboxed fit layout. The image-side coordinate is the continuous
 * image-edge coordinate used by [ImagePoint] (pixel i spans i..i+1); no half-pixel shift is applied.
 * Drawing must use the same [imageToView] so a stored point is redrawn at the same image location.
 */
class ViewToImageTransform(
    val imageSpace: ImageSpace,
    val viewWidthPx: Double,
    val viewHeightPx: Double,
    val viewport: ViewportState = ViewportState.FIT,
) {
    init {
        require(viewWidthPx.isFinite() && viewWidthPx > 0.0 && viewHeightPx.isFinite() && viewHeightPx > 0.0) {
            "View size must be finite and positive."
        }
    }

    private val imageWidthPx = imageSpace.width.toDouble()
    private val imageHeightPx = imageSpace.height.toDouble()

    /** View pixels per image pixel at zoom 1. */
    val fitScale: Double = min(viewWidthPx / imageWidthPx, viewHeightPx / imageHeightPx)

    /** View pixels per image pixel at the current zoom. */
    val scale: Double = fitScale * viewport.zoom

    fun imageToView(xPx: Double, yPx: Double): ViewPoint = ViewPoint(
        viewWidthPx / 2.0 + viewport.panXPx + scale * (xPx - imageWidthPx / 2.0),
        viewHeightPx / 2.0 + viewport.panYPx + scale * (yPx - imageHeightPx / 2.0),
    )

    /** @throws IllegalArgumentException if [point] belongs to another image space. */
    fun imageToView(point: ImagePoint): ViewPoint {
        require(point.imageSpace === imageSpace) { "Point belongs to a different image." }
        return imageToView(point.xPx, point.yPx)
    }

    /**
     * Image point under [view], or null when it falls outside the image (letterbox bars or off-image after
     * pan/zoom). Nothing is clamped or invented for outside touches.
     */
    fun viewToImage(view: ViewPoint): ImagePoint? {
        val x = imageWidthPx / 2.0 + (view.xPx - viewWidthPx / 2.0 - viewport.panXPx) / scale
        val y = imageHeightPx / 2.0 + (view.yPx - viewHeightPx / 2.0 - viewport.panYPx) / scale
        if (!x.isFinite() || !y.isFinite()) return null
        if (x < 0.0 || x > imageWidthPx || y < 0.0 || y > imageHeightPx) return null
        return ImagePoint(x, y, imageSpace)
    }

    /**
     * This viewport with pan limited so the image cannot leave the view: on an axis where the scaled image is
     * larger than the view, its edges may reach but not pass the view edges; otherwise it stays centred.
     */
    fun clampedViewport(): ViewportState {
        val maxPanX = max(0.0, (scale * imageWidthPx - viewWidthPx) / 2.0)
        val maxPanY = max(0.0, (scale * imageHeightPx - viewHeightPx) / 2.0)
        return ViewportState(
            viewport.zoom,
            viewport.panXPx.coerceIn(-maxPanX, maxPanX),
            viewport.panYPx.coerceIn(-maxPanY, maxPanY),
        )
    }

    /**
     * Viewport after one pinch/pan step. The image point under [centroid] stays under it (zoom about the
     * gesture centre), then [panDeltaPx] is added; zoom is limited to [minZoom]..[maxZoom] and pan is clamped.
     * [centroid] is the gesture centre before this step's movement (what Compose's detectTransformGestures
     * passes). A non-finite or non-positive [zoomFactor] is treated as 1.
     */
    fun afterGesture(
        centroid: ViewPoint,
        panDeltaPx: ViewPoint,
        zoomFactor: Double,
        minZoom: Double,
        maxZoom: Double,
    ): ViewportState {
        require(minZoom > 0.0 && minZoom <= maxZoom) { "Invalid zoom limits." }
        val factor = if (zoomFactor.isFinite() && zoomFactor > 0.0) zoomFactor else 1.0
        val newZoom = (viewport.zoom * factor).coerceIn(minZoom, maxZoom)
        val ratio = newZoom / viewport.zoom
        val zoomed = ViewportState(
            newZoom,
            viewport.panXPx + (1.0 - ratio) * (centroid.xPx - viewWidthPx / 2.0 - viewport.panXPx) + panDeltaPx.xPx,
            viewport.panYPx + (1.0 - ratio) * (centroid.yPx - viewHeightPx / 2.0 - viewport.panYPx) + panDeltaPx.yPx,
        )
        return ViewToImageTransform(imageSpace, viewWidthPx, viewHeightPx, zoomed).clampedViewport()
    }
}
