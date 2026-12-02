package com.journal.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.journal.app.data.remote.ApiClient
import com.journal.app.data.remote.ApiException
import com.journal.app.data.remote.ConversationDto
import kotlinx.coroutines.CoroutineStart
import com.journal.app.data.remote.MessageDto
import com.journal.app.data.remote.UiBlock
import com.journal.app.i18n.I18n
import com.journal.app.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Ҳолати паёми дар экран: «sending» → «sent» (✓) ё «failed» */
enum class Delivery { Sending, Sent, Failed }

class AiMsg(val role: String, content: String = "", val images: List<String> = emptyList(), delivery: Delivery? = null) {
    var content by mutableStateOf(content)
    var status by mutableStateOf<String?>(null)
    var pending by mutableStateOf(false)
    var delivery by mutableStateOf(delivery)
    /** Characters already revealed on screen (typewriter); history is shown at once */
    var shown by androidx.compose.runtime.mutableIntStateOf(content.length)
    val blocks = mutableStateListOf<UiBlock>()
}

/**
 * Ҳолати AI-чат дар сатҳи ViewModel: ҳангоми баромадан аз экрани AI нигоҳ дошта мешавад
 * (то пурра бастани барнома). Фиристодан дар viewModelScope иҷро мешавад, бинобар ин ҷавоб
 * пас аз баромадан низ идома меёбад; сервер онро дар фон ҳам сабт мекунад.
 */
class AiStore(private val api: ApiClient, private val scope: CoroutineScope, private val ctx: () -> Pair<String, String?>) {
    var convs by mutableStateOf<List<ConversationDto>>(emptyList()); private set
    var active by mutableStateOf<String?>(null); private set
    val msgs = mutableStateListOf<AiMsg>()
    var streaming by mutableStateOf(false); private set
    var remoteGenerating by mutableStateOf(false); private set
    var loadingConv by mutableStateOf(false); private set
    private var sendJob: Job? = null
    private var pollJob: Job? = null
    private var convPoll: Job? = null

    fun loadConvs() = scope.launch { runCatching { api.conversations() }.onSuccess { convs = it } }

    /** Ҳангоми кушода будани таърих: ҳар 3с навсозӣ (нуқтаҳои «ҷавоб меояд» ва «нохонда») */
    fun watchConvs(on: Boolean) {
        convPoll?.cancel()
        if (on) convPoll = scope.launch { while (isActive) { runCatching { api.conversations() }.onSuccess { convs = it }; delay(3000) } }
    }

    private fun toMsg(m: MessageDto, generating: Boolean) = AiMsg(
        m.role, m.content,
        m.attachments.mapNotNull { a -> a["preview"]?.jsonPrimitive?.content?.takeIf { it.startsWith("data:image") } },
        if (m.role == "user") Delivery.Sent else null,
    ).also { x ->
        x.pending = generating && m.status == "streaming"
        m.uiBlocks.mapNotNull { UiBlock.parse(api.json, it) }.forEach(x.blocks::add)
    }

    fun open(id: String) {
        if (streaming && active == id) return
        pollJob?.cancel()
        detach()
        if (active != id) { msgs.clear(); loadingConv = true }
        active = id
        convs = convs.map { if (it.id == id) it.copy(unread = false) else it }
        pollJob = scope.launch {
            while (isActive && active == id) {
                val r = runCatching { api.messages(id) }.getOrNull()
                if (active != id || streaming) break
                loadingConv = false
                if (r == null) break
                val generating = r.status == "generating" || r.status == "stopping"
                remoteGenerating = generating
                // Танҳо агар тағйир ёфта бошад, рӯйхатро иваз мекунем (бе «ҷаҳиш»)
                val same = msgs.size == r.messages.size && msgs.zip(r.messages).all { (a, b) -> a.content == b.content && a.blocks.size == b.uiBlocks.size && a.pending == (generating && b.status == "streaming") }
                if (!same) {
                    if (msgs.size == r.messages.size && msgs.zip(r.messages).all { (a, b) -> a.role == b.role }) {
                        // Same shape: update in place so the typewriter continues smoothly
                        msgs.zip(r.messages).forEach { (a, b) ->
                            a.content = b.content; a.pending = generating && b.status == "streaming"
                            if (a.blocks.size != b.uiBlocks.size) { a.blocks.clear(); b.uiBlocks.mapNotNull { UiBlock.parse(api.json, it) }.forEach(a.blocks::add) }
                        }
                    } else { msgs.clear(); r.messages.forEach { msgs += toMsg(it, generating).also { m -> if (m.pending) m.shown = 0 } } }
                }
                if (!generating) { loadConvs(); break }
                delay(1500)
            }
        }
    }

    fun newChat() {
        pollJob?.cancel(); detach()
        active = null; msgs.clear(); remoteGenerating = false; loadingConv = false
    }

    /** Ҷавоби ҷорӣ қатъ намешавад — танҳо аз экран ҷудо мешавад (сервер онро дар фон сабт мекунад) */
    private fun detach() { if (streaming) { sendJob = null; streaming = false } }

    fun send(text: String, image: String?) {
        if ((text.isBlank() && image == null) || streaming) return
        pollJob?.cancel()
        val user = AiMsg("user", text, listOfNotNull(image), Delivery.Sending)
        val reply = AiMsg("assistant").apply { pending = true; shown = 0 }
        msgs += user; msgs += reply
        streaming = true
        var convId = active
        val (pair, tradeId) = ctx()
        lateinit var self: Job
        self = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val body = buildJsonObject {
                    convId?.let { put("conversation_id", it) }
                    put("message", text)
                    put("attachments", JsonArray(listOfNotNull(image?.let { buildJsonObject { put("name", "screenshot.webp"); put("mime", "image/webp"); put("data_url", it) } })))
                    put("context", buildJsonObject { put("pair", pair); tradeId?.let { put("trade_id", it) }; put("view", "ai"); put("lang", I18n.lang) })
                }
                api.chatStream(body) { ev, data ->
                    val o = runCatching { api.json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return@chatStream
                    when (ev) {
                        "meta" -> {
                            val id = o["conversation_id"]?.jsonPrimitive?.content
                            if (active == convId) active = id
                            convId = id
                            user.delivery = Delivery.Sent
                            loadConvs()
                        }
                        "delta" -> { reply.content += o["text"]?.jsonPrimitive?.content.orEmpty(); reply.status = null }
                        "status" -> reply.status = o["label"]?.jsonPrimitive?.content
                        "block" -> UiBlock.parse(api.json, o)?.let(reply.blocks::add)
                        "error" -> if (reply.content.isEmpty()) reply.content = o["message"]?.jsonPrimitive?.content.orEmpty()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (user.delivery == Delivery.Sending) user.delivery = Delivery.Failed
                if (reply.content.isEmpty()) reply.content = (e as? ApiException)?.message?.let(::tr) ?: tr("Пайвастшавӣ қатъ шуд")
            } finally {
                reply.pending = false; reply.status = null
                if (sendJob === self) { streaming = false; sendJob = null }
                loadConvs()
            }
        }
        sendJob = self
        self.start()
    }

    fun stop() {
        val id = active
        sendJob?.cancel(); streaming = false
        msgs.lastOrNull()?.let { it.pending = false; it.status = null }
        if (id != null) scope.launch { runCatching { api.stopChat(id) }; delay(1200); if (active == id) open(id) }
    }

    fun remove(id: String) {
        convs = convs.filter { it.id != id }
        if (active == id) newChat()
        scope.launch { runCatching { api.delete("/api/ai/conversations/$id") }.onFailure { loadConvs() } }
    }
}
