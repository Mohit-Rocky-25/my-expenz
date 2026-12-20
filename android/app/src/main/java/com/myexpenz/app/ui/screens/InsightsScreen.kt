package com.myexpenz.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myexpenz.app.domain.util.FinancialSummary
import com.myexpenz.app.ui.components.EmptyStateCard
import com.myexpenz.app.ui.components.MoneyFormat
import com.myexpenz.app.ui.components.MonthlyBarChart
import com.myexpenz.app.ui.components.SectionCard
import com.myexpenz.app.ui.theme.MyExpenzTheme
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(
    summary: FinancialSummary,
    currency: String,
) {
    val colors = MyExpenzTheme.colors

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = "Insights",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
            )
            Text(
                text = "Calculated locally from your detected transactions",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        }

        if (summary.totalTransactions == 0) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.BarChart,
                    title = "Insights unlock automatically",
                    body = "Once payment notifications are detected, monthly trends, category breakdowns, top merchants, and recurring payments will appear here.",
                )
            }
            return@LazyColumn
        }

        // Income vs Expense overview
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionCard(modifier = Modifier.weight(1f), contentPadding = 14.dp) {
                    Text("THIS MONTH SPEND", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        MoneyFormat.format(summary.currentMonthSpendMinor, currency, showDecimals = false),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                SectionCard(modifier = Modifier.weight(1f), contentPadding = 14.dp) {
                    Text("THIS MONTH INCOME", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        MoneyFormat.format(summary.currentMonthIncomeMinor, currency, showDecimals = false),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.activeGreen,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // 6-month trend chart
        item {
            SectionCard {
                Text("6-Month Spending Pattern", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(12.dp))
                MonthlyBarChart(series = summary.monthlySeries, currency = currency)
            }
        }

        // Category Breakdown
        if (summary.categoryBreakdown.isNotEmpty()) {
            item {
                SectionCard {
                    Text("Category Breakdown", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        summary.categoryBreakdown.forEachIndexed { idx, item ->
                            val barColor = colors.categoryPalette[idx % colors.categoryPalette.size]
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(item.category.displayName, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                    Text(
                                        "${MoneyFormat.format(item.amountMinor, currency, showDecimals = false)} (${item.percentage.roundToInt()}%)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.surfaceElevated)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((item.percentage / 100f).coerceIn(0.03f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(barColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top Merchants
        if (summary.topMerchants.isNotEmpty()) {
            item {
                SectionCard {
                    Text("Top Merchants", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        summary.topMerchants.forEach { m ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.merchant, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                                    Text("${m.count} transactions", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                }
                                Text(
                                    MoneyFormat.format(m.amountMinor, currency, showDecimals = false),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recurring Expenses
        if (summary.recurringCandidates.isNotEmpty()) {
            item {
                SectionCard {
                    Text("Potential Recurring Expenses", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        summary.recurringCandidates.forEach { r ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(r.merchant, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                                    Text("Seen ${r.occurrences} times", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                }
                                Text(
                                    "~${MoneyFormat.format(r.averageAmountMinor, currency, showDecimals = false)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.accent,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
