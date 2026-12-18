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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.pupilla.pupillaodev.camera.OrientedImage
import com.pupilla.pupillaodev.measure.CalibrationResult
import com.pupilla.pupillaodev.measure.FittingHeight
import com.pupilla.pupillaodev.measure.FittingHeightResult
import com.pupilla.pupillaodev.measure.QualityVerdict
import com.pupilla.pupillaodev.vision.ImagePoint
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.IrisEyeAssignment
import java.util.Locale

data class FittingHeightSelection(
    val rightBottomA: ImagePoint,
    val rightBottomB: ImagePoint,
    val leftBottomA: ImagePoint,
    val leftBottomB: ImagePoint,
) {
    init {
        val space = rightBottomA.imageSpace
        require(
            rightBottomB.imageSpace === space &&
                leftBottomA.imageSpace === space &&
                leftBottomB.imageSpace === space
        ) { "Frame bottom points must belong to the same image space." }
    }
}

private val FRAME_PROMPTS = listOf(
    "1/4: Öznenin SAĞ camının alt kenarından 1. noktaya dokunun.",
    "2/4: Öznenin SAĞ camının alt kenarından 2. noktaya dokunun.",
    "3/4: Öznenin SOL camının alt kenarından 1. noktaya dokunun.",
    "4/4: Öznenin SOL camının alt kenarından 2. noktaya dokunun.",
)

private val TR_LOCALE = Locale.forLanguageTag("tr-TR")

/**
 * Frame bottom-rim marking screen (Faz 6, M4): reuses [ImagePointPicker] and [ViewToImageTransform]
 * on the unmirrored EXIF-oriented photo so right/left frame lines share the exact measurement [ImageSpace].
 */
@Composable
fun FittingHeightScreen(
    image: OrientedImage,
    centers: IrisCenters?,
    calibration: CalibrationResult.Success?,
    qualityVerdict: QualityVerdict?,
    initialSelection: FittingHeightSelection?,
    onConfirmed: (FittingHeightSelection) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onCancel)
    val points = remember(image, initialSelection) {
        mutableStateListOf<ImagePoint>().apply {
            val existing = initialSelection?.takeIf { it.rightBottomA.imageSpace === image.imageSpace }
            if (existing != null) {
                add(existing.rightBottomA)
                add(existing.rightBottomB)
                add(existing.leftBottomA)
                add(existing.leftBottomB)
            }
        }
    }
    var notice by remember(image) { mutableStateOf<String?>(null) }

    val imageIsMirrored = image.sourceOrientation.includesMirror
    val referenceMarkers = remember(centers, imageIsMirrored) {
        if (centers == null) {
            emptyList()
        } else {
            val right = IrisEyeAssignment.subjectRightIris(centers, imageIsMirrored = imageIsMirrored)
            val left = IrisEyeAssignment.subjectLeftIris(centers, imageIsMirrored = imageIsMirrored)
            buildList {
                if (right != null) add(right to "Sağ")
                if (left != null) add(left to "Sol")
            }
        }
    }

    val selection = if (points.size == FRAME_PROMPTS.size) {
        FittingHeightSelection(points[0], points[1], points[2], points[3])
    } else {
        null
    }
    val previewResult: FittingHeightResult? = selection?.let { sel ->
        FittingHeight.measureBoth(
            centers = centers,
            rightFrameBottomPointA = sel.rightBottomA,
            rightFrameBottomPointB = sel.rightBottomB,
            leftFrameBottomPointA = sel.leftBottomA,
            leftFrameBottomPointB = sel.leftBottomB,
            calibration = calibration,
            imageIsMirrored = imageIsMirrored,
            qualityVerdict = qualityVerdict,
        )
    }

    val instruction = when {
        points.size < FRAME_PROMPTS.size -> FRAME_PROMPTS[points.size]
        previewResult is FittingHeightResult.Failure -> "Ölçülemedi: ${previewResult.error.messageTr}"
        else -> "Dört nokta seçildi."
    }

    val pickerContent by rememberUpdatedState<@Composable (Modifier) -> Unit>({ pickerModifier ->
        Box(pickerModifier) {
            ImagePointPicker(
                image = image,
                points = points,
                onPointTapped = { p ->
                    if (points.size >= FRAME_PROMPTS.size) {
                        notice = "Dört nokta seçili; değiştirmek için “Son noktayı geri al” veya “Sıfırla” kullanın."
                    } else {
                        points.add(p)
                        notice = null
                    }
                },
                onTapOutsideImage = { notice = "Dokunuş fotoğrafın dışında kaldı; nokta eklenmedi." },
                modifier = Modifier.fillMaxSize(),
                referenceMarkers = referenceMarkers,
            )
        }
    })
    val photoPicker = remember(image) {
        movableContentOf<Modifier> { pickerModifier -> pickerContent(pickerModifier) }
    }

    val header: @Composable () -> Unit = {
        Text("Proje tanımına göre montaj yüksekliği")
        Text(instruction)
        Text("Yakınlaştırıp kaydırarak cam alt kenarındaki iki noktayı işaretleyin. Yeşil etiketler öznenin Sağ/Sol gözünü gösterir.")
        notice?.let { Text(it) }
        Spacer(Modifier.height(8.dp))
    }

    val controls: @Composable (Modifier) -> Unit = { resultModifier ->
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().then(resultModifier)) {
            points.forEachIndexed { i, p ->
                val sideLabel = if (i < 2) "Sağ cam ${i + 1}" else "Sol cam ${i - 1}"
                Text("$sideLabel: ${fmtPt(p.xPx)}, ${fmtPt(p.yPx)} piksel")
            }
            when (previewResult) {
                is FittingHeightResult.Success -> {
                    Text(
                        "Ön sonuç — Sağ cam: ${fmtMm(previewResult.right.heightMm)} mm " +
                            "(${fmtPt(previewResult.right.heightPx)} px)"
                    )
                    Text(
                        "Ön sonuç — Sol cam: ${fmtMm(previewResult.left.heightMm)} mm " +
                            "(${fmtPt(previewResult.left.heightPx)} px)"
                    )
                    Text("Kart, göz ve çerçeve farklı derinlikteyse 2D ölçek perspektif/paralaks hatasını gidermez.")
                }
                is FittingHeightResult.Failure -> Text("Ölçülemedi: ${previewResult.error.messageTr}")
                null -> Unit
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
                enabled = previewResult is FittingHeightResult.Success,
                onClick = { selection?.let(onConfirmed) },
            ) { Text("Noktaları onayla") }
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
            controls(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()))
        }
    }
}

private fun fmtPt(v: Double): String = String.format(TR_LOCALE, "%.1f", v)
private fun fmtMm(v: Double): String = String.format(TR_LOCALE, "%.2f", v)
