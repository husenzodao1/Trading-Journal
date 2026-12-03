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
import kotlin.math.pow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.drawText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import com.journal.app.i18n.tr

internal data class Row4(val pnl: Double, val rr: Double, val opened: String, val session: String?, val mood: String?, val tags: List<String>, val disc: Int, val pair: String)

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
            var mode by remember { mutableStateOf(0) }
            HeaderWithToggle(tr("Сессияҳои савдо"), mode) { mode = it }
            val groups = Session.entries.map { s -> tr(s.label) to sorted4.filter { it.session == s.name } }
            when (mode) { 1 -> GroupLines(groups, tz); 2 -> GroupDonut(groups); else -> groups.forEach { (l, g) -> BarRow(l, g.map { it.pnl }) } }
        }
        Column(Modifier.fillMaxWidth().surface().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val full = list.filter { it.disc >= 100 }; val broken = list.filter { it.disc < 100 }
            var mode by remember { mutableStateOf(0) }
            HeaderWithToggle(tr("Таъсири интизом"), mode, "${if (list.isEmpty()) 0 else list.sumOf { it.disc } / list.size}%") { mode = it }
            val tags = list.flatMap { r -> r.tags.map { it to r.pnl } }.groupBy({ it.first }, { it.second }).entries.sortedByDescending { it.value.sum() }
            // Charts: discipline groups + every tag as its own line / slice
            val discGroups = listOf(tr("100% риоя") to sorted4.filter { it.disc >= 100 }, tr("Вайронкунӣ") to sorted4.filter { it.disc < 100 }) +
                tags.take(6).map { (tag, _) -> tag to sorted4.filter { tag in it.tags } }
            when (mode) {
                1 -> GroupLines(discGroups, tz)
                2 -> GroupDonut(discGroups)
                else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { DiscBox(tr("100% риоя"), full.map { it.pnl }, Modifier.weight(1f)); DiscBox(tr("Вайронкунӣ"), broken.map { it.pnl }, Modifier.weight(1f)) }
            }
            Text(tr("Беҳтарин тегҳо"), style = T.sans(11, color = C.TextSecondary), modifier = Modifier.padding(top = 4.dp))
            if (tags.isEmpty()) Text(tr("Ҳанӯз маълумот нест"), style = T.sans(11, color = C.TextMuted))
            Collapsible(tags.size) { n -> tags.take(n).forEach { (tag, p) -> BarRow(tag, p, mono = true) } }
        }
        Column(Modifier.fillMaxWidth().surface().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            var mode by remember { mutableStateOf(0) }
            HeaderWithToggle(tr("Ҳолати равонӣ"), mode) { mode = it }
            val moods = sorted4.filter { it.mood != null }.groupBy { it.mood!! }
            if (moods.isEmpty()) Text(tr("Ҳанӯз маълумот нест"), style = T.sans(11, color = C.TextMuted))
            val sorted = moods.entries.sortedByDescending { it.value.sumOf { r -> r.pnl } }
            if (mode == 1) GroupLines(sorted.map { tr(it.key) to it.value }, tz)
            else if (mode == 2) GroupDonut(sorted.map { tr(it.key) to it.value })
            else Collapsible(sorted.size) { n -> sorted.take(n).forEach { (m, rs) -> BarRow(tr(m), rs.map { it.pnl }) } }
        }
        if (offloaded.isNotEmpty()) Text(tr("Омор {n} савдои архивии телефонро низ дар бар мегирад", "n" to offloaded.size), style = T.sans(10, color = C.TextMuted), modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

/** Section title + a tiny switch: list · line chart · donut */
@Composable
private fun HeaderWithToggle(title: String, mode: Int, trailing: String? = null, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = T.sans(12, FontWeight.SemiBold), modifier = Modifier.weight(1f))
        trailing?.let { Text(it, style = T.mono(10, color = C.TextMuted), modifier = Modifier.padding(end = 8.dp)) }
        Row(Modifier.clip(RoundedCornerShape(R2.Pill)).background(C.Canvas).border(1.dp, C.Hairline, RoundedCornerShape(R2.Pill)).padding(2.dp)) {
            listOf(Ic.ListRows, Ic.LineChart, Ic.PieChart).forEachIndexed { v, icon ->
                val on = mode == v
                Box(Modifier.size(26.dp, 20.dp).clip(RoundedCornerShape(4.dp)).background(if (on) C.Elevated else C.Canvas).clickable { onChange(v) }, contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (on) C.Emerald else C.TextMuted, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}

private val PALETTE = listOf(0xFF3ECF8E, 0xFF6E8BFF, 0xFFD4A359, 0xFFE05A5A, 0xFFB07CFF, 0xFF4FC3D9, 0xFFE88AC0, 0xFF9BD45B, 0xFFFF9F5A, 0xFFFFE066, 0xFFC49A6C, 0xFF8FA3BF)
    .map { androidx.compose.ui.graphics.Color(it) }

/** Stable, distinct colours: each label keeps its colour (by name), clashes move to the next free one */
private fun colorsFor(labels: List<String>): List<androidx.compose.ui.graphics.Color> {
    // Green and red are kept for «100% followed» / «Violations»; everything else gets its own hue
    val fixed = mapOf(tr("100% риоя") to 0, tr("Вайронкунӣ") to 3)
    val used = mutableSetOf(0, 3)
    return labels.map { l ->
        fixed[l]?.let { return@map PALETTE[it] }
        var i = Math.floorMod(l.hashCode(), PALETTE.size)
        repeat(PALETTE.size) { if (i in used) i = (i + 1) % PALETTE.size }
        used += i; PALETTE[i]
    }
}

/**
 * Cumulative PnL per group over time. Zero sits in the middle: losing groups bend down, winning ones rise.
 * Smooth curves; groups with the same result fan out side by side like a bow instead of hiding each other.
 * The lines draw themselves from left to right each time the chart opens.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun GroupLines(groups: List<Pair<String, List<Row4>>>, tz: String) {
    val nonEmpty = groups.filter { it.second.isNotEmpty() }.take(PALETTE.size)
    if (nonEmpty.isEmpty()) { Text(tr("Ҳанӯз маълумот нест"), style = T.sans(11, color = C.TextMuted)); return }
    val colors = colorsFor(nonEmpty.map { it.first })
    val first = nonEmpty.minOf { g -> g.second.minOf { Fmt.epoch(it.opened) } }
    val t1 = nonEmpty.maxOf { g -> g.second.maxOf { Fmt.epoch(it.opened) } }.coerceAtLeast(first + 1)
    // Every line leaves zero a little before the first trade (a soft curve, not a vertical jump)
    val t0 = first - ((t1 - first) * 0.06).toLong().coerceAtLeast(3600)
    val series = nonEmpty.map { (_, rs) -> listOf(t0 to 0.0) + rs.runningFold(0.0) { a, r -> a + r.pnl }.drop(1).zip(rs.map { Fmt.epoch(it.opened) }) { v, t -> t to v } }
    val m = series.maxOf { s -> s.maxOf { abs(it.second) } }.takeIf { it > 0 } ?: 1.0
    // Groups ending at (nearly) the same value → fan index around the centre
    val finals = series.map { it.last().second }
    val fan = finals.mapIndexed { i, f -> val same = finals.indices.filter { abs(finals[it] - f) <= m * 0.03 }; same.indexOf(i) - (same.size - 1) / 2f }
    val reveal = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    val tm = androidx.compose.ui.text.rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().height(170.dp)) {
        val padB = 14.dp.toPx(); val h = size.height - padB
        fun x(t: Long) = ((t - t0).toFloat() / (t1 - t0)) * size.width
        fun y(v: Double) = (h / 2f - (v / (m * 1.18)) * (h / 2f)).toFloat()
        // Zero line in the middle + faint ± guides
        drawLine(C.Active, Offset(0f, y(0.0)), Offset(size.width, y(0.0)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        drawLine(C.Elevated, Offset(0f, y(m)), Offset(size.width, y(m)), 1f)
        drawLine(C.Elevated, Offset(0f, y(-m)), Offset(size.width, y(-m)), 1f)
        val lab = T.mono(8, color = C.TextMuted)
        drawText(tm.measure("0", lab), topLeft = Offset(2f, y(0.0) - 11.dp.toPx()))
        drawText(tm.measure(Fmt.money(m, true), lab), topLeft = Offset(2f, y(m) - 11.dp.toPx()))
        drawText(tm.measure(Fmt.money(-m, true), lab), topLeft = Offset(2f, y(-m) + 1.dp.toPx()))
        val d0 = tm.measure(Fmt.dateShort(java.time.Instant.ofEpochSecond(first).toString(), tz), lab)
        val d1 = tm.measure(Fmt.dateShort(java.time.Instant.ofEpochSecond(t1).toString(), tz), lab)
        drawText(d0, topLeft = Offset(0f, h + 2f)); drawText(d1, topLeft = Offset(size.width - d1.size.width, h + 2f))
        clipRect(0f, 0f, size.width * reveal.value, size.height) {
            series.forEachIndexed { i, s ->
                val off = fan[i] * 5.dp.toPx()
                val xEnd = x(s.last().first).coerceAtLeast(1f)
                // Bow: equal lines start together at zero and open up towards their end
                fun pt(k: Int): Offset { val (t, v) = s[k]; val fx = x(t); val bow = off * (fx / xEnd).coerceIn(0f, 1f).toDouble().pow(0.8).toFloat(); return Offset(fx, y(v) + bow) }
                val p = Path()
                for (k in s.indices) {
                    val c = pt(k)
                    if (k == 0) p.moveTo(c.x, c.y) else { val a = pt(k - 1); val mx = (a.x + c.x) / 2f; p.cubicTo(mx, a.y, mx, c.y, c.x, c.y) }
                }
                drawPath(p, colors[i], style = Stroke(1.8.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                drawCircle(colors[i], 3.dp.toPx(), pt(s.size - 1))
            }
        }
    }
    Legend(nonEmpty, colors)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Legend(groups: List<Pair<String, List<Row4>>>, colors: List<androidx.compose.ui.graphics.Color>) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        groups.forEachIndexed { i, (name, rs) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(colors[i]))
                Text("  $name", style = T.sans(11, color = C.TextSecondary))
                Text("  ${Fmt.money(rs.sumOf { it.pnl }, true)}", style = T.mono(10, color = if (rs.sumOf { it.pnl } >= 0) C.Emerald else C.Danger))
            }
        }
    }
}

/**
 * Donut of the results per group (share of |PnL|; trade counts when all results are zero).
 * It opens with a soft circular sweep each time; the legend runs down on the right, dot by dot.
 */
@Composable
internal fun GroupDonut(groups: List<Pair<String, List<Row4>>>) {
    val nonEmpty = groups.filter { it.second.isNotEmpty() }.take(PALETTE.size)
    if (nonEmpty.isEmpty()) { Text(tr("Ҳанӯз маълумот нест"), style = T.sans(11, color = C.TextMuted)); return }
    val colors = colorsFor(nonEmpty.map { it.first })
    val pnls = nonEmpty.map { g -> g.second.sumOf { it.pnl } }
    val weights = pnls.map { abs(it) }.let { w -> if (w.sum() > 0) w else nonEmpty.map { it.second.size.toDouble() } }
    val total = weights.sum().coerceAtLeast(1e-9)
    val sweep = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, androidx.compose.animation.core.tween(1100, easing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f))) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                val stroke = 16.dp.toPx()
                val r = (size.minDimension - stroke) / 2f
                val tl = Offset(center.x - r, center.y - r); val sz = androidx.compose.ui.geometry.Size(r * 2, r * 2)
                drawArc(C.Elevated, 0f, 360f, false, tl, sz, style = Stroke(stroke))
                var start = -90f
                val gap = if (weights.count { it > 0 } > 1) 2f else 0f
                weights.forEachIndexed { i, w ->
                    val full = (w / total * 360f).toFloat()
                    val a = (full - gap).coerceAtLeast(0f) * sweep.value
                    if (a > 0f) drawArc(colors[i], start + gap / 2f, a, false, tl, sz, style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Butt))
                    start += full * sweep.value
                }
            }
            val net = pnls.sum()
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.graphicsLayer { alpha = sweep.value }) {
                Text(Fmt.money(net, true), style = T.mono(12, FontWeight.SemiBold, if (net >= 0) C.Emerald else C.Danger))
                Text("${nonEmpty.sumOf { it.second.size }}", style = T.mono(9, color = C.TextMuted))
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            nonEmpty.forEachIndexed { i, (name, rs) ->
                // Each row fades in after the previous one, following the sweep
                val a = ((sweep.value * (nonEmpty.size + 1)) - i).coerceIn(0f, 1f)
                Row(Modifier.graphicsLayer { alpha = a; translationX = (1f - a) * 12f }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(colors[i]))
                    Text("  $name", style = T.sans(11, color = C.TextSecondary), modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text("${(weights[i] / total * 100).roundToInt()}%", style = T.mono(9, color = C.TextMuted), modifier = Modifier.padding(horizontal = 6.dp))
                    Text(Fmt.money(pnls[i], true), style = T.mono(10, color = if (pnls[i] >= 0) C.Emerald else C.Danger))
                }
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
            KpiCard(tr("Натиҷаи моҳ"), monthPnl, { Fmt.money(it, true) }, if (monthPnl >= 0) C.Emerald else C.Danger, " ", ym, bordered = false)
            KpiCard(tr("Рӯзҳои фаъол"), month.size.toDouble(), { it.toInt().toString() }, C.TextPrimary, " ", ym, bordered = false)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard(tr("Рӯзҳои фоида"), month.values.count { l -> l.sumOf { it.pnl } > 0 }.toDouble(), { it.toInt().toString() }, C.Emerald, " ", ym, bordered = false)
            KpiCard(tr("Беҳтарин рӯз"), (month.values.maxOfOrNull { l -> l.sumOf { it.pnl } } ?: 0.0).coerceAtLeast(0.0), { Fmt.money(it, true) }, C.Emerald, " ", ym, bordered = false)
        }
        Column(Modifier.fillMaxWidth().surface().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row { Fmt.WEEKDAYS_MINI.forEach { Text(it, style = T.sans(10, FontWeight.Medium, C.TextSecondary), modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
            weeks.forEach { w ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    w.forEach { d ->
                        if (d == null) Box(Modifier.weight(1f).height(48.dp))
                        else {
                            val items = month[d]; val pnl = items?.sumOf { it.pnl }; val s = d == sel
                            Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(R2.Ctl)).background(if (s) C.Elevated else C.Canvas).border(1.dp, if (s) C.Emerald else C.Hairline, RoundedCornerShape(R2.Ctl)).clickable { sel = d }) {
                                // Like a calendar icon: the date on top, a fine line under it, the result below
                                Column(Modifier.fillMaxSize().padding(top = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("$d", style = T.mono(10, if (items != null) FontWeight.SemiBold else FontWeight.Normal, if (items != null) C.TextPrimary else C.TextMuted))
                                    Box(Modifier.padding(top = 2.dp).fillMaxWidth(0.62f).height(1.dp).background(if (s) C.Emerald.copy(alpha = 0.5f) else C.Hairline))
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        if (pnl != null) Text((if (pnl >= 0) "+$" else "-$") + abs(pnl).toInt(), style = T.mono(9, FontWeight.SemiBold, if (pnl >= 0) C.Emerald else C.Danger))
                                    }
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
