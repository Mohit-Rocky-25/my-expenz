package com.myexpenz.app.domain.parser

import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus

class PaytmParser : PaymentNotificationParser {
    override val source: PaymentSource = PaymentSource.PAYTM

    private val debitPatterns = listOf(
        Regex("""(?i)(?:paid|sent)\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+to\s+(.+)"""),
        Regex("""(?i)money\s+sent\s*[:-]?\s*(?:₹|rs\.?|inr)\s*[\d,.]+\s+to\s+(.+)"""),
        Regex("""(?i)bill\s+paid\s*[:-]?\s*(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:to|for)\s+(.+)"""),
        Regex("""(?i)payment\s+of\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:at|to|for)\s+(.+)"""),
    )

    private val creditPatterns = listOf(
        Regex("""(?i)(?:received|added)\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+from\s+(.+)"""),
        Regex("""(?i)(?:₹|rs\.?|inr)\s*[\d,.]+\s+received\s+from\s+(.+)"""),
        Regex("""(?i)refund\s+(?:of\s+)?(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:from|by)\s+(.+)"""),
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

        val patterns = if (direction == TransactionDirection.CREDIT) creditPatterns else debitPatterns
        val rawMerchant = patterns.firstNotNullOfOrNull { it.find(text)?.groupValues?.getOrNull(1) }
        val (merchant, resolved) = ParserUtils.cleanMerchant(rawMerchant)
        val ref = ParserUtils.extractReference(text)
        val needsReview = status == TransactionStatus.UNVERIFIED || !resolved
        var confidence = 0.55f
        if (resolved) confidence += 0.2f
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
                category = ParserUtils.inferCategory(merchant, direction, status),
                transactionRef = ref,
                occurredAtMillis = snapshot.postTimeMillis,
                parserConfidence = confidence.coerceAtMost(0.99f),
                needsReview = needsReview,
            )
        )
    }
}
