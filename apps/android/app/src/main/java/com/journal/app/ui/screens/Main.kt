package com.journal.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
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
import com.journal.app.data.repo.AuthState
import com.journal.app.domain.Fmt
import com.journal.app.ui.AppViewModel
import com.journal.app.ui.Screen
import com.journal.app.ui.components.Chip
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
    val auth by vm.authState.collectAsState()
    // Бе эффекти «stretch» — дизайни ҳамвор ва ишораҳои drawer аз рахҳои уфуқӣ
    CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
        Box(Modifier.fillMaxSize().background(C.Canvas)) {
            when (auth) {
                AuthState.Loading -> Loading()
                AuthState.SignedOut -> AuthScreen(vm)
                AuthState.SignedIn -> {
                    LaunchedEffect(Unit) { vm.bootstrap() }
                    if (!vm.loaded) Loading() else Shell(vm)
                }
            }
            ToastHost(vm.toast) { vm.clearToast() }
        }
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C.TextMuted, strokeWidth = 1.5.dp, modifier = Modifier.size(20.dp)) }

@Composable
private fun Shell(vm: AppViewModel) {
    var lastAiBack by remember { mutableLongStateOf(0L) }
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    // Стеки «Бозгашт»: Lightbox → Модалҳо/Popover → Drawer → Чарти пурраэкран → Таби пешина; дар AI — 2 бор дар 2с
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
            vm.screen == Screen.Ai -> {
                val now = System.currentTimeMillis()
                if (now - lastAiBack < 2000) { lastAiBack = 0; vm.exitAi() } else { lastAiBack = now; vm.showToast("Барои баромадан бори дигар пахш кунед") }
            }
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
                when (vm.screen) {
                    Screen.Journal -> JournalScreen(vm)
                    Screen.Dashboard -> DashboardScreen(vm)
                    Screen.Calendar -> CalendarScreen(vm)
                    Screen.Ai -> Unit
                }
            }
        }
        if (!vm.chartFullscreen) BottomNav(vm)
    }
    if (vm.newTradeOpen) NewTradeDialog(vm)
    if (vm.settingsOpen) SettingsDialog(vm)
    vm.lightbox?.let { src ->
        Box(Modifier.fillMaxSize().background(C.Canvas.copy(alpha = 0.95f)).tap { vm.lightbox = null }.padding(16.dp), contentAlignment = Alignment.Center) {
            AsyncImage(model = src, contentDescription = "Скриншот", modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(R2.Card)))
        }
    }
}

@Composable
private fun Header(vm: AppViewModel) {
    Row(Modifier.fillMaxWidth().height(48.dp).background(C.Surface).hairlineBottom().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(4.dp).tap { vm.drawerOpen = !vm.drawerOpen }) { SidebarIcon(vm.drawerOpen) }
        Spacer(Modifier.width(10.dp))
        InstrumentSelector(vm)
        Spacer(Modifier.weight(1f))
        IconBtn(Ic.Settings, "Танзимот") { vm.settingsOpen = true }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(R2.Ctl)).background(C.Emerald).clickable { vm.newTradeOpen = true }, contentAlignment = Alignment.Center) {
            Icon(Ic.PlusBold, "Сабти нав", tint = C.Canvas, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun BottomNav(vm: AppViewModel) {
    val items = listOf(Screen.Journal to Ic.CandlestickChart, Screen.Dashboard to Ic.BarChart2, Screen.Calendar to Ic.Calendar, Screen.Ai to Ic.Sparkles)
    val labels = mapOf(Screen.Journal to "График", Screen.Dashboard to "Дашборд", Screen.Calendar to "Тақвим", Screen.Ai to "AI")
    BoxWithConstraints(Modifier.fillMaxWidth().background(C.Canvas).windowInsetsPadding(WindowInsets.navigationBars)) {
        val cell = maxWidth / 4
        val x by animateDpAsState(cell * items.indexOfFirst { it.first == vm.screen }.coerceAtLeast(0), spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), label = "nav")
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.Hairline))
        Row(Modifier.fillMaxWidth().height(56.dp)) {
            items.forEach { (s, icon) ->
                Box(Modifier.weight(1f).fillMaxSize().tap { vm.go(s) }, contentAlignment = Alignment.Center) {
                    Icon(icon, labels[s], tint = if (vm.screen == s) C.Emerald else C.NavIdle, modifier = Modifier.size(21.dp))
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
                Field(q, { q = it }, Modifier.weight(1f), placeholder = "Ҷустуҷӯ...", mono = false, number = false)
                Box { IconBtn(Ic.Sliders, "Филтр", size = 16.dp) { filters = !filters }
                    if (result != "all" || side != "all" || scope != "all") Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(6.dp).clip(RoundedCornerShape(3.dp)).background(C.Emerald)) }
            }
            if (filters) Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterRow("Натиҷа", listOf("all" to "Ҳама", "win" to "Фоида", "loss" to "Минус"), result) { result = it }
                FilterRow("Самт", listOf("all" to "Ҳама", "BUY" to "BUY", "SELL" to "SELL"), side) { side = it }
                FilterRow("Майдон", listOf("all" to "Ҳама", "note" to "Заметка", "psych" to "Ҳолат", "tag" to "Тег"), scope) { scope = it }
            }
        }
        if (list.isEmpty() && arch.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Ic.Inbox, null, tint = C.TextMuted, modifier = Modifier.size(24.dp))
                Text(if (q.isNotBlank()) "Сабт ёфт нашуд" else "Барои ${vm.activePair} сабт нест", style = T.sans(12, color = C.TextSecondary))
                Text("+ Сабти аввал", style = T.sans(11, color = C.Emerald), modifier = Modifier.surface(R2.Ctl, C.Canvas).clickable { vm.drawerOpen = false; vm.newTradeOpen = true }.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        } else LazyColumn(Modifier.fillMaxSize()) {
            groups.forEach { (day, items) ->
                item(key = "h$day") { DateHeader(Fmt.dateHeader(items.first().openedAt, tz), day == today) }
                items(items, key = { it.id }) { t -> TradeRow(t, t.id == vm.selectedId, dec, tz, !vm.isEditable(t)) { vm.select(t.id) } }
            }
            if (arch.isNotEmpty()) {
                item(key = "arch") {
                    Row(Modifier.fillMaxWidth().background(C.Canvas).hairlineBottom().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ic.Smartphone, null, tint = C.TextMuted, modifier = Modifier.size(12.dp)); Text("  АРХИВ ДАР ТЕЛЕФОН", style = T.mono(10, color = C.TextMuted))
                    }
                }
                items(arch, key = { "a" + it.id }) { a -> vm.archivedTrade(a.id)?.let { t -> TradeRow(t, t.id == vm.selectedId, dec, tz, true) { vm.select(t.id) } } }
            }
        }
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
        if (today) Text("Имрӯз", style = T.sans(10, FontWeight.Medium, C.Emerald))
    }
}

