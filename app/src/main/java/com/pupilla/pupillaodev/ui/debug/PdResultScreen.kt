package com.pupilla.pupillaodev.ui.debug

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pupilla.pupillaodev.camera.CameraFacing
import com.pupilla.pupillaodev.camera.ExifOrientation
import com.pupilla.pupillaodev.measure.BinocularPd
import com.pupilla.pupillaodev.measure.BinocularPdResult
import com.pupilla.pupillaodev.measure.CalibrationResult
import com.pupilla.pupillaodev.measure.FittingHeight
import com.pupilla.pupillaodev.measure.FittingHeightResult
import com.pupilla.pupillaodev.measure.MonocularPd
import com.pupilla.pupillaodev.measure.MonocularPdError
import com.pupilla.pupillaodev.measure.MonocularPdResult
import com.pupilla.pupillaodev.measure.FacialMidlineLandmarks
import com.pupilla.pupillaodev.measure.QualityVerdict
import com.pupilla.pupillaodev.ui.calibration.FittingHeightSelection
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.ImageSpace
import com.pupilla.pupillaodev.vision.NormalizedLandmark
import com.pupilla.pupillaodev.vision.QualityAnalysis
import java.util.Locale

internal const val RESULT_WARNING = "Uygulama geliştirme aşamasındadır. Ölçüm hatalı olabilir; gözlük siparişi veya cam montajı için kullanmayın."

