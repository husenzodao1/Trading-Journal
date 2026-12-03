package com.journal.app.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.journal.app.domain.Candle
import com.journal.app.domain.Fmt
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.T
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.pow
import androidx.compose.animation.core.animateFloat

@Serializable
data class ChartTrade(val direction: String, val entry: Double, val exit: Double?, val sl: Double?, val tp: Double?, val pnl: Double, val openedAt: Long, val closedAt: Long?, val pending: Boolean = false)

/** A pending limit order: grey line, always visible */
data class PendingLine(val id: String, val direction: String, val price: Double, val sl: Double?, val tp: Double?)

/** bar — tapped candle; near — tap near entry/exit markers; price — price at the tap; pending — tapped limit line */
data class TapEvent(val bar: Candle? = null, val near: Boolean = false, val price: Double? = null, val pending: PendingLine? = null, val entry: Boolean = false)

/**
 * Native Compose candlestick chart:
 *  • one finger drags in both directions (time ↔, price ↕); drag on the price axis scales prices;
 *  • two fingers zoom (horizontal span → time, vertical span → price); double tap → auto-fit;
 *  • deliberate tap (< 6dp, < 300ms) reports the candle or the limit line under the finger;
 *  • BUY/SELL + EXIT markers, ENTRY/EXIT/SL/TP lines (levels), grey LIMIT lines (always).
 */
