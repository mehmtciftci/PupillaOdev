package com.pupilla.pupillaodev.camera

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrientedImageLoaderInstrumentedTest {
    @Test
    fun galleryLoadKeepsCameraUnknownAndAppliesMirrorExif() {
        val file = createJpegWithOrientation(ExifInterface.ORIENTATION_FLIP_HORIZONTAL)
        try {
            val result = OrientedImageLoader().load(file, CameraFacing.UNKNOWN) as ImageLoadResult.Success
            try {
                assertEquals(CameraFacing.UNKNOWN, result.image.cameraFacing)
                assertEquals(ExifOrientation.FLIP_HORIZONTAL, result.image.sourceOrientation)
                assertEquals(4, result.image.bitmap.width)
                assertEquals(3, result.image.bitmap.height)
            } finally {
                result.image.bitmap.recycle()
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun galleryLoadRejectsUnreadableImage() {
        val file = File.createTempFile(
            "gallery-invalid-", ".image",
            InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        )
        try {
            file.writeText("not an image")
            assertTrue(OrientedImageLoader().load(file, CameraFacing.UNKNOWN) is ImageLoadResult.Failure)
        } finally {
            file.delete()
        }
    }

    @Test
    fun loaderAppliesExifRotationToDecodedBitmap() {
        val file = createJpegWithOrientation(ExifInterface.ORIENTATION_ROTATE_90)
        try {
            val result = OrientedImageLoader().load(file, CameraFacing.BACK)
            assertTrue(result is ImageLoadResult.Success)
            val image = (result as ImageLoadResult.Success).image
            try {
                assertEquals(3, image.bitmap.width)
                assertEquals(4, image.bitmap.height)
                assertEquals(ExifOrientation.ROTATE_90_CW, image.sourceOrientation)
            } finally {
                image.bitmap.recycle()
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun loaderRejectsUnsupportedExifOrientation() {
        val file = createJpegWithOrientation(9)
        try {
            val result = OrientedImageLoader().load(file, CameraFacing.FRONT)
            assertTrue(result is ImageLoadResult.Failure)
        } finally {
            file.delete()
        }
    }

    @Test
    fun loaderReportsMissingFileInsteadOfReturningAnImage() {
        val missing = File(
            InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,
            "m1-missing-image-does-not-exist.jpg"
        )
        missing.delete()
        assertTrue(OrientedImageLoader().load(missing, CameraFacing.BACK) is ImageLoadResult.Failure)
    }

    private fun createJpegWithOrientation(orientation: Int): File {
        val file = File.createTempFile(
            "m1-orientation-",
            ".jpg",
            InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        )
        val bitmap = Bitmap.createBitmap(4, 3, Bitmap.Config.ARGB_8888)
        try {
            file.outputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 100, output))
            }
        } finally {
            bitmap.recycle()
        }
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return file
    }
}
