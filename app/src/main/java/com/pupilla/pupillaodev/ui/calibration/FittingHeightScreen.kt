package com.pupilla.pupillaodev.ui.calibration

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.pupilla.pupillaodev.camera.OrientedImage
import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.IrisEyeAssignment
import com.pupilla.pupillaodev.vision.SubjectEye

data class FittingHeightSelection(
    val rightBottomA: ImagePoint,
    val rightBottomB: ImagePoint,
    val leftBottomA: ImagePoint,
    val leftBottomB: ImagePoint,
    /** Adjustable visual guide for the subject-right temple side; not used in the height formula. */
    val rightTempleGuide: ImagePoint? = null,
    /** Adjustable visual guide for the subject-left temple side; not used in the height formula. */
    val leftTempleGuide: ImagePoint? = null,
    /** Actual user-entered frame dimensions used only to place editable starter overlays. */
    val lensWidthMm: Double? = null,
    val bridgeWidthMm: Double? = null,
) {
    init {
        val space = rightBottomA.imageSpace
        require(
            rightBottomB.imageSpace === space &&
                leftBottomA.imageSpace === space &&
                leftBottomB.imageSpace === space &&
                (rightTempleGuide == null || rightTempleGuide.imageSpace === space) &&
                (leftTempleGuide == null || leftTempleGuide.imageSpace === space)
        ) { "Frame guides and bottom lines must belong to the same image space." }
    }
}

private enum class FrameMarkingStep { TEMPLE_EDGES, LENS_BOTTOMS }

