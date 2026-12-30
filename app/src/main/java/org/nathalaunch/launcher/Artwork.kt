package org.nathalaunch.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import kotlin.random.Random

/** Home and the gallery draw the same artwork, at the resolution needed by each surface. */
internal fun Context.renderBackground(
    theme: Background, width: Int, height: Int, wide: Boolean, photoId: String = "",
): Bitmap? {
    if (width <= 0 || height <= 0) return null
    return when (theme) {
        Background.Ink, Background.System -> null
        Background.Photo -> runCatching { readPicture(themeFiles.photo(photoId), maxOf(width, height)) }.getOrNull()
        Background.Coast, Background.Dusk, Background.Pine, Background.Aurora ->
            Scenery(theme, width, height, wide).draw()
        Background.Orbit, Background.Sparrow, Background.Paper, Background.Porcelain, Background.Bloom ->
            Illustrations(theme, width, height, wide).draw(this)
    }
}

/** A single-use canvas. Long edges scale independently, details and circles keep their proportions. */
internal abstract class Artwork(
    protected val theme: Background, width: Int, height: Int, protected val wide: Boolean,
) {
    protected val w = width.toFloat()
    protected val h = height.toFloat()
    protected val unit = minOf(w, h * 0.6f)
    protected val rng = Random(571 + theme.ordinal)
    protected val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    // All scenes have a full-bleed sky. Mark it opaque even when older Skia blends round down.
    protected val bitmap = createBitmap(width, height).apply { setHasAlpha(false) }
    protected val canvas = Canvas(bitmap)

    // On a portrait tablet the second column starts higher relative to the sky.
    protected fun skyHeight(fraction: Float) = h * if (wide && h > w) .155f else fraction

    protected fun color(hex: String) = ("#" + hex).toColorInt()
    protected fun colors(vararg hex: String) = hex.map(::color).toIntArray()
    protected fun alpha(rgb: Int, a: Int) = (rgb and 0xffffff) or (a.coerceIn(0, 255) shl 24)
    protected fun solid(rgb: Int) = brush.apply { shader = null; color = rgb }
    protected fun gradient(top: Float, bottom: Float, vararg stops: Int) = brush.apply {
        color = Color.WHITE
        shader = LinearGradient(0f, top, 0f, bottom, stops, null, Shader.TileMode.CLAMP)
    }
    protected fun random() = rng.nextFloat()

    protected fun glow(x: Float, y: Float, size: Float, tint: Int, strength: Int) {
        brush.color = Color.WHITE
        brush.shader = RadialGradient(x, y, size, intArrayOf(alpha(tint, strength), alpha(tint, strength / 3),
            alpha(tint, 0)), floatArrayOf(0f, .34f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, size, brush)
    }

    /** Fill under a continuous sequence of Bezier curves described in fractions of the screen. */
    protected fun layer(paint: Paint, start: Float, vararg points: Float) {
        val shape = Path()
        shape.moveTo(0f, h * start)
        for (i in points.indices step 6) {
            shape.cubicTo(points[i] * w, points[i + 1] * h, points[i + 2] * w, points[i + 3] * h,
                points[i + 4] * w, points[i + 5] * h)
        }
        shape.lineTo(w, h)
        shape.lineTo(0f, h)
        shape.close()
        canvas.drawPath(shape, paint)
    }

    protected fun shade(tint: Int, left: Int, middle: Int, right: Int) {
        brush.color = Color.WHITE
        val column = if (wide) minOf(middle, right) else 0
        brush.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(alpha(tint, left), alpha(tint, middle),
            alpha(tint, column), alpha(tint, right)), floatArrayOf(0f, .46f, .79f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, brush)
    }
}
