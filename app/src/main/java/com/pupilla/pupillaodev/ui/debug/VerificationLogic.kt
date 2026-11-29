package com.pupilla.pupillaodev.ui.debug

import com.pupilla.pupillaodev.camera.CameraFacing

/** What the user saw when reading the R paper on the upright photo. Never feeds measurements. */
enum class ObservedMirror(val label: String) {
    NOT_SET("Seçilmedi"),
    NOT_MIRRORED("R doğru okunuyor (aynasız)"),
    MIRRORED("R ters görünüyor (aynalı)"),
}

/** Which subject eye the user judged index 468 (red) to sit on. Never feeds IrisEyeAssignment. */
enum class ObservedEye468(val label: String) {
    NOT_SET("Seçilmedi"),
    SUBJECT_RIGHT("468 (kırmızı) benim SAĞ gözümde"),
    SUBJECT_LEFT("468 (kırmızı) benim SOL gözümde"),
}

/** Compares an EXIF-only expectation with the user's observation; it does not prove pixel handedness. */
fun mirrorObservationConflicts(exifIncludesMirror: Boolean, observed: ObservedMirror): Boolean =
    when (observed) {
        ObservedMirror.NOT_SET -> false
        ObservedMirror.NOT_MIRRORED -> exifIncludesMirror
        ObservedMirror.MIRRORED -> !exifIncludesMirror
    }

/** Surface.ROTATION_0..3 are the ints 0..3. Unknown values return -1 (never guessed). */
fun surfaceRotationToDegrees(surfaceRotation: Int): Int = when (surfaceRotation) {
    0 -> 0
    1 -> 90
    2 -> 180
    3 -> 270
    else -> -1
}

/** One line to paste by hand into PROGRESS.md. The screen does not persist it. */
fun formatRecordLine(
    facing: CameraFacing,
    displayRotationDegrees: Int?,
    exifValue: Int,
    exifName: String,
    includesMirror: Boolean,
    observedMirror: ObservedMirror,
    observedEye: ObservedEye468,
): String {
    val cam = facing.labelTr
    val rotation = displayRotationDegrees?.let { "$it°" } ?: "bilinmiyor"
    return "Kamera=$cam | Ekran dönüşü=$rotation | EXIF=$exifValue ($exifName) | " +
        "includesMirror=$includesMirror | R testi=${observedMirror.label} | 468=${observedEye.label}"
}
