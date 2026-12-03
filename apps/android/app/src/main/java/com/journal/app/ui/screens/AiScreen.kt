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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.windowInsetsPadding
import com.journal.app.data.remote.ConversationDto
import com.journal.app.data.remote.UiBlock
import com.journal.app.domain.Fmt
import com.journal.app.i18n.tr
import com.journal.app.ui.AiMsg
import com.journal.app.ui.AppViewModel
import com.journal.app.ui.Delivery
import com.journal.app.ui.chart.NativeChart
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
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
                Text(if (ai.msgs.isEmpty()) "" else ai.convs.firstOrNull { it.id == ai.active }?.title.orEmpty(), style = T.ai(12, FontWeight.Medium, C.TextSecondary), modifier = Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, textAlign = TextAlign.Center)
                IconBtn(Ic.SquarePen, tr("Чати нав")) { ai.newChat(); input = ""; image = null }
            }
            when {
                ai.loadingConv && ai.msgs.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Spinner(20.dp) }
                ai.msgs.isEmpty() -> Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    // The sign-in screen's living market, smaller and dimmed, above the greeting
                    Box(Modifier.fillMaxWidth(0.86f).height(132.dp)) { MarketScene(Modifier.fillMaxSize(), liveAt = 0.86f, slots = 34, top = 0.02f, bottom = 0.98f, vignette = false, dim = 0.30f, grid = false) }
                    WaveText(tr("Хуш омадед. Таҳлили савдоро оғоз кунед."), Modifier.padding(top = 22.dp))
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
                var focused by remember { mutableStateOf(false) }
                val glow by animateColorAsState(if (focused) C.Emerald.copy(alpha = 0.55f) else C.Hairline, tween(220), label = "glow")
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(C.Surface).border(1.dp, glow, RoundedCornerShape(24.dp)).padding(horizontal = 6.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(C.Elevated).clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, contentAlignment = Alignment.Center) {
                            Icon(Ic.Plus, tr("Иловаи файл"), tint = C.TextSecondary, modifier = Modifier.size(17.dp))
                        }
                        Box(Modifier.weight(1f).heightIn(min = 34.dp, max = 140.dp).padding(horizontal = 10.dp, vertical = 7.dp), contentAlignment = Alignment.CenterStart) {
                            if (input.isEmpty()) Text(tr("Савол ё таҳлил..."), style = T.ai(14, color = C.TextMuted))
                            BasicTextField(input, { input = it.take(8000) }, textStyle = T.ai(14).copy(lineHeight = 20.sp), cursorBrush = SolidColor(C.Emerald), modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused })
                        }
                        val canSend = ai.streaming || input.isNotBlank() || image != null
                        val sendBg by animateColorAsState(if (canSend) C.Emerald else C.Elevated, tween(180), label = "send")
                        Box(Modifier.size(34.dp).clip(CircleShape).background(sendBg).clickable(enabled = canSend) { if (ai.streaming) ai.stop() else send() }, contentAlignment = Alignment.Center) {
                            Icon(if (ai.streaming) Ic.Stop else Ic.ArrowUp, if (ai.streaming) tr("Бас") else tr("Фиристодан"), tint = if (canSend) C.Canvas else C.TextMuted, modifier = Modifier.size(if (ai.streaming) 12.dp else 16.dp))
                        }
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
            Text(tr("Таърихи чатҳо"), style = T.ai(13, FontWeight.SemiBold), modifier = Modifier.weight(1f))
        }
        val f = ai.convs.filter { q.isBlank() || it.title.contains(q, true) }.groupBy { Fmt.dayIso(it.updatedAt, vm.tz) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            if (f.isEmpty()) item { Text(tr("Чат ёфт нашуд"), style = T.ai(12, color = C.TextMuted), modifier = Modifier.padding(24.dp)) }
            f.forEach { (day, items) ->
                item(key = "h$day") {
                    // Today / Yesterday / date — like the trades menu
                    val today = Fmt.todayIso(vm.tz); val yest = java.time.LocalDate.parse(today).minusDays(1).toString()
                    val label = when (day) { today -> tr("Сегодня"); yest -> tr("Вчера"); else -> Fmt.dateHeader(items.first().updatedAt, vm.tz) }
                    DateHeader(label.uppercase(), day == today)
                }
                items(items, key = { it.id }) { c -> SwipeRow(onDelete = { ai.remove(c.id) }) { ConvRow(c, c.id == ai.active, vm.tz) { onOpen(c.id) } } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(R2.Ctl)).background(C.Canvas).padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.Search, null, tint = C.TextMuted, modifier = Modifier.size(14.dp))
            Box(Modifier.weight(1f).padding(start = 8.dp)) {
                if (q.isEmpty()) Text(tr("Ҷустуҷӯ дар таърих..."), style = T.ai(12, color = C.TextMuted))
                BasicTextField(q, onQ, singleLine = true, textStyle = T.ai(12), cursorBrush = SolidColor(C.Emerald), modifier = Modifier.fillMaxWidth())
            }
            if (q.isNotEmpty()) Icon(Ic.X, null, tint = C.TextMuted, modifier = Modifier.size(14.dp).tap { onQ("") })
        }
    }
}

