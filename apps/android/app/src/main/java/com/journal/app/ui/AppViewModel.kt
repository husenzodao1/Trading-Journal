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

enum class Screen { Journal, Dashboard, Calendar, Ai }

@HiltViewModel
class AppViewModel @Inject constructor(
    val journal: JournalRepository,
    val archive: ArchiveRepository,
    val telemetry: TelemetryLogger,
    val api: ApiClient,
) : ViewModel() {
    val trades: StateFlow<List<TradeDto>> = journal.trades.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val archived: StateFlow<List<ArchivedTrade>> = archive.archived.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val profile get() = journal.profile
    val taxonomies get() = journal.taxonomies
    val offloaded get() = journal.offloaded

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
        if (!online) showToast(tr("Офлайн: маълумоти нигоҳдошта нишон дода мешавад"))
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
            else { selectedId = t.id; showToast(tr("Сабт шуд")) }
            onDone(true)
        } catch (e: Exception) { showToast(e.message ?: tr("Хатогӣ")); onDone(false) }
    }

    /** Бастани савдои кушода: нархи баромад — нархи ҷории бозор (дар сервер) */
    fun closeTrade(id: String, onDone: () -> Unit = {}) = viewModelScope.launch {
        try { journal.patch(id, kotlinx.serialization.json.buildJsonObject { put("status", kotlinx.serialization.json.JsonPrimitive("CLOSED")) }); showToast(tr("Савдо баста шуд")) }
        catch (e: Exception) { showToast(e.message ?: tr("Хатогӣ")) }
        onDone()
    }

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
