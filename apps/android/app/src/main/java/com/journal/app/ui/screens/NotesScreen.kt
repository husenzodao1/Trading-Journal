package com.journal.app.ui.screens

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.journal.app.data.remote.NoteDto
import com.journal.app.data.remote.TradeDto
import com.journal.app.domain.Fmt
import com.journal.app.i18n.sortLabels
import com.journal.app.i18n.tr
import com.journal.app.ui.AppViewModel
import com.journal.app.ui.NoteTarget
import com.journal.app.ui.components.KindBadge
import com.journal.app.ui.components.Emo
import com.journal.app.ui.components.Emotion
import com.journal.app.ui.components.Ic
import com.journal.app.ui.components.IconBtn
import com.journal.app.ui.components.Spinner
import com.journal.app.ui.components.surface
import com.journal.app.ui.components.tap
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.time.LocalDate

/** Grid-paper background (like a squared notebook): fine low-contrast cells */
fun Modifier.gridPaper(cell: Dp = 22.dp, color: Color = Color(0xFF181C23)) = this.background(C.Canvas).drawBehind {
    val s = cell.toPx()
    var x = 0f; while (x < size.width) { drawLine(color, Offset(x, 0f), Offset(x, size.height), 1f); x += s }
    var y = 0f; while (y < size.height) { drawLine(color, Offset(0f, y), Offset(size.width, y), 1f); y += s }
}

private sealed interface NoteItem { val day: String; val sort: String }
private data class TradeItem(val t: TradeDto, override val day: String) : NoteItem { override val sort get() = t.openedAt }
private data class FreeItem(val n: NoteDto) : NoteItem { override val day get() = n.day; override val sort get() = n.createdAt ?: n.day }

/** Tab «Notes»: days with entries (trade notes + free notes), + in the bottom-right corner */
@Composable
fun NotesScreen(vm: AppViewModel) {
    val trades by vm.trades.collectAsState()
    val notes by vm.notes.collectAsState()
    val tz = vm.tz
    val items: List<NoteItem> = remember(trades, notes) {
        trades.filter { it.note.isNotBlank() || it.mood != null || it.tags.isNotEmpty() || it.screenshotPaths.isNotEmpty() }
            .map { TradeItem(it, Fmt.dayIso(it.openedAt, tz)) } + notes.map { FreeItem(it) }
    }
    val groups = items.sortedByDescending { it.sort }.groupBy { it.day }.toSortedMap(compareByDescending { it })
    val today = Fmt.todayIso(tz)
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<Pair<NoteItem, () -> Unit>?>(null) }
    var pickMissing by remember { mutableStateOf(false) }
    val missing = remember(trades) { trades.filter { it.note.isBlank() && !it.isPending }.sortedByDescending { it.openedAt } }
    Box(Modifier.fillMaxSize().gridPaper()) {
        if (groups.isEmpty() && missing.isEmpty()) Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(56.dp).surface(R2.Card, C.Surface), contentAlignment = Alignment.Center) { Icon(Ic.Notebook, null, tint = C.TextSecondary, modifier = Modifier.size(26.dp)) }
            Text(tr("Заметок пока нет"), style = T.sans(14, FontWeight.SemiBold), modifier = Modifier.padding(top = 14.dp))
            Text(tr("Записывайте мысли, эмоции и скриншоты — всё по дням."), style = T.sans(12, color = C.TextSecondary), modifier = Modifier.padding(top = 4.dp))
        } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Trades without a note → offer to fill them in
            if (missing.isNotEmpty()) item(key = "missing") {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(R2.Card)).background(C.Amber.copy(alpha = 0.07f)).border(1.dp, C.Amber.copy(alpha = 0.35f), RoundedCornerShape(R2.Card)).clickable { pickMissing = true }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.Notebook, null, tint = C.Amber, modifier = Modifier.size(18.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(tr("Сделок без заметки: {n}", "n" to missing.size), style = T.sans(13, FontWeight.SemiBold))
                        Text(tr("Заполнить сейчас?"), style = T.sans(11, color = C.TextSecondary))
                    }
                    Icon(Ic.ChevronRight, null, tint = C.Amber, modifier = Modifier.size(16.dp))
                }
            }
            groups.forEach { (day, list) ->
                item(key = "d$day") { DayHeader(day, day == today, list.size) }
                items(list, key = { when (it) { is TradeItem -> "t" + it.t.id; is FreeItem -> "n" + it.n.id } }) { it ->
                    SwipeRow(onDelete = { cancel -> confirm = it to cancel }, shape = RoundedCornerShape(R2.Card)) {
                    when (it) {
                        is TradeItem -> NoteCardRow(vm, title = "${it.t.pair}  ${it.t.direction}", sub = Fmt.time(it.t.openedAt, tz), body = it.t.note, mood = it.t.mood, tags = it.t.tags, shots = it.t.screenshotPaths, pnl = if (it.t.status == "CLOSED") it.t.pnl else null) { vm.noteEditor = NoteTarget.Trade(it.t.id) }
                        is FreeItem -> NoteCardRow(vm, title = it.n.title.ifBlank { tr("Заметка") }, sub = it.n.createdAt?.let { c -> Fmt.time(c, tz) } ?: "", body = it.n.body, mood = it.n.mood, tags = it.n.tags, shots = it.n.screenshotPaths, pnl = null) { vm.noteEditor = NoteTarget.Free(it.n) }
                    }
                    }
                }
            }
        }
        // + new note
        Box(Modifier.align(Alignment.BottomEnd).padding(18.dp).size(54.dp).clip(CircleShape).background(C.Emerald).clickable { vm.noteEditor = NoteTarget.Free(null) }, contentAlignment = Alignment.Center) {
            Icon(Ic.PlusBold, tr("Новая заметка"), tint = C.Canvas, modifier = Modifier.size(22.dp))
        }
        if (pickMissing) BottomSheet({ pickMissing = false }) {
            Text(tr("Сделки без заметки"), style = T.sans(15, FontWeight.SemiBold))
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(missing, key = { it.id }) { t ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(R2.Ctl)).background(C.Canvas).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).clickable { pickMissing = false; vm.noteEditor = NoteTarget.Trade(t.id) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t.pair, style = T.mono(12, FontWeight.SemiBold))
                        Text("  ${t.direction}", style = T.mono(11, color = if (t.buy) C.Emerald else C.Danger))
                        Text("  ${Fmt.dateShort(t.openedAt, tz)} · ${Fmt.time(t.openedAt, tz)}", style = T.mono(10, color = C.TextMuted), modifier = Modifier.weight(1f))
                        if (t.status == "CLOSED") Text(Fmt.money(t.pnl, true), style = T.mono(11, FontWeight.SemiBold, if (t.pnl >= 0) C.Emerald else C.Danger)) else Text("OPEN", style = T.mono(10, color = C.Amber))
                    }
                }
            }
        }
        confirm?.let { (item, cancel) ->
            BottomSheet({ cancel(); confirm = null }) {
                Text(tr("Удалить заметку?"), style = T.sans(15, FontWeight.SemiBold))
                Text(if (item is TradeItem) tr("Текст, эмоция, теги и скриншоты этой сделки будут удалены. Сама сделка останется.") else tr("Заметка и её скриншоты будут удалены без возможности восстановления."), style = T.sans(12, color = C.TextSecondary))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(R2.Ctl)).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).clickable { cancel(); confirm = null }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) { Text(tr("Отмена"), style = T.sans(13, color = C.TextSecondary)) }
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(R2.Ctl)).background(C.Danger).clickable {
                        confirm = null
                        scope.launch {
                            val ok = when (item) {
                                is FreeItem -> vm.deleteNote(item.n.id)
                                is TradeItem -> vm.patchNow(item.t.id, buildJsonObject { put("note", JsonPrimitive("")); put("mood", JsonNull); put("tags", JsonArray(emptyList())); put("screenshot_paths", JsonArray(emptyList())) }, tr("Заметка удалена"))
                            }
                            if (!ok) cancel()
                        }
                    }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) { Text(tr("Удалить"), style = T.sans(13, FontWeight.SemiBold, C.TextPrimary)) }
                }
            }
        }
    }
}

