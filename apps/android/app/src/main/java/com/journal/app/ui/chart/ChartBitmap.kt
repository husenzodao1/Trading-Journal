package com.journal.app.ui.chart

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.journal.app.R
import com.journal.app.domain.Candle
import com.journal.app.domain.Fmt
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Off-screen 16:9 chart snapshot (android.graphics) for automatic trade screenshots:
 * candles + ENTRY / SL / TP (+ EXIT) lines, BUY/SELL marker, title with timeframe.
 */
object ChartBitmap {
    private fun argb(hex: Long) = hex.toInt()
    private const val BG = 0xFF0D0F13
    private const val GRID = 0xFF1A1E26
    private const val TEXT2 = 0xFF7E8594
    private const val TEXT1 = 0xFFECEEF2
    private const val GREEN = 0xFF3ECF8E
    private const val RED = 0xFFE05A5A
    private const val HAIR = 0xFF22262F

    fun render(ctx: Context, candles: List<Candle>, t: ChartTrade, dec: Int, title: String, tz: String, w: Int = 1600, h: Int = 900): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(argb(BG))
        val mono = runCatching { ResourcesCompat.getFont(ctx, R.font.jetbrains_mono_400) }.getOrNull() ?: Typeface.MONOSPACE
        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = mono; textSize = 24f; color = argb(TEXT2) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val axis = 150f; val top = 64f; val bottom = 44f
        val pw = w - axis; val ph = h - top - bottom
        val data = focus(candles, t)
        if (data.isEmpty()) return bmp
        var lo = data.minOf { it.low }; var hi = data.maxOf { it.high }
        listOfNotNull(t.entry, t.sl, t.tp, t.exit).forEach { lo = min(lo, it); hi = max(hi, it) }
        val pad = max(hi - lo, abs(hi) * 1e-6) * 0.08; lo -= pad; hi += pad
        fun y(v: Double) = (top + ph * (1 - (v - lo) / (hi - lo))).toFloat()
        val bw = pw / data.size
        fun x(i: Int) = i * bw + bw / 2
        val fmt = { v: Double -> String.format(Locale.US, "%.${dec}f", v) }

        for (k in 0..5) {
            val v = lo + (hi - lo) * k / 5; val yy = y(v)
            p.color = argb(GRID); p.strokeWidth = 1.5f; c.drawLine(0f, yy, pw, yy, p)
            c.drawText(fmt(v), pw + 12f, yy + 8f, txt)
        }
        p.color = argb(HAIR); c.drawLine(pw, top, pw, top + ph, p)
        val step = max(1, data.size / 5)
        for (i in step / 2 until data.size step step) {
            val z = Instant.ofEpochSecond(data[i].time).atZone(Fmt.zone(tz))
            c.drawText(String.format(Locale.US, "%02d.%02d %02d:%02d", z.dayOfMonth, z.monthValue, z.hour, z.minute), x(i) - 70f, h - 12f, txt)
        }
        data.forEachIndexed { i, k ->
            p.color = argb(if (k.close >= k.open) GREEN else RED)
            p.strokeWidth = max(1.5f, bw * 0.1f); c.drawLine(x(i), y(k.high), x(i), y(k.low), p)
            val tp = y(max(k.open, k.close)); val bt = y(min(k.open, k.close))
            c.drawRect(RectF(x(i) - bw * 0.32f, tp, x(i) + bw * 0.32f, max(bt, tp + 1.5f)), p)
        }
        fun level(v: Double?, col: Long, name: String) {
            if (v == null) return
            val yy = y(v)
            p.color = argb(col); p.strokeWidth = 2.5f; p.pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
            c.drawLine(0f, yy, pw, yy, p); p.pathEffect = null
            val label = "$name ${fmt(v)}"
            val tw = txt.measureText(label)
            c.drawRect(RectF(pw - tw - 26f, yy - 34f, pw - 6f, yy - 4f), p)
            val old = txt.color; txt.color = argb(BG); c.drawText(label, pw - tw - 16f, yy - 11f, txt); txt.color = old
        }
        level(t.sl, RED, "SL"); level(t.tp, GREEN, "TP"); level(t.entry, TEXT1, if (t.pending) "LIMIT" else "ENTRY")
        if (t.exit != null) level(t.exit, if (t.pnl >= 0) GREEN else RED, "EXIT")
        val ei = data.indexOfLast { it.time <= t.openedAt }
        if (ei >= 0 && !t.pending) {
            val buy = t.direction == "BUY"
            val tip = if (buy) y(data[ei].low) + 14f else y(data[ei].high) - 14f
            p.color = argb(if (buy) GREEN else RED)
            c.drawPath(Path().apply { moveTo(x(ei), tip); if (buy) { lineTo(x(ei) - 14f, tip + 22f); lineTo(x(ei) + 14f, tip + 22f) } else { lineTo(x(ei) - 14f, tip - 22f); lineTo(x(ei) + 14f, tip - 22f) }; close() }, p)
        }
        val head = Paint(txt).apply { color = argb(TEXT1); textSize = 30f }
        c.drawText(title, 24f, 44f, head)
        return bmp
    }

    /** Window around the entry: up to 120 candles, entry at ~70% of the width */
    private fun focus(candles: List<Candle>, t: ChartTrade): List<Candle> {
        if (candles.size <= 120) return candles
        val ei = candles.indexOfLast { it.time <= t.openedAt }.let { if (it < 0) candles.size - 1 else it }
        val end = min(candles.size, max(ei + 36, 120))
        return candles.subList(max(0, end - 120), end)
    }

    fun webp(b: Bitmap): ByteArray = ByteArrayOutputStream().use { out ->
        @Suppress("DEPRECATION")
        b.compress(if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 86, out)
        out.toByteArray()
    }

    /** 4 main timeframes chosen by trade size: SL/TP distance relative to price */
    fun timeframesFor(entry: Double, sl: Double?, tp: Double?): List<String> {
        val dist = listOfNotNull(sl, tp).maxOfOrNull { abs(it - entry) } ?: (entry * 0.003)
        val pct = dist / entry * 100
        return when {
            pct < 0.25 -> listOf("M1", "M5", "M15", "H1")
            pct < 0.8 -> listOf("M5", "M15", "H1", "H4")
            pct < 2.5 -> listOf("M15", "H1", "H4", "D1")
            else -> listOf("H1", "H4", "D1", "D1").distinct()
        }
    }
}
