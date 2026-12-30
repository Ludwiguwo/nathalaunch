package org.nathalaunch.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.withSave
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Portrait and landscape compositions with the focal point to the right of the clock. */
internal class Illustrations(theme: Background, width: Int, height: Int, wide: Boolean) : Artwork(theme, width, height, wide) {
    fun draw(context: Context): Bitmap {
        when (theme) {
            Background.Sparrow -> sparrow(context)
            Background.Orbit -> orbit()
            Background.Bloom -> bloom()
            Background.Porcelain -> porcelain()
            Background.Paper -> sandstone()
            else -> error("No illustration for $theme")
        }
        return bitmap
    }

    private fun sky(vararg tones: String) {
        canvas.drawRect(0f, 0f, w, h, gradient(0f, h, *colors(*tones)))
    }

    private fun sandstone() {
        sky("FAF2DF", "F2D2A9", "EBB681")
        val x = w * .718f
        val y = h * .247f
        glow(x, y, unit * .46f, color("FFFCE4"), 215)
        canvas.drawCircle(x, y, unit * .129f, solid(color("FFFEF0")))
        layer(gradient(h * .31f, h * .69f, *colors("EFBC88", "FFF0D6")), .49f,
            .35f, .55f, .62f, .29f, 1f, .346f)
        layer(gradient(h * .37f, h * .63f, *colors("FFE7BB", "E7A270")), .417f,
            .34f, .374f, .625f, .59f, 1f, .55f)
        layer(gradient(h * .49f, h * .73f, *colors("D5956D", "FCE1B5")), .61f,
            .41f, .62f, .63f, .42f, 1f, .479f)
        layer(gradient(h * .54f, h * .8f, *colors("FFE8BD", "E8A56E")), .53f,
            .28f, .58f, .345f, .703f, 1f, .685f)
        layer(gradient(h * .59f, h * .91f, *colors("CC7553", "F9C48F")), .82f,
            .56f, .745f, .77f, .573f, 1f, .586f)
        layer(gradient(h * .72f, h * .98f, *colors("FFE2AB", "CD7850")), .715f,
            .35f, .687f, .72f, .937f, 1f, .806f)
        layer(gradient(h * .87f, h, *colors("A55641", "CE825D")), .917f,
            .44f, .99f, .61f, .905f, 1f, .779f)
        shade(color("FFF4DC"), 120, 74, 95)
    }

