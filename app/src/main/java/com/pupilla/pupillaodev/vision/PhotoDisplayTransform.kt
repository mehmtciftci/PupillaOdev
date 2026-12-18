package com.pupilla.pupillaodev.vision

import com.pupilla.pupillaodev.camera.CameraFacing

/** Display-only transforms for captured photos; measurement image data is never changed. */
internal object PhotoDisplayTransform {
    fun shouldMirrorFrontCapture(cameraFacing: CameraFacing, sourceAlreadyMirrored: Boolean): Boolean =
        cameraFacing == CameraFacing.FRONT && !sourceAlreadyMirrored

    /** ImagePoint coordinates use continuous image-edge coordinates, so horizontal reflection is W - x. */
    fun displayX(xPx: Double, imageWidthPx: Int, mirrorHorizontally: Boolean): Double =
        if (mirrorHorizontally) imageWidthPx - xPx else xPx

    /**
     * Maps a measurement [ImagePoint] into canvas display coordinates, accounting for optional
     * selfie horizontal mirroring, overlay downscaling ([displayBitmapWidthPx] / [displayBitmapHeightPx]),
     * and canvas fit offset/scale. Measurement [point] coordinates remain unchanged.
     */
    fun displayCoordinates(
        point: ImagePoint,
        mirrorHorizontally: Boolean,
        displayBitmapWidthPx: Int = point.imageSpace.width,
        displayBitmapHeightPx: Int = point.imageSpace.height,
        canvasLeftPx: Float = 0f,
        canvasTopPx: Float = 0f,
        canvasScale: Float = 1f,
    ): Pair<Float, Float> {
        require(displayBitmapWidthPx > 0 && displayBitmapHeightPx > 0) {
            "Display bitmap dimensions must be positive."
        }
        val mirroredX = displayX(point.xPx, point.imageSpace.width, mirrorHorizontally)
        val displayScaleX = displayBitmapWidthPx.toFloat() / point.imageSpace.width
        val displayScaleY = displayBitmapHeightPx.toFloat() / point.imageSpace.height
        val x = canvasLeftPx + mirroredX.toFloat() * displayScaleX * canvasScale
        val y = canvasTopPx + point.yPx.toFloat() * displayScaleY * canvasScale
        return x to y
    }
}
