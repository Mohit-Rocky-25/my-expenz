package com.myexpenz.app

import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus
import com.myexpenz.app.domain.parser.ParseResult
import com.myexpenz.app.domain.parser.ParsedTransactionCandidate
import com.myexpenz.app.domain.parser.ParserRegistry
import com.myexpenz.app.domain.parser.RawNotificationSnapshot
import com.myexpenz.app.domain.util.DeduplicationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeduplicationAndAllowlistTests {

    private val registry = ParserRegistry()

    @Test
    fun unsupportedPackage_rejectedAtAllowlistGate() {
        assertFalse(registry.isBuiltInAllowlisted("com.instagram.android"))
        assertFalse(registry.isBuiltInAllowlisted("com.android.mms"))
        val res = registry.parseIfAllowed(
            RawNotificationSnapshot(
                packageName = "com.instagram.android",
                notificationKey = "0|ig|1",
                postTimeMillis = 1_766_140_200_000L,
                title = "Bank Alert",
                text = "Paid ₹999 to Test",
                bigText = null,
                subText = null,
            ),
            PaymentSource.entries.toSet(),
        )
        assertTrue(res is ParseResult.Ignored)
        assertEquals("package_not_allowlisted", (res as ParseResult.Ignored).reason)
    }

    @Test
    fun disabledSource_ignoredEvenWhenAllowlisted() {
        val res = registry.parseIfAllowed(
            RawNotificationSnapshot(
                packageName = PaymentSource.PAYTM.packageName,
                notificationKey = "0|pm|1",
                postTimeMillis = 1_766_140_200_000L,
                title = "Paytm",
                text = "Paid ₹500 to Test Store",
                bigText = null,
                subText = null,
            ),
            enabledSources = setOf(PaymentSource.GOOGLE_PAY),
        )
        assertTrue(res is ParseResult.Ignored)
        assertEquals("source_disabled_by_user", (res as ParseResult.Ignored).reason)
    }

    @Test
    fun sameTransactionRef_producesIdenticalFingerprintAcrossTimeDrift() {
        val a = candidate(ref = "UTR123456789", time = 1_766_140_000_000L)
        val b = candidate(ref = "utr123456789", time = 1_766_149_000_000L)
        assertEquals(DeduplicationEngine.fingerprintFor(a), DeduplicationEngine.fingerprintFor(b))
    }

    @Test
    fun repostedNotificationWithoutRef_deduplicatesWithinTwoMinutes() {
        val baseTime = 1_766_160_000_000L
        val a = candidate(ref = null, time = baseTime)
        val b = candidate(ref = null, time = baseTime + 45_000L)
        assertEquals(DeduplicationEngine.fingerprintFor(a), DeduplicationEngine.fingerprintFor(b))
    }

    @Test
    fun distinctPayments_produceDifferentFingerprints() {
        val a = candidate(ref = "UTR111111111", amount = 50000L)
        val b = candidate(ref = "UTR222222222", amount = 50000L)
        assertNotEquals(DeduplicationEngine.fingerprintFor(a), DeduplicationEngine.fingerprintFor(b))
    }

    @Test
    fun customUserAddedApp_parsesPaymentAndRejectsOtp() {
        val customPkg = "com.example.localbank"
        val resOk = registry.parseIfAllowed(
            RawNotificationSnapshot(
                packageName = customPkg,
                notificationKey = "0|cb|1",
                postTimeMillis = 1_766_140_200_000L,
                title = "Local Bank",
                text = "Debited ₹750.00 at Corner Pharmacy. Ref 5566778899",
                bigText = null,
                subText = null,
            ),
            enabledSources = PaymentSource.entries.toSet(),
            enabledCustomPackages = setOf(customPkg),
        )
        assertTrue(resOk is ParseResult.Matched)
        assertEquals(75000L, (resOk as ParseResult.Matched).candidate.amountMinor)

        val resOtp = registry.parseIfAllowed(
            RawNotificationSnapshot(
                packageName = customPkg,
                notificationKey = "0|cb|2",
                postTimeMillis = 1_766_140_200_000L,
                title = "Local Bank",
                text = "Your OTP is 482910 for txn of ₹750. Do not share.",
                bigText = null,
                subText = null,
            ),
            enabledSources = PaymentSource.entries.toSet(),
            enabledCustomPackages = setOf(customPkg),
        )
        assertTrue(resOtp is ParseResult.Ignored)
        assertEquals("sensitive_otp_discarded", (resOtp as ParseResult.Ignored).reason)
    }

    private fun candidate(
        ref: String?,
        amount: Long = 124000L,
        time: Long = 1_766_140_200_000L,
    ) = ParsedTransactionCandidate(
        source = PaymentSource.GOOGLE_PAY,
        amountMinor = amount,
        currency = "INR",
        merchant = "Blue Tokai Coffee",
        merchantResolved = true,
        direction = TransactionDirection.DEBIT,
        status = TransactionStatus.NOTIFICATION_SUCCESS,
        category = ExpenseCategory.FOOD_AND_DINING,
        transactionRef = ref,
        occurredAtMillis = time,
        parserConfidence = 0.9f,
        needsReview = false,
    )
}
