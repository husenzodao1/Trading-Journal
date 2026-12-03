package com.journal.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.journal.app.domain.Candle
import com.journal.app.ui.chart.ChartTrade
import com.journal.app.ui.chart.NativeChart
import com.journal.app.ui.components.Markdown
import com.journal.app.ui.components.ToastHost
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.JournalTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.sin

/** Расми воқеии чарт ва Markdown (Robolectric NATIVE graphics) → build/render/(chart,markdown).png */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xxhdpi")
class RenderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun save(name: String): Bitmap {
        rule.waitForIdle()
        val b = rule.onNodeWithTag("shot").fetchSemanticsNode().boundsInRoot
        val root = rule.activity.window.decorView
        val full = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(android.graphics.Canvas(full))
        val bmp = Bitmap.createBitmap(full, b.left.toInt(), b.top.toInt(), b.width.toInt().coerceAtMost(full.width - b.left.toInt()), b.height.toInt().coerceAtMost(full.height - b.top.toInt()))
        val dir = File("build/render").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun candles(): List<Candle> {
        var p = 2650.0
        return (0 until 160).map { i ->
            val o = p; val c = o + sin(i / 7.0) * 3 + (if (i % 3 == 0) -1.2 else 1.4)
            p = c
            Candle(1_760_000_000L + i * 900L, o, maxOf(o, c) + 1.5, minOf(o, c) - 1.5, c)
        }
    }

    @Test fun chartRendersCandles() {
        val cs = candles()
        val trade = ChartTrade("BUY", cs[100].close, cs[130].close, cs[100].close - 8, cs[100].close + 15, 120.0, cs[100].time, cs[130].time)
        rule.setContent { JournalTheme { Box(Modifier.size(380.dp, 240.dp).testTag("shot")) { NativeChart(cs, trade, 2, true, null, "k", "Asia/Dushanbe", {}) } } }
        val bmp = save("chart")
        // Бояд пикселҳои сабз ва сурхи шамъҳо бошанд (на танҳо заминаи хокистарӣ)
        var green = 0; var red = 0
        for (x in 0 until bmp.width step 2) for (y in 0 until bmp.height step 2) {
            val px = bmp.getPixel(x, y)
            val r = (px shr 16) and 0xff; val g = (px shr 8) and 0xff; val b = px and 0xff
            if (g > 150 && r < 120 && b > 100) green++
            if (r > 180 && g < 120 && b < 120) red++
        }
        assertTrue("green=$green red=$red", green > 200 && red > 100)
    }

    @Test fun chartRendersDrawings() {
        val cs = candles()
        val ctx = rule.activity
        com.journal.app.ui.chart.DrawingStore.save(ctx, "T", listOf(
            com.journal.app.ui.chart.Drawing("1", "trend", com.journal.app.ui.chart.DPoint(cs[95].time.toDouble(), cs[95].low), com.journal.app.ui.chart.DPoint(cs[150].time.toDouble(), cs[150].high)),
            com.journal.app.ui.chart.Drawing("2", "rect", com.journal.app.ui.chart.DPoint(cs[110].time.toDouble(), cs[120].high + 4), com.journal.app.ui.chart.DPoint(cs[140].time.toDouble(), cs[120].low - 4)),
            com.journal.app.ui.chart.Drawing("3", "hline", com.journal.app.ui.chart.DPoint(cs[100].time.toDouble(), cs[100].close)),
            com.journal.app.ui.chart.Drawing("4", "fib", com.journal.app.ui.chart.DPoint(cs[105].time.toDouble(), cs[105].low), com.journal.app.ui.chart.DPoint(cs[125].time.toDouble(), cs[125].high)),
        ))
        val trade = ChartTrade("SELL", cs[100].close, cs[130].close, cs[100].close + 8, cs[100].close - 15, -40.0, cs[100].time, cs[130].time)
        rule.setContent { JournalTheme { Box(Modifier.size(380.dp, 240.dp).testTag("shot")) { NativeChart(cs, trade, 2, false, null, "k", "Asia/Dushanbe", {}, drawKey = "T") } } }
        save("drawings")
    }

