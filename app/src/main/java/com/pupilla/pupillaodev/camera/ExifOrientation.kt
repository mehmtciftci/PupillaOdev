package com.pupilla.pupillaodev.camera

/** Affine map x' = a*x + b*y + c, y' = d*x + e*y + f. */
data class Affine2D(
    val a: Double,
    val b: Double,
    val c: Double,
    val d: Double,
    val e: Double,
    val f: Double
) {
    fun mapX(x: Double, y: Double): Double = a * x + b * y + c
    fun mapY(x: Double, y: Double): Double = d * x + e * y + f

    /** +1 means rotation; -1 means the transform includes a mirror. */
    val determinant: Double get() = a * e - b * d

    /** Android Matrix.setValues row-major order: scale, skew, translate. */
    fun toAndroidMatrixValues(): FloatArray = floatArrayOf(
        a.toFloat(), b.toFloat(), c.toFloat(),
        d.toFloat(), e.toFloat(), f.toFloat(),
        0f, 0f, 1f
    )
}

data class ImageSize(val width: Int, val height: Int)

/** EXIF orientation from stored raw pixels to upright continuous image-edge coordinates. */
enum class ExifOrientation(val exifValue: Int, val swapsDimensions: Boolean) {
    NORMAL(1, false),
    FLIP_HORIZONTAL(2, false),
    ROTATE_180(3, false),
    FLIP_VERTICAL(4, false),
    TRANSPOSE(5, true),
    ROTATE_90_CW(6, true),
    TRANSVERSE(7, true),
    ROTATE_270_CW(8, true);

    /** True when this EXIF transform reverses handedness by including a reflection. */
    val includesMirror: Boolean
        get() = this == FLIP_HORIZONTAL || this == FLIP_VERTICAL || this == TRANSPOSE || this == TRANSVERSE

    /** Affine transform for an image [rawWidth] by [rawHeight], in continuous pixel coordinates. */
    fun affine(rawWidth: Int, rawHeight: Int): Affine2D {
        require(rawWidth > 0 && rawHeight > 0) { "Image dimensions must be positive." }
        val width = rawWidth.toDouble()
        val height = rawHeight.toDouble()
        return when (this) {
            NORMAL -> Affine2D(1.0, 0.0, 0.0, 0.0, 1.0, 0.0)
            FLIP_HORIZONTAL -> Affine2D(-1.0, 0.0, width, 0.0, 1.0, 0.0)
            ROTATE_180 -> Affine2D(-1.0, 0.0, width, 0.0, -1.0, height)
            FLIP_VERTICAL -> Affine2D(1.0, 0.0, 0.0, 0.0, -1.0, height)
            TRANSPOSE -> Affine2D(0.0, 1.0, 0.0, 1.0, 0.0, 0.0)
            ROTATE_90_CW -> Affine2D(0.0, -1.0, height, 1.0, 0.0, 0.0)
            TRANSVERSE -> Affine2D(0.0, -1.0, height, -1.0, 0.0, width)
            ROTATE_270_CW -> Affine2D(0.0, 1.0, 0.0, -1.0, 0.0, width)
        }
    }

    fun uprightWidth(rawWidth: Int, rawHeight: Int): Int =
        if (swapsDimensions) rawHeight else rawWidth

    fun uprightHeight(rawWidth: Int, rawHeight: Int): Int =
        if (swapsDimensions) rawWidth else rawHeight

    companion object {
        /** Unsupported EXIF values return null so callers cannot silently assume normal orientation. */
        fun fromExifValue(value: Int): ExifOrientation? = entries.firstOrNull { it.exifValue == value }
    }
}
