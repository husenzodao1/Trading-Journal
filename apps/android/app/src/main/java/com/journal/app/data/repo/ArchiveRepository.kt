package com.journal.app.data.repo

import android.content.Context
import android.os.Build
import com.journal.app.data.local.AppDatabase
import com.journal.app.data.local.ArchivedTrade
import com.journal.app.data.remote.ApiClient
import com.journal.app.data.remote.ConfirmItem
import com.journal.app.data.remote.ConfirmReq
import com.journal.app.data.remote.StorageStatusDto
import com.journal.app.domain.Candle
import com.journal.app.domain.Fmt
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ҳифзи Supabase аз пуршавӣ: ТАНҲО вақте ки база ба ҳадди «сахт» (≥85%) мерасад,
 * савдоҳои хеле кӯҳна (≥90 рӯз) бо чарт ва скриншотҳо ба телефон интиқол меёбанд:
 *   1) сервер бастаҳо медиҳад (савдо + шамъҳо + URL-и скриншот + checksum);
 *   2) телефон скриншотҳоро зеркашӣ ва ҳамаро дар Room нигоҳ медорад;
 *   3) аз Room бозхонда, якпорчагиро месанҷад (SHA-256);
 *   4) танҳо пас аз ин сервер тасдиқ мегирад ва нусхаи пурраро нест мекунад (хулоса мемонад).
 */
@Singleton
class ArchiveRepository @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val api: ApiClient,
    private val db: AppDatabase,
    private val journal: JournalRepository,
) {
    private val json = api.json
    val archived = db.archive().observe()
    val count = db.archive().count()

    suspend fun status(): StorageStatusDto? = runCatching { api.storageStatus() }.getOrNull()

    private fun sha(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** @return шумораи савдоҳои интиқолёфта */
    suspend fun runIfNeeded(maxRounds: Int = 10): Int {
        retryUnconfirmed()
        var total = 0
        repeat(maxRounds) {
            val st = status() ?: return total
            if (st.level != "hard") return total
            val resp = api.offloadBundles(40)
            if (resp.bundles.isEmpty()) return total
            val verified = mutableListOf<ConfirmItem>()
            for (b in resp.bundles) {
                val id = b.trade["id"]?.jsonPrimitive?.contentOrNull ?: continue
                val pair = b.trade["pair"]?.jsonPrimitive?.contentOrNull ?: ""
                val opened = b.trade["opened_at"]?.jsonPrimitive?.contentOrNull ?: continue
                // Скриншотҳо → файлҳои маҳаллӣ
                val dir = File(ctx.filesDir, "archive/$id").apply { mkdirs() }
                val files = b.screenshots.mapIndexedNotNull { i, s -> runCatching { File(dir, "$i.webp").apply { writeBytes(api.download(s.url)) }.absolutePath }.getOrNull() }
                if (files.size != b.screenshots.size) continue // ҳамаи расмҳо бояд нигоҳ дошта шаванд
                // Stored compressed: trade JSON gzip, candles in the binary codec
                val tradeJson = com.journal.app.data.local.Packer.pack(json.encodeToString(JsonObject.serializer(), b.trade))
                val candlesJson = com.journal.app.data.local.CandleText.pack(b.candles, 6)
                val hash = sha(tradeJson + candlesJson + files.joinToString("|"))
                db.archive().put(ArchivedTrade(id, pair, Fmt.epoch(opened), tradeJson, b.candlesTf, candlesJson, files.joinToString("|"), b.checksum, hash, System.currentTimeMillis(), false))
                // Санҷиши бозхонӣ
                val back = db.archive().get(id) ?: continue
                if (sha(back.tradeJson + back.candlesJson + back.screenshotFiles) == hash && back.checksum == b.checksum) verified += ConfirmItem(id, b.checksum)
            }
            if (verified.isEmpty()) return total
            val r = api.confirmOffload(ConfirmReq(verified, "${Build.MANUFACTURER} ${Build.MODEL}"))
            db.archive().markConfirmed(verified.map { it.id })
            journal.removeLocal(verified.map { it.id })
            total += r.offloaded
        }
        return total
    }

    private suspend fun retryUnconfirmed() {
        val list = db.archive().unconfirmed()
        if (list.isEmpty()) return
        runCatching {
            api.confirmOffload(ConfirmReq(list.map { ConfirmItem(it.id, it.checksum) }, "${Build.MANUFACTURER} ${Build.MODEL}"))
            db.archive().markConfirmed(list.map { it.id })
            journal.removeLocal(list.map { it.id })
        }
    }

    fun candlesOf(a: ArchivedTrade): List<Candle> = runCatching {
        if (com.journal.app.data.local.CandleText.isPacked(a.candlesJson)) com.journal.app.data.local.CandleText.unpack(a.candlesJson)
        else json.decodeFromString(ListSerializer(Candle.serializer()), a.candlesJson)
    }.getOrDefault(emptyList())
}
