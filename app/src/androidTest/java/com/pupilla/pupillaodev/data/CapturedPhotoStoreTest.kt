package com.pupilla.pupillaodev.data

import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class CapturedPhotoStoreTest {
    @Test
    fun consecutiveSavesKeepOriginalBytesAndExifWithoutOverwriting() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val source = File.createTempFile("saved-photo-test-", ".jpg", context.cacheDir)
        val names = mutableListOf<String>()
        try {
            val bitmap = Bitmap.createBitmap(4, 3, Bitmap.Config.ARGB_8888)
            try {
                source.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it)) }
            } finally {
                bitmap.recycle()
            }
            ExifInterface(source).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                saveAttributes()
            }
            names += CapturedPhotoStore.save(resolver, source)
            names += CapturedPhotoStore.save(resolver, source)
            assertNotEquals(names[0], names[1])
            for (name in names) {
                resolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Images.Media._ID),
                    "${MediaStore.Images.Media.DISPLAY_NAME} = ?", arrayOf(name), null,
                )!!.use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    val uri = android.content.ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cursor.getLong(0)
                    )
                    resolver.openInputStream(uri)!!.use { assertArrayEquals(source.readBytes(), it.readBytes()) }
                }
            }
        } finally {
            for (name in names) {
                resolver.delete(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    "${MediaStore.Images.Media.DISPLAY_NAME} = ?", arrayOf(name))
            }
            source.delete()
        }
    }
}
