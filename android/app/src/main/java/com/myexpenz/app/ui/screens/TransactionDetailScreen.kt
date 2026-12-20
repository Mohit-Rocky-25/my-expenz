package com.myexpenz.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.domain.model.MoneyTransaction
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus
import com.myexpenz.app.ui.components.MoneyFormat
import com.myexpenz.app.ui.components.SectionCard
import com.myexpenz.app.ui.components.TransactionStatusBadge
import com.myexpenz.app.ui.theme.MyExpenzTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionDetailScreen(
    transaction: MoneyTransaction?,
    onBack: () -> Unit,
    onUpdateCategory: (String, ExpenseCategory) -> Unit,
    onDelete: (String) -> Unit,
) {
    val colors = MyExpenzTheme.colors
    var confirmDelete by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
            }
            Text(
                text = "Transaction Details",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
        }

        if (transaction == null) {
            SectionCard {
                Text("Transaction not found or was deleted.", color = colors.textSecondary)
            }
            return
        }

        val isCredit = transaction.direction == TransactionDirection.CREDIT
        SectionCard(contentPadding = 20.dp) {
            TransactionStatusBadge(status = transaction.status)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "${if (isCredit) "+" else ""}${MoneyFormat.format(transaction.amountMinor, transaction.currency)}",
                style = MaterialTheme.typography.displayLarge,
                color = if (isCredit) colors.activeGreen else colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = transaction.merchant,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
            Text(
                text = MoneyFormat.formatShortDate(transaction.occurredAtMillis),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
            if (transaction.status != TransactionStatus.BANK_CONFIRMED && transaction.isNotificationDerived) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "This record was extracted from a payment notification on your device. It is not yet confirmed against a bank statement.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.warning,
                )
            }
        }

        SectionCard {
            DetailRow("Source App", transaction.sourceAppName)
            DetailDivider()
            DetailRow("Direction", if (isCredit) "Credit (Incoming)" else "Debit (Outgoing)")
            DetailDivider()
            DetailRow("Provenance", transaction.provenance.name.replace('_', ' '))
            DetailDivider()
            DetailRow("Reference ID", transaction.transactionRef ?: "Not provided in notification")
            DetailDivider()
            DetailRow("Parser Confidence", "${(transaction.parserConfidence * 100).roundToInt()}%")
            DetailDivider()
            DetailRow("Sync Status", transaction.syncState.name.replace('_', ' '))
        }

        SectionCard {
            Text(
                text = "Category",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ExpenseCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = transaction.category == cat,
                        onClick = { onUpdateCategory(transaction.id, cat) },
                        label = { Text(cat.displayName) },
                    )
                }
            }
        }

        OutlinedButton(
            onClick = { confirmDelete = true },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.error)
            Spacer(modifier = Modifier.padding(horizontal = 4.dp))
            Text("Delete transaction", color = colors.error, fontWeight = FontWeight.SemiBold)
        }
    }

    if (confirmDelete && transaction != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete transaction?") },
            text = { Text("This removes \"${transaction.merchant}\" from your local encrypted database.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete(transaction.id)
                }) {
                    Text("Delete", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val colors = MyExpenzTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DetailDivider() {
    HorizontalDivider(thickness = 1.dp, color = MyExpenzTheme.colors.borderSoft)
}
