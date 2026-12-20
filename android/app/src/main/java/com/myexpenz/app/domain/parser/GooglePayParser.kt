package com.myexpenz.app.domain.parser

import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus

class GooglePayParser : PaymentNotificationParser {
    override val source: PaymentSource = PaymentSource.GOOGLE_PAY

    private val debitMerchantPatterns = listOf(
        Regex("""(?i)paid\s+(?:₹|rs\.?|inr|\$|€|£)\s*[\d,.]+\s+to\s+(.+)"""),
        Regex("""(?i)you\s+paid\s+(.+?)\s+(?:₹|rs\.?|inr|\$|€|£)\s*[\d,.]+"""),
        Regex("""(?i)sent\s+(?:₹|rs\.?|inr|\$|€|£)\s*[\d,.]+\s+to\s+(.+)"""),
        Regex("""(?i)payment\s+(?:of\s+)?(?:₹|rs\.?|inr)\s*[\d,.]+\s+to\s+(.+?)(?:\s+failed|\s+pending|\s+is|$)"""),
    )

    private val creditMerchantPatterns = listOf(
        Regex("""(?i)(.+?)\s+(?:paid|sent)\s+you\s+(?:₹|rs\.?|inr|\$|€|£)\s*[\d,.]+"""),
        Regex("""(?i)received\s+(?:₹|rs\.?|inr|\$|€|£)\s*[\d,.]+\s+from\s+(.+)"""),
        Regex("""(?i)refund\s+(?:of\s+)?(?:₹|rs\.?|inr)\s*[\d,.]+\s+from\s+(.+)"""),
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

        val patterns = if (direction == TransactionDirection.CREDIT) creditMerchantPatterns else debitMerchantPatterns
        val rawMerchant = patterns.firstNotNullOfOrNull { pattern ->
            pattern.find(text)?.groupValues?.getOrNull(1)
        }
        val (merchant, resolved) = ParserUtils.cleanMerchant(rawMerchant)
        val ref = ParserUtils.extractReference(text)
        val needsReview = status == TransactionStatus.UNVERIFIED || !resolved
        val confidence = buildConfidence(resolved, ref != null, status)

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
                parserConfidence = confidence,
                needsReview = needsReview,
            )
        )
    }

    private fun buildConfidence(merchantResolved: Boolean, hasRef: Boolean, status: TransactionStatus): Float {
        var score = 0.55f
        if (merchantResolved) score += 0.2f
        if (hasRef) score += 0.15f
        if (status != TransactionStatus.UNVERIFIED) score += 0.1f
        return score.coerceAtMost(0.99f)
    }
}
