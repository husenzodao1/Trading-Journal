package com.journal.app.data.remote

import com.journal.app.i18n.tr
import com.journal.app.BuildConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.http.Headers
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

class ApiException(val status: Int, message: String) : Exception(message)

/** Ҳамаи даъватҳо ба /api (реҷаи як соҳиб, бе воридшавӣ). Калидҳои AI/сервер ҳеҷ гоҳ дар APK нестанд. */
@Singleton
class ApiClient @Inject constructor(
    private val http: HttpClient,
    val json: Json,
    val auth: com.journal.app.data.auth.AuthStore,
) {
    private val base = BuildConfig.API_BASE_URL.trimEnd('/')

    /** Google sign-in → Bearer token; owner mode → no token (the server uses the owner account) */
    private suspend fun HttpRequestBuilder.auth() { auth.accessToken()?.let { header(HttpHeaders.Authorization, "Bearer $it") } }

    private suspend fun <T> decode(r: HttpResponse, s: KSerializer<T>): T {
        val text = r.bodyAsText()
        if (!r.status.isSuccess()) {
            val msg = runCatching { json.decodeFromString(ErrorDto.serializer(), text).error }.getOrNull()
            if (r.status.value == 401 && auth.email != null) auth.signOut() // token rejected → back to the sign-in screen
            throw ApiException(r.status.value, msg ?: (tr("Ошибка") + " ${r.status.value}"))
        }
        return json.decodeFromString(s, text)
    }

    suspend fun <T> get(path: String, s: KSerializer<T>): T = decode(http.get("$base$path") { auth() }, s)
    suspend fun <B, T> post(path: String, body: B, bs: KSerializer<B>, s: KSerializer<T>): T =
        decode(http.post("$base$path") { auth(); contentType(ContentType.Application.Json); setBody(json.encodeToString(bs, body)) }, s)
    suspend fun <T> postJson(path: String, body: JsonElement, s: KSerializer<T>): T =
        decode(http.post("$base$path") { auth(); contentType(ContentType.Application.Json); setBody(body.toString()) }, s)
    suspend fun <T> patchJson(path: String, body: JsonElement, s: KSerializer<T>): T =
        decode(http.patch("$base$path") { auth(); contentType(ContentType.Application.Json); setBody(body.toString()) }, s)
    suspend fun delete(path: String) { val r = http.delete("$base$path") { auth() }; if (!r.status.isSuccess()) throw ApiException(r.status.value, tr("Нест карда нашуд")) }

    // ---- Endpoints ----
    suspend fun bootstrap() = get("/api/bootstrap", BootstrapDto.serializer())
    suspend fun search(q: String, category: String?) = get("/api/market/search?q=${q.encodeURLParameter()}${category?.let { "&category=$it" } ?: ""}", SearchDto.serializer())
    suspend fun ensure(i: InstrumentDto) = post("/api/market/instruments/ensure", i, InstrumentDto.serializer(), JsonObject.serializer())
    suspend fun candles(symbol: String, tf: String, from: Long?, to: Long?, limit: Int = 400) =
        get("/api/market/candles?symbol=${symbol.encodeURLParameter()}&tf=$tf&limit=$limit${from?.let { "&from=$it" } ?: ""}${to?.let { "&to=$it" } ?: ""}", CandlesDto.serializer())
    suspend fun quote(symbol: String) = get("/api/market/quote?symbol=${symbol.encodeURLParameter()}", QuoteDto.serializer())
    suspend fun createTrade(r: NewTradeReq) = post("/api/trades", r, NewTradeReq.serializer(), TradeEnvelope.serializer()).trade
    suspend fun patchTrade(id: String, body: JsonObject) = patchJson("/api/trades/$id", body, TradeEnvelope.serializer()).trade
    suspend fun lockTrade(id: String) = postJson("/api/trades/$id/lock", JsonObject(emptyMap()), TradeEnvelope.serializer()).trade
    suspend fun addTaxonomy(type: String, label: String) = postJson("/api/taxonomies", buildJsonObject { put("type", type); put("label", label) }, TaxonomyEnvelope.serializer()).item
    suspend fun patchProfile(body: JsonObject) = patchJson("/api/profile", body, ProfileEnvelope.serializer()).profile
    suspend fun newSyncKey() = postJson("/api/profile/sync-key", JsonObject(emptyMap()), KeyDto.serializer()).key
    suspend fun similarity(tradeId: String, tf: String) = get("/api/similarity?trade_id=$tradeId&tf=$tf", SimilarityResp.serializer())
    suspend fun telemetry(b: TelemetryBatch) = post("/api/telemetry", b, TelemetryBatch.serializer(), JsonObject.serializer())
    suspend fun conversations() = get("/api/ai/conversations", ConversationsDto.serializer()).items
    suspend fun messages(id: String) = get("/api/ai/conversations/$id", MessagesDto.serializer())
    suspend fun stopChat(id: String) = postJson("/api/ai/stop", buildJsonObject { put("conversation_id", id) }, JsonObject.serializer())
    suspend fun sweep() = postJson("/api/trades/sweep", JsonObject(emptyMap()), JsonObject.serializer())
    suspend fun createNote(n: NoteDto) = post("/api/notes", n, NoteDto.serializer(), NoteEnvelope.serializer()).note
    suspend fun patchNote(id: String, body: JsonObject) = patchJson("/api/notes/$id", body, NoteEnvelope.serializer()).note
    suspend fun deleteTrade(id: String) = delete("/api/trades/$id")
    suspend fun storageStatus() = get("/api/storage/status", StorageStatusDto.serializer())
    suspend fun offloadBundles(limit: Int) = postJson("/api/storage/offload", buildJsonObject { put("limit", limit) }, OffloadResp.serializer())
    suspend fun confirmOffload(r: ConfirmReq) = post("/api/storage/offload/confirm", r, ConfirmReq.serializer(), ConfirmResp.serializer())
    suspend fun signedUrls(paths: List<String>): Map<String, String> {
        val body = buildJsonObject { put("paths", kotlinx.serialization.json.JsonArray(paths.map { kotlinx.serialization.json.JsonPrimitive(it) })) }
        val r = postJson("/api/media/sign", body, JsonObject.serializer())
        return (r["urls"] as? JsonObject)?.mapValues { (it.value as kotlinx.serialization.json.JsonPrimitive).content } ?: emptyMap()
    }
    suspend fun download(url: String): ByteArray = http.get(url).let { if (it.status.isSuccess()) it.readRawBytes() else throw ApiException(it.status.value, tr("Боркунӣ иҷро нашуд")) }

    /** Боркунии скриншот тавассути сервер (/api/media/upload) → path дар сабадаи хусусӣ */
    suspend fun uploadMedia(tradeId: String?, bytes: ByteArray, mime: String): String {
        val token = auth.accessToken()
        val r = http.submitFormWithBinaryData("$base/api/media/upload", formData {
            // Quoted names: Node's multipart parser rejects Ktor's default unquoted `name=file`
            append("\"file\"", bytes, Headers.build { append(HttpHeaders.ContentType, mime); append(HttpHeaders.ContentDisposition, "filename=\"shot.webp\"") })
            if (tradeId != null) append("\"trade_id\"", tradeId)
        }) { token?.let { header(HttpHeaders.Authorization, "Bearer $it") } }
        return decode(r, JsonObject.serializer())["path"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content } ?: throw ApiException(500, tr("Боркунии расм иҷро нашуд"))
    }

    /** POST /api/ai/chat — хондани SSE: event + data */
    suspend fun chatStream(body: JsonObject, onEvent: suspend (String, String) -> Unit) {
        http.preparePost("$base/api/ai/chat") { auth(); contentType(ContentType.Application.Json); header(HttpHeaders.Accept, "text/event-stream"); setBody(body.toString()) }.execute { resp ->
            if (!resp.status.isSuccess()) throw ApiException(resp.status.value, runCatching { json.decodeFromString(ErrorDto.serializer(), resp.bodyAsText()).error }.getOrNull() ?: tr("AI ҷавоб надод"))
            val ch = resp.bodyAsChannel()
            var event = "message"; val data = StringBuilder()
            while (true) {
                val line = ch.readUTF8Line() ?: break
                when {
                    line.isEmpty() -> { if (data.isNotEmpty()) onEvent(event, data.toString()); event = "message"; data.clear() }
                    line.startsWith("event:") -> event = line.removePrefix("event:").trim()
                    line.startsWith("data:") -> data.append(line.removePrefix("data:").trim())
                }
            }
            if (data.isNotEmpty()) onEvent(event, data.toString())
        }
    }
}
