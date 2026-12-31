package org.nathalaunch.launcher

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

const val STAR = "star"
const val END = "end"

class WaveMotion {
    var active by mutableStateOf(false)
    var left by mutableStateOf(false)
    var center by mutableFloatStateOf(0f)
    var spread by mutableFloatStateOf(1f)
    var reach by mutableFloatStateOf(0f)
}

val LocalWave = staticCompositionLocalOf<WaveMotion> { error("Missing edge motion") }

/** Make room for the expanding rail, especially on the icon side of the list. */
@Composable
fun Modifier.followWave(): Modifier {
    val motion = LocalWave.current
    val amount by animateFloatAsState(if (motion.active) 1f else 0f, spring(.82f, 630f), label = "Row wave")
    var center by remember { mutableFloatStateOf(0f) }
    return onGloballyPositioned { center = it.positionInRoot().y + it.size.height * .5f }
        .graphicsLayer {
            if (amount <= 0f) {
                translationX = 0f
                alpha = 1f
            } else {
                val d = ((center - motion.center).absoluteValue - size.height * .5f).coerceAtLeast(0f) / motion.spread
                val pull = (motion.reach - 80.dp.toPx()).coerceAtLeast(0f)
                val reach = if (motion.left) 70.dp.toPx() + pull else -23.dp.toPx() - pull * .34f
                val weight = amount * exp(-.5f * d * d)
                translationX = reach.coerceIn(-38.dp.toPx(), 118.dp.toPx()) * weight
                alpha = 1f - weight * (pull / 120.dp.toPx()).coerceIn(0f, .73f)
            }
        }
}

/** Coordinates are measured inward from whichever edge started the gesture. */
data class RailFocus(val inward: Float, val y: Float)

data class RailGeometry(val height: Float, val count: Int, val density: Float) {
    val step = min(21f * density, (height - 36f * density).coerceAtLeast(1f) / (count - 1).coerceAtLeast(1))
    val top = (height - (count - 1) * step) * .5f
    fun center(index: Int) = top + index * step
    fun at(y: Float) = ((y - top) / step).roundToInt().coerceIn(0, count - 1)
    fun focus(inward: Float, y: Float, width: Float): RailFocus {
        val margin = min(25f * density, min(width, height) * .5f)
        val clearance = 58f * density
        val finger = inward.coerceIn(0f, width)
        val x = (finger + clearance).coerceIn(margin, width - margin)
        // When the opposite edge stops the horizontal motion, curve clear of the thumb.
        val gap = x - finger
        val lift = if (finger + clearance <= width - margin) 0f else
            sqrt((clearance * clearance - gap * gap).coerceAtLeast(0f))
        val fingerY = y.coerceIn(0f, height)
        val cy = if (fingerY >= clearance + margin) fingerY - lift else fingerY + lift
        return RailFocus(x, cy.coerceIn(margin, height - margin))
    }

    fun wave(y: Float, index: Int): Float {
        val delta = (center(index) - y) / (step * 2.25f)
        return exp(-.5f * delta * delta)
    }
}

@Composable
fun BoxScope.WaveRails(
    widthPx: Float,
    letters: List<String>,
    selected: String?,
    onJump: (String) -> Unit,
) {
    val side = model.look.alphabet
    val hasLeft = side == LetterSide.Left
    val extra = if (LocalWide.current) 16.dp else 0.dp
    for (left in listOf(false, true)) {
        val visible = side != LetterSide.Invisible && left == hasLeft
        val alignment = if (left) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight
        WaveRail(
            widthPx, letters, selected, left, visible,
            Modifier.align(alignment).width((if (visible) 42.dp else 25.dp) + extra).fillMaxHeight(),
            onJump,
        )
    }
}

