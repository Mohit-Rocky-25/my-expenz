package com.myexpenz.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["occurred_at"]),
        Index(value = ["source_package"]),
        Index(value = ["sync_state"]),
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "event_id") val eventId: String,
    @ColumnInfo(name = "fingerprint") val fingerprint: String,
    @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "currency") val currency: String,
    @ColumnInfo(name = "merchant") val merchant: String,
    @ColumnInfo(name = "merchant_resolved") val merchantResolved: Boolean,
    @ColumnInfo(name = "direction") val direction: String,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "category") val category: String,
    @ColumnInfo(name = "source_package") val sourcePackage: String?,
    @ColumnInfo(name = "source_app_name") val sourceAppName: String,
    @ColumnInfo(name = "transaction_ref") val transactionRef: String?,
    @ColumnInfo(name = "occurred_at") val occurredAtMillis: Long,
    @ColumnInfo(name = "detected_at") val detectedAtMillis: Long,
    @ColumnInfo(name = "parser_confidence") val parserConfidence: Float,
    @ColumnInfo(name = "needs_review") val needsReview: Boolean,
    @ColumnInfo(name = "provenance") val provenance: String,
    @ColumnInfo(name = "sync_state") val syncState: String,
    @ColumnInfo(name = "note") val note: String?,
)

@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["idempotency_key"], unique = true),
        Index(value = ["next_retry_at"]),
    ]
)
data class SyncOutboxEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "transaction_id") val transactionId: String,
    @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
    @ColumnInfo(name = "operation") val operation: String,
    @ColumnInfo(name = "attempts") val attempts: Int,
    @ColumnInfo(name = "last_error_code") val lastErrorCode: String?,
    @ColumnInfo(name = "created_at") val createdAtMillis: Long,
    @ColumnInfo(name = "next_retry_at") val nextRetryAtMillis: Long,
)

@Entity(
    tableName = "budgets",
    indices = [
        Index(value = ["month_key", "category"], unique = true),
    ]
)
data class BudgetEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "category") val category: String, // "OVERALL" or ExpenseCategory.name
    @ColumnInfo(name = "limit_minor") val limitMinor: Long,
    @ColumnInfo(name = "month_key") val monthKey: String,
    @ColumnInfo(name = "updated_at") val updatedAtMillis: Long,
)

@Entity(tableName = "source_configs")
data class SourceConfigEntity(
    @PrimaryKey @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "enabled_by_user") val enabledByUser: Boolean,
    @ColumnInfo(name = "detected_count") val detectedCount: Int,
    @ColumnInfo(name = "last_detected_at") val lastDetectedAtMillis: Long?,
)

@Entity(tableName = "custom_apps")
data class CustomAppEntity(
    @PrimaryKey @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "enabled_by_user") val enabledByUser: Boolean,
    @ColumnInfo(name = "detected_count") val detectedCount: Int,
    @ColumnInfo(name = "last_detected_at") val lastDetectedAtMillis: Long?,
)
