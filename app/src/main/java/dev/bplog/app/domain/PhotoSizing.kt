package dev.bplog.app.domain

/**
 * Size arithmetic for stored photos (specs/002-reading-photo research P3): photos are kept with
 * their longest edge at most [MAX_EDGE] pixels so display digits stay sharp when zoomed.
 */
object PhotoSizing {
    const val MAX_EDGE = 2048

    /** Final size with the longest edge at most [maxEdge], aspect ratio kept, never upscaled. */
    fun targetSize(width: Int, height: Int, maxEdge: Int): Pair<Int, Int> {
        require(width > 0 && height > 0 && maxEdge > 0)
        val longest = maxOf(width, height)
        if (longest <= maxEdge) return width to height
        val scale = maxEdge.toDouble() / longest
        return maxOf(1, Math.round(width * scale).toInt()) to maxOf(1, Math.round(height * scale).toInt())
    }

    /**
     * Largest power of two to decode with (BitmapFactory `inSampleSize`) such that the decoded
     * image is still at least [targetSize] on both edges, so memory stays bounded without losing
     * detail.
     */
    fun sampleSize(width: Int, height: Int, maxEdge: Int): Int {
        val (targetWidth, targetHeight) = targetSize(width, height, maxEdge)
        var sample = 1
        while (fits(width, sample * 2, targetWidth) && fits(height, sample * 2, targetHeight)) sample *= 2
        return sample
    }

    private fun fits(edge: Int, sample: Int, target: Int) = maxOf(1, edge / sample) >= target
}
