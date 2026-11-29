package com.pupilla.pupillaodev.data

import android.content.ContentResolver
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Copies the original CameraX JPEG bytes, including EXIF, into the user's gallery. Call on IO. */
object CapturedPhotoStore {
    fun save(resolver: ContentResolver, source: File): String {
        if (!source.isFile || source.length() == 0L) throw IOException("Çekim dosyası bulunamadı.")
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val name = "PupilOlc_${timestamp}_${UUID.randomUUID()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PupilOlc")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Galeri kaydı oluşturulamadı.")
        try {
            val output = resolver.openOutputStream(uri)
                ?: throw IOException("Fotoğraf dosyası açılamadı.")
            output.use { target -> source.inputStream().use { it.copyTo(target) } }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val published = resolver.update(uri, ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }, null, null)
                if (published != 1) throw IOException("Fotoğraf galeriye eklenemedi.")
            }
            return name
        } catch (e: Exception) {
            try {
                resolver.delete(uri, null, null)
            } catch (cleanup: Exception) {
                e.addSuppressed(cleanup)
            }
            throw e
        }
    }
}
