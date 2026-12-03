package com.journal.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journal.app.data.remote.SimilarDto
import com.journal.app.data.remote.TradeDto
import com.journal.app.domain.AssetClass
import com.journal.app.domain.Candle
import com.journal.app.domain.Fmt
import com.journal.app.domain.MathInput
import com.journal.app.domain.TradeMath
import com.journal.app.ui.AppViewModel
import com.journal.app.i18n.tr
import com.journal.app.ui.components.Spinner
import com.journal.app.ui.chart.ChartTrade
import com.journal.app.ui.chart.NativeChart
import com.journal.app.ui.chart.PendingLine
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.journal.app.ui.components.CountUpText
import com.journal.app.ui.components.Ic
import com.journal.app.ui.components.IconBtn
import com.journal.app.ui.components.InAppSelect
import com.journal.app.ui.components.PrimaryButton
import com.journal.app.ui.components.hairlineBottom
import com.journal.app.ui.components.surface
import com.journal.app.ui.components.tap
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TFS = listOf("M1", "M5", "M15", "M30", "H1", "H4", "D1")
private val TF_SEC = mapOf("M1" to 60L, "M5" to 300L, "M15" to 900L, "M30" to 1800L, "H1" to 3600L, "H4" to 14400L, "D1" to 86400L)

