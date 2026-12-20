package com.myexpenz.app

import com.myexpenz.app.data.local.BudgetDao
import com.myexpenz.app.data.local.BudgetEntity
import com.myexpenz.app.data.local.SourceConfigDao
import com.myexpenz.app.data.local.SourceConfigEntity
import com.myexpenz.app.data.local.SyncOutboxDao
import com.myexpenz.app.data.local.SyncOutboxEntity
import com.myexpenz.app.data.local.TransactionDao
import com.myexpenz.app.data.local.TransactionEntity
import com.myexpenz.app.data.remote.MoneyLensBackendClient
import com.myexpenz.app.data.remote.TransactionSyncPayload
import com.myexpenz.app.data.repository.ExpenseRepository
import com.myexpenz.app.data.repository.IngestResult
import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.SyncResult
import com.myexpenz.app.domain.model.SyncState
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus
import com.myexpenz.app.domain.parser.ParsedTransactionCandidate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryContractTests {

    @Test
    fun failedNetworkSync_retainsLocalTransactionAndOutbox() = runTest {
        val txDao = FakeTransactionDao()
        val outboxDao = FakeOutboxDao()
        val budgetDao = FakeBudgetDao()
        val sourceDao = FakeSourceConfigDao()

        var nextResult: SyncResult = SyncResult.RetryableError("HTTP_503")
        val backend = object : MoneyLensBackendClient {
            override val isConfigured = true
            override suspend fun upsertTransaction(payload: TransactionSyncPayload) = nextResult
            override suspend fun deleteTransaction(transactionId: String, idempotencyKey: String) = nextResult
        }

        val repo = ExpenseRepository(txDao, outboxDao, budgetDao, sourceDao, backend)
        val candidate = ParsedTransactionCandidate(
            source = PaymentSource.GOOGLE_PAY,
            amountMinor = 45000L,
            currency = "INR",
            merchant = "Uber India",
            merchantResolved = true,
            direction = TransactionDirection.DEBIT,
            status = TransactionStatus.NOTIFICATION_SUCCESS,
            category = ExpenseCategory.TRANSPORT,
            transactionRef = "REF99887766",
            occurredAtMillis = 1_766_140_200_000L,
            parserConfidence = 0.95f,
            needsReview = false,
        )

        val first = repo.ingestDetectedTransaction(candidate, "k1", 1_766_140_200_000L)
        assertTrue(first is IngestResult.Inserted)

        // Duplicate notification ignored
        val dup = repo.ingestDetectedTransaction(candidate, "k1", 1_766_140_205_000L)
        assertTrue(dup is IngestResult.DuplicateIgnored)

        // Sync fails -> record MUST stay local and outbox retained
        val syncedFail = repo.processPendingOutbox(1_766_140_210_000L)
        assertFalse(syncedFail)
        assertEquals(1, txDao.getAll().size)
        assertEquals(SyncState.SYNC_FAILED.name, txDao.getAll().first().syncState)
        assertEquals(1, outboxDao.items.size)

        // Later retry succeeds -> marked SYNCED and outbox cleared
        nextResult = SyncResult.Success("srv_123")
        val syncedOk = repo.processPendingOutbox(1_766_140_999_000L)
        assertTrue(syncedOk)
        assertEquals(SyncState.SYNCED.name, txDao.getAll().first().syncState)
        assertEquals(0, outboxDao.items.size)
    }

    private class FakeTransactionDao : TransactionDao {
        val rows = MutableStateFlow<List<TransactionEntity>>(emptyList())
        override fun observeAll(): Flow<List<TransactionEntity>> = rows
        override suspend fun getAll() = rows.value
        override suspend fun getById(id: String) = rows.value.firstOrNull { it.id == id }
        override suspend fun getByFingerprint(fingerprint: String) = rows.value.firstOrNull { it.fingerprint == fingerprint }
        override suspend fun insertIgnore(entity: TransactionEntity): Long {
            if (rows.value.any { it.fingerprint == entity.fingerprint }) return -1L
            rows.value = rows.value + entity
            return 1L
        }
        override suspend fun update(entity: TransactionEntity) {
            rows.value = rows.value.map { if (it.id == entity.id) entity else it }
        }
        override suspend fun updateFromRefreshedNotification(id: String, status: String, ref: String?, confidence: Float, needsReview: Boolean, syncState: String) {
            rows.value = rows.value.map {
                if (it.id == id) it.copy(status = status, transactionRef = ref ?: it.transactionRef, parserConfidence = confidence, needsReview = needsReview, syncState = syncState) else it
            }
        }
        override suspend fun updateCategory(id: String, category: String, syncState: String) {
            rows.value = rows.value.map { if (it.id == id) it.copy(category = category, needsReview = false, syncState = syncState) else it }
        }
        override suspend fun updateSyncState(id: String, syncState: String) {
            rows.value = rows.value.map { if (it.id == id) it.copy(syncState = syncState) else it }
        }
        override suspend fun deleteById(id: String) {
            rows.value = rows.value.filterNot { it.id == id }
        }
        override suspend fun deleteAll() {
            rows.value = emptyList()
        }
    }

    private class FakeOutboxDao : SyncOutboxDao {
        val items = mutableListOf<SyncOutboxEntity>()
        private val flow = MutableStateFlow<List<SyncOutboxEntity>>(emptyList())
        override fun observePending(): Flow<List<SyncOutboxEntity>> = flow
        override suspend fun getReadyBatch(nowMillis: Long, limit: Int) =
            items.filter { it.nextRetryAtMillis <= nowMillis }.take(limit)
        override suspend fun upsert(entry: SyncOutboxEntity) {
            items.removeAll { it.id == entry.id || it.idempotencyKey == entry.idempotencyKey }
            items.add(entry)
            flow.value = items.toList()
        }
        override suspend fun deleteById(id: String) {
            items.removeAll { it.id == id }
            flow.value = items.toList()
        }
        override suspend fun deleteAll() {
            items.clear()
            flow.value = emptyList()
        }
    }

    private class FakeBudgetDao : BudgetDao {
        private val flow = MutableStateFlow<List<BudgetEntity>>(emptyList())
        override fun observeAll(): Flow<List<BudgetEntity>> = flow
        override suspend fun upsert(entity: BudgetEntity) { flow.value = flow.value + entity }
        override suspend fun deleteById(id: String) { flow.value = flow.value.filterNot { it.id == id } }
        override suspend fun deleteAll() { flow.value = emptyList() }
    }

    private class FakeSourceConfigDao : SourceConfigDao {
        private val flow = MutableStateFlow<List<SourceConfigEntity>>(emptyList())
        override fun observeAll(): Flow<List<SourceConfigEntity>> = flow
        override suspend fun getAll() = flow.value
        override suspend fun get(packageName: String) = flow.value.firstOrNull { it.packageName == packageName }
        override suspend fun insertIgnore(entity: SourceConfigEntity) {
            if (flow.value.none { it.packageName == entity.packageName }) flow.value = flow.value + entity
        }
        override suspend fun setEnabled(packageName: String, enabled: Boolean) {
            flow.value = flow.value.map { if (it.packageName == packageName) it.copy(enabledByUser = enabled) else it }
        }
        override suspend fun recordDetection(packageName: String, detectedAt: Long) {
            flow.value = flow.value.map { if (it.packageName == packageName) it.copy(detectedCount = it.detectedCount + 1, lastDetectedAtMillis = detectedAt) else it }
        }
        override suspend fun resetStats() {
            flow.value = flow.value.map { it.copy(detectedCount = 0, lastDetectedAtMillis = null) }
        }
    }
}
