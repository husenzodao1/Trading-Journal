package com.journal.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.journal.app.data.remote.NewTradeReq
import com.journal.app.data.remote.RuleDto
import com.journal.app.data.remote.TradeDto
import com.journal.app.domain.Fmt
import com.journal.app.i18n.tr
import com.journal.app.ui.AppViewModel
import com.journal.app.ui.components.Spinner
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.Locale

private fun num(s: String) = s.replace(',', '.').trim().toDoubleOrNull()

/** Last values typed in the quick panel (per pair + side) — kept until the app is closed */
private val lastInput = mutableMapOf<String, Triple<String, String, String>>()

/**
 * Under the chart: «Close trade» (swipe left/right between open positions — the chart follows)
 * and two minimal BUY / SELL blocks that open a compact bottom panel (lot, TP, SL) and trade at market.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TradeActions(vm: AppViewModel, openTrades: List<TradeDto>, livePrice: Double?, dec: Int) {
    var side by remember { mutableStateOf<String?>(null) }
    var closing by remember { mutableStateOf<TradeDto?>(null) }
    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (openTrades.isNotEmpty()) {
            val start = openTrades.indexOfFirst { it.id == vm.selectedId }.coerceAtLeast(0)
            val pager = rememberPagerState(initialPage = start) { openTrades.size }
            // Swiping to another position selects it: the chart jumps to its entry, SL and TP
            LaunchedEffect(pager, openTrades.map { it.id }) {
                snapshotFlow { pager.settledPage }.collect { p -> openTrades.getOrNull(p)?.let { if (it.id != vm.selectedId) vm.select(it.id) } }
            }
            LaunchedEffect(vm.selectedId) { val i = openTrades.indexOfFirst { it.id == vm.selectedId }; if (i >= 0 && i != pager.currentPage) pager.animateScrollToPage(i) }
            HorizontalPager(pager, pageSpacing = 8.dp) { page ->
                val t = openTrades[page]
                Column(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(R2.Card)).background(C.Danger.copy(alpha = 0.07f))
                    .border(1.dp, C.Danger.copy(alpha = 0.4f), RoundedCornerShape(R2.Card)).clickable { closing = t }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(tr("Закрыть сделку"), style = T.sans(13, FontWeight.SemiBold, C.Danger))
                    Box(Modifier.padding(vertical = 4.dp).width(28.dp).height(1.dp).background(C.Danger.copy(alpha = 0.35f)))
                    Text("${t.pair} ${t.direction} ${trimLot(t.lot)} · ${Fmt.time(t.openedAt, vm.tz)} · ${Fmt.price(t.entryPrice, dec)}", style = T.mono(10, color = C.TextSecondary))
                }
            }
            if (openTrades.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                repeat(openTrades.size) { i -> Box(Modifier.padding(horizontal = 2.dp).size(if (i == pager.currentPage) 12.dp else 4.dp, 4.dp).clip(CircleShape).background(if (i == pager.currentPage) C.Danger else C.Active)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SideBlock("SELL", livePrice, dec, C.Danger, Modifier.weight(1f)) { side = "SELL" }
            SideBlock("BUY", livePrice, dec, C.Emerald, Modifier.weight(1f)) { side = "BUY" }
        }
    }
    side?.let { s -> MarketOrderSheet(vm, s, dec) { side = null } }
    closing?.let { t -> CloseConfirm(vm, t, livePrice, dec) { closing = null } }
}

private fun trimLot(l: Double) = String.format(Locale.US, "%.2f", l).trimEnd('0').trimEnd('.')

@Composable
private fun SideBlock(label: String, price: Double?, dec: Int, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.height(44.dp).clip(RoundedCornerShape(R2.Card)).background(color.copy(alpha = 0.08f)).border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(R2.Card)).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = T.mono(13, FontWeight.SemiBold, color))
        Spacer(Modifier.weight(1f))
        Text(price?.let { Fmt.price(it, dec) } ?: "…", style = T.mono(12, color = C.TextSecondary))
    }
}

/** Compact bottom panel: lot · TP · SL (equal boxes). Empty TP/SL → opens without them. */
@Composable
private fun MarketOrderSheet(vm: AppViewModel, side: String, dec: Int, onDone: () -> Unit) {
    val profile = vm.profile.value
    val inst = vm.instrument(vm.activePair)
    val last = vm.trades.value.firstOrNull { it.pair == vm.activePair }
    val mem = lastInput["${vm.activePair}:$side"]
    var lot by remember { mutableStateOf(mem?.first ?: last?.let { trimLot(it.lot) } ?: if (inst?.assetClass == "stock") "10" else "0.10") }
    var tp by remember { mutableStateOf(mem?.second ?: "") }
    var sl by remember { mutableStateOf(mem?.third ?: "") }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { lastInput["${vm.activePair}:$side"] = Triple(lot, tp, sl) } }
    var shown by remember { mutableStateOf<Double?>(null) }
    var busy by remember { mutableStateOf(false) }
    var changed by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    val scope = rememberCoroutineScope()
    val color = if (side == "BUY") C.Emerald else C.Danger
    LaunchedEffect(Unit) { shown = vm.journal.quote(vm.activePair) }

    fun open(price: Double) {
        busy = true
        val rules = vm.taxonomies.value.filter { it.type == "rule" }.map { RuleDto(it.label, false) }
        vm.create(NewTradeReq(vm.activePair, side, vm.timeframe, price, null, num(sl), num(tp), num(lot) ?: 0.1, profile?.defaultLeverage ?: 500, "OPEN",
            Instant.now().toString(), null, "", null, emptyList(), rules, orderType = "market")) { ok -> busy = false; if (ok) onDone() }
    }

    BottomSheet(onDone) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$side ${vm.activePair}", style = T.mono(14, FontWeight.SemiBold, color))
            Spacer(Modifier.weight(1f))
            Text(tr("по рыночной цене") + "  ", style = T.sans(11, color = C.TextMuted))
            Text(shown?.let { Fmt.price(it, dec) } ?: "…", style = T.mono(12, color = C.TextPrimary))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetBox(tr("Объём (лот)"), lot, { lot = it }, Modifier.weight(1f), C.TextPrimary)
            SheetBox("Take-Profit", tp, { tp = it }, Modifier.weight(1f), C.Emerald)
            SheetBox("Stop-Loss", sl, { sl = it }, Modifier.weight(1f), C.Danger)
        }
        changed?.let { (a, b) ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(R2.Ctl)).background(C.Amber.copy(alpha = 0.08f)).border(1.dp, C.Amber.copy(alpha = 0.4f), RoundedCornerShape(R2.Ctl)).padding(12.dp)) {
                Text(tr("Цена изменилась: {p}", "p" to "${Fmt.price(a, dec)} → ${Fmt.price(b, dec)}"), style = T.sans(12, FontWeight.Medium, C.Amber))
                Text(tr("Всё равно открыть сделку?"), style = T.sans(12, color = C.TextSecondary), modifier = Modifier.padding(top = 2.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(R2.Card)).background(color).clickable(enabled = !busy) {
            if (num(lot)?.let { it > 0 } != true) { vm.showToast(tr("Неверный объём")); return@clickable }
            changed?.let { (_, b) -> open(b); return@clickable } // user confirmed the new price
            busy = true
            scope.launch {
                val now = vm.journal.quote(vm.activePair)
                busy = false
                val was = shown
                when {
                    now == null -> vm.showToast(tr("Цена сейчас недоступна"))
                    was != null && Fmt.price(was, dec) != Fmt.price(now, dec) -> changed = was to now
                    else -> open(now)
                }
            }
        }, contentAlignment = Alignment.Center) {
            if (busy) Spinner(16.dp, C.Canvas, 2.dp)
            else Text(if (changed != null) tr("Открыть по {p}", "p" to Fmt.price(changed!!.second, dec)) else tr("Открыть {s}", "s" to side), style = T.sans(14, FontWeight.SemiBold, C.Canvas))
        }
    }
}

