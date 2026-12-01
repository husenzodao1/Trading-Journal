package com.journal.app.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.journal.app.domain.Candle
import com.journal.app.domain.Fmt
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.T
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Serializable
data class ChartTrade(val direction: String, val entry: Double, val exit: Double?, val sl: Double?, val tp: Double?, val pnl: Double, val openedAt: Long, val closedAt: Long?)
data class TapEvent(val bar: Candle? = null, val near: Boolean = false)

/**
 * Чарти шамъии аслии Compose (бе WebView):
 *  • 1 ангушт уфуқӣ — кашидан; 2 ангушт — зум; ҳаракати амудӣ ба скролли саҳифа дода мешавад;
 *  • зарбаи қасдан (< 6dp, < 300ms) — инспексияи шамъ; наздик ба маркерҳо → сатҳҳо;
 *  • маркерҳои BUY/SELL ва EXIT, хатҳои ENTRY/EXIT/SL/TP (танҳо ҳангоми levels).
 */
@Composable
fun NativeChart(
    candles: List<Candle>, trade: ChartTrade?, decimals: Int, levels: Boolean, visible: Int?, fitKey: Any?,
    tz: String, onTap: (TapEvent) -> Unit, modifier: Modifier = Modifier, interactive: Boolean = true,
) {
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    val slop = LocalViewConfiguration.current.touchSlop
    val tapSlop = with(density) { 6.dp.toPx() }
    val edge = with(density) { 24.dp.toPx() }
    val data = if (visible != null) candles.take(visible.coerceIn(1, candles.size)) else candles
    val dataNow by rememberUpdatedState(data)
    val tradeNow by rememberUpdatedState(trade)
    val tapCb by rememberUpdatedState(onTap)

    // Ҳолати намоиш: barsVisible — шумораи шамъҳои намоён; rightIdx — индекси шамъи охирини намоён (float)
    var barsVisible by remember { mutableFloatStateOf(80f) }
    var rightIdx by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(fitKey) { barsVisible = min(max(30f, candles.size.toFloat()), 150f); rightIdx = candles.size - 1f + 3f }
    LaunchedEffect(data.size) { if (rightIdx >= data.size - 4) rightIdx = data.size - 1f + 3f }

    val axisW = with(density) { 58.dp.toPx() }
    val timeH = with(density) { 18.dp.toPx() }

    Canvas(
        modifier.fillMaxSize().then(if (!interactive) Modifier else Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.position.x < edge) return@awaitEachGesture // канори чап — барои drawer
                val t0 = System.currentTimeMillis()
                var moved = 0f; var locked: Char? = null
                var lastPinch = 0f
                while (true) {
                    val ev = awaitPointerEvent()
                    val pressed = ev.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    val plotW = size.width - axisW
                    val barW = plotW / barsVisible
                    if (pressed.size >= 2) {
                        // Зум бо ду ангушт
                        val d = hypot(pressed[0].position.x - pressed[1].position.x, pressed[0].position.y - pressed[1].position.y)
                        if (lastPinch > 0f && d > 0f) barsVisible = (barsVisible * lastPinch / d).coerceIn(15f, max(30f, dataNow.size + 10f))
                        lastPinch = d; locked = 'z'
                        ev.changes.forEach { it.consume() }
                        continue
                    }
                    val ch = pressed.first()
                    val dlt = ch.positionChange()
                    moved += abs(dlt.x) + abs(dlt.y)
                    if (locked == null) {
                        val tot = ch.position - down.position
                        if (abs(tot.x) > slop && abs(tot.x) > abs(tot.y)) locked = 'h'
                        else if (abs(tot.y) > slop) { locked = 'v'; break } // скролли саҳифа
                    }
                    if (locked == 'h') {
                        rightIdx = (rightIdx - dlt.x / barW).coerceIn(min(barsVisible / 3f, dataNow.size - 1f), dataNow.size - 1f + barsVisible * 0.5f)
                        ch.consume()
                    }
                }
                // Зарбаи қасдан
                if (locked == null && moved < tapSlop && System.currentTimeMillis() - t0 < 300) {
                    val plotW = size.width - axisW
                    val barW = plotW / barsVisible
                    val idx = (rightIdx - (plotW - down.position.x) / barW).roundToInt()
                    val list = dataNow
                    val bar = list.getOrNull(idx)
                    var near = false
                    val tr = tradeNow
                    if (tr != null && bar != null) {
                        val ei = list.indexOfLast { it.time <= tr.openedAt }
                        val xi = tr.closedAt?.let { c -> list.indexOfLast { it.time <= c } } ?: -1
                        near = abs(idx - ei) <= 4 || (xi >= 0 && abs(idx - xi) <= 4)
                    }
                    tapCb(TapEvent(bar, near))
                }
            }
        }),
    ) {
        drawChart(tm, data, trade, decimals, levels, barsVisible, rightIdx, axisW, timeH, tz)
    }
}

