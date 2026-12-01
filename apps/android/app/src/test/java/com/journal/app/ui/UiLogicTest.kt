package com.journal.app.ui

import com.journal.app.i18n.sortLabels
import com.journal.app.ui.components.MdBlock
import com.journal.app.ui.components.inlineMd
import com.journal.app.ui.components.parseMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiLogicTest {
    @Test fun sortsCyrillicFirstIgnoringHash() {
        val r = sortLabels(listOf("#Scalp", "#Пробой", "Breakout", "#Айсберг", "Ҳолат", "aaa"))
        assertEquals(listOf("#Айсберг", "#Пробой", "Ҳолат", "aaa", "Breakout", "#Scalp"), r)
    }

    @Test fun parsesMarkdownBlocks() {
        val md = """
            ### Хулоса
            Матни **ғафс** ва `код`.

            1. Қадами якум
            2. Қадами дуюм

            - нуқта
            | A | B |
            |---|--:|
            | 1 | 2 |
        """.trimIndent()
        val b = parseMarkdown(md)
        assertTrue(b[0] is MdBlock.H && (b[0] as MdBlock.H).level == 3)
        assertTrue(b[1] is MdBlock.P)
        assertEquals(listOf("Қадами якум", "Қадами дуюм"), (b[2] as MdBlock.Ol).items)
        assertEquals(listOf("нуқта"), (b[3] as MdBlock.Ul).items)
        val t = b[4] as MdBlock.Table
        assertEquals(listOf("A", "B"), t.head); assertEquals(listOf(listOf("1", "2")), t.rows)
    }

    @Test fun inlineStripsMarkers() {
        assertEquals("Матни ғафс ва \u2009код\u2009.", inlineMd("Матни **ғафс** ва `код`.").text)
        assertEquals("нопурра ", inlineMd("нопурра **").text) // ҳангоми streaming
    }
}
