package com.myexpenz.app.domain.model

enum class SyncState {
    LOCAL_ONLY,
    PENDING_SYNC,
    SYNCING,
    SYNCED,
    SYNC_FAILED,
}

enum class SyncOperationType {
    UPSERT_TRANSACTION,
    DELETE_TRANSACTION,
}

data class OutboxRecord(
    val id: String,
    val transactionId: String,
    val idempotencyKey: String,
    val operation: SyncOperationType,
    val attempts: Int,
    val lastErrorCode: String?,
    val createdAtMillis: Long,
    val nextRetryAtMillis: Long,
)

sealed interface SyncResult {
    data class Success(val serverAckId: String) : SyncResult
    data object BackendNotConfigured : SyncResult
    data object AuthExpired : SyncResult
    data class RetryableError(val code: String) : SyncResult
    data class PermanentError(val code: String) : SyncResult
}