@Composable
private fun DayHeader(day: String, today: Boolean, n: Int) {
    val d = LocalDate.parse(day)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp, start = 2.dp), verticalAlignment = Alignment.Bottom) {
        Text("${d.dayOfMonth}", style = T.mono(22, FontWeight.SemiBold, if (today) C.Emerald else C.TextPrimary))
        Column(Modifier.padding(start = 8.dp, bottom = 2.dp)) {
            Text(Fmt.MONTHS[d.monthValue - 1].uppercase(), style = T.mono(9, color = C.TextSecondary))
            Text("${d.year}", style = T.mono(9, color = C.TextMuted))
        }
        Spacer(Modifier.weight(1f))
        if (today) Text(tr("Сегодня"), style = T.sans(10, FontWeight.Medium, C.Emerald), modifier = Modifier.padding(end = 8.dp, bottom = 3.dp))
        Text("$n", style = T.mono(10, color = C.TextMuted), modifier = Modifier.padding(bottom = 3.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteCardRow(vm: AppViewModel, title: String, sub: String, body: String, mood: String?, tags: List<String>, shots: List<String>, pnl: Double?, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val emo = mood?.let { Emo.of(ctx, it) }
    val urls by signedUrls(vm, shots.take(1))
    Row(Modifier.fillMaxWidth().surface(R2.Card).clickable(onClick = onClick).padding(12.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val dir = listOf("BUY", "SELL").firstOrNull { title.endsWith(" $it") }
                Text(if (dir != null) title.removeSuffix(" $dir").trim() else title, style = T.mono(12, FontWeight.SemiBold), maxLines = 1)
                if (dir != null) Text(dir, style = T.mono(10, FontWeight.SemiBold, if (dir == "BUY") C.Emerald else C.Danger), modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(4.dp)).background((if (dir == "BUY") C.Emerald else C.Danger).copy(alpha = 0.12f)).padding(horizontal = 6.dp, vertical = 1.dp))
                if (dir != null) KindBadge(vm.instrument(title.removeSuffix(" $dir").trim())?.assetClass, Modifier.padding(start = 5.dp))
                Text("  $sub", style = T.mono(10, color = C.TextMuted))
                Spacer(Modifier.weight(1f))
                pnl?.let { Text(Fmt.money(it, true), style = T.mono(11, FontWeight.SemiBold, if (it >= 0) C.Emerald else C.Danger)) }
            }
            if (body.isNotBlank()) Text(body, style = T.sans(12, color = C.TextSecondary).copy(lineHeight = 17.sp), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            // Text → emotion → ────────── ✎ → tags  (the pen line separates the emotion from the tags)
            if (emo != null || tags.isNotEmpty()) {
                if (emo != null && mood != null) Box(Modifier.padding(top = 8.dp)) { MoodPill(emo, mood, small = true) }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(1.dp).background(C.Hairline))
                    Icon(Ic.Pencil, null, tint = C.TextMuted, modifier = Modifier.padding(start = 6.dp).size(11.dp))
                }
                if (tags.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    tags.take(3).forEach { TagPill(it, small = true) }
                }
            }
        }
        shots.firstOrNull()?.let { s ->
            AsyncImage(urls[s] ?: localOrNull(s), null, contentScale = ContentScale.Crop, modifier = Modifier.padding(start = 10.dp).size(64.dp, 48.dp).clip(RoundedCornerShape(R2.Ctl)).background(C.Elevated))
        }
    }
}

private fun localOrNull(p: String) = if (p.startsWith("/") || p.startsWith("file:")) p else null

