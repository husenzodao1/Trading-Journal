package com.journal.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Нишонаҳои Lucide (24×24, stroke 1.5, бе ҳошия/замина) — бе вобастагии берунӣ.
 * Роҳҳо аз маҷмӯи расмии Lucide (ISC) гирифта шудаанд.
 */
object Ic {
    private fun icon(name: String, vararg d: String, fill: Boolean = false, stroke: Float = 1.5f): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        d.forEach {
            b.addPath(
                pathData = addPathNodes(it),
                fill = if (fill) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black), strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }
    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx + r} ${cy}a$r $r 0 1 1 ${-2 * r} 0a$r $r 0 1 1 ${2 * r} 0"
    private fun rect(x: Float, y: Float, w: Float, h: Float, rx: Float) =
        "M${x + rx} ${y}h${w - 2 * rx}a$rx $rx 0 0 1 $rx ${rx}v${h - 2 * rx}a$rx $rx 0 0 1 ${-rx} ${rx}h${-(w - 2 * rx)}a$rx $rx 0 0 1 ${-rx} ${-rx}v${-(h - 2 * rx)}a$rx $rx 0 0 1 $rx ${-rx}z"

    val Plus = icon("plus", "M5 12h14", "M12 5v14")
    val PlusBold = icon("plus-b", "M5 12h14", "M12 5v14", stroke = 2.25f)
    val X = icon("x", "M18 6 6 18", "m6 6 12 12")
    val Settings = icon("settings", "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z", circle(12f, 12f, 3f))
    val CandlestickChart = icon("candlestick", "M9 5v4", rect(7f, 9f, 4f, 6f, 1f), "M9 15v2", "M17 3v2", rect(15f, 5f, 4f, 8f, 1f), "M17 13v3", "M3 3v18h18")
    val BarChart2 = icon("bar-chart-2", "M18 20V10", "M12 20V4", "M6 20v-6")
    val Calendar = icon("calendar", "M8 2v4", "M16 2v4", rect(3f, 4f, 18f, 18f, 2f), "M3 10h18")
    val Sparkles = icon("sparkles", "M9.937 15.5A2 2 0 0 0 8.5 14.063l-6.135-1.582a.5.5 0 0 1 0-.962L8.5 9.936A2 2 0 0 0 9.937 8.5l1.582-6.135a.5.5 0 0 1 .963 0L14.063 8.5A2 2 0 0 0 15.5 9.937l6.135 1.581a.5.5 0 0 1 0 .964L15.5 14.063a2 2 0 0 0-1.437 1.437l-1.582 6.135a.5.5 0 0 1-.963 0z", "M20 3v4", "M22 5h-4", "M4 17v2", "M5 18H3")
    val Search = icon("search", circle(11f, 11f, 8f), "m21 21-4.3-4.3")
    val Sliders = icon("sliders", "M21 4h-7", "M10 4H3", "M21 12h-9", "M8 12H3", "M21 20h-5", "M12 20H3", "M14 2v4", "M8 10v4", "M16 18v4")
    val Lock = icon("lock", rect(3f, 11f, 18f, 11f, 2f), "M7 11V7a5 5 0 0 1 10 0v4")
    val LockOpen = icon("lock-open", rect(3f, 11f, 18f, 11f, 2f), "M7 11V7a5 5 0 0 1 9.9-1")
    val ChevronDown = icon("chev-d", "m6 9 6 6 6-6")
    val ChevronLeft = icon("chev-l", "m15 18-6-6 6-6")
    val ChevronRight = icon("chev-r", "m9 18 6-6-6-6")
    val ScanSearch = icon("scan-search", "M3 7V5a2 2 0 0 1 2-2h2", "M17 3h2a2 2 0 0 1 2 2v2", "M21 17v2a2 2 0 0 1-2 2h-2", "M7 21H5a2 2 0 0 1-2-2v-2", circle(12f, 12f, 3f), "m16 16-1.9-1.9")
    val Play = icon("play", "M6 3l14 9-14 9V3z", stroke = 1.75f)
    val Pause = icon("pause", rect(14f, 4f, 4f, 16f, 1f), rect(6f, 4f, 4f, 16f, 1f), stroke = 1.75f)
    val StepForward = icon("step", "M18 4v16", "M6 4l10 8-10 8z")
    val RotateCcw = icon("rotate", "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5")
    val Maximize2 = icon("max", "M15 3h6v6", "M9 21H3v-6", "M21 3l-7 7", "M3 21l7-7")
    val Minimize2 = icon("min", "M4 14h6v6", "M20 10h-6V4", "M14 10l7-7", "M3 21l7-7")
    val Check = icon("check", "M20 6 9 17l-5-5", stroke = 1.75f)
    val Circle = icon("circle", circle(12f, 12f, 9f), stroke = 1.75f)
    val ImagePlus = icon("image-plus", "M16 5h6", "M19 2v6", "M21 11.5V19a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h7.5", "m21 15-3.086-3.086a2 2 0 0 0-2.828 0L6 21", circle(9f, 9f, 2f))
    val SquarePen = icon("square-pen", "M12 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7", "M18.375 2.625a1 1 0 0 1 3 3l-9.013 9.014a2 2 0 0 1-.853.505l-2.873.84a.5.5 0 0 1-.62-.62l.84-2.873a2 2 0 0 1 .506-.852z")
    val ArrowUp = icon("arrow-up", "m5 12 7-7 7 7", "M12 19V5", stroke = 2.25f)
    val Stop = icon("stop", rect(5f, 5f, 14f, 14f, 2f), fill = true)
    val Copy = icon("copy", rect(8f, 8f, 14f, 14f, 2f), "M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2")
    val Trash = icon("trash", "M3 6h18", "M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6", "M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2", "M10 11v6", "M14 11v6")
    val FileText = icon("file-text", "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7z", "M14 2v4a2 2 0 0 0 2 2h4", "M10 9H8", "M16 13H8", "M16 17H8")
    val Download = icon("download", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "M7 10l5 5 5-5", "M12 15V3")
    val KeyRound = icon("key", "M2.586 17.414A2 2 0 0 0 2 18.828V21a1 1 0 0 0 1 1h3a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1h1a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1h.172a2 2 0 0 0 1.414-.586l.814-.814a6.5 6.5 0 1 0-4-4z", circle(16.5f, 7.5f, 0.5f))
    val LogOut = icon("log-out", "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4", "M16 17l5-5-5-5", "M21 12H9")
    val Database = icon("database", "M21 5c0 1.66-4.03 3-9 3S3 6.66 3 5s4.03-3 9-3 9 1.34 9 3z", "M3 5v14a9 3 0 0 0 18 0V5", "M3 12a9 3 0 0 0 18 0")
    val ShieldAlert = icon("shield", "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z", "M12 8v4", "M12 16h.01")
    val Star = icon("star", "M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z")
    val StarFilled = icon("star-f", "M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z", fill = true)
    val Smartphone = icon("phone", rect(5f, 2f, 14f, 20f, 2f), "M12 18h.01")
    val ExternalLink = icon("ext", "M15 3h6v6", "M10 14 21 3", "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6")
    val ListRows = icon("list", "M8 6h13", "M8 12h13", "M8 18h13", "M3 6h.01", "M3 12h.01", "M3 18h.01")
    val LineChart = icon("line-chart", "M3 3v18h18", "m19 9-5 5-4-4-3 3")
    val Wallet = icon("wallet", "M19 7V4a1 1 0 0 0-1-1H5a2 2 0 0 0 0 4h15a1 1 0 0 1 1 1v4h-3a2 2 0 0 0 0 4h3a1 1 0 0 0 1-1v-2a1 1 0 0 0-1-1", "M3 5v14a2 2 0 0 0 2 2h15a1 1 0 0 0 1-1v-4")
    val TrendLine = icon("trend-line", "M6.2 17.8 17.8 6.2", circle(5f, 19f, 1.8f), circle(19f, 5f, 1.8f))
    val RayLine = icon("ray-line", "M6.2 17.8 21 3", circle(5f, 19f, 1.8f), "m21 3-4 .5", "m21 3-.5 4")
    val HLine = icon("h-line", "M3 12h18", circle(12f, 12f, 1.8f))
    val VLine = icon("v-line", "M12 3v18", circle(12f, 12f, 1.8f))
    val RectTool = icon("rect-tool", rect(4f, 6f, 16f, 12f, 1.5f))
    val Fib = icon("fib", "M3 4h18", "M3 9h18", "M3 13h18", "M3 20h18")
    val PieChart = icon("pie-chart", "M21 12c.552 0 1.005-.449.95-.998a10 10 0 0 0-8.953-8.951c-.55-.055-.998.398-.998.95v8a1 1 0 0 0 1 1z", "M21.21 15.89A10 10 0 1 1 8 2.83")
    val Ban = icon("ban", circle(12f, 12f, 10f), "m4.9 4.9 14.2 14.2")
    val ChevronsRight = icon("chevrons-right", "m6 17 5-5-5-5", "m13 17 5-5-5-5")
    val Pencil = icon("pencil", "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z", "m15 5 4 4")
    /** Notebook with a candle inside — the Notes mark */
    val NoteCandle = icon("note-candle", rect(4f, 2f, 16f, 20f, 2.5f), "M2 7h3", "M2 12h3", "M2 17h3", "M13 6.5v2.5", rect(11f, 9f, 4f, 6f, 1f), "M13 15v2.5")
    val Notebook = icon("notebook", "M2 6h4", "M2 10h4", "M2 14h4", "M2 18h4", rect(4f, 2f, 16f, 20f, 2f), "M16 2v20")
    val ArrowLeft = icon("arrow-left", "m12 19-7-7 7-7", "M19 12H5")
    val Languages = icon("languages", "m5 8 6 6", "m4 14 6-6 2-3", "M2 5h12", "M7 2h1", "m22 22-5-10-5 10", "M14 18h6")
    val Loader = icon("loader", "M21 12a9 9 0 1 1-6.219-8.56")
    val Inbox = icon("inbox", "M22 12h-6l-2 3h-4l-2-3H2", "M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z")
}
