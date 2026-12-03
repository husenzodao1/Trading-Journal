package com.journal.app.ui.components

import com.journal.app.i18n.tr
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T
import kotlin.math.pow
import androidx.compose.animation.core.animateFloat

/** Ҳамвор: сатҳ + ҳошияи 1dp, бе соя (elevation = 0) */
fun Modifier.surface(radius: Dp = R2.Card, bg: Color = C.Surface, border: Color = C.Hairline) =
    this.clip(RoundedCornerShape(radius)).background(bg).border(BorderStroke(1.dp, border), RoundedCornerShape(radius))

fun Modifier.tap(onClick: () -> Unit) = this.clickable(interactionSource = MutableInteractionSource(), indication = null, onClick = onClick)

/** Хати 1dp дар поён (бахшҳои карти заметка) */
fun Modifier.hairlineBottom() = this.drawBehind {
    drawLine(C.Hairline, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1.dp.toPx())
}

@Composable
fun IconBtn(icon: ImageVector, desc: String, tint: Color = C.TextSecondary, size: Dp = 18.dp, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.padding(4.dp).then(if (enabled) Modifier.tap(onClick) else Modifier), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = desc, tint = if (enabled) tint else tint.copy(alpha = 0.25f), modifier = Modifier.size(size))
    }
}

/** Нишонаи тугмаи паҳлӯ: хати дохилӣ ҳамвор чап↔рост ҳаракат мекунад */
@Composable
fun SidebarIcon(open: Boolean, tint: Color = C.TextSecondary) {
    val shift by animateFloatAsState(if (open) 1f else 0f, tween(240), label = "sb")
    Canvas(Modifier.size(20.dp)) {
        val s = size.width / 24f
        val stroke = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
        drawRoundRect(tint, Offset(3 * s, 3 * s), Size(18 * s, 18 * s), CornerRadius(2.5f * s), style = stroke)
        val x = (7 + 7 * shift) * s
        drawLine(tint, Offset(x, 3 * s), Offset(x, 21 * s), 1.5.dp.toPx(), StrokeCap.Round)
    }
}

/** Number that glides smoothly from its previous value to the new one (never restarts from 0) */
@Composable
fun CountUpText(value: Double, format: (Double) -> String, style: TextStyle, key: Any? = null, durationMs: Int = 450, modifier: Modifier = Modifier) {
    val anim = remember { Animatable(value.toFloat()) }
    var shown by remember { mutableStateOf(value) }
    var from by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value == shown) return@LaunchedEffect
        from = shown
        anim.snapTo(0f)
        anim.animateTo(1f, tween(durationMs, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { shown = from + (value - from) * this.value }
        shown = value
    }
    Text(format(shown), style = style, modifier = modifier, maxLines = 1, overflow = TextOverflow.Clip)
}

@Composable
fun Chip(text: String, active: Boolean, mono: Boolean = false, leading: ImageVector? = null, onClick: (() -> Unit)? = null) {
    val c = if (active) C.Emerald else C.TextSecondary
    Row(
        Modifier.clip(RoundedCornerShape(R2.Pill)).background(if (active) C.Emerald.copy(alpha = 0.10f) else C.Canvas)
            .border(1.dp, if (active) C.Emerald else C.Hairline, RoundedCornerShape(R2.Pill))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (leading != null) Icon(leading, null, tint = c, modifier = Modifier.size(12.dp))
        Text(text, style = if (mono) T.mono(11, color = c) else T.sans(11, if (active) FontWeight.Medium else FontWeight.Normal, c), maxLines = 1)
    }
}

/** Рахи уфуқии ягона (LazyRow) + тугмаи бе ҳошияи «+» дар канори рост */
@Composable
fun ChipStrip(placeholder: String, plusIcon: ImageVector, readOnly: Boolean = false, onAdd: ((String) -> Unit)? = null, content: LazyListScope.() -> Unit) {
    var adding by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(Modifier.weight(1f), state = rememberLazyListState(), horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 2.dp), content = content)
        if (!readOnly && onAdd != null) {
            if (adding) InlineAdder(placeholder, onDone = { v -> adding = false; if (v.isNotBlank()) onAdd(v.trim()) })
            else IconBtn(plusIcon, tr("Илова"), size = 14.dp, modifier = Modifier.padding(start = 4.dp)) { adding = true }
        }
    }
}

@Composable
private fun InlineAdder(placeholder: String, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { fr.requestFocus() }
    Box(Modifier.padding(start = 6.dp).width(96.dp).clip(RoundedCornerShape(R2.Pill)).border(1.dp, C.Emerald, RoundedCornerShape(R2.Pill)).background(C.Canvas).padding(horizontal = 8.dp, vertical = 5.dp)) {
        if (text.isEmpty()) Text(placeholder, style = T.sans(11, color = C.TextMuted))
        BasicTextField(text, { if (it.length <= 40) text = it }, singleLine = true, textStyle = T.sans(11), cursorBrush = SolidColor(C.Emerald),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone(text) }),
            modifier = Modifier.focusRequester(fr).onFocusChanged { if (focused && !it.isFocused) onDone(text); focused = it.isFocused })
    }
}

