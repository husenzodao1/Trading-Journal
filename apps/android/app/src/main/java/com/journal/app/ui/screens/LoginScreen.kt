package com.journal.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journal.app.R
import com.journal.app.i18n.tr
import com.journal.app.ui.AppViewModel
import com.journal.app.ui.components.Spinner
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.T
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

val Serif = FontFamily(Font(R.font.instrument_serif, FontWeight.Normal), Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic))

/** Sign-in: endless cinematic market + «Trade Atlas» + a minimal green «Continue with Google» at the bottom */
@Composable
fun LoginScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var legal by remember { mutableStateOf<LegalDoc?>(null) }
    val intro = remember { Animatable(0f) }
    LaunchedEffect(Unit) { intro.animateTo(1f, tween(1400)) }

    Box(Modifier.fillMaxSize().background(C.Canvas)) {
        MarketScene(Modifier.fillMaxSize().graphicsLayer { alpha = intro.value })
        legal?.let { d -> LegalScreen(d) { legal = null }; return@Box }
        // Title
        Column(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(top = 64.dp).graphicsLayer { alpha = intro.value; translationY = (1 - intro.value) * 24f }, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Trade", style = TextStyle(fontFamily = Serif, fontSize = 52.sp, color = C.TextPrimary, letterSpacing = (-0.5).sp))
                Text(" Atlas", style = TextStyle(fontFamily = Serif, fontStyle = FontStyle.Italic, fontSize = 52.sp, color = C.Emerald, letterSpacing = (-0.5).sp))
            }
            Text(tr("ЖУРНАЛ ТРЕЙДЕРА · AI-АНАЛИТИК"), style = T.mono(10, color = C.TextSecondary).copy(letterSpacing = 3.sp), modifier = Modifier.padding(top = 6.dp))
        }
        // Google button
        Column(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 24.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            err?.let { Text(it, style = T.sans(12, color = C.Danger), modifier = Modifier.padding(bottom = 10.dp)) }
            Row(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(C.Emerald).clickable(enabled = !busy) {
                    busy = true; err = null
                    scope.launch {
                        runCatching { vm.api.auth.signIn(ctx) }.onFailure { e ->
                            err = when (e) {
                                is androidx.credentials.exceptions.GetCredentialCancellationException -> null
                                is androidx.credentials.exceptions.NoCredentialException -> tr("На устройстве нет аккаунта Google")
                                else -> e.message ?: tr("Вход не выполнен")
                            }
                        }
                        busy = false
                    }
                },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                if (busy) Spinner(18.dp, C.Canvas, 2.dp)
                else Box(Modifier.size(26.dp).clip(RoundedCornerShape(50)).background(Color.White), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_google_g), null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(tr("Войти через Google"), style = T.sans(15, FontWeight.SemiBold, C.Canvas))
            }
            // Consent line with links to the documents
            val en = com.journal.app.i18n.I18n.lang == "en"
            val link = androidx.compose.ui.text.SpanStyle(color = C.TextSecondary, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
            val txt = androidx.compose.ui.text.buildAnnotatedString {
                append(if (en) "By signing in you agree to the " else "Входя, вы соглашаетесь с ")
                pushStringAnnotation("doc", "terms"); pushStyle(link); append(if (en) "Terms of Use" else "Условиями использования"); pop(); pop()
                append(if (en) " and the " else " и ")
                pushStringAnnotation("doc", "privacy"); pushStyle(link); append(if (en) "Privacy Policy" else "Политикой конфиденциальности"); pop(); pop()
            }
            @Suppress("DEPRECATION")
            androidx.compose.foundation.text.ClickableText(txt, style = T.sans(11, color = C.TextMuted).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 16.sp), modifier = Modifier.padding(top = 14.dp)) { off ->
                txt.getStringAnnotations("doc", off, off).firstOrNull()?.let { legal = if (it.item == "terms") LegalDoc.Terms else LegalDoc.Privacy }
            }
        }
    }
}

private class Bar(val o: Double, var h: Double, var l: Double, var c: Double)

/**
 * Endless market: candles are born on the right, the live one breathes until it closes, the tape
 * glides left; volatility clusters (calm ↔ bursts) like a real market. Edges dissolve into the background.
 */
