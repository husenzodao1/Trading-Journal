package com.journal.app.ui.components

import com.journal.app.i18n.tr
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

val EaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** Интихобгари фишурда (M15 v, 1:500 v) — popover-и ҳамвори дохилӣ */
@Composable
fun <T> InAppSelect(value: T, options: List<Pair<T, String>>, onChange: (T) -> Unit, mono: Boolean = true, modifier: Modifier = Modifier, textColor: androidx.compose.ui.graphics.Color = C.TextPrimary, fill: Boolean = false, bare: Boolean = false, alignEnd: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            if (bare) Modifier.clip(RoundedCornerShape(R2.Ctl)).clickable { open = !open }.padding(horizontal = 6.dp, vertical = 6.dp)
            else (if (fill) Modifier.fillMaxWidth().fillMaxHeight() else Modifier).clip(RoundedCornerShape(R2.Ctl)).background(C.Canvas)
                .border(1.dp, if (open) C.Active else C.Hairline, RoundedCornerShape(R2.Ctl)).clickable { open = !open }.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(options.firstOrNull { it.first == value }?.second ?: value.toString(), style = if (mono) T.mono(11, color = textColor) else T.sans(11, color = textColor))
            Icon(Ic.ChevronDown, null, tint = C.TextSecondary, modifier = Modifier.padding(start = 6.dp).size(12.dp).graphicsLayer { rotationZ = if (open) 180f else 0f })
        }
        if (open) Popup(alignment = if (alignEnd) Alignment.TopEnd else Alignment.TopStart, offset = IntOffset(0, with(LocalDensity.current) { 34.dp.roundToPx() }), onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
            // Compact list right under the control (intrinsic width — never full screen)
            Column(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max).widthIn(min = if (fill) 120.dp else 92.dp, max = 220.dp).heightIn(max = 300.dp).surface().verticalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                options.forEach { (v, label) ->
                    Row(Modifier.fillMaxWidth().clickable { onChange(v); open = false }.padding(horizontal = 12.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = if (mono) T.mono(12, color = if (v == value) C.Emerald else C.TextPrimary) else T.sans(12, color = if (v == value) C.Emerald else C.TextPrimary))
                        if (v == value) Icon(Ic.Check, null, tint = C.Emerald, modifier = Modifier.padding(start = 12.dp).size(14.dp))
                    }
                }
            }
        }
    }
}

/** Bottom toast: full width, filled with the state colour — green ✓ success, red ✕ error, amber ! info (2.4 s) */
@Composable
fun BoxScope.ToastHost(toast: com.journal.app.ui.ToastMsg?, onGone: () -> Unit) {
    val gone by rememberUpdatedState(onGone)
    LaunchedEffect(toast?.id) { if (toast != null) { delay(2400); gone() } }
    // Keep the last message while sliding out
    var last by remember { mutableStateOf(toast) }
    if (toast != null) last = toast
    val shown = toast != null
    val k by androidx.compose.animation.core.animateFloatAsState(if (shown) 1f else 0f, tween(220, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), label = "toast")
    val m = last ?: return
    if (k <= 0.001f && !shown) return
    val (bg, icon) = when (m.kind) {
        com.journal.app.ui.ToastKind.OK -> C.Emerald to Ic.Check
        com.journal.app.ui.ToastKind.ERR -> C.Danger to Ic.X
        com.journal.app.ui.ToastKind.INFO -> C.Amber to null
    }
    val fg = androidx.compose.ui.graphics.Color(0xFF0D0F13)
    Row(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 72.dp)
            .graphicsLayer { alpha = k; translationY = (1f - k) * 24.dp.toPx() }
            .clip(RoundedCornerShape(R2.Ctl)).background(bg).clickable { gone() }.padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        else Text("!", style = T.mono(15, FontWeight.Bold, fg), modifier = Modifier.width(16.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(m.text, style = T.sans(13, FontWeight.Medium, fg), modifier = Modifier.weight(1f))
    }
}

/** Модали ҳамвор (замина #0D0F13/85%) */
@Composable
fun FlatDialog(title: String, badge: String? = null, onClose: () -> Unit, maxWidth: Dp = 440.dp, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(C.Canvas.copy(alpha = 0.85f)).tap(onClose).padding(16.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = maxWidth).fillMaxWidth().surface().tap { }) {
            Row(Modifier.fillMaxWidth().hairlineBottom().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = T.sans(12, FontWeight.SemiBold))
                if (badge != null) Text(badge, style = T.mono(11, color = C.Emerald), modifier = Modifier.padding(start = 10.dp))
                Box(Modifier.weight(1f))
                IconBtn(Ic.X, tr("Пӯшидан"), size = 16.dp, onClick = onClose)
            }
            content()
        }
    }
}

