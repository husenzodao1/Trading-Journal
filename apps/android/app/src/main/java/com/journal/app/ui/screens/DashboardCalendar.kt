package com.journal.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.journal.app.domain.Fmt
import com.journal.app.domain.Session
import com.journal.app.domain.TradeMath
import com.journal.app.ui.AppViewModel
import com.journal.app.ui.components.CountUpText
import com.journal.app.ui.components.Ic
import com.journal.app.ui.components.IconBtn
import com.journal.app.ui.components.KpiCard
import com.journal.app.ui.components.SectionHeader
import com.journal.app.ui.components.ThinBar
import com.journal.app.ui.components.hairlineBottom
import com.journal.app.ui.components.surface
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import com.journal.app.i18n.tr

private data class Row4(val pnl: Double, val rr: Double, val opened: String, val session: String?, val mood: String?, val tags: List<String>, val disc: Int, val pair: String)

/** Экрани 2 — Дашборд */
@Composable
fun DashboardScreen(vm: AppViewModel) {
    val trades by vm.trades.collectAsState()
    val offloaded by vm.offloaded.collectAsState()
    val profile by vm.profile.collectAsState()
    val tz = vm.tz
    val manual = profile?.manualBalance ?: 10000.0
    val all = trades.filter { it.status == "CLOSED" }.map { Row4(it.pnl, it.rr, it.openedAt, it.session, it.mood, it.tags, it.disciplineScore, it.pair) } +
        offloaded.map { Row4(it.pnl, it.rr, it.openedAt, it.session, it.mood, it.tags, it.disciplineScore, it.pair) }
    val list = all.filter { it.pair == vm.activePair }
    val balance = TradeMath.currentBalance(manual, all.map { it.pnl })
    val st = TradeMath.stats(list.map { Triple(it.pnl, it.rr, Fmt.epoch(it.opened)) }, manual)
    val today = Fmt.todayIso(tz)
    val todayPnl = trades.filter { it.status == "CLOSED" && Fmt.dayIso(it.openedAt, tz) == today }.sumOf { it.pnl }
    val limit = profile?.dailyLossLimitPct ?: 3.0
    val todayPct = if (balance - todayPnl > 0) todayPnl / (balance - todayPnl) * 100 else 0.0
    val used = if (todayPnl < 0) (abs(todayPct) / limit).coerceAtMost(1.0) else 0.0
    val guard = if (used >= 1) C.Danger else if (used >= 0.6) C.Amber else C.Emerald

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().surface().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.ShieldAlert, null, tint = guard, modifier = Modifier.size(16.dp))
                Text(tr("  Лимити рӯзона  "), style = T.sans(12, FontWeight.Medium))
                Text(Fmt.money(todayPnl, true), style = T.mono(12, FontWeight.SemiBold, if (todayPnl >= 0) C.Emerald else C.Danger))
                Spacer(Modifier.weight(1f))
                Text("${Fmt.pct(todayPct)} / -${Fmt.pct(limit)}", style = T.mono(11, color = C.TextSecondary))
            }
            ThinBar(used.toFloat(), guard)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard(tr("Фоидаи соф"), st.netPnl, { Fmt.money(it, true) }, if (st.netPnl >= 0) C.Emerald else C.Danger, Fmt.pct(if (manual > 0) st.netPnl / manual * 100 else 0.0), vm.activePair)
            KpiCard("Win Rate", st.winRate, { Fmt.pct(it) }, C.TextPrimary, "${st.wins} / ${st.losses}", vm.activePair)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard("Profit Factor", st.profitFactor, { String.format(java.util.Locale.US, "%.2f", it) }, C.TextPrimary, Fmt.rr(st.avgRR, 2), vm.activePair)
            KpiCard(tr("Макс. просадка"), -st.maxDrawdown, { Fmt.money(it) }, C.Danger, Fmt.pct(st.maxDrawdownPct), vm.activePair)
        }
        Column(Modifier.fillMaxWidth().surface().padding(16.dp)) {
            SectionHeader(tr("Рушди капитал"), vm.activePair)
            EquityCurve(list.sortedBy { Fmt.epoch(it.opened) }, manual, tz)
        }
        val sorted4 = list.sortedBy { Fmt.epoch(it.opened) }
        Column(Modifier.fillMaxWidth().surface().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            var chart by remember { mutableStateOf(false) }
            HeaderWithToggle(tr("Сессияҳои савдо"), chart) { chart = it }
            val groups = Session.entries.map { s -> tr(s.label) to sorted4.filter { it.session == s.name } }
            if (chart) GroupLines(groups, tz) else groups.forEach { (l, g) -> BarRow(l, g.map { it.pnl }) }
        }
        Column(Modifier.fillMaxWidth().surface().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val full = list.filter { it.disc >= 100 }; val broken = list.filter { it.disc < 100 }
            var chart by remember { mutableStateOf(false) }
            HeaderWithToggle(tr("Таъсири интизом"), chart, "${if (list.isEmpty()) 0 else list.sumOf { it.disc } / list.size}%") { chart = it }
            if (chart) GroupLines(listOf(tr("100% риоя") to sorted4.filter { it.disc >= 100 }, tr("Вайронкунӣ") to sorted4.filter { it.disc < 100 }), tz)
            else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { DiscBox(tr("100% риоя"), full.map { it.pnl }, Modifier.weight(1f)); DiscBox(tr("Вайронкунӣ"), broken.map { it.pnl }, Modifier.weight(1f)) }
            Text(tr("Беҳтарин тегҳо"), style = T.sans(11, color = C.TextSecondary), modifier = Modifier.padding(top = 4.dp))
            val tags = list.flatMap { r -> r.tags.map { it to r.pnl } }.groupBy({ it.first }, { it.second }).entries.sortedByDescending { it.value.sum() }
            if (tags.isEmpty()) Text(tr("Ҳанӯз маълумот нест"), style = T.sans(11, color = C.TextMuted))
            Collapsible(tags.size) { n -> tags.take(n).forEach { (tag, p) -> BarRow(tag, p, mono = true) } }
        }
        Column(Modifier.fillMaxWidth().surface().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            var chart by remember { mutableStateOf(false) }
            HeaderWithToggle(tr("Ҳолати равонӣ"), chart) { chart = it }
            val moods = sorted4.filter { it.mood != null }.groupBy { it.mood!! }
            if (moods.isEmpty()) Text(tr("Ҳанӯз маълумот нест"), style = T.sans(11, color = C.TextMuted))
            val sorted = moods.entries.sortedByDescending { it.value.sumOf { r -> r.pnl } }
            if (chart) GroupLines(sorted.map { tr(it.key) to it.value }, tz)
            else Collapsible(sorted.size) { n -> sorted.take(n).forEach { (m, rs) -> BarRow(tr(m), rs.map { it.pnl }) } }
        }
        if (offloaded.isNotEmpty()) Text(tr("Омор {n} савдои архивии телефонро низ дар бар мегирад", "n" to offloaded.size), style = T.sans(10, color = C.TextMuted), modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

/** Section title + a tiny list/chart switch */
@Composable
private fun HeaderWithToggle(title: String, chart: Boolean, trailing: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = T.sans(12, FontWeight.SemiBold), modifier = Modifier.weight(1f))
        trailing?.let { Text(it, style = T.mono(10, color = C.TextMuted), modifier = Modifier.padding(end = 8.dp)) }
        Row(Modifier.clip(RoundedCornerShape(R2.Pill)).background(C.Canvas).border(1.dp, C.Hairline, RoundedCornerShape(R2.Pill)).padding(2.dp)) {
            listOf(false to Ic.ListRows, true to Ic.LineChart).forEach { (v, icon) ->
                val on = chart == v
                Box(Modifier.size(26.dp, 20.dp).clip(RoundedCornerShape(4.dp)).background(if (on) C.Elevated else C.Canvas).clickable { onChange(v) }, contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (on) C.Emerald else C.TextMuted, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}

private val LINE_COLORS = listOf(C.Emerald, androidx.compose.ui.graphics.Color(0xFF6E8BFF), C.Amber, C.Danger, androidx.compose.ui.graphics.Color(0xFFB07CFF), androidx.compose.ui.graphics.Color(0xFF4FC3D9), androidx.compose.ui.graphics.Color(0xFFE88AC0), androidx.compose.ui.graphics.Color(0xFF9AA0AB))

/** Cumulative PnL per group over time — one coloured line each, legend dots underneath */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun GroupLines(groups: List<Pair<String, List<Row4>>>, tz: String) {
    val nonEmpty = groups.filter { it.second.isNotEmpty() }.take(LINE_COLORS.size)
    if (nonEmpty.isEmpty()) { Text(tr("Ҳанӯз маълумот нест"), style = T.sans(11, color = C.TextMuted)); return }
    val t0 = nonEmpty.minOf { g -> g.second.minOf { Fmt.epoch(it.opened) } }
    val t1 = nonEmpty.maxOf { g -> g.second.maxOf { Fmt.epoch(it.opened) } }.coerceAtLeast(t0 + 1)
    val series = nonEmpty.map { (_, rs) -> listOf(t0 to 0.0) + rs.runningFold(0.0) { a, r -> a + r.pnl }.drop(1).zip(rs.map { Fmt.epoch(it.opened) }) { v, t -> t to v } }
    val lo = minOf(0.0, series.minOf { s -> s.minOf { it.second } }); val hi = maxOf(0.0, series.maxOf { s -> s.maxOf { it.second } })
    val span = (hi - lo).takeIf { it > 0 } ?: 1.0
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        fun x(t: Long) = ((t - t0).toFloat() / (t1 - t0)) * size.width
        fun y(v: Double) = (size.height * (1 - (v - lo + span * 0.08) / (span * 1.16))).toFloat()
        drawLine(C.Active, Offset(0f, y(0.0)), Offset(size.width, y(0.0)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        series.forEachIndexed { i, s ->
            val p = Path(); s.forEachIndexed { k, (t, v) -> if (k == 0) p.moveTo(x(t), y(v)) else { p.lineTo(x(t), y(s[k - 1].second)); p.lineTo(x(t), y(v)) } }
            drawPath(p, LINE_COLORS[i], style = Stroke(1.6.dp.toPx()))
            s.lastOrNull()?.let { (t, v) -> drawCircle(LINE_COLORS[i], 3.dp.toPx(), Offset(x(t), y(v))) }
        }
    }
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        nonEmpty.forEachIndexed { i, (name, rs) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(LINE_COLORS[i]))
                Text("  $name", style = T.sans(11, color = C.TextSecondary))
                Text("  ${Fmt.money(rs.sumOf { it.pnl }, true)}", style = T.mono(10, color = if (rs.sumOf { it.pnl } >= 0) C.Emerald else C.Danger))
            }
        }
    }
}

@Composable
private fun BarRow(label: String, pnls: List<Double>, mono: Boolean = false) {
    val pnl = pnls.sum(); val wr = if (pnls.isEmpty()) 0.0 else pnls.count { it > 0 } * 100.0 / pnls.size
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = if (mono) T.mono(11) else T.sans(12)); Text("  ${pnls.size}", style = T.mono(10, color = C.TextMuted))
            Spacer(Modifier.weight(1f))
            Text("${wr.toInt()}%  ", style = T.mono(11, color = C.TextSecondary)); Text(Fmt.money(pnl, true), style = T.mono(11, color = if (pnl >= 0) C.Emerald else C.Danger))
        }
        ThinBar((wr / 100).toFloat().coerceAtLeast(0.02f), if (pnl >= 0) C.Emerald else C.Danger)
    }
}