@Composable
fun JournalScreen(vm: AppViewModel) {
    val trades by vm.trades.collectAsState()
    val archived by vm.archived.collectAsState()
    val pairTrades = trades.filter { it.pair == vm.activePair }
    val archivedT = vm.selectedId?.let { id -> if (archived.any { it.id == id }) vm.archivedTrade(id) else null }
    val trade = pairTrades.firstOrNull { it.id == vm.selectedId } ?: archivedT
    val inst = vm.instrument(vm.activePair)
    val tz = vm.tz

    // ---- Шамъҳо ----
    var candles by remember { mutableStateOf<List<Candle>>(emptyList()) }
    var decimals by remember { mutableIntStateOf(inst?.decimals ?: 2) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val sec = TF_SEC[vm.timeframe] ?: 900L
    fun merge(a: List<Candle>, b: List<Candle>) = (a + b).associateBy { it.time }.values.sortedBy { it.time }
    var olderDone by remember(vm.activePair, vm.timeframe, trade?.id) { mutableStateOf(false) }
    var loadingOlder by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    /** Scrolling left past the oldest candle loads the previous chunk of history (all of it, on demand) */
    fun loadOlder() {
        if (loadingOlder || olderDone || candles.isEmpty() || archived.any { it.id == trade?.id }) return
        loadingOlder = true
        scope.launch {
            val first = candles.first().time
            runCatching { vm.journal.candles(vm.activePair, vm.timeframe, first - sec * 1400, first - 1) }.onSuccess { r ->
                if (r.candles.isEmpty()) olderDone = true else candles = merge(r.candles, candles)
            }
            loadingOlder = false
        }
    }
    var seriesKey by remember { mutableStateOf("") }
    var heldLevel by remember { mutableStateOf<Pair<String, Double>?>(null) }
    LaunchedEffect(vm.activePair, vm.timeframe, trade?.id, trade?.closedAt, vm.refreshTick) {
        loading = true; error = null
        // Another pair or timeframe: never keep showing the previous candles
        val key = "${vm.activePair}|${vm.timeframe}"
        if (key != seriesKey) { candles = emptyList(); seriesKey = key; decimals = vm.instrument(vm.activePair)?.decimals ?: decimals }
        val arch = archived.firstOrNull { it.id == trade?.id }
        if (arch != null) { candles = vm.archive.candlesOf(arch); loading = false; return@LaunchedEffect } // from the phone archive
        // Window: 200 candles before the entry up to now (or a long stretch after an old trade)
        val now = System.currentTimeMillis() / 1000
        val from = trade?.let { Fmt.epoch(it.openedAt) - sec * 200 }
        val to = trade?.let { minOf(now, Fmt.epoch(it.openedAt) + sec * 1300) }
        // The phone's compressed history shows at once; the server answer replaces it a moment later
        if (candles.isEmpty()) runCatching { vm.journal.local(vm.activePair, vm.timeframe, from, to) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { candles = it }
        try { val r = vm.journal.candles(vm.activePair, vm.timeframe, from, to); candles = r.candles; decimals = r.decimals; error = null }
        catch (e: Exception) { if (candles.isEmpty()) error = e.message ?: tr("Хатогӣ") }
        loading = false
        // Live: price every 2s on the last candle, new candles merged every ~14s (only when the window reaches now)
        var tick = 0
        while (true) {
            delay(2_000)
            val last = candles.lastOrNull() ?: continue
            val t = System.currentTimeMillis() / 1000
            if (last.time < t - sec * 3) {
                if (to != null && to < t - sec * 3) continue // historical window — the user scrolls/loads further
            }
            if (++tick % 7 == 0) runCatching { vm.journal.candles(vm.activePair, vm.timeframe, last.time - sec * 3, t, 200) }.onSuccess { r -> candles = merge(candles, r.candles) }
            val px = vm.journal.quote(vm.activePair) ?: continue
            val l = candles.lastOrNull() ?: continue
            candles = if (t >= l.time + sec) candles + Candle(l.time + sec * ((t - l.time) / sec), l.close, maxOf(l.close, px), minOf(l.close, px), px)
                else candles.dropLast(1) + l.copy(high = maxOf(l.high, px), low = minOf(l.low, px), close = px)
        }
    }

    var levels by remember(trade?.id) { mutableStateOf(false) }
    var info by remember(trade?.id, vm.timeframe) { mutableStateOf<Candle?>(null) }
    var selPending by remember(vm.activePair) { mutableStateOf<PendingLine?>(null) }
    var replayOn by remember(trade?.id) { mutableStateOf(false) }
    var playing by remember(trade?.id) { mutableStateOf(false) }
    var count by remember(trade?.id) { mutableIntStateOf(0) }
    var speed by remember(trade?.id) { mutableIntStateOf(1) }
    var busy by remember(trade?.id) { mutableStateOf(false) }
    // Smooth replay: frame clock, 4 / 8 / 16 candles per second
    LaunchedEffect(playing, speed, candles.size) {
        var acc = 0f; var last = 0L
        while (playing && count < candles.size) {
            androidx.compose.runtime.withFrameMillis { t ->
                if (last != 0L) acc += (t - last) * speed * 4f / 1000f
                last = t
                if (acc >= 1f) { val n = acc.toInt(); acc -= n; count = (count + n).coerceAtMost(candles.size) }
            }
        }
        if (count >= candles.size) playing = false
    }

    // All pending limit orders of this pair → grey lines on the chart
    val pendingLines = pairTrades.filter { it.isPending }.map { PendingLine(it.id, it.direction, it.entryPrice, it.sl, it.tp) }
    val chartTrade = trade?.takeIf { !it.isPending }?.let { ChartTrade(it.direction, it.entryPrice, it.exitPrice, it.sl, it.tp, it.pnl, Fmt.epoch(it.openedAt), it.closedAt?.let(Fmt::epoch)) }
    val fs = vm.chartFullscreen

    // Open trade: live PnL from the last candle (shown left of the ENTRY label and in the metrics)
    val livePxTop = trade?.takeIf { it.isOpen && it.exitPrice == null }?.let { candles.lastOrNull()?.close }
    val livePnlTop = livePxTop?.let { px -> TradeMath.netPnl(MathInput(trade.pair, AssetClass.of(inst?.assetClass), inst?.contractSize ?: 1.0, trade.direction == "BUY", trade.entryPrice, px, trade.sl, trade.lot, trade.leverage, trade.commission, trade.swap)) }
    val chartCard: @Composable (Modifier) -> Unit = { mod ->
        Box(mod.then(if (fs) Modifier else Modifier.padding(horizontal = 12.dp).surface()).background(C.Surface)) {
            if (candles.isNotEmpty()) NativeChart(candles, chartTrade, decimals, levels, if (replayOn) count else null, "${vm.activePair}-${trade?.id}-${vm.timeframe}-$fs", tz = vm.tz, onTap = { e ->
                when {
                    e.entry -> { levels = !levels; info = null } // tap the entry line → show / hide SL & TP
                    e.pending != null -> { selPending = if (selPending?.id == e.pending.id) null else e.pending; info = null }
                    info != null || selPending != null -> { info = null; selPending = null; levels = false } // second tap hides the panel
                    // Tap on the BUY/SELL marker shows entry / SL / TP; a tap anywhere else hides them again
                    e.near -> { levels = true; info = null }
                    else -> { levels = false; info = if (vm.showCandleInfo) e.bar else null }
                }
            }, modifier = Modifier.fillMaxSize(), pending = pendingLines, selectedPending = selPending?.id ?: trade?.takeIf { it.isPending }?.id,
                marked = info?.time, onNeedOlder = { loadOlder() }, drawKey = vm.activePair, focus = trade?.let { Fmt.epoch(it.openedAt) }, livePnl = livePnlTop,
                onLevelSet = if (trade != null && trade.isOpen) { kind, price ->
                    // Ask first: the moved level waits on the chart until «Подтвердить»
                    levels = true
                    heldLevel = kind to String.format(java.util.Locale.US, "%.${decimals}f", price).toDouble()
                } else null, heldLevel = heldLevel)
            val hl = heldLevel
            if (hl != null && trade != null) LevelConfirm(hl.first, trade.let { if (hl.first == "tp") it.tp else it.sl }, hl.second, decimals, onCancel = { heldLevel = null }) {
                val (kind, v) = hl
                heldLevel = null
                vm.patch(trade.id, kotlinx.serialization.json.buildJsonObject { put(kind, kotlinx.serialization.json.JsonPrimitive(v)) }, if (kind == "tp") tr("Take-Profit: {p}", "p" to Fmt.price(v, decimals)) else tr("Stop-Loss: {p}", "p" to Fmt.price(v, decimals)))
            }
            if (loadingOlder) Spinner(12.dp, C.TextMuted, 1.2.dp, Modifier.align(Alignment.CenterStart).padding(start = 10.dp))
            if (loading && candles.isEmpty()) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Spinner(18.dp); Text(tr("Боркунии чарт…"), style = T.sans(11, color = C.TextMuted), modifier = Modifier.padding(top = 8.dp))
            }
            if (loading && candles.isNotEmpty()) Spinner(12.dp, C.TextMuted, 1.2.dp, Modifier.align(Alignment.BottomStart).padding(start = 28.dp, bottom = 24.dp))
            if (!loading && candles.isEmpty()) Text(error ?: tr("Барои ин давра шамъ нест"), style = T.sans(12, color = C.TextMuted), modifier = Modifier.align(Alignment.Center).padding(24.dp))
            // Fullscreen toggle — top-left inside the plot, never over the price axis
            Box(Modifier.align(Alignment.TopStart).padding(start = 5.dp, top = 5.dp).size(26.dp).clip(RoundedCornerShape(R2.Ctl)).background(C.Canvas.copy(alpha = 0.7f)).tap { vm.chartFullscreen = !fs }, contentAlignment = Alignment.Center) {
                Icon(if (fs) Ic.Minimize2 else Ic.Maximize2, if (fs) tr("Хурд кардан") else tr("Калон кардан"), tint = C.TextSecondary, modifier = Modifier.size(14.dp))
            }
            if (vm.similarityOpen && trade != null) SimilarityPopup(vm, trade, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 64.dp))
        }
    }
    val below: @Composable () -> Unit = {
        // Candle info expands under the chart (never covers it); hidden by the next tap
        AnimatedVisibility(info != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            info?.let { CandleInfo(it, candles, decimals, tz, vm.timeframe) }
        }
        val pend = selPending ?: trade?.takeIf { it.isPending }?.let { PendingLine(it.id, it.direction, it.entryPrice, it.sl, it.tp) }
        AnimatedVisibility(pend != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            pend?.let { p -> ActionBar(tr("Закрыть лимитную сделку"), "LIMIT ${p.direction} ${Fmt.price(p.price, decimals)}", C.TextSecondary, busy) { busy = true; vm.cancelPending(p.id) { busy = false; selPending = null } } }
        }
        // Open positions (swipe between them) + BUY / SELL at market
        val allTrades by vm.trades.collectAsState()
        TradeActions(vm, allTrades.filter { it.isOpen }.sortedByDescending { it.openedAt }, candles.lastOrNull()?.close, decimals, candles, showSides = false)
    }

    val sides: @Composable () -> Unit = { SideBar(vm, candles.lastOrNull()?.close, decimals) }
    if (trade == null) {
        Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ControlStrip(vm, null, pairTrades, false, false, 1, 0, candles, null, null, 1.0, {}, {})
            Spacer(Modifier.height(12.dp))
            chartCard(Modifier.height(if (fs) 600.dp else 260.dp).fillMaxWidth())
            below()
            Column(Modifier.padding(12.dp).fillMaxWidth().surface().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(48.dp).surface(R2.Card, C.Canvas), contentAlignment = Alignment.Center) { Icon(Ic.CandlestickChart, null, tint = C.TextSecondary, modifier = Modifier.size(24.dp)) }
                Text(tr("Барои ин асбоб ҳанӯз сабт нест"), style = T.sans(13, FontWeight.SemiBold), modifier = Modifier.padding(top = 8.dp))
                Text(tr("Аввалин савдои худро илова кунед, то омор ва таҳлил фаъол шаванд."), style = T.sans(12, color = C.TextSecondary))
                PrimaryButton(tr("+ Сабти аввал"), Modifier.padding(top = 10.dp)) { vm.newTradeOpen = true }
            }
            // Room at the very bottom so the last block never touches the pinned BUY / SELL bar
            Spacer(Modifier.height(20.dp))
        }
        sides()
        }
        return
    }

    val strip: @Composable () -> Unit = { ControlStrip(vm, trade, pairTrades, replayOn, playing, speed, count, candles, chartTrade, inst?.let { AssetClass.of(it.assetClass) }, inst?.contractSize ?: 1.0, { replayOn = it.first; playing = it.second; count = it.third }, { speed = it }) }
    if (fs) { Column(Modifier.fillMaxSize().background(C.Canvas).windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.navigationBars)) { strip(); chartCard(Modifier.weight(1f).fillMaxWidth()); below(); Spacer(Modifier.height(8.dp)) }; return }

    Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        strip()
        // Open trade: live PnL and R:R from the last candle
        val livePx = if (trade.isOpen && trade.exitPrice == null) candles.lastOrNull()?.close else null
        val liveM = livePx?.let { px -> MathInput(trade.pair, AssetClass.of(inst?.assetClass), inst?.contractSize ?: 1.0, trade.direction == "BUY", trade.entryPrice, px, trade.sl, trade.lot, trade.leverage, trade.commission, trade.swap) }
        MetricGrid(trade, decimals, livePx, liveM?.let(TradeMath::netPnl), liveM?.let { TradeMath.rr(it.buy, it.entry, it.exit, it.sl) }) { levels = !levels }
        chartCard(Modifier.height(260.dp).fillMaxWidth())
        below()
        MyNotesBlock(vm, trade)
        Spacer(Modifier.height(20.dp))
    }
    // BUY / SELL stay pinned at the bottom while the page scrolls
    sides()
    }
}

