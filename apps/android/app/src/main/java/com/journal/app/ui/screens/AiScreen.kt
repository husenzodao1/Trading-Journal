package com.journal.app.ui.screens

import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journal.app.data.remote.ConversationDto
import com.journal.app.data.remote.UiBlock
import com.journal.app.domain.Fmt
import com.journal.app.i18n.tr
import com.journal.app.ui.AiMsg
import com.journal.app.ui.AppViewModel
import com.journal.app.ui.Delivery
import com.journal.app.ui.chart.CandleCanvas
import com.journal.app.ui.chart.ChartTrade
import com.journal.app.ui.components.Ic
import com.journal.app.ui.components.IconBtn
import com.journal.app.ui.components.Markdown
import com.journal.app.ui.components.PhysicsDrawer
import com.journal.app.ui.components.PulseDot
import com.journal.app.ui.components.SidebarIcon
import com.journal.app.ui.components.Spinner
import com.journal.app.ui.components.ThinBar
import com.journal.app.ui.components.hairlineBottom
import com.journal.app.ui.components.surface
import com.journal.app.ui.components.tap
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Экрани 4 — AI-таҳлилгари пурраэкран. Ҳолат дар vm.ai нигоҳ дошта мешавад (то бастани барнома). */
@Composable
fun AiScreen(vm: AppViewModel) {
    val ai = vm.ai
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var input by rememberSaveable { mutableStateOf("") }
    var image by remember { mutableStateOf<String?>(null) }
    var attaching by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    val list = rememberLazyListState()

    LaunchedEffect(Unit) { ai.loadConvs(); ai.active?.let { if (!ai.streaming) ai.open(it) } }
    // Ҳангоми кушода будани таърих — навсозии даврии нуқтаҳои ҳолат
    DisposableEffect(vm.aiDrawerOpen) { ai.watchConvs(vm.aiDrawerOpen); onDispose { ai.watchConvs(false) } }
    val last = ai.msgs.lastOrNull()
    LaunchedEffect(ai.msgs.size, last?.content?.length, last?.blocks?.size) { if (ai.msgs.isNotEmpty()) list.animateScrollToItem(ai.msgs.size - 1) }

    fun send() {
        val text = input.trim()
        if ((text.isEmpty() && image == null) || ai.streaming) return
        ai.send(text, image); input = ""; image = null
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            attaching = true
            runCatching { compressImage(ctx, uri) }.getOrNull()?.let { image = "data:image/webp;base64," + Base64.encodeToString(it, Base64.NO_WRAP) }
            attaching = false
        }
    }

    PhysicsDrawer(open = vm.aiDrawerOpen, onOpenChange = { vm.aiDrawerOpen = it }, enabled = vm.lightbox == null, drawer = {
        HistoryDrawer(vm, q, { q = it }) { id -> ai.open(id); vm.aiDrawerOpen = false }
    }) {
        Column(Modifier.fillMaxSize().background(C.Canvas).imePadding()) {
            Row(Modifier.fillMaxWidth().height(48.dp).hairlineBottom().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(4.dp).tap { vm.aiDrawerOpen = !vm.aiDrawerOpen }) { SidebarIcon(vm.aiDrawerOpen) }
                Text(if (ai.msgs.isEmpty()) "" else ai.convs.firstOrNull { it.id == ai.active }?.title.orEmpty(), style = T.sans(12, FontWeight.Medium, C.TextSecondary), modifier = Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, textAlign = TextAlign.Center)
                IconBtn(Ic.SquarePen, tr("Чати нав")) { ai.newChat(); input = ""; image = null }
            }
            when {
                ai.loadingConv && ai.msgs.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Spinner(20.dp) }
                ai.msgs.isEmpty() -> Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Ic.Sparkles, null, tint = C.Emerald, modifier = Modifier.size(28.dp))
                    Text(tr("Хуш омадед. Таҳлили савдоро оғоз кунед."), style = T.sans(15, FontWeight.Medium), modifier = Modifier.padding(vertical = 18.dp), textAlign = TextAlign.Center)
                }
                else -> LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    itemsIndexed(ai.msgs) { _, m -> if (m.role == "user") UserBubble(m, vm) else AssistantMsg(m, vm) }
                }
            }
            // Воридот дар як сатр: «+» · матн · фиристодан/қатъ
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                if (image != null || attaching) Box(Modifier.padding(bottom = 8.dp, top = 6.dp)) {
                    if (attaching) Box(Modifier.size(48.dp).surface(R2.Ctl), contentAlignment = Alignment.Center) { Spinner(16.dp) }
                    image?.let {
                        coil3.compose.AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(R2.Ctl)).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)))
                        Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(18.dp).clip(CircleShape).background(C.Elevated).border(1.dp, C.Hairline, CircleShape).tap { image = null }, contentAlignment = Alignment.Center) {
                            Icon(Ic.X, tr("Нест"), tint = C.TextSecondary, modifier = Modifier.size(10.dp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(C.Surface).border(1.dp, C.Hairline, RoundedCornerShape(22.dp)).padding(5.dp), verticalAlignment = Alignment.Bottom) {
                    Box(Modifier.size(32.dp).clip(CircleShape).clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, contentAlignment = Alignment.Center) {
                        Icon(Ic.Plus, tr("Иловаи файл"), tint = C.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    Box(Modifier.weight(1f).heightIn(min = 32.dp, max = 132.dp).padding(horizontal = 6.dp, vertical = 6.dp), contentAlignment = Alignment.CenterStart) {
                        if (input.isEmpty()) Text(tr("Савол ё таҳлил..."), style = T.sans(14, color = C.TextMuted))
                        BasicTextField(input, { input = it.take(8000) }, textStyle = T.sans(14), cursorBrush = SolidColor(C.Emerald), modifier = Modifier.fillMaxWidth())
                    }
                    val canSend = ai.streaming || input.isNotBlank() || image != null
                    Box(Modifier.size(32.dp).clip(CircleShape).background(if (canSend) C.Emerald else C.Elevated).clickable(enabled = canSend) { if (ai.streaming) ai.stop() else send() }, contentAlignment = Alignment.Center) {
                        Icon(if (ai.streaming) Ic.Stop else Ic.ArrowUp, if (ai.streaming) tr("Бас") else tr("Фиристодан"), tint = if (canSend) C.Canvas else C.TextMuted, modifier = Modifier.size(if (ai.streaming) 12.dp else 16.dp))
                    }
                }
            }
        }
    }
}

