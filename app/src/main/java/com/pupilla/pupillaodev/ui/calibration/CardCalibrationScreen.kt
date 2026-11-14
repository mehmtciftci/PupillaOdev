package com.pupilla.pupillaodev.ui.calibration

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pupilla.pupillaodev.Config
import com.pupilla.pupillaodev.camera.OrientedImage
import com.pupilla.pupillaodev.measure.CalibrationResult
import com.pupilla.pupillaodev.measure.CardCalibration
import com.pupilla.pupillaodev.vision.ImagePoint
import java.util.Locale
import kotlin.math.roundToInt

/** Order and wording of the two card-edge points; supplied from outside the picker (M4). */
private val CARD_POINT_PROMPTS = listOf(
    "1/2: Kartın uzun (85,60 mm) kenarının SOL ucuna dokunun.",
    "2/2: Aynı kenarın SAĞ ucuna dokunun.",
)

private val TURKISH = Locale.forLanguageTag("tr-TR")

/**
 * Card-edge calibration screen (Faz 4): the user marks two ends of the card's long edge on the saved,
 * correctly oriented photo; the scale is computed by [CardCalibration] and returned only on confirmation.
 */
@Composable
fun CardCalibrationScreen(
    image: OrientedImage,
    onConfirmed: (CalibrationResult.Success) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onCancel)
    val points = remember(image) { mutableStateListOf<ImagePoint>() }
    var notice by remember(image) { mutableStateOf<String?>(null) }
    val result: CalibrationResult? =
        if (points.size == CARD_POINT_PROMPTS.size) CardCalibration.calibrate(points[0], points[1]) else null

    Column(modifier.safeDrawingPadding().padding(12.dp)) {
        Text("Kart kalibrasyonu")
        Text(
            if (points.size < CARD_POINT_PROMPTS.size) CARD_POINT_PROMPTS[points.size]
            else "İki nokta seçildi."
        )
        Text("İki parmakla sıkıştırarak yakınlaştırın, tek parmakla sürükleyerek kaydırın; kart ucunu yakınlaştırıp dokunun.")
        notice?.let { Text(it) }
        Spacer(Modifier.height(8.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            ImagePointPicker(
                image = image,
                points = points,
                onPointTapped = { p ->
                    if (points.size < CARD_POINT_PROMPTS.size) {
                        points.add(p)
                        notice = null
                    } else {
                        notice = "İki nokta seçili; değiştirmek için “Son noktayı geri al” veya “Sıfırla” kullanın."
                    }
                },
                onTapOutsideImage = { notice = "Dokunuş fotoğrafın dışında kaldı; nokta eklenmedi." },
                modifier = Modifier.fillMaxSize(),
            )
        }

        Spacer(Modifier.height(8.dp))
        points.forEachIndexed { i, p ->
            Text("Nokta ${i + 1}: ${fmt(p.xPx, 1)}, ${fmt(p.yPx, 1)} piksel")
        }
        when (result) {
            is CalibrationResult.Success -> {
                Text("Kart genişliği (fotoğrafta): ${fmt(result.distancePx, 1)} piksel = ${fmt(result.cardWidthMm, 2)} mm")
                Text("Ölçek: ${fmt(result.mmPerPx, 5)} mm/piksel")
            }
            is CalibrationResult.Failure -> Text("Kalibrasyon yapılamadı: ${result.error.messageTr}")
            null -> Unit
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                enabled = points.isNotEmpty(),
                onClick = { points.removeAt(points.lastIndex); notice = null },
            ) { Text("Son noktayı geri al") }
            OutlinedButton(
                enabled = points.isNotEmpty(),
                onClick = { points.clear(); notice = null },
            ) { Text("Sıfırla") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCancel) { Text("Vazgeç") }
            Button(
                enabled = result is CalibrationResult.Success,
                onClick = { (result as? CalibrationResult.Success)?.let(onConfirmed) },
            ) { Text("Kalibrasyonu onayla") }
        }
    }
}

/**
 * Zoom/pan photo view that reports taps as [ImagePoint]s in the photo's own pixel space and redraws the
 * given [points] through the same [ViewToImageTransform], so a marker stays on the same image location
 * under any zoom, pan or view size. Taps on the letterbox bars are reported via [onTapOutsideImage].
 */
