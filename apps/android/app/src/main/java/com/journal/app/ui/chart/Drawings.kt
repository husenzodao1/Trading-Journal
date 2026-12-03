package com.journal.app.ui.chart

import android.content.Context
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import com.journal.app.domain.Candle
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.T
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** A chart point anchored to time (epoch seconds, may fall between candles) and price — survives zoom and timeframe changes */
@Serializable
data class DPoint(val t: Double, val p: Double)

/** One drawing: trend line, ray, horizontal / vertical line, rectangle or Fibonacci retracement */
@Serializable
data class Drawing(val id: String, val type: String, val a: DPoint, val b: DPoint? = null)

object DrawTools {
    const val TREND = "trend"; const val RAY = "ray"; const val HLINE = "hline"; const val VLINE = "vline"; const val RECT = "rect"; const val FIB = "fib"
    val ALL = listOf(TREND, RAY, HLINE, VLINE, RECT, FIB)
    fun onePoint(type: String) = type == HLINE || type == VLINE
    val LINE = Color(0xFF5B9CFF)
    val FIB_LEVELS = listOf(0.0, 0.236, 0.382, 0.5, 0.618, 0.786, 1.0)
}

/** Drawings are kept on the phone, per pair */
object DrawingStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val ser = ListSerializer(Drawing.serializer())
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("chart_drawings", Context.MODE_PRIVATE)
    fun load(ctx: Context, key: String): List<Drawing> = runCatching { prefs(ctx).getString(key, null)?.let { json.decodeFromString(ser, it) } }.getOrNull() ?: emptyList()
    fun save(ctx: Context, key: String, list: List<Drawing>) { prefs(ctx).edit().putString(key, json.encodeToString(ser, list)).apply() }
}

/** Time ↔ fractional candle index (works between candles, before the first and after the last one) */
internal object TimeAxis {
    private fun step(data: List<Candle>) = if (data.size > 1) (data[data.size - 1].time - data[data.size - 2].time).toDouble() else 60.0
    fun idx(data: List<Candle>, t: Double): Float {
        if (data.isEmpty()) return 0f
        val st = step(data)
        if (t <= data.first().time) return ((t - data.first().time) / st).toFloat()
        if (t >= data.last().time) return (data.size - 1 + (t - data.last().time) / st).toFloat()
        var lo = 0; var hi = data.size - 1
        while (hi - lo > 1) { val m = (lo + hi) / 2; if (data[m].time <= t) lo = m else hi = m }
        val span = (data[hi].time - data[lo].time).toDouble().coerceAtLeast(1.0)
        return (lo + (t - data[lo].time) / span).toFloat()
    }
    fun time(data: List<Candle>, i: Float): Double {
        if (data.isEmpty()) return 0.0
        val st = step(data)
        if (i <= 0f) return data.first().time + i * st
        if (i >= data.size - 1) return data.last().time + (i - (data.size - 1)) * st
        val a = i.toInt(); val f = i - a
        return data[a].time + (data[a + 1].time - data[a].time) * f.toDouble()
    }
}

/** Screen geometry of the plot (for drawing and hit tests) */
internal class PlotGeo(val data: List<Candle>, val plotW: Float, val plotH: Float, val lo: Double, val hi: Double, val rightIdx: Float, val barsVisible: Float) {
    val barW get() = plotW / barsVisible
    fun x(p: DPoint) = plotW - (rightIdx - TimeAxis.idx(data, p.t)) * barW
    fun y(price: Double) = (plotH * (1 - (price - lo) / (hi - lo))).toFloat()
    fun at(p: DPoint) = Offset(x(p), y(p.p))
    fun point(o: Offset) = DPoint(TimeAxis.time(data, rightIdx - (plotW - o.x) / barW), hi - (o.y / plotH) * (hi - lo))
}

private fun segDist(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x; val dy = b.y - a.y
    val l2 = dx * dx + dy * dy
    if (l2 < 1e-3f) return hypot(p.x - a.x, p.y - a.y)
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / l2).coerceIn(0f, 1f)
    return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
}

/** Ray end: from a through b to the plot border */
private fun rayEnd(a: Offset, b: Offset, g: PlotGeo): Offset {
    val dx = b.x - a.x; val dy = b.y - a.y
    if (abs(dx) < 1e-3f && abs(dy) < 1e-3f) return b
    val k = (4f * max(g.plotW, g.plotH)) / max(abs(dx), abs(dy))
    return Offset(a.x + dx * k, a.y + dy * k)
}

/** Distance (px) from a finger to a drawing; Float.MAX_VALUE when far */
internal fun hitDistance(d: Drawing, p: Offset, g: PlotGeo): Float {
    val a = g.at(d.a); val b = d.b?.let { g.at(it) }
    return when (d.type) {
        DrawTools.HLINE -> abs(p.y - a.y)
        DrawTools.VLINE -> abs(p.x - a.x)
        DrawTools.TREND -> if (b != null) segDist(p, a, b) else Float.MAX_VALUE
        DrawTools.RAY -> if (b != null) segDist(p, a, rayEnd(a, b, g)) else Float.MAX_VALUE
        DrawTools.RECT, DrawTools.FIB -> if (b == null) Float.MAX_VALUE else {
            val l = min(a.x, b.x); val r = if (d.type == DrawTools.FIB) max(max(a.x, b.x), g.plotW) else max(a.x, b.x)
            val t = min(a.y, b.y); val bt = max(a.y, b.y)
            if (p.x in l..r && p.y in t..bt) 0f else Float.MAX_VALUE
        }
        else -> Float.MAX_VALUE
    }
}

