package com.journal.app.domain

import com.journal.app.data.remote.InstrumentDto

/** 60 пешфарзи интихобшуда (бо каталоги Supabase якхела) */
object Instruments {
    private val crypto = listOf("BTCUSDT" to 1, "ETHUSDT" to 2, "SOLUSDT" to 3, "XRPUSDT" to 4, "BNBUSDT" to 2, "DOGEUSDT" to 5, "ADAUSDT" to 4, "TRXUSDT" to 5, "AVAXUSDT" to 3, "LINKUSDT" to 3,
        "TONUSDT" to 4, "SUIUSDT" to 4, "DOTUSDT" to 3, "LTCUSDT" to 2, "BCHUSDT" to 2, "NEARUSDT" to 3, "APTUSDT" to 3, "UNIUSDT" to 3, "ICPUSDT" to 3, "ARBUSDT" to 4,
        "OPUSDT" to 4, "INJUSDT" to 3, "TIAUSDT" to 4, "ATOMUSDT" to 3, "ETCUSDT" to 3, "FILUSDT" to 3, "RENDERUSDT" to 3, "FETUSDT" to 4, "AAVEUSDT" to 2, "WIFUSDT" to 4)
    private val fx = listOf("EURUSD", "GBPUSD", "USDJPY", "USDCHF", "AUDUSD", "USDCAD", "NZDUSD", "EURGBP", "EURJPY", "GBPJPY", "EURCHF", "EURAUD", "EURCAD", "EURNZD", "GBPAUD", "GBPCAD", "GBPCHF", "AUDJPY", "CADJPY", "CHFJPY")
    private val other = listOf(
        listOf("XAUUSD", "Gold / USD", "commodity_future", "XAU-USDT-SWAP", "100", "2"), listOf("XAGUSD", "Silver / USD", "commodity_future", "XAG-USDT-SWAP", "5000", "3"),
        listOf("XPTUSD", "Platinum / USD", "commodity_future", "XPT-USDT-SWAP", "100", "2"), listOf("XPDUSD", "Palladium / USD", "commodity_future", "XPD-USDT-SWAP", "100", "2"),
        listOf("USOIL", "WTI Crude Oil", "commodity_future", "CL=F", "1000", "2"), listOf("UKOIL", "Brent Crude Oil", "commodity_future", "BZ=F", "1000", "2"),
        listOf("NATGAS", "Natural Gas", "commodity_future", "NG=F", "10000", "3"), listOf("US30", "Dow Jones 30", "index_future", "YM=F", "1", "0"),
        listOf("NAS100", "Nasdaq 100", "index_future", "NQ=F", "1", "2"), listOf("SPX500", "S&P 500", "index_future", "ES=F", "1", "2"),
    )
    val list: List<InstrumentDto> = buildList {
        var i = 0
        crypto.forEach { (s, d) -> add(InstrumentDto(s, "${s.dropLast(4)} / USDT Perp", "crypto_perp", "okx_swap", "${s.dropLast(4)}-USDT-SWAP", 1.0, d, true, ++i)) }
        fx.forEach { s -> add(InstrumentDto(s, "${s.take(3)} / ${s.drop(3)}", "forex", "yahoo", "$s=X", 100000.0, if ("JPY" in s) 3 else 5, true, ++i)) }
        other.forEach { o -> add(InstrumentDto(o[0], o[1], o[2], "yahoo", o[3], o[4].toDouble(), o[5].toInt(), true, ++i)) }
    }
    val featured: Map<String, InstrumentDto> = list.associateBy { it.symbol }

    fun isSpot(assetClass: String?) = assetClass == "crypto_spot" || assetClass == "forex" || assetClass == "stock"
    /** "Spot" / "Futures" — market type label shown in search, trades and notes */
    fun kind(assetClass: String?) = if (assetClass == null) "" else if (isSpot(assetClass)) "Спот" else "Фьючерс"
    const val SPOT_MAX_LEV = 25
    fun category(assetClass: String) = when (assetClass) { "crypto_perp", "crypto_spot" -> "crypto"; "forex" -> "forex"; "stock" -> "stock"; else -> "index_metal" }
    val CATEGORIES = listOf("featured" to "Асосӣ (60)", "crypto" to "Крипто", "forex" to "Форекс", "index_metal" to "Индекс ва Металл", "stock" to "Стокҳо")
}
