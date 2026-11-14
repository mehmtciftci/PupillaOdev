package com.pupilla.pupillaodev.vision

/** Identity token for one decoded, oriented image's pixel coordinate space. */
class ImageSpace(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0) { "Image dimensions must be positive." }
    }
}

/**
 * A continuous image-edge coordinate in pixels, measured from the top-left (+x right, +y down).
 * The coordinate is tied by identity to the exact oriented image that produced it.
 */
data class ImagePoint(val xPx: Double, val yPx: Double, val imageSpace: ImageSpace) {
    init {
        require(xPx.isFinite() && yPx.isFinite()) { "Image coordinates must be finite." }
    }

    /** MediaPipe may return a point outside the frame; retain it and let quality checks reject it. */
    val isInsideImage: Boolean
        get() = xPx in 0.0..imageSpace.width.toDouble() && yPx in 0.0..imageSpace.height.toDouble()
}
