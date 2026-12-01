package com.journal.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T

/**
 * Рендерери Markdown барои ҷавобҳои AI: сарлавҳаҳо, **ғафс**, *курсив*, `код`, ~~хат~~,
 * рӯйхатҳо, қадамҳои рақамдор, ҷадвалҳо, иқтибос, блоки код ва хати ҷудокунанда.
 * Матни нопурра (ҳангоми streaming) низ дуруст намоиш дода мешавад.
 */
sealed interface MdBlock {
    data class H(val level: Int, val text: String) : MdBlock
    data class P(val text: String) : MdBlock
    data class Ul(val items: List<String>) : MdBlock
    data class Ol(val items: List<String>, val start: Int) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val text: String) : MdBlock
    data class Table(val head: List<String>, val rows: List<List<String>>, val align: List<TextAlign>) : MdBlock
    data object Hr : MdBlock
}

private val tableSep = Regex("""^\s*\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)*\|?\s*$""")
private val heading = Regex("""^(#{1,6})\s+(.*)$""")
private val hrRe = Regex("""^\s*([-*_])(\s*\1){2,}\s*$""")
private val ulRe = Regex("""^\s*[-*•]\s+""")
private val olRe = Regex("""^\s*(\d+)[.)]\s+""")
private val contRe = Regex("""^\s{2,}\S""")
private val quoteRe = Regex("""^\s*>""")
private val fenceRe = Regex("""^```""")
private fun cells(l: String) = l.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

fun parseMarkdown(src: String): List<MdBlock> {
    val lines = src.replace("\r", "").split('\n')
    val out = mutableListOf<MdBlock>()
    var i = 0
    fun isTable(at: Int) = lines[at].contains('|') && at + 1 < lines.size && tableSep.matches(lines[at + 1])
    while (i < lines.size) {
        val line = lines[i]
        if (line.isBlank()) { i++; continue }
        if (fenceRe.containsMatchIn(line.trim())) {
            val buf = mutableListOf<String>(); i++
            while (i < lines.size && !fenceRe.containsMatchIn(lines[i].trim())) buf += lines[i++]
            i++; out += MdBlock.Code(buf.joinToString("\n")); continue
        }
        val hm = heading.find(line)
        if (hm != null) { out += MdBlock.H(hm.groupValues[1].length, hm.groupValues[2].replace(Regex("""\s*#+\s*$"""), "")); i++; continue }
        if (hrRe.matches(line)) { out += MdBlock.Hr; i++; continue }
        if (isTable(i)) {
            val head = cells(line)
            val align = cells(lines[i + 1]).map { c -> when { c.startsWith(":") && c.endsWith(":") -> TextAlign.Center; c.endsWith(":") -> TextAlign.End; else -> TextAlign.Start } }
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].contains('|') && lines[i].isNotBlank()) rows += cells(lines[i++])
            out += MdBlock.Table(head, rows, align); continue
        }
        if (quoteRe.containsMatchIn(line)) {
            val buf = mutableListOf<String>()
            while (i < lines.size && quoteRe.containsMatchIn(lines[i])) buf += lines[i++].replace(Regex("""^\s*>\s?"""), "")
            out += MdBlock.Quote(buf.joinToString("\n")); continue
        }
        if (ulRe.containsMatchIn(line)) {
            val items = mutableListOf<String>()
            while (i < lines.size && (ulRe.containsMatchIn(lines[i]) || (contRe.containsMatchIn(lines[i]) && items.isNotEmpty()))) {
                val l = lines[i++]
                if (ulRe.containsMatchIn(l)) items += l.replace(ulRe, "") else items[items.lastIndex] = items.last() + " " + l.trim()
            }
            out += MdBlock.Ul(items); continue
        }
        val om = olRe.find(line)
        if (om != null) {
            val items = mutableListOf<String>()
            while (i < lines.size && (olRe.containsMatchIn(lines[i]) || (contRe.containsMatchIn(lines[i]) && items.isNotEmpty()))) {
                val l = lines[i++]
                if (olRe.containsMatchIn(l)) items += l.replace(olRe, "") else items[items.lastIndex] = items.last() + " " + l.trim()
            }
            out += MdBlock.Ol(items, om.groupValues[1].toIntOrNull() ?: 1); continue
        }
        val buf = mutableListOf<String>()
        while (i < lines.size && lines[i].isNotBlank() && !Regex("""^(#{1,6}\s|```|\s*>|\s*[-*•]\s+|\s*\d+[.)]\s+)""").containsMatchIn(lines[i]) && !isTable(i)) buf += lines[i++]
        if (buf.isEmpty()) { buf += lines[i++] }
        out += MdBlock.P(buf.joinToString("\n"))
    }
    return out
}

private val inlineRe = Regex("""(\*\*([^*]+?)\*\*|__([^_]+?)__|`([^`]+?)`|~~([^~]+?)~~|\*([^*\s][^*]*?)\*|(?<![\p{L}\d])_([^_\s][^_]*?)_(?![\p{L}\d]))""")

/** Inline: **ғафс**, __ғафс__, *курсив*, _курсив_, `код`, ~~хат~~ */
fun inlineMd(text: String): AnnotatedString = buildAnnotatedString { appendInline(text) }

