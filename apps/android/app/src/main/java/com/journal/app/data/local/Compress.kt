package com.journal.app.data.local

import android.content.Context
import com.journal.app.domain.Candle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Everything the phone stores is compressed on write and read back transparently.
 * Text (JSON of trades, archive, caches, queues): "z1:" + base64(gzip). Old uncompressed values are still read as is.
 */
object Packer {
    private const val TAG = "z1:"
    private val b64e = Base64.getEncoder().withoutPadding(); private val b64d = Base64.getDecoder()

    fun pack(s: String): String {
        if (s.length < 96 || s.startsWith(TAG)) return s          // tiny values: compression would only add overhead
        val z = gzip(s.toByteArray(Charsets.UTF_8))
        val out = TAG + b64e.encodeToString(z)
        return if (out.length < s.length) out else s
    }

    fun unpack(s: String): String = if (!s.startsWith(TAG)) s else runCatching { String(gunzip(b64d.decode(s.substring(TAG.length))), Charsets.UTF_8) }.getOrDefault(s)

    fun gzip(b: ByteArray): ByteArray = ByteArrayOutputStream(b.size / 4 + 32).also { bo ->
        object : GZIPOutputStream(bo) { init { def.setLevel(Deflater.BEST_COMPRESSION) } }.use { it.write(b) }
    }.toByteArray()

    fun gunzip(b: ByteArray): ByteArray = GZIPInputStream(ByteArrayInputStream(b)).use { it.readBytes() }
}

/**
 * Binary candle codec: time and prices as deltas in zig-zag varints, then gzip.
 * Prices are kept as integers of 10^-scale (scale = instrument decimals + 3, so nothing visible is lost).
 * ~3-6 bytes per candle instead of 48 raw / ~120 in JSON.
 */
object CandleCodec {
    private const val MAGIC = 0x43414E31 // "CAN1"

    fun scaleOf(decimals: Int) = (decimals + 3).coerceIn(2, 10)
    fun quantize(c: Candle, decimals: Int): Candle {
        val k = 10.0.pow(scaleOf(decimals))
        fun r(x: Double) = (x * k).roundToLong() / k
        return Candle(c.time, r(c.open), r(c.high), r(c.low), r(c.close), (c.volume * 100).roundToLong() / 100.0)
    }

    fun encode(list: List<Candle>, decimals: Int): ByteArray {
        val scale = scaleOf(decimals)
        val k = 10.0.pow(scale)
        val raw = ByteArrayOutputStream(list.size * 8 + 16)
        val d = DataOutputStream(raw)
        d.writeInt(MAGIC); d.writeByte(scale); writeVar(raw, list.size.toLong())
        var pt = 0L; var pc = 0L; var pv = 0L
        for (c in list) {
            val o = (c.open * k).roundToLong(); val h = (c.high * k).roundToLong(); val l = (c.low * k).roundToLong(); val cl = (c.close * k).roundToLong()
            val v = (c.volume * 100).roundToLong()
            writeZ(raw, c.time - pt); pt = c.time
            writeZ(raw, o - pc)                         // open vs previous close (usually 0)
            writeZ(raw, cl - o)                         // body
            writeZ(raw, h - maxOf(o, cl))               // upper wick
            writeZ(raw, minOf(o, cl) - l)               // lower wick
            writeZ(raw, v - pv); pv = v
            pc = cl
        }
        return Packer.gzip(raw.toByteArray())
    }

    fun decode(bytes: ByteArray): List<Candle> {
        val raw = Packer.gunzip(bytes)
        val inp = ByteArrayInputStream(raw)
        val d = DataInputStream(inp)
        require(d.readInt() == MAGIC) { "bad candle file" }
        val scale = d.readUnsignedByte(); val k = 10.0.pow(scale)
        val n = readVar(inp).toInt()
        val out = ArrayList<Candle>(n)
        var pt = 0L; var pc = 0L; var pv = 0L
        repeat(n) {
            val t = pt + readZ(inp); pt = t
            val o = pc + readZ(inp)
            val cl = o + readZ(inp)
            val h = maxOf(o, cl) + readZ(inp)
            val l = minOf(o, cl) - readZ(inp)
            val v = pv + readZ(inp); pv = v
            pc = cl
            out += Candle(t, o / k, h / k, l / k, cl / k, v / 100.0)
        }
        return out
    }

