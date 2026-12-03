package com.journal.app.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.journal.app.MainActivity
import com.journal.app.R
import com.journal.app.data.remote.ApiClient
import com.journal.app.domain.Fmt
import com.journal.app.i18n.tr
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Phone notifications: trade events (open, close, SL, TP, limit fill), session openings with a «Начинать» button,
 * and a few messages at random times of the day. Every event is posted once (de-duplicated by trade id + status).
 */
object Notifier {
    const val CH_TRADES = "trades"; const val CH_SESSIONS = "sessions"; const val CH_TIPS = "tips"
    private const val PREFS = "notify_state"

    fun channels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH_TRADES, tr("Сделки"), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_SESSIONS, tr("Торговые сессии"), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_TIPS, tr("Советы и напоминания"), NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun allowed(ctx: Context) = (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    private fun openApp(ctx: Context, code: Int) = PendingIntent.getActivity(ctx, code, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    @android.annotation.SuppressLint("MissingPermission")
    fun post(ctx: Context, channel: String, id: Int, title: String, text: String, action: String? = null) {
        if (!allowed(ctx)) return
        channels(ctx)
        val b = NotificationCompat.Builder(ctx, channel).setSmallIcon(R.drawable.ic_launcher_mono).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(openApp(ctx, id))
            .setColor(0xFF10B981.toInt()).setPriority(if (channel == CH_TIPS) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
        if (action != null) b.addAction(0, action, openApp(ctx, id + 1))
        runCatching { NotificationManagerCompat.from(ctx).notify(id, b.build()) }
    }

    /** A trade event; returns false when this exact event was already announced */
    fun trade(ctx: Context, tradeId: String, status: String, text: String): Boolean {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "t:$tradeId"
        if (p.getString(key, null) == status) return false
        p.edit().putString(key, status).apply()
        post(ctx, CH_TRADES, tradeId.hashCode(), "Trade Atlas", text)
        return true
    }

    /** Remember the current status without announcing it (first sight of a trade) */
    fun seen(ctx: Context, tradeId: String, status: String) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!p.contains("t:$tradeId")) p.edit().putString("t:$tradeId", status).apply()
    }

    fun knownStatus(ctx: Context, tradeId: String): String? = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("t:$tradeId", null)

    /** Message for a status change of a trade */
    fun tradeText(pair: String, status: String, reason: String?, pnl: Double): String = when {
        status == "CLOSED" && reason == "sl" -> tr("Сработал Stop-Loss: {p}", "p" to "$pair ${Fmt.money(pnl, true)}")
        status == "CLOSED" && reason == "tp" -> tr("Сработал Take-Profit: {p}", "p" to "$pair ${Fmt.money(pnl, true)}")
        status == "CLOSED" -> tr("Сделка закрыта: {p}", "p" to "$pair ${Fmt.money(pnl, true)}")
        status == "OPEN" -> tr("Лимитный ордер исполнен: {p}", "p" to pair)
        else -> tr("Сделка обновлена: {p}", "p" to pair)
    }

    /** Everything that runs by itself: trade watcher, next session alarm, next random message */
    fun scheduleAll(ctx: Context) {
        channels(ctx)
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("trade-watch", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<TradeWatchWorker>(15, TimeUnit.MINUTES).setConstraints(net).build())
        Sessions.scheduleNext(ctx)
        Tips.scheduleNext(ctx, force = false)
    }
}

/** Session openings (UTC, the same borders the journal uses): Asia 22:00, London 08:00, New York 13:00. No weekend alarms. */
object Sessions {
    data class Open(val name: String, val at: ZonedDateTime)
    private val opens = listOf(LocalTime.of(8, 0) to "London", LocalTime.of(13, 0) to "NewYork", LocalTime.of(22, 0) to "Asia")

    private fun marketOpen(t: ZonedDateTime): Boolean = when (t.dayOfWeek) {
        DayOfWeek.SATURDAY -> false
        DayOfWeek.SUNDAY -> t.hour >= 22
        DayOfWeek.FRIDAY -> t.hour < 21
        else -> true
    }

