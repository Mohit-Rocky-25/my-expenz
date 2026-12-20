package com.myexpenz.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myexpenz.app.domain.model.MoneyTransaction
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus
import com.myexpenz.app.ui.components.EmptyStateCard
import com.myexpenz.app.ui.components.SectionCard
import com.myexpenz.app.ui.theme.MyExpenzTheme

private enum class TxFilterMode(val label: String) {
    ALL("All"),
    DEBIT("Debits"),
    CREDIT("Credits"),
    PENDING("Pending / Review"),
}

@Composable
fun TransactionsScreen(
    transactions: List<MoneyTransaction>,
    currency: String,
    onOpenTransaction: (String) -> Unit,
) {
    val colors = MyExpenzTheme.colors
    var query by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(TxFilterMode.ALL) }
    var selectedSource by remember { mutableStateOf<PaymentSource?>(null) }

    val filtered = remember(transactions, query, mode, selectedSource) {
        val q = query.trim().lowercase()
        transactions.filter { tx ->
            val matchMode = when (mode) {
                TxFilterMode.ALL -> true
                TxFilterMode.DEBIT -> tx.direction == TransactionDirection.DEBIT
                TxFilterMode.CREDIT -> tx.direction == TransactionDirection.CREDIT
                TxFilterMode.PENDING -> tx.status == TransactionStatus.PENDING ||
                    tx.status == TransactionStatus.UNVERIFIED || tx.needsReview
            }
            val matchSource = selectedSource == null || tx.source == selectedSource
            val matchQuery = q.isEmpty() ||
                tx.merchant.lowercase().contains(q) ||
                tx.category.displayName.lowercase().contains(q) ||
                tx.sourceAppName.lowercase().contains(q) ||
                tx.transactionRef.orEmpty().lowercase().contains(q)
            matchMode && matchSource && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Transactions",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
            )
            Text(
                text = "${filtered.size} of ${transactions.size} entries shown",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search merchant, category, or ref...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                ),
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TxFilterMode.entries.forEach { item ->
                        FilterChip(
                            selected = mode == item,
                            onClick = { mode = item },
                            label = { Text(item.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentMuted,
                                selectedLabelColor = colors.accent,
                            ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedSource == null,
                        onClick = { selectedSource = null },
                        label = { Text("All apps") },
                    )
                    PaymentSource.entries.forEach { src ->
                        FilterChip(
                            selected = selectedSource == src,
                            onClick = { selectedSource = if (selectedSource == src) null else src },
                            label = { Text(src.displayName) },
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.ReceiptLong,
                    title = if (transactions.isEmpty()) "No transactions yet" else "No matching transactions",
                    body = if (transactions.isEmpty()) {
                        "Detected payment notifications will appear here automatically."
                    } else {
                        "Try clearing your search or switching active filters."
                    },
                )
            }
        } else {
            item {
                SectionCard(contentPadding = 4.dp) {
                    filtered.forEachIndexed { index, tx ->
                        TransactionRowItem(
                            transaction = tx,
                            currency = currency,
                            onClick = { onOpenTransaction(tx.id) },
                        )
                        if (index < filtered.lastIndex) {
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
