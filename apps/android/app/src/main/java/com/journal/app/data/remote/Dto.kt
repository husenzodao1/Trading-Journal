package com.journal.app.data.remote

import com.journal.app.domain.Candle
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Моделҳои API (snake_case) — бо /apps/web/src/app/api мувофиқ */
@Serializable
data class RuleDto(val label: String, val checked: Boolean)

@Serializable
data class TradeDto(
    val id: String,
    val pair: String,
    val direction: String,
    val timeframe: String = "M15",
    @SerialName("entry_price") val entryPrice: Double,
    @SerialName("exit_price") val exitPrice: Double? = null,
    val sl: Double? = null,
    val tp: Double? = null,
    val lot: Double,
    val leverage: Int = 500,
    val margin: Double = 0.0,
    val commission: Double = 0.0,
    val swap: Double = 0.0,
    val pnl: Double = 0.0,
    val rr: Double = 0.0,
    val status: String = "CLOSED",
    @SerialName("opened_at") val openedAt: String,
    @SerialName("closed_at") val closedAt: String? = null,
    val session: String = "London",
    val note: String = "",
    val mood: String? = null,
    val tags: List<String> = emptyList(),
    @SerialName("discipline_rules") val disciplineRules: List<RuleDto> = emptyList(),
    @SerialName("discipline_score") val disciplineScore: Int = 0,
    @SerialName("screenshot_paths") val screenshotPaths: List<String> = emptyList(),
    @SerialName("is_locked") val isLocked: Boolean = false,
    val source: String = "manual",
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("order_type") val orderType: String = "market",
    @SerialName("close_reason") val closeReason: String? = null,
) {
    val buy get() = direction == "BUY"
    val isPending get() = status == "PENDING"
    val isOpen get() = status == "OPEN"
}

/** Free day note */
@Serializable
data class NoteDto(
    val id: String = "",
    val day: String,
    val title: String = "",
    val body: String = "",
    val mood: String? = null,
    val tags: List<String> = emptyList(),
    @SerialName("screenshot_paths") val screenshotPaths: List<String> = emptyList(),
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)
@Serializable data class NoteEnvelope(val note: NoteDto)

@Serializable
data class ProfileDto(
    val id: String,
    @SerialName("manual_balance") val manualBalance: Double = 10000.0,
    @SerialName("daily_loss_limit_pct") val dailyLossLimitPct: Double = 3.0,
    @SerialName("default_leverage") val defaultLeverage: Int = 500,
    @SerialName("default_pair") val defaultPair: String = "XAUUSD",
    @SerialName("pinned_symbols") val pinnedSymbols: List<String> = emptyList(),
    val timezone: String = "Asia/Dushanbe",
    @SerialName("has_sync_key") val hasSyncKey: Boolean = false,
)

@Serializable
data class TaxonomyDto(val id: String, val type: String, val label: String, @SerialName("sort_order") val sortOrder: Int = 100)

@Serializable
data class OffloadedDto(
    @SerialName("trade_id") val tradeId: String, val pair: String, val direction: String, val pnl: Double, val rr: Double = 0.0,
    @SerialName("opened_at") val openedAt: String, val session: String? = null, val mood: String? = null, val tags: List<String> = emptyList(),
    @SerialName("discipline_score") val disciplineScore: Int = 0,
)

@Serializable
data class BootstrapDto(val profile: ProfileDto? = null, val trades: List<TradeDto> = emptyList(), val taxonomies: List<TaxonomyDto> = emptyList(), val offloaded: List<OffloadedDto> = emptyList(), val balance: Double = 0.0, val notes: List<NoteDto> = emptyList())

@Serializable
data class InstrumentDto(
    val symbol: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("asset_class") val assetClass: String,
    val provider: String,
    @SerialName("upstream_symbol") val upstreamSymbol: String,
    @SerialName("contract_size") val contractSize: Double = 1.0,
    val decimals: Int = 2,
    @SerialName("is_featured") val isFeatured: Boolean = false,
    @SerialName("sort_order") val sortOrder: Int = 1000,
)

