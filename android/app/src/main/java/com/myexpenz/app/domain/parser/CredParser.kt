package com.myexpenz.app.domain.parser

import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus

class CredParser : PaymentNotificationParser {
    override val source: PaymentSource = PaymentSource.CRED

    private val cardBillPatterns = listOf(
        Regex("""(?i)bill\s+payment\s+of\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:for|to)\s+(.+)"""),
        Regex("""(?i)paid\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:towards|for|to)\s+(.+)"""),
    )

    override fun parse(snapshot: RawNotificationSnapshot): ParseResult {
        val text = snapshot.combinedText
        if (text.isBlank()) return ParseResult.Ignored("empty_payload")
        if (ParserUtils.isPromotionalOrNonTxn(text)) return ParseResult.Ignored("non_transaction_promo")

        val amounts = ParserUtils.extractAllAmounts(text)
        if (amounts.isEmpty()) return ParseResult.Ignored("no_amount_found")
        if (amounts.size > 1) return ParseResult.Ambiguous("multiple_amounts_detected")

        val status = ParserUtils.classifyStatus(text)
        val direction = ParserUtils.classifyDirection(text, status)
            ?: return ParseResult.Ambiguous("direction_unclear")

        val rawMerchant = cardBillPatterns.firstNotNullOfOrNull { it.find(text)?.groupValues?.getOrNull(1) }
        val (merchant, resolved) = if (rawMerchant != null) {
            ParserUtils.cleanMerchant(rawMerchant)
        } else {
            "CRED Payment" to true
        }
        val ref = ParserUtils.extractReference(text)
        val category = if (direction == TransactionDirection.DEBIT && !resolved) {
            ExpenseCategory.BILLS_AND_UTILITIES
        } else {
            ParserUtils.inferCategory(merchant, direction, status)
        }

        var confidence = 0.55f
        if (rawMerchant != null && resolved) confidence += 0.2f
        if (ref != null) confidence += 0.15f
        if (status != TransactionStatus.UNVERIFIED) confidence += 0.1f

        return ParseResult.Matched(
            ParsedTransactionCandidate(
                source = source,
                amountMinor = amounts.first().amountMinor,
                currency = amounts.first().currency,
                merchant = merchant,
                merchantResolved = resolved,
                direction = direction,
                status = status,
                category = category,
                transactionRef = ref,
                occurredAtMillis = snapshot.postTimeMillis,
                parserConfidence = confidence.coerceAtMost(0.99f),
                needsReview = status == TransactionStatus.UNVERIFIED || rawMerchant == null,
            )
        )
    }
}