@Composable
private fun signedUrls(vm: AppViewModel, paths: List<String>): androidx.compose.runtime.State<Map<String, String>> {
    val st = remember(paths) { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(paths) {
        val remote = paths.filter { localOrNull(it) == null }
        if (remote.isNotEmpty()) st.value = runCatching { vm.api.signedUrls(remote) }.getOrDefault(emptyMap())
    }
    return st
}

@Composable
fun MoodPill(e: Emotion, label: String, small: Boolean = false, selected: Boolean = true, onClick: (() -> Unit)? = null) {
    val col = if (selected) e.color else C.TextSecondary
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (selected) col.copy(alpha = 0.10f) else C.Surface)
            .border(1.dp, if (selected) col.copy(alpha = 0.55f) else C.Hairline, RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = if (small) 6.dp else 8.dp, end = if (small) 9.dp else 12.dp, top = if (small) 3.dp else 6.dp, bottom = if (small) 3.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(e.icon, null, tint = col, modifier = Modifier.size(if (small) 13.dp else 17.dp))
        Text(tr(label), style = T.sans(if (small) 10 else 12, if (selected) FontWeight.Medium else FontWeight.Normal, if (selected) C.TextPrimary else C.TextSecondary), modifier = Modifier.padding(start = 5.dp), maxLines = 1)
    }
}

@Composable
fun TagPill(tag: String, small: Boolean = false, selected: Boolean = true, onClick: (() -> Unit)? = null) {
    val t = if (tag.startsWith("#")) tag else "#$tag"
    Text(
        t, style = T.mono(if (small) 10 else 11, color = if (selected) C.Emerald else C.TextSecondary), maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(R2.Pill)).background(if (selected) C.Emerald.copy(alpha = 0.08f) else C.Surface)
            .border(1.dp, if (selected) C.Emerald.copy(alpha = 0.35f) else C.Hairline, RoundedCornerShape(R2.Pill))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = if (small) 6.dp else 9.dp, vertical = if (small) 2.dp else 5.dp),
    )
}

// ============================================================================ Editor

