package com.journal.app.ui.screens

import com.journal.app.i18n.tr
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.journal.app.data.remote.TradeDto
import com.journal.app.domain.Fmt
import com.journal.app.ui.AppViewModel
import com.journal.app.ui.Screen
import com.journal.app.ui.components.Chip
import com.journal.app.ui.components.KindBadge
import com.journal.app.ui.components.Field
import com.journal.app.ui.components.Ic
import com.journal.app.ui.components.IconBtn
import com.journal.app.ui.components.Label
import com.journal.app.ui.components.PhysicsDrawer
import com.journal.app.ui.components.PrimaryButton
import com.journal.app.ui.components.SidebarIcon
import com.journal.app.ui.components.ToastHost
import com.journal.app.ui.components.hairlineBottom
import com.journal.app.ui.components.surface
import com.journal.app.ui.components.tap
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppRoot(vm: AppViewModel = hiltViewModel()) {
    // Бе эффекти «stretch» — дизайни ҳамвор ва ишораҳои drawer аз рахҳои уфуқӣ
    CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
        Box(Modifier.fillMaxSize().background(C.Canvas)) {
            // Sign-in first (Google); then the journal
            if (!vm.api.auth.signedIn) LoginScreen(vm)
            else {
                LaunchedEffect(Unit) { if (!vm.loaded) vm.bootstrap() }
                if (!vm.loaded) Loading() else Shell(vm)
            }
            ToastHost(vm.toast) { vm.clearToast() }
        }
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C.TextMuted, strokeWidth = 1.5.dp, modifier = Modifier.size(20.dp)) }

@Composable
private fun Shell(vm: AppViewModel) {
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    // Стеки «Бозгашт»: Lightbox → Модалҳо/Popover → Drawer → Чарти пурраэкран → Таби пешина; дар AI — як бор
    BackHandler(enabled = true) {
        when {
            vm.lightbox != null -> vm.lightbox = null
            vm.settingsOpen -> vm.settingsOpen = false
            vm.newTradeOpen -> vm.newTradeOpen = false
            vm.popover != null -> vm.popover = null
            vm.similarityOpen -> vm.similarityOpen = false
            vm.aiDrawerOpen -> vm.aiDrawerOpen = false
            vm.drawerOpen -> vm.drawerOpen = false
            vm.chartFullscreen -> vm.chartFullscreen = false
            vm.screen == Screen.Ai -> vm.exitAi() // як бор пахш — баромад аз AI
            else -> if (!vm.popTab()) activity?.finish()
        }
    }
    if (vm.screen == Screen.Ai) { Box(Modifier.windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).imePadding()) { AiScreen(vm) } }
    else Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        if (!vm.chartFullscreen) Header(vm)
        Box(Modifier.weight(1f)) {
            PhysicsDrawer(
                open = vm.drawerOpen, onOpenChange = { vm.drawerOpen = it },
                enabled = !vm.newTradeOpen && !vm.settingsOpen && vm.lightbox == null && !vm.chartFullscreen && vm.popover == null,
                drawer = { TradesDrawer(vm) },
            ) {
                // Pull down on any page (except the AI chat) → three-candle refresh scene
                if (vm.screen != Screen.Ai) com.journal.app.ui.components.CandleRefresh({ vm.refresh() }) {
                    when (vm.screen) {
                        Screen.Journal -> JournalScreen(vm)
                        Screen.Dashboard -> DashboardScreen(vm)
                        Screen.Calendar -> CalendarScreen(vm)
                        Screen.Notes -> NotesScreen(vm)
                        Screen.Ai -> Unit
                    }
                }
            }
        }
        if (!vm.chartFullscreen) BottomNav(vm)
    }
    if (vm.newTradeOpen) NewTradeDialog(vm)
    vm.noteEditor?.let { target -> NoteEditor(vm, target) }
    vm.tradeToDelete?.let { (t, cancel) ->
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        var busy by remember { mutableStateOf(false) }
        BottomSheet({ cancel(); vm.tradeToDelete = null }) {
            Text(tr("Удалить сделку?"), style = T.sans(15, FontWeight.SemiBold))
            Text("${t.pair} ${t.direction} · ${Fmt.dateShort(t.openedAt, vm.tz)} ${Fmt.time(t.openedAt, vm.tz)}" + if (t.status == "CLOSED") " · ${Fmt.money(t.pnl, true)}" else "", style = T.mono(12, color = C.TextSecondary))
            Text(tr("Сделка, её заметка и скриншоты будут удалены без возможности восстановления."), style = T.sans(12, color = C.TextMuted))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(R2.Ctl)).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).clickable { cancel(); vm.tradeToDelete = null }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) { Text(tr("Отмена"), style = T.sans(13, color = C.TextSecondary)) }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(R2.Ctl)).background(C.Danger).clickable(enabled = !busy) {
                    busy = true
                    scope.launch { val ok = vm.deleteTrade(t.id); if (!ok) cancel(); busy = false; vm.tradeToDelete = null }
                }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    if (busy) com.journal.app.ui.components.Spinner(14.dp, C.TextPrimary, 1.6.dp) else Text(tr("Удалить"), style = T.sans(13, FontWeight.SemiBold, C.TextPrimary))
                }
            }
        }
    }
    vm.tradeToClose?.let { t -> CloseConfirm(vm, t, vm.livePrices[t.pair], vm.instrument(t.pair)?.decimals ?: 2) { vm.tradeToClose = null } }
    if (vm.settingsOpen) SettingsDialog(vm)
    vm.lightbox?.let { src ->
        Box(Modifier.fillMaxSize().background(C.Canvas.copy(alpha = 0.95f)).tap { vm.lightbox = null }.padding(16.dp), contentAlignment = Alignment.Center) {
            AsyncImage(model = src, contentDescription = tr("Скриншот"), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(R2.Card)))
        }
    }
}