/** OHLC of the tapped candle — a clean data strip under the chart */
@Composable
private fun CandleInfo(c: Candle, all: List<Candle>, dec: Int, tz: String, tf: String) {
    val prev = all.getOrNull(all.indexOfFirst { it.time == c.time } - 1)
    val chg = prev?.let { (c.close - it.close) / it.close * 100 } ?: ((c.close - c.open) / c.open * 100)
    val up = c.close >= c.open
    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp).fillMaxWidth().surface(R2.Card).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(if (up) C.Emerald else C.Danger))
            Text("  ${Fmt.dateShort(java.time.Instant.ofEpochSecond(c.time).toString(), tz)} · ${Fmt.timeEpoch(c.time, tz)}", style = T.mono(11, FontWeight.Medium))
            Text("  $tf", style = T.mono(10, color = C.TextMuted))
            Spacer(Modifier.weight(1f))
            Text(Fmt.pct(chg, 2).let { if (chg >= 0) "+$it" else it }, style = T.mono(11, FontWeight.SemiBold, if (chg >= 0) C.Emerald else C.Danger))
        }
        Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(C.Hairline))
        Row(Modifier.fillMaxWidth()) {
            listOf("Open" to c.open, "High" to c.high, "Low" to c.low, "Close" to c.close).forEach { (k, v) ->
                Column(Modifier.weight(1f)) {
                    Text(k, style = T.sans(9, color = C.TextMuted))
                    Text(Fmt.price(v, dec), style = T.mono(11, FontWeight.Medium, if (k == "High") C.Emerald else if (k == "Low") C.Danger else C.TextPrimary))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(tr("Диапазон") + " ${Fmt.price(c.high - c.low, dec)}", style = T.mono(10, color = C.TextSecondary), modifier = Modifier.weight(1f))
            Text(tr("Тело") + " ${Fmt.price(kotlin.math.abs(c.close - c.open), dec)}", style = T.mono(10, color = C.TextSecondary), modifier = Modifier.weight(1f))
            if (c.volume > 0) Text("Vol ${String.format(java.util.Locale.US, "%,.0f", c.volume)}", style = T.mono(10, color = C.TextSecondary))
        }
    }
}