@Serializable data class SearchDto(val items: List<InstrumentDto> = emptyList())
@Serializable data class CandlesDto(val symbol: String, val timeframe: String, val decimals: Int = 2, val source: String = "", val candles: List<Candle> = emptyList())
@Serializable data class QuoteDto(val price: Double)
@Serializable data class TradeEnvelope(val trade: TradeDto)
@Serializable data class ProfileEnvelope(val profile: ProfileDto)
@Serializable data class TaxonomyEnvelope(val item: TaxonomyDto)
@Serializable data class KeyDto(val key: String)
@Serializable data class ErrorDto(val error: String? = null, val code: String? = null)

@Serializable
data class SimilarDto(val id: String, val pair: String, val direction: String, val score: Int, val pnl: Double, val rr: Double, val mood: String? = null, val tags: List<String> = emptyList(), val note: String = "", @SerialName("opened_at") val openedAt: String, val sparkline: List<Candle> = emptyList())
@Serializable data class SimilarityResp(val items: List<SimilarDto> = emptyList())

@Serializable data class ConversationDto(val id: String, val title: String, val category: String = "Таҳлил", @SerialName("updated_at") val updatedAt: String, val status: String = "idle", val unread: Boolean = false)
@Serializable data class ConversationsDto(val items: List<ConversationDto> = emptyList())
@Serializable data class MessageDto(val id: String? = null, val role: String, val content: String = "", @SerialName("ui_blocks") val uiBlocks: List<JsonObject> = emptyList(), val attachments: List<JsonObject> = emptyList(), val status: String? = null)
@Serializable data class MessagesDto(val messages: List<MessageDto> = emptyList(), val status: String = "idle")

@Serializable
data class StorageStatusDto(val ratio: Double = 0.0, val level: String = "ok", @SerialName("db_bytes") val dbBytes: Long = 0, @SerialName("limit_bytes") val limitBytes: Long = 1, @SerialName("offload_candidates") val candidates: Int = 0, @SerialName("offloaded_count") val offloadedCount: Int = 0)
@Serializable data class ShotDto(val path: String, val url: String)
@Serializable data class BundleDto(val trade: JsonObject, @SerialName("candles_tf") val candlesTf: String = "M15", val candles: List<Candle> = emptyList(), val screenshots: List<ShotDto> = emptyList(), val checksum: String)
@Serializable data class OffloadResp(val level: String = "ok", val bundles: List<BundleDto> = emptyList())
@Serializable data class ConfirmItem(val id: String, val checksum: String)
@Serializable data class ConfirmReq(val items: List<ConfirmItem>, val device: String? = null)
@Serializable data class ConfirmResp(val offloaded: Int = 0, val rejected: Int = 0)

@Serializable data class TelemetryEvent(@SerialName("event_type") val eventType: String, val pair: String? = null, @SerialName("trade_id") val tradeId: String? = null, val metadata: JsonObject = JsonObject(emptyMap()), @SerialName("created_at") val createdAt: String)
@Serializable data class TelemetryBatch(val events: List<TelemetryEvent>)

@Serializable
data class NewTradeReq(
    val pair: String, val direction: String, val timeframe: String,
    @SerialName("entry_price") val entryPrice: Double?, @SerialName("exit_price") val exitPrice: Double?, val sl: Double?, val tp: Double?,
    val lot: Double, val leverage: Int, val status: String, @SerialName("opened_at") val openedAt: String, @SerialName("closed_at") val closedAt: String?,
    val note: String, val mood: String?, val tags: List<String>, @SerialName("discipline_rules") val disciplineRules: List<RuleDto>,
    @SerialName("screenshot_paths") val screenshotPaths: List<String> = emptyList(),
    @SerialName("order_type") val orderType: String = "market",
)
