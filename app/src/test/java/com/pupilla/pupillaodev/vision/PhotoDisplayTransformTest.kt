package com.pupilla.pupillaodev.vision

import com.pupilla.pupillaodev.camera.CameraFacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoDisplayTransformTest {
    @Test
    fun onlyUnmirroredFrontCameraCaptureIsMirroredForDisplay() {
        assertTrue(PhotoDisplayTransform.shouldMirrorFrontCapture(CameraFacing.FRONT, sourceAlreadyMirrored = false))
        assertFalse(PhotoDisplayTransform.shouldMirrorFrontCapture(CameraFacing.FRONT, sourceAlreadyMirrored = true))
        assertFalse(PhotoDisplayTransform.shouldMirrorFrontCapture(CameraFacing.BACK, sourceAlreadyMirrored = false))
        assertFalse(PhotoDisplayTransform.shouldMirrorFrontCapture(CameraFacing.UNKNOWN, sourceAlreadyMirrored = false))
    }

    @Test
    fun horizontalDisplayReflectionUsesContinuousImageEdgeCoordinates() {
        assertEquals(760.0, PhotoDisplayTransform.displayX(240.0, 1000, mirrorHorizontally = true), 0.0)
        assertEquals(240.0, PhotoDisplayTransform.displayX(240.0, 1000, mirrorHorizontally = false), 0.0)
        assertEquals(1000.0, PhotoDisplayTransform.displayX(0.0, 1000, mirrorHorizontally = true), 0.0)
        assertEquals(0.0, PhotoDisplayTransform.displayX(1000.0, 1000, mirrorHorizontally = true), 0.0)
    }

    @Test
    fun displayCoordinatesScaleDownsampledOverlayAndApplyCanvasOffsetAndMirror() {
        val space = ImageSpace(width = 4096, height = 3072)
        val point = ImagePoint(xPx = 1024.0, yPx = 1536.0, imageSpace = space)

        // Overlay caps long side at 2048 -> displayBitmap = 2048x1536 (0.5x), canvas scale = 0.5x, offset = (10, 20).
        val (unmirroredX, unmirroredY) = PhotoDisplayTransform.displayCoordinates(
            point = point,
            mirrorHorizontally = false,
            displayBitmapWidthPx = 2048,
            displayBitmapHeightPx = 1536,
            canvasLeftPx = 10f,
            canvasTopPx = 20f,
            canvasScale = 0.5f,
        )
        assertEquals(10f + 1024f * 0.5f * 0.5f, unmirroredX, 1e-4f)
        assertEquals(20f + 1536f * 0.5f * 0.5f, unmirroredY, 1e-4f)

        // Mirrored x = 4096 - 1024 = 3072 -> scaled by 0.25 + 10 = 778.
        val (mirroredX, mirroredY) = PhotoDisplayTransform.displayCoordinates(
            point = point,
            mirrorHorizontally = true,
            displayBitmapWidthPx = 2048,
            displayBitmapHeightPx = 1536,
            canvasLeftPx = 10f,
            canvasTopPx = 20f,
            canvasScale = 0.5f,
        )
        assertEquals(10f + 3072f * 0.5f * 0.5f, mirroredX, 1e-4f)
        assertEquals(unmirroredY, mirroredY, 1e-4f)
    }
}