@Composable
private fun ConvRow(c: ConversationDto, active: Boolean, tz: String, onClick: () -> Unit) {
    val strong = active || c.unread
    Box(Modifier.fillMaxWidth().background(if (active) androidx.compose.ui.graphics.lerp(C.Surface, C.Elevated, 0.75f) else C.Surface).clickable(onClick = onClick).hairlineBottom()) {
        if (active) Box(Modifier.width(2.dp).height(54.dp).background(C.Emerald))
        Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.title, style = T.ai(13, if (strong) FontWeight.Medium else FontWeight.Normal, if (strong) C.TextPrimary else C.TextSecondary), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(Fmt.time(c.updatedAt, tz), style = T.mono(10, color = C.TextMuted), modifier = Modifier.padding(top = 3.dp))
            }
            when {
                c.status == "generating" || c.status == "stopping" -> Box(Modifier.padding(start = 8.dp)) { PulseDot(C.TextSecondary) }
                c.unread -> Box(Modifier.padding(start = 8.dp).size(7.dp).clip(CircleShape).background(C.Emerald))
            }
        }
    }
}

/**
 * Swipe ба рост: блоки сурх аз чап зоҳир мешавад ва ангуштро 1:1 пайгирӣ мекунад.
 * Агар то охир (>55% паҳно) ё бо суръат (>0.6 px/ms) кашида шавад — нест мешавад; вагарна бо пружина бармегардад.
 */