@Composable
private fun DiscBox(label: String, pnls: List<Double>, modifier: Modifier) {
    val pnl = pnls.sum(); val wr = if (pnls.isEmpty()) 0 else pnls.count { it > 0 } * 100 / pnls.size
    Column(modifier.surface(R2.Ctl, C.Canvas).padding(12.dp)) {
        Text(label, style = T.sans(10, color = C.TextSecondary))
        Text(Fmt.money(pnl, true), style = T.mono(14, FontWeight.SemiBold, if (pnl >= 0) C.Emerald else C.Danger), modifier = Modifier.padding(top = 4.dp))
        Text("$wr% WR  ${pnls.size}", style = T.mono(10, color = C.TextMuted))
    }
}

/** Агар зиёда аз 6 сатр бошад — боқимонда пинҳон; тирчаи хурд дар маркази поён кушода/пӯшида мекунад */
@Composable
private fun Collapsible(count: Int, limit: Int = 6, content: @Composable (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        content(if (open) count else minOf(count, limit))
        if (count > limit) {
            val rot by animateFloatAsState(if (open) 180f else 0f, label = "chev")
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.clip(RoundedCornerShape(R2.Pill)).clickable { open = !open }.padding(horizontal = 14.dp, vertical = 2.dp)) {
                    Icon(Ic.ChevronDown, if (open) tr("Пӯшидан") else tr("Ҳама"), tint = C.TextSecondary, modifier = Modifier.size(16.dp).rotate(rot))
                }
            }
        }
    }
}

