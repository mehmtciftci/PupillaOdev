package com.pupilla.pupillaodev.ui.debug

/** Surface.ROTATION_0..3 are the ints 0..3. Unknown values return -1 (never guessed). */
fun surfaceRotationToDegrees(surfaceRotation: Int): Int = when (surfaceRotation) {
    0 -> 0
    1 -> 90
    2 -> 180
    3 -> 270
    else -> -1
}

