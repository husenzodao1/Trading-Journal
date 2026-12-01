package com.journal.app.i18n

import android.content.Context

/**
 * Забонҳо: тоҷикӣ (асосӣ) ва русӣ. Калиди тарҷума — худи матни тоҷикӣ;
 * агар тарҷума набошад, матни тоҷикӣ нишон дода мешавад. Параметрҳо: tr("Барои {pair} сабт нест", "pair" to p).
 */
object I18n {
    private const val PREF = "tj_prefs"
    private const val KEY = "lang"
    var lang: String = "tg"; private set

    fun init(ctx: Context) {
        lang = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, "tg").takeIf { it == "ru" || it == "tg" } ?: "tg"
    }
    fun set(ctx: Context, l: String) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, l).commit()
        lang = l
    }

    val months get() = if (lang == "ru") listOf("Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь")
        else listOf("Январ", "Феврал", "Март", "Апрел", "Май", "Июн", "Июл", "Август", "Сентябр", "Октябр", "Ноябр", "Декабр")
    val monthsShort get() = listOf("Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек")
    val weekdaysMini get() = if (lang == "ru") listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс") else listOf("Дш", "Сш", "Чш", "Пш", "Ҷм", "Шн", "Яш")
}

fun tr(s: String, vararg params: Pair<String, Any?>): String {
    var out = if (I18n.lang != "ru") s else RU[s] ?: run {
        // Фосилаҳои канорӣ («  Заметка») нигоҳ дошта мешаванд
        val core = s.trim(); val v = RU[core]
        if (v == null || core.isEmpty()) s else s.substring(0, s.indexOf(core)) + v + s.substring(s.indexOf(core) + core.length)
    }
    for ((k, v) in params) out = out.replace("{$k}", v.toString())
    return out
}

/** Тартиби алифбоӣ: аввал кириллӣ (А–я), баъд лотинӣ (A–Z); «#» нодида гирифта мешавад */
fun sortLabels(list: List<String>): List<String> {
    fun key(s: String) = s.removePrefix("#")
    fun cyr(s: String) = key(s).firstOrNull()?.let { it in 'Ѐ'..'ӿ' } ?: false
    val ru = java.text.Collator.getInstance(java.util.Locale("ru")).apply { strength = java.text.Collator.PRIMARY }
    val en = java.text.Collator.getInstance(java.util.Locale.ENGLISH).apply { strength = java.text.Collator.PRIMARY }
    return list.sortedWith { a, b ->
        val ca = cyr(a); val cb = cyr(b)
        if (ca != cb) (if (ca) -1 else 1) else (if (ca) ru else en).compare(key(a), key(b))
    }
}
