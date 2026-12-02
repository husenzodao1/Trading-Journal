package com.journal.app.ui.components

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.journal.app.i18n.I18n
import com.journal.app.ui.theme.C

/**
 * 24 custom minimal emotion icons (24×24, stroke 1.5 — same language as the Lucide set):
 * a face outline with expressive eyes/brows/mouth and small accents. Each emotion has a
 * tone (positive / neutral / negative) used for the accent colour.
 */
data class Emotion(val key: String, val ru: String, val en: String, val tone: Int, val icon: ImageVector) {
    val label get() = if (I18n.lang == "en") en else ru
    val color: Color get() = when (tone) { 1 -> C.Emerald; -1 -> C.Danger; else -> C.Amber }
}

object Emo {
    private const val FACE = "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0"
    private fun face(name: String, vararg d: String): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        (listOf(FACE) + d).forEach {
            b.addPath(addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = 1.5f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
        return b.build()
    }
    private const val DOTS = "M9 10h.01M15 10h.01"
    private const val SMILE = "M8.5 14.5c1.6 1.8 5.4 1.8 7 0"
    private const val FROWN = "M8.8 16.3c1.6-1.6 4.8-1.6 6.4 0"
    private const val FLAT = "M9.5 15.2h5"
    private const val ANGRY = "M7.8 8.2l2.6 1.1M16.2 8.2l-2.6 1.1"
    private const val WORRY = "M8 9.2l2.4-1M16 9.2l-2.4-1"
    private const val WAVY = "M8.2 15.6l1.25-.9 1.25.9 1.25-.9 1.25.9 1.25-.9 1.25.9"

    val all: List<Emotion> = listOf(
        Emotion("calm", "Спокойствие", "Calm", 1, face("calm", "M8.4 10.4c.6.5 1.6.5 2.2 0M13.4 10.4c.6.5 1.6.5 2.2 0", "M9.5 14.8c1.4.9 3.6.9 5 0")),
        Emotion("confident", "Уверенность", "Confident", 1, face("confident", DOTS, "M7.8 8.3l2.2-.6M16.2 8.3l-2.2-.6", SMILE)),
        Emotion("focus", "Фокус", "Focus", 1, face("focus", "M8.3 10h2.4M13.3 10h2.4", "M10 15h4", "M12 1.5v1.6M12 20.9v1.6")),
        Emotion("patience", "Терпение", "Patience", 1, face("patience", "M8.4 10.6c.6-.5 1.6-.5 2.2 0M13.4 10.6c.6-.5 1.6-.5 2.2 0", "M10 15.2c1.2.5 2.8.5 4 0")),
        Emotion("joy", "Радость", "Joy", 1, face("joy", "M8.4 10.4c.6-.8 1.6-.8 2.2 0M13.4 10.4c.6-.8 1.6-.8 2.2 0", "M8 13.6h8c-.6 2.9-7.4 2.9-8 0z")),
        Emotion("satisfaction", "Удовлетворение", "Satisfaction", 1, face("satisfaction", DOTS, SMILE, "M17.5 4.5l.8 1.6 1.7.3-1.2 1.2.3 1.7")),
        Emotion("hope", "Надежда", "Hope", 1, face("hope", "M9 9.3h.01M15 9.3h.01", "M10 14.8c1.2.7 2.8.7 4 0", "M19 3.2v2.4M17.8 4.4h2.4")),
        Emotion("discipline", "Дисциплина", "Discipline", 1, face("discipline", "M8.3 10h2.4M13.3 10h2.4", FLAT, "M9.6 6.6h4.8")),
        Emotion("neutral", "Нейтрально", "Neutral", 0, face("neutral", DOTS, FLAT)),
        Emotion("doubt", "Сомнение", "Doubt", 0, face("doubt", DOTS, "M8 8.6l2.4-.4M14 7.6l2.2 1", "M9.5 15.6l5-1")),
        Emotion("boredom", "Скука", "Boredom", 0, face("boredom", "M8.4 10.2h2.2M13.4 10.2h2.2", "M10.5 15.4h4")),
        Emotion("tired", "Усталость", "Tired", 0, face("tired", "M8.4 10.6c.6.4 1.6.4 2.2 0M13.4 10.6c.6.4 1.6.4 2.2 0", "M11 15.4a1 1 0 1 0 2 0a1 1 0 1 0-2 0", "M17.4 3.6h2l-2 2h2")),
        Emotion("euphoria", "Эйфория", "Euphoria", 0, face("euphoria", "M8 9.2l1 1.4 1-1.4M14 9.2l1 1.4 1-1.4", "M8 13.4h8c-.4 3.6-7.6 3.6-8 0z", "M4.2 4.2l1.2 1.2M19.8 4.2l-1.2 1.2")),
        Emotion("excitement", "Азарт", "Excitement", 0, face("excitement", "M8.5 10a.5.5 0 1 0 1 0a.5.5 0 1 0-1 0M14.5 10a.5.5 0 1 0 1 0a.5.5 0 1 0-1 0", SMILE, "M20 9.5l1.6-.8M20 12h1.8M20 14.5l1.6.8")),
        Emotion("greed", "Жадность", "Greed", -1, face("greed", "M8.6 8.8h1.8v2.4H8.6zM13.6 8.8h1.8v2.4h-1.8z", "M8.5 14.2c1.6 2.2 5.4 2.2 7 0", "M12 1.6v2.2")),
        Emotion("fomo", "FOMO", "FOMO", -1, face("fomo", "M8 10a1 1 0 1 0 2 0a1 1 0 1 0-2 0M14 10a1 1 0 1 0 2 0a1 1 0 1 0-2 0", "M11 15.6a1 1 0 1 0 2 0a1 1 0 1 0-2 0", "M1.6 9.5h1.6M1.4 12h1.8M1.6 14.5h1.6")),
        Emotion("impulsive", "Импульсивность", "Impulsive", -1, face("impulsive", DOTS, "M9.5 15.4l1.6-.9 1.8.9 1.6-.9", "M13 1.8l-2.2 3.4h2.4l-2 3")),
        Emotion("impatience", "Нетерпение", "Impatience", -1, face("impatience", DOTS, "M9.5 15.6l5-.6", "M18.6 4.4a2 2 0 1 1 0 .01M18.6 3.4v1.1l.7.4")),
        Emotion("anxiety", "Тревога", "Anxiety", -1, face("anxiety", DOTS, WORRY, WAVY)),
        Emotion("fear", "Страх", "Fear", -1, face("fear", "M8.2 10a.8.8 0 1 0 1.6 0a.8.8 0 1 0-1.6 0M14.2 10a.8.8 0 1 0 1.6 0a.8.8 0 1 0-1.6 0", WORRY, "M10 16.2c.4-1.2 3.6-1.2 4 0")),
        Emotion("stress", "Стресс", "Stress", -1, face("stress", "M8.4 9.4l2 1-2 1M15.6 9.4l-2 1 2 1", "M9 15.2h6M10.5 14.4v1.6M13.5 14.4v1.6", "M18.4 5.2c0 1 .8 1.8.8 1.8s.8-.8.8-1.8-.8-1.8-.8-1.8-.8.8-.8 1.8z")),
        Emotion("irritation", "Раздражение", "Irritation", -1, face("irritation", DOTS, "M8 8.8l2.4.6M16 8.8l-2.4.6", FLAT)),
        Emotion("anger", "Злость", "Anger", -1, face("anger", DOTS, ANGRY, FROWN)),
        Emotion("revenge", "Месть рынку", "Revenge", -1, face("revenge", DOTS, ANGRY, "M8.6 14.6h6.8M8.6 14.6l1.1 1.3 1.1-1.3 1.2 1.3 1.1-1.3 1.2 1.3 1.1-1.3")),
        Emotion("disappointment", "Разочарование", "Disappointment", -1, face("disappointment", "M8.4 10.6c.6.4 1.6.4 2.2 0M13.4 10.6c.6.4 1.6.4 2.2 0", FROWN)),
    )
    private val byKey = all.associateBy { it.key }

    /** Keyword guess for labels the user already has (any language) */
    private val hints = listOf(
        "calm" to listOf("спокой", "calm", "ором", "сокит"), "confident" to listOf("уверен", "confid", "боварӣ", "эътимод"),
        "focus" to listOf("фокус", "focus", "диққат", "концентр"), "patience" to listOf("терпен", "patien", "сабр"),
        "joy" to listOf("радост", "joy", "хурсанд", "шод"), "satisfaction" to listOf("удовлет", "satisf", "қаноат", "доволь"),
        "hope" to listOf("надеж", "hope", "умед"), "discipline" to listOf("дисципл", "discipl", "интизом"),
        "neutral" to listOf("нейтрал", "neutral", "бетараф", "норм"), "doubt" to listOf("сомнен", "doubt", "шубҳа", "неуверен"),
        "boredom" to listOf("скук", "bored", "дилтанг"), "tired" to listOf("устал", "tired", "хаста"),
        "euphoria" to listOf("эйфор", "euphor"), "excitement" to listOf("азарт", "excit", "ҳаяҷон", "вдохнов"),
        "greed" to listOf("жадн", "greed", "тамаъ", "ҳирс"), "fomo" to listOf("fomo", "фомо", "упуст"),
        "impulsive" to listOf("импульс", "impuls"), "impatience" to listOf("нетерп", "impatien", "шитоб", "спеш", "беқарор"),
        "anxiety" to listOf("тревог", "anxi", "изтироб", "нерв", "волн"), "fear" to listOf("страх", "fear", "тарс", "бояз"),
        "stress" to listOf("стресс", "stress", "фишор"), "irritation" to listOf("раздраж", "irrit", "асабон"),
        "anger" to listOf("злост", "гнев", "anger", "angry", "ғазаб", "хашм"), "revenge" to listOf("мест", "reveng", "қасос", "интиқом"),
        "disappointment" to listOf("разочар", "disappoint", "ноумед", "грус", "sad"),
    )

    private const val PREF = "tj_emotions"
    /** Icon chosen for a label: user's explicit choice → keyword guess → neutral */
    fun of(ctx: Context, label: String?): Emotion {
        if (label.isNullOrBlank()) return byKey["neutral"]!!
        all.firstOrNull { it.ru.equals(label, true) || it.en.equals(label, true) }?.let { return it }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(label.lowercase(), null)?.let { k -> byKey[k]?.let { return it } }
        val l = label.lowercase()
        return hints.firstOrNull { (_, ws) -> ws.any { it in l } }?.let { byKey[it.first] } ?: byKey["neutral"]!!
    }
    fun remember(ctx: Context, label: String, key: String) { ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(label.lowercase(), key).apply() }
}
