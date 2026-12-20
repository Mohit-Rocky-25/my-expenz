package com.myexpenz.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY occurred_at DESC, detected_at DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY occurred_at DESC, detected_at DESC")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE fingerprint = :fingerprint LIMIT 1")
    suspend fun getByFingerprint(fingerprint: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: TransactionEntity): Long

    @Update
    suspend fun update(entity: TransactionEntity)

    @Query("UPDATE transactions SET status = :status, transaction_ref = COALESCE(:ref, transaction_ref), parser_confidence = :confidence, needs_review = :needsReview, sync_state = :syncState WHERE id = :id")
    suspend fun updateFromRefreshedNotification(
        id: String,
        status: String,
        ref: String?,
        confidence: Float,
        needsReview: Boolean,
        syncState: String,
    )

    @Query("UPDATE transactions SET category = :category, needs_review = 0, sync_state = :syncState WHERE id = :id")
    suspend fun updateCategory(id: String, category: String, syncState: String)

    @Query("UPDATE transactions SET sync_state = :syncState WHERE id = :id")
    suspend fun updateSyncState(id: String, syncState: String)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface SyncOutboxDao {
    @Query("SELECT * FROM sync_outbox ORDER BY created_at ASC")
    fun observePending(): Flow<List<SyncOutboxEntity>>

    @Query("SELECT * FROM sync_outbox WHERE next_retry_at <= :nowMillis ORDER BY created_at ASC LIMIT :limit")
    suspend fun getReadyBatch(nowMillis: Long, limit: Int = 50): List<SyncOutboxEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SyncOutboxEntity)

    @Query("DELETE FROM sync_outbox WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM sync_outbox")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY month_key DESC, category ASC")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: BudgetEntity)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface SourceConfigDao {
    @Query("SELECT * FROM source_configs")
    fun observeAll(): Flow<List<SourceConfigEntity>>

    @Query("SELECT * FROM source_configs")
    suspend fun getAll(): List<SourceConfigEntity>

    @Query("SELECT * FROM source_configs WHERE package_name = :packageName LIMIT 1")
    suspend fun get(packageName: String): SourceConfigEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: SourceConfigEntity)

    @Query("UPDATE source_configs SET enabled_by_user = :enabled WHERE package_name = :packageName")
    suspend fun setEnabled(packageName: String, enabled: Boolean)

    @Query("UPDATE source_configs SET detected_count = detected_count + 1, last_detected_at = :detectedAt WHERE package_name = :packageName")
    suspend fun recordDetection(packageName: String, detectedAt: Long)

    @Query("UPDATE source_configs SET detected_count = 0, last_detected_at = NULL")
    suspend fun resetStats()
}

@Dao
interface CustomAppDao {
    @Query("SELECT * FROM custom_apps ORDER BY display_name ASC")
    fun observeAll(): Flow<List<CustomAppEntity>>

    @Query("SELECT * FROM custom_apps")
    suspend fun getAll(): List<CustomAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomAppEntity)

    @Query("UPDATE custom_apps SET enabled_by_user = :enabled WHERE package_name = :packageName")
    suspend fun setEnabled(packageName: String, enabled: Boolean)

    @Query("UPDATE custom_apps SET detected_count = detected_count + 1, last_detected_at = :detectedAt WHERE package_name = :packageName")
    suspend fun recordDetection(packageName: String, detectedAt: Long)

    @Query("DELETE FROM custom_apps WHERE package_name = :packageName")
    suspend fun delete(packageName: String)

    @Query("DELETE FROM custom_apps")
    suspend fun deleteAll()
}