/**
 * Full-screen note editor (squared paper):
 *  1) screenshots — 16:9 in a swipeable full-width strip, 9:16 as a row of tall tiles underneath;
 *  2) trade summary (for trade notes);  3) emotion with its own icon;  4) #tags;  5) discipline;
 *  6) the text itself. Explicit «Save» with progress; leaving with unsaved changes saves automatically.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun NoteEditor(vm: AppViewModel, target: NoteTarget) {
    val trades by vm.trades.collectAsState()
    val tax by vm.taxonomies.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val trade = (target as? NoteTarget.Trade)?.let { tg -> trades.firstOrNull { it.id == tg.id } }
    val free = (target as? NoteTarget.Free)?.note
    if (target is NoteTarget.Trade && trade == null) { LaunchedEffect(Unit) { vm.noteEditor = null }; return }
    // Notes, emotions, tags, discipline and screenshots stay editable for any day (prices stay immutable)
    val archivedList by vm.archived.collectAsState()
    val editable = trade?.let { t -> archivedList.none { a -> a.id == t.id } } ?: true
    val key = trade?.id ?: free?.id ?: "new"

    var title by remember(key) { mutableStateOf(free?.title ?: "") }
    var body by remember(key) { mutableStateOf(trade?.note ?: free?.body ?: "") }
    var mood by remember(key) { mutableStateOf(trade?.mood ?: free?.mood) }
    var tags by remember(key) { mutableStateOf(trade?.tags ?: free?.tags ?: emptyList()) }
    var rules by remember(key) { mutableStateOf(trade?.disciplineRules?.filter { it.checked }?.map { it.label }?.toSet() ?: emptySet()) }
    var shots by remember(key) { mutableStateOf(trade?.screenshotPaths ?: free?.screenshotPaths ?: emptyList()) }
    LaunchedEffect(trade?.screenshotPaths) { trade?.screenshotPaths?.let { p -> shots = (shots + p).distinct() } } // auto screenshots arriving
    var saving by remember { mutableStateOf(false) }
    var savedNote by remember(key) { mutableStateOf(free) }
    var uploading by remember { mutableStateOf(0) }
    var addMood by remember { mutableStateOf(false) }
    var addTag by remember { mutableStateOf(false) }
    var addRule by remember { mutableStateOf(false) }

    var extraRules by remember(key) { mutableStateOf(listOf<String>()) }
    val allRules = (tax.filter { it.type == "rule" }.map { it.label } + (trade?.disciplineRules?.map { it.label } ?: emptyList()) + extraRules).distinct()
    val dirty = body != (trade?.note ?: savedNote?.body ?: "") || mood != (trade?.mood ?: savedNote?.mood) || tags != (trade?.tags ?: savedNote?.tags ?: emptyList<String>()) ||
        title != (savedNote?.title ?: "") || shots != (trade?.screenshotPaths ?: savedNote?.screenshotPaths ?: emptyList<String>()) ||
        (trade != null && rules != trade.disciplineRules.filter { it.checked }.map { it.label }.toSet())

    suspend fun save(): Boolean {
        if (!editable) return true
        saving = true
        val ok = if (trade != null) vm.patchNow(trade.id, buildJsonObject {
            put("note", JsonPrimitive(body.trim())); put("mood", mood?.let { JsonPrimitive(it) } ?: JsonNull)
            put("tags", JsonArray(tags.map { JsonPrimitive(it) })); put("screenshot_paths", JsonArray(shots.take(10).map { JsonPrimitive(it) }))
            put("discipline_rules", JsonArray(allRules.map { r -> buildJsonObject { put("label", JsonPrimitive(r)); put("checked", JsonPrimitive(r in rules)) } }))
        }) else {
            val day = savedNote?.day ?: Fmt.todayIso(vm.tz)
            vm.saveNote(savedNote, buildJsonObject {
                put("day", JsonPrimitive(day)); put("title", JsonPrimitive(title.trim())); put("body", JsonPrimitive(body.trim()))
                put("mood", mood?.let { JsonPrimitive(it) } ?: JsonNull); put("tags", JsonArray(tags.map { JsonPrimitive(it) })); put("screenshot_paths", JsonArray(shots.take(20).map { JsonPrimitive(it) }))
            })?.also { savedNote = it } != null
        }
        saving = false
        return ok
    }
    fun close() = scope.launch { if (dirty && (body.isNotBlank() || trade != null || shots.isNotEmpty() || title.isNotBlank())) save(); vm.noteEditor = null }
    BackHandler { close() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        uploading += uris.size
        uris.forEach { uri ->
            scope.launch {
                runCatching { vm.api.uploadMedia(trade?.id, compressImage(ctx, uri, crop = false), "image/webp") }
                    .onSuccess { p -> shots = (shots + p).distinct() }.onFailure { vm.showError(it.message ?: tr("Хатогӣ")) }
                uploading -= 1
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().gridPaper().windowInsetsPadding(WindowInsets.statusBars).imePadding()) {
        // Top bar
        Row(Modifier.fillMaxWidth().height(52.dp).background(C.Canvas.copy(alpha = 0.92f)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Ic.ArrowLeft, tr("Назад"), size = 20.dp) { close() }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(trade?.let { "${it.pair}  ${it.direction}" } ?: tr("Заметка"), style = T.sans(14, FontWeight.SemiBold))
                    trade?.let { KindBadge(vm.instrument(it.pair)?.assetClass, Modifier.padding(start = 6.dp)) }
                }
                val day = trade?.let { Fmt.dateShort(it.openedAt, vm.tz) + " · " + Fmt.time(it.openedAt, vm.tz) } ?: (savedNote?.day ?: Fmt.todayIso(vm.tz)).let { d -> val ld = LocalDate.parse(d); "${ld.dayOfMonth} ${Fmt.MONTHS_SHORT[ld.monthValue - 1]} ${ld.year}" }
                Text(day, style = T.mono(10, color = C.TextMuted))
            }
            if (free != null || savedNote != null) IconBtn(Ic.Ban, tr("Удалить"), tint = C.TextMuted, size = 16.dp) {
                val id = savedNote?.id ?: return@IconBtn
                scope.launch { if (vm.deleteNote(id)) vm.noteEditor = null }
            }
            if (editable) Box(Modifier.padding(start = 4.dp).clip(RoundedCornerShape(50)).background(if (dirty) C.Emerald else C.Surface).border(1.dp, if (dirty) C.Emerald else C.Hairline, RoundedCornerShape(50))
                .clickable(enabled = !saving) { scope.launch { if (save()) vm.showToast(tr("Заметка сабт шуд")) } }.padding(horizontal = 14.dp, vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (saving) { Spinner(12.dp, if (dirty) C.Canvas else C.Emerald, 1.4.dp); Spacer(Modifier.width(6.dp)) }
                    else if (!dirty) { Icon(Ic.Check, null, tint = C.Emerald, modifier = Modifier.size(13.dp)); Spacer(Modifier.width(5.dp)) }
                    Text(if (dirty || saving) tr("Сохранить") else tr("Сохранено"), style = T.sans(12, FontWeight.SemiBold, if (dirty) C.Canvas else C.TextSecondary))
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            // ---- 1. Pictures on top (16:9 strip, 9:16 row), numbered
            ShotsBlock(vm, shots, trade?.let { vm.autoShots[it.id] }, uploading, editable) { p -> shots = shots - p }

            // ---- 2. Trade summary
            trade?.let { t -> TradeSummary(t, vm.instrument(t.pair)?.decimals ?: 2) }

            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                if (trade == null) BasicTextField(title, { title = it.take(120) }, enabled = editable, singleLine = true, textStyle = T.sans(22, FontWeight.SemiBold), cursorBrush = SolidColor(C.Emerald), modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    decorationBox = { inner -> Box { if (title.isEmpty()) Text(tr("Заголовок"), style = T.sans(22, FontWeight.SemiBold, C.TextMuted)); inner() } })

                // ---- 3. Emotion
                Section(tr("Состояние")) {
                    val moods = sortLabels((tax.filter { it.type == "mood" }.map { it.label } + listOfNotNull(mood)).distinct())
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        (if (editable) moods else listOfNotNull(mood)).forEach { m -> MoodPill(Emo.of(ctx, m), m, selected = m == mood, onClick = if (editable) ({ mood = if (mood == m) null else m }) else null) }
                        if (editable) AddPill { addMood = true }
                    }
                }
                // ---- 4. Tags
                Section(tr("Теги")) {
                    val all = sortLabels((tax.filter { it.type == "tag" }.map { it.label } + tags).distinct())
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        (if (editable) all else tags).forEach { g -> TagPill(g, selected = g in tags, onClick = if (editable) ({ tags = if (g in tags) tags - g else tags + g }) else null) }
                        if (editable) AddPill { addTag = true }
                    }
                }
                // ---- 5. Discipline
                if (trade != null) Section(tr("Дисциплина"), trailing = "${if (allRules.isEmpty()) 0 else rules.size * 100 / allRules.size}%") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        sortLabels(allRules).forEach { r ->
                            val on = r in rules
                            Row(Modifier.clip(RoundedCornerShape(R2.Pill)).background(if (on) C.Emerald.copy(alpha = 0.08f) else C.Surface).border(1.dp, if (on) C.Emerald.copy(alpha = 0.4f) else C.Hairline, RoundedCornerShape(R2.Pill))
                                .then(if (editable) Modifier.clickable { rules = if (on) rules - r else rules + r } else Modifier).padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (on) Ic.Check else Ic.Circle, null, tint = if (on) C.Emerald else C.TextMuted, modifier = Modifier.size(12.dp))
                                Text(tr(r), style = T.sans(11, color = if (on) C.TextPrimary else C.TextSecondary), modifier = Modifier.padding(start = 5.dp))
                            }
                        }
                        if (editable) AddPill { addRule = true }
                    }
                }
            }
            // ---- 6. Text on the squared paper («[1]» shows picture 1 inline)
            Column(Modifier.padding(horizontal = 16.dp, vertical = 18.dp)) {
                Section(tr("Мысли")) { NoteText(vm, shots, editable, body) { body = it.take(20000) } }
            }
            Spacer(Modifier.height(90.dp))
        }
    }
    // Round picture button, bottom-right
    if (editable) Box(Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars).imePadding().padding(18.dp).size(54.dp).clip(CircleShape).background(C.Elevated).border(1.dp, C.Emerald.copy(alpha = 0.5f), CircleShape)
        .clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, contentAlignment = Alignment.Center) {
        if (uploading > 0) Spinner(18.dp) else Icon(Ic.ImagePlus, tr("Добавить фото"), tint = C.Emerald, modifier = Modifier.size(22.dp))
    }
    }
    if (addMood) AddMoodSheet(onDismiss = { addMood = false }) { label, key2 ->
        addMood = false
        Emo.remember(ctx, label, key2)
        scope.launch { val l = vm.addTaxonomy("mood", label); Emo.remember(ctx, l, key2); mood = l }
    }
    if (addRule) AddTextSheet(tr("Новое правило"), tr("Например: Вход только по тренду"), onDismiss = { addRule = false }) { v ->
        addRule = false
        scope.launch { val l = vm.addTaxonomy("rule", v); extraRules = (extraRules + l).distinct(); rules = rules + l }
    }
    if (addTag) AddTextSheet(tr("Новый тег"), "#Breakout", onDismiss = { addTag = false }) { v ->
        addTag = false
        scope.launch { val l = vm.addTaxonomy("tag", v); tags = (tags + l).distinct() }
    }
}

@Composable
private fun Section(title: String, trailing: String? = null, content: @Composable () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title.uppercase(), style = T.mono(9, color = C.TextMuted))
            Box(Modifier.padding(start = 8.dp).weight(1f).height(1.dp).background(C.Hairline))
            trailing?.let { Text(it, style = T.mono(10, color = C.Emerald), modifier = Modifier.padding(start = 8.dp)) }
        }
        content()
    }
}

@Composable
private fun AddPill(onClick: () -> Unit) {
    Box(Modifier.size(28.dp).clip(CircleShape).border(1.dp, C.Hairline, CircleShape).background(C.Surface).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Ic.Plus, tr("Илова"), tint = C.TextSecondary, modifier = Modifier.size(14.dp))
    }
}

/** Trade summary: two blocks on top (Entry/Exit, SL/TP) and a wide result block below */
@Composable
private fun TradeSummary(t: TradeDto, dec: Int) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SumBox(tr("Вход → Выход"), "${Fmt.price(t.entryPrice, dec)}", if (t.exitPrice != null) "→ ${Fmt.price(t.exitPrice, dec)}" else null, Modifier.weight(1f))
            SumBox("SL / TP", Fmt.price(t.sl, dec), "/ ${Fmt.price(t.tp, dec)}", Modifier.weight(1f), C.Danger, C.Emerald)
        }
        val tag = when { t.isPending -> "LIMIT"; t.isOpen -> "OPEN"; t.closeReason == "sl" -> "Stop-Loss"; t.closeReason == "tp" -> "Take-Profit"; t.closeReason == "manual" -> tr("Закрыто вручную"); else -> null }
        val win = t.pnl >= 0
        Row(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(R2.Card)).background(if (t.status == "CLOSED") (if (win) C.Emerald else C.Danger).copy(alpha = 0.07f) else C.Surface)
            .border(1.dp, if (t.status == "CLOSED") (if (win) C.Emerald else C.Danger).copy(alpha = 0.35f) else C.Hairline, RoundedCornerShape(R2.Card)).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (t.status == "CLOSED") (if (win) tr("Прибыль") else tr("Убыток")) else tr("Результат"), style = T.sans(10, color = C.TextMuted))
                tag?.let { Text(it, style = T.mono(10, color = if (t.isOpen || t.isPending) C.Amber else C.TextSecondary)) }
            }
            Text(if (t.status == "CLOSED") Fmt.money(t.pnl, true) else "—", style = T.mono(18, FontWeight.SemiBold, if (t.status != "CLOSED") C.TextMuted else if (win) C.Emerald else C.Danger))
            if (t.status == "CLOSED") Text("  ${Fmt.rr(t.rr)}", style = T.mono(11, color = C.TextSecondary))
        }
    }
}

