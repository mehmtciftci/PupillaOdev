package com.pupilla.pupillaodev.ui.debug

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pupilla.pupillaodev.analysis.MeasurementFacade
import com.pupilla.pupillaodev.camera.CameraFacing
import com.pupilla.pupillaodev.measure.BinocularPdResult
import com.pupilla.pupillaodev.measure.MeasurementScale
import com.pupilla.pupillaodev.measure.MeasurementScaleSource
import com.pupilla.pupillaodev.measure.PoseResult
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.QualityAnalysis
import java.time.Instant
import java.util.Locale

/** Explicit research comparison. References are entered by the operator, never stored in source. */
@Composable
fun PdComparisonPanel(
    centers: IrisCenters?,
    calibration: MeasurementScale?,
    quality: QualityAnalysis?,
    cameraFacing: CameraFacing,
    exifValue: Int,
    trailingAction: (@Composable RowScope.() -> Unit)? = null,
    expanded: Boolean? = null,
    onExpandedChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    var localExpanded by remember { mutableStateOf(false) }
    val isExpanded = expanded ?: localExpanded
    var participantCode by remember { mutableStateOf("") }
    var captureNumber by remember { mutableStateOf("") }
    var firstReference by remember { mutableStateOf("") }
    var secondReference by remember { mutableStateOf("") }
    var copyStatus by remember { mutableStateOf("") }
    val comparisonTime = remember(centers) { Instant.now().toString() }

    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                val nextExpanded = !isExpanded
                localExpanded = nextExpanded
                onExpandedChange(nextExpanded)
            },
            modifier = if (trailingAction != null) Modifier.weight(1f) else Modifier,
        ) {
            Text(if (isExpanded) "Referans karşılaştırmasını gizle" else "Referansla PD karşılaştır")
        }
        trailingAction?.invoke(this)
    }
    if (!isExpanded) return

    Column {
        Text(RESULT_WARNING)

        if (centers == null) {
            Text("Karşılaştırma hesaplanamadı: iris merkezleri bulunamadı.")
            return@Column
        }
        val raw = MeasurementFacade.binocularPdRaw(centers, calibration)
        if (raw is BinocularPdResult.Failure) {
            Text("Karşılaştırma hesaplanamadı: ${raw.error.messageTr}")
            return@Column
        }
        raw as BinocularPdResult.Success
        Text("Ön ölçüm: ${decimal(raw.pdMm)} mm")
        OutlinedTextField(
            value = participantCode,
            onValueChange = { participantCode = it; copyStatus = "" },
            label = { Text("Anonim kişi kodu (K01, K02, K03)") },
            singleLine = true,
        )
        OutlinedTextField(
            value = captureNumber,
            onValueChange = { captureNumber = it; copyStatus = "" },
            label = { Text("Bu kişinin çekim numarası") },
            singleLine = true,
        )
        OutlinedTextField(
            value = firstReference,
            onValueChange = { firstReference = it; copyStatus = "" },
            label = { Text("Pupillometre 1. ölçüm (mm)") },
            singleLine = true,
        )
        OutlinedTextField(
            value = secondReference,
            onValueChange = { secondReference = it; copyStatus = "" },
            label = { Text("Pupillometre 2. ölçüm (mm)") },
            singleLine = true,
        )
        val reference1 = positiveNumber(firstReference)
        val reference2 = positiveNumber(secondReference)
        val referenceMean = if (reference1 != null && reference2 != null)
            reference1 / 2.0 + reference2 / 2.0 else null
        val code = participantCode.trim().uppercase(Locale.ROOT)
        val codeValid = code.matches(Regex("K[0-9]+"))
        val repeat = captureNumber.trim().toIntOrNull()?.takeIf { it > 0 }
        if (referenceMean != null) {
            Text("Referans ortalaması: ${decimal(referenceMean)} mm")
            Text("Fark (uygulama − referans): ${decimal(raw.pdMm - referenceMean)} mm")
            Text("Kabul toleransı henüz belirlenmedi.")
        } else {
            Text("İki referans için sonlu, sıfırdan büyük mm değerleri girin.")
        }
        Button(
            enabled = referenceMean != null && codeValid && repeat != null,
            onClick = {
                val m = quality?.measurements
                val pose = (m?.pose as? PoseResult.Success)?.pose
                val headers = listOf(
                    "participant_code", "capture_number", "comparison_at_utc", "reference_1_mm",
                    "reference_2_mm", "reference_mean_mm", "raw_pd_mm", "difference_mm",
                    "quality_verdict", "rejections", "incomplete_checks", "camera", "exif",
                    "calibration_source", "card_mm_per_px", "iris_scale_mm_per_px", "iris_distance_px", "yaw_deg", "pitch_deg", "roll_deg",
                    "eye_aperture_ratio", "mean_luma", "laplacian_variance",
                )
                val values = listOf(
                    code, repeat, comparisonTime, reference1, reference2, referenceMean,
                    raw.pdMm, raw.pdMm - requireNotNull(referenceMean),
                    quality?.report?.verdict ?: "UNAVAILABLE",
                    quality?.report?.rejections?.joinToString("|") ?: "UNAVAILABLE",
                    quality?.report?.incompleteChecks?.joinToString("|") ?: "UNAVAILABLE",
                    cameraFacing.name, exifValue, calibration?.source,
                    calibration?.takeIf { it.source == com.pupilla.pupillaodev.measure.MeasurementScaleSource.CARD }?.mmPerPx,
                    calibration?.takeIf { it.source == com.pupilla.pupillaodev.measure.MeasurementScaleSource.IRIS_ESTIMATE }?.mmPerPx,
                    raw.pdPx,
                    pose?.yawDeg, pose?.pitchDeg, pose?.rollDeg, m?.minEyeApertureRatio,
                    m?.meanLuma, m?.laplacianVariance,
                )
                val csv = headers.joinToString(",") + "\n" + values.joinToString(",") {
                    "\"" + (it?.toString() ?: "").replace("\"", "\"\"") + "\""
                }
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("PD araştırma karşılaştırması", csv))
                copyStatus = "Karşılaştırma panoya kopyalandı. Yeni çekimden önce kendi notlarına yapıştır."
            },
        ) { Text("Karşılaştırmayı kopyala") }
        Text("Kalıcı kayıt henüz yok. Bu alanlar ekran kapanınca sıfırlanır. Kopyalamadan yeni çekime geçmeyin.")
        if (copyStatus.isNotEmpty()) Text(copyStatus)
    }
}

private fun positiveNumber(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }

private fun decimal(value: Double): String =
    String.format(Locale.forLanguageTag("tr-TR"), "%.2f", value)