    @Test fun dashboardCharts() {
        fun r(p: Double, day: Int, tags: List<String> = emptyList()) = com.journal.app.ui.screens.Row4(p, 1.0, "2026-12-%02dT10:00:00Z".format(day), "London", null, tags, 50, "XAUUSD")
        val groups = listOf(
            "100%" to listOf(r(30.0, 1), r(-10.0, 3), r(40.0, 6)),
            "Violations" to listOf(r(-20.0, 2), r(-30.0, 4), r(-34.6, 7)),
            "#Liquidity" to listOf(r(-16.75, 3)), "#London" to listOf(r(-16.75, 3)), "#SMC" to listOf(r(-16.75, 3)),
        )
        rule.setContent { JournalTheme { Column(Modifier.size(380.dp, 460.dp).background(C.Surface).padding(16.dp).testTag("shot")) {
            com.journal.app.ui.screens.GroupLines(groups, "Asia/Dushanbe")
            androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
            com.journal.app.ui.screens.GroupDonut(groups)
        } } }
        rule.mainClock.advanceTimeBy(2000)
        save("dashboard")
    }

    @Test fun markdownRenders() {
        val md = "### Хулосаи савдо\nНатиҷа **мусбат** аст ва `R:R 1:2`.\n\n1. Даромад дар сатҳи дастгирӣ\n2. SL зери минимум\n\n- нуқтаи якум\n- нуқтаи дуюм\n\n| Нишондиҳанда | Қимат |\n|---|--:|\n| Win Rate | 62% |\n| PnL | +\$420 |"
        rule.setContent { JournalTheme { Column(Modifier.size(380.dp, 520.dp).background(C.Canvas).padding(16.dp).testTag("shot")) { Markdown(md, Modifier.fillMaxWidth()) } } }
        save("markdown")
    }

    @Test fun emotionsRender() {
        rule.setContent { JournalTheme { Column(Modifier.size(400.dp, 560.dp).background(C.Canvas).padding(14.dp).testTag("shot"), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
            com.journal.app.ui.components.Emo.all.chunked(5).forEach { row ->
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    row.forEach { e -> com.journal.app.ui.screens.MoodPill(e, e.ru, small = true) }
                }
            }
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                com.journal.app.ui.screens.TagPill("#SMC"); com.journal.app.ui.screens.TagPill("#Breakout", selected = false)
            }
        } } }
        save("emotions")
    }

    @Test fun refreshToastNotes() {
        rule.mainClock.autoAdvance = false
        rule.setContent { JournalTheme { Column(Modifier.size(380.dp, 330.dp).background(C.Canvas).testTag("shot")) {
            Box(Modifier.fillMaxWidth().height(80.dp)) { com.journal.app.ui.components.RefreshCandles(Modifier.fillMaxWidth().height(80.dp), 1f, false) }
            Box(Modifier.fillMaxWidth().height(80.dp)) { com.journal.app.ui.components.RefreshCandles(Modifier.fillMaxWidth().height(80.dp), 1f, true) }
            Box(Modifier.fillMaxWidth().height(60.dp).background(C.Surface)) { com.journal.app.ui.screens.NotesCandles(Modifier.padding(start = 200.dp, top = 8.dp).size(104.dp, 44.dp)) }
            Box(Modifier.fillMaxWidth().height(110.dp)) {
                ToastHostPreview()
            }
        } } }
        rule.mainClock.advanceTimeBy(300)
        save("refresh")
    }

    @androidx.compose.runtime.Composable
    private fun androidx.compose.foundation.layout.BoxScope.ToastHostPreview() {
        ToastHost(ToastMsg(1, "Сработал Take-Profit: XAUUSD +\$120.00", ToastKind.OK)) {}
    }
}