@Composable
private fun SumBox(label: String, v1: String, v2: String?, modifier: Modifier, c1: Color = C.TextPrimary, c2: Color = C.TextSecondary) {
    Column(modifier.height(58.dp).surface(R2.Card).padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = T.sans(10, color = C.TextMuted))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(v1, style = T.mono(13, FontWeight.Medium, c1))
            v2?.let { Text(" $it", style = T.mono(11, color = c2), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun RemoveDot(modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.padding(8.dp).size(24.dp).clip(CircleShape).background(C.Canvas.copy(alpha = 0.78f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Ic.X, tr("Удалить"), tint = C.TextPrimary, modifier = Modifier.size(12.dp))
    }
}

/** New emotion: name + its icon from the 24-icon set */
@Composable
private fun AddMoodSheet(onDismiss: () -> Unit, onDone: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("neutral") }
    BottomSheet(onDismiss) {
        Text(tr("Новая эмоция"), style = T.sans(15, FontWeight.SemiBold))
        SheetField(name, { name = it.take(40) }, tr("Например: Спокойствие"))
        Text(tr("Иконка"), style = T.mono(9, color = C.TextMuted), modifier = Modifier.padding(top = 4.dp))
        val cols = 6
        Emo.all.chunked(cols).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { e ->
                    val sel = e.key == icon
                    Column(Modifier.width(52.dp).clip(RoundedCornerShape(R2.Ctl)).background(if (sel) e.color.copy(alpha = 0.12f) else Color.Transparent).border(1.dp, if (sel) e.color.copy(alpha = 0.6f) else Color.Transparent, RoundedCornerShape(R2.Ctl)).clickable { icon = e.key; if (name.isBlank()) name = e.label }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(e.icon, e.label, tint = if (sel) e.color else C.TextSecondary, modifier = Modifier.size(24.dp))
                        Text(e.label, style = T.sans(8, color = if (sel) C.TextPrimary else C.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp, start = 2.dp, end = 2.dp))
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.width(52.dp)) }
            }
        }
        SheetButton(tr("Добавить"), name.isNotBlank()) { onDone(name.trim(), icon) }
    }
}

@Composable
private fun AddTextSheet(title: String, hint: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var v by remember { mutableStateOf("") }
    BottomSheet(onDismiss) {
        Text(title, style = T.sans(15, FontWeight.SemiBold))
        SheetField(v, { v = it.take(40) }, hint)
        SheetButton(tr("Добавить"), v.isNotBlank()) { onDone(v.trim()) }
    }
}

