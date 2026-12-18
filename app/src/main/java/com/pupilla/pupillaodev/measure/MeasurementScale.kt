package com.pupilla.pupillaodev.measure

import com.pupilla.pupillaodev.vision.ImageSpace

/** A per-photo scale. The source is retained so approximate iris scaling is never presented as card calibration. */
enum class MeasurementScaleSource { CARD, IRIS_ESTIMATE }

interface MeasurementScale {
    val mmPerPx: Double
    val imageSpace: ImageSpace
    val source: MeasurementScaleSource
}