/** Таърихи чатҳо: гурӯҳбандӣ аз рӯи сана, swipe-и рост барои нест кардан, ҷустуҷӯ дар поён */
@Composable
private fun HistoryDrawer(vm: AppViewModel, q: String, onQ: (String) -> Unit, onOpen: (String) -> Unit) {
    val ai = vm.ai
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().height(48.dp).hairlineBottom().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Таърихи чатҳо"), style = T.sans(13, FontWeight.SemiBold), modifier = Modifier.weight(1f))
        }
        val f = ai.convs.filter { q.isBlank() || it.title.contains(q, true) }.groupBy { Fmt.dayIso(it.updatedAt, vm.tz) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            if (f.isEmpty()) item { Text(tr("Чат ёфт нашуд"), style = T.sans(12, color = C.TextMuted), modifier = Modifier.padding(24.dp)) }
            f.forEach { (day, items) ->
                item(key = "h$day") { DateHeader(Fmt.dateHeader(items.first().updatedAt, vm.tz), false) }
                items(items, key = { it.id }) { c -> SwipeRow(onDelete = { ai.remove(c.id) }) { ConvRow(c, c.id == ai.active) { onOpen(c.id) } } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp).surface(R2.Ctl, C.Canvas).padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.Search, null, tint = C.TextMuted, modifier = Modifier.size(14.dp))
            Box(Modifier.weight(1f).padding(start = 8.dp)) {
                if (q.isEmpty()) Text(tr("Ҷустуҷӯ дар таърих..."), style = T.sans(12, color = C.TextMuted))
                BasicTextField(q, onQ, singleLine = true, textStyle = T.sans(12), cursorBrush = SolidColor(C.Emerald), modifier = Modifier.fillMaxWidth())
            }
            if (q.isNotEmpty()) Icon(Ic.X, null, tint = C.TextMuted, modifier = Modifier.size(14.dp).tap { onQ("") })
        }
    }
}

