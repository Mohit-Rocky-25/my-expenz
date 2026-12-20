package com.myexpenz.app

import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus
import com.myexpenz.app.domain.parser.ParseResult
import com.myexpenz.app.domain.parser.ParserRegistry
import com.myexpenz.app.domain.parser.RawNotificationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Representative synthetic notification fixtures for parser logic validation.
 * Zero real user notifications are used.
 */
class ParserTests {

    private val registry = ParserRegistry()
    private val allSources = PaymentSource.entries.toSet()

    private fun snap(
        pkg: String,
        title: String? = null,
        text: String? = null,
        bigText: String? = null,
        subText: String? = null,
        time: Long = 1_766_140_200_000L,
    ) = RawNotificationSnapshot(
        packageName = pkg,
        notificationKey = "0|$pkg|101|null|1000",
        postTimeMillis = time,
        title = title,
        text = text,
        bigText = bigText,
        subText = subText,
    )

    @Test
    fun googlePay_debitSuccess_extractsFieldsAndRef() {
        val res = registry.parseIfAllowed(
            snap(
                PaymentSource.GOOGLE_PAY.packageName,
                title = "Google Pay",
                text = "Paid ₹1,240.50 to Blue Tokai Coffee via UPI Ref 412345678901"
            ),
            allSources,
        )
        assertTrue(res is ParseResult.Matched)
        val c = (res as ParseResult.Matched).candidate
        assertEquals(124050L, c.amountMinor)
        assertEquals("INR", c.currency)
        assertEquals("Blue Tokai Coffee", c.merchant)
        assertTrue(c.merchantResolved)
        assertEquals(TransactionDirection.DEBIT, c.direction)
        assertEquals(TransactionStatus.NOTIFICATION_SUCCESS, c.status)
        assertEquals(ExpenseCategory.FOOD_AND_DINING, c.category)
        assertEquals("412345678901", c.transactionRef)
    }

    @Test
    fun googlePay_creditReceived_extractsIncome() {
        val res = registry.parseIfAllowed(
            snap(
                PaymentSource.GOOGLE_PAY.packageName,
                text = "Received ₹5,000 from Arjun Mehta"
            ),
            allSources,
        )
        assertTrue(res is ParseResult.Matched)
        val c = (res as ParseResult.Matched).candidate
        assertEquals(500000L, c.amountMinor)
        assertEquals(TransactionDirection.CREDIT, c.direction)
        assertEquals(ExpenseCategory.INCOME, c.category)
        assertEquals("Arjun Mehta", c.merchant)
    }

    @Test
    fun phonePe_failedPayment_classifiedAsFailed() {
        val res = registry.parseIfAllowed(
            snap(
                PaymentSource.PHONEPE.packageName,
                text = "Payment of ₹680 to Swiggy failed. UTR 998877665544"
            ),
            allSources,
        )
        assertTrue(res is ParseResult.Matched)
        val c = (res as ParseResult.Matched).candidate
        assertEquals(TransactionStatus.FAILED, c.status)
        assertEquals(68000L, c.amountMinor)
        assertEquals("Swiggy", c.merchant)
    }

    @Test
    fun phonePe_refund_classifiedAsCreditAndRefund() {
        val res = registry.parseIfAllowed(
            snap(
                PaymentSource.PHONEPE.packageName,
                text = "Refunded ₹420 from Uber India"
            ),
            allSources,
        )
        assertTrue(res is ParseResult.Matched)
        val c = (res as ParseResult.Matched).candidate
        assertEquals(TransactionStatus.REFUNDED, c.status)
        assertEquals(TransactionDirection.CREDIT, c.direction)
        assertEquals(ExpenseCategory.REFUND, c.category)
    }

    @Test
    fun paytm_pendingTransaction_classifiedAsPending() {
        val res = registry.parseIfAllowed(
            snap(
                PaymentSource.PAYTM.packageName,
                text = "Payment of ₹950 to Zomato is pending"
            ),
            allSources,
        )
        assertTrue(res is ParseResult.Matched)
        val c = (res as ParseResult.Matched).candidate
        assertEquals(TransactionStatus.PENDING, c.status)
        assertEquals(95000L, c.amountMinor)
        assertEquals("Zomato", c.merchant)
    }