/** Displays the existing reference-comparison calculation without granting quality approval. */
@Composable
internal fun PdResultScreen(
    centers: IrisCenters?,
    irisFailureReason: String?,
    landmarks: List<NormalizedLandmark>?,
    imageSpace: ImageSpace,
    imageIsMirrored: Boolean,
    calibration: CalibrationResult.Success?,
    fittingHeightSelection: FittingHeightSelection?,
    quality: QualityAnalysis?,
    cameraFacing: CameraFacing,
    exifValue: Int,
    onMarkFittingHeight: () -> Unit,
    onBack: () -> Unit,
    onRecalibrate: () -> Unit,
    onNewMeasurement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var copyStatus by remember(centers, calibration) { mutableStateOf("") }
    BackHandler(onBack = onBack)
    Column(
        modifier.fillMaxSize().safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Ölçüm sonucu", style = MaterialTheme.typography.headlineMedium)
        Text("İki göz bebeği arasındaki toplam mesafe (binoküler PD)")

        // Reuse the established calculations. Rejected photos still produce no numeric result.
        val result = centers?.let {
            if (quality?.report?.verdict == QualityVerdict.REJECTED) {
                BinocularPd.measure(it, calibration, quality.report.verdict)
            } else {
                BinocularPd.calculateForValidation(it, calibration)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (result) {
                    is BinocularPdResult.Success -> {
                        Text(
                            "${String.format(Locale.forLanguageTag("tr-TR"), "%.2f", result.pdMm)} mm",
                            style = MaterialTheme.typography.displayMedium,
                        )
                        Text("Ön sonuç • doğruluğu henüz doğrulanmadı")
                        if (quality?.report?.verdict != QualityVerdict.ACCEPTED) {
                            Text("Fotoğraf kalitesi henüz onaylanmadı.")
                        }
                    }
                    is BinocularPdResult.Failure -> Text("Ölçülemedi: ${result.error.messageTr}")
                    null -> Text("Ölçülemedi: ${irisFailureReason ?: "İris merkezleri bulunamadı."}")
                }
            }
        }

        val monocularResult = when {
            centers == null -> MonocularPdResult.Failure(MonocularPdError.IRIS_CENTERS_MISSING)
            quality?.report?.verdict == QualityVerdict.REJECTED ->
                MonocularPdResult.Failure(MonocularPdError.QUALITY_REJECTED)
            calibration == null ->
                MonocularPdResult.Failure(MonocularPdError.CARD_CALIBRATION_REQUIRED)
            calibration.imageSpace !== imageSpace ->
                MonocularPdResult.Failure(MonocularPdError.DIFFERENT_IMAGES)
            else -> {
                val midline = landmarks?.let {
                    FacialMidlineLandmarks.extractVerifiedMidline(it, imageSpace)
                }
                if (midline == null) {
                    MonocularPdResult.Failure(MonocularPdError.MIDLINE_UNVERIFIED)
                } else {
                    val measured = MonocularPd.measureFromCenters(
                        centers = centers,
                        midlinePointA = midline.first,
                        midlinePointB = midline.second,
                        mmPerPx = calibration.mmPerPx,
                        imageIsMirrored = imageIsMirrored,
                    )
                    if (measured is MonocularPdResult.Success &&
                        !measured.irisesOnOppositeSidesOfMidline
                    ) {
                        MonocularPdResult.Failure(MonocularPdError.IRISES_NOT_ON_OPPOSITE_SIDES)
                    } else {
                        measured
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Monoküler PD", style = MaterialTheme.typography.titleMedium)
                when (monocularResult) {
                    is MonocularPdResult.Success -> {
                        Text("Sağ: ${String.format(Locale.forLanguageTag("tr-TR"), "%.2f", monocularResult.rightPdMm)} mm")
                        Text("Sol: ${String.format(Locale.forLanguageTag("tr-TR"), "%.2f", monocularResult.leftPdMm)} mm")
                        Text("Toplam ile binoküler PD arasındaki fark: ${String.format(Locale.forLanguageTag("tr-TR"), "%.2f", monocularResult.absDifferenceMm)} mm")
                        Text("Ön sonuç • doğruluğu henüz doğrulanmadı")
                        if (quality?.report?.verdict != QualityVerdict.ACCEPTED) {
                            Text("Fotoğraf kalitesi henüz onaylanmadı.")
                        }
                    }
                    is MonocularPdResult.Failure -> Text("Ölçülemedi: ${monocularResult.error.messageTr}")
                }
            }
        }

        val fittingHeightResult = FittingHeight.measureBoth(
            centers = centers,
            rightFrameBottomPointA = fittingHeightSelection?.rightBottomA,
            rightFrameBottomPointB = fittingHeightSelection?.rightBottomB,
            leftFrameBottomPointA = fittingHeightSelection?.leftBottomA,
            leftFrameBottomPointB = fittingHeightSelection?.leftBottomB,
            calibration = calibration,
            imageIsMirrored = imageIsMirrored,
            qualityVerdict = quality?.report?.verdict,
        )
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Proje tanımına göre montaj yüksekliği", style = MaterialTheme.typography.titleMedium)
                when (fittingHeightResult) {
                    is FittingHeightResult.Success -> {
                        Text("Sağ cam: ${String.format(Locale.forLanguageTag("tr-TR"), "%.2f", fittingHeightResult.right.heightMm)} mm")
                        Text("Sol cam: ${String.format(Locale.forLanguageTag("tr-TR"), "%.2f", fittingHeightResult.left.heightMm)} mm")
                        Text("Ön sonuç • doğruluğu henüz doğrulanmadı")
                        if (quality?.report?.verdict != QualityVerdict.ACCEPTED) {
                            Text("Fotoğraf kalitesi henüz onaylanmadı.")
                        }
                        Text("İris merkezinden çerçeve alt çizgisine dik uzaklıktır; geleneksel dikey montaj yüksekliğiyle aynı değildir.")
                        Text("Kart, göz ve çerçeve farklı derinlikteyse 2D ölçek perspektif/paralaks hatasını gidermez.")
                    }
                    is FittingHeightResult.Failure -> Text("Ölçülemedi: ${fittingHeightResult.error.messageTr}")
                }
                OutlinedButton(
                    enabled = centers != null && calibration != null && quality?.report?.verdict != QualityVerdict.REJECTED,
                    onClick = onMarkFittingHeight,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (fittingHeightSelection == null) "Çerçeve alt noktalarını işaretle"
                        else "Çerçeve noktalarını yeniden işaretle"
                    )
                }
            }
        }

        Text(RESULT_WARNING)
        Text("Kartın gözlerden farklı derinlikte olması ölçümü etkileyebilir.")

        Button(
            enabled = result is BinocularPdResult.Success,
            onClick = {
                if (result is BinocularPdResult.Success) {
                    val pdText = String.format(Locale.forLanguageTag("tr-TR"), "%.2f", result.pdMm)
                    val qualityText = if (quality?.report?.verdict == QualityVerdict.ACCEPTED)
                        "Fotoğraf kalite kontrolünden geçti." else "Fotoğraf kalitesi henüz onaylanmadı."
                    val text = "Binoküler PD: $pdText mm\nÖn sonuç - doğruluğu henüz doğrulanmadı.\n$qualityText\n\n$RESULT_WARNING\nKartın gözlerden farklı derinlikte olması ölçümü etkileyebilir."
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("PupilÖlç ön ölçüm sonucu", text))
                        copyStatus = "Sonuç ve uyarı kopyalandı."
                    } else {
                        copyStatus = "Sonuç kopyalanamadı."
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Sonucu kopyala") }
        if (copyStatus.isNotEmpty()) Text(copyStatus)

        Button(onClick = onNewMeasurement, modifier = Modifier.fillMaxWidth()) {
            Text("Yeni ölçüm yap")
        }
        Text("Yeni ölçüme geçince bu ekrandaki geçici bilgiler sıfırlanır. Saklamak istediğiniz sonucu önce kopyalayın.")

        Button(onClick = onRecalibrate, modifier = Modifier.fillMaxWidth()) {
            Text("Kalibrasyonu yeniden yap")
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text("Fotoğrafa dön")
        }
        PdComparisonPanel(centers, calibration, quality, cameraFacing, exifValue)
    }
}
