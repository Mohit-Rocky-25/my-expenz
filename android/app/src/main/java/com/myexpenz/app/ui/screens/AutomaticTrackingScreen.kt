package com.myexpenz.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.SourceAvailabilityState
import com.myexpenz.app.domain.model.SourceCategory
import com.myexpenz.app.ui.components.SectionCard
import com.myexpenz.app.ui.components.SourceAppBadge
import com.myexpenz.app.ui.components.StatusPill
import com.myexpenz.app.ui.state.MainUiState
import com.myexpenz.app.ui.theme.MyExpenzTheme
import com.myexpenz.app.ui.theme.ThemePreference

/**
 * One-click All Banks & UPI tracking management (03 / CONTROLS).
 * Single Android Notification Access permission unlocks all supported UPI,
 * wallet, and bank apps automatically — per-app switches stay tucked behind
 * an optional collapsible drawer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomaticTrackingScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onTogglePaused: (Boolean) -> Unit,
    onToggleSource: (PaymentSource, Boolean) -> Unit,
    onOpenPrivacyCenter: () -> Unit,
    onCycleTheme: (ThemePreference) -> Unit,
    onSelectCurrency: (String) -> Unit,
    onExportCsv: () -> Unit,
    onDeleteAllData: () -> Unit,
) {
    val colors = MyExpenzTheme.colors
    val tracking = uiState.tracking
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var manageExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                    }
                    Text(
                        text = if (colors.isDark) "Automatic Tracking" else "AUTOMATIC TRACKING",
                        style = if (colors.isDark) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text("03 / CONTROLS", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            }
        }

        // 1. One-Click All Banks & UPI Access Card
        item {
            SectionCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StatusPill(
                        text = when {
                            tracking.isActivelyTracking -> "All Banks & UPI: Active"
                            tracking.isPausedByUser -> "All Banks & UPI: Paused"
                            else -> "Access Needed"
                        },
                        dotColor = if (tracking.isActivelyTracking) colors.activeGreen else colors.warning,
                        containerColor = if (tracking.isActivelyTracking) colors.activeGreenBg else colors.warning.copy(alpha = 0.14f),
                        contentColor = if (tracking.isActivelyTracking) colors.activeGreen else colors.warning,
                    )
                    Switch(
                        checked = tracking.isActivelyTracking,
                        onCheckedChange = { wantActive ->
                            if (!tracking.isSystemAccessGranted && wantActive) {
                                onOpenSystemSettings()
                            } else {
                                onTogglePaused(!wantActive)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accent,
                        ),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = if (tracking.isActivelyTracking) {
                        "One permission covers every bank & UPI app"
                    } else {
                        "Enable all banks & UPI in one click"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Android uses a single Notification Access switch — no separate permission per bank. Once enabled, all supported UPI, wallet, and banking alerts are detected automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (!tracking.isSystemAccessGranted) {
                    Button(
                        onClick = onOpenSystemSettings,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                        ),
                    ) {
                        Text("Enable All Banks & UPI (1 Click)", fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = { onTogglePaused(!tracking.isPausedByUser) },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (colors.isDark) colors.accent.copy(alpha = 0.5f) else colors.error.copy(alpha = 0.55f),
                        ),
                    ) {
                        Text(
                            text = if (tracking.isPausedByUser) "Resume All Automatic Tracking" else "Pause All Automatic Tracking",
                            color = if (colors.isDark) colors.accent else colors.error,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // 2. Auto-Covered Directory (Grouped chips, zero switch clutter)
        item {
            SectionCard(contentPadding = 16.dp) {
                Text(
                    text = "${tracking.activeSourceCount} payment & bank apps auto-covered",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Text(
                    text = "Enabled automatically — zero manual selection needed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )

                listOf(
                    SourceCategory.UPI_APP,
                    SourceCategory.BANK_APP,
                    SourceCategory.MESSAGING_PAY,
                ).forEach { group ->
                    val groupSources = tracking.sources.filter { it.source.category == group }
                    if (groupSources.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = group.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            groupSources.forEach { status ->
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (status.enabledByUser) colors.surfaceElevated else colors.surfaceSubtle,
                                    border = BorderStroke(1.dp, colors.border),
                                ) {
                                    Text(
                                        text = if (status.detectedCount > 0) {
                                            "${status.source.displayName} · ${status.detectedCount}"
                                        } else {
                                            status.source.displayName
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (status.enabledByUser) colors.textPrimary else colors.textMuted,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Optional collapsible drawer to exclude apps or opt into WhatsApp Pay
        item {
            SectionCard(contentPadding = 6.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { manageExpanded = !manageExpanded }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Manage or Exclude Apps", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(
                            "Optional — open only to exclude an app or opt into WhatsApp Pay.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                        )
                    }
                    Icon(
                        imageVector = if (manageExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = colors.textMuted,
                    )
                }

                if (manageExpanded) {
                    HorizontalDivider(thickness = 1.dp, color = colors.borderSoft)
                    tracking.sources.forEachIndexed { index, status ->
                        val subLabel = when (status.availability) {
                            SourceAvailabilityState.ENABLED -> "Active · ${status.detectedCount} detected"
                            SourceAvailabilityState.NOT_DETECTED_YET -> "Auto · Not detected yet"
                            SourceAvailabilityState.PERMISSION_UNAVAILABLE -> "Awaiting OS access"
                            SourceAvailabilityState.TEMPORARILY_UNAVAILABLE -> "Paused"
                            SourceAvailabilityState.AVAILABLE -> if (status.source.requiresStrictPaymentGuard) "Opt-in only" else "Excluded"
                            SourceAvailabilityState.UNSUPPORTED -> "Unsupported"
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SourceAppBadge(source = status.source)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(status.source.displayName, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(subLabel, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                            }
                            Switch(
                                checked = status.enabledByUser,
                                onCheckedChange = { enabled -> onToggleSource(status.source, enabled) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.onAccent,
                                    checkedTrackColor = colors.accent,
                                ),
                            )
                        }
                        if (index < tracking.sources.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                thickness = 1.dp,
                                color = colors.borderSoft,
                            )
                        }
                    }
                }
            }
        }

        // 4. Privacy & Protection
        item {
            SectionCard(
                modifier = Modifier.clickable(onClick = onOpenPrivacyCenter),
                contentPadding = 14.dp,
            ) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp).padding(top = 2.dp),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (colors.isDark) "On-Device Privacy Shield" else "ON-DEVICE PRIVACY SHIELD",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "Processed strictly on your phone. OTPs, PINs, promos, and unrelated chats are discarded immediately.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted)
                }
            }
        }

        // 5. Appearance (INR-only)
        item {
            SectionCard(contentPadding = 14.dp) {
                Text("Appearance", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePreference.entries.forEach { pref ->
                        FilterChip(
                            selected = uiState.preferences.themePreference == pref,
                            onClick = { onCycleTheme(pref) },
                            label = { Text(pref.name.lowercase().replaceFirstChar { it.uppercaseChar() }) },
                        )
                    }
                }
            }
        }

        // 6. Export & Delete
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onExportCsv) {
                    Text("Export CSV", color = colors.textSecondary)
                }
                Text("·", color = colors.textMuted)
                Spacer(modifier = Modifier.width(2.dp))
                TextButton(onClick = { showDeleteConfirm = true }) {
                    Text("Delete Local Data", color = colors.error)
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete all local data?") },
            text = {
                Text("This permanently clears all transactions, budgets, and pending sync entries from your encrypted device database.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteAllData()
                }) { Text("Delete Everything", color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}
