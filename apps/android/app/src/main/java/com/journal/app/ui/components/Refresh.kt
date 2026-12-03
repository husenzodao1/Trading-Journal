package com.journal.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.journal.app.ui.theme.C
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pull-to-refresh: pulling a list down at its top opens empty space above it (same colour as the screen, no line)
 * with three candles. While refreshing they bounce one after another; afterwards the space slides back up.
 */
@Composable
fun CandleRefresh(onRefresh: suspend () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val den = LocalDensity.current
    val trigger = with(den) { 76.dp.toPx() }
    val hold = with(den) { 70.dp.toPx() }
    val maxPull = with(den) { 140.dp.toPx() }
    var pull by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    suspend fun animateTo(to: Float, spec: androidx.compose.animation.core.AnimationSpec<Float>) = androidx.compose.animation.core.animate(pull, to, animationSpec = spec) { v, _ -> pull = v }
    var refreshing by remember { mutableStateOf(false) }
    val refresh by rememberUpdatedState(onRefresh)
    val on by rememberUpdatedState(enabled)

    val conn = remember {
        object : NestedScrollConnection {
            // Scrolling back up first closes the opened space
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (refreshing || available.y >= 0f || pull <= 0f) return Offset.Zero
                val next = (pull + available.y).coerceAtLeast(0f)
                val used = next - pull
                pull = next
                return Offset(0f, used)
            }
            // At the top of the list the rest of a downward drag opens the space (with resistance)
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!on || refreshing || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                val resist = 0.55f * (1f - pull / maxPull).coerceIn(0.15f, 1f)
                pull = min(maxPull, pull + available.y * resist)
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull <= 0f || refreshing) return Velocity.Zero
                if (pull >= trigger) {
                    refreshing = true
                    animateTo(hold, spring(dampingRatio = 0.8f, stiffness = 500f))
                    scope.launch {
                        val t0 = System.currentTimeMillis()
                        runCatching { refresh() }
                        // Let the bounce be seen at least once
                        val left = 900L - (System.currentTimeMillis() - t0)
                        if (left > 0) kotlinx.coroutines.delay(left)
                        refreshing = false
                        animateTo(0f, tween(320, easing = FastOutSlowInEasing))
                    }
                } else animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                return available
            }
        }
    }
    Box(modifier.clipToBounds().nestedScroll(conn)) {
        val h = pull
        if (h > 0.5f) RefreshCandles(Modifier.fillMaxWidth().height(with(den) { h.toDp() }), (h / trigger).coerceIn(0f, 1.4f), refreshing)
        Box(Modifier.fillMaxSize().offset { IntOffset(0, h.roundToInt()) }) { content() }
    }
}

/** Three equal candles — sides white and a bit lower, the middle one red and higher; no outline, very soft corners */
@Composable
internal fun RefreshCandles(modifier: Modifier, progress: Float, active: Boolean) {
    val inf = rememberInfiniteTransition(label = "rc")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1050, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Canvas(modifier) {
        val unit = 1.dp.toPx()
        val bw = 9f * unit                 // body width (all three equal)
        val bh = 18f * unit                // body height
        val gap = 9f * unit
        val cy = size.height / 2f + 6f * unit
        val cx = size.width / 2f
        val appear = progress.coerceIn(0f, 1f)
        listOf(Triple(-1, Color(0xFFE8EAEE), 0f), Triple(0, C.Danger, 6f * unit), Triple(1, Color(0xFFE8EAEE), 0f)).forEachIndexed { i, (pos, col, lift) ->
            // While pulling: each candle rises into place one after another; while refreshing: sequential bounce
            val local = ((appear - i * 0.12f) / 0.76f).coerceIn(0f, 1f)
            val phase = ((t - i * 0.16f) % 1f + 1f) % 1f
            val bounce = if (active) abs(sin(phase * PI)).toFloat() else 0f            // 0 on the ground … 1 at the top
            val rising = active && phase < 0.5f
            val jump = 10f * unit * bounce
            val x = cx + pos * (bw + gap)
            val base = cy - lift - jump + (1f - local) * 14f * unit
            val alpha = local
            // Lower wick: gone at landing, grows while the candle rises (longer the faster it goes up)
            val speed = if (rising) abs(kotlin.math.cos(phase * PI)).toFloat() else 0f
            val lower = if (active) 9f * unit * bounce * (0.45f + 0.55f * speed) else 6f * unit * local
            drawCandle(col.copy(alpha = alpha), x, base, bw, bh, upper = 4f * unit, lower = lower, unit = unit)
        }
    }
}

private fun DrawScope.drawCandle(col: Color, x: Float, bottom: Float, bw: Float, bh: Float, upper: Float, lower: Float, unit: Float) {
    val top = bottom - bh
    val w = 1.6f * unit
    // Wicks stop at the body edge — never drawn inside it (the candles fade in with transparency)
    drawLine(col, Offset(x, top - upper), Offset(x, top), w, StrokeCap.Butt)
    if (lower > 0.5f) drawLine(col, Offset(x, bottom), Offset(x, bottom + lower), w, StrokeCap.Butt)
    drawRoundRect(col, Offset(x - bw / 2f, top), Size(bw, bh), CornerRadius(bw * 0.38f, bw * 0.38f))
}