private fun DrawScope.drawChart(
    tm: TextMeasurer, data: List<Candle>, trade: ChartTrade?, dec: Int, levels: Boolean,
    barsVisible: Float, rightIdx: Float, axisW: Float, timeH: Float, tz: String,
) {
    drawRect(C.Surface)
    if (data.isEmpty()) return
    val plotW = size.width - axisW
    val plotH = size.height - timeH
    val barW = plotW / barsVisible
    val first = max(0, floor(rightIdx - barsVisible).toInt())
    val last = min(data.size - 1, rightIdx.toInt() + 1)
    if (first > last) return
    val vis = data.subList(first, last + 1)
    var lo = vis.minOf { it.low }; var hi = vis.maxOf { it.high }
    if (levels && trade != null) listOfNotNull(trade.sl, trade.tp, trade.entry, trade.exit).forEach { lo = min(lo, it); hi = max(hi, it) }
    val pad = max(hi - lo, max(abs(hi) * 1e-6, 1e-9)) * 0.12; lo -= pad; hi += pad
    fun y(p: Double) = (plotH * (1 - (p - lo) / (hi - lo))).toFloat()
    fun x(i: Int) = plotW - (rightIdx - i) * barW
    val fmt = { v: Double -> String.format(Locale.US, "%.${dec}f", v) }
    val label = T.mono(9, color = C.TextSecondary)

    // Тӯр ва меҳвари нарх
    for (k in 0..4) {
        val p = lo + (hi - lo) * k / 4
        val yy = y(p)
        drawLine(C.Elevated, Offset(0f, yy), Offset(plotW, yy), 1f)
        val txt = tm.measure(fmt(p), label)
        drawText(txt, topLeft = Offset(plotW + 6f, (yy - txt.size.height / 2f).coerceIn(0f, plotH - txt.size.height)))
    }
    drawLine(C.Hairline, Offset(plotW, 0f), Offset(plotW, plotH), 1f)
    drawLine(C.Hairline, Offset(0f, plotH), Offset(size.width, plotH), 1f)

    // Меҳвари вақт (≈ 4 тамға)
    val step = max(1, ((last - first) / 4f).toInt())
    var i = first + step / 2
    while (i <= last) {
        val xx = x(i)
        if (xx in 20f..(plotW - 20f)) {
            val z = Instant.ofEpochSecond(data[i].time).atZone(Fmt.zone(tz))
            val s = if (step * (data.getOrNull(1)?.let { it.time - data[0].time } ?: 60) >= 86400) "${z.dayOfMonth} ${Fmt.MONTHS_SHORT[z.monthValue - 1]}" else String.format(Locale.US, "%02d:%02d", z.hour, z.minute)
            val txt = tm.measure(s, label)
            drawText(txt, topLeft = Offset(xx - txt.size.width / 2f, plotH + 3f))
        }
        i += step
    }

    // Шамъҳо
    val bodyW = (barW * 0.62f).coerceAtLeast(1f)
    for (k in first..last) {
        val c = data[k]; val xx = x(k)
        if (xx < -barW || xx > plotW + barW) continue
        val col = if (c.close >= c.open) C.Emerald else C.Danger
        drawLine(col, Offset(xx, y(c.high)), Offset(xx, y(c.low)), max(1f, barW * 0.08f))
        val top = y(max(c.open, c.close)); val bot = y(min(c.open, c.close))
        drawRect(col, Offset(xx - bodyW / 2, top), Size(bodyW, (bot - top).coerceAtLeast(1f)))
    }

    // Нархи охирин
    data.last().let { c ->
        val yy = y(c.close).coerceIn(0f, plotH)
        val col = if (c.close >= c.open) C.Emerald else C.Danger
        val txt = tm.measure(fmt(c.close), T.mono(9, color = C.Canvas))
        drawRect(col, Offset(plotW + 2f, yy - txt.size.height / 2f - 2f), Size(axisW - 2f, txt.size.height + 4f))
        drawText(txt, topLeft = Offset(plotW + 6f, yy - txt.size.height / 2f))
    }

    // Савдо: маркерҳо ва сатҳҳо
    if (trade != null) {
        val ei = data.indexOfLast { it.time <= trade.openedAt }
        val lastT = data.last().time
        val stepSec = if (data.size > 1) data[data.size - 1].time - data[data.size - 2].time else 60
        val buy = trade.direction == "BUY"
        if (levels) {
            fun lvl(p: Double?, col: Color, name: String, dash: FloatArray) {
                if (p == null) return
                val yy = y(p)
                drawLine(col, Offset(0f, yy), Offset(plotW, yy), 1.2f, pathEffect = PathEffect.dashPathEffect(dash))
                val txt = tm.measure("$name ${fmt(p)}", T.mono(9, color = C.Canvas))
                drawRect(col, Offset(plotW - txt.size.width - 10f, yy - txt.size.height - 3f), Size(txt.size.width + 8f, txt.size.height + 2f))
                drawText(txt, topLeft = Offset(plotW - txt.size.width - 6f, yy - txt.size.height - 2f))
            }
            lvl(trade.sl, C.Danger, "SL", floatArrayOf(10f, 8f))
            lvl(trade.tp, C.Emerald, "TP", floatArrayOf(10f, 8f))
            if (ei >= 0 && trade.openedAt < lastT + stepSec) lvl(trade.entry, C.TextPrimary, "ENTRY", floatArrayOf(3f, 5f))
            if (trade.exit != null && trade.closedAt != null && trade.closedAt < lastT + stepSec) lvl(trade.exit, if (trade.pnl >= 0) C.Emerald else C.Danger, "EXIT", floatArrayOf(3f, 5f))
        }
        if (ei in first..last && trade.openedAt < lastT + stepSec) {
            val xx = x(ei); val col = if (buy) C.Emerald else C.Danger
            val tip = if (buy) y(data[ei].low) + 8f else y(data[ei].high) - 8f
            val p = Path().apply {
                moveTo(xx, tip)
                if (buy) { lineTo(xx - 7f, tip + 11f); lineTo(xx + 7f, tip + 11f) } else { lineTo(xx - 7f, tip - 11f); lineTo(xx + 7f, tip - 11f) }
                close()
            }
            drawPath(p, col)
            val txt = tm.measure(trade.direction, T.mono(9, color = col))
            drawText(txt, topLeft = Offset(xx - txt.size.width / 2f, if (buy) tip + 13f else tip - 13f - txt.size.height))
        }
        trade.closedAt?.let { ca ->
            val xi = data.indexOfLast { it.time <= ca }
            if (xi in first..last && trade.exit != null && ca < lastT + stepSec) drawCircle(if (trade.pnl >= 0) C.Emerald else C.Danger, 5f, Offset(x(xi), y(trade.exit)))
        }
    }
}
