package com.myexpenz.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.myexpenz.app.domain.model.PermissionState
import com.myexpenz.app.domain.model.TrackingSnapshot
import com.myexpenz.app.ui.components.BrandLogoMark
import com.myexpenz.app.ui.components.NotificationTransformIllustration
import com.myexpenz.app.ui.components.SectionCard
import com.myexpenz.app.ui.components.StatusPill
import com.myexpenz.app.ui.theme.MyExpenzTheme

@Composable
fun OnboardingScreen(
    tracking: TrackingSnapshot,
    onShown: () -> Unit,
    onEnableTracking: () -> Unit,
    onContinue: () -> Unit,
) {
    val colors = MyExpenzTheme.colors

    LaunchedEffect(Unit) {
        onShown()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Brand Header (mirrors both reference screenshots)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BrandLogoMark(size = 24.dp)
                Text(
                    text = if (colors.isDark) "My Expenz" else "myExpenz",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = "01 / ONBOARDING",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Headline matching the exact copy & emphasis
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = colors.textPrimary)) {
                    append("Let your money\n")
                }
                withStyle(SpanStyle(color = if (colors.isDark) colors.accent else colors.textPrimary)) {
                    append("organize itself.")
                }
            },
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "My Expenz automatically detects supported payment notifications and turns them into organized expense records. No more manually recording every purchase.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(20.dp))

        NotificationTransformIllustration()

        Spacer(modifier = Modifier.height(14.dp))

        StatusPill(
            text = "On-Device Parsing · No SMS or OTPs",
            dotColor = colors.activeGreen,
            containerColor = colors.activeGreenBg,
            contentColor = colors.activeGreen,
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Honest, accurate disclosure card
        SectionCard(contentPadding = 16.dp) {
            Text(
                text = "What My Expenz Uses",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            DisclosureItem(true, "Supported payment-app notifications only")
            DisclosureItem(true, "Amount, currency, merchant or recipient (when available)")
            DisclosureItem(true, "Transaction date, time, status & reference (when available)")

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "What My Expenz Does Not Do",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            DisclosureItem(false, "Never asks for UPI PIN, banking password, or OTPs")
            DisclosureItem(false, "Never initiates payments or accesses your bank directly")
            DisclosureItem(false, "Does not use Accessibility Services or read SMS messages")
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Required transparent Android permission explanation
        SectionCard(
            backgroundColor = colors.surfaceSubtle,
            borderColor = colors.border,
            contentPadding = 14.dp,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp).padding(top = 2.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Your privacy matters",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Android requires notification access for automatic expense detection. Although Android grants the notification listener broad technical access, My Expenz is designed to process only notifications from its supported payment applications. Unrelated notifications are filtered locally, discarded immediately, and are never stored or uploaded.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = "Your payment notifications are processed on your device. My Expenz extracts only relevant transaction fields instead of uploading full notification messages.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Genuine OS permission status feedback
        if (tracking.isSystemAccessGranted) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = colors.activeGreenBg,
                border = BorderStroke(1.dp, colors.activeGreen.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.activeGreen)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Notification Access Granted",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.activeGreen,
                        )
                        Text(
                            text = "Automatic detection is ready for your enabled payment apps.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
            ) {
                Text("Go to Dashboard", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        } else {
            if (tracking.permissionState == PermissionState.DENIED_OR_NOT_ENABLED ||
                tracking.permissionState == PermissionState.REVOKED
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.warning.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.35f)),
                ) {
                    Text(
                        text = "Notification access is not enabled yet. You can enable it in Android Settings or continue without automatic tracking.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.warning,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Button(
                onClick = onEnableTracking,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
            ) {
                Text(
                    text = "Enable Automatic Tracking",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            TextButton(onClick = onContinue) {
                Text(
                    text = "Maybe Later",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun DisclosureItem(positive: Boolean, text: String) {
    val colors = MyExpenzTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(if (positive) colors.activeGreenBg else colors.errorBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (positive) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                tint = if (positive) colors.activeGreen else colors.error,
                modifier = Modifier.size(12.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
    }
}