@Composable
private fun ConvRow(c: ConversationDto, active: Boolean, onClick: () -> Unit) {
    val strong = active || c.unread
    Row(Modifier.fillMaxWidth().background(if (active) C.Elevated else C.Surface).clickable(onClick = onClick).hairlineBottom().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(c.title, style = T.sans(12, if (strong) FontWeight.Medium else FontWeight.Normal, if (strong) C.TextPrimary else C.TextSecondary), modifier = Modifier.weight(1f), maxLines = 1)
        when {
            c.status == "generating" || c.status == "stopping" -> Box(Modifier.padding(start = 8.dp)) { PulseDot(C.TextSecondary) }
            c.unread -> Box(Modifier.padding(start = 8.dp).size(7.dp).clip(CircleShape).background(C.Emerald))
        }
    }
}

/**
 * Swipe ба рост: блоки сурх аз чап зоҳир мешавад ва ангуштро 1:1 пайгирӣ мекунад.
 * Агар то охир (>55% паҳно) ё бо суръат (>0.6 px/ms) кашида шавад — нест мешавад; вагарна бо пружина бармегардад.
 */
@Composable
private fun SwipeRow(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val offset = remember { Animatable(0f) }
    var width by remember { mutableStateOf(1f) }
    var removed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val slop = LocalViewConfiguration.current.touchSlop
    val del by rememberUpdatedState(onDelete)
    val progress = (offset.value / width).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (removed) return@awaitEachGesture
            val vt = VelocityTracker().apply { addPointerInputChange(down) }
            var dx = 0f; var dy = 0f; var locked = false
            val start = offset.value
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) break
                val d = ch.positionChange()
                if (!locked) {
                    if (ch.isConsumed) return@awaitEachGesture
                    dx += d.x; dy += d.y
                    if (abs(dx) > slop && abs(dx) > abs(dy) * 1.3f) { if (dx < 0 && start <= 0f) return@awaitEachGesture; locked = true }
                    else if (abs(dy) > slop) return@awaitEachGesture else continue
                } else dx += d.x
                ch.consume()
                vt.addPointerInputChange(ch)
                val x = (start + dx).coerceIn(0f, width)
                scope.launch { offset.snapTo(x) }
            }
            if (!locked) return@awaitEachGesture
            val v = vt.calculateVelocity().x / 1000f
            val x = (start + dx).coerceIn(0f, width)
            if (x > width * 0.55f || (v > 0.6f && x > width * 0.12f)) {
                removed = true
                scope.launch { offset.animateTo(width, tween((260 - v * 60).roundToInt().coerceIn(120, 260), easing = FastOutSlowInEasing)); del() }
            } else scope.launch { offset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)) }
        }
    }) {
        // Блоки сурх бо нишонаи сабад; ҳарчи бештар кашида шавад, ҳамон қадар равшантар
        Box(Modifier.matchParentSize().background(C.Danger.copy(alpha = 0.35f + 0.65f * progress)).padding(start = 18.dp), contentAlignment = Alignment.CenterStart) {
            Icon(Ic.Trash, tr("Нест кардан"), tint = C.TextPrimary, modifier = Modifier.size(16.dp))
        }
        Box(Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}

/** Паёми корбар: расмҳо дар блоки хурд болои матн; дар зер — спиннер (фиристода мешавад) ё «✓» */
@Composable
private fun UserBubble(m: AiMsg, vm: AppViewModel) {
    val shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Column(Modifier.widthIn(max = 300.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            m.images.forEach { img ->
                coil3.compose.AsyncImage(img, null, contentScale = ContentScale.Crop, modifier = Modifier.size(width = 150.dp, height = 110.dp).clip(RoundedCornerShape(R2.Card)).border(1.dp, C.Hairline, RoundedCornerShape(R2.Card)).clickable { vm.lightbox = img })
            }
            if (m.content.isNotEmpty()) Text(m.content, style = T.sans(14).copy(lineHeight = 21.sp), modifier = Modifier.clip(shape).background(C.Elevated).border(1.dp, C.Hairline, shape).padding(horizontal = 14.dp, vertical = 9.dp))
        }
        Row(Modifier.padding(top = 5.dp, end = 2.dp).height(12.dp), verticalAlignment = Alignment.CenterVertically) {
            when (m.delivery) {
                Delivery.Sending -> Spinner(10.dp, C.TextMuted, 1.2.dp)
                Delivery.Sent -> Icon(Ic.Check, tr("Фиристода шуд"), tint = C.TextMuted, modifier = Modifier.size(12.dp))
                Delivery.Failed -> Text(tr("Фиристода нашуд"), style = T.sans(10, color = C.Danger))
                null -> {}
            }
        }
    }
}

/** Ҷавоби AI: пурра дар паҳно, Markdown (сарлавҳа, ғафс, қадамҳо, ҷадвал) */
@Composable
private fun AssistantMsg(m: AiMsg, vm: AppViewModel) {
    val clip = LocalClipboardManager.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        m.status?.let { Row(verticalAlignment = Alignment.CenterVertically) { Spinner(11.dp, C.TextSecondary, 1.2.dp); Text("  $it", style = T.sans(12, color = C.TextSecondary)) } }
        if (m.pending && m.content.isEmpty() && m.status == null) TypingDots()
        if (m.content.isNotEmpty()) Markdown(m.content)
        m.blocks.forEach { BlockView(it, vm) }
        if (!m.pending && m.content.isNotEmpty()) IconBtn(Ic.Copy, tr("Нусхабардорӣ"), tint = C.TextMuted, size = 14.dp, modifier = Modifier.offset((-4).dp)) { clip.setText(AnnotatedString(m.content)); vm.showToast(tr("Нусха гирифта шуд")) }
    }
}