@Composable
fun ImagePointPicker(
    image: OrientedImage,
    points: List<ImagePoint>,
    onPointTapped: (ImagePoint) -> Unit,
    onTapOutsideImage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    require(points.all { it.imageSpace === image.imageSpace }) {
        "Points and photo must use the same image coordinate space."
    }

    // Display-only copy (same limit as the debug overlay); all coordinates stay in full-resolution image space.
    val measurementBitmap = image.bitmap
    val displayBitmap: Bitmap = remember(measurementBitmap) {
        val longSidePx = maxOf(measurementBitmap.width, measurementBitmap.height)
        if (longSidePx <= Config.DEBUG_OVERLAY_MAX_IMAGE_SIDE_PX) {
            measurementBitmap
        } else {
            val s = Config.DEBUG_OVERLAY_MAX_IMAGE_SIDE_PX.toDouble() / longSidePx
            Bitmap.createScaledBitmap(
                measurementBitmap,
                (measurementBitmap.width * s).roundToInt(),
                (measurementBitmap.height * s).roundToInt(),
                true,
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
            textSize = 16f * density
            style = Paint.Style.FILL
            setShadowLayer(3f * density, 0f, 0f, android.graphics.Color.BLACK)
        }
    }

    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var viewport by remember(image) { mutableStateOf(ViewportState.FIT) }
    val currentOnPointTapped by rememberUpdatedState(onPointTapped)
    val currentOnTapOutside by rememberUpdatedState(onTapOutsideImage)

    fun transformOrNull(): ViewToImageTransform? =
        if (viewSize.width > 0 && viewSize.height > 0) {
            ViewToImageTransform(
                image.imageSpace, viewSize.width.toDouble(), viewSize.height.toDouble(), viewport,
            )
        } else null

    Canvas(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { size ->
                viewSize = size
                if (size.width > 0 && size.height > 0) {
                    viewport = ViewToImageTransform(
                        image.imageSpace, size.width.toDouble(), size.height.toDouble(), viewport,
                    ).clampedViewport()
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val t = transformOrNull() ?: return@detectTapGestures
                    val p = t.viewToImage(ViewPoint(offset.x.toDouble(), offset.y.toDouble()))
                    if (p == null) currentOnTapOutside() else currentOnPointTapped(p)
                }
            }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val t = transformOrNull() ?: return@detectTransformGestures
                    viewport = t.afterGesture(
                        centroid = ViewPoint(centroid.x.toDouble(), centroid.y.toDouble()),
                        panDeltaPx = ViewPoint(pan.x.toDouble(), pan.y.toDouble()),
                        zoomFactor = zoom.toDouble(),
                        minZoom = Config.POINT_PICKER_MIN_ZOOM,
                        maxZoom = Config.POINT_PICKER_MAX_ZOOM,
                    )
                }
            }
    ) {
        drawRect(Color.Black)
        val t = transformOrNull() ?: return@Canvas

        val topLeft = t.imageToView(0.0, 0.0)
        val viewPerDisplayX = (t.scale * image.imageSpace.width / displayBitmap.width).toFloat()
        val viewPerDisplayY = (t.scale * image.imageSpace.height / displayBitmap.height).toFloat()
        withTransform({
            translate(topLeft.xPx.toFloat(), topLeft.yPx.toFloat())
            scale(viewPerDisplayX, viewPerDisplayY, pivot = Offset.Zero)
        }) {
            drawImage(displayImage)
        }

        val centres = points.map { p -> t.imageToView(p).let { Offset(it.xPx.toFloat(), it.yPx.toFloat()) } }
        if (centres.size == 2) {
            drawLine(Color(0xFFFFEB3B), centres[0], centres[1], strokeWidth = 1f * density)
        }
        val arm = 16f * density
        val gap = 3f * density
        centres.forEachIndexed { i, c ->
            // White halo under a red cross so the marker reads on light and dark areas; the gap keeps the
            // exact target pixel visible.
            for ((color, width) in listOf(Color.White to 3.5f * density, Color(0xFFE53935) to 1.5f * density)) {
                drawLine(color, Offset(c.x - arm, c.y), Offset(c.x - gap, c.y), strokeWidth = width)
                drawLine(color, Offset(c.x + gap, c.y), Offset(c.x + arm, c.y), strokeWidth = width)
                drawLine(color, Offset(c.x, c.y - arm), Offset(c.x, c.y - gap), strokeWidth = width)
                drawLine(color, Offset(c.x, c.y + gap), Offset(c.x, c.y + arm), strokeWidth = width)
            }
            drawIntoCanvas {
                it.nativeCanvas.drawText("${i + 1}", c.x + arm * 0.6f, c.y - arm * 0.6f, textPaint)
            }
        }
    }
}

private fun fmt(value: Double, decimals: Int): String =
    String.format(TURKISH, "%.${decimals}f", value)