@Composable
fun NativeChart(
    candles: List<Candle>, trade: ChartTrade?, decimals: Int, levels: Boolean, visible: Int?, fitKey: Any?,
    tz: String, onTap: (TapEvent) -> Unit, modifier: Modifier = Modifier, interactive: Boolean = true,
    pending: List<PendingLine> = emptyList(), selectedPending: String? = null,
    /** Time of the tapped candle — a small bouncing arrow marks it */
    marked: Long? = null,
    /** Called when the user scrolls near the oldest loaded candle (load more history) */
    onNeedOlder: (() -> Unit)? = null,
    /** Entry time to centre on when fitting (a past trade is shown with its entry in view) */
    focus: Long? = null,
    /** Floating PnL of the open trade, shown in a small block left of the ENTRY label */
    livePnl: Double? = null,
    /** Open trade: drag the ENTRY line up/down to set SL / TP (kind = "sl" | "tp") */
    onLevelSet: ((kind: String, price: Double) -> Unit)? = null,
    /** A moved SL / TP waiting for confirmation: drawn as if still being dragged */
    heldLevel: Pair<String, Double>? = null,
    /** Drawing tools (pencil next to the fullscreen icon); drawings are saved per this key (the pair) */
    drawKey: String? = null,
) {
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    val slop = LocalViewConfiguration.current.touchSlop
    val tapSlop = with(density) { 6.dp.toPx() }
    val edge = with(density) { 20.dp.toPx() }
    val lineHit = with(density) { 14.dp.toPx() }
    val raw = if (visible != null) candles.take(visible.coerceIn(1, candles.size)) else candles
    // Live tick: the last candle glides to the new price instead of jumping
    val lastAnim = remember { androidx.compose.animation.core.Animatable(0f) }
    val target = raw.lastOrNull()?.close ?: 0.0
    var base by remember { androidx.compose.runtime.mutableDoubleStateOf(target) }
    var goal by remember { androidx.compose.runtime.mutableDoubleStateOf(target) }
    LaunchedEffect(target, raw.lastOrNull()?.time) {
        val same = abs(goal - target) < 1e-12
        if (!same) {
            base = if (raw.size == candles.size && visible == null) base + (goal - base) * lastAnim.value else target
            goal = target; lastAnim.snapTo(0f); lastAnim.animateTo(1f, androidx.compose.animation.core.tween(450))
        }
    }
    val data = if (raw.isNotEmpty() && visible == null && lastAnim.isRunning) {
        val c = raw.last(); val v = base + (goal - base) * lastAnim.value
        raw.dropLast(1) + c.copy(close = v, high = max(c.high, v), low = min(c.low, v))
    } else raw
    val dataNow by rememberUpdatedState(data)
    val tradeNow by rememberUpdatedState(trade)
    val pendingNow by rememberUpdatedState(pending)
    val levelsNow by rememberUpdatedState(levels)
    val tapCb by rememberUpdatedState(onTap)
    val levelCb by rememberUpdatedState(onLevelSet)
    /** Level being dragged from the entry line: kind + price (null when idle) */
    var dragLevel by remember { mutableStateOf<Pair<String, Double>?>(null) }
    val scope = rememberCoroutineScope()
    val livePnlNow by rememberUpdatedState(livePnl)
    val decNow by rememberUpdatedState(decimals)
    // ── Drawing tools ──
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var drawings by remember(drawKey) { mutableStateOf(drawKey?.let { DrawingStore.load(ctx, it) } ?: emptyList()) }
    fun persist(l: List<Drawing>) { drawings = l; drawKey?.let { DrawingStore.save(ctx, it, l) } }
    var toolsOpen by remember { mutableStateOf(false) }
    var tool by remember { mutableStateOf<String?>(null) }          // tool being placed
    var cursor by remember { mutableStateOf<Offset?>(null) }        // crosshair (px); null → centre
    var firstPt by remember { mutableStateOf<DPoint?>(null) }       // first point of a 2-point tool
    var selectedDraw by remember { mutableStateOf<String?>(null) }
    val handleHit = with(density) { 22.dp.toPx() }

    var barsVisible by remember { mutableFloatStateOf(80f) }
    var rightIdx by remember { mutableFloatStateOf(0f) }
    var yShift by remember { mutableFloatStateOf(0f) }   // fraction of the auto range (+ = content moves down)
    var yScale by remember { mutableFloatStateOf(1f) }   // > 1 = zoomed out in price
    var lastTap by remember { mutableLongStateOf(0L) }
    fun fit() {
        barsVisible = min(max(30f, candles.size.toFloat()), 90f); rightIdx = candles.size - 1f + 3f; yShift = 0f; yScale = 1f
        focus?.let { f -> val ei = candles.indexOfLast { it.time <= f }; if (ei >= 0 && ei < rightIdx - barsVisible * 0.85f) rightIdx = (ei + barsVisible * 0.45f).coerceAtMost(candles.size - 1f + 3f) }
    }
    LaunchedEffect(fitKey) { fit() }
    // Older history prepended to the SAME series → shift the view so it stays put.
    // A new pair / timeframe (other candles) never shifts: the view is fitted instead.
    var firstTime by remember(fitKey) { androidx.compose.runtime.mutableLongStateOf(0L) }
    LaunchedEffect(fitKey, data.firstOrNull()?.time) {
        val ft = data.firstOrNull()?.time ?: return@LaunchedEffect
        if (firstTime != 0L && ft < firstTime) {
            val added = data.indexOfFirst { it.time == firstTime }
            if (added > 0) rightIdx += added
        }
        firstTime = ft
    }
    LaunchedEffect(data.size) { if (rightIdx >= data.size - 4) rightIdx = data.size - 1f + 3f }
    val olderCb by rememberUpdatedState(onNeedOlder)
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { rightIdx - barsVisible }.collect { leftIdx -> if (leftIdx < 12f) olderCb?.invoke() }
    }
    // Bounce of the tap arrow
    val bounce by androidx.compose.animation.core.rememberInfiniteTransition(label = "arrow").animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(650, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "b")

    val axisW = with(density) { 58.dp.toPx() }
    val timeH = with(density) { 18.dp.toPx() }

    androidx.compose.foundation.layout.Box(modifier.fillMaxSize()) {
    Canvas(
        Modifier.fillMaxSize().then(if (!interactive) Modifier else Modifier.pointerInput(drawKey) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.position.x < edge) return@awaitEachGesture // left edge stays for the drawer
                val onAxis = down.position.x > size.width - axisW
                val t0 = System.currentTimeMillis()
                fun geo(): PlotGeo {
                    val (lo0, hi0) = priceRange(dataNow, tradeNow, levelsNow, barsVisible, rightIdx, yShift, yScale)
                    return PlotGeo(dataNow, size.width - axisW, size.height - timeH, lo0, hi0, rightIdx, barsVisible)
                }
                // 1) Placing a drawing: one finger steers the crosshair (relative, precise), a tap fixes a point
                val placing = tool
                if (placing != null && !onAxis) {
                    var movedP = 0f; var multi = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.count { it.pressed } >= 2) multi = true
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        val d = ch.positionChange()
                        movedP += abs(d.x) + abs(d.y)
                        if (!multi && movedP > tapSlop * 0.5f) {
                            val g = geo(); val c = cursor ?: Offset(g.plotW / 2f, g.plotH / 2f)
                            cursor = Offset((c.x + d.x).coerceIn(0f, g.plotW), (c.y + d.y).coerceIn(0f, g.plotH))
                            ch.consume()
                        }
                    }
                    if (!multi && movedP < tapSlop && System.currentTimeMillis() - t0 < 450) {
                        val g = geo(); val pt = g.point(cursor ?: Offset(g.plotW / 2f, g.plotH / 2f))
                        val first = firstPt
                        val id = java.util.UUID.randomUUID().toString()
                        when {
                            DrawTools.onePoint(placing) -> { persist(drawings + Drawing(id, placing, pt)); selectedDraw = id; tool = null; cursor = null }
                            first == null -> firstPt = pt
                            else -> { persist(drawings + Drawing(id, placing, first, pt)); selectedDraw = id; tool = null; cursor = null; firstPt = null }
                        }
                    }
                    return@awaitEachGesture
                }
                // 2) Selected drawing: drag a handle (point) or the whole drawing
                val selD = drawings.firstOrNull { it.id == selectedDraw }
                if (selD != null && !onAxis) {
                    val g = geo()
                    val hs = handles(selD, g)
                    val hIdx = hs.indexOfFirst { hypot(it.x - down.position.x, it.y - down.position.y) < handleHit }
                    if (hIdx >= 0 || hitDistance(selD, down.position, g) < lineHit) {
                        val sa = g.at(selD.a); val sb = selD.b?.let { g.at(it) }
                        var movedE = 0f
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            movedE += abs(ch.positionChange().x) + abs(ch.positionChange().y)
                            if (movedE > slop * 0.5f) {
                                ch.consume()
                                val g2 = geo(); val dl = ch.position - down.position
                                val cur = when (hIdx) {
                                    0 -> selD.copy(a = g2.point(sa + dl))
                                    1 -> selD.copy(b = sb?.let { g2.point(it + dl) })
                                    else -> selD.copy(a = g2.point(sa + dl), b = sb?.let { g2.point(it + dl) })
                                }
                                drawings = drawings.map { if (it.id == cur.id) cur else it }
                            }
                        }
                        if (movedE > slop * 0.5f) persist(drawings)
                        else if (hIdx < 0) selectedDraw = null // tap on the selected drawing → deselect
                        return@awaitEachGesture
                    }
                }
                // Grabbing the ENTRY label of an open trade (only the label box, not the whole line) → set SL / TP by dragging
                val trd = tradeNow
                val grabEntry = run {
                    if (onAxis || trd == null || trd.pending || trd.closedAt != null || levelCb == null) return@run false
                    val g = geo()
                    val ye = g.y(trd.entry)
                    val lab = tm.measure("ENTRY " + String.format(Locale.US, "%.${decNow}f", trd.entry), T.mono(9))
                    val pnlW = livePnlNow?.let { tm.measure("+$" + String.format(Locale.US, "%,.2f", abs(it)), T.mono(9)).size.width + 16f } ?: 0f
                    val left = g.plotW - lab.size.width - 14f - pnlW - 8f
                    down.position.x >= left && down.position.x <= g.plotW && abs(down.position.y - ye) < lineHit
                }
                if (grabEntry && trd != null) {
                    var movedL = 0f
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        movedL += abs(ch.positionChange().y)
                        if (movedL > slop) {
                            ch.consume()
                            val plotH0 = size.height - timeH
                            val (lo0, hi0) = priceRange(dataNow, trd, levelsNow, barsVisible, rightIdx, yShift, yScale)
                            val p = hi0 - (ch.position.y.coerceIn(0f, plotH0) / plotH0) * (hi0 - lo0)
                            val up = p > trd.entry
                            val kind = if ((trd.direction == "BUY") == up) "tp" else "sl"
                            dragLevel = kind to p
                        }
                    }
                    val dl = dragLevel
                    if (dl != null && movedL > slop) levelCb?.invoke(dl.first, dl.second)
                    else tapCb(TapEvent(entry = true, near = true))
                    dragLevel = null
                    return@awaitEachGesture
                }
                var moved = 0f; var dragging = false; var pinch = false
                var lastDx = 0f; var lastDy = 0f; var axis = 0 // pinch axis: 1 = time, 2 = price (locked at start)
                var dragAxis = 0 // one finger: 1 = pan in time, 2 = zoom (vertical), locked at the start
                while (true) {
                    val ev = awaitPointerEvent()
                    val pressed = ev.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    val plotW = size.width - axisW
                    val plotH = size.height - timeH
                    val barW = plotW / barsVisible
                    if (pressed.size >= 2) {
                        val a = pressed[0].position; val b = pressed[1].position
                        val dx = abs(a.x - b.x); val dy = abs(a.y - b.y)
                        // Like TradingView: one axis per pinch (by finger orientation), damped for a physical feel
                        if (axis == 0) axis = if (dx >= dy) 1 else 2
                        if (pinch && axis == 1 && lastDx > 24f && dx > 24f) barsVisible = (barsVisible * (lastDx / dx).toDouble().pow(0.62).toFloat()).coerceIn(12f, max(30f, dataNow.size + 10f))
                        if (pinch && axis == 2 && lastDy > 24f && dy > 24f) yScale = (yScale * (lastDy / dy).toDouble().pow(0.62).toFloat()).coerceIn(0.15f, 8f)
                        lastDx = dx; lastDy = dy; pinch = true
                        ev.changes.forEach { it.consume() }
                        continue
                    }
                    val ch = pressed.first()
                    val d = ch.positionChange()
                    moved += abs(d.x) + abs(d.y)
                    if (!dragging && hypot(ch.position.x - down.position.x, ch.position.y - down.position.y) > slop) {
                        dragging = true
                        dragAxis = if (abs(ch.position.x - down.position.x) >= abs(ch.position.y - down.position.y)) 1 else 2
                    }
                    if (dragging && !pinch) {
                        when {
                            // Price axis: stretch / compress prices
                            onAxis -> yScale = (yScale * exp(d.y / plotH * 0.85f)).coerceIn(0.15f, 8f)
                            // Horizontal: move through time
                            dragAxis == 1 -> rightIdx = (rightIdx - d.x / barW).coerceIn(min(barsVisible / 3f, dataNow.size - 1f), dataNow.size - 1f + barsVisible * 0.5f)
                            // Vertical: zoom in (finger up) / out (finger down), around the right edge like TradingView
                            else -> {
                                val f = exp(d.y / plotH * 1.1f)
                                barsVisible = (barsVisible * f).coerceIn(12f, max(30f, dataNow.size + 10f))
                                yScale = (yScale * f).coerceIn(0.15f, 8f)
                            }
                        }
                        ch.consume()
                    }
                }
                if (dragging || pinch || moved >= tapSlop || System.currentTimeMillis() - t0 >= 300) return@awaitEachGesture
                val now = System.currentTimeMillis()
                if (now - lastTap < 280) { fit(); lastTap = 0L; return@awaitEachGesture } // double tap → auto-fit
                lastTap = now
                // Tap on a drawing selects it; a tap elsewhere deselects
                run {
                    val g = geo()
                    val hit = drawings.map { it to hitDistance(it, down.position, g) }.filter { it.second < lineHit }.minByOrNull { it.second }?.first
                    if (hit != null) { selectedDraw = hit.id; return@awaitEachGesture }
                    if (selectedDraw != null) { selectedDraw = null; return@awaitEachGesture }
                }
                val plotW = size.width - axisW
                val plotH = size.height - timeH
                val list = dataNow
                val (lo, hi) = priceRange(list, tradeNow, levelsNow, barsVisible, rightIdx, yShift, yScale)
                val price = hi - (down.position.y / plotH) * (hi - lo)
                val pxPerPrice = plotH / (hi - lo)
                val hitLine = pendingNow.minByOrNull { abs(it.price - price) }?.takeIf { abs(it.price - price) * pxPerPrice < lineHit }
                val idx = (rightIdx - (plotW - down.position.x) / (plotW / barsVisible)).roundToInt()
                val bar = list.getOrNull(idx)
                var near = false
                val tr = tradeNow
                if (tr != null && bar != null && !tr.pending) {
                    val ei = list.indexOfLast { it.time <= tr.openedAt }
                    val xi = tr.closedAt?.let { c -> list.indexOfLast { it.time <= c } } ?: -1
                    near = abs(idx - ei) <= 3 || (xi >= 0 && abs(idx - xi) <= 3)
                }
                tapCb(TapEvent(if (hitLine != null) null else bar, near && hitLine == null, price, hitLine))
            }
        }),
    ) {
        drawChart(tm, data, trade, decimals, levels, barsVisible, rightIdx, yShift, yScale, axisW, timeH, tz, pending, selectedPending, marked, bounce, livePnl, dragLevel ?: heldLevel)
        if (data.isNotEmpty() && (drawings.isNotEmpty() || tool != null)) {
            val (lo, hi) = priceRange(data, trade, levels, barsVisible, rightIdx, yShift, yScale)
            val g = PlotGeo(data, size.width - axisW, size.height - timeH, lo, hi, rightIdx, barsVisible)
            val cur = tool?.let { cursor ?: Offset(g.plotW / 2f, g.plotH / 2f) }
            val preview = tool?.let { t -> cur?.let { c -> val p = g.point(c); if (DrawTools.onePoint(t)) Drawing("preview", t, p) else firstPt?.let { Drawing("preview", t, it, p) } } }
            clipRect(0f, 0f, g.plotW, g.plotH) { drawDrawings(tm, drawings + listOfNotNull(preview), selectedDraw, g, decimals) }
            cur?.let { c ->
                val z = Instant.ofEpochSecond(g.point(c).t.toLong()).atZone(Fmt.zone(tz))
                drawCrosshair(tm, c, g, decimals, axisW, String.format(Locale.US, "%d %s %02d:%02d", z.dayOfMonth, Fmt.MONTHS_SHORT[z.monthValue - 1], z.hour, z.minute))
            }
        }
    }
    // Pencil (drawing tools) next to the fullscreen icon; tools slide out to the right
    if (interactive && drawKey != null) {
        androidx.compose.foundation.layout.Row(Modifier.align(androidx.compose.ui.Alignment.TopStart).padding(start = 36.dp, top = 5.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            ToolBtn(com.journal.app.ui.components.Ic.Pencil, toolsOpen || tool != null) {
                toolsOpen = !toolsOpen
                if (!toolsOpen) { tool = null; cursor = null; firstPt = null }
            }
            androidx.compose.animation.AnimatedVisibility(toolsOpen,
                enter = androidx.compose.animation.expandHorizontally(androidx.compose.animation.core.tween(220), expandFrom = androidx.compose.ui.Alignment.Start) + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.shrinkHorizontally(androidx.compose.animation.core.tween(180), shrinkTowards = androidx.compose.ui.Alignment.Start) + androidx.compose.animation.fadeOut()) {
                androidx.compose.foundation.layout.Row(Modifier.padding(start = 4.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).background(C.Canvas.copy(alpha = 0.88f))
                    .border(1.dp, C.Hairline, androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).padding(1.dp)) {
                    val icons = mapOf(DrawTools.TREND to com.journal.app.ui.components.Ic.TrendLine, DrawTools.RAY to com.journal.app.ui.components.Ic.RayLine, DrawTools.HLINE to com.journal.app.ui.components.Ic.HLine,
                        DrawTools.VLINE to com.journal.app.ui.components.Ic.VLine, DrawTools.RECT to com.journal.app.ui.components.Ic.RectTool, DrawTools.FIB to com.journal.app.ui.components.Ic.Fib)
                    DrawTools.ALL.forEach { t ->
                        ToolBtn(icons.getValue(t), tool == t, plain = true) {
                            if (tool == t) { tool = null; cursor = null; firstPt = null } else { tool = t; cursor = null; firstPt = null; selectedDraw = null }
                        }
                    }
                    ToolBtn(com.journal.app.ui.components.Ic.Ban, false, plain = true, enabled = selectedDraw != null, onLong = { persist(emptyList()); selectedDraw = null }) {
                        selectedDraw?.let { id -> persist(drawings.filter { it.id != id }); selectedDraw = null }
                    }
                }
            }
        }
        androidx.compose.animation.AnimatedVisibility(tool != null, modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = 26.dp),
            enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
            androidx.compose.material3.Text(if (firstPt == null && tool?.let { DrawTools.onePoint(it) } != true) com.journal.app.i18n.tr("Двигайте перекрестие и коснитесь — точка 1") else if (tool?.let { DrawTools.onePoint(it) } == true) com.journal.app.i18n.tr("Двигайте перекрестие и коснитесь") else com.journal.app.i18n.tr("Коснитесь — точка 2"),
                style = T.sans(10, color = C.TextSecondary), modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(C.Canvas.copy(alpha = 0.85f)).padding(horizontal = 10.dp, vertical = 4.dp))
        }
    }
    // Far from the present → a small «»» button (bottom-right) brings the chart back to the latest candle
    val away = interactive && data.isNotEmpty() && rightIdx < data.size - 1f - 6f
    androidx.compose.animation.AnimatedVisibility(away, modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(end = 66.dp, bottom = 26.dp),
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.6f), exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.6f)) {
        androidx.compose.foundation.layout.Box(Modifier.size(30.dp).clip(androidx.compose.foundation.shape.CircleShape).background(C.Elevated).border(1.dp, C.Hairline, androidx.compose.foundation.shape.CircleShape)
            .clickable {
                val from = rightIdx; val to = data.size - 1f + 3f
                scope.launch { androidx.compose.animation.core.animate(from, to, animationSpec = androidx.compose.animation.core.tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { v, _ -> rightIdx = v }; yShift = 0f }
            }, contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.material3.Icon(com.journal.app.ui.components.Ic.ChevronsRight, null, tint = C.TextPrimary, modifier = Modifier.size(15.dp))
        }
    }
    }
}