@Composable
private fun TypingDots() {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        repeat(3) { i ->
            val a = remember { Animatable(0.25f) }
            LaunchedEffect(Unit) { delay(i * 160L); while (true) { a.animateTo(1f, tween(380)); a.animateTo(0.25f, tween(380)) } }
            Box(Modifier.size(6.dp).clip(CircleShape).background(C.TextSecondary.copy(alpha = a.value)))
        }
    }
}

@Composable
private fun BlockView(b: UiBlock, vm: AppViewModel) {
    when (b) {
        is UiBlock.StatsGrid -> Column(Modifier.fillMaxWidth().surface().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            b.title?.let { Text(it, style = T.mono(10, color = C.TextMuted)) }
            b.items.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { it2 ->
                Column(Modifier.weight(1f).surface(R2.Ctl, C.Canvas).padding(10.dp)) {
                    Text(it2.label, style = T.sans(10, color = C.TextSecondary))
                    Text(it2.value, style = T.mono(14, FontWeight.SemiBold, when (it2.tone) { "pos" -> C.Emerald; "neg" -> C.Danger; else -> C.TextPrimary }))
                }
            }; if (row.size == 1) Spacer(Modifier.weight(1f)) } }
        }
        is UiBlock.InlineChart -> Column(Modifier.fillMaxWidth().surface()) {
            val t = b.trade
            Row(Modifier.fillMaxWidth().hairlineBottom().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("${b.symbol} ", style = T.mono(11, FontWeight.SemiBold)); Text(t.direction, style = T.mono(11, color = if (t.direction == "BUY") C.Emerald else C.Danger))
                Text("  ${b.timeframe}  ${Fmt.price(t.entry, b.decimals)} → ${Fmt.price(t.exit, b.decimals)}", style = T.mono(11, color = C.TextSecondary), modifier = Modifier.weight(1f), maxLines = 1)
                Text(Fmt.money(t.pnl, true), style = T.mono(11, FontWeight.SemiBold, if (t.pnl >= 0) C.Emerald else C.Danger))
            }
            Box(Modifier.fillMaxWidth().height(180.dp).padding(8.dp).tap { vm.select(t.id) }) {
                CandleCanvas(b.candles, ChartTrade(t.direction, t.entry, t.exit, t.sl, t.tp, t.pnl, t.openedAt, t.closedAt))
            }
            Row(Modifier.fillMaxWidth().clickable { vm.select(t.id) }.padding(8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.ExternalLink, null, tint = C.TextSecondary, modifier = Modifier.size(12.dp)); Text("  " + tr("Кушодани савдо"), style = T.sans(11, color = C.TextSecondary))
            }
        }
        is UiBlock.TradeDayCard -> Column(Modifier.fillMaxWidth().surface().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().hairlineBottom().padding(bottom = 8.dp)) { Text(b.date, style = T.mono(12, FontWeight.SemiBold), modifier = Modifier.weight(1f)); Text("${b.count}  ", style = T.mono(12, color = C.TextMuted)); Text(Fmt.money(b.pnl, true), style = T.mono(12, color = if (b.pnl >= 0) C.Emerald else C.Danger)) }
            b.trades.forEach { t -> Row(Modifier.fillMaxWidth().surface(R2.Ctl, C.Canvas).clickable { vm.select(t.id) }.padding(10.dp)) {
                Text("${t.pair} ", style = T.mono(11)); Text(t.direction, style = T.mono(11, color = if (t.direction == "BUY") C.Emerald else C.Danger)); Text("  ${t.time}  ${t.mood ?: ""}", style = T.mono(11, color = C.TextSecondary), modifier = Modifier.weight(1f))
                Text(Fmt.money(t.pnl, true), style = T.mono(11, FontWeight.SemiBold, if (t.pnl >= 0) C.Emerald else C.Danger))
            } }
        }
        is UiBlock.RiskCard -> {
            val col = when (b.level) { "high" -> C.Danger; "medium" -> C.Amber; else -> C.Emerald }
            Column(Modifier.fillMaxWidth().surface().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.ShieldAlert, null, tint = col, modifier = Modifier.size(16.dp)); Text("  ${b.title}", style = T.sans(12, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                    Text("${when (b.level) { "high" -> tr("Баланд"); "medium" -> tr("Миёна"); else -> tr("Паст") }} ${b.score}", style = T.mono(11, color = col), modifier = Modifier.border(1.dp, col.copy(alpha = 0.4f), RoundedCornerShape(R2.Pill)).padding(horizontal = 8.dp, vertical = 2.dp))
                }
                ThinBar(b.score / 100f, col)
                b.reasons.forEach { Text("•  $it", style = T.sans(12, color = C.TextSecondary)) }
                Text(b.suggestion, style = T.sans(12), modifier = Modifier.padding(top = 4.dp))
            }
        }
        is UiBlock.SimilarityCards -> Column(Modifier.fillMaxWidth().surface()) {
            Row(Modifier.fillMaxWidth().hairlineBottom().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Ic.ScanSearch, null, tint = C.Emerald, modifier = Modifier.size(14.dp)); Text("  " + tr("Сетапҳои монанд"), style = T.sans(12, FontWeight.SemiBold)) }
            b.items.forEach { SimilarRow(it, vm.tz) { vm.select(it.id) } }
        }
    }
}