@Composable
fun BottomSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    // The navigation bar height is read from the activity window by every available way and the largest one wins
    // (a dialog window does not always get insets, and some phones report 0 for the gesture bar)
    val host = androidx.compose.ui.platform.LocalView.current
    val den = androidx.compose.ui.platform.LocalDensity.current
    val composeNav = with(den) { WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx() }
    val rootNav = remember(host) {
        androidx.core.view.ViewCompat.getRootWindowInsets(host)?.let { ins ->
            maxOf(ins.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom,
                ins.getInsets(androidx.core.view.WindowInsetsCompat.Type.tappableElement()).bottom,
                ins.getInsets(androidx.core.view.WindowInsetsCompat.Type.mandatorySystemGestures()).bottom)
        } ?: 0
    }
    // Bottom edge of the real screen (activity root), in screen coordinates
    val screenBottom = remember(host) { val loc = IntArray(2); host.rootView.getLocationOnScreen(loc); loc[1] + host.rootView.height }
    // A real window above the whole screen: dimmed backdrop + sheet sliding up from the bottom
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
            LaunchedEffect(w) { w.setDimAmount(0f); w.setWindowAnimations(0); w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }
        }
        val dialogNav = with(den) { WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx() }
        // If the dialog window reaches past the visible screen, lift the sheet by that much as well
        var overflow by remember { mutableStateOf(0f) }
        val navPx = maxOf(composeNav, rootNav.toFloat(), dialogNav, with(den) { 16.dp.toPx() })
        val bottomPad = with(den) { (navPx + overflow).toDp() } + 20.dp
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        val a by animateFloatAsState(if (shown) 1f else 0f, tween(240), label = "sheet")
        var drag by remember { mutableStateOf(0f) }
        Box(Modifier.fillMaxSize().onGloballyPositioned { c ->
                val bottom = c.positionOnScreen().y + c.size.height
                if (screenBottom > 0) overflow = (bottom - screenBottom).coerceIn(0f, 400f)
            }.background(Color.Black.copy(alpha = 0.55f * a)).tap(onDismiss), contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.fillMaxWidth().graphicsLayer { translationY = (1f - a) * 260.dp.toPx() + drag }
                // Pull the sheet down to close it
                .pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { if (drag > 120f) onDismiss() else drag = 0f }, onDragCancel = { drag = 0f }) { ch, dy -> ch.consume(); drag = (drag + dy).coerceAtLeast(0f) } }.clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).background(C.Surface)
                .border(1.dp, C.Hairline, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).tap {}.imePadding().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = bottomPad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(RoundedCornerShape(50)).background(C.Active))
                content()
            }
        }
    }
}

@Composable
private fun SheetField(v: String, on: (String) -> Unit, hint: String) {
    BasicTextField(v, on, singleLine = true, textStyle = T.sans(14), cursorBrush = SolidColor(C.Emerald), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(R2.Ctl)).background(C.Canvas).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).padding(12.dp),
        decorationBox = { inner -> Box { if (v.isEmpty()) Text(hint, style = T.sans(14, color = C.TextMuted)); inner() } })
}

@Composable
private fun SheetButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(R2.Ctl)).background(if (enabled) C.Emerald else C.Elevated).clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, style = T.sans(13, FontWeight.SemiBold, if (enabled) C.Canvas else C.TextMuted))
    }
}


/**
 * The note page (solid sheet, no grid): numbered pictures on top — previews are cropped to 16:9 / 9:16,
 * a tap opens the full picture — then the text. «[1]» in the text shows that picture as a tiny square
 * right in the line; a blank line between paragraphs becomes a fine divider. Tap the text to edit.
 */
@Composable
private fun NoteText(vm: AppViewModel, shots: List<String>, editable: Boolean, body: String, onBody: (String) -> Unit) {
    val urls by signedUrls(vm, shots)
    var editing by remember { mutableStateOf(false) }
    // The field reports «not focused» once when it appears — only a real focus loss ends editing
    var hadFocus by remember { mutableStateOf(false) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    var tfv by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(body, androidx.compose.ui.text.TextRange(body.length))) }
    LaunchedEffect(body) { if (body != tfv.text) tfv = tfv.copy(text = body, selection = androidx.compose.ui.text.TextRange(body.length)) }
    LaunchedEffect(editing) { if (editing) { kotlinx.coroutines.delay(30); runCatching { focus.requestFocus() } } }
    val hint = tr("Причина входа, структура рынка, что чувствовал, вывод…")
    Column(Modifier.fillMaxWidth().heightIn(min = 220.dp)) {
        if (editing && editable) {
            // Formatting bar: wraps the selection (or inserts the markers at the cursor)
            FormatBar { kind -> tfv = applyFormat(tfv, kind); onBody(tfv.text) }
            BasicTextField(tfv, { v -> tfv = v; onBody(v.text) }, textStyle = T.sans(15, color = C.TextPrimary).copy(lineHeight = 22.sp), cursorBrush = SolidColor(C.Emerald),
                visualTransformation = MarkdownLive,
                modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp).focusRequester(focus).onFocusChanged { f -> if (f.isFocused) hadFocus = true else if (hadFocus && editing) { editing = false; hadFocus = false } },
                decorationBox = { inner -> Box { if (tfv.text.isEmpty()) Text(hint, style = T.sans(15, color = C.TextMuted).copy(lineHeight = 22.sp)); inner() } })
        } else Column(Modifier.fillMaxWidth().heightIn(min = 220.dp).then(if (editable) Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { editing = true } else Modifier)) {
            if (body.isBlank()) Text(hint, style = T.sans(15, color = C.TextMuted).copy(lineHeight = 22.sp))
            val list = shots.map { urls[it] ?: localOrNull(it) }
            body.trim().split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }.forEachIndexed { pi, para ->
                if (pi > 0) ParagraphDivider()
                RichParagraph(para, list) { u -> vm.lightbox = u }
            }
        }
    }
}

