package com.journal.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.journal.app.data.remote.NewTradeReq
import com.journal.app.data.remote.RuleDto
import com.journal.app.data.remote.StorageStatusDto
import com.journal.app.domain.AssetClass
import com.journal.app.domain.Fmt
import com.journal.app.domain.MathInput
import com.journal.app.domain.TradeMath
import com.journal.app.ui.AppViewModel
import com.journal.app.ui.components.Chip
import com.journal.app.ui.components.ChipStrip
import com.journal.app.ui.components.Field
import com.journal.app.ui.components.FlatDialog
import com.journal.app.ui.components.GhostButton
import com.journal.app.ui.components.Ic
import com.journal.app.ui.components.InAppSelect
import com.journal.app.ui.components.Label
import com.journal.app.ui.components.PrimaryButton
import com.journal.app.ui.components.ThinBar
import com.journal.app.ui.components.surface
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.time.Instant
import java.time.ZonedDateTime

private val LEVERAGES = listOf(1, 2, 5, 10, 20, 25, 50, 100, 200, 300, 500, 1000, 2000)
private fun num(s: String) = s.replace(',', '.').trim().toDoubleOrNull()

/** Модали «Сабти нав» — ҳисоби зиндаи Маржа, R:R, PnL */
@Composable
fun NewTradeDialog(vm: AppViewModel) {
    val tax by vm.taxonomies.collectAsState()
    val profile by vm.profile.collectAsState()
    val inst = vm.instrument(vm.activePair)
    val scope = rememberCoroutineScope()
    fun opts(t: String) = tax.filter { it.type == t }.map { it.label }
    var buy by remember { mutableStateOf(true) }
    var entry by remember { mutableStateOf("") }; var exit by remember { mutableStateOf("") }
    var sl by remember { mutableStateOf("") }; var tp by remember { mutableStateOf("") }
    var lot by remember { mutableStateOf(if (inst?.assetClass == "stock") "10" else "0.10") }
    var lev by remember { mutableStateOf(profile?.defaultLeverage ?: 500) }
    val now = ZonedDateTime.now(Fmt.zone(vm.tz))
    var time by remember { mutableStateOf(String.format(java.util.Locale.US, "%02d:%02d", now.hour, now.minute)) }
    var tags by remember { mutableStateOf(listOf<String>()) }
    var mood by remember { mutableStateOf(opts("mood").firstOrNull()) }
    var rules by remember { mutableStateOf(opts("rule")) }
    var note by remember { mutableStateOf("") }
    var quote by remember { mutableStateOf<Double?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { quote = vm.journal.quote(vm.activePair) }
    val dec = inst?.decimals ?: 2

    val m = num(entry)?.let { e -> num(lot)?.let { l -> MathInput(vm.activePair, AssetClass.of(inst?.assetClass), inst?.contractSize ?: 1.0, buy, e, num(exit), num(sl), l, lev) } }
    val margin = m?.let(TradeMath::margin) ?: 0.0
    val rr = m?.let { TradeMath.rr(it.buy, it.entry, it.exit, it.sl) } ?: 0.0
    val pnl = m?.let(TradeMath::netPnl) ?: 0.0

    FlatDialog("Сабти нав", vm.activePair, onClose = { vm.newTradeOpen = false }) {
        Column(Modifier.heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(true to "BUY", false to "SELL").forEach { (b, l) ->
                    val on = buy == b; val col = if (b) C.Emerald else C.Danger
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(R2.Ctl)).background(if (on) col.copy(alpha = 0.15f) else C.Canvas).border(1.dp, if (on) col else C.Hairline, RoundedCornerShape(R2.Ctl)).clickable { buy = b }.padding(9.dp), contentAlignment = Alignment.Center) {
                        Text(l, style = T.mono(12, FontWeight.SemiBold, if (on) col else C.TextSecondary))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) { Label("Нархи даромад"); Field(entry, { entry = it }, Modifier.fillMaxWidth(), placeholder = quote?.let { Fmt.price(it, dec) } ?: "") }
                Column(Modifier.weight(1f)) { Label("Нархи баромад"); Field(exit, { exit = it }, Modifier.fillMaxWidth(), placeholder = "Кушода") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) { Label("Stop-Loss"); Field(sl, { sl = it }, Modifier.fillMaxWidth()) }
                Column(Modifier.weight(1f)) { Label("Take-Profit"); Field(tp, { tp = it }, Modifier.fillMaxWidth()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) { Label(if (inst?.assetClass == "stock") "Саҳмия" else "Ҳаҷм (Лот)"); Field(lot, { lot = it }, Modifier.fillMaxWidth()) }
                Column(Modifier.weight(1f)) { Label("Плечо"); InAppSelect(lev, LEVERAGES.map { it to "1:$it" }, { lev = it }, fill = true) }
                Column(Modifier.weight(1f)) { Label("Соат"); Field(time, { v -> val d = v.filter(Char::isDigit).take(4); time = if (d.length > 2) d.take(2) + ":" + d.drop(2) else d }, Modifier.fillMaxWidth(), placeholder = "ЧЧ:ДД") }
            }
            Row(Modifier.fillMaxWidth().surface(R2.Ctl, C.Canvas).padding(horizontal = 12.dp, vertical = 10.dp)) {
                Column(Modifier.weight(1f)) { Text("Маржа", style = T.sans(10, color = C.TextSecondary)); Text(Fmt.money(margin), style = T.mono(11, FontWeight.Medium)) }
                Column(Modifier.weight(1f)) { Text("R:R", style = T.sans(10, color = C.TextSecondary)); Text(Fmt.rr(rr, 2), style = T.mono(11, FontWeight.Medium, if (rr >= 0) C.Emerald else C.Danger)) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) { Text("PnL", style = T.sans(10, color = C.TextSecondary)); Text(Fmt.money(pnl, true), style = T.mono(11, FontWeight.SemiBold, if (pnl >= 0) C.Emerald else C.Danger)) }
            }
            Column { Label("Тегҳо")
                ChipStrip("#Тег", Ic.Plus, onAdd = { v -> scope.launch { val l = vm.addTaxonomy("tag", v); tags = (tags + l).distinct() } }) { items((opts("tag") + tags).distinct()) { t -> Chip(t, t in tags, mono = true) { tags = if (t in tags) tags - t else tags + t } } } }
            Column { Label("Ҳолати равонӣ")
                ChipStrip("Ҳолат...", Ic.Plus, onAdd = { v -> scope.launch { mood = vm.addTaxonomy("mood", v) } }) { items((opts("mood") + listOfNotNull(mood)).distinct()) { x -> Chip(x, x == mood) { mood = if (mood == x) null else x } } } }
            Column { Label("Интизом")
                ChipStrip("Қоида...", Ic.Plus, onAdd = { v -> scope.launch { rules = (rules + vm.addTaxonomy("rule", v)).distinct() } }) { items((opts("rule") + rules).distinct()) { r -> Chip(r, r in rules, leading = if (r in rules) Ic.Check else Ic.Circle) { rules = if (r in rules) rules - r else rules + r } } } }
            Column { Label("Заметка"); Field(note, { note = it.take(10000) }, Modifier.fillMaxWidth(), placeholder = "Сабаби даромад...", mono = false, number = false, singleLine = false, minLines = 2) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text("Бекор", style = T.sans(12, color = C.TextSecondary), modifier = Modifier.clickable { vm.newTradeOpen = false }.padding(10.dp))
                Spacer(Modifier.width(6.dp))
                PrimaryButton(if (busy) "…" else "Сабт", enabled = !busy) {
                    val e = num(entry); val l = num(lot)
                    if (e == null || e <= 0) { vm.showToast("Нархи даромадро ворид кунед"); return@PrimaryButton }
                    if (l == null || l <= 0) { vm.showToast("Ҳаҷм нодуруст аст"); return@PrimaryButton }
                    val hm = time.split(":").mapNotNull { it.toIntOrNull() }
                    if (hm.size != 2 || hm[0] !in 0..23 || hm[1] !in 0..59) { vm.showToast("Соат бояд ЧЧ:ДД бошад"); return@PrimaryButton }
                    val opened = now.withHour(hm[0]).withMinute(hm[1]).withSecond(0).withNano(0)
                    if (opened.toInstant().isAfter(Instant.now().plusSeconds(60))) { vm.showToast("Вақт дар оянда буда наметавонад"); return@PrimaryButton }
                    val x = num(exit)
                    val allRules = (opts("rule") + rules).distinct()
                    busy = true
                    vm.create(NewTradeReq(vm.activePair, if (buy) "BUY" else "SELL", vm.timeframe, e, x, num(sl), num(tp), l, lev, if (x != null) "CLOSED" else "OPEN",
                        opened.toInstant().toString(), if (x != null) Instant.now().toString() else null, note.trim(), mood, tags, allRules.map { RuleDto(it, it in rules) })) { busy = false; vm.newTradeOpen = false }
                }
            }
        }
    }
}

