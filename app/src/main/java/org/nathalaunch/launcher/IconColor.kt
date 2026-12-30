package org.nathalaunch.launcher

/** Favor frequent, saturated colors over a white adaptive icon background. */
fun dominantIconColor(pixels: IntArray): Int? {
    val weights = IntArray(512)
    val colors = IntArray(512)
    var best = -1
    for (argb in pixels) {
        if (argb ushr 24 < 160) continue
        val red = argb ushr 16 and 255
        val green = argb ushr 8 and 255
        val blue = argb and 255
        val bucket = (red shr 5 shl 6) or (green shr 5 shl 3) or (blue shr 5)
        val chroma = maxOf(red, green, blue) - minOf(red, green, blue)
        weights[bucket] += 12 + chroma
        colors[bucket] = argb or 0xff000000.toInt()
        if (best < 0 || weights[bucket] > weights[best]) best = bucket
    }
    return colors.getOrNull(best)
}
