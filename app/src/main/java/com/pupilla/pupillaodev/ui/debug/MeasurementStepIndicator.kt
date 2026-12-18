package com.pupilla.pupillaodev.ui.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun MeasurementStepIndicator(activeStep: Int, modifier: Modifier = Modifier) {
    val steps = listOf("Çerçeve", "Fotoğraf", "İşaretleme", "Sonuç")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        steps.forEachIndexed { index, title ->
            val active = index + 1 == activeStep
            Text(
                text = "${index + 1} · $title",
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 4.dp, vertical = 9.dp),
                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