/** Модали «Танзимот» */
@Composable
fun SettingsDialog(vm: AppViewModel) {
    val profile by vm.profile.collectAsState()
    val archivedCount by vm.archive.count.collectAsState(initial = 0)
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    var bal by remember { mutableStateOf(profile?.manualBalance?.toString() ?: "10000") }
    var limit by remember { mutableStateOf(profile?.dailyLossLimitPct?.toString() ?: "3.0") }
    var lev by remember { mutableStateOf(profile?.defaultLeverage ?: 500) }
    var key by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<StorageStatusDto?>(null) }
    var archiving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { status = vm.archive.status() }

    FlatDialog("Танзимот", onClose = { vm.settingsOpen = false }, maxWidth = 400.dp) {
        Column(Modifier.heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column { Label("Баланси аввалия ($)"); Field(bal, { bal = it }, Modifier.fillMaxWidth()) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) { Label("Лимити рӯзона (%)"); Field(limit, { limit = it }, Modifier.fillMaxWidth()) }
                Column(Modifier.weight(1f)) { Label("Плечои пешфарз"); InAppSelect(lev, LEVERAGES.map { it to "1:$it" }, { lev = it }, fill = true) }
            }
            PrimaryButton("Захира кардан", Modifier.fillMaxWidth()) {
                val b = num(bal); val l = num(limit)
                if (b == null || b < 0 || l == null || l <= 0 || l > 100) { vm.showToast("Қиматҳо нодурустанд"); return@PrimaryButton }
                scope.launch {
                    runCatching { vm.journal.saveProfile(buildJsonObject { put("manual_balance", JsonPrimitive(b)); put("daily_loss_limit_pct", JsonPrimitive(l)); put("default_leverage", JsonPrimitive(lev)) }) }
                        .onSuccess { vm.showToast("Захира шуд"); vm.settingsOpen = false }.onFailure { vm.showToast(it.message ?: "Хатогӣ") }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Синхронизатсияи MT5 (ихтиёрӣ)", style = T.sans(11, color = C.TextSecondary))
                if (key != null) Row(Modifier.fillMaxWidth().surface(R2.Ctl, C.Canvas, C.Emerald.copy(alpha = 0.4f)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(key!!, style = T.mono(11, color = C.Emerald), modifier = Modifier.weight(1f), maxLines = 1)
                    Text("Нусха", style = T.sans(11, color = C.TextSecondary), modifier = Modifier.clickable { clip.setText(AnnotatedString(key!!)); vm.showToast("Нусха гирифта шуд") }.padding(start = 8.dp))
                } else GhostButton(if (profile?.hasSyncKey == true) "Калиди навро сохтан" else "Сохтани калид", Modifier.fillMaxWidth(), Ic.KeyRound) {
                    scope.launch { runCatching { vm.api.newSyncKey() }.onSuccess { key = it }.onFailure { vm.showToast("Калид сохта нашуд") } }
                }
            }
            // Ҳолати база ва архиви телефон
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val st = status
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ҷои база", style = T.sans(11, color = C.TextSecondary), modifier = Modifier.weight(1f))
                    if (st != null) Text("${Fmt.pct(st.ratio * 100)}  ${st.dbBytes / 1048576}MB / ${st.limitBytes / 1048576}MB", style = T.mono(11, color = when (st.level) { "hard" -> C.Danger; "soft" -> C.Amber; else -> C.TextSecondary }))
                }
                if (st != null) ThinBar(st.ratio.toFloat(), when (st.level) { "hard" -> C.Danger; "soft" -> C.Amber; else -> C.Emerald })
                Text(
                    when (st?.level) { "hard" -> "База қариб пур аст: савдоҳои хеле кӯҳна бо чарт ва скриншот ба ин телефон интиқол меёбанд."; "soft" -> "База ба пуршавӣ наздик аст: кэши кӯҳна худкор тоза мешавад."; null -> "Ҳолати база маълум нест (офлайн)."; else -> "Ҷой кофист. Ҳама маълумот дар абр нигоҳ дошта мешавад." } +
                        if (archivedCount > 0) " Дар телефон: $archivedCount савдо." else "",
                    style = T.sans(10, color = C.TextMuted),
                )
                if (st?.level == "hard") GhostButton(if (archiving) "Интиқол…" else "Ҳозир ба телефон интиқол додан", Modifier.fillMaxWidth(), Ic.Smartphone) {
                    if (archiving) return@GhostButton
                    archiving = true
                    scope.launch { val n = runCatching { vm.archive.runIfNeeded() }.getOrDefault(0); vm.showToast("Ба телефон интиқол ёфт: $n"); status = vm.archive.status(); archiving = false }
                }
            }
            GhostButton("Баромад", Modifier.fillMaxWidth(), Ic.LogOut, tint = C.TextMuted) { vm.settingsOpen = false; vm.signOut() }
        }
    }
}