    private fun writeVar(o: OutputStream, v0: Long) { var v = v0; while (v and 0x7FL.inv() != 0L) { o.write(((v and 0x7F) or 0x80).toInt()); v = v ushr 7 }; o.write(v.toInt()) }
    private fun writeZ(o: OutputStream, v: Long) = writeVar(o, (v shl 1) xor (v shr 63))
    private fun readVar(i: InputStream): Long { var r = 0L; var s = 0; while (true) { val b = i.read(); require(b >= 0) { "truncated" }; r = r or ((b and 0x7F).toLong() shl s); if (b and 0x80 == 0) return r; s += 7 } }
    private fun readZ(i: InputStream): Long { val u = readVar(i); return (u ushr 1) xor -(u and 1) }
}

/**
 * Candle history on the phone: one compressed file per pair + timeframe. New candles are merged in;
 * nothing is ever deleted, so old history stays available even when the source no longer serves it.
 */
@Singleton
class CandleStore @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val dir by lazy { File(ctx.filesDir, "candles").apply { mkdirs() } }
    private val locks = HashMap<String, Mutex>()
    private val mem = object : LinkedHashMap<String, List<Candle>>(8, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, List<Candle>>?) = size > 6 }

    private fun key(symbol: String, tf: String) = (symbol + "_" + tf).replace(Regex("[^A-Za-z0-9_.-]"), "_")
    private fun lock(k: String) = synchronized(locks) { locks.getOrPut(k) { Mutex() } }
    private fun file(k: String) = File(dir, "$k.cz")

    private fun loadUnlocked(k: String): List<Candle> = synchronized(mem) { mem[k] } ?: run {
        val f = file(k)
        val list = if (f.exists()) runCatching { CandleCodec.decode(f.readBytes()) }.getOrDefault(emptyList()) else emptyList()
        synchronized(mem) { mem[k] = list }
        list
    }

    suspend fun all(symbol: String, tf: String): List<Candle> = withContext(Dispatchers.IO) { val k = key(symbol, tf); lock(k).withLock { loadUnlocked(k) } }

    suspend fun range(symbol: String, tf: String, from: Long, to: Long): List<Candle> = all(symbol, tf).filter { it.time in from..to }

    /** Merge fresh candles (they win on equal time) and write the file back compressed (atomically) */
    suspend fun merge(symbol: String, tf: String, fresh: List<Candle>, decimals: Int) {
        if (fresh.isEmpty()) return
        withContext(Dispatchers.IO) {
            val k = key(symbol, tf)
            lock(k).withLock {
                val cur = loadUnlocked(k)
                // Round to the stored precision first, so an unchanged candle compares equal and nothing is rewritten
                val q = fresh.map { CandleCodec.quantize(it, decimals) }
                val m = java.util.TreeMap<Long, Candle>()
                cur.forEach { m[it.time] = it }
                val changed = q.count { f -> m.put(f.time, f) != f }
                if (changed == 0) return@withLock
                val merged = m.values.toList()
                val tmp = File(dir, "$k.tmp")
                tmp.writeBytes(CandleCodec.encode(merged, decimals))
                if (!tmp.renameTo(file(k))) { file(k).delete(); tmp.renameTo(file(k)) }
                synchronized(mem) { mem[k] = merged }
            }
        }
    }

    /** Total bytes on disk (for diagnostics) */
    fun bytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L
}

/** Compressed JSON list of candles for archive rows (binary codec inside base64) */
object CandleText {
    private const val TAG = "c1:"
    fun pack(list: List<Candle>, decimals: Int): String = TAG + Base64.getEncoder().withoutPadding().encodeToString(CandleCodec.encode(list, decimals))
    fun isPacked(s: String) = s.startsWith(TAG)
    fun unpack(s: String): List<Candle> = CandleCodec.decode(Base64.getDecoder().decode(s.substring(TAG.length)))
}