@Composable
private fun SheetBox(label: String, v: String, on: (String) -> Unit, modifier: Modifier, color: Color) {
    Column(modifier.height(60.dp).clip(RoundedCornerShape(R2.Ctl)).background(C.Canvas).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = T.sans(10, color = C.TextMuted))
        Box {
            BasicTextField(v, { on(it.take(16)) }, singleLine = true, textStyle = T.mono(14, FontWeight.Medium, color), cursorBrush = SolidColor(C.Emerald), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
        }
    }
}

/** «Close trade?»  entry → current price, with the PnL at that price */
@Composable
private fun CloseConfirm(vm: AppViewModel, t: TradeDto, live: Double?, dec: Int, onDone: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    BottomSheet(onDone) {
        Text(tr("Закрыть сделку?"), style = T.sans(15, FontWeight.SemiBold))
        Text("${t.pair} ${t.direction} ${trimLot(t.lot)}", style = T.mono(12, color = if (t.buy) C.Emerald else C.Danger))
        Text("${Fmt.price(t.entryPrice, dec)} → ${live?.let { Fmt.price(it, dec) } ?: "…"}", style = T.mono(20, FontWeight.SemiBold), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(R2.Ctl)).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).clickable(onClick = onDone).padding(vertical = 12.dp), contentAlignment = Alignment.Center) { Text(tr("Отмена"), style = T.sans(13, color = C.TextSecondary)) }
            Box(Modifier.weight(1f).clip(RoundedCornerShape(R2.Ctl)).background(C.Danger).clickable(enabled = !busy) { busy = true; vm.closeTrade(t.id) { busy = false; onDone() } }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                if (busy) Spinner(14.dp, C.TextPrimary, 1.6.dp) else Text(tr("Закрыть"), style = T.sans(13, FontWeight.SemiBold, C.TextPrimary))
            }
        }
    }
}