    private fun porcelain() {
        sky("F9FCFE", "CFE7F6", "EDF5FF")
        val x = .727f * w
        val y = .236f * h
        canvas.drawCircle(x, y, .122f * unit, solid(color("FFFFFF")))
        // Narrow white crests trace the cut edges of successive blue paper waves.
        val blues = colors("BCDEEF", "A6D0EF", "86BEE4", "72AED9", "629BCC", "5689BE", "3467A0")
        for (i in blues.indices) {
            val top = .383f + i * .092f
            val sign = if (i % 2 == 0) 1 else -1
            val reach = .057f + .012f * i
            val path = Path().apply {
                moveTo(0f, top * h)
                cubicTo(w * .43f, h * (top + reach * sign), w * .68f, h * (top - reach * 2.4f * sign),
                    w, h * (top - .024f * sign))
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            canvas.withSave {
                canvas.translate(0f, -unit * .005f)
                canvas.drawPath(path, solid(0xa6ffffff.toInt()))
            }
            canvas.drawPath(path, gradient(h * (top - .07f), h * (top + .135f), blues[i], color("E1F2FA")))
        }
        shade(color("F1F8FF"), 152, 100, 105)
    }

    private fun specks(tone: Int, density: Float, largest: Float) {
        repeat((w * h / density).toInt().coerceIn(30, 1800)) {
            val r = random() * random()
            val x = w * random()
            val y = h * random()
            canvas.drawCircle(x, y, unit * (.0008f + largest * r), solid(alpha(tone, (40 + 190 * r).toInt())))
        }
    }

    private fun orbit() {
        sky("0B1028", "302051", "1A1234", "0A0B1C")
        specks(color("FFEFFF"), 2150f, .0029f)
        val x = w * .712f
        val y = skyHeight(.245f)
        val r = unit * .165f
        glow(x, y, r * 2.34f, color("925FF6"), 104)
        canvas.withSave {
            canvas.translate(x, y)
            canvas.rotate(-23f)
            fun rings(front: Boolean) {
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
                for ((i, radius) in listOf(1.34f, 1.5f, 1.72f).withIndex()) {
                    val extent = r * radius
                    val bounds = RectF(-extent, -extent * .27f, extent, extent * .27f)
                    stroke.strokeWidth = r * if (i == 1) .077f else .018f
                    stroke.color = alpha(color("E6C6FE"), if (front) 194 else 104)
                    canvas.drawArc(bounds, if (front) 0f else 180f, 180f, false, stroke)
                }
            }
            rings(false)
            brush.shader = RadialGradient(-r * .35f, -r * .87f, 1.84f * r,
                colors("FFD2AB", "C989CF", "7347A1", "372366", "1A103B"),
                floatArrayOf(0f, .18f, .44f, .62f, 1f), Shader.TileMode.CLAMP)
            brush.alpha = 255
            canvas.drawCircle(0f, 0f, r, brush)
            rings(true)
        }
        val satelliteX = x + .93f * r
        val satelliteY = y + 1.32f * r
        glow(satelliteX, satelliteY, .38f * r, color("D3A3FF"), 114)
        canvas.drawCircle(satelliteX, satelliteY, .13f * r,
            gradient(satelliteY - .15f * r, satelliteY + .15f * r, *colors("FFE9CC", "AD6ACA", "46256D")))
        val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        for (i in 0..3) {
            arc.strokeWidth = unit * .0018f
            arc.color = alpha(color("BA8FF2"), 45 + i * 19)
            val rad = unit * (.54f + .1f * i)
            canvas.drawCircle(w * .16f, h + unit * .37f, rad, arc)
        }
        shade(color("060825"), 126, 67, 55)
    }

    private fun bloom() {
        sky("FFF2E5", "FCE1DA", "F7CCD1")
        val coral = colors("F0877B", "FEACA0", "FFE1C4")
        val rose = colors("AE435F", "DA6381", "FFA79A")
        leaf(.96f * w, .46f * h, unit * .245f, -98f, color("9EBAA2"))
        leaf(.96f * w, .46f * h, unit * .358f, 182f, color("BCCDAD"))
        flower(.875f * w, .299f * h, unit * .354f, -13f, coral)
        leaf(.945f * w, .91f * h, unit * .52f, -114f, color("98AE94"))
        leaf(.945f * w, .91f * h, unit * .4f, -145f, color("CDD4A7"))
        flower(.94f * w, .905f * h, unit * .392f, 5f, rose)
        flower(.468f * w, .964f * h, unit * .211f, 14f, coral)
        shade(color("FFF2E7"), 156, 100, 134)
    }

    private fun flower(x: Float, y: Float, radius: Float, rotation: Float, tones: IntArray) = canvas.withSave {
        canvas.translate(x, y)
        canvas.rotate(rotation)
        for (ring in 0..1) {
            val r = radius * if (ring == 0) 1f else .68f
            val petal = Path().apply {
                moveTo(0f, 0f)
                cubicTo(-r * .33f, -r * .35f, -r * .485f, -r * .96f, 0f, -r)
                cubicTo(r * .47f, -r * .96f, r * .38f, -r * .52f, 0f, 0f)
            }
            repeat(10) { n ->
                brush.shader = LinearGradient(-r * .02f, -r * .06f, r * .17f, -r * 1.12f,
                    tones, floatArrayOf(0f, .66f, 1f), Shader.TileMode.CLAMP)
                brush.alpha = if (n % 2 == 0) 234 else 205
                canvas.drawPath(petal, brush)
                canvas.rotate(36f)
            }
            canvas.rotate(18f)
        }
        canvas.drawCircle(0f, 0f, radius * .217f, solid(color("FFCE83")))
        repeat(18) { i ->
            val theta = (PI * i / 9).toFloat()
            val r = radius * (.15f + random() * .13f)
            canvas.drawCircle(cos(theta) * r, sin(theta) * r, radius * .017f, solid(color("9A474D")))
        }
        canvas.drawCircle(0f, 0f, radius * .11f, solid(color("883F54")))
    }

    /** A single tapered leaf, with its stem at the local origin. */
    private fun leaf(x: Float, y: Float, length: Float, angle: Float, tone: Int) = canvas.withSave {
        canvas.translate(x, y)
        canvas.rotate(angle)
        val leaf = Path().apply {
            moveTo(0f, 0f)
            cubicTo(length * .29f, -length * .29f, length * .63f, -length * .18f, length, 0f)
            cubicTo(length * .62f, length * .22f, length * .25f, length * .27f, 0f, 0f)
        }
        canvas.drawPath(leaf, solid(tone))
    }

    private fun sparrow(context: Context) {
        sky("062B36", "085657", "044247", "01242D")
        val x = w * .706f
        // Keep the branch above the second column of favorites on wide Home screens.
        val y = skyHeight(if (wide) .192f else .257f)
        glow(x, y, unit * .6f, color("3BA690"), 73)
        specks(color("FFE5AF"), 17250f, .0025f)
        val dark = color("052F36")
        val twig = color("A4C59E")
        val tip = y + unit * .117f
        val branch = Path().apply {
            moveTo(w, tip - h * .012f)
            cubicTo(w * .86f, tip + unit * .041f, w * .7f, tip - unit * .029f, w * .44f, tip + unit * .03f)
            cubicTo(w * .7f, tip - unit * .008f, w * .9f, tip + unit * .055f, w, tip + unit * .018f)
            close()
        }
        canvas.drawPath(branch, solid(twig))
        leaf(.858f * w, tip + unit * .015f, unit * .131f, 122f, color("5C9C86"))
        leaf(.904f * w, tip + unit * .02f, unit * .116f, 38f, color("699E91"))
        leaf(.902f * w, tip + unit * .005f, unit * .138f, -52f, color("8DC7A6"))
        leaf(.568f * w, tip + unit * .01f, unit * .1f, 136f, color("83B494"))
        canvas.drawCircle(w * .887f, tip - .02f * unit, unit * .019f, solid(color("FF9E58")))
        // Silhouettes around the lower corners leave the center open for app labels.
        for (i in 0..2) {
            canvas.withSave {
                if (i == 1) { canvas.translate(w, 0f); canvas.scale(-1f, 1f) }
                canvas.translate(w * 1.045f, h * 1.03f)
                canvas.rotate(floatArrayOf(-41f, -35f, -21f)[i])
                val stem = unit * floatArrayOf(.75f, .56f, .91f)[i]
                val tone = if (i == 0) color("17575A") else dark
                val path = Path().apply {
                    moveTo(0f, 0f)
                    quadTo(-stem * .16f, -stem * .56f, 0f, -stem)
                    quadTo(-stem * .115f, -stem * .56f, stem * .034f, 0f)
                }
                canvas.drawPath(path, solid(tone))
                for (j in 1..8) {
                    val t = j / 9f
                    val offset = -.29f * stem * t * (1f - t)
                    val length = stem * (.335f - .15f * t)
                    leaf(offset, -stem * t, length, -152f + t * 26, tone)
                    leaf(offset, -stem * (t - .03f), length * .86f, -39f - t * 12, tone)
                }
            }
        }
        shade(color("041F2E"), 136, 64, 56)

        // Keep the sparrow's colors identical to the launcher icon, above the readability overlay.
        val half = unit * .328f
        val bird = requireNotNull(context.getDrawable(R.drawable.sparrow)).mutate()
        bird.setBounds((x - half).roundToInt(), (y - half).roundToInt(),
            (x + half).roundToInt(), (y + half).roundToInt())
        bird.draw(canvas)
    }
}