@Composable
private fun Header(vm: AppViewModel) {
    val trades by vm.trades.collectAsState()
    val offl by vm.offloaded.collectAsState()
    val profile by vm.profile.collectAsState()
    val manual = profile?.manualBalance ?: 10000.0
    val balance = com.journal.app.domain.TradeMath.currentBalance(manual, trades.filter { it.status == "CLOSED" }.map { it.pnl } + offl.map { it.pnl })
    val live = trades.filter { it.isOpen }.size
    Box(Modifier.fillMaxWidth().height(52.dp).background(C.Surface).hairlineBottom().padding(horizontal = 12.dp)) {
        Box(Modifier.align(Alignment.CenterStart).padding(4.dp).tap { vm.drawerOpen = !vm.drawerOpen }) { SidebarIcon(vm.drawerOpen) }
        // Current balance — exactly in the centre of the header
        Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
            // Minimal green wallet mark next to the balance
            // Equity in real time: closed balance + floating PnL of open trades, and (±% ±$) beside it
            val floating = vm.floatingPnl()
            val equity = balance + floating
            Icon(Ic.Wallet, tr("Баланс"), tint = C.Emerald, modifier = Modifier.size(18.dp))
            com.journal.app.ui.components.CountUpText(equity, { Fmt.money(it) }, T.mono(16, FontWeight.SemiBold), modifier = Modifier.padding(start = 8.dp))
            if (live > 0) {
                val col = if (floating >= 0) C.Emerald else C.Danger
                // Only the money change (the % made the header too tight)
                com.journal.app.ui.components.CountUpText(floating, { v -> " (${Fmt.money(v, true)})" }, T.mono(10, color = col))
                Box(Modifier.padding(start = 6.dp).clip(RoundedCornerShape(4.dp)).border(1.dp, C.Amber.copy(alpha = 0.5f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp)) {
                    Text("$live", style = T.mono(10, FontWeight.SemiBold, C.Amber))
                }
            }
        }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
            // Settings appear only while the side menu is open (keeps the header clean)
            androidx.compose.animation.AnimatedVisibility(vm.drawerOpen, enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.7f), exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.7f)) {
                Row { IconBtn(Ic.Settings, tr("Танзимот")) { vm.drawerOpen = false; vm.settingsOpen = true }; Spacer(Modifier.width(10.dp)) }
            }
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(R2.Ctl)).background(C.Emerald).clickable { vm.newTradeOpen = true }, contentAlignment = Alignment.Center) {
                Icon(Ic.PlusBold, tr("Сабти нав"), tint = C.Canvas, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun BottomNav(vm: AppViewModel) {
    val items = listOf(Screen.Journal to Ic.CandlestickChart, Screen.Dashboard to Ic.BarChart2, Screen.Notes to Ic.Notebook, Screen.Calendar to Ic.Calendar, Screen.Ai to Ic.Sparkles)
    val labels = mapOf(Screen.Journal to tr("График"), Screen.Dashboard to tr("Дашборд"), Screen.Calendar to tr("Тақвим"), Screen.Notes to tr("Заметки"), Screen.Ai to "AI")
    BoxWithConstraints(Modifier.fillMaxWidth().background(C.Canvas).windowInsetsPadding(WindowInsets.navigationBars)) {
        val cell = maxWidth / items.size
        val x by animateDpAsState(cell * items.indexOfFirst { it.first == vm.screen }.coerceAtLeast(0), spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), label = "nav")
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.Hairline))
        Row(Modifier.fillMaxWidth().height(56.dp)) {
            items.forEach { (s, icon) ->
                Box(Modifier.weight(1f).fillMaxSize().tap { vm.go(s) }, contentAlignment = Alignment.Center) {
                    Icon(icon, labels[s], tint = if (vm.screen == s) C.Emerald else C.NavIdle, modifier = Modifier.size(if (s == Screen.Notes) 25.dp else 21.dp))
                }
            }
        }
        Box(Modifier.offset(x = x).width(cell).height(2.dp).background(C.Emerald))
    }
}

