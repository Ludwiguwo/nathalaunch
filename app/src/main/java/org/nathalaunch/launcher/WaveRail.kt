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
            if (amount <= 0f) translationX = 0f
            else {
                val d = ((center - motion.center).absoluteValue - size.height * .5f).coerceAtLeast(0f) / motion.spread
                val reach = if (motion.left) 70.dp.toPx() else -23.dp.toPx()
                translationX = amount * reach * exp(-.5f * d * d)
            }
        }
}

data class RailGeometry(val height: Float, val count: Int, val density: Float) {
    val step = min(21f * density, (height - 36f * density).coerceAtLeast(1f) / (count - 1).coerceAtLeast(1))
    val top = (height - (count - 1) * step) * .5f
    fun center(index: Int) = top + index * step
    fun at(y: Float) = ((y - top) / step).roundToInt().coerceIn(0, count - 1)
    fun wave(y: Float, index: Int): Float {
        val delta = (center(index) - y) / (step * 2.25f)
        return exp(-.5f * delta * delta)
    }
}

@Composable
fun BoxScope.WaveRails(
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
            letters, selected, left, visible,
            Modifier.align(alignment).width((if (visible) 42.dp else 25.dp) + extra).fillMaxHeight(),
            onJump,
        )
    }
}

@Composable
private fun WaveRail(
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
    var y by remember { mutableFloatStateOf(0f) }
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
        .onGloballyPositioned { origin = it.positionInRoot().y }.pointerInput(keys, vm.behavior.doubleTapLock, dir) {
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
            fun update(position: Float) {
                y = position.coerceIn(geometry.top, geometry.center(keys.lastIndex))
                motion.center = origin + y
                val index = geometry.at(y)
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
            update(down.position.y)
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
                    update(change.position.y)
                    change.consume()
                }
            } finally { pressed = false; motion.active = false }
        }
    }) {
        if (!visible && wave < .01f) return@Canvas
        if (motion.active && left != motion.left) return@Canvas
        val geometry = RailGeometry(size.height, keys.size, this.density)
        val sign = if (left) 1f else -1f
        val inward = if (visible) 19.dp.toPx() else 11.dp.toPx()
        val base = if (left) size.width - inward else inward
        val alpha = if (visible) 1f else wave.coerceIn(0f, 1f)
        val normal = min(14f, geometry.step / this.density * .74f).coerceAtLeast(8f)
        val current = if (pressed) geometry.at(y) else keys.indexOf(selected)
        keys.forEachIndexed { index, key ->
            val power = geometry.wave(y, index) * wave
            val focus = index == current
            val center = geometry.center(index)
            val raise = (center - y) * power * .46f
            val x = base + sign * (power * 54.dp.toPx() + wave * 6.dp.toPx())
            val cy = center + raise
            val point = Offset(x, cy)
            val fontSize = (normal + power * (if (focus) 13f else 5f)).roundToInt()
            val c = if (focus) highlight else color
            val opacity = (if (focus) 1f else .88f) * alpha
            if (focus && wave > .02f) {
                drawCircle(highlight, 20.dp.toPx() * wave, point, alpha = wave.coerceIn(0f, 1f))
            }
            val fill = if (focus && wave > .6f) {
                if (vm.look.lightText) Color(0xff10242b) else Color.White
            } else c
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
                    val result = textMeasurer.measure(key, style.copy(fontSize = (fontSize / fontScale).sp))
                    drawText(result, fill, Offset(x - result.size.width / 2f, cy - result.size.height / 2f), alpha = opacity)
                }
            }
        }
    }
}
