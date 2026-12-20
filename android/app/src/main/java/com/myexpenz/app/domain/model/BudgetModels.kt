package com.myexpenz.app.domain.model

data class BudgetRule(
    val id: String,
    val category: ExpenseCategory?, // null means overall monthly budget
    val limitMinor: Long,
    val monthKey: String, // e.g., "2026-12"
    val updatedAtMillis: Long,
)

data class BudgetProgress(
    val rule: BudgetRule,
    val spentMinor: Long,
) {
    val remainingMinor: Long
        get() = rule.limitMinor - spentMinor

    val ratio: Float
        get() = if (rule.limitMinor <= 0L) 0f else (spentMinor.toFloat() / rule.limitMinor.toFloat())

    val isWarning: Boolean
        get() = ratio >= 0.8f && spentMinor <= rule.limitMinor

    val isExceeded: Boolean
        get() = spentMinor > rule.limitMinor
}