/** Two-step editable frame-line workflow; only the bottom lines are passed to the existing measure. */
@Composable
fun FittingHeightScreen(
    image: OrientedImage,
    centers: IrisCenters?,
    meanIrisDiameterPx: Double?,
    initialSelection: FittingHeightSelection?,
    onConfirmed: (FittingHeightSelection) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by remember(image) { mutableStateOf(FrameMarkingStep.TEMPLE_EDGES) }
    var selectedEye by remember(image) { mutableStateOf(SubjectEye.RIGHT) }
    var moveWholeLine by remember(image) { mutableStateOf(true) }
    var selectedEndpoint by remember(image) { mutableStateOf(0) }
    var notice by remember(image) { mutableStateOf<String?>(null) }
    var lensWidthText by remember(image) {
        mutableStateOf(initialSelection?.lensWidthMm?.takeIf { it.isFinite() && it > 0.0 }?.toInputText().orEmpty())
    }
    var bridgeWidthText by remember(image) {
        mutableStateOf(initialSelection?.bridgeWidthMm?.takeIf { it.isFinite() && it > 0.0 }?.toInputText().orEmpty())
    }

    val mirrored = image.sourceOrientation.includesMirror
    val rightIris = centers?.let {
        IrisEyeAssignment.subjectRightIris(it, imageIsMirrored = mirrored)
    }
    val leftIris = centers?.let {
        IrisEyeAssignment.subjectLeftIris(it, imageIsMirrored = mirrored)
    }
    val sameImageSelection = initialSelection?.takeIf {
        it.rightBottomA.imageSpace === image.imageSpace
    }

    val validCenters: Pair<ImagePoint, ImagePoint>? = rightIris
        ?.takeIf { it.imageSpace === image.imageSpace && it.isInsideImage }
        ?.let { r ->
            leftIris?.takeIf { it.imageSpace === image.imageSpace && it.isInsideImage && it != r }
                ?.let { l -> r to l }
        }
    val lensWidthMm = lensWidthText.toPositiveMillimetersOrNull()
    val bridgeWidthMm = bridgeWidthText.toPositiveMillimetersOrNull()
    val starterGuides = if (validCenters != null && meanIrisDiameterPx != null &&
        meanIrisDiameterPx.isFinite() && meanIrisDiameterPx > 0.0 && lensWidthMm != null && bridgeWidthMm != null
    ) {
        FrameGuideGeometry.fromMeasurements(validCenters.first, validCenters.second, lensWidthMm, bridgeWidthMm, meanIrisDiameterPx)
    } else null

    var rightTempleGuide by remember(image, sameImageSelection, rightIris, starterGuides) {
        val keepPrevious = sameImageSelection?.let {
            it.lensWidthMm == lensWidthMm && it.bridgeWidthMm == bridgeWidthMm
        } == true
        mutableStateOf(if (keepPrevious) sameImageSelection.rightTempleGuide else starterGuides?.rightTempleAnchor)
    }
    var leftTempleGuide by remember(image, sameImageSelection, leftIris, starterGuides) {
        val keepPrevious = sameImageSelection?.let {
            it.lensWidthMm == lensWidthMm && it.bridgeWidthMm == bridgeWidthMm
        } == true
        mutableStateOf(if (keepPrevious) sameImageSelection.leftTempleGuide else starterGuides?.leftTempleAnchor)
    }
    val bottomPoints = remember(image, sameImageSelection, rightIris, leftIris) {
        mutableStateListOf<ImagePoint>().apply {
            sameImageSelection?.let {
                add(it.rightBottomA); add(it.rightBottomB); add(it.leftBottomA); add(it.leftBottomB)
            }
        }
    }

    val linePoints = when (step) {
        FrameMarkingStep.TEMPLE_EDGES -> buildList {
            if (validCenters != null && meanIrisDiameterPx != null) {
                rightTempleGuide?.let { FrameGuideGeometry.templeLine(validCenters.first, validCenters.second, it, meanIrisDiameterPx) }
                    ?.let { add(it.start); add(it.end) }
                leftTempleGuide?.let { FrameGuideGeometry.templeLine(validCenters.first, validCenters.second, it, meanIrisDiameterPx) }
                    ?.let { add(it.start); add(it.end) }
            }
        }
        FrameMarkingStep.LENS_BOTTOMS -> bottomPoints.toList()
    }
    val activePair = if (selectedEye == SubjectEye.RIGHT) 0 else 1
    val activeEndpointIndex = when (selectedEye) {
        SubjectEye.RIGHT -> selectedEndpoint
        SubjectEye.LEFT -> 2 + selectedEndpoint
    }
    val focusIndex = if (step == FrameMarkingStep.TEMPLE_EDGES) activePair * 2 else activeEndpointIndex
    val referenceMarkers = buildList {
        rightIris?.takeIf { it.imageSpace === image.imageSpace }?.let { add(it to "Sağ göz") }
        leftIris?.takeIf { it.imageSpace === image.imageSpace }?.let { add(it to "Sol göz") }
    }

    fun updateBottomLine(lineIndex: Int, line: FrameGuideLine) {
        val start = lineIndex * 2
        if (bottomPoints.size != 4) return
        bottomPoints[start] = line.start
        bottomPoints[start + 1] = line.end
    }

    fun activeBottomLine(): FrameGuideLine? {
        if (bottomPoints.size != 4) return null
        val start = activePair * 2
        return FrameGuideLine(bottomPoints[start], bottomPoints[start + 1])
    }

    fun initializeBottomLines() {
        val (right, left) = validCenters ?: return
        val rightGuide = rightTempleGuide ?: starterGuides?.rightTempleAnchor ?: return
        val leftGuide = leftTempleGuide ?: starterGuides?.leftTempleAnchor ?: return
        val (rightLine, leftLine) = FrameGuideGeometry.bottomLinesFromAnchors(
            right, left, rightGuide, leftGuide, lensWidthMm ?: return, meanIrisDiameterPx ?: return,
        ) ?: return
        bottomPoints.clear()
        bottomPoints.addAll(listOf(rightLine.start, rightLine.end, leftLine.start, leftLine.end))
    }

    fun shiftLine(dxPx: Double, dyPx: Double) {
        if (step == FrameMarkingStep.TEMPLE_EDGES) {
            val current = (if (selectedEye == SubjectEye.RIGHT) rightTempleGuide else leftTempleGuide) ?: return
            val (ux, uy) = eyeAxisUnit(validCenters) ?: return
            val distance = dxPx * ux + dyPx * uy
            val moved = ImagePoint(current.xPx + distance * ux, current.yPx + distance * uy, image.imageSpace)
            if (!moved.isInsideImage) return
            if (selectedEye == SubjectEye.RIGHT) rightTempleGuide = moved else leftTempleGuide = moved
            notice = null
            return
        }
        val line = activeBottomLine() ?: return
        if (moveWholeLine) {
            val moved = FrameGuideGeometry.translate(line, dxPx, dyPx)
            if (moved == null) notice = "Çizgi fotoğraf dışına çıkamaz." else {
                updateBottomLine(activePair, moved)
                notice = null
            }
        } else {
            val index = activePair * 2 + selectedEndpoint
            val point = bottomPoints[index]
            val x = point.xPx + dxPx
            val y = point.yPx + dyPx
            if (x !in 0.0..image.imageSpace.width.toDouble() || y !in 0.0..image.imageSpace.height.toDouble()) {
                notice = "İşaret fotoğraf dışına çıkamaz."
                return
            }
            val changed = ImagePoint(x, y, image.imageSpace)
            val other = bottomPoints[activePair * 2 + (1 - selectedEndpoint)]
            val candidate = if (selectedEndpoint == 0) FrameGuideLine(changed, other) else FrameGuideLine(other, changed)
            updateBottomLine(activePair, candidate)
            notice = null
        }
    }

    fun onPhotoTapped(point: ImagePoint) {
        if (step == FrameMarkingStep.TEMPLE_EDGES) {
            val current = if (selectedEye == SubjectEye.RIGHT) rightTempleGuide else leftTempleGuide
            if (current == null) {
                notice = "Çerçeve çizgisi başlatılamadı. Ölçüleri ve göz merkezlerini kontrol edin."
                return
            }
            val (ux, uy) = eyeAxisUnit(validCenters) ?: return
            val distance = (point.xPx - current.xPx) * ux + (point.yPx - current.yPx) * uy
            val moved = ImagePoint(current.xPx + distance * ux, current.yPx + distance * uy, image.imageSpace)
            if (!moved.isInsideImage) return
            if (selectedEye == SubjectEye.RIGHT) rightTempleGuide = moved else leftTempleGuide = moved
            notice = null
            return
        }

        if (bottomPoints.size != 4) {
            initializeBottomLines()
            if (bottomPoints.size != 4) {
                notice = "Başlangıç çizgisi oluşturulamadı; göz merkezlerini kontrol edin."
                return
            }
        }
        if (moveWholeLine) {
            val line = activeBottomLine() ?: return
            val centerX = (line.start.xPx + line.end.xPx) / 2.0
            val centerY = (line.start.yPx + line.end.yPx) / 2.0
            val moved = FrameGuideGeometry.translate(line, point.xPx - centerX, point.yPx - centerY)
            if (moved == null) notice = "Çizgi fotoğraf dışına çıkamaz." else {
                updateBottomLine(activePair, moved)
                notice = null
            }
        } else {
            val index = activePair * 2 + selectedEndpoint
            val other = bottomPoints[activePair * 2 + (1 - selectedEndpoint)]
            if (point == other) {
                notice = "Çizgi uçları aynı noktada olamaz."
                return
            }
            val candidate = if (selectedEndpoint == 0) FrameGuideLine(point, other) else FrameGuideLine(other, point)
            updateBottomLine(activePair, candidate)
            notice = null
        }
    }

    BackHandler {
        if (step == FrameMarkingStep.LENS_BOTTOMS) {
            step = FrameMarkingStep.TEMPLE_EDGES
            notice = null
        } else onCancel()
    }

    val pickerContent by rememberUpdatedState<@Composable (Modifier) -> Unit>({ pickerModifier ->
        Box(pickerModifier) {
            ImagePointPicker(
                image = image,
                points = linePoints,
                onPointTapped = ::onPhotoTapped,
                onTapOutsideImage = { notice = "Dokunuş fotoğrafın dışında kaldı; çizgi değiştirilmedi." },
                modifier = Modifier.fillMaxSize(),
                referenceMarkers = referenceMarkers,
                showMagnifier = true,
                focusPointIndex = focusIndex.takeIf { it in linePoints.indices },
                connectFirstPair = linePoints.size >= 2,
                connectSecondPair = linePoints.size >= 4,
                drawPointMarkers = false,
                selectedPairIndex = activePair,
                firstPairLabel = if (step == FrameMarkingStep.TEMPLE_EDGES) "Sağ şakak" else "Sağ alt kenar",
                secondPairLabel = if (step == FrameMarkingStep.TEMPLE_EDGES) "Sol şakak" else "Sol alt kenar",
                ignoreMagnifierTaps = true,
            )
        }
    })
    val photoPicker = remember(image) {
        movableContentOf<Modifier> { pickerModifier -> pickerContent(pickerModifier) }
    }

    val header: @Composable () -> Unit = {
        Text("Çerçeve çizgilerini hizalayın")
        if (step == FrameMarkingStep.TEMPLE_EDGES) {
            Text("Ölçüler genellikle gözlük sapının iç yüzünde yazar.")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = lensWidthText,
                    onValueChange = { lensWidthText = it; notice = null },
                    modifier = Modifier.weight(1f),
                    label = { Text("Cam genişliği (mm)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = bridgeWidthText,
                    onValueChange = { bridgeWidthText = it; notice = null },
                    modifier = Modifier.weight(1f),
                    label = { Text("Köprü genişliği (mm)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
            if (meanIrisDiameterPx == null || !meanIrisDiameterPx.isFinite() || meanIrisDiameterPx <= 0.0) {
                Text("İris çapı hesaplanamadı; ölçüye dayalı çizgi önerisi oluşturulamıyor.")
            } else if (lensWidthMm == null || bridgeWidthMm == null) {
                Text("Geçerli cam ve köprü ölçülerini mm olarak girin.")
            }
            Text("Çizgiler yalnızca başlangıç önerisidir; fotoğrafta çerçeveye hizalayın.")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step == FrameMarkingStep.TEMPLE_EDGES) Button(onClick = {}, modifier = Modifier.weight(1f)) {
                Text("1 · Cam dış kenarları")
            } else OutlinedButton(onClick = { step = FrameMarkingStep.TEMPLE_EDGES }, modifier = Modifier.weight(1f)) {
                Text("1 · Cam dış kenarları")
            }
            if (step == FrameMarkingStep.LENS_BOTTOMS) Button(onClick = {}, modifier = Modifier.weight(1f)) {
                Text("2 · Cam alt kenarları")
            } else OutlinedButton(onClick = { initializeBottomLines(); step = FrameMarkingStep.LENS_BOTTOMS }, modifier = Modifier.weight(1f)) {
                Text("2 · Cam alt kenarları")
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (selectedEye == SubjectEye.RIGHT) Button(onClick = { selectedEye = SubjectEye.RIGHT }, modifier = Modifier.weight(1f)) {
                Text("Sağ cam")
            } else OutlinedButton(onClick = { selectedEye = SubjectEye.RIGHT }, modifier = Modifier.weight(1f)) {
                Text("Sağ cam")
            }
            if (selectedEye == SubjectEye.LEFT) Button(onClick = { selectedEye = SubjectEye.LEFT }, modifier = Modifier.weight(1f)) {
                Text("Sol cam")
            } else OutlinedButton(onClick = { selectedEye = SubjectEye.LEFT }, modifier = Modifier.weight(1f)) {
                Text("Sol cam")
            }
        }
        Text(
            if (step == FrameMarkingStep.TEMPLE_EDGES)
                "Dikey çizgileri camların şakak tarafındaki dış kenarına hizalayın."
            else
                "Yatay çizgileri her camın en alt kenarına hizalayın. Montaj yüksekliği bu çizgilerden hesaplanır."
        )
        Text("Başlangıç çizgileri kılavuzdur; fotoğrafa dokunarak taşıyın, büyüteçle kontrol edin.")
        if (step == FrameMarkingStep.LENS_BOTTOMS) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (moveWholeLine) Button(onClick = { moveWholeLine = true }, modifier = Modifier.weight(1f)) {
                    Text("Çizgiyi taşı")
                } else OutlinedButton(onClick = { moveWholeLine = true }, modifier = Modifier.weight(1f)) {
                    Text("Çizgiyi taşı")
                }
                if (!moveWholeLine) Button(onClick = { moveWholeLine = false }, modifier = Modifier.weight(1f)) {
                    Text("Ucu düzelt")
                } else OutlinedButton(onClick = { moveWholeLine = false }, modifier = Modifier.weight(1f)) {
                    Text("Ucu düzelt")
                }
            }
            if (!moveWholeLine) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val inner = selectedEndpoint == 0
                    if (inner) Button(onClick = { selectedEndpoint = 0 }, modifier = Modifier.weight(1f)) {
                        Text("Merkez ucu")
                    } else OutlinedButton(onClick = { selectedEndpoint = 0 }, modifier = Modifier.weight(1f)) {
                        Text("Merkez ucu")
                    }
                    if (!inner) Button(onClick = { selectedEndpoint = 1 }, modifier = Modifier.weight(1f)) {
                        Text("Şakak ucu")
                    } else OutlinedButton(onClick = { selectedEndpoint = 1 }, modifier = Modifier.weight(1f)) {
                        Text("Şakak ucu")
                    }
                }
            }
        }
        notice?.let { Text(it) }
        Spacer(Modifier.height(6.dp))
    }

    val controls: @Composable (Modifier) -> Unit = { resultModifier ->
        Column(Modifier.fillMaxWidth().then(resultModifier), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val directions = if (step == FrameMarkingStep.TEMPLE_EDGES) {
                    listOf(Triple("←", -1.0, 0.0), Triple("→", 1.0, 0.0))
                } else {
                    listOf(Triple("↑", 0.0, -1.0), Triple("←", -1.0, 0.0), Triple("↓", 0.0, 1.0), Triple("→", 1.0, 0.0))
                }
                directions.forEach { (label, dx, dy) ->
                    OutlinedButton(onClick = { shiftLine(dx, dy) }, modifier = Modifier.weight(1f)) { Text(label) }
                }
            }
            Text("Oklar çizgiyi görüntü pikselinde 1 px kaydırır.")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (step == FrameMarkingStep.LENS_BOTTOMS) {
                            step = FrameMarkingStep.TEMPLE_EDGES
                            notice = null
                        } else onCancel()
                    },
                    modifier = Modifier.weight(1f),
                ) { Text(if (step == FrameMarkingStep.LENS_BOTTOMS) "Geri" else "Vazgeç") }
                Button(
                    enabled = when (step) {
                        FrameMarkingStep.TEMPLE_EDGES -> rightTempleGuide?.isInsideImage == true &&
                            leftTempleGuide?.isInsideImage == true && starterGuides != null && lensWidthMm != null && bridgeWidthMm != null
                        FrameMarkingStep.LENS_BOTTOMS -> bottomPoints.size == 4
                    },
                    onClick = {
                        if (step == FrameMarkingStep.TEMPLE_EDGES) {
                            initializeBottomLines()
                            if (bottomPoints.size == 4) {
                                step = FrameMarkingStep.LENS_BOTTOMS
                                notice = null
                            } else notice = "Alt kenar çizgileri başlatılamadı; göz merkezlerini kontrol edin."
                        } else if (bottomPoints.size == 4) {
                            onConfirmed(
                                FittingHeightSelection(
                                    rightBottomA = bottomPoints[0],
                                    rightBottomB = bottomPoints[1],
                                    leftBottomA = bottomPoints[2],
                                    leftBottomB = bottomPoints[3],
                                    rightTempleGuide = rightTempleGuide,
                                    leftTempleGuide = leftTempleGuide,
                                    lensWidthMm = lensWidthMm,
                                    bridgeWidthMm = bridgeWidthMm,
                                )
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (step == FrameMarkingStep.TEMPLE_EDGES) "Sonraki: cam alt kenarları" else "Çizgileri onayla")
                }
            }
        }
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
            controls(Modifier.heightIn(max = 210.dp).verticalScroll(rememberScrollState()))
        }
    }
}

private fun String.toPositiveMillimetersOrNull(): Double? =
    trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }

private fun Double.toInputText(): String = toString().removeSuffix(".0")

private fun eyeAxisUnit(centers: Pair<ImagePoint, ImagePoint>?): Pair<Double, Double>? {
    centers ?: return null
    val dx = centers.second.xPx - centers.first.xPx
    val dy = centers.second.yPx - centers.first.yPx
    val length = kotlin.math.hypot(dx, dy)
    if (!length.isFinite() || length <= 0.0) return null
    return dx / length to dy / length
}
