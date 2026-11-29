package com.pupilla.pupillaodev.ui.debug

import com.pupilla.pupillaodev.camera.CameraFacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerificationLogicTest {
    @Test fun galleryRecordDoesNotInventCameraOrCaptureRotation() {
        val line = formatRecordLine(
            CameraFacing.UNKNOWN, null, 1, "NORMAL", false,
            ObservedMirror.NOT_SET, ObservedEye468.NOT_SET,
        )
        assertTrue(line.contains("Kamera=BİLİNMİYOR (galeriden seçildi)"))
        assertTrue(line.contains("Ekran dönüşü=bilinmiyor"))
    }

    @Test fun conflictOnlyWhenObservationDisagreesWithExifFlag() {
        assertFalse(mirrorObservationConflicts(true, ObservedMirror.NOT_SET))
        assertFalse(mirrorObservationConflicts(false, ObservedMirror.NOT_SET))
        assertFalse(mirrorObservationConflicts(false, ObservedMirror.NOT_MIRRORED))
        assertTrue(mirrorObservationConflicts(true, ObservedMirror.NOT_MIRRORED))
        assertTrue(mirrorObservationConflicts(false, ObservedMirror.MIRRORED))
        assertFalse(mirrorObservationConflicts(true, ObservedMirror.MIRRORED))
    }

    @Test fun surfaceRotationMapsToDegreesAndRejectsUnknown() {
        assertEquals(0, surfaceRotationToDegrees(0))
        assertEquals(90, surfaceRotationToDegrees(1))
        assertEquals(180, surfaceRotationToDegrees(2))
        assertEquals(270, surfaceRotationToDegrees(3))
        assertEquals(-1, surfaceRotationToDegrees(7))
    }

    @Test fun recordLineContainsEveryObservedFieldVerbatim() {
        val line = formatRecordLine(
            CameraFacing.FRONT, 90, 6, "ROTATE_90_CW", false,
            ObservedMirror.NOT_MIRRORED, ObservedEye468.SUBJECT_RIGHT,
        )
        assertEquals(
            "Kamera=ÖN | Ekran dönüşü=90° | EXIF=6 (ROTATE_90_CW) | includesMirror=false | " +
                "R testi=R doğru okunuyor (aynasız) | 468=468 (kırmızı) benim SAĞ gözümde",
            line,
        )
    }
}
