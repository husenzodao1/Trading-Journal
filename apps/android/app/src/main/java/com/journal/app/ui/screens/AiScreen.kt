package com.journal.app.ui.screens

import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.journal.app.data.remote.ConversationDto
import com.journal.app.data.remote.UiBlock
import com.journal.app.domain.Fmt
import com.journal.app.ui.AppViewModel
import com.journal.app.ui.chart.CandleCanvas
import com.journal.app.ui.chart.ChartTrade
import com.journal.app.ui.components.Chip
import com.journal.app.ui.components.Ic
import com.journal.app.ui.components.IconBtn
import com.journal.app.ui.components.PhysicsDrawer
import com.journal.app.ui.components.SidebarIcon
import com.journal.app.ui.components.ThinBar
import com.journal.app.ui.components.hairlineBottom
import com.journal.app.ui.components.surface
import com.journal.app.ui.components.tap
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private class Msg(val role: String, content: String = "", val image: String? = null) {
    var content by mutableStateOf(content)
    var status by mutableStateOf<String?>(null)
    var pending by mutableStateOf(false)
    val blocks = mutableStateListOf<UiBlock>()
}

/** Экрани 4 — AI-таҳлилгари пурраэкран */
@Composable
fun AiScreen(vm: AppViewModel) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var convs by remember { mutableStateOf<List<ConversationDto>>(emptyList()) }
    var active by remember { mutableStateOf<String?>(null) }
    val msgs = remember { mutableStateListOf<Msg>() }
    var input by remember { mutableStateOf("") }
    var image by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var q by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("all") }
    val list = rememberLazyListState()

    suspend fun reload() { convs = runCatching { vm.api.conversations() }.getOrDefault(convs) }
    LaunchedEffect(Unit) { reload() }
    LaunchedEffect(msgs.size, msgs.lastOrNull()?.content?.length, msgs.lastOrNull()?.blocks?.size) { if (msgs.isNotEmpty()) list.animateScrollToItem(msgs.size - 1) }

    fun open(id: String) = scope.launch {
        job?.cancel(); active = id; vm.aiDrawerOpen = false; msgs.clear()
        runCatching { vm.api.messages(id) }.getOrNull()?.forEach { m -> msgs += Msg(m.role, m.content).also { x -> m.uiBlocks.mapNotNull { UiBlock.parse(vm.api.json, it) }.forEach(x.blocks::add) } }
    }
    fun newChat() { job?.cancel(); active = null; msgs.clear(); input = ""; image = null; vm.aiDrawerOpen = false }
    fun send(textArg: String? = null) {
        val text = (textArg ?: input).trim()
        if ((text.isEmpty() && image == null) || job?.isActive == true) return
        val img = image
        input = ""; image = null
        msgs += Msg("user", text, img)
        val reply = Msg("assistant").apply { pending = true }
        msgs += reply
        job = scope.launch {
            try {
                val body = buildJsonObject {
                    if (active != null) put("conversation_id", active)
                    put("message", text)
                    put("attachments", JsonArray(listOfNotNull(img?.let { buildJsonObject { put("name", "screenshot.webp"); put("mime", "image/webp"); put("data_url", it) } })))
                    put("context", buildJsonObject { put("pair", vm.activePair); vm.selectedId?.let { put("trade_id", it) }; put("view", "ai") })
                }
                vm.api.chatStream(body) { ev, data ->
                    val o = runCatching { vm.api.json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return@chatStream
                    when (ev) {
                        "meta" -> active = o["conversation_id"]?.jsonPrimitive?.content
                        "delta" -> { reply.content += o["text"]?.jsonPrimitive?.content.orEmpty(); reply.status = null }
                        "status" -> reply.status = o["label"]?.jsonPrimitive?.content
                        "block" -> UiBlock.parse(vm.api.json, o)?.let(reply.blocks::add)
                        "error" -> if (reply.content.isEmpty()) reply.content = o["message"]?.jsonPrimitive?.content.orEmpty()
                    }
                }
            } catch (e: Exception) {
                if (reply.content.isEmpty()) reply.content = if (e is kotlinx.coroutines.CancellationException) "" else (e.message ?: "Пайвастшавӣ қатъ шуд")
            } finally { reply.pending = false; reply.status = null; reload() }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { runCatching { compressImage(ctx, uri) }.getOrNull()?.let { image = "data:image/webp;base64," + Base64.encodeToString(it, Base64.NO_WRAP) } }
    }

    PhysicsDrawer(open = vm.aiDrawerOpen, onOpenChange = { vm.aiDrawerOpen = it }, enabled = vm.lightbox == null, drawer = {
        // Drawer-и таърих: ҷустуҷӯ + категория + гурӯҳбандӣ аз рӯи сана (БЕ аватар/ҳисоб)
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().hairlineBottom().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.journal.app.ui.components.Field(q, { q = it }, Modifier.fillMaxWidth(), placeholder = "Ҷустуҷӯ дар таърих...", mono = false, number = false)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { items(listOf("all" to "Ҳама", "Таҳлил" to "Таҳлил", "Равонӣ" to "Равонӣ", "Стратегия" to "Стратегия")) { (k, l) -> Chip(l, cat == k) { cat = k } } }
            }
            val f = convs.filter { (cat == "all" || it.category == cat) && (q.isBlank() || it.title.contains(q, true)) }.groupBy { Fmt.dayIso(it.updatedAt, vm.tz) }
            LazyColumn(Modifier.fillMaxSize()) {
                if (f.isEmpty()) item { Text("Чат ёфт нашуд", style = T.sans(12, color = C.TextMuted), modifier = Modifier.padding(24.dp)) }
                f.forEach { (_, items) ->
                    item { DateHeader(Fmt.dateHeader(items.first().updatedAt, vm.tz), false) }
                    items(items, key = { it.id }) { c ->
                        Row(Modifier.fillMaxWidth().background(if (c.id == active) C.Elevated else C.Surface).clickable { open(c.id) }.hairlineBottom().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(c.title, style = T.sans(12, if (c.id == active) FontWeight.Medium else FontWeight.Normal, if (c.id == active) C.TextPrimary else C.TextSecondary), modifier = Modifier.weight(1f), maxLines = 1)
                            IconBtn(Ic.Trash, "Нест кардан", tint = C.TextMuted, size = 14.dp) { scope.launch { runCatching { vm.api.delete("/api/ai/conversations/${c.id}") }; if (c.id == active) newChat(); reload() } }
                        }
                    }
                }
            }
        }
    }) {
        Column(Modifier.fillMaxSize().background(C.Canvas)) {
            Row(Modifier.fillMaxWidth().height(48.dp).hairlineBottom().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(4.dp).tap { vm.aiDrawerOpen = !vm.aiDrawerOpen }) { SidebarIcon(vm.aiDrawerOpen) }
                Text(if (msgs.isEmpty()) "" else convs.firstOrNull { it.id == active }?.title.orEmpty(), style = T.sans(12, FontWeight.Medium, C.TextSecondary), modifier = Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconBtn(Ic.SquarePen, "Чати нав") { newChat() }
            }
            if (msgs.isEmpty()) Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Ic.Sparkles, null, tint = C.Emerald, modifier = Modifier.size(28.dp))
                Text("Хуш омадед. Таҳлили савдоро оғоз кунед.", style = T.sans(15, FontWeight.Medium), modifier = Modifier.padding(vertical = 18.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Таҳлили хатогиҳо", "Таърихи савдоҳои ҳафта", "Беҳтарин сессия", "Ҳисоботи ${vm.activePair}", "Хатари BUY ${vm.activePair}")) { p ->
                        Text(p, style = T.sans(12, color = C.TextSecondary), modifier = Modifier.surface(R2.Ctl).clickable { send(p) }.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
            } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                itemsIndexed(msgs) { _, m ->
                    if (m.role == "user") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Column(Modifier.widthIn(max = 300.dp).surface().padding(horizontal = 14.dp, vertical = 10.dp)) {
                            m.image?.let { coil3.compose.AsyncImage(it, null, modifier = Modifier.heightIn(max = 140.dp).clip(RoundedCornerShape(R2.Ctl)).padding(bottom = 6.dp)) }
                            Text(m.content, style = T.sans(14))
                        }
                    } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        m.status?.let { Text("… $it", style = T.sans(12, color = C.TextSecondary)) }
                        if (m.pending && m.content.isEmpty() && m.status == null) Text("•••", style = T.sans(14, color = C.TextMuted))
                        if (m.content.isNotEmpty()) Text(m.content, style = T.sans(14, color = C.TextPrimary.copy(alpha = 0.95f)))
                        m.blocks.forEach { BlockView(it, vm) }
                        if (!m.pending && m.content.isNotEmpty()) IconBtn(Ic.Copy, "Нусхабардорӣ", tint = C.TextMuted, size = 14.dp) { clip.setText(AnnotatedString(m.content)); vm.showToast("Нусха гирифта шуд") }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).surface().padding(horizontal = 14.dp, vertical = 10.dp)) {
                image?.let { Box { coil3.compose.AsyncImage(it, null, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(R2.Ctl))); IconBtn(Ic.X, "Нест", size = 12.dp, modifier = Modifier.align(Alignment.TopEnd)) { image = null } } }
                Box(Modifier.fillMaxWidth().heightIn(min = 22.dp, max = 128.dp)) {
                    if (input.isEmpty()) Text("Савол ё таҳлил...", style = T.sans(14, color = C.TextSecondary))
                    BasicTextField(input, { input = it.take(8000) }, textStyle = T.sans(14), cursorBrush = SolidColor(C.Emerald), modifier = Modifier.fillMaxWidth())
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(Ic.Plus, "Иловаи файл") { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    Spacer(Modifier.weight(1f))
                    val streaming = job?.isActive == true
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(R2.Ctl)).background(C.Emerald).clickable { if (streaming) job?.cancel() else send() }, contentAlignment = Alignment.Center) {
                        Icon(if (streaming) Ic.Stop else Ic.ArrowUp, if (streaming) "Бас" else "Фиристодан", tint = C.Canvas, modifier = Modifier.size(if (streaming) 14.dp else 16.dp))
                    }
                }
            }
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
            Row(Modifier.fillMaxWidth().border(0.dp, C.Hairline).clickable { vm.select(t.id) }.padding(8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.ExternalLink, null, tint = C.TextSecondary, modifier = Modifier.size(12.dp)); Text("  Кушодани савдо", style = T.sans(11, color = C.TextSecondary))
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
                    Text("${when (b.level) { "high" -> "Баланд"; "medium" -> "Миёна"; else -> "Паст" }} ${b.score}", style = T.mono(11, color = col), modifier = Modifier.border(1.dp, col.copy(alpha = 0.4f), RoundedCornerShape(R2.Pill)).padding(horizontal = 8.dp, vertical = 2.dp))
                }
                ThinBar(b.score / 100f, col)
                b.reasons.forEach { Text("•  $it", style = T.sans(12, color = C.TextSecondary)) }
                Text(b.suggestion, style = T.sans(12), modifier = Modifier.padding(top = 4.dp))
            }
        }
        is UiBlock.SimilarityCards -> Column(Modifier.fillMaxWidth().surface()) {
            Row(Modifier.fillMaxWidth().hairlineBottom().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Ic.ScanSearch, null, tint = C.Emerald, modifier = Modifier.size(14.dp)); Text("  Сетапҳои монанд", style = T.sans(12, FontWeight.SemiBold)) }
            b.items.forEach { SimilarRow(it, vm.tz) { vm.select(it.id) } }
        }
    }
}