/** Drawer-и чапи савдоҳо: ҷустуҷӯ + филтр + сарлавҳаҳои санаи КАЛОН; архиви телефон дар поён */
@Composable
fun TradesDrawer(vm: AppViewModel) {
    val trades by vm.trades.collectAsState()
    val archived by vm.archived.collectAsState()
    var q by remember { mutableStateOf("") }
    var openSwipe by remember { mutableStateOf<String?>(null) }
    var filters by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("all") }
    var side by remember { mutableStateOf("all") }
    var scope by remember { mutableStateOf("all") }
    val tz = vm.tz
    val dec = vm.instrument(vm.activePair)?.decimals ?: 2
    val list = trades.filter { t ->
        if (t.pair != vm.activePair) return@filter false
        if (result == "win" && t.pnl < 0) return@filter false
        if (result == "loss" && t.pnl >= 0) return@filter false
        if (side != "all" && t.direction != side) return@filter false
        val s = q.trim().lowercase()
        if (s.isEmpty()) return@filter true
        val note = t.note.lowercase(); val mood = (t.mood ?: "").lowercase(); val tags = t.tags.joinToString(" ").lowercase()
        when (scope) { "note" -> s in note; "psych" -> s in mood; "tag" -> s in tags; else -> s in note || s in mood || s in tags || s in t.direction.lowercase() }
    }
    val arch = archived.filter { it.pair == vm.activePair && q.isBlank() }
    val groups = list.groupBy { Fmt.dayIso(it.openedAt, tz) }
    val today = Fmt.todayIso(tz)
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().hairlineBottom().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.journal.app.ui.components.SearchField(q, { q = it }, tr("Ҷустуҷӯ..."), Modifier.weight(1f))
                Box { IconBtn(Ic.Sliders, tr("Филтр"), size = 16.dp) { filters = !filters }
                    if (result != "all" || side != "all" || scope != "all") Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(6.dp).clip(RoundedCornerShape(3.dp)).background(C.Emerald)) }
            }
            if (filters) Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterRow(tr("Натиҷа"), listOf("all" to tr("Ҳама"), "win" to tr("Фоида"), "loss" to tr("Минус")), result) { result = it }
                FilterRow(tr("Самт"), listOf("all" to tr("Ҳама"), "BUY" to "BUY", "SELL" to "SELL"), side) { side = it }
                FilterRow(tr("Майдон"), listOf("all" to tr("Ҳама"), "note" to tr("Заметка"), "psych" to tr("Ҳолат"), "tag" to tr("Тег")), scope) { scope = it }
            }
        }
        if (list.isEmpty() && arch.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Ic.Inbox, null, tint = C.TextMuted, modifier = Modifier.size(24.dp))
                Text(if (q.isNotBlank()) tr("Сабт ёфт нашуд") else tr("Барои {pair} сабт нест", "pair" to vm.activePair), style = T.sans(12, color = C.TextSecondary))
                Text(tr("+ Сабти аввал"), style = T.sans(11, color = C.Emerald), modifier = Modifier.surface(R2.Ctl, C.Canvas).clickable { vm.drawerOpen = false; vm.newTradeOpen = true }.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        } else com.journal.app.ui.components.CandleRefresh({ vm.refresh() }) { LazyColumn(Modifier.fillMaxSize()) {
            groups.forEach { (day, items) ->
                item(key = "h$day") { DateHeader(Fmt.dateHeader(items.first().openedAt, tz), day == today) }
                items(items, key = { it.id }) { t ->
                    RevealRow(openSwipe == t.id, { o -> openSwipe = if (o) t.id else if (openSwipe == t.id) null else openSwipe },
                        onDelete = { vm.tradeToDelete = t to { openSwipe = null } }, onClose = if (t.isOpen) ({ openSwipe = null; vm.tradeToClose = t }) else null) {
                        TradeRow(t, t.id == vm.selectedId, dec, tz, !vm.isEditable(t), vm.instrument(t.pair)?.assetClass, if (t.isOpen) vm.livePnl(t) else null, if (t.isOpen) vm.livePrices[t.pair] else null) { vm.select(t.id) }
                    }
                }
            }
            if (arch.isNotEmpty()) {
                item(key = "arch") {
                    Row(Modifier.fillMaxWidth().background(C.Canvas).hairlineBottom().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ic.Smartphone, null, tint = C.TextMuted, modifier = Modifier.size(12.dp)); Text(tr("  АРХИВ ДАР ТЕЛЕФОН"), style = T.mono(10, color = C.TextMuted))
                    }
                }
                items(arch, key = { "a" + it.id }) { a -> vm.archivedTrade(a.id)?.let { t -> TradeRow(t, t.id == vm.selectedId, dec, tz, true, vm.instrument(t.pair)?.assetClass) { vm.select(t.id) } } }
            }
        } }
    }
}

