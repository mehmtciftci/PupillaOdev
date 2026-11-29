package com.pupilla.pupillaodev.ui.debug

import org.junit.Assert.assertEquals
import org.junit.Test

class VerificationLogicTest {
    @Test fun surfaceRotationMapsToDegreesAndRejectsUnknown() {
        assertEquals(0, surfaceRotationToDegrees(0))
        assertEquals(90, surfaceRotationToDegrees(1))
        assertEquals(180, surfaceRotationToDegrees(2))
        assertEquals(270, surfaceRotationToDegrees(3))
        assertEquals(-1, surfaceRotationToDegrees(7))
    }

}