/** Handles of a drawing (screen points that can be dragged) */
internal fun handles(d: Drawing, g: PlotGeo): List<Offset> = listOfNotNull(g.at(d.a), d.b?.let { g.at(it) })

internal fun DrawScope.drawDrawings(tm: TextMeasurer, list: List<Drawing>, selected: String?, g: PlotGeo, dec: Int) {
    val px = density
    list.forEach { d ->
        val sel = d.id == selected
        val a = g.at(d.a); val b = d.b?.let { g.at(it) }
        val w = (if (sel) 2f else 1.4f) * px
        when (d.type) {
            DrawTools.TREND -> if (b != null) drawLine(DrawTools.LINE, a, b, w)
            DrawTools.RAY -> if (b != null) drawLine(DrawTools.LINE, a, rayEnd(a, b, g), w)
            DrawTools.HLINE -> {
                drawLine(DrawTools.LINE, Offset(0f, a.y), Offset(g.plotW, a.y), w)
                val txt = tm.measure(String.format(Locale.US, "%.${dec}f", d.a.p), T.mono(8, color = DrawTools.LINE))
                drawText(txt, topLeft = Offset(4f * px, a.y - txt.size.height - 1f * px))
            }
            DrawTools.VLINE -> drawLine(DrawTools.LINE, Offset(a.x, 0f), Offset(a.x, g.plotH), w)
            DrawTools.RECT -> if (b != null) {
                val tl = Offset(min(a.x, b.x), min(a.y, b.y)); val sz = Size(abs(b.x - a.x), abs(b.y - a.y))
                drawRoundRect(C.Amber.copy(alpha = 0.12f), tl, sz, CornerRadius(2f, 2f))
                drawRoundRect(C.Amber.copy(alpha = if (sel) 0.9f else 0.55f), tl, sz, CornerRadius(2f, 2f), style = Stroke(w))
            }
            DrawTools.FIB -> if (b != null) {
                val l = min(a.x, b.x); val r = g.plotW
                var lastLabelY = Float.NaN
                DrawTools.FIB_LEVELS.forEach { lv ->
                    val price = d.b.p + (d.a.p - d.b.p) * lv
                    val y = g.y(price)
                    val col = when (lv) { 0.5, 0.618 -> C.Amber; 0.0, 1.0 -> C.TextSecondary; else -> C.TextMuted }
                    drawLine(col.copy(alpha = 0.85f), Offset(l, y), Offset(r, y), 1f * px)
                    val txt = tm.measure(String.format(Locale.US, "%s  %.${dec}f", if (lv == 0.0 || lv == 1.0) lv.toInt().toString() else lv.toString(), price), T.mono(8, color = col))
                    // Labels only where there is room (no overlapping text on a narrow range)
                    if (lastLabelY.isNaN() || abs(lastLabelY - y) > txt.size.height + 1f) { drawText(txt, topLeft = Offset(l + 3f * px, y - txt.size.height - 1f)); lastLabelY = y }
                }
                drawLine(C.TextMuted.copy(alpha = 0.6f), a, b, 1f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            }
        }
        if (sel) handles(d, g).forEach { h ->
            drawCircle(C.Canvas, 5.5f * px, h)
            drawCircle(C.TextPrimary, 5.5f * px, h, style = Stroke(1.5f * px))
        }
    }
}

/** Placement crosshair:  ──┼──  with the price on the axis and the time underneath */
internal fun DrawScope.drawCrosshair(tm: TextMeasurer, c: Offset, g: PlotGeo, dec: Int, axisW: Float, timeLabel: String) {
    val px = density
    val col = C.TextSecondary.copy(alpha = 0.75f)
    val gap = 7f * px
    val dash = PathEffect.dashPathEffect(floatArrayOf(5f * px, 4f * px))
    drawLine(col, Offset(0f, c.y), Offset(c.x - gap, c.y), 1f * px, pathEffect = dash)
    drawLine(col, Offset(c.x + gap, c.y), Offset(g.plotW, c.y), 1f * px, pathEffect = dash)
    drawLine(col, Offset(c.x, 0f), Offset(c.x, c.y - gap), 1f * px, pathEffect = dash)
    drawLine(col, Offset(c.x, c.y + gap), Offset(c.x, g.plotH), 1f * px, pathEffect = dash)
    drawCircle(C.TextPrimary, 2.2f * px, c)
    val pt = g.point(c)
    val txt = tm.measure(String.format(Locale.US, "%.${dec}f", pt.p), T.mono(9, color = C.TextPrimary))
    drawRect(C.Active, Offset(g.plotW + 2f, c.y - txt.size.height / 2f - 2f), Size(axisW - 2f, txt.size.height + 4f))
    drawText(txt, topLeft = Offset(g.plotW + 6f, c.y - txt.size.height / 2f))
    val tt = tm.measure(timeLabel, T.mono(9, color = C.TextPrimary))
    val tx = (c.x - tt.size.width / 2f).coerceIn(0f, g.plotW - tt.size.width)
    drawRect(C.Active, Offset(tx - 4f, g.plotH + 1f), Size(tt.size.width + 8f, tt.size.height + 2f))
    drawText(tt, topLeft = Offset(tx, g.plotH + 2f))
}