@Composable
private fun WaveRail(
    widthPx: Float,
    letters: List<String>,
    selected: String?,
    left: Boolean,
    visible: Boolean,
    modifier: Modifier,
    onJump: (String) -> Unit,
) {
    val host = activity
    val vm = model
    val dir = directory
    val density = LocalDensity.current
    val view = LocalView.current
    val textMeasurer = rememberTextMeasurer(cacheSize = letters.size * 3)
    val color = ink
    val highlight = accent
    val style = TextStyle(fontFamily = face, fontWeight = FontWeight.Medium, shadow = shadow)
    val touch by rememberUpdatedState(onJump)
    val motion = LocalWave.current
    var origin by remember { mutableFloatStateOf(0f) }
    var pressed by remember { mutableStateOf(false) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var lastUp by remember { mutableLongStateOf(-500L) }
    var lastY by remember { mutableFloatStateOf(-1000f) }
    val wave by animateFloatAsState(if (pressed) 1f else 0f, spring(.82f, 630f), label = "Rail wave")
    val keys = if (letters.isEmpty()) listOf(STAR, END) else letters
    val railSemantics = if (!visible) Modifier else Modifier.semantics {
        contentDescription = "App index"
        stateDescription = when (selected) { null, STAR -> "Favorites"; END -> "Settings"; else -> selected }
        customActions = keys.map { key -> CustomAccessibilityAction(
            when (key) { STAR -> "Favorites"; END -> "End of apps"; else -> key },
        ) { touch(key); true } }
        onClick("All apps") { touch(keys.getOrElse(1) { STAR }); true }
    }
    Canvas(modifier.then(railSemantics)
        .onGloballyPositioned { origin = it.positionInRoot().y }.pointerInput(keys, widthPx, vm.behavior.doubleTapLock, dir) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val geometry = RailGeometry(size.height.toFloat(), keys.size, density.density)
            down.consume()
            val doubleTap = vm.behavior.doubleTapLock && SystemClock.uptimeMillis() - lastUp < 320L &&
                abs(down.position.y - lastY) < 52.dp.toPx()
            if (doubleTap) {
                lastUp = -500L
                host.action(LOCK, dir)
                return@awaitEachGesture
            }
            var last = -1
            fun update(position: Offset) {
                val inward = if (left) position.x else size.width - position.x
                pointer = Offset(inward, position.y)
                val focus = geometry.focus(inward, position.y, widthPx)
                motion.center = origin + position.y
                motion.reach = focus.inward
                val index = geometry.at(position.y)
                if (index != last) {
                    if (vm.behavior.haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    last = index
                    touch(keys[index])
                }
            }
            pressed = true
            motion.left = left
            motion.spread = geometry.step * 2.85f
            motion.active = true
            update(down.position)
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (change.uptimeMillis - down.uptimeMillis < 250L &&
                            (change.position - down.position).getDistance() < 15.dp.toPx()) {
                            lastY = down.position.y
                            lastUp = SystemClock.uptimeMillis()
                        }
                        change.consume()
                        break
                    }
                    update(change.position)
                    change.consume()
                }
            } finally { pressed = false; motion.active = false }
        }
    }) {
        if (!visible && wave < .01f) return@Canvas
        if (motion.active && left != motion.left) return@Canvas
        val geometry = RailGeometry(size.height, keys.size, this.density)
        val base = size.width - if (visible) 19.dp.toPx() else 11.dp.toPx()
        val focusPoint = geometry.focus(pointer.x, pointer.y, widthPx)
        val y = pointer.y.coerceIn(0f, size.height)
        val alpha = if (visible) 1f else wave.coerceIn(0f, 1f)
        val normal = min(14f, geometry.step / this.density * .74f).coerceAtLeast(8f)
        val current = if (pressed) geometry.at(y) else keys.indexOf(selected)
        val expansion = wave.coerceIn(0f, 1f)
        val onAccent = if (highlight.luminance() > .2f) Color(0xff10242b) else Color.White
        // Draw the selected glyph last so it stays legible even on a short, densely packed rail.
        fun drawKey(index: Int, focus: Boolean) {
            val key = keys[index]
            val center = geometry.center(index)
            val power = if (focus) expansion else geometry.wave(y, index) * expansion
            val pull = if (focus && pressed) 1f else power
            val bend = if (focus) 0f else abs(focusPoint.y - y) * .75f
            val distance = base + (focusPoint.inward - base - bend) * pull
            val x = if (left) distance else size.width - distance
            val dy = center - y
            val cy = if (focus) center + (focusPoint.y - center) * pull else {
                // Open a gap for the circle without bunching the next few letters together.
                val steps = abs(dy) / geometry.step
                val room = 32.dp.toPx() - geometry.step * .5f +
                    (19.dp.toPx() - geometry.step).coerceAtLeast(0f) * (steps - .5f).coerceIn(0f, 3f)
                center + sign(dy) * room * exp(-steps * steps / 72f) * expansion
            }
            val point = Offset(x, cy)
            val fontSize = (normal + power * (if (focus) 12f else 5f)).roundToInt()
            val opacity = (if (focus) 1f else .88f) * alpha
            if (focus && expansion > .01f) {
                drawCircle(highlight, 22.dp.toPx() * expansion, point, alpha = expansion)
            }
            val fill = if (focus) lerp(highlight, onAccent, ((expansion - .35f) / .4f).coerceIn(0f, 1f)) else color
            when (key) {
                STAR -> {
                    val r = fontSize.dp.toPx() * .53f
                    val path = Path()
                    for (n in 0..9) {
                        val angle = PI / 5 * n - PI * .5
                        val radius = if (n % 2 == 0) r else r * .49f
                        val px = x + (cos(angle) * radius).toFloat()
                        val py = cy + (sin(angle) * radius).toFloat()
                        if (n == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    if (focus) drawPath(path, fill, opacity)
                    else drawPath(path, fill, opacity, style = Stroke(1.45.dp.toPx()))
                }
                END -> drawCircle(fill, (fontSize * .18f).dp.toPx(), point, opacity)
                else -> {
                    val textStyle = style.copy(fontSize = (fontSize / fontScale).sp,
                        shadow = if (focus && expansion > .5f) null else style.shadow)
                    val result = textMeasurer.measure(key, textStyle)
                    drawText(result, fill, Offset(x - result.size.width / 2f, cy - result.size.height / 2f), alpha = opacity)
                }
            }
        }
        keys.indices.forEach { if (it != current) drawKey(it, false) }
        if (current in keys.indices) drawKey(current, true)
    }
}
