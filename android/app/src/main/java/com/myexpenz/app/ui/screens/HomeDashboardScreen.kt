package com.myexpenz.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myexpenz.app.domain.model.MoneyTransaction
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.ui.components.BrandLogoMark
import com.myexpenz.app.ui.components.CategoryIconTile
import com.myexpenz.app.ui.components.CategoryMiniProgressCard
import com.myexpenz.app.ui.components.EmptyStateCard
import com.myexpenz.app.ui.components.MoneyFormat
import com.myexpenz.app.ui.components.SectionCard
import com.myexpenz.app.ui.components.SourceChip
import com.myexpenz.app.ui.components.SpendingTrendChart
import com.myexpenz.app.ui.components.StackedCategoryBreakdown
import com.myexpenz.app.ui.components.StatusPill
import com.myexpenz.app.ui.state.MainUiState
import com.myexpenz.app.ui.theme.MyExpenzTheme
import java.util.Locale

@Composable
fun HomeDashboardScreen(
    uiState: MainUiState,
    onOpenTracking: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    onOpenOnboarding: () -> Unit,
) {
    val colors = MyExpenzTheme.colors
    val summary = uiState.summary
    val tracking = uiState.tracking
    val currency = uiState.preferences.currency
    val recent = uiState.transactions.take(6)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Top Header Bar (matches both Dark & Light reference screenshots)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BrandLogoMark(size = 22.dp)
                    Text(
                        text = if (colors.isDark) "My Expenz" else "myExpenz",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }

                val pillText = when {
                    tracking.isActivelyTracking -> "Auto-Tracking · ${tracking.activeSourceCount} Apps"
                    tracking.isPausedByUser -> "Tracking Paused"
                    else -> "Access Off"
                }
                StatusPill(
                    text = pillText,
                    dotColor = if (tracking.isActivelyTracking) colors.activeGreen else colors.warning,
                    containerColor = if (tracking.isActivelyTracking) colors.activeGreenBg else colors.warning.copy(alpha = 0.14f),
                    contentColor = if (tracking.isActivelyTracking) colors.activeGreen else colors.warning,
                    modifier = Modifier.clickable(onClick = onOpenTracking),
                )
            }
        }

        // Hero Monthly Spending Card (exact visual hierarchy of both references)
        item {
            SectionCard(contentPadding = 18.dp) {
                Text(
                    text = if (colors.isDark) "SPENT THIS MONTH" else "MONTHLY SPENDING",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = MoneyFormat.format(summary.currentMonthSpendMinor, currency, showDecimals = false),
                    style = MaterialTheme.typography.displayLarge,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(6.dp))

                val delta = summary.monthOverMonthDeltaPercent
                if (delta != null) {
                    val sign = if (delta >= 0) "+" else ""
                    val deltaColor = if (delta > 0) colors.warning else colors.activeGreen
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceElevated)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = String.format(Locale.ROOT, "%s%.1f%%", sign, delta),
                            style = MaterialTheme.typography.labelSmall,
                            color = deltaColor,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "vs last month",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                    }
                } else {
                    Text(
                        text = if (summary.totalTransactions == 0) {
                            "No detected expenses yet this month"
                        } else {
                            "First month of tracking — baseline building"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                SpendingTrendChart(points = summary.dailyTrendPoints)

                // Light theme embeds stacked segmented category bar inside the hero card
                if (!colors.isDark && summary.categoryBreakdown.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    StackedCategoryBreakdown(categories = summary.categoryBreakdown)
                }
            }
        }

        // Light theme 2-col metric strip | Dark theme Auto-Tracking status banner
        item {
            if (colors.isDark) {
                SectionCard(
                    modifier = Modifier.clickable(onClick = onOpenTracking),
                    contentPadding = 14.dp,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (tracking.isActivelyTracking) colors.activeGreenBg else colors.warning.copy(alpha = 0.14f)
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (tracking.isActivelyTracking) Icons.Rounded.Radar else Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = if (tracking.isActivelyTracking) colors.activeGreen else colors.warning,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    tracking.isActivelyTracking -> "Auto-Tracking Active"
                                    tracking.isPausedByUser -> "Auto-Tracking Paused"
                                    else -> "Notification Access Needed"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = when {
                                    tracking.isActivelyTracking -> {
                                        val last = tracking.lastDetectedAtMillis?.let {
                                            " · Last: ${MoneyFormat.formatRelativeOrDate(it)}"
                                        }.orEmpty()
                                        "Monitoring ${tracking.activeSourceCount} payment apps$last"
                                    }
                                    tracking.isPausedByUser -> "Tap to resume automatic expense detection"
                                    else -> "Enable Android notification access to auto-detect"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.textMuted,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SectionCard(modifier = Modifier.weight(1f), contentPadding = 12.dp) {
                        Text(
                            text = "Auto-Detected",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                        Text(
                            text = summary.totalAutoDetected.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    SectionCard(modifier = Modifier.weight(1f), contentPadding = 12.dp) {
                        Text(
                            text = "Processing",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                        Text(
                            text = "On-Device",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.activeGreen,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // Dark theme top category mini-cards
        if (colors.isDark && summary.categoryBreakdown.isNotEmpty()) {
            item {
                val top3 = summary.categoryBreakdown.take(3)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    top3.forEachIndexed { idx, cat ->
                        CategoryMiniProgressCard(
                            category = cat,
                            currency = currency,
                            barColor = colors.categoryPalette[idx % colors.categoryPalette.size],
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Quick actions strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickActionPill(
                    label = "Insights",
                    onClick = onOpenInsights,
                    modifier = Modifier.weight(1f),
                )
                QuickActionPill(
                    label = "Tracking",
                    onClick = onOpenTracking,
                    modifier = Modifier.weight(1f),
                )
                QuickActionPill(
                    label = "Privacy",
                    icon = Icons.Rounded.Shield,
                    onClick = onOpenPrivacy,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Recent Transactions section header
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = if (colors.isDark) "Recent Transactions" else "RECENT TRANSACTIONS",
                        style = if (colors.isDark) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = if (summary.pendingCount > 0) {
                            "${summary.pendingCount} pending or needs review"
                        } else {
                            "Auto-detected via supported notifications"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                    )
                }
                if (recent.isNotEmpty()) {
                    TextButton(onClick = onOpenTransactions) {
                        Text("View all", color = colors.accent)
                    }
                }
            }
        }

        if (recent.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = if (tracking.isSystemAccessGranted) Icons.Rounded.Radar else Icons.Rounded.NotificationsActive,
                    title = if (tracking.isSystemAccessGranted) {
                        "Listening for payment notifications"
                    } else {
                        "Turn on automatic expense detection"
                    },
                    body = if (tracking.isSystemAccessGranted) {
                        "No transactions have been detected yet. Once a supported payment app posts a payment notification, it will appear here automatically."
                    } else {
                        "Grant Android notification access so My Expenz can organize supported UPI payments locally on your device — with zero manual entry."
                    },
                    action = if (!tracking.isSystemAccessGranted) {
                        {
                            Button(
                                onClick = onOpenOnboarding,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent,
                                ),
                            ) {
                                Text("Set Up Automatic Tracking", fontWeight = FontWeight.Bold)
                            }
                        }
                    } else null,
                )
            }
        } else {
            item {
                SectionCard(contentPadding = 4.dp) {
                    recent.forEachIndexed { index, tx ->
                        TransactionRowItem(
                            transaction = tx,
                            currency = currency,
                            onClick = { onOpenTransaction(tx.id) },
                        )
                        if (index < recent.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                thickness = 1.dp,
                                color = colors.borderSoft,
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(6.dp)) }
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val colors = MyExpenzTheme.colors
    SectionCard(
        modifier = modifier.clickable(onClick = onClick),
        contentPadding = 10.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun TransactionRowItem(
    transaction: MoneyTransaction,
    currency: String,
    onClick: () -> Unit,
) {
    val colors = MyExpenzTheme.colors
    val isCredit = transaction.direction == TransactionDirection.CREDIT
    val amountPrefix = if (isCredit) "+" else ""
    val amountColor = if (isCredit) colors.activeGreen else colors.textPrimary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryIconTile(
            category = transaction.category,
            tint = if (isCredit) colors.activeGreen else colors.textPrimary,
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = transaction.merchant,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${MoneyFormat.formatRelativeOrDate(transaction.occurredAtMillis)} · ${transaction.sourceAppName}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "$amountPrefix${MoneyFormat.format(transaction.amountMinor, transaction.currency.ifBlank { currency })}",
                style = MaterialTheme.typography.titleMedium,
                color = amountColor,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(3.dp))
            SourceChip(name = if (colors.isDark) transaction.sourceAppName else transaction.category.displayName.substringBefore(" &"))
        }
    }
}