/** Майдони воридот (ҳамвор, #0D0F13, ҳошия 1dp) */
@Composable
fun Field(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "", mono: Boolean = true, number: Boolean = true, singleLine: Boolean = true, minLines: Int = 1, password: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(R2.Ctl)).background(C.Canvas).border(1.dp, if (focused) C.Active else C.Hairline, RoundedCornerShape(R2.Ctl)).padding(horizontal = 12.dp, vertical = 9.dp)) {
        if (value.isEmpty()) Text(placeholder, style = if (mono) T.mono(12, color = C.TextMuted) else T.sans(12, color = C.TextMuted))
        BasicTextField(value, onChange, singleLine = singleLine, minLines = minLines, textStyle = if (mono) T.mono(12) else T.sans(12), cursorBrush = SolidColor(C.Emerald),
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else if (number) KeyboardType.Decimal else KeyboardType.Text),
            visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused })
    }
}

@Composable
fun Label(text: String) = Text(text, style = T.sans(11, color = C.TextSecondary), modifier = Modifier.padding(bottom = 5.dp))

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(R2.Ctl)).background(if (enabled && !busy) C.Emerald else C.Emerald.copy(alpha = 0.5f)).clickable(enabled = enabled && !busy, onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (busy) Spinner(12.dp, C.Canvas)
            Text(text, style = T.sans(12, FontWeight.SemiBold, C.Canvas))
        }
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, tint: Color = C.TextPrimary, onClick: () -> Unit) {
    Row(modifier.surface(R2.Ctl, C.Canvas).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = C.Emerald, modifier = Modifier.size(14.dp)); Box(Modifier.width(6.dp)) }
        Text(text, style = T.sans(12, color = tint))
    }
}

@Composable
fun SectionHeader(title: String, trailing: String? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = T.sans(12, FontWeight.SemiBold))
        if (trailing != null) Text(trailing, style = T.mono(10, color = C.TextMuted))
    }
}

/** Хати 2dp-и пешрафт (лимити рӯзона, WR) */
@Composable
fun ThinBar(fraction: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(2.dp).clip(RoundedCornerShape(1.dp)).background(C.Canvas)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(2.dp).background(color))
    }
}

@Composable
fun RowScope.KpiCard(label: String, value: Double, format: (Double) -> String, color: Color, sub: String, key: Any? = null, bordered: Boolean = true) {
    Column(Modifier.weight(1f).surface(R2.Ctl, border = if (bordered) C.Hairline else Color.Transparent).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = T.sans(11, color = C.TextSecondary))
        CountUpText(value, format, T.mono(18, FontWeight.SemiBold, color), key)
        Text(sub, style = T.mono(11, color = C.TextMuted))
    }
}

/** Нишонаи боркунӣ/сабт: камони даврзананда (барои ҳар амали сабт ва боркунӣ) */
@Composable
fun Spinner(size: Dp = 14.dp, color: Color = C.Emerald, stroke: Dp = 1.5.dp, modifier: Modifier = Modifier) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "sp")
    val a by t.animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(tween(800, easing = androidx.compose.animation.core.LinearEasing)), label = "a")
    Canvas(modifier.size(size)) {
        val w = stroke.toPx()
        drawArc(color.copy(alpha = 0.18f), 0f, 360f, false, Offset(w / 2, w / 2), Size(this.size.width - w, this.size.height - w), style = Stroke(w))
        drawArc(color, a, 100f, false, Offset(w / 2, w / 2), Size(this.size.width - w, this.size.height - w), style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** Нуқтаи чашмакзананда (чати ҳанӯз ҷавобдиҳанда) */
@Composable
fun PulseDot(color: Color = C.TextSecondary, size: Dp = 7.dp) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "pd")
    val a by t.animateFloat(0.25f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(700), androidx.compose.animation.core.RepeatMode.Reverse), label = "a")
    Box(Modifier.size(size).clip(RoundedCornerShape(50)).background(color.copy(alpha = a)))
}

/** Search input with the magnifier inside the placeholder area (same style everywhere) */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(R2.Ctl)).background(C.Canvas).padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.Search, null, tint = C.TextMuted, modifier = Modifier.size(14.dp))
        Box(Modifier.weight(1f).padding(start = 8.dp)) {
            if (value.isEmpty()) Text(placeholder, style = T.sans(12, color = C.TextMuted), maxLines = 1)
            BasicTextField(value, onChange, singleLine = true, textStyle = T.sans(12), cursorBrush = SolidColor(C.Emerald), modifier = Modifier.fillMaxWidth())
        }
        if (value.isNotEmpty()) Icon(Ic.X, null, tint = C.TextMuted, modifier = Modifier.size(14.dp).tap { onChange("") })
    }
}


/** Small "Spot" / "Futures" badge */
@androidx.compose.runtime.Composable
fun KindBadge(assetClass: String?, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    val k = com.journal.app.domain.Instruments.kind(assetClass)
    if (k.isEmpty()) return
    val spot = k == "Спот"
    val c = if (spot) androidx.compose.ui.graphics.Color(0xFF6EA8FE) else com.journal.app.ui.theme.C.Amber
    androidx.compose.material3.Text(com.journal.app.i18n.tr(k), style = com.journal.app.ui.theme.T.mono(8, androidx.compose.ui.text.font.FontWeight.SemiBold, c),
        modifier = modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp)).background(c.copy(alpha = 0.12f)).padding(horizontal = 4.dp, vertical = 1.dp), maxLines = 1)
}
