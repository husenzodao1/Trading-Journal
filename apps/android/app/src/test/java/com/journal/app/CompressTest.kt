package com.journal.app

import com.journal.app.data.local.CandleCodec
import com.journal.app.data.local.Packer
import com.journal.app.domain.Candle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class CompressTest {
    private fun series(n: Int, base: Double, dec: Int): List<Candle> {
        var p = base
        val k = Math.pow(10.0, dec.toDouble())
        fun r(x: Double) = Math.round(x * k) / k
        return (0 until n).map { i ->
            val o = p; val c = o + sin(i / 9.0) * base * 0.001 + (if (i % 4 == 0) -1 else 1) * base * 0.0003
            p = c
            Candle(1_700_000_000L + i * 900L + (if (i % 96 == 95) 172_800L else 0L), r(o), r(maxOf(o, c) + base * 0.0004), r(minOf(o, c) - base * 0.0005), r(c), (i % 37) * 12.5)
        }.let { l -> var shift = 0L; l.mapIndexed { i, c -> if (i % 96 == 95) shift += 172_800L; c.copy(time = 1_700_000_000L + i * 900L + shift) } }
    }

    @Test fun candlesRoundTripExactlyAndShrink() {
        for ((base, dec) in listOf(2650.0 to 2, 1.0845 to 5, 64_000.0 to 1, 0.000012 to 8)) {
            val s = series(5000, base, dec)
            val bytes = CandleCodec.encode(s, dec)
            val back = CandleCodec.decode(bytes)
            assertEquals(s.size, back.size)
            s.zip(back).forEach { (a, b) ->
                assertEquals(a.time, b.time)
                val eps = Math.pow(10.0, -(dec + 2).toDouble())
                assertTrue(abs(a.open - b.open) < eps && abs(a.high - b.high) < eps && abs(a.low - b.low) < eps && abs(a.close - b.close) < eps && abs(a.volume - b.volume) < 0.01)
            }
            val raw = s.size * 48
            val json = s.joinToString(",", "[", "]") { """{"time":${it.time},"open":${it.open},"high":${it.high},"low":${it.low},"close":${it.close},"volume":${it.volume}}""" }.length
            println("base=$base dec=$dec bytes=${bytes.size} raw=$raw (x${raw / bytes.size}) json=$json (x${json / bytes.size})")
            assertTrue("raw ratio ${raw.toDouble() / bytes.size}", raw >= bytes.size * 3)
        }
    }

    @Test fun textPackRoundTrip() {
        val txt = (1..40).joinToString(",", "{", "}") { """"k$it":"значение $it — some trade note text","pnl":${it * 1.25}""" }
        val p = Packer.pack(txt)
        assertTrue(p.startsWith("z1:"))
        assertEquals(txt, Packer.unpack(p))
        assertEquals("plain", Packer.unpack("plain"))
        println("text ${txt.toByteArray().size} → ${p.length} (x${txt.toByteArray().size / p.length})")
        assertTrue(txt.toByteArray().size >= p.length * 3)
    }
}
