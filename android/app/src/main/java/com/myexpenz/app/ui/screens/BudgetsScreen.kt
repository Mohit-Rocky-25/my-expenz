package com.myexpenz.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.myexpenz.app.domain.model.BudgetProgress
import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.ui.components.EmptyStateCard
import com.myexpenz.app.ui.components.MoneyFormat
import com.myexpenz.app.ui.components.SectionCard
import com.myexpenz.app.ui.theme.MyExpenzTheme
import kotlin.math.roundToInt

@Composable
fun BudgetsScreen(
    budgets: List<BudgetProgress>,
    currency: String,
    onSaveBudget: (ExpenseCategory?, Long) -> Unit,
    onDeleteBudget: (String) -> Unit,
) {
    val colors = MyExpenzTheme.colors
    var showEditor by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Budgets", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                    Text("Monthly limits & category guardrails", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                }
                Button(
                    onClick = { showEditor = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("Add", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (budgets.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    title = "No budgets configured",
                    body = "Set an overall monthly limit or category caps to monitor spending against your own targets.",
                    action = {
                        Button(
                            onClick = { showEditor = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        ) {
                            Text("Create First Budget", fontWeight = FontWeight.Bold)
                        }
                    },
                )
            }
        } else {
            items(budgets, key = { it.rule.id }) { progress ->
                val barColor = when {
                    progress.isExceeded -> colors.error
                    progress.isWarning -> colors.warning
                    else -> colors.activeGreen
                }
                val title = progress.rule.category?.displayName ?: "Overall Monthly Budget"
                val pct = (progress.ratio * 100f).roundToInt()

                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text(
                                "${MoneyFormat.format(progress.spentMinor, currency, showDecimals = false)} of ${MoneyFormat.format(progress.rule.limitMinor, currency, showDecimals = false)} ($pct%)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                        IconButton(onClick = { onDeleteBudget(progress.rule.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete budget", tint = colors.textMuted)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.surfaceElevated)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.ratio.coerceIn(0.02f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(barColor)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = if (progress.isExceeded) {
                            "${MoneyFormat.format(-progress.remainingMinor, currency, showDecimals = false)} over limit"
                        } else {
                            "${MoneyFormat.format(progress.remainingMinor, currency, showDecimals = false)} remaining"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = barColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (showEditor) {
        var selectedCategory by remember { mutableStateOf<ExpenseCategory?>(null) }
        var amountInput by remember { mutableStateOf("") }
        val parsed = amountInput.trim().toDoubleOrNull()
        val isValid = parsed != null && parsed > 0.0

        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text("Set Monthly Budget") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Scope", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("Overall") },
                        )
                        ExpenseCategory.entries.filter {
                            it != ExpenseCategory.INCOME && it != ExpenseCategory.REFUND
                        }.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.displayName.substringBefore(" &")) },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        label = { Text("Monthly limit ($currency)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = isValid,
                    onClick = {
                        val minor = ((parsed ?: 0.0) * 100.0).roundToInt().toLong()
                        onSaveBudget(selectedCategory, minor)
                        showEditor = false
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) { Text("Cancel") }
            },
        )
    }
}
