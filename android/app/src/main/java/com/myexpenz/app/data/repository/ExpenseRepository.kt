package com.myexpenz.app.data.repository

import com.myexpenz.app.data.local.BudgetDao
import com.myexpenz.app.data.local.BudgetEntity
import com.myexpenz.app.data.local.SourceConfigDao
import com.myexpenz.app.data.local.SourceConfigEntity
import com.myexpenz.app.data.local.SyncOutboxDao
import com.myexpenz.app.data.local.SyncOutboxEntity
import com.myexpenz.app.data.local.TransactionDao
import com.myexpenz.app.data.local.TransactionEntity
import com.myexpenz.app.data.remote.MoneyLensBackendClient
import com.myexpenz.app.data.remote.UnconfiguredBackendClient
import com.myexpenz.app.data.remote.toSyncPayload
import com.myexpenz.app.domain.model.BudgetRule
import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.domain.model.MoneyTransaction
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.RecordProvenance
import com.myexpenz.app.domain.model.SyncOperationType
import com.myexpenz.app.domain.model.SyncResult
import com.myexpenz.app.domain.model.SyncState
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus
import com.myexpenz.app.domain.parser.ParsedTransactionCandidate
import com.myexpenz.app.domain.util.DeduplicationEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

sealed interface IngestResult {
    data class Inserted(val transactionId: String) : IngestResult
    data class Updated(val transactionId: String) : IngestResult
    data object DuplicateIgnored : IngestResult
}

/**
 * Local-first repository guaranteeing:
 * 1. Normalized transaction is persisted locally BEFORE any sync attempt.
 * 2. Durable outbox record is created alongside every mutation.
 * 3. Failed network requests never delete or lose local transactions.
 */