@Composable
internal fun SwipeRow(onDelete: (cancel: () -> Unit) -> Unit, shape: androidx.compose.ui.graphics.Shape = androidx.compose.ui.graphics.RectangleShape,
    /** Two-stage swipe: half way → this action (amber «Закрыть»), all the way → delete (red) */
    onHalf: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val offset = remember { Animatable(0f) }
    var width by remember { mutableStateOf(1f) }
    var removed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val slop = LocalViewConfiguration.current.touchSlop
    val del by rememberUpdatedState(onDelete)
    val progress = (offset.value / width).coerceIn(0f, 1f)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // A tick when the delete point is crossed, and one more when the row goes
    val armedNow = progress > (if (onHalf != null) 0.6f else 0.55f)
    LaunchedEffect(armedNow) { if (armedNow) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
    Box(Modifier.fillMaxWidth().clip(shape).onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }.pointerInput(Unit) {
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
            val halfCb = onHalf
            if (halfCb != null && x < width * 0.6f && x > width * 0.22f) {
                // Half swipe: spring back and ask to close
                scope.launch { offset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)) }
                halfCb()
            } else if (if (halfCb != null) x >= width * 0.6f else (x > width * 0.55f || (v > 0.6f && x > width * 0.12f))) {
                removed = true
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                scope.launch {
                    offset.animateTo(width, tween((260 - v * 60).roundToInt().coerceIn(120, 260), easing = FastOutSlowInEasing))
                    // cancel() → the row springs back (e.g. the user declined the confirmation)
                    del { removed = false; scope.launch { offset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)) } }
                }
            } else scope.launch { offset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)) }
        }
    }) {
        // Блоки сурх бо нишонаи сабад; ҳарчи бештар кашида шавад, ҳамон қадар равшантар
        // Red block under the row: «Удалить» → morphs into ✓ when dragged almost to the end
        val twoStage = onHalf != null
        val armed = progress > (if (twoStage) 0.6f else 0.55f)
        // Two-stage: amber «Закрыть» until 60 %, then red «Удалить»
        val stage = if (!twoStage) 2 else if (armed) 2 else 1
        val bg by androidx.compose.animation.animateColorAsState(if (stage == 1) C.Amber else C.Danger, tween(160), label = "swipeBg")
        Box(Modifier.matchParentSize().background(bg.copy(alpha = 0.35f + 0.65f * progress)).padding(start = 18.dp), contentAlignment = Alignment.CenterStart) {
            AnimatedContent(stage to (armed && !twoStage), transitionSpec = { (fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.6f)) togetherWith (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.6f)) }, label = "del") { (st, a) ->
                if (a) Icon(Ic.Check, tr("Удалить"), tint = C.TextPrimary, modifier = Modifier.size(18.dp))
                else Text(if (st == 1) tr("Закрыть") else tr("Удалить"), style = T.ai(12, FontWeight.SemiBold, if (st == 1) C.Canvas else C.TextPrimary))
            }
        }
        Box(Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}

/**
 * Trade row swipe: pulling right moves the whole row off to the right and leaves two blocks split by a hairline —
 * «Удалить» (red) and «Закрыть» (amber, only for an open trade). Pull left or tap the row edge to bring it back.
 */
