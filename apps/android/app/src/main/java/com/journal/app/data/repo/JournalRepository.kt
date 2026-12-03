package com.journal.app.data.repo

import com.journal.app.data.local.AppDatabase
import com.journal.app.data.local.CachedTrade
import com.journal.app.data.local.CandleRow
import com.journal.app.data.local.Kv
import com.journal.app.data.local.PendingTrade
import com.journal.app.data.remote.ApiClient
import com.journal.app.data.remote.BootstrapDto
import com.journal.app.data.remote.CandlesDto
import com.journal.app.data.remote.InstrumentDto
import com.journal.app.data.remote.NewTradeReq
import com.journal.app.data.remote.OffloadedDto
import com.journal.app.data.remote.ProfileDto
import com.journal.app.data.remote.TaxonomyDto
import com.journal.app.data.remote.TradeDto
import com.journal.app.domain.Candle
import com.journal.app.domain.Fmt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Журнал: офлайн-аввал (Room) + синхронизатсия бо сервер */
@Singleton
class JournalRepository @Inject constructor(private val api: ApiClient, private val db: AppDatabase, private val store: com.journal.app.data.local.CandleStore) {
    private val json = api.json
    val profile = MutableStateFlow<ProfileDto?>(null)
    val taxonomies = MutableStateFlow<List<TaxonomyDto>>(emptyList())
    val offloaded = MutableStateFlow<List<OffloadedDto>>(emptyList())
    val notes = MutableStateFlow<List<com.journal.app.data.remote.NoteDto>>(emptyList())
    val instruments = MutableStateFlow<Map<String, InstrumentDto>>(emptyMap())

    val trades: Flow<List<TradeDto>> = db.trades().observe().map { rows -> rows.mapNotNull { runCatching { json.decodeFromString(TradeDto.serializer(), com.journal.app.data.local.Packer.unpack(it.json)) }.getOrNull() } }

    private fun cache(t: TradeDto) = CachedTrade(t.id, t.pair, Fmt.epoch(t.openedAt), com.journal.app.data.local.Packer.pack(json.encodeToString(TradeDto.serializer(), t)))

    /** true — аз сервер; false — аз кэши маҳаллӣ */
    suspend fun bootstrap(): Boolean = try {
        val b = api.bootstrap()
        db.trades().replaceAll(b.trades.map(::cache))
        db.kv().put(Kv("bootstrap", com.journal.app.data.local.Packer.pack(json.encodeToString(BootstrapDto.serializer(), b.copy(trades = emptyList())))))
        apply(b)
        flushPending()
        true
    } catch (e: Exception) {
        db.kv().get("bootstrap")?.let { runCatching { apply(json.decodeFromString(BootstrapDto.serializer(), com.journal.app.data.local.Packer.unpack(it))) } }
        if (e is com.journal.app.data.remote.ApiException && e.status == 401) throw e
        false
    }

    private fun apply(b: BootstrapDto) {
        profile.value = b.profile; taxonomies.value = b.taxonomies; offloaded.value = b.offloaded; notes.value = b.notes
    }

    suspend fun upsertLocal(t: TradeDto) = db.trades().upsert(listOf(cache(t)))
    suspend fun removeLocal(ids: List<String>) = db.trades().delete(ids)

    suspend fun create(req: NewTradeReq): TradeDto? = try {
        api.createTrade(req).also { upsertLocal(it) }
    } catch (e: IOException) {
        db.queue().addPending(PendingTrade(json = com.journal.app.data.local.Packer.pack(json.encodeToString(NewTradeReq.serializer(), req)), createdAt = System.currentTimeMillis()))
        null
    }

    suspend fun flushPending() {
        for (p in db.queue().pending()) {
            val req = runCatching { json.decodeFromString(NewTradeReq.serializer(), com.journal.app.data.local.Packer.unpack(p.json)) }.getOrNull()
            if (req == null) { db.queue().deletePending(p.id); continue }
            try { upsertLocal(api.createTrade(req)); db.queue().deletePending(p.id) } catch (e: IOException) { return } catch (e: Exception) { db.queue().deletePending(p.id) }
        }
    }

    suspend fun patch(id: String, body: JsonObject): TradeDto = api.patchTrade(id, body).also { upsertLocal(it) }
    suspend fun lock(id: String): TradeDto = api.lockTrade(id).also { upsertLocal(it) }

    suspend fun addTaxonomy(type: String, label: String): TaxonomyDto = api.addTaxonomy(type, label).also { t ->
        if (taxonomies.value.none { it.id == t.id }) taxonomies.value = taxonomies.value + t
    }

    suspend fun saveProfile(body: JsonObject) { profile.value = api.patchProfile(body) }

    /**
     * Candles: server first, every answer merged into the phone's compressed history (CandleStore, never pruned).
     * Old candles the source no longer serves are filled in from the phone; offline / server error → phone only.
     */
    suspend fun candles(symbol: String, tf: String, from: Long?, to: Long?, limit: Int = 1500): CandlesDto {
        val r = try { api.candles(symbol, tf, from, to, limit) } catch (e: Exception) {
            if (e is com.journal.app.data.remote.ApiException && e.status == 401) throw e
            val local = local(symbol, tf, from, to, limit)
            if (local.isEmpty()) throw e
            return CandlesDto(symbol, tf, instruments.value[symbol]?.decimals ?: 2, "phone", local)
        }
        if (r.candles.isNotEmpty()) store.merge(symbol, r.timeframe, r.candles, r.decimals)
        if (r.timeframe != tf) return r
        // History the server did not return (beyond what the broker / feed still keeps) comes from the phone
        val lo = from ?: r.candles.firstOrNull()?.time ?: return r
        val hi = r.candles.firstOrNull()?.time?.minus(1) ?: (to ?: Long.MAX_VALUE)
        if (hi < lo) return r
        val older = store.range(symbol, tf, lo, hi)
        if (older.isEmpty()) return r
        return r.copy(candles = (older + r.candles).takeLast(maxOf(limit, r.candles.size)))
    }

    /** Instant chart from the phone's history before the network answers */
    suspend fun local(symbol: String, tf: String, from: Long?, to: Long?, limit: Int = 1500): List<Candle> {
        val all = store.all(symbol, tf)
        if (all.isEmpty()) return all
        return all.filter { it.time >= (from ?: Long.MIN_VALUE) && it.time <= (to ?: Long.MAX_VALUE) }.takeLast(limit)
    }

    /** One-time move of the old uncompressed Room candle table into the compressed store */
    suspend fun migrateLegacyCandles() {
        if (db.kv().get("candles_v2") != null) return
        runCatching {
            db.candles().series().forEach { s ->
                val rows = db.candles().range(s.symbol, s.tf, Long.MIN_VALUE, Long.MAX_VALUE)
                store.merge(s.symbol, s.tf, rows.map { Candle(it.ts, it.o, it.h, it.l, it.c, it.v) }, instruments.value[s.symbol]?.decimals ?: 5)
            }
            db.candles().clear()
            db.kv().put(Kv("candles_v2", "1"))
        }
    }

    suspend fun search(q: String, cat: String?) = api.search(q, cat).items.also { list -> instruments.value = instruments.value + list.associateBy { it.symbol } }
    suspend fun ensure(i: InstrumentDto) { if (!i.isFeatured) api.ensure(i); instruments.value = instruments.value + (i.symbol to i) }
    suspend fun quote(symbol: String) = runCatching { api.quote(symbol).price }.getOrNull()
    suspend fun similarity(id: String, tf: String) = api.similarity(id, tf).items


    companion object { val listSer = ListSerializer(TradeDto.serializer()) }
}
