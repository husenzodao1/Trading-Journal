package com.journal.app.data.remote

import com.journal.app.domain.Candle
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** 5 блоки Generative UI (бо веб якхела) */
sealed interface UiBlock {
    @Serializable data class StatItem(val label: String, val value: String, val tone: String? = null)
    @Serializable data class StatsGrid(val title: String? = null, val items: List<StatItem>) : UiBlock
    @Serializable data class Marker(val id: String, val direction: String, val entry: Double, val exit: Double? = null, val sl: Double? = null, val tp: Double? = null, val pnl: Double, @kotlinx.serialization.SerialName("opened_at") val openedAt: Long, @kotlinx.serialization.SerialName("closed_at") val closedAt: Long? = null)
    @Serializable data class InlineChart(val symbol: String, val timeframe: String, val decimals: Int = 2, val candles: List<Candle> = emptyList(), val trade: Marker) : UiBlock
    @Serializable data class DayTrade(val id: String, val pair: String, val direction: String, val time: String, val pnl: Double, val rr: Double, val mood: String? = null)
    @Serializable data class TradeDayCard(val date: String, val pnl: Double, val count: Int, val trades: List<DayTrade>) : UiBlock
    @Serializable data class RiskCard(val level: String, val score: Int, val title: String, val reasons: List<String>, val suggestion: String) : UiBlock
    @Serializable data class SimilarityCards(val items: List<SimilarDto>) : UiBlock

    companion object {
        fun parse(json: Json, o: JsonObject): UiBlock? = runCatching {
            when (o["type"]?.jsonPrimitive?.contentOrNull) {
                "stats_grid" -> json.decodeFromJsonElement(StatsGrid.serializer(), o)
                "inline_chart" -> json.decodeFromJsonElement(InlineChart.serializer(), o)
                "trade_day_card" -> json.decodeFromJsonElement(TradeDayCard.serializer(), o)
                "risk_card" -> json.decodeFromJsonElement(RiskCard.serializer(), o)
                "similarity_cards" -> json.decodeFromJsonElement(SimilarityCards.serializer(), o)
                else -> null
            }
        }.getOrNull()
    }
}
