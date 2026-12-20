package com.myexpenz.app.data.remote

import com.myexpenz.app.domain.model.MoneyTransaction
import com.myexpenz.app.domain.model.SyncResult

/**
 * Clean backend contract for multi-platform synchronization.
 *
 * The repository inspected for this project does not yet contain a backend
 * service or REST/GraphQL endpoints. Do NOT invent production URLs or fake
 * successful acknowledgements — [UnconfiguredBackendClient] returns
 * [SyncResult.BackendNotConfigured] so records stay durably in the local
 * encrypted outbox until a real authenticated backend is wired.
 *
 * See docs/API_CONTRACT.md for the exact endpoint specification.
 */
data class TransactionSyncPayload(
    val id: String,
    val idempotencyKey: String,
    val amountMinor: Long,
    val currency: String,
    val merchant: String,
    val direction: String,
    val status: String,
    val category: String,
    val sourcePackage: String?,
    val transactionRef: String?,
    val occurredAtMillis: Long,
    val provenance: String,
)

interface MoneyLensBackendClient {
    val isConfigured: Boolean
    suspend fun upsertTransaction(payload: TransactionSyncPayload): SyncResult
    suspend fun deleteTransaction(transactionId: String, idempotencyKey: String): SyncResult
}

class UnconfiguredBackendClient : MoneyLensBackendClient {
    override val isConfigured: Boolean = false

    override suspend fun upsertTransaction(payload: TransactionSyncPayload): SyncResult {
        return SyncResult.BackendNotConfigured
    }

    override suspend fun deleteTransaction(transactionId: String, idempotencyKey: String): SyncResult {
        return SyncResult.BackendNotConfigured
    }
}

fun MoneyTransaction.toSyncPayload(): TransactionSyncPayload = TransactionSyncPayload(
    id = id,
    idempotencyKey = idempotencyKey,
    amountMinor = amountMinor,
    currency = currency,
    merchant = merchant,
    direction = direction.name,
    status = status.name,
    category = category.name,
    sourcePackage = source?.packageName,
    transactionRef = transactionRef,
    occurredAtMillis = occurredAtMillis,
    provenance = provenance.name,
)
