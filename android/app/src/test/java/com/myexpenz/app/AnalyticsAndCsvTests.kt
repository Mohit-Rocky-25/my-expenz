package com.myexpenz.app

import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.domain.model.MoneyTransaction
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.RecordProvenance
import com.myexpenz.app.domain.model.SyncState
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus
import com.myexpenz.app.domain.util.AnalyticsCalculator
import com.myexpenz.app.domain.util.CsvExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class AnalyticsAndCsvTests {

    private val zone = ZoneId.of("Asia/Kolkata")

    private fun tx(
        id: String,
        date: LocalDate,
        amountMinor: Long,
        merchant: String,
        category: ExpenseCategory = ExpenseCategory.FOOD_AND_DINING,
        direction: TransactionDirection = TransactionDirection.DEBIT,
        status: TransactionStatus = TransactionStatus.NOTIFICATION_SUCCESS,
    ) = MoneyTransaction(
        id = id,
        eventId = "ev_$id",
        fingerprint = "fp_$id",
        idempotencyKey = "idem_$id",
        amountMinor = amountMinor,
        currency = "INR",
        merchant = merchant,
        merchantResolved = true,
        direction = direction,
        status = status,
        category = category,
        source = PaymentSource.GOOGLE_PAY,
        sourceAppName = "Google Pay",
        transactionRef = "REF$id",
        occurredAtMillis = date.atStartOfDay(zone).toInstant().toEpochMilli(),
        detectedAtMillis = date.atStartOfDay(zone).toInstant().toEpochMilli(),
        parserConfidence = 0.9f,
        needsReview = false,
        provenance = RecordProvenance.NOTIFICATION_DERIVED,
        syncState = SyncState.LOCAL_ONLY,
    )

    @Test
    fun compute_excludesFailedAndReversedFromSpend() {
        val now = LocalDate.of(2026, 12, 20)
        val list = listOf(
            tx("1", LocalDate.of(2026, 12, 5), 100000L, "Swiggy"),
            tx("2", LocalDate.of(2026, 12, 6), 50000L, "Failed Order", status = TransactionStatus.FAILED),
            tx("3", LocalDate.of(2026, 12, 7), 30000L, "Reversed", status = TransactionStatus.REVERSED),
            tx("4", LocalDate.of(2026, 12, 8), 200000L, "Freelance", ExpenseCategory.INCOME, TransactionDirection.CREDIT),
            tx("5", LocalDate.of(2026, 11, 10), 80000L, "Swiggy"),
        )
        val summary = AnalyticsCalculator.compute(list, zoneId = zone, now = now)
        assertEquals(100000L, summary.currentMonthSpendMinor)
        assertEquals(80000L, summary.previousMonthSpendMinor)
        assertEquals(200000L, summary.currentMonthIncomeMinor)
        assertNotNull(summary.monthOverMonthDeltaPercent)
        assertEquals(25.0, summary.monthOverMonthDeltaPercent!!, 0.01)
        assertEquals(1, summary.recurringCandidates.size)
        assertEquals("Swiggy", summary.recurringCandidates.first().merchant)
    }

    @Test
    fun csvExporter_escapesCommasAndQuotes() {
        val list = listOf(
            tx("1", LocalDate.of(2026, 12, 20), 12500L, "Cafe, \"North\" End")
        )
        val csv = CsvExporter.export(list, zone)
        assertTrue(csv.contains("\"Cafe, \"\"North\"\" End\""))
    }
}
