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
import com.journal.app.ui.chart.TapEvent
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
    val live = trade == null || trade.status == "OPEN" || Fmt.dayIso(trade.openedAt, tz) == Fmt.todayIso(tz)
    LaunchedEffect(vm.activePair, vm.timeframe, trade?.id, trade?.closedAt) {
        loading = true; error = null
        val arch = archived.firstOrNull { it.id == trade?.id }
        while (true) {
            if (arch != null) { candles = vm.archive.candlesOf(arch); loading = false; break } // аз архиви телефон
            try {
                val sec = TF_SEC[vm.timeframe] ?: 900L
                val from = trade?.let { Fmt.epoch(it.openedAt) - sec * 60 }
                val to = trade?.let { if (live) System.currentTimeMillis() / 1000 else (Fmt.epoch(it.closedAt ?: it.openedAt) + sec * 30) }
                val r = vm.journal.candles(vm.activePair, vm.timeframe, from, to)
                candles = r.candles; decimals = r.decimals; error = null
            } catch (e: Exception) { if (candles.isEmpty()) error = e.message ?: tr("Хатогӣ") }
            loading = false
            if (!live) break
            delay(30_000)
        }
    }

    var levels by remember(trade?.id) { mutableStateOf(false) }
    var pill by remember(trade?.id) { mutableStateOf<TapEvent?>(null) }
    var replayOn by remember(trade?.id) { mutableStateOf(false) }
    var playing by remember(trade?.id) { mutableStateOf(false) }
    var count by remember(trade?.id) { mutableIntStateOf(0) }
    var speed by remember(trade?.id) { mutableIntStateOf(1) }
    LaunchedEffect(playing, speed, candles.size) {
        while (playing && count < candles.size) { delay(600L / speed); count++ }
        if (count >= candles.size) playing = false
    }

    val chartTrade = trade?.let { ChartTrade(it.direction, it.entryPrice, it.exitPrice, it.sl, it.tp, it.pnl, Fmt.epoch(it.openedAt), it.closedAt?.let(Fmt::epoch)) }
    val fs = vm.chartFullscreen

    val chartCard: @Composable (Modifier) -> Unit = { mod ->
        Box(mod.then(if (fs) Modifier else Modifier.padding(horizontal = 12.dp).surface()).background(C.Surface)) {
            if (candles.isNotEmpty()) NativeChart(candles, chartTrade, decimals, levels, if (replayOn) count else null, "${vm.activePair}-${trade?.id}-${vm.timeframe}-$fs", tz = vm.tz, onTap = { e ->
                if (e.near) levels = true
                pill = e
            }, modifier = Modifier.fillMaxSize())
            if (loading && candles.isEmpty()) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Spinner(18.dp); Text(tr("Боркунии чарт…"), style = T.sans(11, color = C.TextMuted), modifier = Modifier.padding(top = 8.dp))
            }
            if (loading && candles.isNotEmpty()) Spinner(12.dp, C.TextMuted, 1.2.dp, Modifier.align(Alignment.TopStart).padding(10.dp))
            if (!loading && candles.isEmpty()) Text(error ?: tr("Барои ин давра шамъ нест"), style = T.sans(12, color = C.TextMuted), modifier = Modifier.align(Alignment.Center).padding(24.dp))
            IconBtn(if (fs) Ic.Minimize2 else Ic.Maximize2, if (fs) tr("Хурд кардан") else tr("Калон кардан"), size = 16.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { vm.chartFullscreen = !fs }
            pill?.let { p -> TapPill(p, trade, decimals, tz, levels || p.near) { pill = null; levels = false } }
            if (vm.similarityOpen && trade != null) SimilarityPopup(vm, trade, Modifier.align(Alignment.TopEnd).padding(top = 36.dp, end = 8.dp))
        }
    }

    if (trade == null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().background(C.Surface).hairlineBottom().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(inst?.displayName ?: vm.activePair, style = T.mono(11, color = C.TextSecondary), modifier = Modifier.weight(1f))
                InAppSelect(vm.timeframe, TFS.map { it to it }, { vm.timeframe = it }, textColor = C.Emerald)
            }
            Spacer(Modifier.height(12.dp))
            chartCard(Modifier.height(if (fs) 600.dp else 230.dp).fillMaxWidth())
            Column(Modifier.padding(12.dp).fillMaxWidth().surface().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(48.dp).surface(R2.Card, C.Canvas), contentAlignment = Alignment.Center) { Icon(Ic.CandlestickChart, null, tint = C.TextSecondary, modifier = Modifier.size(24.dp)) }
                Text(tr("Барои ин асбоб ҳанӯз сабт нест"), style = T.sans(13, FontWeight.SemiBold), modifier = Modifier.padding(top = 8.dp))
                Text(tr("Аввалин савдои худро илова кунед, то омор ва таҳлил фаъол шаванд."), style = T.sans(12, color = C.TextSecondary))
                PrimaryButton(tr("+ Сабти аввал"), Modifier.padding(top = 10.dp)) { vm.newTradeOpen = true }
            }
        }
        return
    }

    if (fs) { Column(Modifier.fillMaxSize().background(C.Canvas)) { ControlStrip(vm, trade, pairTrades, replayOn, playing, speed, count, candles, chartTrade, inst?.let { AssetClass.of(it.assetClass) }, inst?.contractSize ?: 1.0, { replayOn = it.first; playing = it.second; count = it.third }, { speed = it }); chartCard(Modifier.weight(1f).fillMaxWidth()) }; return }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ControlStrip(vm, trade, pairTrades, replayOn, playing, speed, count, candles, chartTrade, inst?.let { AssetClass.of(it.assetClass) }, inst?.contractSize ?: 1.0, { replayOn = it.first; playing = it.second; count = it.third }, { speed = it })
        // Савдои кушода: PnL ва R:R-и зинда аз нархи охирини шамъ
        val livePx = if (trade.status == "OPEN" && trade.exitPrice == null) candles.lastOrNull()?.close else null
        val liveM = livePx?.let { px -> com.journal.app.domain.MathInput(trade.pair, com.journal.app.domain.AssetClass.of(inst?.assetClass), inst?.contractSize ?: 1.0, trade.direction == "BUY", trade.entryPrice, px, trade.sl, trade.lot, trade.leverage, trade.commission, trade.swap) }
        MetricGrid(trade, decimals, livePx, liveM?.let(com.journal.app.domain.TradeMath::netPnl), liveM?.let { com.journal.app.domain.TradeMath.rr(it.buy, it.entry, it.exit, it.sl) }) { if (levels) { levels = false; pill = null } else { levels = true; pill = TapEvent(null, true) } }
        chartCard(Modifier.height(230.dp).fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        NoteCard(vm, trade, editable = vm.isEditable(trade) && archivedT == null)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ControlStrip(
    vm: AppViewModel, t: TradeDto, list: List<TradeDto>, replayOn: Boolean, playing: Boolean, speed: Int, count: Int, candles: List<Candle>, ct: ChartTrade?,
    ac: AssetClass?, cs: Double, setReplay: (Triple<Boolean, Boolean, Int>) -> Unit, setSpeed: (Int) -> Unit,
) {
    val tz = vm.tz
    fun nav(d: Int) { if (list.size > 1) { val i = list.indexOfFirst { it.id == t.id }.coerceAtLeast(0); vm.select(list[(i + d + list.size) % list.size].id) } }
    Row(Modifier.fillMaxWidth().background(C.Surface).hairlineBottom().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Ic.ChevronLeft, tr("Пешина"), size = 16.dp) { nav(1) }
        Column(Modifier.widthIn(min = 92.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row { Text(t.direction, style = T.mono(11, FontWeight.SemiBold, if (t.buy) C.Emerald else C.Danger)); Text(" ${Fmt.time(t.openedAt, tz)}", style = T.mono(11)) }
            Text(Fmt.dateShort(t.openedAt, tz), style = T.mono(10, color = C.TextSecondary))
        }
        IconBtn(Ic.ChevronRight, tr("Баъдина"), size = 16.dp) { nav(-1) }
        Spacer(Modifier.weight(1f))
        InAppSelect(vm.timeframe, TFS.map { it to it }, { vm.timeframe = it }, textColor = C.Emerald)
        IconBtn(Ic.ScanSearch, tr("Монандӣ"), tint = if (vm.similarityOpen) C.Emerald else C.TextSecondary, size = 16.dp, modifier = Modifier.padding(start = 6.dp)) { vm.similarityOpen = !vm.similarityOpen }
        if (replayOn && ct != null) {
            val vis = candles.take(count)
            val last = vis.lastOrNull()
            val pnl = when {
                last == null || last.time < ct.openedAt -> 0.0
                ct.closedAt != null && last.time >= ct.closedAt -> t.pnl
                else -> TradeMath.grossPnl(MathInput(t.pair, ac ?: AssetClass.STOCK, cs, t.buy, t.entryPrice, last.close, t.sl, t.lot, t.leverage))
            }
            Text(Fmt.money(pnl, true), style = T.mono(11, FontWeight.SemiBold, if (pnl > 0) C.Emerald else if (pnl < 0) C.Danger else C.TextSecondary), modifier = Modifier.padding(start = 6.dp))
            IconBtn(Ic.StepForward, tr("Қадам"), size = 14.dp) { setReplay(Triple(true, false, (count + 1).coerceAtMost(candles.size))) }
            Text("${speed}x", style = T.mono(11, color = C.TextSecondary), modifier = Modifier.padding(horizontal = 2.dp).tap { setSpeed(if (speed == 1) 2 else 1) })
            IconBtn(Ic.RotateCcw, tr("Аз нав"), size = 14.dp) { setReplay(Triple(false, false, 0)) }
        }
        IconBtn(if (playing) Ic.Pause else Ic.Play, tr("Такрор"), tint = C.Emerald, size = 16.dp) {
            if (ct == null || candles.isEmpty()) return@IconBtn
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
            Metric(if (livePx != null) tr("Ҷорӣ") else tr("Баромад"), t.exitPrice ?: livePx, p, if (livePx != null) C.Amber else C.TextPrimary, onLevels)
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
    Column(Modifier.weight(1f).surface(R2.Ctl).then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier).padding(9.dp)) {
        Text(label, style = T.sans(10, color = C.TextSecondary), maxLines = 1)
        if (v == null) Text("—", style = T.mono(12, color = color))
        else CountUpText(v, f, T.mono(if (big) 13 else 11, if (big) FontWeight.SemiBold else FontWeight.Medium, color), key = label + v)
    }
}

@Composable
private fun TapPill(p: TapEvent, t: TradeDto?, dec: Int, tz: String, showLevels: Boolean, onClose: () -> Unit) {
    Column(Modifier.padding(10.dp).widthIn(max = 300.dp).surface(R2.Ctl, C.Canvas.copy(alpha = 0.95f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val title = p.bar?.let { "${if (showLevels && t != null) t.direction else tr("Шамъ")} ${Fmt.timeEpoch(it.time, tz)}" } ?: tr("Сатҳҳои савдо")
            Text(title, style = T.sans(10, FontWeight.Medium, C.Emerald), modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(16.dp))
            IconBtn(Ic.X, tr("Пӯшидан"), size = 14.dp, onClick = onClose)
        }
        val parts = buildList {
            p.bar?.let { add("O" to Fmt.price(it.open, dec)); add("H" to Fmt.price(it.high, dec)); add("L" to Fmt.price(it.low, dec)); add("C" to Fmt.price(it.close, dec)) }
            if (showLevels && t != null) { add("EN" to Fmt.price(t.entryPrice, dec)); add("EX" to Fmt.price(t.exitPrice, dec)); add("SL" to Fmt.price(t.sl, dec)); add("TP" to Fmt.price(t.tp, dec)) }
        }
        parts.chunked(4).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { (k, v) -> Text("$k $v", style = T.mono(10, color = C.TextSecondary)) } } }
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