/**
 * Drawer-и физикӣ: пайгирии 1:1 + суръат.
 * Кушодан: (v > 0.35 && dx > 25) || progress > 0.35; пӯшидан: (v < −0.35 && dx < −25) || progress < 0.65.
 * Давомнокӣ: clamp(160, 320 − |v|·100, 320) ms. Ишораҳое, ки кӯдакон (LazyRow, WebView) истеъмол кардаанд, нодида гирифта мешаванд.
 */
@Composable
fun PhysicsDrawer(open: Boolean, onOpenChange: (Boolean) -> Unit, enabled: Boolean, width: Dp = 280.dp, drawer: @Composable () -> Unit, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val w = with(density) { (width + 1.dp).toPx() }
    val offset = remember { Animatable(if (open) 0f else -w) }
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    val slop = LocalViewConfiguration.current.touchSlop
    val openNow by rememberUpdatedState(open)
    val enabledNow by rememberUpdatedState(enabled)
    val change by rememberUpdatedState(onOpenChange)

    LaunchedEffect(open) { if (!dragging) offset.animateTo(if (open) 0f else -w, tween(240, easing = EaseOut)) }

    Box(Modifier.fillMaxSize().pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!enabledNow) return@awaitEachGesture
            val wasOpen = openNow
            val vt = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
            var dx = 0f; var dy = 0f; var locked = false
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) break
                val d = ch.positionChange()
                if (!locked) {
                    if (ch.isConsumed) return@awaitEachGesture
                    dx += d.x; dy += d.y
                    if (abs(dx) > slop && abs(dx) > abs(dy) * 1.25f) {
                        if ((!wasOpen && dx < 0) || (wasOpen && dx > 0)) return@awaitEachGesture
                        locked = true; dragging = true
                    } else if (abs(dy) > slop) return@awaitEachGesture else continue
                } else dx += d.x
                ch.consume()
                vt.addPosition(ch.uptimeMillis, ch.position)
                val tx = if (wasOpen) dx.coerceIn(-w, 0f) else (-w + dx).coerceIn(-w, 0f)
                scope.launch { offset.snapTo(tx) }
            }
            if (!locked) return@awaitEachGesture
            val v = vt.calculateVelocity().x / 1000f // px/ms
            val tx = if (wasOpen) dx.coerceIn(-w, 0f) else (-w + dx).coerceIn(-w, 0f)
            val progress = (tx + w) / w
            val dur = (320 - abs(v) * 100).roundToInt().coerceIn(160, 320)
            val target = if (!wasOpen) (v > 0.35f && dx > 25) || progress > 0.35f else !((v < -0.35f && dx < -25) || progress < 0.65f)
            scope.launch { offset.animateTo(if (target) 0f else -w, tween(dur, easing = EaseOut)); dragging = false }
            change(target)
        }
    }) {
        content()
        val progress = ((offset.value + w) / w).coerceIn(0f, 1f)
        if (progress > 0.001f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress * 0.65f }.background(C.Canvas).tap { change(false) })
        Row(Modifier.fillMaxHeight().offset { IntOffset(offset.value.roundToInt(), 0) }) {
            Box(Modifier.fillMaxHeight().width(width).background(C.Surface)) { drawer() }
            Box(Modifier.fillMaxHeight().width(1.dp).background(C.Hairline))
        }
    }
}
