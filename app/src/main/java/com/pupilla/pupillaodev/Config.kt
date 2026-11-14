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

    /**
     * GEÇİCİ, yalnızca arayüz: işaretleme ekranındaki yakınlaştırma sınırları (1.0 = tüm fotoğraf).
     * Ölçüm sonucunu etkilemez; en yüksek değer telefonda kullanılabilirliğe göre ayarlanmalı.
     */
    const val POINT_PICKER_MIN_ZOOM = 1.0
    const val POINT_PICKER_MAX_ZOOM = 8.0

    /** ISO/IEC 7810 ID-1 card height in mm (short edge); PROJECT_SPEC §2.3 reference card. */
    const val ID1_CARD_HEIGHT_MM = 53.98

    // GEÇİCİ, DOĞRULANMAMIŞ: otomatik kart tespiti/kenar iyileştirme eşikleri. Telefonda gerçek fotoğraflarla ayarlanmalı.
    /** Dörtgenden kalibrasyonda kısa kenarın beklenen 53,98 mm'den en çok sapabileceği oran (en-boy kapısı). */
    const val CARD_QUAD_ASPECT_TOLERANCE = 0.03
    /** Tespit için fotoğrafın uzun kenarı bu değere küçültülür (yalnız kaba arama; köşeler tam çözünürlükte iyileştirilir). */
    const val CARD_DETECT_MAX_SIDE_PX = 1200
    /** Kart adayı, görüntü alanının en az bu oranını kaplamalı. */
    const val CARD_DETECT_MIN_AREA_FRACTION = 0.02
    /** Kaba aday için kenar oranının 85,60/53,98'den en çok sapabileceği oran (perspektif payı dahil). */
    const val CARD_DETECT_ASPECT_TOLERANCE = 0.20
    /** Kenar iyileştirme: kenar başına örnek sayısı, uçlardan atlanan oran, arama yarıçapı (px, tam çözünürlük). */
    const val CARD_REFINE_SAMPLES_PER_EDGE = 40
    const val CARD_REFINE_EDGE_MARGIN_FRACTION = 0.15
    const val CARD_REFINE_SEARCH_RADIUS_PX = 12.0
    /** Kenar bulmak için gereken en düşük gri seviye farkı (0-255). */
    const val CARD_REFINE_MIN_CONTRAST = 8.0
    /** Doğru uydurmada kabul edilen en düşük örnek oranı ve en küçük aykırı değer eşiği (px). */
    const val CARD_REFINE_MIN_INLIER_FRACTION = 0.6
    const val CARD_REFINE_MIN_INLIER_PX = 0.75
    /** İyileştirilmiş kenar, kaba kenardan en çok bu kadar (derece) dönebilir. */
    const val CARD_REFINE_MAX_ANGLE_DEG = 10.0
    /** İkinci (dar) iyileştirme geçişinin arama yarıçapı (px). */
    const val CARD_REFINE_SECOND_PASS_RADIUS_PX = 4.0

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