@Composable
internal fun RevealRow(open: Boolean, onOpenChange: (Boolean) -> Unit, onDelete: () -> Unit, onClose: (() -> Unit)?, content: @Composable () -> Unit) {
    val offset = remember { Animatable(0f) }
    var width by remember { mutableStateOf(1f) }
    val scope = rememberCoroutineScope()
    val slop = LocalViewConfiguration.current.touchSlop
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val change by rememberUpdatedState(onOpenChange)
    val springBack = spring<Float>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)
    LaunchedEffect(open, width) {
        if (open) offset.animateTo(width, tween(240, easing = FastOutSlowInEasing)) else offset.animateTo(0f, springBack)
    }
    val progress = (offset.value / width).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val vt = VelocityTracker().apply { addPointerInputChange(down) }
            var dx = 0f; var dy = 0f; var locked = false
            val start = offset.value
            // While open the blocks take the taps; a drag anywhere still moves the row back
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
            val toOpen = if (start > width / 2) !(x < width * 0.7f || v < -0.6f) else (x > width * 0.3f || v > 0.6f)
            if (toOpen) {
                if (!open) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                scope.launch { offset.animateTo(width, tween(200, easing = FastOutSlowInEasing)) }
            } else scope.launch { offset.animateTo(0f, springBack) }
            if (toOpen != open) change(toOpen)
        }
    }) {
        // The blocks under the row: equal halves split by a hairline (one full block for a closed trade)
        Row(Modifier.matchParentSize().graphicsLayer { alpha = (progress * 1.6f).coerceAtMost(1f) }.background(C.Canvas)) {
            Box(Modifier.weight(1f).fillMaxHeight().background(C.Danger.copy(alpha = 0.16f)).clickable { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onDelete() }, contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.Ban, null, tint = C.Danger, modifier = Modifier.size(14.dp))
                    Text("  " + tr("Удалить").uppercase(), style = T.mono(12, FontWeight.SemiBold, C.Danger))
                }
            }
            if (onClose != null) {
                Box(Modifier.width(1.dp).fillMaxHeight().background(C.Hairline))
                Box(Modifier.weight(1f).fillMaxHeight().background(C.Amber.copy(alpha = 0.16f)).clickable { onClose() }, contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ic.X, null, tint = C.Amber, modifier = Modifier.size(14.dp))
                        Text("  " + tr("Закрыть").uppercase(), style = T.mono(12, FontWeight.SemiBold, C.Amber))
                    }
                }
            }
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
            if (m.content.isNotEmpty()) Text(m.content, style = T.ai(14).copy(lineHeight = 21.sp), modifier = Modifier.clip(shape).background(C.Elevated).border(1.dp, C.Hairline, shape).padding(horizontal = 14.dp, vertical = 9.dp))
        }
        Row(Modifier.padding(top = 5.dp, end = 2.dp).height(12.dp), verticalAlignment = Alignment.CenterVertically) {
            when (m.delivery) {
                Delivery.Sending -> Spinner(10.dp, C.TextMuted, 1.2.dp)
                Delivery.Sent -> Icon(Ic.Check, tr("Фиристода шуд"), tint = C.TextMuted, modifier = Modifier.size(12.dp))
                Delivery.Failed -> Text(tr("Фиристода нашуд"), style = T.ai(10, color = C.Danger))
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
        m.status?.let { Row(verticalAlignment = Alignment.CenterVertically) { Spinner(11.dp, C.TextSecondary, 1.2.dp); Text("  $it", style = T.ai(12, color = C.TextSecondary)) } }
        if (m.pending && m.content.isEmpty() && m.status == null) TypingDots()
        if (m.content.isNotEmpty()) {
            // Smooth progressive reveal: catches up faster when far behind, never jumps
            LaunchedEffect(m) {
                while (true) {
                    val target = m.content.length
                    if (m.shown < target) m.shown = (m.shown + maxOf(2, (target - m.shown) / 12)).coerceAtMost(target)
                    else if (!m.pending) break
                    delay(16)
                }
            }
            Markdown(m.content.take(m.shown.coerceAtLeast(0)))
        }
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
                    Text(it2.label, style = T.ai(10, color = C.TextSecondary))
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
            var full by remember { mutableStateOf(false) }
            val ct = ChartTrade(t.direction, t.entry, t.exit, t.sl, t.tp, t.pnl, t.openedAt, t.closedAt)
            Box(Modifier.fillMaxWidth().height(200.dp)) {
                NativeChart(b.candles, ct, b.decimals, true, null, "ai-${t.id}-${b.timeframe}", vm.tz, onTap = {}, modifier = Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 6.dp).size(28.dp).clip(RoundedCornerShape(R2.Ctl)).background(C.Canvas.copy(alpha = 0.7f)).tap { full = true }, contentAlignment = Alignment.Center) {
                    Icon(Ic.Maximize2, tr("Калон кардан"), tint = C.TextSecondary, modifier = Modifier.size(14.dp))
                }
            }
            if (full) FullscreenChart(b, ct, vm) { full = false }
            Row(Modifier.fillMaxWidth().clickable { vm.select(t.id) }.padding(8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.ExternalLink, null, tint = C.TextSecondary, modifier = Modifier.size(12.dp)); Text("  " + tr("Кушодани савдо"), style = T.ai(11, color = C.TextSecondary))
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
                    Icon(Ic.ShieldAlert, null, tint = col, modifier = Modifier.size(16.dp)); Text("  ${b.title}", style = T.ai(12, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                    Text("${when (b.level) { "high" -> tr("Баланд"); "medium" -> tr("Миёна"); else -> tr("Паст") }} ${b.score}", style = T.mono(11, color = col), modifier = Modifier.border(1.dp, col.copy(alpha = 0.4f), RoundedCornerShape(R2.Pill)).padding(horizontal = 8.dp, vertical = 2.dp))
                }
                ThinBar(b.score / 100f, col)
                b.reasons.forEach { Text("•  $it", style = T.ai(12, color = C.TextSecondary)) }
                Text(b.suggestion, style = T.ai(12), modifier = Modifier.padding(top = 4.dp))
            }
        }
        is UiBlock.SimilarityCards -> Column(Modifier.fillMaxWidth().surface()) {
            Row(Modifier.fillMaxWidth().hairlineBottom().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Ic.ScanSearch, null, tint = C.Emerald, modifier = Modifier.size(14.dp)); Text("  " + tr("Сетапҳои монанд"), style = T.ai(12, FontWeight.SemiBold)) }
            b.items.forEach { SimilarRow(it, vm.tz) { vm.select(it.id) } }
        }
    }
}