@Composable
internal fun MarketScene(modifier: Modifier, liveAt: Float = 0.74f, slots: Int = 46, top: Float = 0.30f, bottom: Float = 0.80f, vignette: Boolean = true, dim: Float = 1f, grid: Boolean = true) {
    val rnd = remember { Random(System.nanoTime()) }
    val bars = remember { ArrayList<Bar>() }
    var vol by remember { mutableStateOf(1.0) }
    var drift by remember { mutableStateOf(0.0) }
    var frame by remember { mutableLongStateOf(0L) }
    var phase by remember { mutableStateOf(0f) }    // 0..1 progress of the live candle
    var lo by remember { mutableStateOf(0.0) }
    var hi by remember { mutableStateOf(1.0) }
    val period = 1400f                               // ms per candle (slow, cinematic)
    fun gauss(): Double { var u = 0.0; var v = 0.0; while (u == 0.0) u = rnd.nextDouble(); while (v == 0.0) v = rnd.nextDouble(); return sqrt(-2 * kotlin.math.ln(u)) * kotlin.math.cos(2 * Math.PI * v) }
    fun newBar(prev: Double) = Bar(prev, prev, prev, prev)
    if (bars.isEmpty()) {
        var p = 100.0
        repeat(90) { val b = newBar(p); repeat(6) { p += gauss() * 0.35; b.h = max(b.h, p); b.l = min(b.l, p) }; b.c = p; bars += b }
        lo = bars.minOf { it.l }; hi = bars.maxOf { it.h }
    }
    LaunchedEffect(Unit) {
        var last = 0L; var acc = 0f
        while (true) {
            withFrameMillis { t ->
                if (last == 0L) last = t
                val dt = (t - last).coerceAtMost(64); last = t
                acc += dt
                // live candle: price walks with clustered volatility and a slowly changing drift
                val b = bars.last()
                val step = (gauss() * 0.06 * vol + drift * 0.012) * sqrt(dt / 16.0)
                b.c += step; b.h = max(b.h, b.c); b.l = min(b.l, b.c)
                if (acc >= period) {
                    acc -= period
                    vol = (vol * 0.92 + 0.08 * (0.6 + abs(gauss()) * 1.4)).coerceIn(0.4, 3.0)
                    if (rnd.nextDouble() < 0.08) drift = gauss() * 0.9
                    drift *= 0.97
                    bars += newBar(b.c)
                    if (bars.size > 160) bars.removeAt(0)
                }
                phase = acc / period
                // smooth auto-range
                val vis = bars.takeLast(70)
                val tLo = vis.minOf { it.l }; val tHi = vis.maxOf { it.h }
                val k = 1 - exp(-dt / 900.0)
                lo += (tLo - lo) * k; hi += (tHi - hi) * k
                frame = t
            }
        }
    }
    Canvas(modifier) {
        if (frame < 0L) return@Canvas // re-draw on every animation frame
        // The live candle is born at `liveAt` of the width (not hidden at the right edge)
        val right = size.width * liveAt
        val bw = right / slots
        val n = slots.toFloat()
        val top = size.height * top; val bot = size.height * bottom
        val span = (hi - lo).coerceAtLeast(1e-6) * 1.15; val mid = (hi + lo) / 2
        fun y(v: Double) = (bot - (v - (mid - span / 2)) / span * (bot - top)).toFloat()
        // faint grid
        if (grid) for (i in 0..6) { val yy = top + (bot - top) * i / 6f; drawLine(Color(0xFF151920), Offset(0f, yy), Offset(size.width, yy), 1f) }
        val shift = phase * bw
        val list = bars.takeLast(n.toInt() + 2)
        list.forEachIndexed { i, b ->
            val x = right - (list.size - 1 - i) * bw - bw * 0.5f - shift + bw
            if (x < -bw || x > size.width + bw) return@forEachIndexed
            val up = b.c >= b.o
            val col = if (up) C.Emerald else C.Danger
            val edge = (x / (size.width * 0.22f)).coerceIn(0f, 1f) // dissolve into the left edge
            val a = (0.2f + 0.8f * edge) * dim
            // Solid colour pre-blended with the background: the wick never shows through the body
            val solid = androidx.compose.ui.graphics.lerp(C.Canvas, col, a.coerceIn(0f, 1f))
            val t = y(max(b.o, b.c)); val bt = y(min(b.o, b.c))
            drawLine(solid, Offset(x, y(b.h)), Offset(x, t), max(1.2f, bw * 0.08f))
            drawLine(solid, Offset(x, bt), Offset(x, y(b.l)), max(1.2f, bw * 0.08f))
            drawRect(solid, Offset(x - bw * 0.3f, t), Size(bw * 0.6f, max(1.5f, bt - t)))
        }
        // live price line
        val lastC = bars.last().c
        val ly = y(lastC)
        if (grid) drawLine(C.Emerald.copy(alpha = 0.30f * dim), Offset(0f, ly), Offset(size.width, ly), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 7f)))
        val lx = right + bw * 0.5f - shift
        drawCircle(C.Emerald.copy(alpha = dim), 3.2f * density, Offset(lx, ly))
        drawCircle(C.Emerald.copy(alpha = 0.18f * dim), (6f + 4f * phase) * density, Offset(lx, ly))
        // vertical vignette so the tape melts into the canvas (no box)
        if (vignette) {
        drawRect(Brush.verticalGradient(listOf(C.Canvas, Color.Transparent), startY = 0f, endY = top + 40f))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, C.Canvas), startY = bot - 30f, endY = size.height * 0.92f))
        }
    }
}