/** Full-width action under the chart (close trade / close limit order) */
@Composable
private fun ActionBar(text: String, sub: String, color: androidx.compose.ui.graphics.Color, busy: Boolean, onClick: () -> Unit) {
    Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(R2.Card)).background(color.copy(alpha = 0.08f))
        .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(R2.Card)).clickable(enabled = !busy, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (busy) { Spinner(14.dp, color, 1.5.dp); Spacer(Modifier.width(10.dp)) }
        Text(text, style = T.sans(13, FontWeight.SemiBold, if (color == C.TextSecondary) C.TextPrimary else color))
        Text("  ·  $sub", style = T.mono(10, color = C.TextMuted), maxLines = 1)
    }
}

/** «My notes» — opens the full-screen note of this trade */
@Composable
private fun MyNotesBlock(vm: AppViewModel, t: TradeDto) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val emo = t.mood?.let { com.journal.app.ui.components.Emo.of(ctx, it) }
    val shooting = vm.autoShots[t.id]
    Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp).fillMaxWidth().surface(R2.Card).clickable { vm.noteEditor = com.journal.app.ui.NoteTarget.Trade(t.id) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(R2.Ctl)).gridPaperSmall(), contentAlignment = Alignment.Center) {
            Icon(Ic.Notebook, null, tint = C.Emerald, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(tr("Мои заметки"), style = T.sans(13, FontWeight.SemiBold))
            if (shooting != null) Text(tr("Создаю скриншоты {n}/4", "n" to shooting), style = T.sans(11, color = C.TextSecondary), maxLines = 1, modifier = Modifier.padding(top = 2.dp))
            // Preview: only the emotion and tags (the text lives in Notes)
            if (emo != null || t.tags.isNotEmpty()) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (emo != null) MoodPill(emo, t.mood!!, small = true)
                t.tags.take(3).forEach { TagPill(it, small = true) }
            } else if (shooting == null) Text(tr("Пусто — нажмите, чтобы записать"), style = T.sans(11, color = C.TextMuted), modifier = Modifier.padding(top = 2.dp))
        }
        // A still, dimmed candle figure on the right, melting into the card on both sides
        NotesCandles(Modifier.padding(horizontal = 6.dp).size(width = 104.dp, height = 44.dp))
        if (shooting != null) Spinner(14.dp) else Icon(Ic.ChevronRight, null, tint = C.TextMuted, modifier = Modifier.size(16.dp))
    }
}

