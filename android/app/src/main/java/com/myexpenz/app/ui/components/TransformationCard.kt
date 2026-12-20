package com.myexpenz.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.ui.theme.MyExpenzTheme

/**
 * Onboarding illustration showing how a supported payment notification
 * transforms into an organized expense record on-device.
 * Clearly tagged as an illustrative preview — never stored as user data.
 */
@Composable
fun NotificationTransformIllustration(modifier: Modifier = Modifier) {
    val colors = MyExpenzTheme.colors
    val source = if (colors.isDark) PaymentSource.GOOGLE_PAY else PaymentSource.PHONEPE

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Simulated incoming notification banner (illustration only)
        SectionCard(
            backgroundColor = colors.surfaceElevated,
            borderColor = colors.border,
            contentPadding = 12.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SourceAppBadge(source = source)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "[${source.displayName}]",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Paid ₹1,240 to Example Coffee Shop",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // Curved connector arrow matching the dark/light reference artwork
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
        ) {
            val midX = size.width / 2f
            val path = Path().apply {
                moveTo(midX, 0f)
                cubicTo(midX, size.height * 0.55f, midX, size.height * 0.45f, midX, size.height - 6f)
            }
            val effect = if (!colors.isDark) {
                PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            } else null

            drawPath(
                path = path,
                color = colors.accent,
                style = Stroke(width = 4f, cap = StrokeCap.Round, pathEffect = effect),
            )
            drawCircle(color = colors.accent, radius = 5f, center = Offset(midX, size.height - 6f))
        }

        // Organized expense record card (illustration only)
        SectionCard(
            backgroundColor = colors.surface,
            borderColor = colors.accent.copy(alpha = 0.45f),
            contentPadding = 14.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.activeGreenBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restaurant,
                        contentDescription = null,
                        tint = colors.activeGreen,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Food & Dining",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Example Coffee Shop",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Auto-Detected · Illustration",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.activeGreen,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "₹1,240.00",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colors.activeGreen,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(1.dp))
    }
}
