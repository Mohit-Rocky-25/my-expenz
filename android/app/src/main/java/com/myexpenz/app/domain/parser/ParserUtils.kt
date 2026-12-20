package com.myexpenz.app.domain.parser

import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

internal object ParserUtils {

    private val amountPattern = Regex(
        """(?i)(?:₹|rs\.?|inr)\s*([\d,]+(?:\.\d{1,2})?)"""
    )

    private val trailingCurrencyPattern = Regex(
        """(?i)\b([\d,]+(?:\.\d{1,2})?)\s*inr\b"""
    )

    private val upiRefPattern = Regex(
        """(?i)(?:utr|upi\s*(?:ref(?:erence)?|txn)?(?:\s*(?:id|no\.?|number))?|txn\s*(?:id|no\.?)|transaction\s*id|ref(?:erence)?\s*(?:id|no\.?)?)[:\s#-]*([A-Za-z0-9]{8,24})"""
    )

    private val promoKeywords = listOf(
        "cashback offer",
        "win up to",
        "scratch card",
        "reward waiting",
        "limited time offer",
        "refer and earn",
        "invite friends",
        "get flat",
        "coupon",
        "bill reminder",
        "due in ",
        "emi reminder",
        "pre-approved",
        "personal loan",
    )

    data class ExtractedAmount(
        val amountMinor: Long,
        val currency: String,
    )

    fun isPromotionalOrNonTxn(text: String): Boolean {
        val lower = text.lowercase(Locale.ROOT)
        return promoKeywords.any { lower.contains(it) }
    }

    fun extractAllAmounts(text: String): List<ExtractedAmount> {
        val results = mutableListOf<ExtractedAmount>()

        amountPattern.findAll(text).forEach { match ->
            val numberStr = match.groupValues[1].replace(",", "")
            parseMinorUnits(numberStr)?.let { results.add(ExtractedAmount(it, "INR")) }
        }

        if (results.isEmpty()) {
            trailingCurrencyPattern.findAll(text).forEach { match ->
                val numberStr = match.groupValues[1].replace(",", "")
                parseMinorUnits(numberStr)?.let { results.add(ExtractedAmount(it, "INR")) }
            }
        }

        return results.distinct()
    }

    private fun parseMinorUnits(numberStr: String): Long? {
        return try {
            val bd = BigDecimal(numberStr)
            if (bd <= BigDecimal.ZERO) return null
            bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun extractReference(text: String): String? {
        return upiRefPattern.find(text)?.groupValues?.getOrNull(1)?.uppercase(Locale.ROOT)
    }

    fun classifyStatus(text: String): TransactionStatus {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains("reversed") || lower.contains("reversal") -> TransactionStatus.REVERSED
            lower.contains("refunded") || lower.contains("refund ") -> TransactionStatus.REFUNDED
            lower.contains("failed") || lower.contains("declined") || lower.contains("could not") ||
                lower.contains("unsuccessful") -> TransactionStatus.FAILED
            lower.contains("pending") || lower.contains("processing") || lower.contains("awaited") ||
                lower.contains("initiated") -> TransactionStatus.PENDING
            lower.contains("paid") || lower.contains("sent") || lower.contains("received") ||
                lower.contains("credited") || lower.contains("debited") || lower.contains("completed") ||
                lower.contains("successful") || lower.contains("bill paid") -> TransactionStatus.NOTIFICATION_SUCCESS
            else -> TransactionStatus.UNVERIFIED
        }
    }

    fun classifyDirection(text: String, status: TransactionStatus): TransactionDirection? {
        val lower = text.lowercase(Locale.ROOT)
        if (status == TransactionStatus.REFUNDED || status == TransactionStatus.REVERSED) {
            return TransactionDirection.CREDIT
        }
        return when {
            lower.contains("received") || lower.contains("credited") ||
                lower.contains("cashback received") || lower.contains("sent you") ||
                lower.contains("paid you") -> TransactionDirection.CREDIT
            lower.contains("paid") || lower.contains("sent") ||
                lower.contains("debited") || lower.contains("spent") ||
                lower.contains("payment of") || lower.contains("bill payment") ||
                lower.contains("payment to") || lower.contains("charged") -> TransactionDirection.DEBIT
            else -> null
        }
    }

    fun cleanMerchant(raw: String?): Pair<String, Boolean> {
        if (raw.isNullOrBlank()) return "Unknown Merchant" to false
        val cleaned = raw
            .replace(Regex("""(?i)\b(?:via|using|on|through|from your|upi|ref|utr|txn|transaction|a/c|account|card)\b.*"""), "")
            .replace(Regex("""[.,;:!()\[\]]+$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return if (cleaned.length >= 2) {
            cleaned.take(60) to true
        } else {
            "Unknown Merchant" to false
        }
    }

    fun inferCategory(
        merchant: String,
        direction: TransactionDirection,
        status: TransactionStatus,
    ): ExpenseCategory {
        if (status == TransactionStatus.REFUNDED || status == TransactionStatus.REVERSED) {
            return ExpenseCategory.REFUND
        }
        if (direction == TransactionDirection.CREDIT) {
            return ExpenseCategory.INCOME
        }
        val lower = merchant.lowercase(Locale.ROOT)
        return when {
            listOf("coffee", "cafe", "blue tokai", "starbucks", "swiggy", "zomato", "mcdonald", "kfc", "domino", "pizza", "biryani", "restaurant", "bakery", "chai", "tea")
                .any { lower.contains(it) } -> ExpenseCategory.FOOD_AND_DINING
            listOf("blinkit", "zepto", "instamart", "bigbasket", "dmart", "supermarket", "grocery", "fresh", "jiomart")
                .any { lower.contains(it) } -> ExpenseCategory.GROCERIES
            listOf("uber", "ola", "rapido", "metro", "irctc", "indigo", "makemytrip", "fuel", "petrol", "diesel", "hpcl", "bpcl", "ioc", "fastag", "redbus")
                .any { lower.contains(it) } -> ExpenseCategory.TRANSPORT
            listOf("amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "apple", "croma", "reliance digital", "zara", "h&m", "nike")
                .any { lower.contains(it) } -> ExpenseCategory.SHOPPING
            listOf("electricity", "bescom", "tata power", "airtel", "jio", "vi ", "vodafone", "broadband", "act fibernet", "gas", "water", "recharge", "bill", "cred")
                .any { lower.contains(it) } -> ExpenseCategory.BILLS_AND_UTILITIES
            listOf("rent", "nobroker", "society", "maintenance", "pg ", "hostel", "landlord")
                .any { lower.contains(it) } -> ExpenseCategory.HOUSING_AND_RENT
            listOf("apollo", "pharmacy", "1mg", "pharmeasy", "hospital", "clinic", "medplus", "doctor", "diagnostic", "gym", "cult.fit")
                .any { lower.contains(it) } -> ExpenseCategory.HEALTH
            listOf("netflix", "spotify", "prime", "hotstar", "bookmyshow", "pvr", "inox", "steam", "youtube", "sony", "cinema")
                .any { lower.contains(it) } -> ExpenseCategory.ENTERTAINMENT
            listOf("udemy", "coursera", "school", "college", "university", "tuition", "books", "vit", "fees")
                .any { lower.contains(it) } -> ExpenseCategory.EDUCATION
            else -> ExpenseCategory.OTHER
        }
    }
}