/** Static candlestick figure (no animation): a calm up-move with a pullback, dark tones, faded at both edges */
@Composable
internal fun NotesCandles(modifier: Modifier) {
    // open, high, low, close — hand-composed so the figure reads well at any size
    val bars = remember {
        listOf(
            doubleArrayOf(40.0, 44.0, 33.0, 36.0), doubleArrayOf(36.0, 39.0, 30.0, 32.0), doubleArrayOf(32.0, 41.0, 31.0, 39.0),
            doubleArrayOf(39.0, 47.0, 37.0, 45.0), doubleArrayOf(45.0, 48.0, 40.0, 42.0), doubleArrayOf(42.0, 52.0, 41.0, 50.0),
            doubleArrayOf(50.0, 58.0, 48.0, 56.0), doubleArrayOf(56.0, 59.0, 50.0, 52.0), doubleArrayOf(52.0, 55.0, 47.0, 49.0),
            doubleArrayOf(49.0, 60.0, 48.0, 58.0), doubleArrayOf(58.0, 67.0, 56.0, 65.0), doubleArrayOf(65.0, 69.0, 60.0, 62.0),
            doubleArrayOf(62.0, 72.0, 61.0, 70.0),
        )
    }
    androidx.compose.foundation.Canvas(modifier) {
        val lo = bars.minOf { it[2] }; val hi = bars.maxOf { it[1] }
        val pad = size.height * 0.08f
        fun y(v: Double) = (pad + (1 - (v - lo) / (hi - lo)) * (size.height - 2 * pad)).toFloat()
        val step = size.width / bars.size
        val bw = step * 0.56f
        bars.forEachIndexed { i, b ->
            val cx = step * (i + 0.5f)
            // Soft shadow-fade on both sides: candles dissolve towards the left and right edges
            val edge = (minOf(cx, size.width - cx) / (size.width * 0.34f)).coerceIn(0f, 1f)
            val fade = edge * edge * (3 - 2 * edge)
            val col = (if (b[3] >= b[0]) C.Emerald else C.Danger).copy(alpha = 0.34f * fade)
            val t = y(maxOf(b[0], b[3])); val bt = y(minOf(b[0], b[3]))
            // Wicks only outside the body (translucent colours would show them through it)
            if (y(b[1]) < t) drawLine(col, Offset(cx, y(b[1])), Offset(cx, t), 1.dp.toPx())
            if (y(b[2]) > bt) drawLine(col, Offset(cx, bt), Offset(cx, y(b[2])), 1.dp.toPx())
            drawRoundRect(col, Offset(cx - bw / 2, t), Size(bw, (bt - t).coerceAtLeast(1.5f)), androidx.compose.ui.geometry.CornerRadius(1.2.dp.toPx()))
        }
    }
}