/** B · I · S · code · quote — small bar above the text while editing */
@Composable
private fun FormatBar(onFormat: (String) -> Unit) {
    Row(Modifier.padding(bottom = 8.dp).clip(RoundedCornerShape(R2.Ctl)).background(C.Surface).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(
            "bold" to androidx.compose.ui.text.AnnotatedString("B", androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)),
            "italic" to androidx.compose.ui.text.AnnotatedString("I", androidx.compose.ui.text.SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)),
            "strike" to androidx.compose.ui.text.AnnotatedString("S", androidx.compose.ui.text.SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)),
            "code" to androidx.compose.ui.text.AnnotatedString("</>"),
            "quote" to androidx.compose.ui.text.AnnotatedString("❝"),
        ).forEach { (k, label) ->
            Box(Modifier.size(34.dp, 28.dp).clip(RoundedCornerShape(6.dp)).clickable { onFormat(k) }, contentAlignment = Alignment.Center) {
                Text(label, style = (if (k == "code") T.mono(11, color = C.TextSecondary) else T.sans(14, color = C.TextSecondary)))
            }
        }
    }
}

private fun applyFormat(v: androidx.compose.ui.text.input.TextFieldValue, kind: String): androidx.compose.ui.text.input.TextFieldValue {
    val t = v.text; val s = v.selection.min; val e = v.selection.max
    if (kind == "quote") {
        val ls = t.lastIndexOf('\n', (s - 1).coerceAtLeast(0)).let { if (s == 0) 0 else if (it < 0) 0 else it + 1 }
        val quoted = t.startsWith("> ", ls)
        val nt = if (quoted) t.removeRange(ls, ls + 2) else t.substring(0, ls) + "> " + t.substring(ls)
        val d = if (quoted) -2 else 2
        return v.copy(text = nt, selection = androidx.compose.ui.text.TextRange((s + d).coerceAtLeast(ls), (e + d).coerceAtLeast(ls)))
    }
    val m = when (kind) { "bold" -> "**"; "italic" -> "*"; "strike" -> "~~"; else -> "`" }
    val nt = t.substring(0, s) + m + t.substring(s, e) + m + t.substring(e)
    return v.copy(text = nt, selection = if (s == e) androidx.compose.ui.text.TextRange(s + m.length) else androidx.compose.ui.text.TextRange(s + m.length, e + m.length))
}

/** **bold**  *italic*  ~~strike~~ (or ~strike~)  `code`  [n] picture */
private val MD_TOKEN = Regex("""\*\*(.+?)\*\*|~~(.+?)~~|~([^~\s][^~]*?)~|`([^`]+)`|\*([^*\s][^*]*?)\*|\[(\d{1,2})]""")

/** Live styling while typing: same characters (cursor positions stay exact), markers dimmed */
private object MarkdownLive : androidx.compose.ui.text.input.VisualTransformation {
    override fun filter(text: androidx.compose.ui.text.AnnotatedString): androidx.compose.ui.text.input.TransformedText {
        val src = text.text
        val out = androidx.compose.ui.text.AnnotatedString.Builder(src)
        val dim = androidx.compose.ui.text.SpanStyle(color = C.TextMuted)
        // Quote lines: grey
        var i = 0
        src.split('\n').forEach { line ->
            if (line.startsWith(">")) { out.addStyle(androidx.compose.ui.text.SpanStyle(color = C.TextSecondary), i, i + line.length); out.addStyle(dim, i, i + 1) }
            i += line.length + 1
        }
        MD_TOKEN.findAll(src).forEach { m ->
            val r = m.range; val st = r.first; val en = r.last + 1
            val g = m.groups
            when {
                g[1] != null -> { out.addStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold), st, en); out.addStyle(dim, st, st + 2); out.addStyle(dim, en - 2, en) }
                g[2] != null -> { out.addStyle(androidx.compose.ui.text.SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough), st + 2, en - 2); out.addStyle(dim, st, st + 2); out.addStyle(dim, en - 2, en) }
                g[3] != null -> { out.addStyle(androidx.compose.ui.text.SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough), st + 1, en - 1); out.addStyle(dim, st, st + 1); out.addStyle(dim, en - 1, en) }
                g[4] != null -> { out.addStyle(androidx.compose.ui.text.SpanStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, background = C.Elevated, color = C.Amber), st, en) }
                g[5] != null -> { out.addStyle(androidx.compose.ui.text.SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), st, en); out.addStyle(dim, st, st + 1); out.addStyle(dim, en - 1, en) }
                g[6] != null -> out.addStyle(androidx.compose.ui.text.SpanStyle(background = C.Emerald.copy(alpha = 0.16f), color = C.Emerald, fontWeight = FontWeight.SemiBold), st, en)
            }
        }
        return androidx.compose.ui.text.input.TransformedText(out.toAnnotatedString(), androidx.compose.ui.text.input.OffsetMapping.Identity)
    }
}

/** Inline markdown → styled text; «[n]» in a line becomes a tiny square of picture n */
private fun androidx.compose.ui.text.AnnotatedString.Builder.appendMd(text: String, urls: List<String?>, inline: MutableMap<String, androidx.compose.foundation.text.InlineTextContent>) {
    var last = 0
    MD_TOKEN.findAll(text).forEach { m ->
        append(text.substring(last, m.range.first))
        val g = m.groups
        when {
            g[1] != null -> withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)) { appendMd(g[1]!!.value, urls, inline) }
            g[2] != null || g[3] != null -> withStyle(androidx.compose.ui.text.SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough, color = C.TextSecondary)) { appendMd((g[2] ?: g[3])!!.value, urls, inline) }
            g[4] != null -> withStyle(androidx.compose.ui.text.SpanStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, background = C.Elevated, color = C.Amber, fontSize = 13.sp)) { append(" " + g[4]!!.value + " ") }
            g[5] != null -> withStyle(androidx.compose.ui.text.SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)) { appendMd(g[5]!!.value, urls, inline) }
            g[6] != null -> {
                val n = g[6]!!.value.toInt(); val url = urls.getOrNull(n - 1)
                if (url != null) {
                    val id = "img$n"
                    appendInlineContent(id, "[$n]")
                    inline[id] = androidx.compose.foundation.text.InlineTextContent(androidx.compose.ui.text.Placeholder(20.sp, 20.sp, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter)) {
                        AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)).border(1.dp, C.Hairline, RoundedCornerShape(3.dp)))
                    }
                } else append(m.value)
            }
        }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

