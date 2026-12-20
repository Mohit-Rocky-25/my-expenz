package com.myexpenz.app.domain.parser

import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus

/**
 * Universal payment/bank notification parser used for built-in banking/wallet
 * apps and any custom app explicitly added by the user.
 *
 * Applies a strict payment-signal gate and OTP/promo rejection so unrelated
 * notifications from multi-purpose apps (e.g., shopping, telecom, custom apps)
 * are discarded immediately without being stored.
 */
class GenericPaymentParser(
    private val fallbackSource: PaymentSource? = null,
) : PaymentNotificationParser {

    override val source: PaymentSource = fallbackSource ?: PaymentSource.BHIM

    private val strictSignalRegex = Regex(
        """(?i)\b(?:paid|debited|credited|received|sent|spent|charged|refund(?:ed)?|reversed|bill\s+payment|upi|utr|txn|transaction|a/c|account|card\s+ending|neft|imps|rtgs)\b"""
    )

    private val otpGuardRegex = Regex(
        """(?i)\b(?:otp|one[\s-]?time\s+password|verification\s+code|do\s+not\s+share|login\s+code|pin\s+is)\b"""
    )

    private val merchantPatterns = listOf(
        Regex("""(?i)(?:paid|sent)\s+(?:₹|rs\.?|inr|\$|€|£)\s*[\d,.]+\s+(?:to|at)\s+(.+)"""),
        Regex("""(?i)(?:debited|spent|charged)\s+(?:with|by|for)?\s*(?:₹|rs\.?|inr|\$|€|£)\s*[\d,.]+\s+(?:at|to|towards|for)\s+(.+)"""),
        Regex("""(?i)(?:received|credited)\s+(?:with\s+)?(?:₹|rs\.?|inr|\$|€|£)\s*[\d,.]+\s+from\s+(.+)"""),
        Regex("""(?i)refund(?:ed)?\s+(?:of\s+)?(?:₹|rs\.?|inr|\$|€|£)\s*[\d,.]+\s+from\s+(.+)"""),
    )

    override fun parse(snapshot: RawNotificationSnapshot): ParseResult {
        val text = snapshot.combinedText
        if (text.isBlank()) return ParseResult.Ignored("empty_payload")
        if (otpGuardRegex.containsMatchIn(text)) return ParseResult.Ignored("sensitive_otp_discarded")
        if (ParserUtils.isPromotionalOrNonTxn(text)) return ParseResult.Ignored("non_transaction_promo")
        if (!strictSignalRegex.containsMatchIn(text)) return ParseResult.Ignored("no_payment_signal")

        val amounts = ParserUtils.extractAllAmounts(text)
        if (amounts.isEmpty()) return ParseResult.Ignored("no_amount_found")
        if (amounts.size > 1) return ParseResult.Ambiguous("multiple_amounts_detected")

        val status = ParserUtils.classifyStatus(text)
        val direction = ParserUtils.classifyDirection(text, status)
            ?: return ParseResult.Ambiguous("direction_unclear")

        val rawMerchant = merchantPatterns.firstNotNullOfOrNull { it.find(text)?.groupValues?.getOrNull(1) }
        val (merchant, resolved) = ParserUtils.cleanMerchant(rawMerchant)
        val ref = ParserUtils.extractReference(text)
        val needsReview = status == TransactionStatus.UNVERIFIED || !resolved
        var confidence = 0.50f
        if (resolved) confidence += 0.2f
        if (ref != null) confidence += 0.15f
        if (status != TransactionStatus.UNVERIFIED) confidence += 0.1f

        val resolvedSource = PaymentSource.fromPackage(snapshot.packageName) ?: source

        return ParseResult.Matched(
            ParsedTransactionCandidate(
                source = resolvedSource,
                amountMinor = amounts.first().amountMinor,
                currency = amounts.first().currency,
                merchant = merchant,
                merchantResolved = resolved,
                direction = direction,
                status = status,
                category = ParserUtils.inferCategory(merchant, direction, status),
                transactionRef = ref,
                occurredAtMillis = snapshot.postTimeMillis,
                parserConfidence = confidence.coerceAtMost(0.95f),
                needsReview = needsReview,
            )
        )
    }

    /**
     * Variant that preserves a custom app's display name for user-added packages.
     */
    fun parseCustom(
        snapshot: RawNotificationSnapshot,
        customDisplayName: String,
    ): Pair<ParseResult, String> = parse(snapshot) to customDisplayName
}