@Composable
private fun FilterRow(label: String, opts: List<Pair<String, String>>, cur: String, set: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = T.sans(11, color = C.TextMuted))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { opts.forEach { (v, l) -> Chip(l, cur == v, mono = v == "BUY" || v == "SELL") { set(v) } } }
    }
}

@Composable
fun DateHeader(label: String, today: Boolean) {
    Row(Modifier.fillMaxWidth().background(C.Canvas).hairlineBottom().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = T.mono(10, if (today) FontWeight.Medium else FontWeight.Normal, if (today) C.TextPrimary else C.TextMuted))
        if (today) Text(tr("Имрӯз"), style = T.sans(10, FontWeight.Medium, C.Emerald))
    }
}

@Composable
private fun TradeRow(t: TradeDto, active: Boolean, dec: Int, tz: String, locked: Boolean, assetClass: String? = null, live: Double? = null, livePx: Double? = null, onClick: () -> Unit) {
    // Open trade: PnL, R and price follow the market smoothly (not only after closing)
    val pnl = live ?: t.pnl
    val win = pnl >= 0
    Box(Modifier.fillMaxWidth().background(if (active) androidx.compose.ui.graphics.lerp(C.Surface, C.Elevated, 0.75f) else C.Surface).clickable(onClick = onClick).hairlineBottom()) {
        if (active) Box(Modifier.width(2.dp).height(58.dp).background(C.Emerald))
        Column(Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t.direction, style = T.mono(11, FontWeight.SemiBold, if (t.buy) C.Emerald else C.Danger))
                KindBadge(assetClass, Modifier.padding(start = 6.dp))
                Text("  ${Fmt.time(t.openedAt, tz)}  ", style = T.mono(11, color = C.TextSecondary))
                Text(com.journal.app.domain.Session.entries.firstOrNull { it.name == t.session }?.short ?: "", style = T.mono(9, color = C.TextMuted), modifier = Modifier.surface(4.dp, C.Canvas).padding(horizontal = 5.dp, vertical = 1.dp))
                if (t.status == "OPEN") Text("  OPEN", style = T.mono(9, color = C.Amber))
                Spacer(Modifier.weight(1f))
                if (live != null) com.journal.app.ui.components.CountUpText(pnl, { Fmt.money(it, true) }, T.mono(12, FontWeight.SemiBold, if (win) C.Emerald else C.Danger))
                else Text(Fmt.money(t.pnl, true), style = T.mono(12, FontWeight.SemiBold, if (win) C.Emerald else C.Danger))
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${Fmt.price(t.entryPrice, dec)} → ", style = T.mono(11, color = C.TextMuted))
                if (livePx != null) com.journal.app.ui.components.CountUpText(livePx, { Fmt.price(it, dec) }, T.mono(11, color = C.Amber))
                else Text(Fmt.price(t.exitPrice, dec), style = T.mono(11, color = C.TextMuted))
                Spacer(Modifier.weight(1f))
                val liveR = if (live != null && livePx != null && t.sl != null && t.sl != t.entryPrice) (livePx - t.entryPrice) / kotlin.math.abs(t.entryPrice - t.sl) * (if (t.buy) 1 else -1) else null
                if (liveR != null) com.journal.app.ui.components.CountUpText(liveR, { Fmt.rr(it) }, T.mono(11, color = if (win) C.Emerald else C.Danger))
                else Text(Fmt.rr(t.rr), style = T.mono(11, color = if (win) C.Emerald else C.Danger))
                if (locked) Icon(Ic.Lock, null, tint = C.TextMuted, modifier = Modifier.padding(start = 6.dp).size(12.dp))
            }
        }
    }
}
