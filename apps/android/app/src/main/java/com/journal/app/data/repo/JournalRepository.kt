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
class JournalRepository @Inject constructor(private val api: ApiClient, private val db: AppDatabase) {
    private val json = api.json
    val profile = MutableStateFlow<ProfileDto?>(null)
    val taxonomies = MutableStateFlow<List<TaxonomyDto>>(emptyList())
    val offloaded = MutableStateFlow<List<OffloadedDto>>(emptyList())
    val notes = MutableStateFlow<List<com.journal.app.data.remote.NoteDto>>(emptyList())
    val instruments = MutableStateFlow<Map<String, InstrumentDto>>(emptyMap())

    val trades: Flow<List<TradeDto>> = db.trades().observe().map { rows -> rows.mapNotNull { runCatching { json.decodeFromString(TradeDto.serializer(), it.json) }.getOrNull() } }

    private fun cache(t: TradeDto) = CachedTrade(t.id, t.pair, Fmt.epoch(t.openedAt), json.encodeToString(TradeDto.serializer(), t))

    /** true — аз сервер; false — аз кэши маҳаллӣ */
    suspend fun bootstrap(): Boolean = try {
        val b = api.bootstrap()
        db.trades().replaceAll(b.trades.map(::cache))
        db.kv().put(Kv("bootstrap", json.encodeToString(BootstrapDto.serializer(), b.copy(trades = emptyList()))))
        apply(b)
        flushPending()
        true
    } catch (e: Exception) {
        db.kv().get("bootstrap")?.let { runCatching { apply(json.decodeFromString(BootstrapDto.serializer(), it)) } }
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
        db.queue().addPending(PendingTrade(json = json.encodeToString(NewTradeReq.serializer(), req), createdAt = System.currentTimeMillis()))
        null
    }

    suspend fun flushPending() {
        for (p in db.queue().pending()) {
            val req = runCatching { json.decodeFromString(NewTradeReq.serializer(), p.json) }.getOrNull()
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

    /** Шамъҳо: сервер → кэши Room; ҳангоми офлайн аз кэш */
    suspend fun candles(symbol: String, tf: String, from: Long?, to: Long?, limit: Int = 1500): CandlesDto = try {
        api.candles(symbol, tf, from, to, limit).also { r ->
            if (r.candles.isNotEmpty()) db.candles().put(r.candles.map { CandleRow(symbol, r.timeframe, it.time, it.open, it.high, it.low, it.close, it.volume) })
        }
    } catch (e: IOException) {
        val rows = db.candles().range(symbol, tf, from ?: 0, to ?: Long.MAX_VALUE)
        CandlesDto(symbol, tf, instruments.value[symbol]?.decimals ?: 2, "offline", rows.map { Candle(it.ts, it.o, it.h, it.l, it.c, it.v) })
    }

    suspend fun search(q: String, cat: String?) = api.search(q, cat).items.also { list -> instruments.value = instruments.value + list.associateBy { it.symbol } }
    suspend fun ensure(i: InstrumentDto) { if (!i.isFeatured) api.ensure(i); instruments.value = instruments.value + (i.symbol to i) }
    suspend fun quote(symbol: String) = runCatching { api.quote(symbol).price }.getOrNull()
    suspend fun similarity(id: String, tf: String) = api.similarity(id, tf).items


    companion object { val listSer = ListSerializer(TradeDto.serializer()) }
}