/** Small square tool button (chart overlay) */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ToolBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, active: Boolean, plain: Boolean = false, enabled: Boolean = true, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(if (plain) 5.dp else 6.dp)
    androidx.compose.foundation.layout.Box(Modifier.size(26.dp).clip(shape).background(if (active) C.Emerald.copy(alpha = 0.16f) else if (plain) Color.Transparent else C.Canvas.copy(alpha = 0.7f))
        .combinedClickable(enabled = enabled, onLongClick = onLong, onClick = onClick), contentAlignment = androidx.compose.ui.Alignment.Center) {
        androidx.compose.material3.Icon(icon, null, tint = if (active) C.Emerald else if (enabled) C.TextSecondary else C.TextMuted.copy(alpha = 0.5f), modifier = Modifier.size(14.dp))
    }
}

/** Visible price range: auto-fit of visible candles (+ trade levels), then user shift/scale */
internal fun priceRange(data: List<Candle>, trade: ChartTrade?, levels: Boolean, barsVisible: Float, rightIdx: Float, yShift: Float, yScale: Float): Pair<Double, Double> {
    if (data.isEmpty()) return 0.0 to 1.0
    val first = max(0, floor(rightIdx - barsVisible).toInt())
    val last = min(data.size - 1, rightIdx.toInt() + 1)
    val vis = if (first <= last) data.subList(first, last + 1) else data.takeLast(1)
    var lo = vis.minOf { it.low }; var hi = vis.maxOf { it.high }
    if (levels && trade != null) listOfNotNull(trade.sl, trade.tp, trade.entry, trade.exit).forEach { lo = min(lo, it); hi = max(hi, it) }
    val pad = max(hi - lo, max(abs(hi) * 1e-6, 1e-9)) * 0.12; lo -= pad; hi += pad
    val span = hi - lo
    val mid = (lo + hi) / 2 + yShift * span
    val half = span / 2 * yScale
    return (mid - half) to (mid + half)
}