@Composable
private fun TradeRow(t: TradeDto, active: Boolean, dec: Int, tz: String, locked: Boolean, onClick: () -> Unit) {
    val win = t.pnl >= 0
    Box(Modifier.fillMaxWidth().background(if (active) C.Elevated.copy(alpha = 0.75f) else C.Surface).clickable(onClick = onClick).hairlineBottom()) {
        if (active) Box(Modifier.width(2.dp).height(58.dp).background(C.Emerald))
        Column(Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t.direction, style = T.mono(11, FontWeight.SemiBold, if (t.buy) C.Emerald else C.Danger))
                Text("  ${Fmt.time(t.openedAt, tz)}  ", style = T.mono(11, color = C.TextSecondary))
                Text(com.journal.app.domain.Session.entries.firstOrNull { it.name == t.session }?.short ?: "", style = T.mono(9, color = C.TextMuted), modifier = Modifier.surface(4.dp, C.Canvas).padding(horizontal = 5.dp, vertical = 1.dp))
                if (t.status == "OPEN") Text("  OPEN", style = T.mono(9, color = C.Amber))
                Spacer(Modifier.weight(1f))
                Text(Fmt.money(t.pnl, true), style = T.mono(12, FontWeight.SemiBold, if (win) C.Emerald else C.Danger))
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${Fmt.price(t.entryPrice, dec)} → ${Fmt.price(t.exitPrice, dec)}", style = T.mono(11, color = C.TextMuted))
                Spacer(Modifier.weight(1f))
                Text(Fmt.rr(t.rr), style = T.mono(11, color = if (win) C.Emerald else C.Danger))
                if (locked) Icon(Ic.Lock, null, tint = C.TextMuted, modifier = Modifier.padding(start = 6.dp).size(12.dp))
            }
        }
    }
}

@Composable
fun AuthScreen(vm: AppViewModel) {
    var email by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var signUp by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).imePadding().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().surface().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (signUp) "Бақайдгирӣ" else "Воридшавӣ", style = T.sans(16, FontWeight.SemiBold))
            Text("Журнали савдо ва таҳлилгари AI", style = T.sans(12, color = C.TextSecondary))
            Column { Label("Почтаи электронӣ"); Field(email, { email = it.trim() }, Modifier.fillMaxWidth(), mono = false, number = false) }
            Column { Label("Рамз"); Field(pw, { pw = it }, Modifier.fillMaxWidth(), mono = false, number = false, password = true) }
            msg?.let { Text(it.first, style = T.sans(12, color = if (it.second) C.Danger else C.Emerald)) }
            PrimaryButton(if (busy) "…" else if (signUp) "Сабт шудан" else "Ворид шудан", Modifier.fillMaxWidth(), enabled = !busy) {
                if (pw.length < 8) { msg = "Рамз бояд ҳадди ақал 8 аломат бошад" to true; return@PrimaryButton }
                busy = true; msg = null
                scope.launch {
                    try { if (signUp) { vm.auth.signUp(email, pw); msg = "Ба почтаи худ пайванди тасдиқро фиристодем" to false } else vm.auth.signIn(email, pw) }
                    catch (e: Exception) { msg = vm.auth.message(e) to true }
                    busy = false
                }
            }
            Text(if (signUp) "Ҳисоб доред? Воридшавӣ" else "Ҳисоб надоред? Бақайдгирӣ", style = T.sans(12, color = C.TextSecondary), modifier = Modifier.align(Alignment.CenterHorizontally).tap { signUp = !signUp; msg = null })
        }
    }
}
