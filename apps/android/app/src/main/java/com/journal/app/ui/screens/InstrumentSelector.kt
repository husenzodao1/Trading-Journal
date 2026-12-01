package com.journal.app.ui.screens

import com.journal.app.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.journal.app.data.remote.InstrumentDto
import com.journal.app.domain.Instruments
import com.journal.app.ui.AppViewModel
import com.journal.app.ui.components.Chip
import com.journal.app.ui.components.Field
import com.journal.app.ui.components.Ic
import com.journal.app.ui.components.hairlineBottom
import com.journal.app.ui.components.surface
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val BADGE = mapOf("crypto_perp" to "PERP", "forex" to "FX", "stock" to "STK", "index_future" to "IDX", "commodity_future" to "CMD")

/** Интихобгари универсалии асбоб: 60 пешфарз + ҷустуҷӯи зинда (220ms) дар OKX USDT-SWAP ва Yahoo */
@Composable
fun InstrumentSelector(vm: AppViewModel) {
    val open = vm.popover == "instrument"
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(R2.Ctl)).background(C.Canvas).border(1.dp, if (open) C.Active else C.Hairline, RoundedCornerShape(R2.Ctl))
                .clickable { vm.popover = if (open) null else "instrument" }.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(vm.activePair, style = T.mono(12, FontWeight.SemiBold, if (open) C.Emerald else C.TextPrimary))
            Icon(Ic.ChevronDown, null, tint = C.TextSecondary, modifier = Modifier.padding(start = 6.dp).size(14.dp).graphicsLayer { rotationZ = if (open) 180f else 0f })
        }
        if (open) Popup(offset = IntOffset(0, 100), onDismissRequest = { vm.popover = null }, properties = PopupProperties(focusable = true)) { SearchPanel(vm) }
    }
}

@Composable
private fun SearchPanel(vm: AppViewModel) {
    var q by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("featured") }
    var results by remember { mutableStateOf<List<InstrumentDto>?>(null) }
    var loading by remember { mutableStateOf(false) }
    val profile by vm.profile.collectAsState()
    val scope = rememberCoroutineScope()
    val pinned = profile?.pinnedSymbols ?: emptyList()

    LaunchedEffect(q, tab) {
        if (q.isBlank()) { results = null; loading = false; return@LaunchedEffect }
        loading = true
        delay(220)
        results = runCatching { vm.journal.search(q.trim(), if (tab == "featured") null else tab) }.getOrDefault(emptyList())
        loading = false
    }
    val featured = Instruments.list.filter { tab == "featured" || Instruments.category(it.assetClass) == tab }

    Column(Modifier.padding(horizontal = 12.dp).fillMaxWidth().heightIn(max = 520.dp).surface()) {
        Column(Modifier.fillMaxWidth().hairlineBottom().padding(10.dp)) {
            Field(q, { q = it.take(40) }, Modifier.fillMaxWidth(), placeholder = tr("BTC, NVDA, EURUSD, нафт…"), mono = false, number = false)
            LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(Instruments.CATEGORIES) { (k, l) -> Chip(tr(l), tab == k) { tab = k } }
            }
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            val list = results
            if (list != null) {
                if (list.isEmpty() && !loading) item { Text(tr("Ҳеҷ чиз ёфт нашуд"), style = T.sans(12, color = C.TextMuted), modifier = Modifier.padding(24.dp)) }
                if (loading && list.isEmpty()) item { Text(tr("Ҷустуҷӯ…"), style = T.sans(12, color = C.TextMuted), modifier = Modifier.padding(24.dp)) }
                items(list, key = { "r" + it.symbol }) { InstrumentRow(it, vm, pinned) { p -> scope.launch { togglePin(vm, pinned, p) } } }
            } else {
                val quick = pinned.mapNotNull { vm.instrument(it) }
                if (quick.isNotEmpty() && tab == "featured") {
                    item { SubHeader(tr("ПИНКАРДАШУДА")) }
                    items(quick, key = { "p" + it.symbol }) { InstrumentRow(it, vm, pinned) { p -> scope.launch { togglePin(vm, pinned, p) } } }
                }
                item { SubHeader(Instruments.CATEGORIES.first { it.first == tab }.second.let(::tr).uppercase()) }
                items(featured, key = { it.symbol }) { InstrumentRow(it, vm, pinned) { p -> scope.launch { togglePin(vm, pinned, p) } } }
            }
        }
    }
}

private suspend fun togglePin(vm: AppViewModel, pinned: List<String>, sym: String) {
    val next = if (sym in pinned) pinned - sym else (listOf(sym) + pinned).take(20)
    runCatching { vm.journal.saveProfile(buildJsonObject { put("pinned_symbols", JsonArray(next.map { JsonPrimitive(it) })) }) }
}

@Composable
private fun SubHeader(t: String) = Text(t, style = T.mono(10, color = C.TextMuted), modifier = Modifier.fillMaxWidth().background(C.Canvas).hairlineBottom().padding(horizontal = 12.dp, vertical = 6.dp))

@Composable
private fun InstrumentRow(i: InstrumentDto, vm: AppViewModel, pinned: List<String>, onPin: (String) -> Unit) {
    val active = i.symbol == vm.activePair
    Row(Modifier.fillMaxWidth().background(if (active) C.Elevated else C.Surface).clickable { vm.setPair(i) }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(i.symbol, style = T.mono(12, FontWeight.SemiBold, if (active) C.Emerald else C.TextPrimary), modifier = Modifier.width(96.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(i.displayName, style = T.sans(11, color = C.TextSecondary), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(BADGE[i.assetClass] ?: "", style = T.mono(9, color = C.TextMuted), modifier = Modifier.padding(horizontal = 6.dp).surface(R2.Pill, C.Canvas).padding(horizontal = 5.dp, vertical = 1.dp))
        Icon(if (i.symbol in pinned) Ic.StarFilled else Ic.Star, tr("Пин"), tint = if (i.symbol in pinned) C.Amber else C.TextMuted, modifier = Modifier.size(14.dp).clickable { onPin(i.symbol) })
    }
}
