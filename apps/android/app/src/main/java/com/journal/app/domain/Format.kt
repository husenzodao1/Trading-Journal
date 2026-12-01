package com.journal.app.domain

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.abs

/** Форматкунии тоҷикӣ: санаҳо ва рақамҳо */
object Fmt {
    val MONTHS = listOf("Январ", "Феврал", "Март", "Апрел", "Май", "Июн", "Июл", "Август", "Сентябр", "Октябр", "Ноябр", "Декабр")
    val MONTHS_SHORT = listOf("Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек")
    val WEEKDAYS_MINI = listOf("Дш", "Сш", "Чш", "Пш", "Ҷм", "Шн", "Яш")

    fun zone(tz: String?): ZoneId = runCatching { ZoneId.of(tz ?: "Asia/Dushanbe") }.getOrDefault(ZoneId.of("Asia/Dushanbe"))
    fun zdt(iso: String, tz: String?): ZonedDateTime = Instant.parse(iso).atZone(zone(tz))
    fun epoch(iso: String): Long = runCatching { Instant.parse(iso).epochSecond }.getOrDefault(0L)
    fun dayIso(iso: String, tz: String?): String = zdt(iso, tz).toLocalDate().toString()
    fun todayIso(tz: String?): String = ZonedDateTime.now(zone(tz)).toLocalDate().toString()

    fun dateShort(iso: String, tz: String?): String { val d = zdt(iso, tz); return "${d.dayOfMonth} ${MONTHS_SHORT[d.monthValue - 1]} ${d.year}" }
    fun dateHeader(iso: String, tz: String?) = dateShort(iso, tz).uppercase(Locale("tg"))
    fun time(iso: String, tz: String?): String { val d = zdt(iso, tz); return String.format(Locale.US, "%02d:%02d", d.hour, d.minute) }
    fun timeEpoch(sec: Long, tz: String?): String { val d = Instant.ofEpochSecond(sec).atZone(zone(tz)); return String.format(Locale.US, "%02d:%02d", d.hour, d.minute) }

    fun money(v: Double, signed: Boolean = false): String {
        val a = String.format(Locale.US, "%,.2f", abs(v))
        return if (signed) "${if (v >= 0) "+" else "-"}$$a" else "${if (v < 0) "-" else ""}$$a"
    }
    fun price(v: Double?, dec: Int): String = if (v == null || !v.isFinite()) "—" else String.format(Locale.US, "%.${dec}f", v)
    fun rr(v: Double, dp: Int = 1): String = "${if (v >= 0) "+" else ""}${String.format(Locale.US, "%.${dp}f", v)}R"
    fun pct(v: Double, dp: Int = 1): String = "${String.format(Locale.US, "%.${dp}f", v)}%"
}
