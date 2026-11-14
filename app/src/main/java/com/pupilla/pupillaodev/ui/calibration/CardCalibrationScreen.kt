package com.pupilla.pupillaodev.ui.calibration

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pupilla.pupillaodev.Config
import com.pupilla.pupillaodev.camera.OrientedImage
import com.pupilla.pupillaodev.measure.CalibrationResult
import com.pupilla.pupillaodev.measure.CardCalibration
import com.pupilla.pupillaodev.measure.CardQuad
import com.pupilla.pupillaodev.measure.CardQuadCalibration
import com.pupilla.pupillaodev.vision.BitmapLuminance
import com.pupilla.pupillaodev.vision.CardDetector
import com.pupilla.pupillaodev.vision.CardEdgeRefiner
import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.LuminanceImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

private val TURKISH = Locale.forLanguageTag("tr-TR")
private val TightPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)

private enum class CornerSource { SEARCHING, AUTO_REFINED, AUTO_COARSE, MANUAL }

/**
 * Card calibration (Faz 4). The card is found automatically and shown as a translucent quadrilateral with
 * four draggable corner handles (a magnifier follows the finger); if it is not found, or the user prefers,
 * the four corners are tapped by hand. The scale comes from [CardQuadCalibration], which rejects corner sets
 * that do not have the card's proportions. An optional second line (known length) gives an independent check.
 */
