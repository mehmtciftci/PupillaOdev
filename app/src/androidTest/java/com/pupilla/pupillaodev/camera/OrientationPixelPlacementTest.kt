package com.pupilla.pupillaodev.camera

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.floor
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrientationPixelPlacementTest {
    @Test
    fun everyOrientationPlacesEachPixelWhereTheAffinePredicts() {
        val width = 4
        val height = 3
        val raw = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            for (y in 0 until height) {
                for (x in 0 until width) {
                    raw.setPixel(x, y, Color.rgb(10 + x * 30, 10 + y * 60, 100 + x + y))
                }
            }

            ExifOrientation.entries.forEach { orientation ->
                val transform = orientation.affine(width, height)
                val matrix = Matrix().apply { setValues(transform.toAndroidMatrixValues()) }
                val upright = Bitmap.createBitmap(raw, 0, 0, width, height, matrix, false)
                try {
                    assertEquals(orientation.uprightWidth(width, height), upright.width)
                    assertEquals(orientation.uprightHeight(width, height), upright.height)

                    for (y in 0 until height) {
                        for (x in 0 until width) {
                            val uprightX = floor(transform.mapX(x + 0.5, y + 0.5)).toInt()
                            val uprightY = floor(transform.mapY(x + 0.5, y + 0.5)).toInt()
                            assertEquals(
                                "$orientation source pixel ($x,$y)",
                                raw.getPixel(x, y),
                                upright.getPixel(uprightX, uprightY)
                            )
                        }
                    }
                } finally {
                    if (upright !== raw) upright.recycle()
                }
            }
        } finally {
            raw.recycle()
        }
    }
}