/** AI mark: soft breathing ring + slowly rotating sparkle */
@Composable
fun AiOrb(size: androidx.compose.ui.unit.Dp) {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "orb")
    val rot by inf.animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(tween(9000, easing = androidx.compose.animation.core.LinearEasing)), label = "rot")
    val pulse by inf.animateFloat(0.86f, 1.06f, androidx.compose.animation.core.infiniteRepeatable(tween(1600, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "p")
    val tw by inf.animateFloat(0.35f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(900), androidx.compose.animation.core.RepeatMode.Reverse), label = "tw")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            drawCircle(C.Emerald.copy(alpha = 0.10f * pulse), r * pulse)
            drawCircle(C.Emerald.copy(alpha = 0.35f), r * 0.78f * pulse, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            // orbiting dot
            val a = Math.toRadians(rot.toDouble())
            drawCircle(C.Emerald.copy(alpha = tw), 1.6.dp.toPx(), androidx.compose.ui.geometry.Offset(center.x + (r * 0.78f * pulse) * kotlin.math.cos(a).toFloat(), center.y + (r * 0.78f * pulse) * kotlin.math.sin(a).toFloat()))
        }
        Icon(Ic.Sparkles, null, tint = C.Emerald, modifier = Modifier.size(size * 0.46f).graphicsLayer { rotationZ = rot / 8f; scaleX = pulse; scaleY = pulse })
    }
}

/** Letters rise and fall one after another, then the line rests 4 seconds — forever */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun WaveText(text: String, modifier: Modifier = Modifier) {
    val anim = remember { Animatable(-1f) }
    LaunchedEffect(text) {
        while (true) {
            anim.snapTo(-1f)
            anim.animateTo(text.length + 3f, tween(text.length * 55 + 500, easing = androidx.compose.animation.core.LinearEasing))
            delay(4000)
        }
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.foundation.layout.FlowRow(modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.Center) {
        text.split(" ").forEachIndexed { wi, word ->
            val offset = text.split(" ").take(wi).sumOf { it.length + 1 }
            Row {
                word.forEachIndexed { ci, ch ->
                    val d = anim.value - (offset + ci)
                    val lift = if (d in 0f..2f) kotlin.math.sin(d / 2f * Math.PI).toFloat() else 0f
                    Text(ch.toString(), style = T.ai(16, FontWeight.Medium, androidx.compose.ui.graphics.lerp(C.TextPrimary, C.Emerald, lift)), modifier = Modifier.graphicsLayer { translationY = -lift * with(density) { 6.dp.toPx() } })
                }
                if (wi < text.split(" ").size - 1) Text(" ", style = T.ai(16, FontWeight.Medium))
            }
        }
    }
}

/** Full-screen chart from the AI chat (pan / zoom like the main chart), without leaving the chat */
@Composable
private fun FullscreenChart(b: UiBlock.InlineChart, ct: ChartTrade, vm: AppViewModel, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(C.Canvas)) {
            Row(Modifier.fillMaxWidth().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars).height(48.dp).hairlineBottom().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${b.symbol} ", style = T.mono(12, FontWeight.SemiBold)); Text(ct.direction, style = T.mono(12, color = if (ct.direction == "BUY") C.Emerald else C.Danger))
                Text("  ${b.timeframe}", style = T.mono(11, color = C.TextSecondary), modifier = Modifier.weight(1f))
                IconBtn(Ic.Minimize2, tr("Хурд кардан"), size = 18.dp, onClick = onClose)
            }
            NativeChart(b.candles, ct, b.decimals, true, null, "aifs-${b.symbol}-${b.timeframe}", vm.tz, onTap = {}, modifier = Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.navigationBars))
        }
    }
}