@Composable
fun CardCalibrationScreen(
    image: OrientedImage,
    onConfirmed: (CalibrationResult.Success) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onCancel)
    val scope = rememberCoroutineScope()

    var quad by remember(image) { mutableStateOf<CardQuad?>(null) }
    var source by remember(image) { mutableStateOf(CornerSource.SEARCHING) }
    var luminance by remember(image) { mutableStateOf<LuminanceImage?>(null) }
    var searchToken by remember(image) { mutableIntStateOf(0) }
    var busy by remember(image) { mutableStateOf(false) }
    val cornerTaps = remember(image) { mutableStateListOf<ImagePoint>() }
    val verifyPoints = remember(image) { mutableStateListOf<ImagePoint>() }
    var verifyMode by remember(image) { mutableStateOf(false) }
    var notice by remember(image) { mutableStateOf<String?>(null) }
    var knownLengthText by remember(image) { mutableStateOf("") }

    LaunchedEffect(image, searchToken) {
        source = CornerSource.SEARCHING
        busy = true
        val cached = luminance
        val (luma, found) = withContext(Dispatchers.Default) {
            val l = cached ?: BitmapLuminance.from(image.bitmap)
            l to CardDetector.detect(image, l)
        }
        luminance = luma
        quad = found?.quad
        cornerTaps.clear()
        verifyPoints.clear()
        verifyMode = false
        source = when {
            found == null -> CornerSource.MANUAL
            found.refined -> CornerSource.AUTO_REFINED
            else -> CornerSource.AUTO_COARSE
        }
        notice = if (found == null) "Kart otomatik bulunamadı; köşelere sırayla dokunun." else null
        busy = false
    }

    val currentQuad = quad
    val result: CalibrationResult? = currentQuad?.let { CardQuadCalibration.calibrate(it) }
    val calibration = result as? CalibrationResult.Success
    val lengthMm: Double? =
        if (calibration != null && verifyPoints.size == 2) {
            CardCalibration.measureLengthMm(verifyPoints[0], verifyPoints[1], calibration)
        } else null
    val knownLengthMm: Double? =
        knownLengthText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }

    val instruction = when {
        source == CornerSource.SEARCHING -> "Kart aranıyor…"
        currentQuad == null -> "Kartın 4 köşesine dokunun (${cornerTaps.size}/4); sıra önemli değil."
        verifyMode && verifyPoints.size < 2 ->
            "Doğrulama: uzunluğunu bildiğiniz bir çizginin ${if (verifyPoints.isEmpty()) "BİR" else "DİĞER"} ucuna dokunun (${verifyPoints.size}/2)."
        calibration == null -> "Köşeler geçerli değil; köşeleri sürükleyerek düzeltin."
        else -> "Köşeler kartın kenarlarına oturuyor mu? Gerekirse köşeleri sürükleyin; büyüteç görünür."
    }

    Column(modifier.safeDrawingPadding().padding(12.dp)) {
        Text("Kart kalibrasyonu")
        Text(instruction)
        Text("İki parmakla yakınlaştırın, tek parmakla kaydırın; köşeyi tutup sürükleyerek ince ayar yapın.")
        notice?.let { Text(it) }
        Spacer(Modifier.height(8.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            ImagePointPicker(
                image = image,
                points = if (currentQuad == null) cornerTaps else verifyPoints,
                pointLabels = if (currentQuad == null) listOf("1", "2", "3", "4") else listOf("A", "B"),
                quad = currentQuad,
                onCornerMoved = { index, point ->
                    quad?.let { quad = it.withCorner(index, point) }
                    notice = null
                },
                onPointTapped = { p ->
                    when {
                        source == CornerSource.SEARCHING -> Unit
                        quad == null -> {
                            cornerTaps.add(p)
                            notice = null
                            if (cornerTaps.size == 4) {
                                val built = CardQuad.fromUnordered(cornerTaps.toList())
                                if (built == null) {
                                    notice = "Bu 4 nokta dörtgen oluşturmuyor; yeniden dokunun."
                                    cornerTaps.clear()
                                } else {
                                    quad = built
                                    cornerTaps.clear()
                                }
                            }
                        }
                        verifyMode && verifyPoints.size < 2 -> { verifyPoints.add(p); notice = null }
                        else -> notice = "Köşeleri düzeltmek için köşe halkasını tutup sürükleyin."
                    }
                },
                onTapOutsideImage = { notice = "Dokunuş fotoğrafın dışında kaldı; nokta eklenmedi." },
                modifier = Modifier.fillMaxSize(),
            )
        }

        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
            Text(
                when (source) {
                    CornerSource.SEARCHING -> "Durum: aranıyor"
                    CornerSource.AUTO_REFINED -> "Durum: otomatik bulundu, köşeler kenarlara oturtuldu"
                    CornerSource.AUTO_COARSE -> "Durum: otomatik bulundu (yaklaşık); köşeleri kontrol edin"
                    CornerSource.MANUAL -> "Durum: elle işaretleme"
                }
            )
            currentQuad?.corners?.forEachIndexed { i, c ->
                Text("Köşe ${i + 1}: ${fmt(c.xPx, 1)}, ${fmt(c.yPx, 1)} piksel")
            }
            when (result) {
                is CalibrationResult.Success -> {
                    Text("Kart genişliği (fotoğrafta): ${fmt(result.distancePx, 1)} piksel = ${fmt(result.cardWidthMm, 2)} mm")
                    Text("Ölçek: ${fmt(result.mmPerPx, 5)} mm/piksel")
                }
                is CalibrationResult.Failure -> Text("Kalibrasyon yapılamadı: ${result.error.messageTr}")
                null -> Unit
            }
            if (verifyMode && verifyPoints.size == 2) {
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
                modifier = Modifier.weight(1f),
                contentPadding = TightPadding,
                enabled = !busy && currentQuad != null,
                onClick = {
                    val l = luminance
                    val q = quad
                    if (l != null && q != null) {
                        busy = true
                        scope.launch {
                            val refined = withContext(Dispatchers.Default) {
                                val first = CardEdgeRefiner.refine(l, q)
                                first?.let { CardEdgeRefiner.refine(l, it, Config.CARD_REFINE_SECOND_PASS_RADIUS_PX) ?: it }
                            }
                            if (refined != null && refined.corners.all { it.isInsideImage }) {
                                quad = refined
                                notice = "Köşeler kenarlara oturtuldu."
                            } else {
                                notice = "Kenar bulunamadı; köşeleri elle düzeltin."
                            }
                            busy = false
                        }
                    }
                },
            ) { Text("Kenarlara oturt") }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                contentPadding = TightPadding,
                enabled = !busy,
                onClick = { searchToken++ },
            ) { Text("Yeniden ara") }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                contentPadding = TightPadding,
                enabled = !busy && (currentQuad != null || cornerTaps.isNotEmpty()),
                onClick = {
                    quad = null
                    cornerTaps.clear()
                    verifyPoints.clear()
                    verifyMode = false
                    source = CornerSource.MANUAL
                    notice = "Köşeler silindi; 4 köşeye dokunun."
                },
            ) { Text("Elle seç") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                modifier = Modifier.weight(1f),
                contentPadding = TightPadding,
                enabled = calibration != null,
                onClick = {
                    verifyMode = !verifyMode
                    verifyPoints.clear()
                    notice = null
                },
            ) { Text(if (verifyMode) "Doğrulamayı kapat" else "Doğrulama çizgisi") }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                contentPadding = TightPadding,
                onClick = onCancel,
            ) { Text("Vazgeç") }
            Button(
                modifier = Modifier.weight(1f),
                contentPadding = TightPadding,
                enabled = calibration != null,
                onClick = { calibration?.let(onConfirmed) },
            ) { Text("Onayla") }
        }
    }
}

