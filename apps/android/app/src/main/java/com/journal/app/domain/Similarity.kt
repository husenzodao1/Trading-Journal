package com.journal.app.domain

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Serializable
data class Candle(val time: Long, val open: Double, val high: Double, val low: Double, val close: Double, val volume: Double = 0.0)

/** 16 шамъ → 64 хусусияти ATR-нормализатсияшуда → L2; DTW; 0.6·cos + 0.4·dtw */
object Similarity {
    const val WINDOW = 16

    fun atr(c: List<Candle>): Double {
        if (c.isEmpty()) return 0.0
        var s = 0.0
        c.forEachIndexed { i, k -> val pc = if (i > 0) c[i - 1].close else k.open; s += max(k.high - k.low, max(abs(k.high - pc), abs(k.low - pc))) }
        return s / c.size
    }

    fun windowEndingAt(c: List<Candle>, openedSec: Long, size: Int = WINDOW): List<Candle> {
        val sorted = c.sortedBy { it.time }
        val end = sorted.indexOfLast { it.time <= openedSec }
        if (end < 0) return emptyList()
        return sorted.subList(max(0, end - size + 1), end + 1)
    }

    fun features(w: List<Candle>): DoubleArray? {
        if (w.size < 4) return null
        val a = atr(w).takeIf { it > 0 } ?: 1e-9
        val f = ArrayList<Double>(WINDOW * 4)
        repeat(WINDOW - w.size) { f.addAll(listOf(0.0, 0.0, 0.0, 0.0)) }
        w.forEachIndexed { i, c ->
            val prev = if (i > 0) w[i - 1].close else c.open
            f += (c.close - c.open) / a; f += (c.high - max(c.open, c.close)) / a
            f += (min(c.open, c.close) - c.low) / a; f += (c.close - prev) / a
        }
        val clipped = f.map { if (it.isFinite()) it.coerceIn(-10.0, 10.0) else 0.0 }
        val n = sqrt(clipped.sumOf { it * it })
        return DoubleArray(clipped.size) { if (n > 0) clipped[it] / n else 0.0 }
    }

    fun cosine(a: DoubleArray, b: DoubleArray): Double {
        var d = 0.0; var na = 0.0; var nb = 0.0
        for (i in 0 until min(a.size, b.size)) { d += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
        return if (na > 0 && nb > 0) d / sqrt(na * nb) else 0.0
    }

    private fun z(x: List<Double>): List<Double> {
        val m = x.average(); val sd = sqrt(x.sumOf { (it - m) * (it - m) } / x.size).takeIf { it > 0 } ?: 1.0
        return x.map { (it - m) / sd }
    }

    fun dtwDistance(a: List<Double>, b: List<Double>): Double {
        if (a.isEmpty() || b.isEmpty()) return Double.POSITIVE_INFINITY
        val x = z(a); val y = z(b)
        val d = Array(x.size + 1) { DoubleArray(y.size + 1) { Double.POSITIVE_INFINITY } }
        d[0][0] = 0.0
        for (i in 1..x.size) for (j in 1..y.size) d[i][j] = abs(x[i - 1] - y[j - 1]) + minOf(d[i - 1][j], d[i][j - 1], d[i - 1][j - 1])
        return d[x.size][y.size] / (x.size + y.size)
    }

    fun dtwSimilarity(a: List<Candle>, b: List<Candle>): Double {
        val d = dtwDistance(a.map { it.close }, b.map { it.close })
        return if (d.isFinite()) 1 / (1 + d) else 0.0
    }

    fun combined(cos: Double, dtw: Double): Int = ((0.6 * max(0.0, cos) + 0.4 * dtw) * 100).roundToInt().coerceIn(1, 99)
}