private fun Modifier.gridPaperSmall() = this.gridPaper(8.dp, C.Hairline).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl))

@Composable
private fun ControlStrip(
    vm: AppViewModel, t: TradeDto?, list: List<TradeDto>, replayOn: Boolean, playing: Boolean, speed: Int, count: Int, candles: List<Candle>, ct: ChartTrade?,
    ac: AssetClass?, cs: Double, setReplay: (Triple<Boolean, Boolean, Int>) -> Unit, setSpeed: (Int) -> Unit,
) {
    val tz = vm.tz
    // No wrap-around: at the first / last trade the arrow in that direction is disabled
    val cur = if (t == null) -1 else list.indexOfFirst { it.id == t.id }
    fun canNav(d: Int) = cur >= 0 && cur + d in list.indices
    fun nav(d: Int) { if (canNav(d)) vm.select(list[cur + d].id) }
    Row(Modifier.fillMaxWidth().height(50.dp).background(C.Surface).hairlineBottom().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // Pair + <date, BUY/SELL> fade out while replay controls are shown, and come back on pause/stop
        InstrumentSelector(vm)
        AnimatedVisibility(!replayOn || !playing, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (t != null) {
                    IconBtn(Ic.ChevronLeft, tr("Пешина"), size = 15.dp, enabled = canNav(1)) { nav(1) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row { Text(if (t.isPending) "LIMIT" else t.direction, style = T.mono(11, FontWeight.SemiBold, if (t.isPending) C.TextSecondary else if (t.buy) C.Emerald else C.Danger)); Text(" ${Fmt.time(t.openedAt, tz)}", style = T.mono(11)) }
                        Text(Fmt.dateShort(t.openedAt, tz), style = T.mono(9, color = C.TextSecondary))
                    }
                    IconBtn(Ic.ChevronRight, tr("Баъдина"), size = 15.dp, enabled = canNav(-1)) { nav(-1) }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        AnimatedVisibility(replayOn && playing && ct != null && t != null, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (ct != null && t != null) {
                    val last = candles.take(count).lastOrNull()
                    val pnl = when {
                        last == null || last.time < ct.openedAt -> 0.0
                        ct.closedAt != null && last.time >= ct.closedAt -> t.pnl
                        else -> TradeMath.grossPnl(MathInput(t.pair, ac ?: AssetClass.STOCK, cs, t.buy, t.entryPrice, last.close, t.sl, t.lot, t.leverage))
                    }
                    Text(Fmt.money(pnl, true), style = T.mono(11, FontWeight.SemiBold, if (pnl > 0) C.Emerald else if (pnl < 0) C.Danger else C.TextSecondary), modifier = Modifier.padding(end = 4.dp))
                    IconBtn(Ic.StepForward, tr("Қадам"), size = 14.dp) { setReplay(Triple(true, false, (count + 1).coerceAtMost(candles.size))) }
                    Text("${speed}x", style = T.mono(11, color = C.TextSecondary), modifier = Modifier.padding(horizontal = 4.dp).tap { setSpeed(when (speed) { 1 -> 2; 2 -> 4; else -> 1 }) })
                    IconBtn(Ic.RotateCcw, tr("Аз нав"), size = 14.dp) { setReplay(Triple(false, false, 0)) }
                }
            }
        }
        InAppSelect(vm.timeframe, TFS.map { it to it }, { vm.timeframe = it }, textColor = C.Emerald, bare = true, alignEnd = true)
        if (t != null && !t.isPending) IconBtn(Ic.ScanSearch, tr("Монандӣ"), tint = if (vm.similarityOpen) C.Emerald else C.TextSecondary, size = 16.dp) { vm.similarityOpen = !vm.similarityOpen }
        if (t != null && ct != null) IconBtn(if (playing) Ic.Pause else Ic.Play, tr("Такрор"), tint = C.Emerald, size = 16.dp) {
            if (candles.isEmpty()) return@IconBtn
            if (replayOn) setReplay(Triple(true, !playing, count))
            else { val ei = candles.indexOfLast { it.time <= ct.openedAt }; setReplay(Triple(true, true, (ei - 10).coerceAtLeast(5))); vm.telemetry.log("chart_replay", t.pair, t.id) }
        }
    }
}

@Composable
private fun MetricGrid(t: TradeDto, dec: Int, livePx: Double?, livePnl: Double?, liveRr: Double?, onLevels: () -> Unit) {
    val pnl = livePnl ?: t.pnl; val rr = liveRr ?: t.rr
    val win = pnl >= 0
    val p = { v: Double -> Fmt.price(v, dec) }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric(tr("Даромад"), t.entryPrice, p, C.TextPrimary, onLevels)
            Metric(if (t.isPending) "LIMIT" else if (livePx != null) tr("Ҷорӣ") else tr("Баромад"), if (t.isPending) null else t.exitPrice ?: livePx, p, if (livePx != null) C.Amber else C.TextPrimary, onLevels)
            Metric("Stop-Loss", t.sl, p, C.Danger, onLevels)
            Metric("Take-Profit", t.tp, p, C.Emerald, onLevels)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric(tr("Ҳаҷм"), t.lot, { String.format(java.util.Locale.US, "%.2f", it) }, C.TextSecondary)
            Metric(tr("Плечо"), t.leverage.toDouble(), { "1:${it.toInt()}" }, C.TextSecondary)
            Metric("R:R", rr, { Fmt.rr(it) }, if (win) C.Emerald else C.Danger, big = true)
            Metric(if (livePnl != null) "PnL ●" else "PnL", pnl, { Fmt.money(it, true) }, if (win) C.Emerald else C.Danger, big = true)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Metric(label: String, v: Double?, f: (Double) -> String, color: androidx.compose.ui.graphics.Color, onTap: (() -> Unit)? = null, big: Boolean = false) {
    // Fixed height + same text metrics → every box in a row lines up exactly
    Column(Modifier.weight(1f).height(52.dp).surface(R2.Ctl).then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier).padding(horizontal = 9.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = T.sans(10, color = C.TextSecondary).copy(lineHeight = 12.sp), maxLines = 1)
        if (v == null) Text("—", style = T.mono(12, color = color).copy(lineHeight = 16.sp))
        else CountUpText(v, f, T.mono(12, if (big) FontWeight.SemiBold else FontWeight.Medium, color).copy(lineHeight = 16.sp), key = label + v)
    }
}

@Composable
private fun SimilarityPopup(vm: AppViewModel, t: TradeDto, modifier: Modifier) {
    var items by remember(t.id) { mutableStateOf<List<SimilarDto>?>(null) }
    var err by remember(t.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(t.id, vm.timeframe) {
        runCatching { vm.journal.similarity(t.id, vm.timeframe) }.onSuccess { items = it }.onFailure { err = it.message }
        vm.telemetry.log("similarity_open", t.pair, t.id)
    }
    Column(modifier.width(280.dp).heightIn(max = 320.dp).surface()) {
        Row(Modifier.fillMaxWidth().hairlineBottom().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.ScanSearch, null, tint = C.Emerald, modifier = Modifier.size(14.dp)); Text(tr("  Монандӣ"), style = T.sans(12, FontWeight.SemiBold), modifier = Modifier.weight(1f))
            IconBtn(Ic.X, tr("Пӯшидан"), size = 14.dp) { vm.similarityOpen = false }
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            when {
                err != null -> Text(err!!, style = T.sans(12, color = C.TextMuted), modifier = Modifier.padding(16.dp))
                items == null -> Text("…", style = T.sans(12, color = C.TextMuted), modifier = Modifier.padding(16.dp))
                items!!.isEmpty() -> Text(tr("Ҳанӯз савдоҳои монанд нест"), style = T.sans(12, color = C.TextMuted), modifier = Modifier.padding(16.dp))
                else -> items!!.forEach { SimilarRow(it, vm.tz) { vm.similarityOpen = false; vm.select(it.id) } }
            }
        }
    }
}

@Composable
fun SimilarRow(m: SimilarDto, tz: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).hairlineBottom().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Sparkline(m.sparkline, m.pnl >= 0, Modifier.width(64.dp).height(26.dp))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Row { Text(m.direction, style = T.mono(11, color = if (m.direction == "BUY") C.Emerald else C.Danger)); Text(" ${Fmt.dateShort(m.openedAt, tz)}", style = T.mono(11, color = C.TextSecondary), modifier = Modifier.weight(1f)); Text("${m.score}%", style = T.mono(11, FontWeight.SemiBold, C.Emerald)) }
            Row { Text(listOfNotNull(m.mood).plus(m.tags.take(2)).joinToString("  "), style = T.sans(10, color = C.TextMuted), modifier = Modifier.weight(1f), maxLines = 1); Text("${Fmt.money(m.pnl, true)}  ${Fmt.rr(m.rr)}", style = T.mono(10, color = if (m.pnl >= 0) C.Emerald else C.Danger)) }
        }
    }
}

