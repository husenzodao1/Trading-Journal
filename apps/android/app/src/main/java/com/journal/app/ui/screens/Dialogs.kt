package com.journal.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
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
import com.journal.app.i18n.I18n
import com.journal.app.i18n.sortLabels
import com.journal.app.i18n.tr
import com.journal.app.ui.components.Spinner
import androidx.compose.ui.platform.LocalContext
import java.time.ZonedDateTime

private val FIELD_H = 38.dp
private val LEVERAGES = listOf(1, 2, 5, 10, 20, 25, 50, 100, 200, 300, 500, 1000, 2000)
private fun num(s: String) = s.replace(',', '.').trim().toDoubleOrNull()

/** Модали «Сабти нав» — ҳисоби зиндаи Маржа, R:R, PnL */
@Composable
fun NewTradeDialog(vm: AppViewModel) {
    val tax by vm.taxonomies.collectAsState()
    val profile by vm.profile.collectAsState()
    val inst = vm.instrument(vm.activePair)
    fun opts(t: String) = tax.filter { it.type == t }.map { it.label }
    var limit by remember { mutableStateOf(false) }
    var buy by remember { mutableStateOf(true) }
    var entry by remember { mutableStateOf("") }
    var sl by remember { mutableStateOf("") }; var tp by remember { mutableStateOf("") }
    var lot by remember { mutableStateOf(if (inst?.assetClass == "stock") "10" else "0.10") }
    var lev by remember { mutableStateOf(profile?.defaultLeverage ?: 500) }
    val now = ZonedDateTime.now(Fmt.zone(vm.tz))
    var time by remember { mutableStateOf(String.format(java.util.Locale.US, "%02d:%02d", now.hour, now.minute)) }
    var quote by remember { mutableStateOf<Double?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { quote = vm.journal.quote(vm.activePair) }
    val dec = inst?.decimals ?: 2

    // Market: empty price → current market price (the server does the same)
    val entryEff = num(entry) ?: if (limit) null else quote
    val m = entryEff?.let { e -> num(lot)?.let { l -> MathInput(vm.activePair, AssetClass.of(inst?.assetClass), inst?.contractSize ?: 1.0, buy, e, num(sl), num(sl), l, lev) } }
    val margin = m?.let(TradeMath::margin) ?: 0.0
    val rr = m?.let { TradeMath.rr(it.buy, it.entry, num(tp), it.sl) } ?: 0.0
    val risk = if (m != null && num(sl) != null) -TradeMath.netPnl(m) else 0.0

    FlatDialog(tr("Сабти нав"), vm.activePair, onClose = { vm.newTradeOpen = false }) {
        Column(Modifier.heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Market / Limit
            Row(Modifier.fillMaxWidth().surface(R2.Ctl, C.Canvas).padding(3.dp)) {
                listOf(false to tr("Рыночный"), true to tr("Лимитный")).forEach { (v, l) ->
                    val on = limit == v
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(R2.Pill)).background(if (on) C.Elevated else C.Canvas).clickable { limit = v }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text(l, style = T.sans(12, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) C.TextPrimary else C.TextSecondary))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(true to "BUY", false to "SELL").forEach { (b, l) ->
                    val on = buy == b; val col = if (b) C.Emerald else C.Danger
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(R2.Ctl)).background(if (on) col.copy(alpha = 0.15f) else C.Canvas).border(1.dp, if (on) col else C.Hairline, RoundedCornerShape(R2.Ctl)).clickable { buy = b }.padding(9.dp), contentAlignment = Alignment.Center) {
                        Text(if (limit) "$l LIMIT" else l, style = T.mono(12, FontWeight.SemiBold, if (on) col else C.TextSecondary))
                    }
                }
            }
            Column {
                Label(if (limit) tr("Цена лимита") else tr("Нархи даромад"))
                Box(Modifier.fillMaxWidth()) {
                    Field(entry, { entry = it }, Modifier.fillMaxWidth(), placeholder = quote?.let { tr("Бозор: {p}", "p" to Fmt.price(it, dec)) } ?: "…")
                    if (quote == null) Spinner(12.dp, C.TextMuted, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) { Label("Stop-Loss"); Field(sl, { sl = it }, Modifier.fillMaxWidth()) }
                Column(Modifier.weight(1f)) { Label("Take-Profit"); Field(tp, { tp = it }, Modifier.fillMaxWidth()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) { Label(if (inst?.assetClass == "stock") tr("Саҳмия") else tr("Ҳаҷм (Лот)")); Field(lot, { lot = it }, Modifier.fillMaxWidth().height(FIELD_H)) }
                Column(Modifier.weight(1f)) { Label(tr("Плечо")); val levs = if (com.journal.app.domain.Instruments.isSpot(inst?.assetClass)) LEVERAGES.filter { it <= com.journal.app.domain.Instruments.SPOT_MAX_LEV } else LEVERAGES
                    LaunchedEffect(levs) { if (lev > levs.last()) lev = levs.last() }
                    InAppSelect(lev, levs.map { it to "1:$it" }, { lev = it }, fill = true, modifier = Modifier.height(FIELD_H)) }
                if (!limit) Column(Modifier.weight(1f)) { Label(tr("Соат")); Field(time, { v -> val d = v.filter(Char::isDigit).take(4); time = if (d.length > 2) d.take(2) + ":" + d.drop(2) else d }, Modifier.fillMaxWidth().height(FIELD_H), placeholder = tr("ЧЧ:ДД")) }
            }
            Row(Modifier.fillMaxWidth().surface(R2.Ctl, C.Canvas).padding(horizontal = 12.dp, vertical = 10.dp)) {
                Column(Modifier.weight(1f)) { Text(tr("Маржа"), style = T.sans(10, color = C.TextSecondary)); Text(Fmt.money(margin), style = T.mono(11, FontWeight.Medium)) }
                Column(Modifier.weight(1f)) { Text("R:R", style = T.sans(10, color = C.TextSecondary)); Text(if (rr > 0) "1:" + String.format(java.util.Locale.US, "%.2f", rr) else "—", style = T.mono(11, FontWeight.Medium, if (rr > 0) C.Emerald else C.TextMuted)) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) { Text(tr("Риск"), style = T.sans(10, color = C.TextSecondary)); Text(if (risk > 0) Fmt.money(risk) else "—", style = T.mono(11, FontWeight.SemiBold, if (risk > 0) C.Danger else C.TextMuted)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Бекор"), style = T.sans(12, color = C.TextSecondary), modifier = Modifier.clickable { vm.newTradeOpen = false }.padding(10.dp))
                Spacer(Modifier.width(6.dp))
                PrimaryButton(if (limit) tr("Выставить") else tr("Сабт"), busy = busy) {
                    val e = num(entry); val l = num(lot)
                    if (entry.isNotBlank() && (e == null || e <= 0)) { vm.showError(tr("Нархи даромад нодуруст аст")); return@PrimaryButton }
                    if (limit && e == null) { vm.showError(tr("Для лимитного ордера укажите цену")); return@PrimaryButton }
                    if (l == null || l <= 0) { vm.showError(tr("Ҳаҷм нодуруст аст")); return@PrimaryButton }
                    val opened = if (limit) now.withSecond(0).withNano(0) else {
                        val hm = time.split(":").mapNotNull { it.toIntOrNull() }
                        if (hm.size != 2 || hm[0] !in 0..23 || hm[1] !in 0..59) { vm.showError(tr("Соат бояд ЧЧ:ДД бошад")); return@PrimaryButton }
                        now.withHour(hm[0]).withMinute(hm[1]).withSecond(0).withNano(0)
                    }
                    if (opened.toInstant().isAfter(Instant.now().plusSeconds(60))) { vm.showError(tr("Вақт дар оянда буда наметавонад")); return@PrimaryButton }
                    val rules = opts("rule")
                    busy = true
                    // After saving the app goes straight to the trade note (auto screenshots are attached there)
                    vm.create(NewTradeReq(vm.activePair, if (buy) "BUY" else "SELL", vm.timeframe, e ?: quote, null, num(sl), num(tp), l, lev, if (limit) "PENDING" else "OPEN",
                        opened.toInstant().toString(), null, "", null, emptyList(), rules.map { RuleDto(it, false) }, orderType = if (limit) "limit" else "market")) { ok -> busy = false; if (ok) vm.newTradeOpen = false }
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

    FlatDialog(tr("Танзимот"), onClose = { vm.settingsOpen = false }, maxWidth = 400.dp) {
        Column(Modifier.heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column { Label(tr("Баланси аввалия ($)")); Field(bal, { bal = it }, Modifier.fillMaxWidth()) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) { Label(tr("Лимити рӯзона (%)")); Field(limit, { limit = it }, Modifier.fillMaxWidth().height(FIELD_H)) }
                Column(Modifier.weight(1f)) { Label(tr("Плечои пешфарз")); InAppSelect(lev, LEVERAGES.map { it to "1:$it" }, { lev = it }, fill = true, modifier = Modifier.height(FIELD_H)) }
            }
            var saving by remember { mutableStateOf(false) }
            PrimaryButton(tr("Захира кардан"), Modifier.fillMaxWidth(), busy = saving) {
                val b = num(bal); val l = num(limit)
                if (b == null || b < 0 || l == null || l <= 0 || l > 100) { vm.showError(tr("Қиматҳо нодурустанд")); return@PrimaryButton }
                saving = true
                scope.launch {
                    runCatching { vm.journal.saveProfile(buildJsonObject { put("manual_balance", JsonPrimitive(b)); put("daily_loss_limit_pct", JsonPrimitive(l)); put("default_leverage", JsonPrimitive(lev)) }) }
                        .onSuccess { vm.showToast(tr("Захира шуд")); vm.settingsOpen = false }.onFailure { vm.showError(it.message ?: tr("Хатогӣ")) }
                    saving = false
                }
            }
            // Candle data panel on a candle tap (off by default — it covers the chart)
            Row(Modifier.fillMaxWidth().surface(R2.Ctl, C.Canvas).clickable { vm.setCandleInfo(!vm.showCandleInfo) }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Данные свечи"), style = T.sans(13, FontWeight.Medium))
                    Text(tr("Показывать OHLC при нажатии на свечу"), style = T.sans(11, color = C.TextMuted))
                }
                Toggle(vm.showCandleInfo)
            }
            // Забони интерфейс (бе бақайдгирӣ — барнома танҳо барои соҳиб)
            Column {
                Label(tr("Забон"))
                val activity = LocalContext.current as? android.app.Activity
                Row(Modifier.fillMaxWidth().surface(R2.Ctl, C.Canvas).padding(3.dp)) {
                    listOf("ru" to "Русский", "en" to "English").forEach { (code, name) ->
                        val on = I18n.lang == code
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(R2.Pill)).background(if (on) C.Elevated else C.Canvas).clickable(enabled = !on) {
                            activity?.let { I18n.set(it, code); it.recreate() }
                        }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(name, style = T.sans(12, if (on) FontWeight.Medium else FontWeight.Normal, if (on) C.TextPrimary else C.TextSecondary))
                        }
                    }
                }
            }
            // Danger zone: delete everything (two confirmations), then sign out at the very bottom
            var wipeStep by remember { mutableStateOf(0) }
            var wiping by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.Hairline))
            when (wipeStep) {
                0 -> Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(R2.Ctl)).border(1.dp, C.Danger.copy(alpha = 0.4f), RoundedCornerShape(R2.Ctl)).clickable { wipeStep = 1 }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.Ban, null, tint = C.Danger, modifier = Modifier.size(14.dp)); Text("  " + tr("Удалить данные"), style = T.sans(13, FontWeight.Medium, C.Danger))
                }
                else -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(R2.Ctl)).background(C.Danger.copy(alpha = 0.07f)).border(1.dp, C.Danger.copy(alpha = 0.5f), RoundedCornerShape(R2.Ctl)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (wipeStep == 1) tr("Удалить все сделки, заметки, чаты и скриншоты?") else tr("Это необратимо. Точно удалить всё?"), style = T.sans(13, FontWeight.SemiBold, C.Danger))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(R2.Ctl)).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).clickable { wipeStep = 0 }, contentAlignment = Alignment.Center) { Text(tr("Отмена"), style = T.sans(12, color = C.TextSecondary)) }
                        Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(R2.Ctl)).background(C.Danger).clickable(enabled = !wiping) {
                            if (wipeStep == 1) { wipeStep = 2; return@clickable }
                            wiping = true
                            scope.launch { if (vm.wipeAll()) { vm.settingsOpen = false }; wiping = false; wipeStep = 0 }
                        }, contentAlignment = Alignment.Center) {
                            if (wiping) Spinner(14.dp, C.TextPrimary, 1.6.dp) else Text(if (wipeStep == 1) tr("Продолжить") else tr("Удалить навсегда"), style = T.sans(12, FontWeight.SemiBold, C.TextPrimary))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(R2.Ctl)).background(C.Canvas).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).clickable { vm.settingsOpen = false; vm.api.auth.signOut() }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(Ic.LogOut, null, tint = C.TextSecondary, modifier = Modifier.size(14.dp))
                Text("  " + tr("Выйти"), style = T.sans(13, color = C.TextPrimary))
            }
        }
    }
}

/** Small switch: track + knob that glides */
@Composable
internal fun Toggle(on: Boolean) {
    val k by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, androidx.compose.animation.core.tween(180), label = "tg")
    Box(Modifier.size(38.dp, 22.dp).clip(RoundedCornerShape(50)).background(androidx.compose.ui.graphics.lerp(C.Elevated, C.Emerald, k)).padding(3.dp)) {
        Box(Modifier.then(Modifier.padding(start = 16.dp * k)).size(16.dp).clip(RoundedCornerShape(50)).background(androidx.compose.ui.graphics.lerp(C.TextMuted, C.Canvas, k)))
    }
}
