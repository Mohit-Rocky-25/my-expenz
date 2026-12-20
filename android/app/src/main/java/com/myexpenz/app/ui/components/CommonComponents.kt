package com.myexpenz.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.TransactionStatus
import com.myexpenz.app.ui.theme.MyExpenzTheme
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

object MoneyFormat {
    private val inrLocale = Locale("en", "IN")

    fun format(amountMinor: Long, currency: String = "INR", showDecimals: Boolean = true): String {
        return try {
            val nf = NumberFormat.getCurrencyInstance(inrLocale)
            nf.currency = Currency.getInstance("INR")
            nf.minimumFractionDigits = if (showDecimals) 2 else 0
            nf.maximumFractionDigits = if (showDecimals) 2 else 0
            nf.format(amountMinor / 100.0)
        } catch (_: Exception) {
            "₹${String.format(Locale.ROOT, "%.2f", amountMinor / 100.0)}"
        }
    }

    fun formatShortDate(millis: Long): String {
        val dt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        return dt.format(DateTimeFormatter.ofPattern("d MMM, h:mm a"))
    }

    fun formatRelativeOrDate(millis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMin = (nowMillis - millis) / 60_000L
        return when {
            diffMin < 1L -> "Just now"
            diffMin < 60L -> "${diffMin}m ago"
            diffMin < 24L * 60L -> "${diffMin / 60L}h ago"
            diffMin < 48L * 60L -> "Yesterday"
            else -> Instant.ofEpochMilli(millis)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("d MMM"))
        }
    }
}

@Composable
fun BrandLogoMark(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val accent = MyExpenzTheme.colors.accent
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(0f, h * 0.62f)
            lineTo(w * 0.25f, h * 0.62f)
            lineTo(w * 0.40f, h * 0.22f)
            lineTo(w * 0.58f, h * 0.80f)
            lineTo(w * 0.74f, h * 0.42f)
            lineTo(w * 0.85f, h * 0.56f)
            lineTo(w, h * 0.56f)
        }
        drawPath(
            path = path,
            color = accent,
            style = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = MyExpenzTheme.colors.surface,
    borderColor: Color = MyExpenzTheme.colors.border,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    dotColor: Color,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(containerColor)
            .border(1.dp, dotColor.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun SourceAppBadge(source: PaymentSource?, modifier: Modifier = Modifier) {
    val (bg, fg, label) = when (source) {
        PaymentSource.GOOGLE_PAY -> Triple(Color(0xFF1E3A5F), Color(0xFF93C5FD), "GP")
        PaymentSource.PHONEPE -> Triple(Color(0xFF3B1E66), Color(0xFFD8B4FE), "PP")
        PaymentSource.PAYTM -> Triple(Color(0xFF0C4A6E), Color(0xFF7DD3FC), "PM")
        PaymentSource.CRED -> Triple(Color(0xFF1F2937), Color(0xFFF3F4F6), "CR")
        PaymentSource.BHIM -> Triple(Color(0xFF164E63), Color(0xFF67E8F9), "BH")
        PaymentSource.AMAZON_PAY -> Triple(Color(0xFF451A03), Color(0xFFFDBA74), "AZ")
        PaymentSource.MOBIKWIK -> Triple(Color(0xFF1E3A8A), Color(0xFF93C5FD), "MK")
        PaymentSource.FREECHARGE -> Triple(Color(0xFF7C2D12), Color(0xFFFED7AA), "FC")
        PaymentSource.AIRTEL_THANKS -> Triple(Color(0xFF7F1D1D), Color(0xFFFCA5A5), "AT")
        PaymentSource.HDFC_BANK -> Triple(Color(0xFF172554), Color(0xFF93C5FD), "HD")
        PaymentSource.ICICI_IMOBILE -> Triple(Color(0xFF7C2D12), Color(0xFFFDBA74), "IC")
        PaymentSource.SBI_YONO -> Triple(Color(0xFF0C4A6E), Color(0xFFBAE6FD), "SB")
        PaymentSource.AXIS_MOBILE -> Triple(Color(0xFF581C3E), Color(0xFFF5D0FE), "AX")
        PaymentSource.KOTAK_BANK -> Triple(Color(0xFF7F1D1D), Color(0xFFFECACA), "KT")
        PaymentSource.WHATSAPP_PAY -> Triple(Color(0xFF14532D), Color(0xFF86EFAC), "WA")
        null -> Triple(MyExpenzTheme.colors.surfaceElevated, MyExpenzTheme.colors.textSecondary, "ME")
    }
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
        )
    }
}