private fun DrawScope.drawChart(
    tm: TextMeasurer, data: List<Candle>, trade: ChartTrade?, dec: Int, levels: Boolean,
    barsVisible: Float, rightIdx: Float, yShift: Float, yScale: Float, axisW: Float, timeH: Float, tz: String,
    pending: List<PendingLine>, selectedPending: String?, marked: Long?, bounce: Float,
    livePnl: Double?, dragLevel: Pair<String, Double>?,
) {
    val openTrade = trade != null && !trade.pending && trade.closedAt == null
    drawRect(C.Surface)
    if (data.isEmpty()) return
    val plotW = size.width - axisW
    val plotH = size.height - timeH
    val barW = plotW / barsVisible
    val first = max(0, floor(rightIdx - barsVisible).toInt())
    val last = min(data.size - 1, rightIdx.toInt() + 1)
    if (first > last) return
    val (lo, hi) = priceRange(data, trade, levels, barsVisible, rightIdx, yShift, yScale)
    fun y(p: Double) = (plotH * (1 - (p - lo) / (hi - lo))).toFloat()
    fun x(i: Int) = plotW - (rightIdx - i) * barW
    val fmt = { v: Double -> String.format(Locale.US, "%.${dec}f", v) }
    val label = T.mono(9, color = C.TextSecondary)
    val stepSec = if (data.size > 1) data[data.size - 1].time - data[data.size - 2].time else 60
    val lastT = data.last().time

    clipRect(0f, 0f, plotW, plotH) {
        for (k in 0..4) { val yy = y(lo + (hi - lo) * k / 4); drawLine(C.Elevated, Offset(0f, yy), Offset(plotW, yy), 1f) }
        // Position zones like TradingView's long/short tool: entry→TP green, entry→SL red,
        // from the entry candle to the exit candle (or the right edge while open)
        // Dragging SL/TP from the entry: the band between entry and the finger is filled
        if (trade != null && dragLevel != null) {
            val ye = y(trade.entry); val yd = y(dragLevel.second)
            drawRect((if (dragLevel.first == "tp") C.Emerald else C.Danger).copy(alpha = 0.2f), Offset(0f, min(ye, yd)), Size(plotW, abs(yd - ye)))
        }
        // Open trades show only the entry; SL/TP zones appear after tapping the entry (levels)
        if (trade != null && !trade.pending && (trade.sl != null || trade.tp != null) && levels && dragLevel == null) {
            val ei = data.indexOfLast { it.time <= trade.openedAt }
            if (ei >= 0) {
                val xs = x(ei) - barW / 2
                val xe = trade.closedAt?.let { ca -> data.indexOfLast { it.time <= ca }.takeIf { it >= 0 }?.let { x(it) + barW / 2 } } ?: plotW
                val ye = y(trade.entry)
                trade.tp?.let { tp -> val yt = y(tp); drawRect(C.Emerald.copy(alpha = 0.13f), Offset(xs, min(ye, yt)), Size(max(2f, xe - xs), abs(yt - ye))) }
                trade.sl?.let { sl -> val ys = y(sl); drawRect(C.Danger.copy(alpha = 0.13f), Offset(xs, min(ye, ys)), Size(max(2f, xe - xs), abs(ys - ye))) }
                drawLine(C.TextSecondary.copy(alpha = 0.7f), Offset(xs, ye), Offset(xe, ye), 1f)
            }
        }
        val bodyW = (barW * 0.62f).coerceAtLeast(1f)
        for (k in first..last) {
            val c = data[k]; val xx = x(k)
            if (xx < -barW || xx > plotW + barW) continue
            val col = if (c.close >= c.open) C.Emerald else C.Danger
            val top = y(max(c.open, c.close)); val bot = y(min(c.open, c.close))
            // Wicks end at the body edges — never through the body
            drawLine(col, Offset(xx, y(c.high)), Offset(xx, top), max(1f, barW * 0.08f))
            drawLine(col, Offset(xx, bot), Offset(xx, y(c.low)), max(1f, barW * 0.08f))
            drawRect(col, Offset(xx - bodyW / 2, top), Size(bodyW, (bot - top).coerceAtLeast(1f)))
        }
        // Tapped candle: a tiny arrow above it, gently bouncing
        marked?.let { mt ->
            val mi = data.indexOfFirst { it.time == mt }
            if (mi in first..last) {
                val xx = x(mi); val tipY = y(data[mi].high) - 6f - bounce * 5f
                drawPath(Path().apply { moveTo(xx, tipY); lineTo(xx - 4.5f * density, tipY - 6f * density); lineTo(xx + 4.5f * density, tipY - 6f * density); close() }, C.TextPrimary)
            }
        }
        // Trade markers
        if (trade != null && !trade.pending) {
            val ei = data.indexOfLast { it.time <= trade.openedAt }
            val buy = trade.direction == "BUY"
            if (ei in first..last && trade.openedAt < lastT + stepSec) {
                // A small BUY / SELL block at the entry candle (BUY under the low, SELL over the high) — tap it to see the levels
                val xx = x(ei); val col = if (buy) C.Emerald else C.Danger
                val txt = tm.measure(trade.direction, T.mono(8, androidx.compose.ui.text.font.FontWeight.SemiBold, C.Canvas))
                val bw = txt.size.width + 8f * density; val bh = txt.size.height + 3f * density
                val tip = if (buy) y(data[ei].low) + 3f * density else y(data[ei].high) - 3f * density
                val by = if (buy) tip + 4f * density else tip - 4f * density - bh
                drawPath(Path().apply { moveTo(xx, tip); lineTo(xx - 4f * density, if (buy) by else by + bh); lineTo(xx + 4f * density, if (buy) by else by + bh); close() }, col)
                drawRoundRect(col, Offset(xx - bw / 2f, by), Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(3f * density, 3f * density))
                drawText(txt, topLeft = Offset(xx - txt.size.width / 2f, by + 1.5f * density))
            }
            trade.closedAt?.let { ca ->
                val xi = data.indexOfLast { it.time <= ca }
                if (xi in first..last && trade.exit != null && ca < lastT + stepSec) drawCircle(if (trade.pnl >= 0) C.Emerald else C.Danger, 5f, Offset(x(xi), y(trade.exit)))
            }
        }
    }
    // Price axis
    for (k in 0..4) {
        val p = lo + (hi - lo) * k / 4; val yy = y(p)
        val txt = tm.measure(fmt(p), label)
        drawText(txt, topLeft = Offset(plotW + 6f, (yy - txt.size.height / 2f).coerceIn(0f, plotH - txt.size.height)))
    }
    drawLine(C.Hairline, Offset(plotW, 0f), Offset(plotW, plotH), 1f)
    drawLine(C.Hairline, Offset(0f, plotH), Offset(size.width, plotH), 1f)

    // Time axis (≈ 4 labels)
    // At least ~64dp between time labels, whatever the zoom or number of candles
    val step = max(max(1, ((last - first) / 4f).toInt()), kotlin.math.ceil(64.dp.toPx() / barW).toInt())
    var i = first + step / 2
    while (i <= last) {
        val xx = x(i)
        if (xx in 20f..(plotW - 20f)) {
            val z = Instant.ofEpochSecond(data[i].time).atZone(Fmt.zone(tz))
            val s = if (step * stepSec >= 86400) "${z.dayOfMonth} ${Fmt.MONTHS_SHORT[z.monthValue - 1]}" else String.format(Locale.US, "%02d:%02d", z.hour, z.minute)
            val txt = tm.measure(s, label)
            drawText(txt, topLeft = Offset(xx - txt.size.width / 2f, plotH + 3f))
        }
        i += step
    }

    val placed = mutableListOf<Float>()
    fun tag(p: Double, col: Color, name: String, dash: FloatArray, width: Float = 1.2f) {
        val yy = y(p)
        if (yy < -2f || yy > plotH + 2f) return
        drawLine(col.copy(alpha = 0.8f), Offset(0f, yy), Offset(plotW, yy), width, pathEffect = PathEffect.dashPathEffect(dash))
        // Dark label with coloured text (like TradingView's position tool)
        val txt = tm.measure("$name ${fmt(p)}", T.mono(9, color = col))
        val bx = plotW - txt.size.width - 14f
        val bh = txt.size.height + 6f
        var by = yy - txt.size.height / 2f - 3f
        // Labels never cover each other: shift away from already placed ones
        repeat(6) { if (placed.any { abs(it - by) < bh + 2f }) by = if (by > (placed.maxOrNull() ?: by)) by + bh + 2f else (placed.minOf { it } - bh - 2f) }
        placed += by
        drawRoundRect(C.Canvas, Offset(bx, by), Size(txt.size.width + 10f, txt.size.height + 6f), androidx.compose.ui.geometry.CornerRadius(4f, 4f))
        drawRoundRect(col.copy(alpha = 0.6f), Offset(bx, by), Size(txt.size.width + 10f, txt.size.height + 6f), androidx.compose.ui.geometry.CornerRadius(4f, 4f), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
        drawText(txt, topLeft = Offset(bx + 5f, by + 3f))
    }

    // Pending limit orders — grey lines always visible; the selected one with its SL/TP
    pending.forEach { p ->
        val sel = p.id == selectedPending
        tag(p.price, if (sel) C.TextPrimary else Color(0xFF8A909C), "LIMIT ${p.direction}", floatArrayOf(6f, 6f), if (sel) 2f else 1.2f)
        if (sel) { p.sl?.let { tag(it, C.Danger, "SL", floatArrayOf(10f, 8f)) }; p.tp?.let { tag(it, C.Emerald, "TP", floatArrayOf(10f, 8f)) } }
    }
    // Open trade: ENTRY always (SL/TP after a tap). Closed trade: everything hidden until its BUY/SELL marker is tapped.
    if (trade != null && !trade.pending && (levels || openTrade)) {
        if (levels) trade.sl?.let { tag(it, C.Danger, "SL", floatArrayOf(10f, 8f)) }
        if (levels) trade.tp?.let { tag(it, C.Emerald, "TP", floatArrayOf(10f, 8f)) }
        dragLevel?.let { (k, p) -> tag(p, if (k == "tp") C.Emerald else C.Danger, k.uppercase(), floatArrayOf(10f, 8f), 1.6f) }
        if (data.indexOfLast { it.time <= trade.openedAt } >= 0 && trade.openedAt < lastT + stepSec) {
            tag(trade.entry, C.TextSecondary, "ENTRY", floatArrayOf(3f, 5f))
            // Floating PnL in a tiny block just left of the ENTRY label (green +$ / red −$)
            if (openTrade && livePnl != null && placed.isNotEmpty()) {
                val et = tm.measure("ENTRY ${fmt(trade.entry)}", T.mono(9))
                val col = if (livePnl >= 0) C.Emerald else C.Danger
                val pt = tm.measure((if (livePnl >= 0) "+$" else "-$") + String.format(Locale.US, "%,.2f", abs(livePnl)), T.mono(9, color = col))
                val by = placed.last(); val bh = pt.size.height + 6f
                val bx = plotW - et.size.width - 14f - pt.size.width - 16f
                drawRoundRect(C.Canvas, Offset(bx, by), Size(pt.size.width + 10f, bh), androidx.compose.ui.geometry.CornerRadius(4f, 4f))
                drawRoundRect(col.copy(alpha = 0.6f), Offset(bx, by), Size(pt.size.width + 10f, bh), androidx.compose.ui.geometry.CornerRadius(4f, 4f), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
                drawText(pt, topLeft = Offset(bx + 5f, by + 3f))
            }
        }
    }

    // Last price
    data.last().let { c ->
        val yy = y(c.close)
        if (yy in 0f..plotH) {
            val col = if (c.close >= c.open) C.Emerald else C.Danger
            drawLine(col.copy(alpha = 0.35f), Offset(0f, yy), Offset(plotW, yy), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 4f)))
            val txt = tm.measure(fmt(c.close), T.mono(9, color = C.Canvas))
            drawRect(col, Offset(plotW + 2f, yy - txt.size.height / 2f - 2f), Size(axisW - 2f, txt.size.height + 4f))
            drawText(txt, topLeft = Offset(plotW + 6f, yy - txt.size.height / 2f))
        }
    }
}
