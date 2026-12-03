package com.journal.app.ui

import com.journal.app.i18n.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.journal.app.data.local.ArchivedTrade
import com.journal.app.data.remote.ApiClient
import com.journal.app.data.remote.ApiException
import com.journal.app.data.remote.InstrumentDto
import com.journal.app.data.remote.NewTradeReq
import com.journal.app.data.remote.TradeDto
import com.journal.app.data.repo.ArchiveRepository
import com.journal.app.data.repo.JournalRepository
import com.journal.app.data.repo.TelemetryLogger
import com.journal.app.domain.Fmt
import com.journal.app.domain.Instruments
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import javax.inject.Inject

enum class Screen { Journal, Dashboard, Calendar, Notes, Ai }

/** What the full-screen note editor is editing */
sealed interface NoteTarget {
    data class Trade(val id: String) : NoteTarget
    data class Free(val note: com.journal.app.data.remote.NoteDto?) : NoteTarget
}

enum class ToastKind { OK, ERR, INFO }
data class ToastMsg(val id: Long, val text: String, val kind: ToastKind)

@HiltViewModel
class AppViewModel @Inject constructor(
    val journal: JournalRepository,
    val archive: ArchiveRepository,
    val telemetry: TelemetryLogger,
    val api: ApiClient,
    @dagger.hilt.android.qualifiers.ApplicationContext private val app: android.content.Context,
) : ViewModel() {
    val trades: StateFlow<List<TradeDto>> = journal.trades.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val archived: StateFlow<List<ArchivedTrade>> = archive.archived.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val profile get() = journal.profile
    val taxonomies get() = journal.taxonomies
    val offloaded get() = journal.offloaded
    val notes get() = journal.notes

    var noteEditor by mutableStateOf<NoteTarget?>(null)
    /** Trade waiting for delete confirmation + how to undo the swipe */
    var tradeToDelete by mutableStateOf<Pair<TradeDto, () -> Unit>?>(null)
    /** Auto-screenshot progress per trade id: number of finished timeframes (0..4); absent = idle */
    val autoShots = androidx.compose.runtime.mutableStateMapOf<String, Int>()
    /** Live prices of pairs with open trades (refreshed every ~3s) — for the live balance */
    val livePrices = androidx.compose.runtime.mutableStateMapOf<String, Double>()

    /** Open trade waiting for the close confirmation (half swipe in the trades list) */
    var tradeToClose by mutableStateOf<TradeDto?>(null)
    /** Floating PnL of one open trade at the latest price (null while no price yet) */
    fun livePnl(t: TradeDto): Double? {
        val px = livePrices[t.pair] ?: return null
        val inst = instrument(t.pair)
        return com.journal.app.domain.TradeMath.netPnl(com.journal.app.domain.MathInput(t.pair, com.journal.app.domain.AssetClass.of(inst?.assetClass), inst?.contractSize ?: 1.0, t.buy, t.entryPrice, px, t.sl, t.lot, t.leverage, t.commission, t.swap))
    }

    /** Floating PnL of all open trades at the latest prices */
    fun floatingPnl(): Double = trades.value.filter { it.isOpen }.sumOf { t ->
        val px = livePrices[t.pair] ?: return@sumOf 0.0
        val inst = instrument(t.pair)
        com.journal.app.domain.TradeMath.netPnl(com.journal.app.domain.MathInput(t.pair, com.journal.app.domain.AssetClass.of(inst?.assetClass), inst?.contractSize ?: 1.0, t.buy, t.entryPrice, px, t.sl, t.lot, t.leverage, t.commission, t.swap))
    }

    var loaded by mutableStateOf(false); private set
    var online by mutableStateOf(true); private set
    var activePair by mutableStateOf("XAUUSD"); private set
    var selectedId by mutableStateOf<String?>(null); private set
    var timeframe by mutableStateOf("M15")
    var screen by mutableStateOf(Screen.Journal); private set
    var prevMain by mutableStateOf(Screen.Journal); private set
    private val stack = ArrayDeque(listOf(Screen.Journal))

    // Қабатҳо (тартиби «Бозгашт»: Lightbox → Модал/Popover → Drawer → Пурраэкран → Таб)
    var drawerOpen by mutableStateOf(false)
    var aiDrawerOpen by mutableStateOf(false)
    var newTradeOpen by mutableStateOf(false)
    var settingsOpen by mutableStateOf(false)
    var lightbox by mutableStateOf<String?>(null)
    var chartFullscreen by mutableStateOf(false)
    var similarityOpen by mutableStateOf(false)
    var popover by mutableStateOf<String?>(null)
    var toast by mutableStateOf<ToastMsg?>(null); private set

    /** AI-чат: ҳолат то пурра бастани барнома нигоҳ дошта мешавад; ҷавоб дар фон идома меёбад */
    val ai = AiStore(api, viewModelScope) { activePair to selectedId }

    val tz: String get() = profile.value?.timezone ?: "Asia/Dushanbe"

    fun showToast(msg: String, kind: ToastKind = ToastKind.OK) { toast = ToastMsg(System.currentTimeMillis(), tr(msg), kind) }
    fun showError(msg: String) = showToast(msg, ToastKind.ERR)
    fun showInfo(msg: String) = showToast(msg, ToastKind.INFO)
    /** Settings that live only on this phone */
    private val localPrefs = app.getSharedPreferences("ui_prefs", android.content.Context.MODE_PRIVATE)
    /** Candle data panel on a candle tap — off by default (it gets in the way) */
    var showCandleInfo by mutableStateOf(localPrefs.getBoolean("candle_info", false)); private set
    fun setCandleInfo(on: Boolean) { showCandleInfo = on; localPrefs.edit().putBoolean("candle_info", on).apply() }
    fun clearToast() { toast = null }

    /** Bumped by pull-to-refresh: screens that load their own data (chart candles) reload on it */
    var refreshTick by mutableStateOf(0); private set
    suspend fun refresh() { refreshTick++; bootstrap().join() }

    fun bootstrap() = viewModelScope.launch {
        online = try { journal.bootstrap() } catch (e: ApiException) { false }
        if (!loaded) {
            activePair = profile.value?.defaultPair ?: "XAUUSD"
            selectedId = trades.value.firstOrNull { it.pair == activePair }?.id
            trades.value.firstOrNull { it.id == selectedId }?.let { timeframe = it.timeframe }
        }
        loaded = true
        viewModelScope.launch { journal.migrateLegacyCandles() }
        // Trades already on screen are not announced again by the background watcher
        trades.value.forEach { com.journal.app.notify.Notifier.seen(app, it.id, it.status) }
        // Session times follow the phone's real time zone (set by the network / location)
        val zone = java.time.ZoneId.systemDefault().id
        if (online && profile.value != null && profile.value?.timezone != zone) viewModelScope.launch {
            runCatching { journal.saveProfile(kotlinx.serialization.json.buildJsonObject { put("timezone", kotlinx.serialization.json.JsonPrimitive(zone)) }) }
        }
        telemetry.log("app_open", activePair)
        startLiveLoop()
        if (!online) showInfo(tr("Офлайн: маълумоти нигоҳдошта нишон дода мешавад"))
    }

    private var liveLoop: kotlinx.coroutines.Job? = null
    /** While there are open positions or limit orders: refresh every 45s (the server settles SL/TP/limit hits) */
    private fun startLiveLoop() {
        if (liveLoop?.isActive == true) return
        viewModelScope.launch {
            while (true) {
                trades.value.filter { it.isOpen }.map { it.pair }.distinct().forEach { p -> journal.quote(p)?.let { livePrices[p] = it } }
                kotlinx.coroutines.delay(3_000)
            }
        }
        liveLoop = viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(45_000)
                if (trades.value.any { it.isOpen || it.isPending }) {
                    val before = trades.value.filter { it.isOpen || it.isPending }.associate { it.id to it.status }
                    runCatching { journal.bootstrap() }
                    val after = trades.value.associateBy { it.id }
                    before.forEach { (id, st) ->
                        val t = after[id] ?: return@forEach
                        if (st != t.status) {
                            val msg = when {
                                t.status == "CLOSED" && t.closeReason == "sl" -> tr("Сработал Stop-Loss: {p}", "p" to "${t.pair} ${Fmt.money(t.pnl, true)}")
                                t.status == "CLOSED" && t.closeReason == "tp" -> tr("Сработал Take-Profit: {p}", "p" to "${t.pair} ${Fmt.money(t.pnl, true)}")
                                t.status == "OPEN" -> tr("Лимитный ордер исполнен: {p}", "p" to t.pair)
                                else -> tr("Сделка закрыта")
                            }
                            showToast(msg, when { t.status == "OPEN" -> ToastKind.INFO; t.pnl < 0 -> ToastKind.ERR; else -> ToastKind.OK })
                            com.journal.app.notify.Notifier.trade(app, t.id, t.status, msg)
                        }
                    }
                }
            }
        }
    }

    fun instrument(symbol: String): InstrumentDto? = journal.instruments.value[symbol] ?: Instruments.featured[symbol]

    fun setPair(i: InstrumentDto) = viewModelScope.launch {
        runCatching { journal.ensure(i) }.onFailure { showError(tr("Асбоб сабт нашуд")); return@launch }
        telemetry.log("pair_switch", i.symbol, meta = mapOf("from" to activePair))
        activePair = i.symbol
        val first = trades.value.firstOrNull { it.pair == i.symbol }
        selectedId = first?.id
        first?.let { timeframe = it.timeframe }
        similarityOpen = false; popover = null
    }

    fun select(id: String) {
        selectedId = id; similarityOpen = false; drawerOpen = false
        (trades.value.firstOrNull { it.id == id } ?: archivedTrade(id))?.let { activePair = it.pair; timeframe = it.timeframe }
        if (screen != Screen.Journal) go(Screen.Journal)
    }

    fun archivedTrade(id: String): TradeDto? = archived.value.firstOrNull { it.id == id }?.let { a ->
        runCatching { journal.run { api.json.decodeFromString(TradeDto.serializer(), com.journal.app.data.local.Packer.unpack(a.tradeJson)) } }.getOrNull()
    }

    fun go(s: Screen) {
        if (s == screen) return
        if (s == Screen.Ai) prevMain = if (screen != Screen.Ai) screen else prevMain
        else { if (stack.lastOrNull() != s) stack.addLast(s); if (stack.size > 20) stack.removeFirst() }
        screen = s; popover = null
        telemetry.log("view_switch", meta = mapOf("view" to s.name))
    }
    fun exitAi() { screen = prevMain; aiDrawerOpen = false }
    /** @return true — агар таб иваз шуда бошад */
    fun popTab(): Boolean {
        if (stack.size > 1) { stack.removeLast(); screen = stack.last(); return true }
        if (screen != Screen.Journal) { screen = Screen.Journal; return true }
        return false
    }

    fun isEditable(t: TradeDto) = !t.isLocked && Fmt.dayIso(t.openedAt, tz) == Fmt.todayIso(tz) && archived.value.none { it.id == t.id }

    fun create(req: NewTradeReq, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        try {
            val t = journal.create(req)
            if (t == null) showInfo(tr("Офлайн: савдо баъдтар фиристода мешавад"))
            else {
                selectedId = t.id; activePair = t.pair; showToast(tr("Сабт шуд"))
                com.journal.app.notify.Notifier.trade(app, t.id, t.status,
                    if (t.isPending) tr("Лимитный ордер выставлен: {p}", "p" to "${t.pair} ${t.direction} ${t.entryPrice}") else tr("Сделка открыта: {p}", "p" to "${t.pair} ${t.direction} ${t.entryPrice}"))
                // Straight to the note: auto screenshots of 4 timeframes are attached in the background
                noteEditor = NoteTarget.Trade(t.id)
                autoScreenshots(t)
            }
            onDone(true)
        } catch (e: Exception) { showError(e.message ?: tr("Хатогӣ")); onDone(false) }
    }

    /** Close an open trade at once at the last live price (the server confirms in the background) */
    fun closeTrade(id: String, onDone: () -> Unit = {}) = viewModelScope.launch {
        val t = trades.value.firstOrNull { it.id == id }
        val px = t?.let { livePrices[it.pair] }
        val server = kotlinx.serialization.json.buildJsonObject {
            put("status", kotlinx.serialization.json.JsonPrimitive("CLOSED"))
            px?.let { put("exit_price", kotlinx.serialization.json.JsonPrimitive(it)) }
        }
        if (t != null && px != null) {
            val inst = instrument(t.pair)
            val m = com.journal.app.domain.MathInput(t.pair, com.journal.app.domain.AssetClass.of(inst?.assetClass), inst?.contractSize ?: 1.0, t.buy, t.entryPrice, px, t.sl, t.lot, t.leverage, t.commission, t.swap)
            val local = kotlinx.serialization.json.JsonObject(server + mapOf(
                "closed_at" to kotlinx.serialization.json.JsonPrimitive(java.time.Instant.now().toString()),
                "pnl" to kotlinx.serialization.json.JsonPrimitive(com.journal.app.domain.TradeMath.round2(com.journal.app.domain.TradeMath.netPnl(m))),
            ))
            merged(t, local)?.let { journal.upsertLocal(it) }
        }
        showToast(tr("Савдо баста шуд")); onDone()
        t?.let { tt -> com.journal.app.notify.Notifier.trade(app, tt.id, "CLOSED", com.journal.app.notify.Notifier.tradeText(tt.pair, "CLOSED", null, trades.value.firstOrNull { it.id == id }?.pnl ?: 0.0)) }
        sync(id, t) { api.patchTrade(id, server) }
    }

    /** Local copy of a trade with [body] applied (same JSON shape as the server) */
    private fun merged(t: TradeDto, body: JsonObject): TradeDto? = runCatching {
        val cur = api.json.encodeToJsonElement(TradeDto.serializer(), t) as JsonObject
        api.json.decodeFromJsonElement(TradeDto.serializer(), JsonObject(cur + body))
    }.getOrNull()

    /** In-flight server writes per trade: the server copy is applied only after the last one returns */
    private val inFlight = mutableMapOf<String, Int>()
    private val syncLock = kotlinx.coroutines.sync.Mutex()
    /** Runs a server write in order; on failure restores [before] and tells the user */
    private fun sync(id: String, before: TradeDto?, call: suspend () -> TradeDto?) {
        inFlight[id] = (inFlight[id] ?: 0) + 1
        viewModelScope.launch {
            syncLock.lock()
            try {
                val fresh = call()
                if ((inFlight[id] ?: 1) <= 1 && fresh != null) journal.upsertLocal(fresh)
            } catch (e: Exception) {
                before?.let { journal.upsertLocal(it) }
                showError(e.message ?: tr("Хатогӣ"))
                if ((e as? ApiException)?.status == 409) telemetry.log("locked_edit_attempt", activePair, id)
            } finally {
                inFlight[id] = ((inFlight[id] ?: 1) - 1).coerceAtLeast(0)
                syncLock.unlock()
            }
        }
    }

    /** Cancel a pending limit order */
    fun cancelPending(id: String, onDone: () -> Unit = {}) = viewModelScope.launch {
        try { api.deleteTrade(id); journal.removeLocal(listOf(id)); if (selectedId == id) selectedId = trades.value.firstOrNull { it.pair == activePair && it.id != id }?.id; showToast(tr("Лимитный ордер отменён")) }
        catch (e: Exception) { showError(e.message ?: tr("Хатогӣ")) }
        onDone()
    }

    /** Renders ENTRY/SL/TP charts on 4 timeframes (chosen by trade size) and attaches them to the trade */
    fun autoScreenshots(t: TradeDto) = viewModelScope.launch {
        val tfs = com.journal.app.ui.chart.ChartBitmap.timeframesFor(t.entryPrice, t.sl, t.tp)
        autoShots[t.id] = 0
        val paths = mutableListOf<String>()
        val dec = instrument(t.pair)?.decimals ?: 2
        for (tf in tfs) {
            runCatching {
                val c = journal.candles(t.pair, tf, null, null)
                val ct = com.journal.app.ui.chart.ChartTrade(t.direction, t.entryPrice, t.exitPrice, t.sl, t.tp, t.pnl, Fmt.epoch(t.openedAt), t.closedAt?.let(Fmt::epoch), t.isPending)
                val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    com.journal.app.ui.chart.ChartBitmap.webp(com.journal.app.ui.chart.ChartBitmap.render(app, c.candles, ct, c.decimals.takeIf { it > 0 } ?: dec, "${t.pair}  $tf  ${t.direction}", tz))
                }
                paths += api.uploadMedia(t.id, bytes, "image/webp")
            }
            autoShots[t.id] = (autoShots[t.id] ?: 0) + 1
        }
        if (paths.isNotEmpty()) {
            val cur = trades.value.firstOrNull { it.id == t.id }?.screenshotPaths ?: t.screenshotPaths
            runCatching { journal.patch(t.id, kotlinx.serialization.json.buildJsonObject { put("screenshot_paths", kotlinx.serialization.json.JsonArray((paths + cur).distinct().take(10).map { kotlinx.serialization.json.JsonPrimitive(it) })) }) }
        }
        autoShots.remove(t.id)
    }

    /** Notes being created on the server: temporary local id → the request */
    private val noteCreates = mutableMapOf<String, kotlinx.coroutines.Deferred<com.journal.app.data.remote.NoteDto?>>()
    private val noteLock = kotlinx.coroutines.sync.Mutex()
    private val realIds = mutableMapOf<String, String>()
    private suspend fun realNoteId(id: String): String? = if (id.startsWith("local-")) realIds[id] ?: noteCreates[id]?.await()?.id else id

    /** Create or update a free note: the list changes at once, the server is updated in the background */
    fun saveNote(existing: com.journal.app.data.remote.NoteDto?, body: JsonObject): com.journal.app.data.remote.NoteDto? {
        val ser = com.journal.app.data.remote.NoteDto.serializer()
        val base = existing?.let { api.json.encodeToJsonElement(ser, it) as JsonObject } ?: JsonObject(emptyMap())
        val id = existing?.id?.takeIf { it.isNotBlank() }?.let { realIds[it] ?: it } ?: "local-${java.util.UUID.randomUUID()}"
        val local = runCatching { api.json.decodeFromJsonElement(ser, JsonObject(base + body + ("id" to kotlinx.serialization.json.JsonPrimitive(id)))) }.getOrNull() ?: return null
        val prev = journal.notes.value
        journal.notes.value = listOf(local) + prev.filter { it.id != id && it.id != existing?.id }
        if (existing == null || existing.id.isBlank()) {
            noteCreates[id] = viewModelScope.async {
                noteLock.withLock {
                    try {
                        val saved = api.createNote(api.json.decodeFromJsonElement(ser, body))
                        realIds[id] = saved.id
                        journal.notes.value = journal.notes.value.map { if (it.id == id) saved.copy(body = it.body, title = it.title, mood = it.mood, tags = it.tags, screenshotPaths = it.screenshotPaths) else it }
                        saved
                    } catch (e: Exception) { journal.notes.value = journal.notes.value.filter { it.id != id }; showError(e.message ?: tr("Хатогӣ")); null }
                }
            }
        } else viewModelScope.launch {
            val real = realNoteId(id) ?: return@launch
            noteLock.withLock {
                try { api.patchNote(real, body) } catch (e: Exception) { showError(e.message ?: tr("Хатогӣ")) }
            }
        }
        return local
    }

    /** Settings → Delete data: everything on the server and in the local cache */
    suspend fun wipeAll(): Boolean = try {
        api.postJson("/api/account/wipe", kotlinx.serialization.json.buildJsonObject { put("confirm", kotlinx.serialization.json.JsonPrimitive("DELETE")) }, JsonObject.serializer())
        journal.removeLocal(trades.value.map { it.id }); journal.notes.value = emptyList()
        ai.newChat(); ai.loadConvs(); selectedId = null
        runCatching { journal.bootstrap() }
        showToast(tr("Все данные удалены")); true
    } catch (e: Exception) { showError(e.message ?: tr("Хатогӣ")); false }

    /** Swipe-to-delete of a trade (after confirmation): gone at once; the balance keeps its result */
    suspend fun deleteTrade(id: String): Boolean {
        val t = trades.value.firstOrNull { it.id == id }
        val pnl = t?.takeIf { it.status == "CLOSED" }?.pnl ?: 0.0
        val prof = profile.value
        journal.removeLocal(listOf(id))
        if (pnl != 0.0 && prof != null) journal.profile.value = prof.copy(manualBalance = com.journal.app.domain.TradeMath.round2(prof.manualBalance + pnl))
        if (selectedId == id) selectedId = trades.value.firstOrNull { it.pair == activePair && it.id != id }?.id
        showToast(tr("Сделка удалена"))
        viewModelScope.launch {
            try { api.deleteTrade(id) } catch (e: Exception) {
                t?.let { journal.upsertLocal(it) }; if (prof != null) journal.profile.value = prof
                showError(e.message ?: tr("Хатогӣ"))
            }
        }
        return true
    }

    /** Delete a note at once; restored if the server refuses */
    suspend fun deleteNote(id: String): Boolean {
        val prev = journal.notes.value
        val rid = realIds[id] ?: id
        journal.notes.value = prev.filter { it.id != id && it.id != rid }
        viewModelScope.launch {
            try { realNoteId(id)?.let { api.delete("/api/notes/$it") } } catch (e: Exception) { journal.notes.value = prev; showError(e.message ?: tr("Хатогӣ")) }
        }
        return true
    }

    /** Optimistic patch: the local copy changes instantly (works on a slow network), the server follows */
    suspend fun patchNow(id: String, body: JsonObject, ok: String? = null): Boolean {
        val before = trades.value.firstOrNull { it.id == id }
        before?.let { b -> merged(b, body)?.let { journal.upsertLocal(it) } }
        ok?.let(::showToast)
        sync(id, before) { api.patchTrade(id, body) }
        return true
    }

    fun patch(id: String, body: JsonObject, ok: String? = null) = viewModelScope.launch { patchNow(id, body, ok) }
    fun lock(id: String) = viewModelScope.launch {
        try { journal.lock(id); showToast(tr("Қулф карда шуд")); telemetry.log("trade_lock", activePair, id) } catch (e: Exception) { showError(e.message ?: tr("Хатогӣ")) }
    }
    suspend fun addTaxonomy(type: String, label: String): String = runCatching { journal.addTaxonomy(type, label).label }.getOrElse { if (type == "tag" && !label.startsWith("#")) "#$label" else label }

}