    @Test
    fun paytm_reversedTransaction_classifiedAsReversedCredit() {
        val res = registry.parseIfAllowed(
            snap(
                PaymentSource.PAYTM.packageName,
                text = "₹1,200 reversed from Merchant Store"
            ),
            allSources,
        )
        assertTrue(res is ParseResult.Matched)
        val c = (res as ParseResult.Matched).candidate
        assertEquals(TransactionStatus.REVERSED, c.status)
        assertEquals(TransactionDirection.CREDIT, c.direction)
    }

    @Test
    fun cred_billPayment_extractsCardBill() {
        val res = registry.parseIfAllowed(
            snap(
                PaymentSource.CRED.packageName,
                text = "Bill payment of ₹12,500 for HDFC Credit Card successful"
            ),
            allSources,
        )
        assertTrue(res is ParseResult.Matched)
        val c = (res as ParseResult.Matched).candidate
        assertEquals(1250000L, c.amountMinor)
        assertEquals(TransactionDirection.DEBIT, c.direction)
        assertEquals(TransactionStatus.NOTIFICATION_SUCCESS, c.status)
    }

    @Test
    fun whatsApp_regularChatMessage_discardedStrictly() {
        val res = registry.parseIfAllowed(
            snap(
                PaymentSource.WHATSAPP_PAY.packageName,
                title = "Alex",
                text = "Hey bro send me ₹500 for dinner tonight"
            ),
            allSources,
        )
        assertTrue(res is ParseResult.Ignored)
    }

    @Test
    fun whatsApp_realPaymentAlert_parsedWhenEnabled() {
        val res = registry.parseIfAllowed(
            snap(
                PaymentSource.WHATSAPP_PAY.packageName,
                title = "WhatsApp Pay",
                text = "You paid ₹350 to Local Bakery"
            ),
            allSources,
        )
        assertTrue(res is ParseResult.Matched)
        val c = (res as ParseResult.Matched).candidate
        assertEquals(35000L, c.amountMinor)
        assertEquals("Local Bakery", c.merchant)
    }

    @Test
    fun missingMerchant_preservesTransactionAndFlagsReview() {
        val res = registry.parseIfAllowed(
            snap(
                PaymentSource.GOOGLE_PAY.packageName,
                text = "Debited ₹299.00 from your bank account"
            ),
            allSources,
        )
        assertTrue(res is ParseResult.Matched)
        val c = (res as ParseResult.Matched).candidate
        assertFalse(c.merchantResolved)
        assertTrue(c.needsReview)
        assertEquals("Unknown Merchant", c.merchant)
    }

    @Test
    fun ambiguousMultipleAmounts_flaggedAmbiguousInsteadOfGuessing() {
        val res = registry.parseIfAllowed(
            snap(
                PaymentSource.GOOGLE_PAY.packageName,
                text = "Paid ₹500 to Store, balance remaining ₹4,500"
            ),
            allSources,
        )
        assertTrue(res is ParseResult.Ambiguous)
    }

    @Test
    fun promotionalNotification_ignored() {
        val res = registry.parseIfAllowed(
            snap(
                PaymentSource.PAYTM.packageName,
                text = "Win up to ₹1,000 cashback offer! Refer and earn today."
            ),
            allSources,
        )
        assertTrue(res is ParseResult.Ignored)
    }

    @Test
    fun emptyAndMalformedPayload_ignoredSafely() {
        assertTrue(
            registry.parseIfAllowed(
                snap(PaymentSource.GOOGLE_PAY.packageName, title = "", text = "   "),
                allSources,
            ) is ParseResult.Ignored
        )
        assertTrue(
            registry.parseIfAllowed(
                snap(PaymentSource.PHONEPE.packageName, text = "paid ₹abc to test"),
                allSources,
            ) is ParseResult.Ignored
        )
    }
}
