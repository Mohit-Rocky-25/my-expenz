package com.myexpenz.app.domain.parser

import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus

/**
 * WhatsApp shares its package name between personal chats and WhatsApp Pay.
 * This parser enforces a strict payment-system phrase guard so ordinary
 * conversation notifications mentioning money are discarded immediately.
 */
class WhatsAppPayParser : PaymentNotificationParser {
    override val source: PaymentSource = PaymentSource.WHATSAPP_PAY

    private val strictPaymentHeader = Regex(
        """(?i)(?:payment\s+(?:sent|received|completed|failed|pending|refunded)|you\s+(?:paid|sent)\s+(?:₹|rs\.?|inr)|received\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+from|paid\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+to)"""
    )

    private val debitPatterns = listOf(
        Regex("""(?i)you\s+(?:paid|sent)\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+to\s+(.+)"""),
        Regex("""(?i)paid\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+to\s+(.+)"""),
    )

    private val creditPatterns = listOf(
        Regex("""(?i)received\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+from\s+(.+)"""),
    )

    override fun parse(snapshot: RawNotificationSnapshot): ParseResult {
        val text = snapshot.combinedText
        if (text.isBlank()) return ParseResult.Ignored("empty_payload")

        // Strict guard: never attempt extraction on regular chat notifications.
        if (!strictPaymentHeader.containsMatchIn(text)) {
            return ParseResult.Ignored("not_whatsapp_payment_event")
        }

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
