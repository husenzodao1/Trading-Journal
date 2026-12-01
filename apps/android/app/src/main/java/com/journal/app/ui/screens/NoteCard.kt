package com.journal.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.journal.app.data.remote.TradeDto
import com.journal.app.domain.TradeMath
import com.journal.app.ui.AppViewModel
import com.journal.app.ui.components.Chip
import com.journal.app.ui.components.ChipStrip
import com.journal.app.ui.components.Field
import com.journal.app.ui.components.Ic
import com.journal.app.ui.components.IconBtn
import com.journal.app.ui.components.PrimaryButton
import com.journal.app.ui.components.hairlineBottom
import com.journal.app.ui.components.surface
import com.journal.app.ui.theme.C
import com.journal.app.ui.theme.R2
import com.journal.app.ui.theme.T
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.ByteArrayOutputStream
import com.journal.app.i18n.sortLabels
import com.journal.app.i18n.tr
import com.journal.app.ui.components.Spinner

/** Тасвир → WEBP (≤ 1600px) барои сарфаи ҷои Supabase */
suspend fun compressImage(ctx: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
    val src = ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) } ?: error(tr("Тасвир хонда нашуд"))
    val scale = minOf(1f, 1600f / maxOf(src.width, src.height))
    val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
    ByteArrayOutputStream().use { out ->
        @Suppress("DEPRECATION")
        bmp.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 82, out)
        out.toByteArray()
    }
}

@Composable
private fun Section(last: Boolean = false, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().then(if (last) Modifier else Modifier.hairlineBottom()).padding(vertical = 12.dp)) { content() }
}

