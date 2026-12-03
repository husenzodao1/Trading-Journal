package com.journal.app.domain

import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/** Математикаи универсалии савдо — айнан мисли packages/shared-types/src/math.ts */
enum class AssetClass(val wire: String) {
    CRYPTO_PERP("crypto_perp"), CRYPTO_SPOT("crypto_spot"), FOREX("forex"), STOCK("stock"), INDEX_FUTURE("index_future"), COMMODITY_FUTURE("commodity_future");
    companion object { fun of(s: String?) = entries.firstOrNull { it.wire == s } ?: STOCK }
}

enum class Session(val label: String, val short: String) { Asia("Осиё", "AS"), London("Лондон", "LN"), NewYork("Ню-Йорк", "NY") }

data class MathInput(
    val symbol: String, val assetClass: AssetClass, val contractSize: Double, val buy: Boolean,
    val entry: Double, val exit: Double?, val sl: Double?, val lot: Double, val leverage: Int,
    val commission: Double = 0.0, val swap: Double = 0.0, val quoteUsdRate: Double? = null,
)

object TradeMath {
    fun round2(v: Double, d: Int = 2): Double { val p = Math.pow(10.0, d.toDouble()); return round((v + 1e-12) * p) / p }

    private fun fx(symbol: String): Pair<String, String>? {
        val s = symbol.replace("=X", "").uppercase()
        return if (Regex("^[A-Z]{6}$").matches(s)) s.substring(0, 3) to s.substring(3) else null
    }

    fun margin(i: MathInput): Double {
        if (i.leverage <= 0 || i.lot <= 0) return 0.0
        if (i.assetClass == AssetClass.FOREX) {
            val p = fx(i.symbol)
            if (p?.first == "USD") return round2(i.lot * i.contractSize / i.leverage)
            val notional = i.entry * i.lot * i.contractSize
            if (p != null && p.second != "USD" && i.quoteUsdRate != null) return round2(notional * i.quoteUsdRate / i.leverage)
            return round2(notional / i.leverage)
        }
        return round2(i.entry * i.lot * i.contractSize / i.leverage)
    }

    fun grossPnl(i: MathInput): Double {
        val exit = i.exit ?: return 0.0
        val raw = (if (i.buy) 1 else -1) * (exit - i.entry) * i.lot * i.contractSize
        if (i.assetClass == AssetClass.FOREX) {
            val p = fx(i.symbol)
            if (p != null && p.second != "USD") {
                if (i.quoteUsdRate != null && i.quoteUsdRate > 0) return round2(raw * i.quoteUsdRate)
                if (p.first == "USD" || p.second in setOf("JPY", "CHF", "CAD")) return round2(raw / exit)
            }
        }
        return round2(raw)
    }

    fun netPnl(i: MathInput) = round2(grossPnl(i) + i.swap - i.commission)

    fun rr(buy: Boolean, entry: Double, exit: Double?, sl: Double?): Double {
        if (sl == null || exit == null) return 0.0
        val risk = abs(entry - sl)
        if (risk <= 0) return 0.0
        return round2((if (buy) 1 else -1) * (exit - entry) / risk)
    }

    fun session(epochSec: Long): Session {
        val h = Instant.ofEpochSecond(epochSec).atZone(ZoneOffset.UTC).hour
        return when (h) { in 8..12 -> Session.London; in 13..21 -> Session.NewYork; else -> Session.Asia }
    }

    fun disciplineScore(checked: Collection<String>, all: Collection<String>): Int {
        val total = (all + checked).toSet().size
        return if (total == 0) 0 else round(checked.toSet().size * 100.0 / total).toInt()
    }

    fun currentBalance(manual: Double, pnls: List<Double>) = round2(manual + pnls.sum())

    data class Stats(val count: Int, val wins: Int, val losses: Int, val winRate: Double, val netPnl: Double, val profitFactor: Double, val avgRR: Double, val maxDrawdown: Double, val maxDrawdownPct: Double)

    /** pnl, rr, openedAt (epoch) */
    fun stats(trades: List<Triple<Double, Double, Long>>, start: Double): Stats {
        val chrono = trades.sortedBy { it.third }
        val wins = chrono.count { it.first > 0 }
        val losses = chrono.count { it.first < 0 }
        val gp = chrono.filter { it.first > 0 }.sumOf { it.first }
        val gl = abs(chrono.filter { it.first < 0 }.sumOf { it.first })
        var eq = start; var peak = start; var dd = 0.0; var ddPct = 0.0
        for (t in chrono) { eq += t.first; peak = max(peak, eq); val d = peak - eq; if (d > dd) { dd = d; ddPct = if (peak > 0) d / peak * 100 else 0.0 } }
        val n = chrono.size
        return Stats(n, wins, losses, if (n > 0) round2(wins * 100.0 / n, 1) else 0.0, round2(chrono.sumOf { it.first }),
            if (gl > 0) round2(gp / gl) else if (gp > 0) 99.0 else 0.0, if (n > 0) round2(chrono.sumOf { it.second } / n) else 0.0, round2(dd), round2(ddPct, 1))
    }

    fun clamp(v: Double, lo: Double, hi: Double) = min(hi, max(lo, v))
}
