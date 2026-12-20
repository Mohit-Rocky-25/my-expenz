package com.myexpenz.app.domain.util

import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.domain.model.MoneyTransaction
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

data class CategorySpend(
    val category: ExpenseCategory,
    val amountMinor: Long,
    val percentage: Float,
    val count: Int,
)

data class MerchantSpend(
    val merchant: String,
    val amountMinor: Long,
    val count: Int,
)

data class RecurringCandidate(
    val merchant: String,
    val averageAmountMinor: Long,
    val occurrences: Int,
)

data class MonthlyPoint(
    val label: String,
    val amountMinor: Long,
)

data class FinancialSummary(
    val currentMonthSpendMinor: Long,
    val previousMonthSpendMinor: Long,
    val monthOverMonthDeltaPercent: Double?,
    val currentMonthIncomeMinor: Long,
    val totalAutoDetected: Int,
    val totalTransactions: Int,
    val pendingCount: Int,
    val categoryBreakdown: List<CategorySpend>,
    val dailyTrendPoints: List<Float>,
    val topMerchants: List<MerchantSpend>,
    val recurringCandidates: List<RecurringCandidate>,
    val monthlySeries: List<MonthlyPoint>,
)

object AnalyticsCalculator {

    private val excludedFromSpend = setOf(
        TransactionStatus.FAILED,
        TransactionStatus.REVERSED,
    )

    fun compute(
        transactions: List<MoneyTransaction>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        now: LocalDate = LocalDate.now(zoneId),
    ): FinancialSummary {
        val thisMonth = YearMonth.from(now)
        val prevMonth = thisMonth.minusMonths(1)

        var currentSpend = 0L
        var previousSpend = 0L
        var currentIncome = 0L
        var pendingCount = 0

        val categoryTotals = mutableMapOf<ExpenseCategory, Pair<Long, Int>>()
        val merchantTotals = mutableMapOf<String, Pair<Long, Int>>()
        val dailySpend = LongArray(now.dayOfMonth)
        val monthTotals = mutableMapOf<YearMonth, Long>()

        val debitMerchantMonths = mutableMapOf<String, MutableList<Pair<YearMonth, Long>>>()

        for (tx in transactions) {
            val localDate = Instant.ofEpochMilli(tx.occurredAtMillis).atZone(zoneId).toLocalDate()
            val ym = YearMonth.from(localDate)

            if (tx.status == TransactionStatus.PENDING || tx.needsReview) {
                pendingCount++
            }

            if (tx.status in excludedFromSpend) continue

            if (tx.direction == TransactionDirection.CREDIT) {
                if (ym == thisMonth && tx.status != TransactionStatus.FAILED) {
                    currentIncome += tx.amountMinor
                }
                continue
            }

            monthTotals[ym] = (monthTotals[ym] ?: 0L) + tx.amountMinor

            if (tx.merchantResolved) {
                val key = tx.merchant.trim()
                debitMerchantMonths.getOrPut(key) { mutableListOf() }.add(ym to tx.amountMinor)
            }

            if (ym == prevMonth) {
                previousSpend += tx.amountMinor
            }

            if (ym == thisMonth) {
                currentSpend += tx.amountMinor
                val catPrev = categoryTotals[tx.category] ?: (0L to 0)
                categoryTotals[tx.category] = (catPrev.first + tx.amountMinor) to (catPrev.second + 1)

                val merchPrev = merchantTotals[tx.merchant] ?: (0L to 0)
                merchantTotals[tx.merchant] = (merchPrev.first + tx.amountMinor) to (merchPrev.second + 1)

                val dayIndex = (localDate.dayOfMonth - 1).coerceIn(0, dailySpend.lastIndex)
                dailySpend[dayIndex] += tx.amountMinor
            }
        }

        val momDelta = if (previousSpend > 0L) {
            ((currentSpend - previousSpend).toDouble() / previousSpend.toDouble()) * 100.0
        } else {
            null
        }

        val categories = categoryTotals.entries
            .sortedByDescending { it.value.first }
            .map { (cat, pair) ->
                CategorySpend(
                    category = cat,
                    amountMinor = pair.first,
                    percentage = if (currentSpend > 0L) (pair.first.toFloat() / currentSpend.toFloat()) * 100f else 0f,
                    count = pair.second,
                )
            }

        // Cumulative spending curve for the hero chart
        val cumulative = mutableListOf<Float>()
        var running = 0L
        for (d in dailySpend) {
            running += d
            cumulative.add(running / 100f)
        }

        val topMerchants = merchantTotals.entries
            .sortedByDescending { it.value.first }
            .take(5)
            .map { (merchant, pair) -> MerchantSpend(merchant, pair.first, pair.second) }

        val recurring = debitMerchantMonths.entries
            .mapNotNull { (merchant, items) ->
                val distinctMonths = items.map { it.first }.distinct().size
                if (distinctMonths >= 2 || items.size >= 3) {
                    val avg = items.map { it.second }.average().toLong()
                    RecurringCandidate(merchant, avg, items.size)
                } else {
                    null
                }
            }
            .sortedByDescending { it.occurrences }
            .take(5)

        val monthlySeries = (5 downTo 0).map { offset ->
            val ym = thisMonth.minusMonths(offset.toLong())
            MonthlyPoint(
                label = ym.month.name.take(3).lowercase(Locale.ROOT)
                    .replaceFirstChar { it.uppercaseChar() },
                amountMinor = monthTotals[ym] ?: 0L,
            )
        }

        return FinancialSummary(
            currentMonthSpendMinor = currentSpend,
            previousMonthSpendMinor = previousSpend,
            monthOverMonthDeltaPercent = momDelta,
            currentMonthIncomeMinor = currentIncome,
            totalAutoDetected = transactions.count { it.isNotificationDerived },
            totalTransactions = transactions.size,
            pendingCount = pendingCount,
            categoryBreakdown = categories,
            dailyTrendPoints = cumulative,
            topMerchants = topMerchants,
            recurringCandidates = recurring,
            monthlySeries = monthlySeries,
        )
    }
}