@Composable
fun NoteCard(vm: AppViewModel, t: TradeDto, editable: Boolean) {
    val tax by vm.taxonomies.collectAsState()
    val archived by vm.archived.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var expanded by remember(t.id) { mutableStateOf(false) }
    var draft by remember(t.id, t.note) { mutableStateOf(t.note) }
    var busy by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(0) } // шумораи сабтҳои ҷорӣ → нишонаи «Сабт…»
    var closing by remember { mutableStateOf(false) }
    val urls = remember(t.id, t.screenshotPaths) { mutableStateOf<Map<String, String>>(emptyMap()) }
    val localShots = archived.firstOrNull { it.id == t.id }?.screenshotFiles?.split("|")?.filter { it.isNotBlank() }
    LaunchedEffect(t.id, t.screenshotPaths) {
        if (localShots == null && t.screenshotPaths.isNotEmpty()) urls.value = runCatching { vm.api.signedUrls(t.screenshotPaths) }.getOrDefault(emptyMap())
    }
    val shots: List<String> = localShots ?: t.screenshotPaths.mapNotNull { urls.value[it] }

    fun opts(type: String) = tax.filter { it.type == type }.map { it.label }
    fun patch(body: JsonObject, ok: String? = null, after: (Boolean) -> Unit = {}) = scope.launch {
        saving++
        val r = vm.patchNow(t.id, body, ok)
        saving--
        after(r)
    }
    val checked = t.disciplineRules.filter { it.checked }.map { it.label }
    val allRules = (opts("rule") + t.disciplineRules.map { it.label }).distinct()
    fun rulesJson(on: Set<String>, all: List<String>) = JsonArray(all.map { buildJsonObject { put("label", JsonPrimitive(it)); put("checked", JsonPrimitive(it in on)) } })
    val disc = if (t.disciplineRules.isNotEmpty()) t.disciplineScore else TradeMath.disciplineScore(checked, opts("rule"))

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            try {
                val bytes = compressImage(ctx, uri)
                val path = vm.api.uploadMedia(t.id, bytes, "image/webp")
                vm.patchNow(t.id, buildJsonObject { put("screenshot_paths", JsonArray((t.screenshotPaths + path).map { JsonPrimitive(it) })) }, tr("Скриншот илова шуд"))
            } catch (e: Exception) { vm.showToast(e.message ?: tr("Хатогӣ")) }
            busy = false
        }
    }

    Column(Modifier.padding(horizontal = 12.dp).fillMaxWidth().surface().padding(horizontal = 16.dp)) {
        Section {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Заметка"), style = T.sans(12, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                if (saving > 0) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                    Spinner(11.dp, C.TextSecondary, 1.2.dp); Text("  " + tr("Сабт…"), style = T.sans(10, color = C.TextSecondary))
                }
                // Савдои кушода → «Бастан» бо нархи ҷории бозор
                if (t.status == "OPEN" && t.exitPrice == null) Row(Modifier.padding(end = 6.dp).surface(R2.Pill, C.Canvas).clickable(enabled = !closing) { closing = true; vm.closeTrade(t.id) { closing = false } }.padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (closing) { Spinner(10.dp, C.Danger, 1.2.dp); Spacer(Modifier.width(5.dp)) }
                    Text(tr("Бастан"), style = T.sans(11, FontWeight.Medium, C.Danger))
                }
                if (editable) IconBtn(Ic.LockOpen, tr("Қулф кардан"), size = 16.dp) { vm.lock(t.id) }
                else Icon(Ic.Lock, tr("Тағйирнопазир"), tint = C.TextMuted, modifier = Modifier.size(16.dp))
            }
        }
        Section {
            Column {
                Text(tr("#Тегҳо"), style = T.sans(10, color = C.TextMuted), modifier = Modifier.padding(bottom = 6.dp))
                ChipStrip(tr("#Тег"), Ic.Plus, readOnly = !editable, onAdd = { v -> scope.launch { val l = vm.addTaxonomy("tag", v); if (l !in t.tags) patch(buildJsonObject { put("tags", JsonArray((t.tags + l).map { JsonPrimitive(it) })) }) } }) {
                    val list = sortLabels(if (editable) (opts("tag") + t.tags).distinct() else t.tags)
                    if (list.isEmpty()) item { Text("—", style = T.mono(11, color = C.TextMuted)) }
                    items(list) { tag -> Chip(tag, tag in t.tags, mono = true, onClick = if (editable) ({ patch(buildJsonObject { put("tags", JsonArray((if (tag in t.tags) t.tags - tag else t.tags + tag).map { JsonPrimitive(it) })) }) }) else null) }
                }
            }
        }
        Section {
            Column {
                Text(tr("Ҳолати равонӣ"), style = T.sans(10, color = C.TextMuted), modifier = Modifier.padding(bottom = 6.dp))
                ChipStrip(tr("Ҳолат..."), Ic.Plus, readOnly = !editable, onAdd = { v -> scope.launch { val l = vm.addTaxonomy("mood", v); patch(buildJsonObject { put("mood", JsonPrimitive(l)) }) } }) {
                    val list = if (editable) sortLabels((opts("mood") + listOfNotNull(t.mood)).distinct()) else listOf(t.mood ?: "—")
                    items(list) { m -> Chip(m, m == t.mood, onClick = if (editable) ({ patch(buildJsonObject { put("mood", if (t.mood == m) JsonNull else JsonPrimitive(m)) }) }) else null) }
                }
            }
        }
        Section {
            Column {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    Text(tr("Интизом"), style = T.sans(10, color = C.TextMuted), modifier = Modifier.weight(1f))
                    Text("$disc%", style = T.mono(10, color = if (disc >= 75) C.Emerald else C.Amber))
                }
                ChipStrip(tr("Қоида..."), Ic.Plus, readOnly = !editable, onAdd = { v -> scope.launch { val l = vm.addTaxonomy("rule", v); patch(buildJsonObject { put("discipline_rules", rulesJson((checked + l).toSet(), (allRules + l).distinct())) }) } }) {
                    val list = sortLabels(if (editable) allRules else t.disciplineRules.map { it.label })
                    items(list) { r ->
                        val on = r in checked
                        Chip(r, on, leading = if (on) Ic.Check else Ic.Circle, onClick = if (editable) ({ patch(buildJsonObject { put("discipline_rules", rulesJson(if (on) (checked - r).toSet() else (checked + r).toSet(), allRules)) }) }) else null)
                    }
                }
            }
        }
        Section(last = true) {
            Column(Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (shots.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shots) { s -> AsyncImage(s, null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp, 48.dp).clip(RoundedCornerShape(R2.Ctl)).border(1.dp, C.Hairline, RoundedCornerShape(R2.Ctl)).clickable { vm.lightbox = s }) }
                }
                when {
                    !editable -> Text(t.note.ifBlank { tr("Заметка нест") }, style = T.sans(13, color = if (t.note.isBlank()) C.TextMuted else C.TextPrimary))
                    !expanded && t.note.isNotBlank() -> Text(t.note, style = T.sans(12), maxLines = 2, modifier = Modifier.fillMaxWidth().surface(R2.Ctl, C.Canvas).clickable { expanded = true }.padding(12.dp))
                    !expanded -> Row(Modifier.fillMaxWidth().surface(R2.Ctl, C.Canvas).clickable { expanded = true }.padding(12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ic.Plus, null, tint = C.TextSecondary, modifier = Modifier.size(14.dp)); Text(tr("  Заметка"), style = T.sans(12, color = C.TextSecondary))
                    }
                    else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Field(draft, { draft = it.take(10000) }, Modifier.fillMaxWidth(), placeholder = tr("Сабаби даромад, сохтори бозор ва хулоса..."), mono = false, number = false, singleLine = false, minLines = 4)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (busy) Box(Modifier.padding(6.dp)) { Spinner(16.dp) }
                            else IconBtn(Ic.ImagePlus, tr("Иловаи скриншот"), size = 16.dp) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                            Spacer(Modifier.weight(1f))
                            Text(tr("Пӯшидан"), style = T.sans(11, color = C.TextSecondary), modifier = Modifier.clickable { expanded = false; draft = t.note }.padding(8.dp))
                            Spacer(Modifier.width(4.dp))
                            var noteSaving by remember { mutableStateOf(false) }
                            PrimaryButton(tr("Сабт"), busy = noteSaving) {
                                if (draft.trim() == t.note) { expanded = false; return@PrimaryButton }
                                noteSaving = true
                                patch(buildJsonObject { put("note", JsonPrimitive(draft.trim())) }, tr("Заметка сабт шуд")) { ok -> noteSaving = false; if (ok) expanded = false }
                                vm.telemetry.log("note_edit", t.pair, t.id)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
