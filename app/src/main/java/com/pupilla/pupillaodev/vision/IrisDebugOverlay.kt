package com.pupilla.pupillaodev.vision

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.pupilla.pupillaodev.Config
import com.pupilla.pupillaodev.camera.OrientedImage
import kotlin.math.min
import kotlin.math.roundToInt

/** Debug-only overlay: display scaling never changes the measurement bitmap or its coordinates. */
@Composable
fun IrisDebugOverlay(
    image: OrientedImage,
    centers: IrisCenters?,
    selectedEye: SubjectEye? = null,
    modifier: Modifier = Modifier,
) {
    if (centers != null) {
        require(
            centers.landmark468.imageSpace === image.imageSpace &&
                centers.landmark473.imageSpace === image.imageSpace
        ) { "Debug points and photo must use the same image coordinate space." }
    }
    val measurementBitmap = image.bitmap
    val mirrorForSelfieDisplay = PhotoDisplayTransform.shouldMirrorFrontCapture(
        cameraFacing = image.cameraFacing,
        sourceAlreadyMirrored = image.sourceOrientation.includesMirror,
    )
    val displayBitmap: Bitmap = remember(measurementBitmap, mirrorForSelfieDisplay) {
        val longSidePx = maxOf(measurementBitmap.width, measurementBitmap.height)
        val resized = if (longSidePx <= Config.DEBUG_OVERLAY_MAX_IMAGE_SIDE_PX) {
            measurementBitmap
        } else {
            val scale = Config.DEBUG_OVERLAY_MAX_IMAGE_SIDE_PX.toDouble() / longSidePx
            Bitmap.createScaledBitmap(
                measurementBitmap,
                (measurementBitmap.width * scale).roundToInt(),
                (measurementBitmap.height * scale).roundToInt(),
                true
            )
        }
        if (!mirrorForSelfieDisplay) {
            resized
        } else {
            val mirrored = Bitmap.createBitmap(
                resized,
                0,
                0,
                resized.width,
                resized.height,
                Matrix().apply { setScale(-1f, 1f) },
                true,
            )
            if (resized !== measurementBitmap && resized !== mirrored && !resized.isRecycled) {
                resized.recycle()
            }
            mirrored
        }
    }
    val displayImage: ImageBitmap = remember(displayBitmap) { displayBitmap.asImageBitmap() }
    DisposableEffect(measurementBitmap, displayBitmap) {
        onDispose {
            if (displayBitmap !== measurementBitmap && !displayBitmap.isRecycled) displayBitmap.recycle()
        }
    }

    val density = LocalDensity.current.density
    val textPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 14f * density
            style = Paint.Style.FILL
            setShadowLayer(3f * density, 0f, 0f, android.graphics.Color.BLACK)
        }
    }

    val fullWidthPx = measurementBitmap.width
    val fullHeightPx = measurementBitmap.height

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(fullWidthPx.toFloat() / fullHeightPx)
    ) {
        val scale = min(size.width / displayBitmap.width, size.height / displayBitmap.height)
        val drawWidth = displayBitmap.width * scale
        val drawHeight = displayBitmap.height * scale
        val left = (size.width - drawWidth) / 2f
        val top = (size.height - drawHeight) / 2f
        drawImage(
            image = displayImage,
            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            dstSize = IntSize(drawWidth.roundToInt(), drawHeight.roundToInt())
        )

        fun drawMarker(point: ImagePoint, label: String, color: Color) {
            val (x, y) = PhotoDisplayTransform.displayCoordinates(
                point = point,
                mirrorHorizontally = mirrorForSelfieDisplay,
                displayBitmapWidthPx = displayBitmap.width,
                displayBitmapHeightPx = displayBitmap.height,
                canvasLeftPx = left,
                canvasTopPx = top,
                canvasScale = scale,
            )
            drawCircle(color = Color.Black.copy(alpha = 0.75f), radius = 5f * density, center = Offset(x, y))
            drawCircle(color = color, radius = 3.8f * density, center = Offset(x, y))
            val labelX = if (x > size.width - 36f * density) x - 32f * density else x + 6f * density
            val labelY = if (y < 18f * density) y + 14f * density else y - 6f * density
            drawIntoCanvas {
                it.nativeCanvas.drawText(label, labelX, labelY, textPaint)
            }
        }

        if (centers != null) {
            val subjectRightIris = IrisEyeAssignment.subjectRightIris(
                centers = centers,
                imageIsMirrored = image.sourceOrientation.includesMirror,
            )
            val label468 = when {
                subjectRightIris == null -> "468"
                centers.landmark468 === subjectRightIris -> "Sağ göz"
                else -> "Sol göz"
            }
            val label473 = when {
                subjectRightIris == null -> "473"
                centers.landmark473 === subjectRightIris -> "Sağ göz"
                else -> "Sol göz"
            }
            drawMarker(centers.landmark468, label468, Color(0xFFE53935))
            drawMarker(centers.landmark473, label473, Color(0xFF1E88E5))
            val selectedPoint = when (selectedEye) {
                SubjectEye.RIGHT -> subjectRightIris
                SubjectEye.LEFT -> IrisEyeAssignment.subjectLeftIris(
                    centers = centers,
                    imageIsMirrored = image.sourceOrientation.includesMirror,
                )
                null -> null
            }
            if (selectedPoint != null) {
                val (x, y) = PhotoDisplayTransform.displayCoordinates(
                    point = selectedPoint,
                    mirrorHorizontally = mirrorForSelfieDisplay,
                    displayBitmapWidthPx = displayBitmap.width,
                    displayBitmapHeightPx = displayBitmap.height,
                    canvasLeftPx = left,
                    canvasTopPx = top,
                    canvasScale = scale,
                )
                drawCircle(Color.White, radius = 12f * density, center = Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(2f * density))
            }
        }

    }
}
