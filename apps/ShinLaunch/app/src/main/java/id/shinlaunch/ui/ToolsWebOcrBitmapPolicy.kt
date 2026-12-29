package id.shinlaunch.ui

/**
 * Bounds source image dimensions before BitmapFactory allocates pixel memory.
 * Oversized but otherwise valid images are downsampled to at most 12 MP.
 */
internal object ToolsWebOcrBitmapPolicy {
    private const val MAX_SOURCE_PIXELS = 50_000_000L
    private const val MAX_DECODED_PIXELS = 12_000_000L
    private const val MAX_SOURCE_DIMENSION = 16_000

    fun isAllowed(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        if (maxOf(width, height) > MAX_SOURCE_DIMENSION) return false
        return width.toLong() * height.toLong() <= MAX_SOURCE_PIXELS
    }

    /**
     * Returns the smallest power-of-two BitmapFactory sample size whose
     * rounded-up decoded dimensions stay within the pixel allocation limit.
     */
    fun sampleSize(width: Int, height: Int): Int? {
        if (!isAllowed(width, height)) return null

        var sampleSize = 1
        while (decodedPixelCount(width, height, sampleSize) > MAX_DECODED_PIXELS) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun decodedPixelCount(width: Int, height: Int, sampleSize: Int): Long {
        // BitmapFactory rounds sampled dimensions up, so sourcePixels / sample²
        // can underestimate the actual allocation for odd dimensions.
        val divisor = sampleSize.toLong()
        val decodedWidth = (width.toLong() + divisor - 1L) / divisor
        val decodedHeight = (height.toLong() + divisor - 1L) / divisor
        return decodedWidth * decodedHeight
    }
}
