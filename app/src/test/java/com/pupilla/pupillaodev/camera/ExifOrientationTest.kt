package com.pupilla.pupillaodev.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.hypot

class ExifOrientationTest {
    private val rawWidth = 4000
    private val rawHeight = 3000
    private val rawX = 1000.0
    private val rawY = 500.0

    @Test
    fun allEightOrientationsMapKnownPointAndDimensions() {
        val expected = mapOf(
            ExifOrientation.NORMAL to Triple(1000.0, 500.0, ImageSize(4000, 3000)),
            ExifOrientation.FLIP_HORIZONTAL to Triple(3000.0, 500.0, ImageSize(4000, 3000)),
            ExifOrientation.ROTATE_180 to Triple(3000.0, 2500.0, ImageSize(4000, 3000)),
            ExifOrientation.FLIP_VERTICAL to Triple(1000.0, 2500.0, ImageSize(4000, 3000)),
            ExifOrientation.TRANSPOSE to Triple(500.0, 1000.0, ImageSize(3000, 4000)),
            ExifOrientation.ROTATE_90_CW to Triple(2500.0, 1000.0, ImageSize(3000, 4000)),
            ExifOrientation.TRANSVERSE to Triple(2500.0, 3000.0, ImageSize(3000, 4000)),
            ExifOrientation.ROTATE_270_CW to Triple(500.0, 3000.0, ImageSize(3000, 4000))
        )

        expected.forEach { (orientation, result) ->
            val affine = orientation.affine(rawWidth, rawHeight)
            assertEquals("x for $orientation", result.first, affine.mapX(rawX, rawY), 1e-9)
            assertEquals("y for $orientation", result.second, affine.mapY(rawX, rawY), 1e-9)
            assertEquals(result.third.width, orientation.uprightWidth(rawWidth, rawHeight))
            assertEquals(result.third.height, orientation.uprightHeight(rawWidth, rawHeight))
            assertEquals(9, affine.toAndroidMatrixValues().size)
        }
    }

    @Test
    fun everyRawCornerMapsToAnUprightImageCorner() {
        val rawCorners = listOf(
            0.0 to 0.0,
            rawWidth.toDouble() to 0.0,
            0.0 to rawHeight.toDouble(),
            rawWidth.toDouble() to rawHeight.toDouble()
        )
        ExifOrientation.entries.forEach { orientation ->
            val affine = orientation.affine(rawWidth, rawHeight)
            val uprightWidth = orientation.uprightWidth(rawWidth, rawHeight).toDouble()
            val uprightHeight = orientation.uprightHeight(rawWidth, rawHeight).toDouble()
            rawCorners.forEach { (x, y) ->
                val mappedX = affine.mapX(x, y)
                val mappedY = affine.mapY(x, y)
                assertEquals(true, mappedX == 0.0 || mappedX == uprightWidth)
                assertEquals(true, mappedY == 0.0 || mappedY == uprightHeight)
            }
        }
    }

    @Test
    fun determinantIdentifiesMirrorOrientations() {
        val mirrored = setOf(
            ExifOrientation.FLIP_HORIZONTAL,
            ExifOrientation.FLIP_VERTICAL,
            ExifOrientation.TRANSPOSE,
            ExifOrientation.TRANSVERSE
        )
        ExifOrientation.entries.forEach { orientation ->
            val expected = if (orientation in mirrored) -1.0 else 1.0
            assertEquals(expected, orientation.affine(rawWidth, rawHeight).determinant, 1e-9)
        }
    }

    @Test
    fun includesMirrorMatchesNegativeAffineDeterminantForAllExifOrientations() {
        ExifOrientation.entries.forEach { orientation ->
            val hasNegativeDeterminant = orientation.affine(rawWidth, rawHeight).determinant < 0.0
            assertEquals("handedness for $orientation", hasNegativeDeterminant, orientation.includesMirror)
        }
    }

    @Test
    fun unsupportedExifValueIsNotSilentlyTreatedAsNormal() {
        assertEquals(ExifOrientation.ROTATE_90_CW, ExifOrientation.fromExifValue(6))
        assertNull(ExifOrientation.fromExifValue(0))
        assertNull(ExifOrientation.fromExifValue(9))
    }

    @Test
    fun everyOrientationPreservesEuclideanDistance() {
        ExifOrientation.entries.forEach { orientation ->
            val affine = orientation.affine(rawWidth, rawHeight)
            val distance = hypot(
                affine.mapX(1300.0, 900.0) - affine.mapX(1000.0, 500.0),
                affine.mapY(1300.0, 900.0) - affine.mapY(1000.0, 500.0)
            )
            assertEquals("distance for $orientation", 500.0, distance, 1e-9)
        }
    }

    @Test
    fun androidMatrixValuesUseExpectedRowMajorOrder() {
        val values = ExifOrientation.ROTATE_90_CW
            .affine(rawWidth, rawHeight)
            .toAndroidMatrixValues()
            .toList()

        assertEquals(listOf(0f, -1f, 3000f, 1f, 0f, 0f, 0f, 0f, 1f), values)
    }

    @Test
    fun rawLandmarkMapsToExpectedUprightNormalizedLocation() {
        val orientation = ExifOrientation.ROTATE_90_CW
        val affine = orientation.affine(rawWidth, rawHeight)
        val uprightWidth = orientation.uprightWidth(rawWidth, rawHeight)
        val uprightHeight = orientation.uprightHeight(rawWidth, rawHeight)
        val uprightX = affine.mapX(1500.0, 750.0)
        val uprightY = affine.mapY(1500.0, 750.0)

        assertEquals(2250.0, uprightX, 1e-9)
        assertEquals(1500.0, uprightY, 1e-9)
        assertEquals(0.75, uprightX / uprightWidth, 1e-9)
        assertEquals(0.375, uprightY / uprightHeight, 1e-9)
    }
}