/**
 * Рушди капитал: ламс дар ҳар нуқтаи хат — рӯз, соат ва фоида/зарари ҳамон савдо;
 * кашидани ангушт дар хат қиматҳоро пайваста иваз мекунад.
 */
@Composable
private fun EquityCurve(rows: List<Row4>, start: Double, tz: String) {
    if (rows.isEmpty()) { Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { Text(tr("Ҳанӯз савдои басташуда нест"), style = T.sans(12, color = C.TextMuted)) }; return }
    val pts = rows.map { it.pnl }.runningFold(start) { a, b -> a + b }
    val lo = pts.min(); val hi = pts.max(); val span = (hi - lo).takeIf { it > 0 } ?: 1.0
    var sel by remember(rows.size) { mutableStateOf<Int?>(null) }
    val line = if (pts.last() >= start) C.Emerald else C.Danger
    Column {
        // Нишондиҳандаи нуқтаи интихобшуда (ё охирин)
        val k = sel
        Row(Modifier.fillMaxWidth().height(34.dp).padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (k == null || k == 0) {
                Text(if (k == 0) tr("Баланси аввалия") else tr("Ламс кунед ё ангуштро кашед"), style = T.sans(11, color = C.TextMuted), modifier = Modifier.weight(1f))
                if (k == 0) Text(Fmt.money(start), style = T.mono(12, FontWeight.SemiBold))
            } else {
                val r = rows[k - 1]
                Column(Modifier.weight(1f)) {
                    Text("${Fmt.dateShort(r.opened, tz)} · ${Fmt.time(r.opened, tz)}", style = T.mono(11, color = C.TextSecondary))
                    Text(r.pair, style = T.mono(9, color = C.TextMuted))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(Fmt.money(r.pnl, true), style = T.mono(13, FontWeight.SemiBold, if (r.pnl >= 0) C.Emerald else C.Danger))
                    Text(Fmt.money(pts[k]), style = T.mono(9, color = C.TextMuted))
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(200.dp)) {
            Canvas(Modifier.weight(1f).fillMaxSize().pointerInput(pts.size) {
                fun idx(x: Float) = ((x / size.width) * (pts.size - 1)).roundToInt().coerceIn(0, pts.size - 1)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    sel = idx(down.position.x)
                    var dx = 0f; var dy = 0f; var dragging = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        val d = ch.positionChange(); dx += d.x; dy += d.y
                        // Ҳаракати амудӣ → ба scroll-и саҳифа мегузорем
                        if (!dragging && abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx)) break
                        if (abs(dx) > 2f) dragging = true
                        if (dragging) { ch.consume(); sel = idx(ch.position.x) }
                    }
                }
            }) {
                fun y(v: Double) = (size.height * (1 - (v - lo + span * 0.06) / (span * 1.12))).toFloat()
                fun x(i: Int) = if (pts.size == 1) size.width / 2 else i / (pts.size - 1f) * size.width
                listOf(hi, (hi + lo) / 2, lo).forEach { drawLine(C.Elevated, Offset(0f, y(it)), Offset(size.width, y(it)), 1f) }
                drawLine(C.Active, Offset(0f, y(start)), Offset(size.width, y(start)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                val p = Path()
                pts.forEachIndexed { i, v -> if (i == 0) p.moveTo(x(i), y(v)) else p.lineTo(x(i), y(v)) }
                drawPath(p, line, style = Stroke(1.75.dp.toPx()))
                sel?.let { i ->
                    val px = x(i); val py = y(pts[i])
                    drawLine(C.TextMuted, Offset(px, 0f), Offset(px, size.height), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
                    drawCircle(C.Canvas, 5.dp.toPx(), Offset(px, py))
                    drawCircle(if (i == 0 || rows[i - 1].pnl >= 0) C.Emerald else C.Danger, 3.5.dp.toPx(), Offset(px, py))
                }
            }
            Column(Modifier.width(56.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
                listOf(hi, (hi + lo) / 2, lo).forEach { Text(Fmt.money(it).replace(".00", ""), style = T.mono(9, color = C.TextMuted)) }
            }
        }
    }
}

/** Экрани 3 — Тақвим (7 сутун + тафсилоти рӯз ва ҳафта) */
@Composable
fun CalendarScreen(vm: AppViewModel) {
    val trades by vm.trades.collectAsState()
    val tz = vm.tz
    val now = LocalDate.now(Fmt.zone(tz))
    var ym by remember { mutableStateOf(YearMonth.from(now)) }
    var sel by remember { mutableStateOf(now.dayOfMonth) }
    val month = trades.filter { it.pair == vm.activePair }.groupBy { Fmt.zdt(it.openedAt, tz).toLocalDate() }.filterKeys { YearMonth.from(it) == ym }.mapKeys { it.key.dayOfMonth }
    val monthPnl = month.values.sumOf { l -> l.sumOf { it.pnl } }
    val offset = ym.atDay(1).dayOfWeek.value - 1
    val cells = List(offset) { null } + (1..ym.lengthOfMonth()).toList() + List((7 - (offset + ym.lengthOfMonth()) % 7) % 7) { null }
    val weeks = cells.chunked(7)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Ic.ChevronLeft, tr("Моҳи пешина"), size = 16.dp) { ym = ym.minusMonths(1) }
            Text("${Fmt.MONTHS[ym.monthValue - 1]} ${ym.year}", style = T.sans(16, FontWeight.SemiBold), modifier = Modifier.width(130.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            IconBtn(Ic.ChevronRight, tr("Моҳи оянда"), size = 16.dp) { ym = ym.plusMonths(1) }
            Spacer(Modifier.weight(1f))
            // Pair without a box; the list holds only pairs that have trades
            val pairs = (trades.map { it.pair }.distinct().sorted() + vm.activePair).distinct()
            com.journal.app.ui.components.InAppSelect(vm.activePair, pairs.map { it to it }, { p -> vm.instrument(p)?.let { vm.setPair(it) } }, textColor = C.TextPrimary, bare = true, alignEnd = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard(tr("Натиҷаи моҳ"), monthPnl, { Fmt.money(it, true) }, if (monthPnl >= 0) C.Emerald else C.Danger, " ", ym)
            KpiCard(tr("Рӯзҳои фаъол"), month.size.toDouble(), { it.toInt().toString() }, C.TextPrimary, " ", ym)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard(tr("Рӯзҳои фоида"), month.values.count { l -> l.sumOf { it.pnl } > 0 }.toDouble(), { it.toInt().toString() }, C.Emerald, " ", ym)
            KpiCard(tr("Беҳтарин рӯз"), (month.values.maxOfOrNull { l -> l.sumOf { it.pnl } } ?: 0.0).coerceAtLeast(0.0), { Fmt.money(it, true) }, C.Emerald, " ", ym)
        }
        Column(Modifier.fillMaxWidth().surface().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row { Fmt.WEEKDAYS_MINI.forEach { Text(it, style = T.sans(10, FontWeight.Medium, C.TextSecondary), modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
            weeks.forEach { w ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    w.forEach { d ->
                        if (d == null) Box(Modifier.weight(1f).height(48.dp))
                        else {
                            val items = month[d]; val pnl = items?.sumOf { it.pnl }; val s = d == sel
                            Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(R2.Ctl)).background(if (s) C.Elevated else C.Canvas).border(1.dp, if (s) C.Emerald else C.Hairline, RoundedCornerShape(R2.Ctl)).clickable { sel = d }) {
                                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("$d", style = T.mono(11, if (items != null) FontWeight.Medium else FontWeight.Normal, if (items != null) C.TextPrimary else C.TextMuted))
                                    if (pnl != null) Text((if (pnl >= 0) "+$" else "-$") + abs(pnl).toInt(), style = T.mono(9, FontWeight.SemiBold, if (pnl >= 0) C.Emerald else C.Danger))
                                }
                                if (pnl != null) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(if (pnl >= 0) C.Emerald else C.Danger))
                            }
                        }
                    }
                }
            }
        }
        val dayItems = month[sel].orEmpty().sortedBy { it.openedAt }
        val weekPnl = weeks.firstOrNull { sel in it }?.sumOf { d -> d?.let { month[it]?.sumOf { t -> t.pnl } } ?: 0.0 } ?: 0.0
        Column(Modifier.fillMaxWidth().surface().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().hairlineBottom().padding(bottom = 10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("$sel ${Fmt.MONTHS_SHORT[ym.monthValue - 1]} ${ym.year}", style = T.mono(12, FontWeight.SemiBold))
                    Text(if (dayItems.isEmpty()) tr("Тафсилоти рӯз") else "${Fmt.rr(dayItems.sumOf { it.rr })}  ${Fmt.money(dayItems.sumOf { it.pnl }, true)}", style = T.mono(10, color = C.TextSecondary))
                }
                Column(horizontalAlignment = Alignment.End) { Text(tr("Ҳафта"), style = T.mono(10, color = C.TextMuted)); Text(Fmt.money(weekPnl, true), style = T.mono(12, FontWeight.SemiBold, if (weekPnl >= 0) C.Emerald else C.Danger)) }
            }
            if (dayItems.isEmpty()) Text(tr("Дар ин рӯз савдо сабт нашудааст"), style = T.sans(12, color = C.TextMuted), modifier = Modifier.align(Alignment.CenterHorizontally).padding(8.dp))
            dayItems.forEach { t ->
                Row(Modifier.fillMaxWidth().surface(R2.Ctl, C.Canvas).clickable { vm.select(t.id) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t.direction, style = T.mono(11, FontWeight.SemiBold, if (t.buy) C.Emerald else C.Danger))
                    Text("  ${Fmt.time(t.openedAt, tz)}  ", style = T.mono(11, color = C.TextSecondary))
                    Text(t.mood ?: "", style = T.sans(11, color = C.TextSecondary), modifier = Modifier.weight(1f))
                    Text(Fmt.money(t.pnl, true), style = T.mono(12, FontWeight.SemiBold, if (t.pnl >= 0) C.Emerald else C.Danger))
                }
            }
        }
    }
}
