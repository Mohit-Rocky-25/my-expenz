package com.myexpenz.app.domain.parser

import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus

/**
 * Ephemeral, in-memory representation extracted from a single allowlisted
 * notification. Never persisted directly and never passed to loggers.
 */
data class RawNotificationSnapshot(
    val packageName: String,
    val notificationKey: String,
    val postTimeMillis: Long,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val subText: String?,
) {
    val combinedText: String
        get() = listOfNotNull(title, bigText ?: text, subText)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
}

data class ParsedTransactionCandidate(
    val source: PaymentSource,
    val amountMinor: Long,
    val currency: String,
    val merchant: String,
    val merchantResolved: Boolean,
    val direction: TransactionDirection,
    val status: TransactionStatus,
    val category: ExpenseCategory,
    val transactionRef: String?,
    val occurredAtMillis: Long,
    val parserConfidence: Float,
    val needsReview: Boolean,
)

sealed interface ParseResult {
    data class Matched(val candidate: ParsedTransactionCandidate) : ParseResult
    data class Ignored(val reason: String) : ParseResult
    data class Ambiguous(val reason: String) : ParseResult
}

interface PaymentNotificationParser {
    val source: PaymentSource
    fun parse(snapshot: RawNotificationSnapshot): ParseResult
}