class ExpenseRepository(
    private val transactionDao: TransactionDao,
    private val outboxDao: SyncOutboxDao,
    private val budgetDao: BudgetDao,
    private val sourceConfigDao: SourceConfigDao,
    private val backendClient: MoneyLensBackendClient = UnconfiguredBackendClient(),
) {
    val transactionsFlow: Flow<List<MoneyTransaction>> =
        transactionDao.observeAll().map { list -> list.map { it.toDomain() } }

    val budgetsFlow: Flow<List<BudgetRule>> =
        budgetDao.observeAll().map { list -> list.map { it.toDomain() } }

    val sourceConfigsFlow: Flow<List<SourceConfigEntity>> = sourceConfigDao.observeAll()

    val pendingOutboxCountFlow: Flow<Int> = outboxDao.observePending().map { it.size }

    suspend fun ensureDefaultSources() {
        PaymentSource.entries.forEach { source ->
            sourceConfigDao.insertIgnore(
                SourceConfigEntity(
                    packageName = source.packageName,
                    enabledByUser = source.enabledByDefault,
                    detectedCount = 0,
                    lastDetectedAtMillis = null,
                )
            )
        }
    }

    suspend fun getEnabledSources(): Set<PaymentSource> {
        ensureDefaultSources()
        return sourceConfigDao.getAll()
            .filter { it.enabledByUser }
            .mapNotNull { PaymentSource.fromPackage(it.packageName) }
            .toSet()
    }

    suspend fun setSourceEnabled(source: PaymentSource, enabled: Boolean) {
        ensureDefaultSources()
        sourceConfigDao.setEnabled(source.packageName, enabled)
    }

    suspend fun ingestDetectedTransaction(
        candidate: ParsedTransactionCandidate,
        notificationKey: String,
        detectedAtMillis: Long = System.currentTimeMillis(),
    ): IngestResult {
        val fingerprint = DeduplicationEngine.fingerprintFor(candidate)
        val existing = transactionDao.getByFingerprint(fingerprint)

        if (existing != null) {
            val existingStatus = runCatching { TransactionStatus.valueOf(existing.status) }
                .getOrDefault(TransactionStatus.DETECTED)
            val incomingRank = statusPriority(candidate.status)
            val existingRank = statusPriority(existingStatus)
            val gotNewRef = existing.transactionRef == null && candidate.transactionRef != null

            if (incomingRank > existingRank || gotNewRef) {
                transactionDao.updateFromRefreshedNotification(
                    id = existing.id,
                    status = candidate.status.name,
                    ref = candidate.transactionRef,
                    confidence = maxOf(existing.parserConfidence, candidate.parserConfidence),
                    needsReview = candidate.needsReview && !gotNewRef,
                    syncState = initialSyncState().name,
                )
                enqueueOutbox(existing.id, existing.idempotencyKey, SyncOperationType.UPSERT_TRANSACTION, detectedAtMillis)
                return IngestResult.Updated(existing.id)
            }
            return IngestResult.DuplicateIgnored
        }

        val id = UUID.randomUUID().toString()
        val eventId = DeduplicationEngine.eventIdFor(
            packageName = candidate.source.packageName,
            notificationKey = notificationKey,
            fingerprint = fingerprint,
        )
        val idempotencyKey = DeduplicationEngine.idempotencyKeyFor(fingerprint)
        val syncState = initialSyncState()

        val entity = TransactionEntity(
            id = id,
            eventId = eventId,
            fingerprint = fingerprint,
            idempotencyKey = idempotencyKey,
            amountMinor = candidate.amountMinor,
            currency = candidate.currency,
            merchant = candidate.merchant,
            merchantResolved = candidate.merchantResolved,
            direction = candidate.direction.name,
            status = candidate.status.name,
            category = candidate.category.name,
            sourcePackage = candidate.source.packageName,
            sourceAppName = candidate.source.displayName,
            transactionRef = candidate.transactionRef,
            occurredAtMillis = candidate.occurredAtMillis,
            detectedAtMillis = detectedAtMillis,
            parserConfidence = candidate.parserConfidence,
            needsReview = candidate.needsReview,
            provenance = RecordProvenance.NOTIFICATION_DERIVED.name,
            syncState = syncState.name,
            note = null,
        )

        val rowId = transactionDao.insertIgnore(entity)
        if (rowId == -1L) return IngestResult.DuplicateIgnored

        sourceConfigDao.recordDetection(candidate.source.packageName, detectedAtMillis)
        enqueueOutbox(id, idempotencyKey, SyncOperationType.UPSERT_TRANSACTION, detectedAtMillis)
        return IngestResult.Inserted(id)
    }

    suspend fun updateTransactionCategory(id: String, category: ExpenseCategory) {
        val tx = transactionDao.getById(id) ?: return
        transactionDao.updateCategory(id, category.name, initialSyncState().name)
        enqueueOutbox(tx.id, tx.idempotencyKey, SyncOperationType.UPSERT_TRANSACTION, System.currentTimeMillis())
    }

    suspend fun deleteTransaction(id: String) {
        val tx = transactionDao.getById(id) ?: return
        transactionDao.deleteById(id)
        enqueueOutbox(tx.id, tx.idempotencyKey, SyncOperationType.DELETE_TRANSACTION, System.currentTimeMillis())
    }

    suspend fun upsertBudget(
        category: ExpenseCategory?,
        limitMinor: Long,
        monthKey: String,
    ) {
        val categoryKey = category?.name ?: "OVERALL"
        val id = "${monthKey}_$categoryKey"
        budgetDao.upsert(
            BudgetEntity(
                id = id,
                category = categoryKey,
                limitMinor = limitMinor,
                monthKey = monthKey,
                updatedAtMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteBudget(id: String) {
        budgetDao.deleteById(id)
    }

    suspend fun getAllTransactionsSnapshot(): List<MoneyTransaction> =
        transactionDao.getAll().map { it.toDomain() }

    suspend fun clearAllLocalData() {
        outboxDao.deleteAll()
        transactionDao.deleteAll()
        budgetDao.deleteAll()
        sourceConfigDao.resetStats()
    }

    /**
     * Drains ready outbox items. Never deletes a local transaction if upload fails.
     */
    suspend fun processPendingOutbox(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!backendClient.isConfigured) return true

        val batch = outboxDao.getReadyBatch(nowMillis)
        var allSucceeded = true

        for (entry in batch) {
            val op = runCatching { SyncOperationType.valueOf(entry.operation) }
                .getOrDefault(SyncOperationType.UPSERT_TRANSACTION)

            val result = when (op) {
                SyncOperationType.UPSERT_TRANSACTION -> {
                    val entity = transactionDao.getById(entry.transactionId)
                    if (entity == null) {
                        outboxDao.deleteById(entry.id)
                        continue
                    }
                    transactionDao.updateSyncState(entity.id, SyncState.SYNCING.name)
                    backendClient.upsertTransaction(entity.toDomain().toSyncPayload())
                }
                SyncOperationType.DELETE_TRANSACTION -> {
                    backendClient.deleteTransaction(entry.transactionId, entry.idempotencyKey)
                }
            }

            when (result) {
                is SyncResult.Success -> {
                    if (op == SyncOperationType.UPSERT_TRANSACTION) {
                        transactionDao.updateSyncState(entry.transactionId, SyncState.SYNCED.name)
                    }
                    outboxDao.deleteById(entry.id)
                }
                SyncResult.BackendNotConfigured -> {
                    if (op == SyncOperationType.UPSERT_TRANSACTION) {
                        transactionDao.updateSyncState(entry.transactionId, SyncState.LOCAL_ONLY.name)
                    }
                    return true
                }
                SyncResult.AuthExpired -> {
                    if (op == SyncOperationType.UPSERT_TRANSACTION) {
                        transactionDao.updateSyncState(entry.transactionId, SyncState.SYNC_FAILED.name)
                    }
                    outboxDao.upsert(
                        entry.copy(
                            attempts = entry.attempts + 1,
                            lastErrorCode = "AUTH_EXPIRED",
                            nextRetryAtMillis = nowMillis + 15 * 60_000L,
                        )
                    )
                    allSucceeded = false
                }
                is SyncResult.RetryableError -> {
                    if (op == SyncOperationType.UPSERT_TRANSACTION) {
                        transactionDao.updateSyncState(entry.transactionId, SyncState.SYNC_FAILED.name)
                    }
                    val backoffMs = (30_000L * (1L shl entry.attempts.coerceAtMost(6)))
                    outboxDao.upsert(
                        entry.copy(
                            attempts = entry.attempts + 1,
                            lastErrorCode = result.code,
                            nextRetryAtMillis = nowMillis + backoffMs,
                        )
                    )
                    allSucceeded = false
                }
                is SyncResult.PermanentError -> {
                    if (op == SyncOperationType.UPSERT_TRANSACTION) {
                        transactionDao.updateSyncState(entry.transactionId, SyncState.SYNC_FAILED.name)
                    }
                    outboxDao.upsert(
                        entry.copy(
                            attempts = entry.attempts + 1,
                            lastErrorCode = result.code,
                            nextRetryAtMillis = Long.MAX_VALUE / 2,
                        )
                    )
                }
            }
        }
        return allSucceeded
    }

    private suspend fun enqueueOutbox(
        transactionId: String,
        idempotencyKey: String,
        operation: SyncOperationType,
        createdAtMillis: Long,
    ) {
        if (!backendClient.isConfigured) return
        outboxDao.upsert(
            SyncOutboxEntity(
                id = UUID.randomUUID().toString(),
                transactionId = transactionId,
                idempotencyKey = idempotencyKey,
                operation = operation.name,
                attempts = 0,
                lastErrorCode = null,
                createdAtMillis = createdAtMillis,
                nextRetryAtMillis = createdAtMillis,
            )
        )
    }

    private fun initialSyncState(): SyncState =
        if (backendClient.isConfigured) SyncState.PENDING_SYNC else SyncState.LOCAL_ONLY

    private fun statusPriority(status: TransactionStatus): Int = when (status) {
        TransactionStatus.UNVERIFIED -> 0
        TransactionStatus.DETECTED -> 1
        TransactionStatus.PENDING -> 2
        TransactionStatus.NOTIFICATION_SUCCESS -> 3
        TransactionStatus.FAILED -> 4
        TransactionStatus.REFUNDED -> 5
        TransactionStatus.REVERSED -> 5
        TransactionStatus.BANK_CONFIRMED -> 6
    }

    private fun TransactionEntity.toDomain(): MoneyTransaction = MoneyTransaction(
        id = id,
        eventId = eventId,
        fingerprint = fingerprint,
        idempotencyKey = idempotencyKey,
        amountMinor = amountMinor,
        currency = currency,
        merchant = merchant,
        merchantResolved = merchantResolved,
        direction = runCatching { TransactionDirection.valueOf(direction) }
            .getOrDefault(TransactionDirection.DEBIT),
        status = runCatching { TransactionStatus.valueOf(status) }
            .getOrDefault(TransactionStatus.UNVERIFIED),
        category = runCatching { ExpenseCategory.valueOf(category) }
            .getOrDefault(ExpenseCategory.OTHER),
        source = sourcePackage?.let { PaymentSource.fromPackage(it) },
        sourceAppName = sourceAppName,
        transactionRef = transactionRef,
        occurredAtMillis = occurredAtMillis,
        detectedAtMillis = detectedAtMillis,
        parserConfidence = parserConfidence,
        needsReview = needsReview,
        provenance = runCatching { RecordProvenance.valueOf(provenance) }
            .getOrDefault(RecordProvenance.NOTIFICATION_DERIVED),
        syncState = runCatching { SyncState.valueOf(syncState) }
            .getOrDefault(SyncState.LOCAL_ONLY),
        note = note,
    )

    private fun BudgetEntity.toDomain(): BudgetRule = BudgetRule(
        id = id,
        category = if (category == "OVERALL") null else runCatching { ExpenseCategory.valueOf(category) }.getOrNull(),
        limitMinor = limitMinor,
        monthKey = monthKey,
        updatedAtMillis = updatedAtMillis,
    )
}