/** Pictures: 16:9 in a swipeable full-width strip, 9:16 as tall tiles under it; each numbered (1, 2, 3…) */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShotsBlock(vm: AppViewModel, shots: List<String>, autoDone: Int?, uploading: Int, editable: Boolean, onRemove: (String) -> Unit) {
    val urls by signedUrls(vm, shots)
    val portrait = remember { mutableStateMapOf<String, Boolean>() }
    val land = shots.filter { portrait[it] != true }
    val port = shots.filter { portrait[it] == true }
    val number = { p: String -> shots.indexOf(p) + 1 }
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        val pending = (autoDone?.let { 4 - it } ?: 0).coerceAtLeast(0) + uploading
        if (land.isNotEmpty() || pending > 0) {
            val st = rememberLazyListState()
            LazyRow(Modifier.fillMaxWidth().padding(top = 12.dp), state = st, flingBehavior = rememberSnapFlingBehavior(st), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(land, key = { it }) { s ->
                    Column(Modifier.fillParentMaxWidth(), horizontalAlignment = Alignment.End) {
                        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(R2.Card)).background(C.Surface).border(1.dp, C.Hairline, RoundedCornerShape(R2.Card))) {
                            AsyncImage(urls[s] ?: localOrNull(s), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clickable { (urls[s] ?: localOrNull(s))?.let { vm.lightbox = it } },
                                onSuccess = { r -> val d = r.result.image; if (d.height > d.width) portrait[s] = true })
                            if (editable) RemoveDot(Modifier.align(Alignment.TopEnd)) { onRemove(s) }
                        }
                        Text("${number(s)}", style = T.mono(10, color = C.TextMuted), modifier = Modifier.padding(top = 3.dp, end = 4.dp))
                    }
                }
                items(pending) {
                    Box(Modifier.fillParentMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(R2.Card)).background(C.Surface).border(1.dp, C.Hairline, RoundedCornerShape(R2.Card)), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Spinner(18.dp)
                            Text(if (autoDone != null) tr("Создаю скриншоты {n}/4", "n" to autoDone) else tr("Загрузка…"), style = T.sans(11, color = C.TextSecondary), modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }
            if (land.size + pending > 1) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) {
                repeat(land.size + pending) { i -> Box(Modifier.padding(horizontal = 2.dp).size(if (i == st.firstVisibleItemIndex) 14.dp else 5.dp, 5.dp).clip(RoundedCornerShape(50)).background(if (i == st.firstVisibleItemIndex) C.Emerald else C.Active)) }
            }
        }
        if (port.isNotEmpty()) LazyRow(Modifier.fillMaxWidth().padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(port, key = { "p$it" }) { s ->
                Column(horizontalAlignment = Alignment.End) {
                    Box(Modifier.height(170.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(R2.Card)).background(C.Surface).border(1.dp, C.Hairline, RoundedCornerShape(R2.Card))) {
                        AsyncImage(urls[s] ?: localOrNull(s), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clickable { (urls[s] ?: localOrNull(s))?.let { vm.lightbox = it } })
                        if (editable) RemoveDot(Modifier.align(Alignment.TopEnd)) { onRemove(s) }
                    }
                    Text("${number(s)}", style = T.mono(10, color = C.TextMuted), modifier = Modifier.padding(top = 3.dp, end = 4.dp))
                }
            }
        }
    }
}

/** Fine centred divider between paragraphs */
@Composable
private fun ParagraphDivider() {
    Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth(0.5f).height(1.dp).background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Transparent, C.Active, Color.Transparent))))
        Box(Modifier.size(4.dp).clip(CircleShape).background(C.Active))
    }
}

/**
 * A paragraph, line by line:
 *  «> text»  → grey quote with a vertical bar on the left;
 *  «[n] text» at the start of a line → square picture n with the text as its caption beside it;
 *  otherwise inline markdown (bold, italic, strike, code, tiny [n] thumbnails).
 */
@Composable
private fun RichParagraph(text: String, urls: List<String?>, onOpen: (String) -> Unit) {
    val base = T.sans(15, color = C.TextPrimary).copy(lineHeight = 23.sp)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Consecutive quote lines form one block
        val blocks = mutableListOf<Pair<Boolean, MutableList<String>>>()
        text.split('\n').forEach { l -> val q = l.trimStart().startsWith(">"); if (blocks.lastOrNull()?.first == q && q) blocks.last().second += l else blocks += q to mutableListOf(l) }
        blocks.forEach { (quote, lines) ->
            if (quote) Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(vertical = 2.dp)) {
                Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(C.Active))
                MdText(lines.joinToString("\n") { it.trimStart().removePrefix(">").removePrefix(" ") }, urls, base.copy(color = C.TextSecondary), Modifier.padding(start = 10.dp))
            } else lines.forEach { line ->
                val lead = Regex("^\\s*\\[(\\d{1,2})]\\s*(.*)$").find(line)
                val url = lead?.let { urls.getOrNull(it.groupValues[1].toInt() - 1) }
                if (lead != null && url != null) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(R2.Ctl)).background(C.Surface).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).clickable { onOpen(url) }) {
                        AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Text(lead.groupValues[1], style = T.mono(9, FontWeight.SemiBold, C.TextPrimary), modifier = Modifier.align(Alignment.BottomStart).padding(3.dp).clip(RoundedCornerShape(3.dp)).background(C.Canvas.copy(alpha = 0.75f)).padding(horizontal = 4.dp))
                    }
                    MdText(lead.groupValues[2], urls, base.copy(color = C.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp), Modifier.padding(start = 10.dp).weight(1f))
                } else if (line.isNotEmpty()) MdText(line, urls, base)
            }
        }
    }
}

@Composable
private fun MdText(text: String, urls: List<String?>, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    val inline = remember(text, urls) { mutableMapOf<String, androidx.compose.foundation.text.InlineTextContent>() }
    val annotated = remember(text, urls) { androidx.compose.ui.text.buildAnnotatedString { appendMd(text, urls, inline) } }
    Text(annotated, inlineContent = inline, style = style, modifier = modifier)
}