@Composable
fun SourceChip(name: String, modifier: Modifier = Modifier) {
    val colors = MyExpenzTheme.colors
    Text(
        text = name,
        style = MaterialTheme.typography.labelSmall,
        color = if (colors.isDark) colors.accent else colors.textSecondary,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (colors.isDark) colors.accentMuted else colors.surfaceElevated)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun TransactionStatusBadge(status: TransactionStatus) {
    val colors = MyExpenzTheme.colors
    val (label, tint, bg) = when (status) {
        TransactionStatus.BANK_CONFIRMED -> Triple("Bank Confirmed", colors.success, colors.activeGreenBg)
        TransactionStatus.NOTIFICATION_SUCCESS -> Triple("Auto-Detected", colors.activeGreen, colors.activeGreenBg)
        TransactionStatus.DETECTED -> Triple("Detected", colors.accent, colors.accentMuted)
        TransactionStatus.PENDING -> Triple("Pending", colors.warning, colors.warning.copy(alpha = 0.14f))
        TransactionStatus.FAILED -> Triple("Failed", colors.error, colors.errorBg)
        TransactionStatus.REFUNDED -> Triple("Refunded", colors.success, colors.activeGreenBg)
        TransactionStatus.REVERSED -> Triple("Reversed", colors.warning, colors.warning.copy(alpha = 0.14f))
        TransactionStatus.UNVERIFIED -> Triple("Needs Review", colors.warning, colors.warning.copy(alpha = 0.14f))
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = tint,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

fun categoryIcon(category: ExpenseCategory): ImageVector = when (category) {
    ExpenseCategory.FOOD_AND_DINING -> Icons.Rounded.Restaurant
    ExpenseCategory.GROCERIES -> Icons.Rounded.LocalGroceryStore
    ExpenseCategory.SHOPPING -> Icons.Rounded.ShoppingBag
    ExpenseCategory.TRANSPORT -> Icons.Rounded.DirectionsCar
    ExpenseCategory.BILLS_AND_UTILITIES -> Icons.Rounded.ReceiptLong
    ExpenseCategory.HOUSING_AND_RENT -> Icons.Rounded.Home
    ExpenseCategory.HEALTH -> Icons.Rounded.MedicalServices
    ExpenseCategory.ENTERTAINMENT -> Icons.Rounded.Movie
    ExpenseCategory.EDUCATION -> Icons.Rounded.School
    ExpenseCategory.TRANSFERS -> Icons.Rounded.SwapHoriz
    ExpenseCategory.INCOME -> Icons.Rounded.AccountBalanceWallet
    ExpenseCategory.REFUND -> Icons.Rounded.Replay
    ExpenseCategory.OTHER -> Icons.Rounded.Category
}

@Composable
fun CategoryIconTile(
    category: ExpenseCategory,
    tint: Color = MyExpenzTheme.colors.textPrimary,
    containerColor: Color = MyExpenzTheme.colors.surfaceElevated,
    size: Dp = 38.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(11.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = categoryIcon(category),
            contentDescription = category.displayName,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = MyExpenzTheme.colors
    SectionCard(modifier = modifier, contentPadding = 24.dp) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.accentMuted),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            if (action != null) {
                Spacer(modifier = Modifier.height(4.dp))
                action()
            }
        }
    }
}
