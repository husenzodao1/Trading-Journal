package com.journal.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Кэши офлайни савдоҳо (JSON-и TradeDto) */
@Entity(tableName = "trades")
data class CachedTrade(@PrimaryKey val id: String, val pair: String, val openedAt: Long, val json: String)

/** Кэши шамъҳо барои кори офлайн */
@Entity(tableName = "candles", primaryKeys = ["symbol", "tf", "ts"])
data class CandleRow(val symbol: String, val tf: String, val ts: Long, val o: Double, val h: Double, val l: Double, val c: Double, val v: Double)

/**
 * АРХИВИ ТЕЛЕФОН: савдоҳои хеле кӯҳна, ки ҳангоми пуршавии Supabase ба ин ҷо интиқол ёфтаанд.
 * Пурра: савдо + чарт (шамъҳо) + скриншотҳо (файлҳои маҳаллӣ). Дар база танҳо хулосаи хурд мемонад.
 */
@Entity(tableName = "archive")
data class ArchivedTrade(
    @PrimaryKey val id: String,
    val pair: String,
    val openedAt: Long,
    val tradeJson: String,
    val candlesTf: String,
    val candlesJson: String,
    val screenshotFiles: String,
    val checksum: String,
    val bundleHash: String,
    val archivedAt: Long,
    val confirmed: Boolean,
)

@Entity(tableName = "kv")
data class Kv(@PrimaryKey val key: String, val value: String)

@Entity(tableName = "telemetry")
data class TelemetryRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val json: String)

@Entity(tableName = "pending_trades")
data class PendingTrade(@PrimaryKey(autoGenerate = true) val id: Long = 0, val json: String, val createdAt: Long)

@Dao
interface TradeDao {
    @Query("SELECT * FROM trades ORDER BY openedAt DESC") fun observe(): Flow<List<CachedTrade>>
    @Upsert suspend fun upsert(items: List<CachedTrade>)
    @Query("DELETE FROM trades WHERE id IN (:ids)") suspend fun delete(ids: List<String>)
    @Query("DELETE FROM trades") suspend fun clear()
    @Transaction suspend fun replaceAll(items: List<CachedTrade>) { clear(); upsert(items) }
}

data class CandleSeries(val symbol: String, val tf: String)

@Dao
interface CandleDao {
    @Query("SELECT * FROM candles WHERE symbol = :s AND tf = :tf AND ts BETWEEN :from AND :to ORDER BY ts") suspend fun range(s: String, tf: String, from: Long, to: Long): List<CandleRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(rows: List<CandleRow>)
    @Query("SELECT DISTINCT symbol, tf FROM candles") suspend fun series(): List<CandleSeries>
    @Query("DELETE FROM candles") suspend fun clear()
}

@Dao
interface ArchiveDao {
    @Query("SELECT * FROM archive ORDER BY openedAt DESC") fun observe(): Flow<List<ArchivedTrade>>
    @Query("SELECT * FROM archive WHERE id = :id") suspend fun get(id: String): ArchivedTrade?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(a: ArchivedTrade)
    @Query("UPDATE archive SET confirmed = 1 WHERE id IN (:ids)") suspend fun markConfirmed(ids: List<String>)
    @Query("SELECT * FROM archive WHERE confirmed = 0") suspend fun unconfirmed(): List<ArchivedTrade>
    @Query("SELECT COUNT(*) FROM archive") fun count(): Flow<Int>
}

@Dao
interface KvDao {
    @Query("SELECT value FROM kv WHERE `key` = :k") suspend fun get(k: String): String?
    @Upsert suspend fun put(kv: Kv)
    @Query("DELETE FROM kv") suspend fun clear()
}

@Dao
interface QueueDao {
    @Insert suspend fun addTelemetry(r: TelemetryRow)
    @Query("SELECT * FROM telemetry ORDER BY id LIMIT 100") suspend fun telemetryBatch(): List<TelemetryRow>
    @Query("DELETE FROM telemetry WHERE id IN (:ids)") suspend fun deleteTelemetry(ids: List<Long>)
    @Insert suspend fun addPending(p: PendingTrade)
    @Query("SELECT * FROM pending_trades ORDER BY id") suspend fun pending(): List<PendingTrade>
    @Query("DELETE FROM pending_trades WHERE id = :id") suspend fun deletePending(id: Long)
}

@Database(entities = [CachedTrade::class, CandleRow::class, ArchivedTrade::class, Kv::class, TelemetryRow::class, PendingTrade::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trades(): TradeDao
    abstract fun candles(): CandleDao
    abstract fun archive(): ArchiveDao
    abstract fun kv(): KvDao
    abstract fun queue(): QueueDao
}
