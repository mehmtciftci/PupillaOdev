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
import com.pupilla.pupillaodev.measure.BinocularPd
import com.pupilla.pupillaodev.measure.BinocularPdResult
import com.pupilla.pupillaodev.measure.CalibrationResult
import com.pupilla.pupillaodev.measure.QualityVerdict
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.QualityAnalysis
import java.util.Locale

private const val RESULT_WARNING = "Uygulama henüz geliştirme aşamasındadır. Ölçümlerde yüksek hata olabilir. Bu ön sonucu gözlük siparişi veya cam montajı için kullanmayın."

/** Displays the existing reference-comparison calculation without granting quality approval. */
@Composable
internal fun PdResultScreen(
    centers: IrisCenters?,
    irisFailureReason: String?,
    calibration: CalibrationResult.Success?,
    quality: QualityAnalysis?,
    cameraFacing: CameraFacing,
    exifValue: Int,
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