    fun next(now: ZonedDateTime = ZonedDateTime.now(ZoneOffset.UTC)): Open {
        var day = now.toLocalDate()
        repeat(9) {
            opens.forEach { (time, name) ->
                val at = ZonedDateTime.of(day, time, ZoneOffset.UTC)
                if (at.isAfter(now.plusSeconds(30)) && marketOpen(at)) return Open(name, at)
            }
            day = day.plusDays(1)
        }
        return Open("London", now.plusDays(1))
    }

    fun title(name: String) = when (name) { "London" -> tr("Лондон"); "NewYork" -> tr("Нью-Йорк"); else -> tr("Азия") }

    fun scheduleNext(ctx: Context) {
        val n = next()
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(ctx, 7001, Intent(ctx, AlarmReceiver::class.java).setAction(AlarmReceiver.SESSION).putExtra("name", n.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val at = n.at.toInstant().toEpochMilli()
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        runCatching { if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
            .onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
    }
}

/** A few friendly messages a day at random times (between 10:00 and 21:00 on the phone's clock) */
object Tips {
    private fun texts() = listOf(
        tr("Проверь свои правила перед следующей сделкой."),
        tr("Лучшая сделка — по плану. Где твой стоп?"),
        tr("Запиши эмоции после сделки — это сильнее любой стратегии."),
        tr("Сегодня без мести рынку: один сетап, одна сделка."),
        tr("Загляни в аналитику: какая сессия даёт тебе больше всего?"),
        tr("Риск на сделку под контролем? Проверь объём."),
        tr("Пауза — тоже позиция. Не торгуй от скуки."),
        tr("Отметь, что сработало сегодня, и повтори это завтра."),
    )

    fun scheduleNext(ctx: Context, force: Boolean) {
        val p = ctx.getSharedPreferences("notify_state", Context.MODE_PRIVATE)
        val planned = p.getLong("tip_at", 0L)
        if (!force && planned > System.currentTimeMillis()) return
        val zone = ZoneId.systemDefault()
        var at = ZonedDateTime.now(zone).plusMinutes(Random.nextLong(240, 600))
        if (at.hour < 10) at = at.withHour(10).withMinute(Random.nextInt(0, 60))
        if (at.hour >= 21) at = at.plusDays(1).withHour(10 + Random.nextInt(0, 3)).withMinute(Random.nextInt(0, 60))
        val ms = at.toInstant().toEpochMilli()
        p.edit().putLong("tip_at", ms).apply()
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(ctx, 7002, Intent(ctx, AlarmReceiver::class.java).setAction(AlarmReceiver.TIP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi) }
    }

    fun random() = texts().random()
}

class AlarmReceiver : BroadcastReceiver() {
    companion object { const val SESSION = "com.journal.app.SESSION"; const val TIP = "com.journal.app.TIP" }
    override fun onReceive(ctx: Context, intent: Intent) {
        com.journal.app.i18n.I18n.init(ctx.applicationContext)
        when (intent.action) {
            SESSION -> {
                val name = intent.getStringExtra("name") ?: "London"
                Notifier.post(ctx, Notifier.CH_SESSIONS, 7100 + name.hashCode() % 50, "Trade Atlas",
                    tr("Сессия {s} началась, начинаем?", "s" to Sessions.title(name)), action = tr("Начинать"))
                Sessions.scheduleNext(ctx)
            }
            TIP -> { Notifier.post(ctx, Notifier.CH_TIPS, 7200, "Trade Atlas", Tips.random()); Tips.scheduleNext(ctx, force = true) }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED, "android.intent.action.TIME_SET" -> Notifier.scheduleAll(ctx)
        }
    }
}

/** Every 15 minutes in the background: compares trade statuses with the last known ones and announces changes */
@HiltWorker
class TradeWatchWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted params: WorkerParameters,
    private val api: ApiClient,
) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = try {
        com.journal.app.i18n.I18n.init(applicationContext)
        val trades = api.bootstrap().trades
        trades.forEach { t ->
            val known = Notifier.knownStatus(applicationContext, t.id)
            if (known == null) Notifier.seen(applicationContext, t.id, t.status)
            else if (known != t.status) Notifier.trade(applicationContext, t.id, t.status, Notifier.tradeText(t.pair, t.status, t.closeReason, t.pnl))
        }
        Result.success()
    } catch (e: Exception) { Result.success() }
}

