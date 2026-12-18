package com.pupilla.pupillaodev

import com.pupilla.pupillaodev.measure.QualityThresholds

/**
 * Application-wide configuration values backed by the project specification.
 * Measurement thresholds belong here only after they have an agreed source.
 */
object Config {
    /** Minimum Android API level required by PROJECT_SPEC.md. */
    const val MIN_SUPPORTED_ANDROID_API = 26

    /**
     * TEMPORARY, display-only debug texture cap. It never changes the measurement bitmap.
     * The target device's GPU texture limit must be checked during phone verification.
     */
    const val DEBUG_OVERLAY_MAX_IMAGE_SIDE_PX = 2048

    /** ISO/IEC 7810 ID-1 card width in mm (long edge); PROJECT_SPEC §2.3 primary calibration reference. */
    const val ID1_CARD_WIDTH_MM = 85.60

    /** Approximate population reference in PROJECT_SPEC §2.3; Google Research, MediaPipe Iris (2020). */
    const val IRIS_REFERENCE_DIAMETER_MM = 11.7

    /** Temporary starter-overlay heuristics copied from the inspected website's guide-placement code. */
    const val FRAME_GUIDE_BOTTOM_OFFSET_LENS_RATIO = 0.4
    const val FRAME_GUIDE_BOTTOM_OFFSET_MM = 3.0

    /** Website guide spans in mm, converted to pixels by the iris-derived px/mm estimate; display only. */
    const val FRAME_GUIDE_TEMPLE_TOP_MM = 26.0
    const val FRAME_GUIDE_TEMPLE_BOTTOM_MM = 5.0
    const val FRAME_GUIDE_BOTTOM_INNER_GAP_MM = 2.0

    /**
     * GEÇİCİ, yalnızca arayüz: işaretleme ekranındaki yakınlaştırma sınırları (1.0 = tüm fotoğraf).
     * Ölçüm sonucunu etkilemez; en yüksek değer telefonda kullanılabilirliğe göre ayarlanmalı.
     */
    const val POINT_PICKER_MIN_ZOOM = 1.0
    const val POINT_PICKER_MAX_ZOOM = 8.0

    /**
     * GEÇİCİ, GERÇEK ÖLÇÜMLE AYARLANMALI. Hiçbir eşik için kaynak/ölçüm yok, bu yüzden hepsi null:
     * herhangi biri null iken kalite kapısı ACCEPTED vermez, UNDETERMINED verir.
     * Değerler yalnızca telefondaki gerçek ölçümlerden sonra, kullanıcı/danışman kararıyla yazılır.
     */
    val QUALITY_THRESHOLDS = QualityThresholds(
        maxAbsYawDeg = null,
        maxAbsPitchDeg = null,
        maxAbsRollDeg = null,
        minEyeApertureRatio = null,
        minMeanLuma = null,
        minLaplacianVariance = null,
    )
}
