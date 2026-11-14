package com.pupilla.pupillaodev.measure

/** Row-major luma plane (0..255). */
class LumaImage(val width: Int, val height: Int, val luma: FloatArray) {
    init {
        require(width > 0 && height > 0) { "Image dimensions must be positive." }
        require(luma.size == width * height) { "Luma size must equal width*height." }
    }
}

object ImageQualityMetrics {
    /** ITU-R BT.601 luma of a non-premultiplied ARGB int (0..255). */
    fun lumaOfArgb(argb: Int): Float {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return 0.299f * r + 0.587f * g + 0.114f * b
    }

    fun meanLuma(image: LumaImage): Double {
        var sum = 0.0
        for (v in image.luma) sum += v
        return sum / image.luma.size
    }

    /**
     * Population variance of the 4-neighbour Laplacian (up+down+left+right-4*centre) over interior
     * pixels. Returns null if the image is smaller than 3x3. Depends on resolution and subject
     * distance, so any threshold is valid only for the same capture setup.
     */
    fun laplacianVariance(image: LumaImage): Double? {
        val w = image.width
        val h = image.height
        if (w < 3 || h < 3) return null
        var sum = 0.0
        var sumSq = 0.0
        var n = 0L
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                val l = (image.luma[i - 1] + image.luma[i + 1] + image.luma[i - w] + image.luma[i + w] -
                    4f * image.luma[i]).toDouble()
                sum += l
                sumSq += l * l
                n++
            }
        }
        val mean = sum / n
        return (sumSq / n - mean * mean).coerceAtLeast(0.0)
    }
}
