package com.pupilla.pupillaodev.ui.calibration

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pupilla.pupillaodev.camera.OrientedImage
import com.pupilla.pupillaodev.ui.debug.MeasurementStepIndicator
import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.IrisEyeAssignment
import com.pupilla.pupillaodev.vision.SubjectEye

/** Lets the user review and correct detected iris centers in the original photo coordinate space. */
@Composable
fun IrisCenterReviewScreen(
    image: OrientedImage,
    automaticCenters: IrisCenters,
    centers: IrisCenters,
    onCentersChanged: (IrisCenters) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    var selectedEye by remember(image) { mutableStateOf(SubjectEye.RIGHT) }
    val automaticPoints = listOf(automaticCenters.landmark468, automaticCenters.landmark473)
    val currentPoints = listOf(centers.landmark468, centers.landmark473)
    val rightPoint = IrisEyeAssignment.subjectRightIris(
        centers, imageIsMirrored = image.sourceOrientation.includesMirror,
    )
    val leftPoint = IrisEyeAssignment.subjectLeftIris(
        centers, imageIsMirrored = image.sourceOrientation.includesMirror,
    )
    val selectedPoint = if (selectedEye == SubjectEye.RIGHT) rightPoint else leftPoint
    val selectedIndex = currentPoints.indexOfFirst { it === selectedPoint }.takeIf { it >= 0 } ?: 0
    val pointColors = currentPoints.mapIndexed { index, _ ->
        when {
            currentPoints[index] === rightPoint -> Color(0xFFE53935)
            currentPoints[index] === leftPoint -> Color(0xFF1976D2)
            else -> Color.Gray
        }
    }
    val pointLabels = pointColors.map { if (it == Color(0xFFE53935)) "Sağ" else "Sol" }

    fun updateSelected(point: ImagePoint) {
        if (!point.isInsideImage) return
        val changed = currentPoints.toMutableList().also { it[selectedIndex] = point }
        onCentersChanged(IrisCenters(changed[0], changed[1]))
    }

    fun shiftSelected(dxPx: Double, dyPx: Double) {
        val point = currentPoints[selectedIndex]
        updateSelected(
            ImagePoint(
                xPx = (point.xPx + dxPx).coerceIn(0.0, point.imageSpace.width.toDouble()),
                yPx = (point.yPx + dyPx).coerceIn(0.0, point.imageSpace.height.toDouble()),
                imageSpace = point.imageSpace,
            )
        )
    }

    val centersValid = centers.bothInsideImage && centers.landmark468 != centers.landmark473
    Column(
        modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MeasurementStepIndicator(3, Modifier.fillMaxWidth())
        Text("Göz merkezlerini kontrol edin", style = MaterialTheme.typography.titleLarge)
        Text("Yakınlaştırıp işareti fotoğrafa dokunarak düzeltin veya oklarla 1 piksel oynatın.")

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (selectedEye == SubjectEye.RIGHT) Button(onClick = { selectedEye = SubjectEye.RIGHT }, Modifier.weight(1f)) {
                Text("Sağ göz")
            } else OutlinedButton(onClick = { selectedEye = SubjectEye.RIGHT }, Modifier.weight(1f)) {
                Text("Sağ göz")
            }
            if (selectedEye == SubjectEye.LEFT) Button(onClick = { selectedEye = SubjectEye.LEFT }, Modifier.weight(1f)) {
                Text("Sol göz")
            } else OutlinedButton(onClick = { selectedEye = SubjectEye.LEFT }, Modifier.weight(1f)) {
                Text("Sol göz")
            }
        }

        ImagePointPicker(
            image = image,
            points = currentPoints,
            onPointTapped = ::updateSelected,
            onTapOutsideImage = {},
            modifier = Modifier.weight(1f).fillMaxWidth(),
            showMagnifier = true,
            focusPointIndex = selectedIndex,
            connectFirstPair = false,
            connectSecondPair = false,
            pointColors = pointColors,
            pointLabels = pointLabels,
            selectedPointIndex = selectedIndex,
            ignoreMagnifierTaps = true,
        )

        Text(
            "${if (selectedEye == SubjectEye.RIGHT) "Sağ" else "Sol"} göz: " +
                "${String.format(java.util.Locale.forLanguageTag("tr-TR"), "%.1f", currentPoints[selectedIndex].xPx)}, " +
                "${String.format(java.util.Locale.forLanguageTag("tr-TR"), "%.1f", currentPoints[selectedIndex].yPx)} px",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                OutlinedButton(onClick = { shiftSelected(0.0, -1.0) }) { Text("↑") }
                Row {
                    OutlinedButton(onClick = { shiftSelected(-1.0, 0.0) }) { Text("←") }
                    OutlinedButton(onClick = { shiftSelected(0.0, 1.0) }) { Text("↓") }
                    OutlinedButton(onClick = { shiftSelected(1.0, 0.0) }) { Text("→") }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { updateSelected(automaticPoints[selectedIndex]) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Otomatik noktaya dön") }
                Text("Yakınlaştırmak için iki parmakla büyütün.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("Geri") }
            Button(onClick = onNext, enabled = centersValid, modifier = Modifier.weight(1f)) { Text("Sonraki") }
        }
        if (!centersValid) Text("İki göz merkezi fotoğraf içinde ve birbirinden ayrı olmalı.")
    }
}