@Composable
fun Sparkline(c: List<Candle>, win: Boolean, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        if (c.size < 2) return@Canvas
        val mn = c.minOf { it.close }; val mx = c.maxOf { it.close }; val r = (mx - mn).takeIf { it > 0 } ?: 1.0
        val path = androidx.compose.ui.graphics.Path()
        c.forEachIndexed { i, k ->
            val x = i / (c.size - 1f) * size.width; val y = (size.height - 2 - ((k.close - mn) / r) * (size.height - 4)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, if (win) C.Emerald else C.Danger, style = androidx.compose.ui.graphics.drawscope.Stroke(1.25.dp.toPx()))
    }
}

/** «Move Take-Profit / Stop-Loss?» — two equal blocks: Отмена | Подтвердить */
@Composable
private fun LevelConfirm(kind: String, old: Double?, new: Double, dec: Int, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val name = if (kind == "tp") "Take-Profit" else "Stop-Loss"
    val col = if (kind == "tp") C.Emerald else C.Danger
    BottomSheet(onCancel) {
        Text(tr("Переместить {k}?", "k" to name), style = T.sans(15, FontWeight.SemiBold))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(old?.let { Fmt.price(it, dec) } ?: "—", style = T.mono(14, color = C.TextSecondary))
            Text("  →  ", style = T.mono(14, color = C.TextMuted))
            Text(Fmt.price(new, dec), style = T.mono(14, FontWeight.SemiBold, col))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(R2.Ctl)).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).clickable(onClick = onCancel), contentAlignment = Alignment.Center) {
                Text(tr("Отмена"), style = T.sans(13, FontWeight.Medium, C.TextSecondary))
            }
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(R2.Ctl)).background(col).clickable(onClick = onConfirm), contentAlignment = Alignment.Center) {
                Text(tr("Подтвердить"), style = T.sans(13, FontWeight.SemiBold, C.Canvas))
            }
        }
    }
}
