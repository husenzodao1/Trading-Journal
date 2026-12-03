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
import kotlinx.serialization.json.JsonObject
import javax.inject.Inject

enum class Screen { Journal, Dashboard, Calendar, Notes, Ai }

/** What the full-screen note editor is editing */
sealed interface NoteTarget {
    data class Trade(val id: String) : NoteTarget
    data class Free(val note: com.journal.app.data.remote.NoteDto?) : NoteTarget
}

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
    var toast by mutableStateOf<Pair<Long, String>?>(null); private set

    /** AI-чат: ҳолат то пурра бастани барнома нигоҳ дошта мешавад; ҷавоб дар фон идома меёбад */
    val ai = AiStore(api, viewModelScope) { activePair to selectedId }

    val tz: String get() = profile.value?.timezone ?: "Asia/Dushanbe"

    fun showToast(msg: String) { toast = System.currentTimeMillis() to tr(msg) }
    fun clearToast() { toast = null }

    fun bootstrap() = viewModelScope.launch {
        online = try { journal.bootstrap() } catch (e: ApiException) { false }
        if (!loaded) {
            activePair = profile.value?.defaultPair ?: "XAUUSD"
            selectedId = trades.value.firstOrNull { it.pair == activePair }?.id
            trades.value.firstOrNull { it.id == selectedId }?.let { timeframe = it.timeframe }
        }
        loaded = true
        telemetry.log("app_open", activePair)
        startLiveLoop()
        if (!online) showToast(tr("Офлайн: маълумоти нигоҳдошта нишон дода мешавад"))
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
                        if (st != t.status) showToast(when {
                            t.status == "CLOSED" && t.closeReason == "sl" -> tr("Сработал Stop-Loss: {p}", "p" to "${t.pair} ${Fmt.money(t.pnl, true)}")
                            t.status == "CLOSED" && t.closeReason == "tp" -> tr("Сработал Take-Profit: {p}", "p" to "${t.pair} ${Fmt.money(t.pnl, true)}")
                            t.status == "OPEN" -> tr("Лимитный ордер исполнен: {p}", "p" to t.pair)
                            else -> tr("Сделка закрыта")
                        })
                    }
                }
            }
        }
    }

    fun instrument(symbol: String): InstrumentDto? = journal.instruments.value[symbol] ?: Instruments.featured[symbol]

    fun setPair(i: InstrumentDto) = viewModelScope.launch {
        runCatching { journal.ensure(i) }.onFailure { showToast(tr("Асбоб сабт нашуд")); return@launch }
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
        runCatching { journal.run { api.json.decodeFromString(TradeDto.serializer(), a.tradeJson) } }.getOrNull()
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
            if (t == null) showToast(tr("Офлайн: савдо баъдтар фиристода мешавад"))
            else {
                selectedId = t.id; activePair = t.pair; showToast(tr("Сабт шуд"))
                // Straight to the note: auto screenshots of 4 timeframes are attached in the background
                noteEditor = NoteTarget.Trade(t.id)
                autoScreenshots(t)
            }
            onDone(true)
        } catch (e: Exception) { showToast(e.message ?: tr("Хатогӣ")); onDone(false) }
    }

    /** Бастани савдои кушода: нархи баромад — нархи ҷории бозор (дар сервер) */
    fun closeTrade(id: String, onDone: () -> Unit = {}) = viewModelScope.launch {
        try { journal.patch(id, kotlinx.serialization.json.buildJsonObject { put("status", kotlinx.serialization.json.JsonPrimitive("CLOSED")) }); showToast(tr("Савдо баста шуд")) }
        catch (e: Exception) { showToast(e.message ?: tr("Хатогӣ")) }
        onDone()
    }

    /** Cancel a pending limit order */
    fun cancelPending(id: String, onDone: () -> Unit = {}) = viewModelScope.launch {
        try { api.deleteTrade(id); journal.removeLocal(listOf(id)); if (selectedId == id) selectedId = trades.value.firstOrNull { it.pair == activePair && it.id != id }?.id; showToast(tr("Лимитный ордер отменён")) }
        catch (e: Exception) { showToast(e.message ?: tr("Хатогӣ")) }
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

    /** Create or update a free note; returns the saved note */
    suspend fun saveNote(existing: com.journal.app.data.remote.NoteDto?, body: JsonObject): com.journal.app.data.remote.NoteDto? = try {
        val saved = if (existing == null || existing.id.isBlank()) api.createNote(api.json.decodeFromJsonElement(com.journal.app.data.remote.NoteDto.serializer(), body))
            else api.patchNote(existing.id, body)
        journal.notes.value = listOf(saved) + journal.notes.value.filter { it.id != saved.id }
        saved
    } catch (e: Exception) { showToast(e.message ?: tr("Хатогӣ")); null }

    /** Settings → Delete data: everything on the server and in the local cache */
    suspend fun wipeAll(): Boolean = try {
        api.postJson("/api/account/wipe", kotlinx.serialization.json.buildJsonObject { put("confirm", kotlinx.serialization.json.JsonPrimitive("DELETE")) }, JsonObject.serializer())
        journal.removeLocal(trades.value.map { it.id }); journal.notes.value = emptyList()
        ai.newChat(); ai.loadConvs(); selectedId = null
        runCatching { journal.bootstrap() }
        showToast(tr("Все данные удалены")); true
    } catch (e: Exception) { showToast(e.message ?: tr("Хатогӣ")); false }

    /** Swipe-to-delete of a trade (after confirmation) */
    suspend fun deleteTrade(id: String): Boolean = try {
        api.deleteTrade(id); journal.removeLocal(listOf(id))
        if (selectedId == id) selectedId = trades.value.firstOrNull { it.pair == activePair && it.id != id }?.id
        showToast(tr("Сделка удалена")); true
    } catch (e: Exception) { showToast(e.message ?: tr("Хатогӣ")); false }

    suspend fun deleteNote(id: String) = runCatching { api.delete("/api/notes/$id"); journal.notes.value = journal.notes.value.filter { it.id != id } }.isSuccess

    /** patch бо интизорӣ (барои нишонаи «сабт…») */
    suspend fun patchNow(id: String, body: JsonObject, ok: String? = null): Boolean = try {
        journal.patch(id, body); ok?.let(::showToast); true
    } catch (e: Exception) {
        showToast(e.message ?: tr("Хатогӣ"))
        if ((e as? ApiException)?.status == 409) telemetry.log("locked_edit_attempt", activePair, id)
        false
    }

    fun patch(id: String, body: JsonObject, ok: String? = null) = viewModelScope.launch {
        try { journal.patch(id, body); ok?.let(::showToast) }
        catch (e: Exception) {
            showToast(e.message ?: tr("Хатогӣ"))
            if ((e as? ApiException)?.status == 409) telemetry.log("locked_edit_attempt", activePair, id)
        }
    }
    fun lock(id: String) = viewModelScope.launch {
        try { journal.lock(id); showToast(tr("Қулф карда шуд")); telemetry.log("trade_lock", activePair, id) } catch (e: Exception) { showToast(e.message ?: tr("Хатогӣ")) }
    }
    suspend fun addTaxonomy(type: String, label: String): String = runCatching { journal.addTaxonomy(type, label).label }.getOrElse { if (type == "tag" && !label.startsWith("#")) "#$label" else label }

}
