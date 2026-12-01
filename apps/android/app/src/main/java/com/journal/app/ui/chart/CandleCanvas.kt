package com.journal.app.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import com.journal.app.domain.Candle
import com.journal.app.ui.theme.C
import kotlin.math.max
import kotlin.math.min

/** Рендерери Compose Canvas барои inline_chart-и AI: шамъҳо + маркерҳои BUY/SELL + ENTRY/EXIT/SL/TP */
@Composable
fun CandleCanvas(candles: List<Candle>, trade: ChartTrade?, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        if (candles.isEmpty()) return@Canvas
        val levels = listOfNotNull(trade?.sl, trade?.tp, trade?.entry, trade?.exit)
        var lo = min(candles.minOf { it.low }, levels.minOrNull() ?: Double.MAX_VALUE)
        var hi = max(candles.maxOf { it.high }, levels.maxOrNull() ?: -Double.MAX_VALUE)
        val pad = (hi - lo).coerceAtLeast(1e-9) * 0.08; lo -= pad; hi += pad
        val w = size.width; val h = size.height
        val step = w / candles.size
        val body = (step * 0.6f).coerceAtLeast(1f)
        fun y(p: Double) = (h * (1 - (p - lo) / (hi - lo))).toFloat()
        // Сатҳҳо
        trade?.let { t ->
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            t.sl?.let { drawLine(C.Danger, Offset(0f, y(it)), Offset(w, y(it)), 1f, pathEffect = dash) }
            t.tp?.let { drawLine(C.Emerald, Offset(0f, y(it)), Offset(w, y(it)), 1f, pathEffect = dash) }
            drawLine(C.TextPrimary.copy(alpha = 0.7f), Offset(0f, y(t.entry)), Offset(w, y(t.entry)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 4f)))
        }
        candles.forEachIndexed { i, c ->
            val x = i * step + step / 2
            val col = if (c.close >= c.open) C.Emerald else C.Danger
            drawLine(col, Offset(x, y(c.high)), Offset(x, y(c.low)), 1f)
            val top = y(max(c.open, c.close)); val bot = y(min(c.open, c.close))
            drawRect(col, Offset(x - body / 2, top), Size(body, (bot - top).coerceAtLeast(1f)))
        }
        trade?.let { t ->
            fun idx(ts: Long) = candles.indexOfLast { it.time <= ts }
            val ei = idx(t.openedAt)
            if (ei >= 0) {
                val x = ei * step + step / 2; val buy = t.direction == "BUY"
                val col = if (buy) C.Emerald else C.Danger
                val tipY = if (buy) y(candles[ei].low) + 6f else y(candles[ei].high) - 6f
                val p = Path().apply {
                    moveTo(x, tipY)
                    if (buy) { lineTo(x - 6f, tipY + 9f); lineTo(x + 6f, tipY + 9f) } else { lineTo(x - 6f, tipY - 9f); lineTo(x + 6f, tipY - 9f) }
                    close()
                }
                drawPath(p, col)
            }
            t.closedAt?.let { ca ->
                val xi = idx(ca)
                if (xi >= 0 && t.exit != null) drawCircle(if (t.pnl >= 0) C.Emerald else C.Danger, 4f, Offset(xi * step + step / 2, y(t.exit)))
            }
        }
        drawRect(C.Hairline, Offset.Zero, size, style = Stroke(0f))
    }
}