private fun AnnotatedString.Builder.appendInline(text: String) {
    var last = 0
    for (m in inlineRe.findAll(text)) {
        if (m.range.first > last) append(text.substring(last, m.range.first).replace(Regex("""\*\*(?=\S*$)"""), ""))
        val g = m.groupValues
        when {
            g[2].isNotEmpty() || g[3].isNotEmpty() -> { pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = C.TextPrimary)); appendInline(g[2].ifEmpty { g[3] }); pop() }
            g[4].isNotEmpty() -> { pushStyle(SpanStyle(fontFamily = com.journal.app.ui.theme.Mono, fontSize = 12.5.sp, color = C.Emerald, background = C.Canvas)); append("\u2009${g[4]}\u2009"); pop() }
            g[5].isNotEmpty() -> { pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = C.TextMuted)); appendInline(g[5]); pop() }
            else -> { pushStyle(SpanStyle(fontStyle = FontStyle.Italic)); appendInline(g[6].ifEmpty { g[7] }); pop() }
        }
        last = m.range.last + 1
    }
    if (last < text.length) append(text.substring(last).replace(Regex("""\*\*(?=\S*$)"""), ""))
}

@Composable
fun Markdown(text: String, modifier: Modifier = Modifier) {
    val blocks = remember(text) { parseMarkdown(text) }
    val body = T.sans(15, color = C.TextPrimary.copy(alpha = 0.95f)).copy(lineHeight = 26.sp)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        blocks.forEach { b ->
            when (b) {
                is MdBlock.H -> Text(inlineMd(b.text), style = T.sans(if (b.level <= 1) 17 else if (b.level == 2) 16 else 15, FontWeight.SemiBold).copy(lineHeight = 23.sp), modifier = Modifier.padding(top = 4.dp))
                is MdBlock.P -> Text(inlineMd(b.text), style = body)
                is MdBlock.Ul -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    b.items.forEach { it ->
                        Row {
                            Box(Modifier.padding(top = 10.dp, end = 10.dp).size(5.dp).clip(CircleShape).background(C.Emerald))
                            Text(inlineMd(it), style = body, modifier = Modifier.weight(1f))
                        }
                    }
                }
                is MdBlock.Ol -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    b.items.forEachIndexed { idx, it ->
                        Row {
                            Box(Modifier.padding(top = 3.dp, end = 10.dp).height(20.dp).widthIn(min = 20.dp).clip(RoundedCornerShape(R2.Pill)).background(C.Surface).border(1.dp, C.Hairline, RoundedCornerShape(R2.Pill)).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                                Text("${b.start + idx}", style = T.mono(11, color = C.Emerald))
                            }
                            Text(inlineMd(it), style = body, modifier = Modifier.weight(1f))
                        }
                    }
                }
                is MdBlock.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(Modifier.width(2.dp).fillMaxHeightCompat().background(C.Emerald.copy(alpha = 0.6f)))
                    Text(inlineMd(b.text), style = body.copy(color = C.TextSecondary), modifier = Modifier.padding(start = 12.dp))
                }
                is MdBlock.Code -> Text(b.text, style = T.mono(12, color = C.TextPrimary).copy(fontSize = 12.5.sp, lineHeight = 19.sp), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(R2.Ctl)).background(C.Canvas).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).horizontalScroll(rememberScrollState()).padding(12.dp))
                MdBlock.Hr -> Box(Modifier.fillMaxWidth().height(1.dp).background(C.Hairline))
                is MdBlock.Table -> MdTable(b)
            }
        }
    }
}

private fun Modifier.fillMaxHeightCompat() = this.then(Modifier.fillMaxHeight())

@Composable
private fun MdTable(b: MdBlock.Table) {
    // Паҳнои сутунҳо аз рӯи матни воқеӣ (TextMeasurer); агар ҷадвал танг бошад — то паҳнои пурра васеъ мешавад,
    // агар васеъ бошад — уфуқӣ ҳаракат мекунад
    val tm = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val head = T.sans(13, FontWeight.SemiBold, C.TextSecondary); val cell = T.sans(13)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val avail = maxWidth
        val natural = remember(b) {
            b.head.indices.map { c ->
                val w = (listOf(tm.measure(inlineMd(b.head[c]), head).size.width) + b.rows.map { tm.measure(inlineMd(it.getOrNull(c).orEmpty()), cell).size.width }).max()
                with(density) { w.toDp() }.coerceAtMost(260.dp) + 26.dp
            }
        }
        val total = natural.fold(0.dp) { a, w -> a + w }
        val widths = if (total < avail) natural.map { it * (avail / total) } else natural
        val tableW = widths.fold(0.dp) { a, w -> a + w }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(R2.Ctl)).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).horizontalScroll(rememberScrollState())) {
            Column(Modifier.width(tableW)) {
                Row(Modifier.fillMaxWidth().background(C.Surface)) {
                    b.head.forEachIndexed { i, h -> Text(inlineMd(h), style = head, textAlign = b.align.getOrElse(i) { TextAlign.Start }, modifier = Modifier.width(widths[i]).padding(horizontal = 12.dp, vertical = 8.dp)) }
                }
                b.rows.forEach { r ->
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.Hairline))
                    Row {
                        b.head.indices.forEach { i -> Text(inlineMd(r.getOrNull(i).orEmpty()), style = cell, textAlign = b.align.getOrElse(i) { TextAlign.Start }, modifier = Modifier.width(widths[i]).padding(horizontal = 12.dp, vertical = 8.dp)) }
                    }
                }
            }
        }
    }
}
