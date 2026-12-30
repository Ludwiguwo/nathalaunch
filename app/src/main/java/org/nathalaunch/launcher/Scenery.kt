package org.nathalaunch.launcher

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
import androidx.core.graphics.withSave
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Original, resolution-independent landscape artwork. Render once, off the UI thread. */
internal class Scenery(private val theme: Background, private val width: Int, private val height: Int) {
    private val w = width.toFloat()
    private val h = height.toFloat()
    private val unit = minOf(w, h * 0.6f)
    private val rng = Random(571 + theme.ordinal)
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmap = createBitmap(width, height)
    private val canvas = Canvas(bitmap)
    private val sky: IntArray
    private val peaks: IntArray
    private val sun: Int
    private val light: Int
    private val horizon = h * 0.718f
    private val sunX = w * 0.736f
    private val sunY = h * 0.268f

    init {
        when (theme) {
            Background.Dusk -> {
                sky = colors("191735", "493A68", "A15878", "E79C89", "553E68")
                peaks = colors("A06275", "794B68", "563858", "362D50", "25213F", "15172D", "101329")
                sun = color("FFE2B8")
                light = color("FFAE84")
            }
            Background.Pine -> {
                sky = colors("102827", "214542", "537060", "95A67E", "567760")
                peaks = colors("7E9480", "577863", "3C6255", "224840", "193C38", "0C2928", "081D20")
                sun = color("FFE7AC")
                light = color("FFE1A8")
            }
            Background.Paper -> {
                sky = colors("F4E6CC", "F0DEC4", "E4CDA9", "EBCEAA", "D6BA9F")
                peaks = colors("E0C09B", "D8B894", "D7B697", "D1AD8D", "CCA785", "B58C70", "99745D")
                sun = color("FFFAE3")
                light = color("FFE1B0")
            }
            else -> {
                sky = colors("07192B", "0D3748", "236373", "61A8A1", "326E78")
                peaks = colors("539198", "387985", "265D70", "174858", "103546", "0A2737", "061B2A")
                sun = color("FFF0CC")
                light = color("F7D69A")
            }
        }
    }

    private fun color(hex: String) = ("#" + hex).toColorInt()
    private fun colors(vararg hex: String) = hex.map(::color).toIntArray()
    private fun alpha(rgb: Int, a: Int) = (rgb and 0xffffff) or (a.coerceIn(0, 255) shl 24)
    private fun solid(rgb: Int) = brush.apply { shader = null; color = rgb }
    private fun gradient(top: Float, bottom: Float, vararg stops: Int) = brush.apply {
        color = Color.WHITE
        shader = LinearGradient(0f, top, 0f, bottom, stops, null, Shader.TileMode.CLAMP)
    }
    private fun random() = rng.nextFloat()

