package org.nathalaunch.launcher

import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withSave
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Original, resolution-independent landscape artwork. Render once, off the UI thread. */
internal class Scenery(theme: Background, width: Int, height: Int, wide: Boolean) : Artwork(theme, width, height, wide) {
    private val sky: IntArray
    private val peaks: IntArray
    private val sun: Int
    private val light: Int
    private val horizon = h * 0.718f
    private val sunX = w * 0.736f
    private val sunY = skyHeight(.268f)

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
            Background.Aurora -> {
                sky = colors("080E2B", "18254C", "19465C", "4C8092", "7B8195")
                peaks = colors("4E6985", "354F70", "243858", "152949", "0F1D38", "0C162F", "060C23")
                sun = color("ECFFF9")
                light = color("50EDC9")
            }
            else -> {
                sky = colors("07192B", "0D3748", "236373", "61A8A1", "326E78")
                peaks = colors("539198", "387985", "265D70", "174858", "103546", "0A2737", "061B2A")
                sun = color("FFF0CC")
                light = color("F7D69A")
            }
        }
    }

    fun draw(): Bitmap {
        canvas.drawRect(0f, 0f, w, h, gradient(0f, horizon, *sky))
        // A fixed star count leaves the same random sequence for the ridges at every resolution.
        repeat(274) {
            val x = w * random()
            val y = h * random() * 0.41f
            val power = random() * random()
            canvas.drawCircle(x, y, (0.00042f + power * 0.00155f) * unit,
                solid(alpha(sun, (power * 205 * (1f - y / (0.48f * h))).toInt())))
        }
        when (theme) {
            Background.Aurora -> curtains()
            Background.Pine -> {
                sunlight()
                forest()
                shade(color("051A1A"), 136, 88, 52)
                return bitmap
            }
            else -> sunlight()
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
        if (theme == Background.Aurora) {
            shade(color("040D22"), 112, 82, 50)
        } else {
            brush.shader = LinearGradient(0f, 0f, w * 0.97f, 0f, intArrayOf(0x70020c1a, 0x48020d19,
                if (wide) 0x30020d19 else 0x00020d19),
                floatArrayOf(0f, .43f, 1f), Shader.TileMode.CLAMP)
            brush.alpha = 255
            canvas.drawRect(0f, 0f, w, h, brush)
            canvas.drawRect(0f, h * .38f, w, h, gradient(h * .38f, h * .8f, 0x00000c1a, 0x28000c1a))
        }
        return bitmap
    }

    private fun sunlight() {
        val forest = theme == Background.Pine
        val x = if (forest) w * .69f else sunX
        val y = if (forest) skyHeight(.243f) else sunY
        val halo = unit * .44f
        brush.shader = RadialGradient(x, y, halo, intArrayOf(alpha(light, 85), alpha(light, 26),
            alpha(light, 0)), floatArrayOf(0f, .3f, 1f), Shader.TileMode.CLAMP)
        brush.alpha = 255
        canvas.drawCircle(x, y, halo, brush)
        val radius = unit * if (forest) .116f else .078f
        canvas.drawCircle(x, y, radius, gradient(y - radius, y + radius, sun, light))
        repeat(55) {
            val left = w * random()
            val top = h * (.255f + random() * .18f)
            val length = (.013f + random() * .14f) * unit
            canvas.drawOval(left - length, top, left + length, top + random() * unit * .003f,
                solid(alpha(sun, rng.nextInt(7, 27))))
        }
    }

    /** Each translucent ribbon has an undulating hem and fine vertical rays. */
    private fun curtains() {
        glow(w * .77f, h * .25f, unit * .5f, light, 70)
        val colors = colors("9B79FF", "32DAB2", "7BFFE0")
        for (i in colors.indices) {
            val tone = colors[i]
            val rays = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, -1f, 0f, .09f, intArrayOf(alpha(tone, 0),
                    alpha(tone, 45), alpha(tone, 138), alpha(tone, 0)),
                    floatArrayOf(0f, .62f, .91f, 1f), Shader.TileMode.CLAMP)
            }
            val step = (unit / 480f).coerceAtLeast(1f)
            var x = -w * .08f
            while (x <= w * 1.15f) {
                val t = x / w
                val wave = .055f * sin(t * 7.3f + i * .5f) + .021f * sin(t * 14.5f - .8f)
                val y = h * (.074f + i * .055f + t * .16f + wave)
                val length = h * (.21f + .06f * sin(10 * t) + random() * .08f)
                val power = .56f + .24f * sin(19 * t + i) + .17f * random()
                rays.alpha = (power * if (i == 2) 139 else 215).toInt()
                canvas.withSave {
                    canvas.translate(x, y)
                    canvas.skew(.19f, 0f)
                    canvas.scale(1f, length)
                    canvas.drawRect(0f, -1f, step * 1.25f, .09f, rays)
                }
                x += step
            }
        }
    }

    private fun forest() {
        // Sloping ridges of successively larger spruce trees with fog between them.
        for (i in 0..5) {
            val ground = Path().apply { moveTo(0f, h) }
            val size = unit * (.045f + i * i * .012f)
            val tone = peaks[i + 1]
            val base = .36f + i * .123f
            var x = -size * .14f
            while (x < w + size * .29f) {
                val t = x / w
                val curve = sin(t * 4.1f + i * 2.8f) * .063f + cos(t * 9f + i) * .028f
                val y = h * (base + curve + random() * .008f)
                ground.lineTo(x, y - size * .045f)
                pine(x, y, (.4f + random() * .8f) * size, tone)
                x += (size * (.055f + random() * .09f)).coerceAtLeast(.75f)
            }
            ground.lineTo(w, h)
            ground.close()
            canvas.drawPath(ground, solid(tone))
            if (i < 5) {
                val mist = alpha(sky[3], 84 - i * 11)
                canvas.drawRect(0f, h * (base - .08f), w, h,
                    gradient(h * (base - .08f), h * (base + .17f), alpha(mist, 0), mist))
            }
        }
        pine(w * .89f, h * 1.07f, unit * .91f, peaks[6])
        pine(w * .74f, h * 1.02f, unit * .54f, peaks[6])
        pine(w * .06f, h * 1.05f, unit * .61f, peaks[6])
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
