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
     * Returns the power-of-two BitmapFactory sample size, or null when the
     * source dimensions are invalid or exceed the hard source limits.
     */
    fun sampleSize(width: Int, height: Int): Int? {
        if (!isAllowed(width, height)) return null

        val sourcePixels = width.toLong() * height.toLong()
        var sampleSize = 1
        while (sourcePixels / (sampleSize.toLong() * sampleSize) > MAX_DECODED_PIXELS) {
            sampleSize *= 2
        }
        return sampleSize
    }
}