/**
 * Zoom/pan photo view reporting taps as [ImagePoint]s in the photo's own pixel space. It also draws an
 * optional card [quad] (translucent fill, outline, ring handles) whose corners can be dragged; a magnifier
 * shows the dragged corner at 4x. Everything is drawn through the same [ViewToImageTransform], so markers
 * stay on the same image location under any zoom, pan or view size.
 */
@Composable
fun ImagePointPicker(
    image: OrientedImage,
    points: List<ImagePoint>,
    onPointTapped: (ImagePoint) -> Unit,
    onTapOutsideImage: () -> Unit,
    modifier: Modifier = Modifier,
    pointLabels: List<String> = emptyList(),
    quad: CardQuad? = null,
    onCornerMoved: (Int, ImagePoint) -> Unit = { _, _ -> },
) {
    require(points.all { it.imageSpace === image.imageSpace }) {
        "Points and photo must use the same image coordinate space."
    }
    require(quad == null || quad.imageSpace === image.imageSpace) {
        "Quad and photo must use the same image coordinate space."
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
    var activeCorner by remember { mutableIntStateOf(-1) }
    val currentOnPointTapped by rememberUpdatedState(onPointTapped)
    val currentOnTapOutside by rememberUpdatedState(onTapOutsideImage)
    val currentOnCornerMoved by rememberUpdatedState(onCornerMoved)
    val currentQuad by rememberUpdatedState(quad)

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
            // Innermost: sees the touch first. Grabs a corner handle if the finger lands on one (consuming
            // the touch so pan/zoom/tap do not also react); otherwise leaves the touch to the others.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val q = currentQuad ?: return@awaitEachGesture
                    val t = transformOrNull() ?: return@awaitEachGesture
                    val grabRadiusPx = 36.dp.toPx()
                    var index = -1
                    var bestDistance = grabRadiusPx.toDouble() // Double, like the hypot() distances compared below
                    q.corners.forEachIndexed { i, c ->
                        val v = t.imageToView(c)
                        val d = hypot(v.xPx - down.position.x, v.yPx - down.position.y)
                        if (d <= bestDistance) { bestDistance = d; index = i }
                    }
                    if (index < 0) return@awaitEachGesture
                    down.consume()
                    activeCorner = index
                    var corner = q.corners[index]
                    try {
                        drag(down.id) { change ->
                            val tNow = transformOrNull()
                            if (tNow != null) {
                                val delta = change.positionChange()
                                corner = ImagePoint(
                                    (corner.xPx + delta.x / tNow.scale).coerceIn(0.0, image.imageSpace.width.toDouble()),
                                    (corner.yPx + delta.y / tNow.scale).coerceIn(0.0, image.imageSpace.height.toDouble()),
                                    image.imageSpace,
                                )
                                currentOnCornerMoved(index, corner)
                            }
                            change.consume()
                        }
                    } finally {
                        activeCorner = -1
                    }
                }
            }
    ) {
        drawRect(Color.Black)
        val t = transformOrNull() ?: return@Canvas

        val displayPerImageX = displayBitmap.width.toDouble() / image.imageSpace.width
        val displayPerImageY = displayBitmap.height.toDouble() / image.imageSpace.height

        fun drawPhoto(topLeft: Offset, viewPerImage: Double) {
            withTransform({
                translate(topLeft.x, topLeft.y)
                scale(
                    (viewPerImage / displayPerImageX).toFloat(),
                    (viewPerImage / displayPerImageY).toFloat(),
                    pivot = Offset.Zero,
                )
            }) {
                drawImage(displayImage)
            }
        }

        val origin = t.imageToView(0.0, 0.0)
        drawPhoto(Offset(origin.xPx.toFloat(), origin.yPx.toFloat()), t.scale)

        // Card quadrilateral: translucent fill, outline, ring handles.
        val q = quad
        if (q != null) {
            val v = q.corners.map { c -> t.imageToView(c).let { Offset(it.xPx.toFloat(), it.yPx.toFloat()) } }
            val path = Path().apply {
                moveTo(v[0].x, v[0].y); lineTo(v[1].x, v[1].y); lineTo(v[2].x, v[2].y); lineTo(v[3].x, v[3].y); close()
            }
            drawPath(path, Color(0x3300E5FF))
            drawPath(path, Color(0xFF00E5FF), style = Stroke(width = 1.5f * density))
            v.forEachIndexed { i, c ->
                val active = i == activeCorner
                drawCircle(Color.White, radius = 11f * density, center = c, style = Stroke(width = 3f * density))
                drawCircle(
                    if (active) Color(0xFFFFEB3B) else Color(0xFFE53935),
                    radius = 11f * density, center = c, style = Stroke(width = 1.5f * density),
                )
                drawCircle(Color(0xFFE53935), radius = 1.5f * density, center = c)
                drawIntoCanvas {
                    it.nativeCanvas.drawText("${i + 1}", c.x + 13f * density, c.y - 13f * density, textPaint)
                }
            }
        }

        // Free points (manual corner taps or verification line).
        val centres = points.map { p -> t.imageToView(p).let { Offset(it.xPx.toFloat(), it.yPx.toFloat()) } }
        if (centres.size == 2 && q != null) {
            drawLine(Color(0xFFFFEB3B), centres[0], centres[1], strokeWidth = 1.5f * density)
        }
        val arm = 16f * density
        val gap = 3f * density
        centres.forEachIndexed { i, c ->
            for ((color, width) in listOf(Color.White to 3.5f * density, Color(0xFFE53935) to 1.5f * density)) {
                drawLine(color, Offset(c.x - arm, c.y), Offset(c.x - gap, c.y), strokeWidth = width)
                drawLine(color, Offset(c.x + gap, c.y), Offset(c.x + arm, c.y), strokeWidth = width)
                drawLine(color, Offset(c.x, c.y - arm), Offset(c.x, c.y - gap), strokeWidth = width)
                drawLine(color, Offset(c.x, c.y + gap), Offset(c.x, c.y + arm), strokeWidth = width)
            }
            val label = pointLabels.getOrNull(i) ?: "${i + 1}"
            drawIntoCanvas { it.nativeCanvas.drawText(label, c.x + arm * 0.6f, c.y - arm * 0.6f, textPaint) }
        }

        // Magnifier while a corner is dragged: 4x view of the corner, with the quad outline inside.
        val activeIndex = activeCorner
        if (q != null && activeIndex in 0..3) {
            val corner = q.corners[activeIndex]
            val cv = t.imageToView(corner)
            val radius = 56f * density
            val above = (cv.yPx - 100f * density).toFloat()
            val centreY = if (above - radius < 0f) (cv.yPx + 100f * density).toFloat() else above
            val centre = Offset(
                cv.xPx.toFloat().coerceIn(radius, size.width - radius),
                centreY.coerceIn(radius, size.height - radius),
            )
            val loupeScale = t.scale * 4.0 // view px per image px inside the magnifier
            fun toLoupe(p: ImagePoint) = Offset(
                (centre.x + loupeScale * (p.xPx - corner.xPx)).toFloat(),
                (centre.y + loupeScale * (p.yPx - corner.yPx)).toFloat(),
            )
            val circle = Path().apply { addOval(Rect(center = centre, radius = radius)) }
            clipPath(circle) {
                drawRect(Color.Black, topLeft = Offset(centre.x - radius, centre.y - radius), size = Size(2 * radius, 2 * radius))
                drawPhoto(toLoupe(ImagePoint(0.0, 0.0, image.imageSpace)), loupeScale)
                val lv = q.corners.map { toLoupe(it) }
                val lp = Path().apply {
                    moveTo(lv[0].x, lv[0].y); lineTo(lv[1].x, lv[1].y); lineTo(lv[2].x, lv[2].y); lineTo(lv[3].x, lv[3].y); close()
                }
                drawPath(lp, Color(0xFF00E5FF), style = Stroke(width = 1f * density))
                drawLine(Color(0xFFE53935), Offset(centre.x - 10f * density, centre.y), Offset(centre.x + 10f * density, centre.y), strokeWidth = 1f * density)
                drawLine(Color(0xFFE53935), Offset(centre.x, centre.y - 10f * density), Offset(centre.x, centre.y + 10f * density), strokeWidth = 1f * density)
            }
            drawCircle(Color.White, radius = radius, center = centre, style = Stroke(width = 2f * density))
        }
    }
}

private fun fmt(value: Double, decimals: Int): String =
    String.format(TURKISH, "%.${decimals}f", value)