    fun draw(): Bitmap {
        canvas.drawRect(0f, 0f, w, h, gradient(0f, horizon, *sky))
        repeat((w * h / 4200).toInt()) {
            val x = w * random()
            val y = h * random() * 0.41f
            val power = random() * random()
            canvas.drawCircle(x, y, (0.00042f + power * 0.00155f) * unit,
                solid(alpha(sun, (power * 205 * (1f - y / (0.48f * h))).toInt())))
        }
        val glow = unit * 0.44f
        brush.shader = RadialGradient(sunX, sunY, glow, intArrayOf(alpha(light, 85), alpha(light, 26),
            alpha(light, 0)), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
        brush.alpha = 255
        canvas.drawCircle(sunX, sunY, glow, brush)
        val radius = unit * 0.078f
        canvas.drawCircle(sunX, sunY, radius, gradient(sunY - radius, sunY + radius, sun, light))
        repeat(55) {
            val x = w * random()
            val y = h * (0.255f + random() * 0.18f)
            val length = (0.013f + random() * 0.14f) * unit
            canvas.drawOval(x - length, y, x + length, y + random() * unit * 0.003f,
                solid(alpha(sun, rng.nextInt(7, 27))))
        }

        for (i in 0..4) ridge(i)
        canvas.drawRect(0f, horizon, w, h, gradient(horizon, h, peaks[2], peaks[4], peaks[6]))
        repeat(1200) {
            val t = random()
            val x = w * random()
            val y = horizon + (h - horizon) * t * t
            val reflection = (1f - abs(x - sunX) / (unit * (0.04f + 0.26f * t))).coerceAtLeast(0f)
            val length = unit * (0.001f + random() * (0.02f + t * 0.1f))
            val c = if (reflection > 0) alpha(light, ((1 - t) * (8f + 55f * reflection) * random()).toInt())
                else alpha(if (random() > .5f) sky[3] else peaks[6], rng.nextInt(4, 45))
            canvas.drawOval(x - length, y, x + length, y + unit * (0.0005f + t * random() * 0.003f), solid(c))
        }
        shore(false, 0.795f, 0.59f, 0.12f, peaks[5])
        shore(true, 0.86f, 0.37f, 0.23f, peaks[5])
        shore(false, 1.03f, 0.93f, 0.245f, peaks[6])
        if (theme != Background.Paper) {
            brush.shader = LinearGradient(0f, 0f, w * 0.97f, 0f, intArrayOf(0x70020c1a, 0x48020d19, 0x00020d19),
                floatArrayOf(0f, .43f, 1f), Shader.TileMode.CLAMP)
            brush.alpha = 255
            canvas.drawRect(0f, 0f, w, h, brush)
            canvas.drawRect(0f, h * .38f, w, h, gradient(h * .38f, h * .8f, 0x00000c1a, 0x28000c1a))
        }
        return bitmap
    }

    private fun ridge(layer: Int) {
        val path = Path().apply { moveTo(0f, h) }
        val heights = FloatArray(1025)
        fun divide(left: Int, right: Int, amplitude: Float) {
            if (right - left <= 1) return
            val mid = (left + right) / 2
            heights[mid] = (heights[left] + heights[right]) / 2f + (random() - .5f) * amplitude
            divide(left, mid, amplitude * .53f)
            divide(mid, right, amplitude * .53f)
        }
        divide(0, 1024, 0.12f)
        val average = 0.385f + layer * 0.063f
        for (i in heights.indices) {
            val t = i / 1024f
            val wave = sin(PI * (t * 1.8 + layer * 0.61)) * 0.045 + cos(PI * (t * 4.7 - layer * .5)) * .012
            val y = h * (average + heights[i] + wave.toFloat())
            path.lineTo(t * w, y)
            if (layer >= 3 && random() < 0.65f) {
                val tree = unit * random() * (if (layer == 3) .004f else .012f)
                path.lineTo(t * w + .5f, y - tree)
                path.lineTo(t * w + 1f, y)
            }
        }
        path.lineTo(w, h)
        path.close()
        canvas.drawPath(path, gradient(h * (average - .035f), h * (average + .12f), peaks[layer + 1], peaks[layer]))
    }

    private fun shore(right: Boolean, at: Float, extent: Float, size: Float, color: Int) = canvas.withSave {
        if (right) { canvas.translate(w, 0f); canvas.scale(-1f, 1f) }
        val base = (h * at).roundToInt().toFloat()
        val path = Path().apply { moveTo(0f, base) }
        for (i in 0..320) {
            val t = i / 320f
            val x = t * w * extent
            val y = base - size * h * (1 - t) * (.36f + .22f * cos(4f * t) + .05f * random())
            path.lineTo(x, y)
            if (random() < .28f) pine(x, y + unit * .006f, size * unit * (1 - t) * (.17f + .86f * random()), color)
        }
        path.close()
        canvas.drawPath(path, solid(color))
    }

    private fun pine(x: Float, base: Float, size: Float, color: Int) {
        if (size < 2f) return
        val path = Path().apply { moveTo(x, base - size) }
        for (side in listOf(-1f, 1f)) {
            for (i in 1..13) {
                val t = i / 13f
                val dx = size * side * t * (0.08f + random() * .11f)
                path.lineTo(x + dx, base - size * (1 - t))
                path.lineTo(x + dx * .41f, base - size * (1.07f - t))
            }
            path.lineTo(x, base)
            path.lineTo(x, base - size)
        }
        canvas.drawPath(path, solid(color))
    }
}
