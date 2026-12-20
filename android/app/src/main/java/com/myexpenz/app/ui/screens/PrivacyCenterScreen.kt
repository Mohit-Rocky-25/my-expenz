package com.myexpenz.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.myexpenz.app.ui.components.SectionCard
import com.myexpenz.app.ui.state.MainUiState
import com.myexpenz.app.ui.theme.MyExpenzTheme

@Composable
fun PrivacyCenterScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onTogglePaused: (Boolean) -> Unit,
    onExportCsv: () -> Unit,
    onDeleteAllData: () -> Unit,
) {
    val colors = MyExpenzTheme.colors
    var confirmWipe by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                }
                Text("Privacy Center", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            }
        }

        item {
            SectionCard {
                Text("What My Expenz Collects", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                PrivacyItem("Amount & currency", "Used to compute spending totals, budgets, and trends.")
                PrivacyItem("Merchant or recipient", "Used to categorize spending and group recurring payments.")
                PrivacyItem("Timestamp & status", "Used to track monthly periods, refunds, and pending states.")
                PrivacyItem("Payment reference (if present)", "Used solely for duplicate prevention and reconciliation.")
            }
        }

        item {
            SectionCard {
                Text("What Stays on Your Device", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                PrivacyItem("Raw notification text", "Discarded in memory right after parsing. Never stored in the database or logs.")
                PrivacyItem("Unrelated notifications", "Filtered out immediately at the allowlist gate before reading extras.")
                PrivacyItem("Encryption keys", "Database passphrase is randomly generated and wrapped with Android Keystore AES-256-GCM.")
            }
        }

        item {
            SectionCard {
                Text("Synchronization Status", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(
                    text = if (uiState.isBackendConfigured) {
                        "Normalized transaction records sync over HTTPS to your authenticated account."
                    } else {
                        "No remote backend is currently connected. 100% of your records stay inside your encrypted on-device Room/SQLCipher database."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onTogglePaused(!uiState.tracking.isPausedByUser) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                ) {
                    Text(
                        if (uiState.tracking.isPausedByUser) "Resume Tracking" else "Pause Tracking",
                        fontWeight = FontWeight.Bold,
                    )
                }

                OutlinedButton(
                    onClick = onOpenSystemSettings,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Revoke or Manage Notification Access", color = colors.textPrimary)
                }

                OutlinedButton(
                    onClick = onExportCsv,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Export My Transactions (CSV)", color = colors.textPrimary)
                }

                OutlinedButton(
                    onClick = { confirmWipe = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Delete All Local Records", color = colors.error, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Delete all local records?") },
            text = { Text("This clears your encrypted local database and cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmWipe = false
                    onDeleteAllData()
                }) { Text("Delete", color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipe = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PrivacyItem(title: String, detail: String) {
    val colors = MyExpenzTheme.colors
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
    }
}
