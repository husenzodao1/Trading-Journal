package com.journal.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TradeMathTest {
    private fun m(sym: String, ac: AssetClass, cs: Double, buy: Boolean, e: Double, x: Double?, sl: Double?, lot: Double, lev: Int, rate: Double? = null) = MathInput(sym, ac, cs, buy, e, x, sl, lot, lev, quoteUsdRate = rate)

    @Test fun catalogHas60() {
        assertEquals(60, Instruments.list.size)
        assertEquals(30, Instruments.list.count { it.assetClass == "crypto_perp" })
        assertEquals(100.0, Instruments.featured["XAUUSD"]!!.contractSize, 0.0)
        assertEquals(3, Instruments.featured["USDJPY"]!!.decimals)
    }
    @Test fun cryptoPerp() {
        val t = m("BTCUSDT", AssetClass.CRYPTO_PERP, 1.0, true, 94200.0, 95450.0, 93650.0, 0.5, 100)
        assertEquals(471.0, TradeMath.margin(t), 1e-9)
        assertEquals(625.0, TradeMath.grossPnl(t), 1e-9)
        assertEquals(-625.0, TradeMath.grossPnl(t.copy(buy = false)), 1e-9)
        assertEquals(2.27, TradeMath.rr(true, 94200.0, 95450.0, 93650.0), 1e-9)
    }
    @Test fun gold() {
        val t = m("XAUUSD", AssetClass.COMMODITY_FUTURE, 100.0, true, 2642.5, 2651.0, 2639.5, 0.6, 500)
        assertEquals(510.0, TradeMath.grossPnl(t), 1e-9)
        assertEquals(317.1, TradeMath.margin(t), 1e-9)
    }
    @Test fun oilIndexStock() {
        assertEquals(1250.0, TradeMath.grossPnl(m("USOIL", AssetClass.COMMODITY_FUTURE, 1000.0, true, 70.0, 71.25, null, 1.0, 100)), 1e-9)
        assertEquals(520.0, TradeMath.grossPnl(m("US30", AssetClass.INDEX_FUTURE, 1.0, false, 44880.0, 44620.0, null, 2.0, 100)), 1e-9)
        val nvda = m("NVDA", AssetClass.STOCK, 1.0, true, 120.0, 126.0, 117.0, 10.0, 5)
        assertEquals(240.0, TradeMath.margin(nvda), 1e-9)
        assertEquals(57.5, TradeMath.netPnl(nvda.copy(commission = 2.0, swap = -0.5)), 1e-9)
    }
    @Test fun forex() {
        val eu = m("EURUSD", AssetClass.FOREX, 100000.0, true, 1.0532, 1.0574, 1.0517, 1.0, 500)
        assertEquals(420.0, TradeMath.grossPnl(eu), 1e-6)
        assertEquals(210.64, TradeMath.margin(eu), 1e-9)
        val uj = m("USDJPY", AssetClass.FOREX, 100000.0, true, 150.0, 151.0, null, 1.0, 100)
        assertEquals(1000.0, TradeMath.margin(uj), 1e-9)
        assertEquals(662.25, TradeMath.grossPnl(uj), 1e-9)
        assertEquals(250.0, TradeMath.grossPnl(m("EURGBP", AssetClass.FOREX, 100000.0, true, 0.85, 0.852, null, 1.0, 100, 1.25)), 1e-6)
    }
    @Test fun sessionsAndBalance() {
        fun s(iso: String) = TradeMath.session(Instant.parse(iso).epochSecond)
        assertEquals(Session.Asia, s("2026-11-30T03:00:00Z"))
        assertEquals(Session.London, s("2026-11-30T08:00:00Z"))
        assertEquals(Session.London, s("2026-11-30T12:59:00Z"))
        assertEquals(Session.NewYork, s("2026-11-30T13:00:00Z"))
        assertEquals(Session.Asia, s("2026-11-30T22:00:00Z"))
        assertEquals(10826.0, TradeMath.currentBalance(10000.0, listOf(510.0, -144.0, 460.0)), 1e-9)
        assertEquals(75, TradeMath.disciplineScore(listOf("a", "b", "c"), listOf("a", "b", "c", "d")))
    }
    @Test fun stats() {
        val st = TradeMath.stats(listOf(Triple(500.0, 2.0, 1L), Triple(-300.0, -1.0, 2L), Triple(-200.0, -1.0, 3L), Triple(400.0, 2.0, 4L)), 10000.0)
        assertEquals(400.0, st.netPnl, 1e-9); assertEquals(50.0, st.winRate, 1e-9); assertEquals(1.8, st.profitFactor, 1e-9); assertEquals(500.0, st.maxDrawdown, 1e-9)
    }
}

class SimilarityTest {
    private fun mk(closes: List<Double>) = closes.mapIndexed { i, c -> Candle(1000L + i * 60, if (i > 0) closes[i - 1] else c, c + 1, c - 1, c) }
    private val up = listOf(10.0, 11.0, 12.0, 13.0, 12.0, 13.0, 14.0, 15.0, 16.0, 15.0, 16.0, 17.0, 18.0, 19.0, 18.0, 20.0)

    @Test fun features64Normalized() {
        val f = Similarity.features(mk(up))!!
        assertEquals(64, f.size)
        assertEquals(1.0, kotlin.math.sqrt(f.sumOf { it * it }), 1e-6)
    }
    @Test fun shiftedShapeIsIdentical() {
        val a = mk(up); val b = mk(up.map { it + 1000 })
        assertTrue(Similarity.cosine(Similarity.features(a)!!, Similarity.features(b)!!) > 0.99)
        assertTrue(Similarity.dtwSimilarity(a, b) > 0.99)
    }
    @Test fun oppositeTrendLow() {
        val c = mk(up.reversed())
        assertTrue(Similarity.cosine(Similarity.features(mk(up))!!, Similarity.features(c)!!) < 0)
        assertEquals(99, Similarity.combined(1.0, 1.0))
        assertTrue(Similarity.combined(-0.5, 0.2) >= 1)
    }
    @Test fun windowEndsAtOpen() {
        val w = Similarity.windowEndingAt(mk(up), 1000L + 5 * 60)
        assertEquals(6, w.size); assertEquals(1300L, w.last().time)
    }
}

class FormatTest {
    @Test fun tajikDates() {
        assertEquals("30 Ноя 2026", Fmt.dateShort("2026-11-30T10:00:00Z", "Asia/Dushanbe"))
        assertEquals("1 Дек 2026", Fmt.dateShort("2026-11-30T20:00:00Z", "Asia/Dushanbe"))
        assertEquals("15:00", Fmt.time("2026-11-30T10:00:00Z", "Asia/Dushanbe"))
        assertEquals("+$1,240.50", Fmt.money(1240.5, true))
        assertEquals("-$12.00", Fmt.money(-12.0))
        assertEquals("+2.8R", Fmt.rr(2.8))
    }
}
