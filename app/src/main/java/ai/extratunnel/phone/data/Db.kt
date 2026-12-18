// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * One thing a shield did: a block, a scan, a flag or a seal. Every row is a receipt: [hash] is SHA-256 over the
 * row's fields and the previous row's hash, and [sig] is a signature of [hash] by a key that never leaves the
 * Android Keystore. [demo] rows come only from the debug build's demo mode and are always labelled.
 */
@Entity(tableName = "receipts", indices = [Index("shield"), Index("ts")])
data class Receipt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ts: Long,
    val shield: String,
    /** blocked, flagged, scanned, sealed, allowed, fixed */
    val kind: String,
    /** 0 info, 1 low, 2 medium, 3 high, 4 critical */
    val severity: Int,
    val title: String,
    val detail: String = "",
    val subject: String? = null,
    val app: String? = null,
    val demo: Boolean = false,
    val prevHash: String = "",
    val hash: String = "",
    val sig: String = "",
    val alg: String = "",
)

/** A device seen on a local network. The first scan of a network marks what it finds as the baseline. */
@Entity(tableName = "lan_devices", primaryKeys = ["network", "ip"])
data class LanDeviceRow(
    val network: String,
    val ip: String,
    val name: String? = null,
    val kind: String? = null,
    val firstSeen: Long,
    val lastSeen: Long,
    val known: Boolean,
)

/** The health score at the end of each day, for the sparkline and the trend charts. */
@Entity(tableName = "score_days")
data class ScoreDay(@PrimaryKey val day: String, val score: Int, val ts: Long)

data class DayCount(val day: Long, val shield: String, val kind: String, val n: Int)

/**
 * One time an app looked up an AI service's address, seen by the DNS shield. It says which app (from the lookup's
 * owner uid), which service and which name, and when; never what was sent. Kept for [AiCallDao.RETENTION_DAYS].
 */
@Entity(tableName = "ai_calls", indices = [Index("ts"), Index("service")])
data class AiCallRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ts: Long,
    /** AiServices id ("openai", "anthropic", ...). */
    val service: String,
    val domain: String,
    val pkg: String? = null,
    val app: String? = null,
    /** Lookups folded into this row (the same app and name within a short window). */
    val count: Int = 1,
    val demo: Boolean = false,
)

@Dao
interface ReceiptDao {
    @Insert
    suspend fun insert(r: Receipt): Long

    /** Real and demo receipts are two separate chains, so clearing demo data never breaks the real one. */
    @Query("SELECT * FROM receipts WHERE demo = :demo ORDER BY id DESC LIMIT 1")
    suspend fun last(demo: Boolean): Receipt?

    @Query("SELECT * FROM receipts ORDER BY id DESC LIMIT :limit")
    fun latest(limit: Int): Flow<List<Receipt>>

    @Query("SELECT * FROM receipts WHERE shield = :shield ORDER BY id DESC LIMIT :limit")
    fun byShield(shield: String, limit: Int): Flow<List<Receipt>>

    @Query("SELECT * FROM receipts WHERE ts >= :since ORDER BY id ASC")
    suspend fun since(since: Long): List<Receipt>

    @Query("SELECT * FROM receipts ORDER BY id ASC")
    suspend fun all(): List<Receipt>

    @Query("SELECT COUNT(*) FROM receipts")
    fun count(): Flow<Int>

    @Query("SELECT COUNT(*) FROM receipts WHERE shield = :shield AND ts >= :since AND kind IN (:kinds)")
    suspend fun countSince(shield: String, since: Long, kinds: List<String>): Int

    @Query("SELECT shield, kind, COUNT(*) AS n, (ts / 86400000) AS day FROM receipts WHERE ts >= :since GROUP BY shield, kind, day")
    fun dayCounts(since: Long): Flow<List<DayCount>>

    @Query("DELETE FROM receipts WHERE demo = 1")
    suspend fun deleteDemo()
}

@Dao
interface LanDao {
    @Query("SELECT * FROM lan_devices WHERE network = :network ORDER BY known ASC, ip ASC")
    fun devices(network: String): Flow<List<LanDeviceRow>>

    @Query("SELECT * FROM lan_devices WHERE network = :network")
    suspend fun list(network: String): List<LanDeviceRow>

    @Upsert
    suspend fun upsert(rows: List<LanDeviceRow>)

    @Query("UPDATE lan_devices SET known = :known WHERE network = :network AND ip = :ip")
    suspend fun setKnown(network: String, ip: String, known: Boolean)
}

@Dao
interface ScoreDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(d: ScoreDay)

    @Query("SELECT * FROM score_days ORDER BY day DESC LIMIT :n")
    fun recent(n: Int): Flow<List<ScoreDay>>
}

@Dao
interface AiCallDao {
    @Insert
    suspend fun insert(r: AiCallRow): Long

    @Query("UPDATE ai_calls SET count = count + :n, ts = :ts WHERE id = :id")
    suspend fun bump(id: Long, n: Int, ts: Long)

    @Query("SELECT * FROM ai_calls WHERE demo = :demo OR demo = 0 ORDER BY ts DESC LIMIT :limit")
    fun latest(limit: Int, demo: Boolean): Flow<List<AiCallRow>>

    @Query("SELECT * FROM ai_calls WHERE ts >= :since AND (demo = :demo OR demo = 0) ORDER BY ts ASC")
    fun sinceFlow(since: Long, demo: Boolean): Flow<List<AiCallRow>>

    @Query("SELECT * FROM ai_calls WHERE ts >= :since AND (demo = :demo OR demo = 0) ORDER BY ts ASC")
    suspend fun since(since: Long, demo: Boolean): List<AiCallRow>

    @Query("DELETE FROM ai_calls WHERE ts < :before")
    suspend fun deleteBefore(before: Long)

    @Query("DELETE FROM ai_calls WHERE demo = 1")
    suspend fun deleteDemo()

    @Query("DELETE FROM ai_calls")
    suspend fun clear()

    companion object {
        const val RETENTION_DAYS = 30
    }
}

@Database(
    entities = [Receipt::class, LanDeviceRow::class, ScoreDay::class, AiCallRow::class], version = 2, exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class ShieldDb : RoomDatabase() {
    abstract fun receipts(): ReceiptDao
    abstract fun lan(): LanDao
    abstract fun scores(): ScoreDao
    abstract fun aiCalls(): AiCallDao

    companion object {
        @Volatile private var db: ShieldDb? = null
        fun get(context: Context): ShieldDb = db ?: synchronized(this) {
            db ?: Room.databaseBuilder(context.applicationContext, ShieldDb::class.java, "shield.db").build().also { db = it }
        }
    }
}
