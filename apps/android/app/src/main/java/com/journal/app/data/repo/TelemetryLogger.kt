package com.journal.app.data.repo

import com.journal.app.data.local.AppDatabase
import com.journal.app.data.local.TelemetryRow
import com.journal.app.data.remote.ApiClient
import com.journal.app.data.remote.TelemetryBatch
import com.journal.app.data.remote.TelemetryEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Телеметрияи рафтор: аввал дар Room, баъд бастаӣ ба /api/telemetry */
@Singleton
class TelemetryLogger @Inject constructor(private val db: AppDatabase, private val api: ApiClient) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun log(event: String, pair: String? = null, tradeId: String? = null, meta: Map<String, Any?> = emptyMap()) {
        val m = JsonObject(meta.mapValues { (_, v) -> when (v) { null -> kotlinx.serialization.json.JsonNull; is Number -> JsonPrimitive(v); is Boolean -> JsonPrimitive(v); else -> JsonPrimitive(v.toString()) } })
        val ev = TelemetryEvent(event, pair, tradeId, m, Instant.now().toString())
        scope.launch { db.queue().addTelemetry(TelemetryRow(json = com.journal.app.data.local.Packer.pack(api.json.encodeToString(TelemetryEvent.serializer(), ev)))) }
    }

    suspend fun flush() {
        while (true) {
            val batch = db.queue().telemetryBatch()
            if (batch.isEmpty()) return
            val events = batch.mapNotNull { runCatching { api.json.decodeFromString(TelemetryEvent.serializer(), com.journal.app.data.local.Packer.unpack(it.json)) }.getOrNull() }
            if (events.isNotEmpty()) api.telemetry(TelemetryBatch(events))
            db.queue().deleteTelemetry(batch.map { it.id })
        }
    }
}
