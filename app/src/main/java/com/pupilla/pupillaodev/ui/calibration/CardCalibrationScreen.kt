package com.pupilla.pupillaodev.ui.calibration

import android.content.res.Configuration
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pupilla.pupillaodev.analysis.MeasurementFacade
import com.pupilla.pupillaodev.Config
import com.pupilla.pupillaodev.camera.OrientedImage
import com.pupilla.pupillaodev.measure.CalibrationResult
import com.pupilla.pupillaodev.measure.CardCalibration
import com.pupilla.pupillaodev.vision.ImagePoint
import java.util.Locale
import kotlin.math.roundToInt

/** Points 1-2 calibrate on the card; points 3-4 are an optional independent length check (Faz 4 acceptance). */
private const val CALIBRATION_POINT_COUNT = 2

/** Order and wording of the points; supplied from outside the picker (M4). */
private val POINT_PROMPTS = listOf(
    "1/4: Kartın uzun (85,60 mm) kenarının SOL ucuna dokunun.",
    "2/4: Aynı kenarın SAĞ ucuna dokunun.",
    "3/4 (isteğe bağlı doğrulama): Uzunluğunu bildiğiniz bir çizginin (ör. cetvelde 100 mm) BİR ucuna dokunun.",
    "4/4: Aynı çizginin DİĞER ucuna dokunun.",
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
    onUseIrisEstimate: () -> Unit,
    irisEstimateAvailable: Boolean,
    irisEstimateStatus: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onCancel)
    val points = remember(image) { mutableStateListOf<ImagePoint>() }
    var notice by remember(image) { mutableStateOf<String?>(null) }
    var knownLengthText by remember(image) { mutableStateOf("") }
    val result: CalibrationResult? =
        if (points.size >= CALIBRATION_POINT_COUNT) MeasurementFacade.cardScale(points[0], points[1]) else null
    val calibration = result as? CalibrationResult.Success
    val lengthMm: Double? =
        if (calibration != null && points.size == POINT_PROMPTS.size) {
            MeasurementFacade.cardLengthCheckMm(points[2], points[3], calibration)
        } else null
    val knownLengthMm: Double? =
        knownLengthText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    val instruction = when {
        points.size < CALIBRATION_POINT_COUNT -> POINT_PROMPTS[points.size]
        calibration == null -> "Kalibrasyon geçerli değil; “Son noktayı geri al” ile düzeltin."
        points.size < POINT_PROMPTS.size -> POINT_PROMPTS[points.size]
        else -> "Dört nokta seçildi."
    }

    val pickerContent by rememberUpdatedState<@Composable (Modifier) -> Unit>({ pickerModifier ->
        Box(pickerModifier) {
            ImagePointPicker(
                image = image,
                points = points,
                onPointTapped = { p ->
                    if (points.size >= POINT_PROMPTS.size) {
                        notice = "Dört nokta seçili; değiştirmek için “Son noktayı geri al” veya “Sıfırla” kullanın."
                    } else if (points.size >= CALIBRATION_POINT_COUNT && calibration == null) {
                        notice = "Önce geçerli bir kalibrasyon gerekir; “Son noktayı geri al” ile düzeltin."
                    } else {
                        points.add(p)
                        notice = null
                    }
                },
                onTapOutsideImage = { notice = "Dokunuş fotoğrafın dışında kaldı; nokta eklenmedi." },
                modifier = Modifier.fillMaxSize(),
            )
        }

    })
    // Keep the same picker composition when moving between the vertical and horizontal layouts.
    val photoPicker = remember(image) {
        movableContentOf<Modifier> { pickerModifier -> pickerContent(pickerModifier) }
    }

    val header: @Composable () -> Unit = {
        com.pupilla.pupillaodev.ui.debug.MeasurementStepIndicator(3, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        Text("Kart kalibrasyonu")
        Text(instruction)
        Text("İki parmakla sıkıştırarak yakınlaştırın, tek parmakla sürükleyerek kaydırın; kart ucunu yakınlaştırıp dokunun.")
        notice?.let { Text(it) }
        Spacer(Modifier.height(8.dp))

    }
    val controls: @Composable (Modifier) -> Unit = { resultModifier ->
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().then(resultModifier)) {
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
            if (points.size == POINT_PROMPTS.size) {
                if (lengthMm == null) {
                    Text("Doğrulama uzunluğu hesaplanamadı (aynı nokta veya fotoğraf dışı).")
                } else {
                    Text("Bağımsız ölçülen uzunluk: ${fmt(lengthMm, 2)} mm")
                    OutlinedTextField(
                        value = knownLengthText,
                        onValueChange = { knownLengthText = it },
                        label = { Text("Bilinen gerçek uzunluk (mm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    if (knownLengthMm != null) {
                        val diffMm = lengthMm - knownLengthMm
                        Text(
                            "Fark (ölçülen − bilinen): ${fmt(diffMm, 2)} mm " +
                                "(%${fmt(diffMm / knownLengthMm * 100.0, 2)}); bu değeri PROGRESS.md'ye elle yazın."
                        )
                    }
                }
            }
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
                enabled = calibration != null,
                onClick = { calibration?.let(onConfirmed) },
            ) { Text("Kalibrasyonu onayla") }
        }
        OutlinedButton(
            enabled = irisEstimateAvailable,
            onClick = onUseIrisEstimate,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Kartı atla • irisle yaklaşık ölç") }
        if (!irisEstimateAvailable) Text(irisEstimateStatus)
    }

    val screenModifier = modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        Row(screenModifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            photoPicker(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                header()
                controls(Modifier)
            }
        }
    } else {
        Column(screenModifier) {
            header()
            photoPicker(Modifier.weight(1f).fillMaxWidth())
            controls(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()))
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
    referenceMarkers: List<Pair<ImagePoint, String>> = emptyList(),
    showMagnifier: Boolean = false,
    focusPointIndex: Int? = null,
    connectFirstPair: Boolean = true,
    connectSecondPair: Boolean = true,
    pointColors: List<Color> = emptyList(),
    pointLabels: List<String> = emptyList(),
    selectedPointIndex: Int? = null,
    ignoreMagnifierTaps: Boolean = false,
    drawPointMarkers: Boolean = true,
    selectedPairIndex: Int? = null,
    firstPairLabel: String? = null,
    secondPairLabel: String? = null,
) {
    require(points.all { it.imageSpace === image.imageSpace }) {
        "Points and photo must use the same image coordinate space."
    }
    require(referenceMarkers.all { it.first.imageSpace === image.imageSpace }) {
        "Reference markers and photo must use the same image coordinate space."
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
                    val magnifierSizePx = 112f * density
                    val magnifierLeftPx = size.width - magnifierSizePx - 12f * density
                    if (ignoreMagnifierTaps && showMagnifier &&
                        offset.x >= magnifierLeftPx && offset.x <= magnifierLeftPx + magnifierSizePx &&
                        offset.y >= 12f * density && offset.y <= 12f * density + magnifierSizePx
                    ) return@detectTapGestures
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
        if (connectFirstPair && centres.size >= 2) {
            val lineColor = Color(0xFFFFEB3B)
            drawLine(lineColor, centres[0], centres[1], strokeWidth = (if (selectedPairIndex == 0) 3f else 1.5f) * density)
            firstPairLabel?.let { label ->
                drawIntoCanvas {
                    it.nativeCanvas.drawText(label, (centres[0].x + centres[1].x) / 2f, (centres[0].y + centres[1].y) / 2f, textPaint)
                }
            }
        }
        if (connectSecondPair && centres.size >= 4) {
            val lineColor = Color(0xFF00E5FF)
            drawLine(lineColor, centres[2], centres[3], strokeWidth = (if (selectedPairIndex == 1) 3f else 1.5f) * density)
            secondPairLabel?.let { label ->
                drawIntoCanvas {
                    it.nativeCanvas.drawText(label, (centres[2].x + centres[3].x) / 2f, (centres[2].y + centres[3].y) / 2f, textPaint)
                }
            }
        }
        referenceMarkers.forEach { (refPoint, label) ->
            val refView = t.imageToView(refPoint).let { Offset(it.xPx.toFloat(), it.yPx.toFloat()) }
            drawCircle(Color.Black.copy(alpha = 0.75f), radius = 5f * density, center = refView)
            drawCircle(Color(0xFF00E676), radius = 3.5f * density, center = refView)
            drawIntoCanvas {
                it.nativeCanvas.drawText(label, refView.x + 6f * density, refView.y - 6f * density, textPaint)
            }
        }
        val arm = 16f * density
        val gap = 3f * density
        centres.forEachIndexed { i, c ->
            if (!drawPointMarkers) {
                drawCircle(Color.White, radius = 3.5f * density, center = c)
                drawCircle(Color(0xFF263238), radius = 2f * density, center = c)
                return@forEachIndexed
            }
            val markerColor = pointColors.getOrNull(i) ?: Color(0xFFE53935)
            val markerWidth = if (i == selectedPointIndex) 2.5f * density else 1.5f * density
            // White halo under a red cross so the marker reads on light and dark areas; the gap keeps the
            // exact target pixel visible.
            for ((color, width) in listOf(Color.White to 3.5f * density, markerColor to markerWidth)) {
                drawLine(color, Offset(c.x - arm, c.y), Offset(c.x - gap, c.y), strokeWidth = width)
                drawLine(color, Offset(c.x + gap, c.y), Offset(c.x + arm, c.y), strokeWidth = width)
                drawLine(color, Offset(c.x, c.y - arm), Offset(c.x, c.y - gap), strokeWidth = width)
                drawLine(color, Offset(c.x, c.y + gap), Offset(c.x, c.y + arm), strokeWidth = width)
            }
            drawIntoCanvas {
                val label = pointLabels.getOrNull(i) ?: "${i + 1}"
                it.nativeCanvas.drawText(label, c.x + arm * 0.6f, c.y - arm * 0.6f, textPaint)
            }
        }

        val focus = points.getOrNull(focusPointIndex ?: points.lastIndex)
        if (showMagnifier && focus != null) {
            val sourceX = (focus.xPx / image.imageSpace.width * displayBitmap.width).toInt()
                .coerceIn(0, displayBitmap.width - 1)
            val sourceY = (focus.yPx / image.imageSpace.height * displayBitmap.height).toInt()
                .coerceIn(0, displayBitmap.height - 1)
            val destinationSize = (112f * density).toInt().coerceAtLeast(1)
            val sourceWidth = (destinationSize / (t.scale * image.imageSpace.width / displayBitmap.width * 3.0))
                .toInt().coerceIn(1, displayBitmap.width)
            val sourceHeight = (destinationSize / (t.scale * image.imageSpace.height / displayBitmap.height * 3.0))
                .toInt().coerceIn(1, displayBitmap.height)
            val cropLeft = (sourceX - sourceWidth / 2).coerceIn(0, displayBitmap.width - sourceWidth)
            val cropTop = (sourceY - sourceHeight / 2).coerceIn(0, displayBitmap.height - sourceHeight)
            val destinationLeft = (size.width - destinationSize - 12f * density).toInt().coerceAtLeast(0)
            val destinationTop = (12f * density).toInt()
            drawImage(
                image = displayImage,
                srcOffset = IntOffset(cropLeft, cropTop),
                srcSize = IntSize(sourceWidth, sourceHeight),
                dstOffset = IntOffset(destinationLeft, destinationTop),
                dstSize = IntSize(destinationSize, destinationSize),
            )
            drawRect(
                color = Color.White,
                topLeft = Offset(destinationLeft.toFloat(), destinationTop.toFloat()),
                size = androidx.compose.ui.geometry.Size(destinationSize.toFloat(), destinationSize.toFloat()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f * density),
            )
            val centerX = destinationLeft + destinationSize / 2f
            val centerY = destinationTop + destinationSize / 2f
            drawLine(Color.Red, Offset(centerX - 8f * density, centerY), Offset(centerX + 8f * density, centerY), 2f * density)
            drawLine(Color.Red, Offset(centerX, centerY - 8f * density), Offset(centerX, centerY + 8f * density), 2f * density)
        }
    }
}

private fun fmt(value: Double, decimals: Int): String =
    String.format(TURKISH, "%.${decimals}f", value)
