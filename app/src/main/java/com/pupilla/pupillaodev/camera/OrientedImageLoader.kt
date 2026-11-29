package com.pupilla.pupillaodev.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.pupilla.pupillaodev.vision.ImageSpace
import java.io.File
import java.io.IOException

/** Retained capture metadata; mirror handling is based on the saved file's EXIF tag. */
enum class CameraFacing(val labelTr: String) {
    FRONT("ÖN"), BACK("ARKA"), UNKNOWN("BİLİNMİYOR (galeriden seçildi)")
}

/** Decoded image whose bitmap has physically had its EXIF orientation applied. */
class OrientedImage internal constructor(
    val bitmap: Bitmap,
    val sourceOrientation: ExifOrientation,
    val cameraFacing: CameraFacing,
    val imageSpace: ImageSpace
)

sealed interface ImageLoadResult {
    data class Success(val image: OrientedImage) : ImageLoadResult
    data class Failure(val reason: String) : ImageLoadResult
}

/**
 * Loads the saved JPEG (not the preview), applies its EXIF orientation, and returns the upright
 * bitmap. The loader never adds a mirror merely because the camera faces front; it applies the
 * saved file's EXIF orientation, including any horizontal mirror recorded by the capture API.
 * Full resolution is preserved, or loading fails visibly if the estimated allocation does not fit.
 * Call from an IO thread because file reading and bitmap decoding are synchronous.
 */
class OrientedImageLoader {
    fun load(jpegFile: File, cameraFacing: CameraFacing): ImageLoadResult {
        if (!jpegFile.isFile) return ImageLoadResult.Failure("Kaydedilmiş fotoğraf dosyası bulunamadı.")

        val orientation = try {
            jpegFile.inputStream().use { stream ->
                val value = ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_UNDEFINED
                )
                when (value) {
                    ExifInterface.ORIENTATION_UNDEFINED -> ExifOrientation.NORMAL
                    else -> ExifOrientation.fromExifValue(value)
                        ?: return ImageLoadResult.Failure("Desteklenmeyen EXIF yön değeri: $value.")
                }
            }
        } catch (_: IOException) {
            return ImageLoadResult.Failure("Fotoğrafın EXIF yön bilgisi okunamadı.")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(jpegFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return ImageLoadResult.Failure("Fotoğrafın boyutları okunamadı.")
        }
        val requiredBytes = requiredDecodeBytes(bounds.outWidth, bounds.outHeight, orientation)
        if (requiredBytes == null || !fullResolutionDecodeFits(requiredBytes)) {
            val requiredMb = requiredBytes?.let { (it + BYTES_PER_MB - 1) / BYTES_PER_MB }
            return ImageLoadResult.Failure(
                if (requiredMb == null) {
                    "Fotoğraf için bellek gereksinimi hesaplanamadı; ölçüm hassasiyetini azaltmamak için küçültülmedi."
                } else {
                    "Fotoğraf tam çözünürlükte belleğe sığmıyor (yaklaşık $requiredMb MB bitmap belleği gerekir); " +
                        "ölçüm hassasiyetini azaltmamak için küçültülmedi."
                }
            )
        }

        val decoded = try {
            BitmapFactory.decodeFile(
                jpegFile.absolutePath,
                BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            )
        } catch (_: OutOfMemoryError) {
            return ImageLoadResult.Failure("Fotoğraf tam çözünürlükte belleğe sığmadı.")
        } ?: return ImageLoadResult.Failure("Fotoğraf çözülemedi.")

        val decodedWidth = decoded.width
        val decodedHeight = decoded.height
        val oriented = try {
            applyOrientation(decoded, orientation)
        } catch (_: OutOfMemoryError) {
            decoded.recycle()
            return ImageLoadResult.Failure("Fotoğraf yönlendirilirken bellek yetmedi.")
        }
        if (oriented !== decoded) decoded.recycle()

        val expectedSize = ImageSize(
            orientation.uprightWidth(decodedWidth, decodedHeight),
            orientation.uprightHeight(decodedWidth, decodedHeight)
        )
        if (oriented.width != expectedSize.width || oriented.height != expectedSize.height) {
            oriented.recycle()
            return ImageLoadResult.Failure("EXIF dönüşümünden sonra beklenmeyen fotoğraf boyutu oluştu.")
        }

        return ImageLoadResult.Success(
            OrientedImage(
                bitmap = oriented,
                sourceOrientation = orientation,
                cameraFacing = cameraFacing,
                imageSpace = ImageSpace(oriented.width, oriented.height)
            )
        )
    }

    private fun applyOrientation(source: Bitmap, orientation: ExifOrientation): Bitmap {
        if (orientation == ExifOrientation.NORMAL) return source
        val matrix = Matrix().apply {
            setValues(orientation.affine(source.width, source.height).toAndroidMatrixValues())
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, false)
    }

    private fun requiredDecodeBytes(width: Int, height: Int, orientation: ExifOrientation): Long? {
        val bitmapCopies = if (orientation == ExifOrientation.NORMAL) 1L else 2L
        val pixelCount = width.toLong() * height.toLong()
        val bytesPerPixelAcrossCopies = BYTES_PER_ARGB_8888_PIXEL * bitmapCopies
        if (pixelCount > Long.MAX_VALUE / bytesPerPixelAcrossCopies) return null
        return pixelCount * bytesPerPixelAcrossCopies
    }

    private fun fullResolutionDecodeFits(requiredBytes: Long): Boolean {
        val runtime = Runtime.getRuntime()
        val usedHeap = runtime.totalMemory() - runtime.freeMemory()
        return requiredBytes <= runtime.maxMemory() - usedHeap
    }

    private companion object {
        const val BYTES_PER_ARGB_8888_PIXEL = 4L
        const val BYTES_PER_MB = 1024L * 1024L
    }
}
