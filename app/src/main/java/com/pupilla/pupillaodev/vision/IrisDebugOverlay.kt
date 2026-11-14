package com.pupilla.pupillaodev.vision

import android.graphics.Bitmap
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
    modifier: Modifier = Modifier
) {
    if (centers != null) {
        require(
            centers.landmark468.imageSpace === image.imageSpace &&
                centers.landmark473.imageSpace === image.imageSpace
        ) { "Debug points and photo must use the same image coordinate space." }
    }

    val measurementBitmap = image.bitmap
    val displayBitmap: Bitmap = remember(measurementBitmap) {
        val longSidePx = maxOf(measurementBitmap.width, measurementBitmap.height)
        if (longSidePx <= Config.DEBUG_OVERLAY_MAX_IMAGE_SIDE_PX) {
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
    val displayScaleX = displayBitmap.width.toFloat() / fullWidthPx
    val displayScaleY = displayBitmap.height.toFloat() / fullHeightPx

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

        fun drawCenter(point: ImagePoint, label: String, color: Color) {
            val x = left + point.xPx.toFloat() * displayScaleX * scale
            val y = top + point.yPx.toFloat() * displayScaleY * scale
            drawCircle(color = color, radius = 4f * density, center = Offset(x, y))
            drawIntoCanvas {
                it.nativeCanvas.drawText(label, x + 6f * density, y - 6f * density, textPaint)
            }
        }

        if (centers != null) {
            drawCenter(centers.landmark468, "468", Color(0xFFE53935))
            drawCenter(centers.landmark473, "473", Color(0xFF1E88E5))
        }
    }
}
