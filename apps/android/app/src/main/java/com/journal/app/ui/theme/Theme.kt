package com.journal.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journal.app.R

/** Токенҳои ранг — айнан мисли веб (SRS §2.1). Бе градиент, бе соя. */
object C {
    val Canvas = Color(0xFF0D0F13)
    val Surface = Color(0xFF14171D)
    val Elevated = Color(0xFF1A1E26)
    val Hairline = Color(0xFF22262F)
    val Active = Color(0xFF323846)
    val TextPrimary = Color(0xFFECEEF2)
    val TextSecondary = Color(0xFF7E8594)
    val TextMuted = Color(0xFF525866)
    val Emerald = Color(0xFF3ECF8E)
    val EmeraldHover = Color(0xFF34B87D)
    val Danger = Color(0xFFE05A5A)
    val Amber = Color(0xFFD4A359)
    val NavIdle = Color(0xFF6B7280)
}

/** Радиусҳо: карт 12, контрол 8, нишон 6 */
object R2 { val Card = 12.dp; val Ctl = 8.dp; val Pill = 6.dp }

/** Inter — интерфейс ва матни тоҷикӣ; JetBrains Mono — ҳамаи рақамҳо (tnum) */
val Inter = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold),
    Font(R.font.inter_700, FontWeight.Bold),
)
val Mono = FontFamily(
    Font(R.font.jetbrains_mono_400, FontWeight.Normal),
    Font(R.font.jetbrains_mono_500, FontWeight.Medium),
    Font(R.font.jetbrains_mono_600, FontWeight.SemiBold),
)

/** Manrope — the AI chat voice: rounder and more expressive than Inter, same calm geometry (Latin + Cyrillic) */
val Manrope = FontFamily(
    Font(R.font.manrope_400, FontWeight.Normal),
    Font(R.font.manrope_500, FontWeight.Medium),
    Font(R.font.manrope_600, FontWeight.SemiBold),
    Font(R.font.manrope_700, FontWeight.Bold),
)

object T {
    fun ai(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = C.TextPrimary) =
        TextStyle(fontFamily = Manrope, fontSize = size.sp, fontWeight = weight, color = color, letterSpacing = 0.sp)
    fun sans(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = C.TextPrimary) =
        TextStyle(fontFamily = Inter, fontSize = size.sp, fontWeight = weight, color = color, letterSpacing = (-0.05).sp)
    fun mono(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = C.TextPrimary) =
        TextStyle(fontFamily = Mono, fontSize = size.sp, fontWeight = weight, color = color, fontFeatureSettings = "tnum, zero")
}

@Composable
fun JournalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = C.Canvas, surface = C.Surface, primary = C.Emerald, onPrimary = C.Canvas,
            onBackground = C.TextPrimary, onSurface = C.TextPrimary, error = C.Danger, outline = C.Hairline,
            surfaceVariant = C.Elevated, onSurfaceVariant = C.TextSecondary,
        ),
        content = content,
    )
}
