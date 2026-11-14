package com.pupilla.pupillaodev.ui.debug

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pupilla.pupillaodev.measure.PoseResult
import com.pupilla.pupillaodev.vision.QualityAnalysis
import java.util.Locale

/** Temporary M3 debug panel: raw values for axis/sign verification and threshold tuning. */
@Composable
fun PoseQualityPanel(analysis: QualityAnalysis?) {
    Spacer(Modifier.height(8.dp))
    Text("M3 poz ve kalite (geçici debug)")
    if (analysis == null) {
        Text("Poz/kalite hesaplanmadı: yüz yok veya model hatası.")
        return
    }
    val m = analysis.measurements
    when (val p = m.pose) {
        is PoseResult.Success ->
            Text("Yaw / Pitch / Roll: ${f(p.pose.yawDeg)}° / ${f(p.pose.pitchDeg)}° / ${f(p.pose.rollDeg)}° | matris düzeni: ${p.layout}")
        is PoseResult.Failure -> Text("Poz hesaplanamadı: ${p.reason} — ${p.detail}")
        null -> Text("Dönüşüm matrisi modelden gelmedi.")
    }
    Text("Göz açıklığı oranı (iki gözün küçüğü): ${f(m.minEyeApertureRatio)}")
    Text("Ortalama parlaklık (0-255): ${f(m.meanLuma)}")
    Text("Laplace varyansı (bulanıklık): ${f(m.laplacianVariance)}")
    Text("Karar: ${analysis.report.verdict}")
    Text("Ret nedenleri: ${analysis.report.rejections.joinToString().ifEmpty { "yok" }}")
    Text("Eşiği tanımsız/ölçülemeyen kontroller: ${analysis.report.incompleteChecks.joinToString().ifEmpty { "yok" }}")
}

private fun f(v: Double?): String = v?.let { String.format(Locale.US, "%.2f", it) } ?: "ölçülemedi"
