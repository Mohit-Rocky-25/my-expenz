package com.myexpenz.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myexpenz.app.domain.util.CategorySpend
import com.myexpenz.app.domain.util.MonthlyPoint
import com.myexpenz.app.ui.theme.MyExpenzTheme
import kotlin.math.roundToInt

/**
 * Smooth bezier spending curve derived strictly from real cumulative daily spend.
 * Renders glowing lime curve on dark theme and cobalt curve with soft gradient
 * fill on light theme to match the reference designs.
 */
@Composable
fun SpendingTrendChart(
    points: List<Float>,
    modifier: Modifier = Modifier,
) {
    val colors = MyExpenzTheme.colors
    val lineColor = colors.accent
    val fillColors = if (colors.isDark) {
        listOf(lineColor.copy(alpha = 0.22f), Color.Transparent)
    } else {
        listOf(lineColor.copy(alpha = 0.18f), Color.Transparent)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        if (points.isEmpty() || points.all { it <= 0f }) {
            // Honest flat baseline when no spending data exists yet
            val y = size.height * 0.72f
            drawLine(
                color = colors.border,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 3f,
                cap = StrokeCap.Round,
            )
            return@Canvas
        }

        val normalized = if (points.size == 1) listOf(0f, points.first()) else points
        val maxVal = normalized.maxOrNull()?.takeIf { it > 0f } ?: 1f
        val topPad = 12f
        val bottomPad = 10f
        val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val stepX = size.width / (normalized.size - 1).coerceAtLeast(1)

        val coords = normalized.mapIndexed { idx, value ->
            val x = idx * stepX
            val y = topPad + usableH * (1f - (value / maxVal).coerceIn(0f, 1f))
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 1 until coords.size) {
                val prev = coords[i - 1]
                val curr = coords[i]
                val ctrlX = (prev.x + curr.x) / 2f
                cubicTo(ctrlX, prev.y, ctrlX, curr.y, curr.x, curr.y)
            }
        }

        val areaPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, size.height)
            lineTo(coords.first().x, size.height)
            close()
        }

        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(colors = fillColors),
        )

        if (colors.isDark) {
            drawPath(
                path = linePath,
                color = lineColor.copy(alpha = 0.25f),
                style = Stroke(width = 14f, cap = StrokeCap.Round),
            )
        }

        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 5f, cap = StrokeCap.Round),
        )

        val last = coords.last()
        drawCircle(color = lineColor.copy(alpha = 0.28f), radius = 12f, center = last)
        drawCircle(color = lineColor, radius = 6f, center = last)
    }
}

/**
 * Light-theme signature stacked segmented category bar with dot legend.
 */
@Composable
fun StackedCategoryBreakdown(
    categories: List<CategorySpend>,
    modifier: Modifier = Modifier,
) {
    val colors = MyExpenzTheme.colors
    val palette = colors.categoryPalette
    val shown = categories.take(4)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.surfaceElevated),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            shown.forEachIndexed { idx, item ->
                val weight = item.percentage.coerceAtLeast(1f)
                Box(
                    modifier = Modifier
                        .weight(weight)
                        .fillMaxHeight()
                        .background(palette[idx % palette.size])
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            shown.forEachIndexed { idx, item ->
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(palette[idx % palette.size])
                        )
                        Text(
                            text = item.category.displayName.substringBefore(" &"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "${item.percentage.roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/**
 * Dark-theme signature mini category cards with progress bars.
 */
@Composable
fun CategoryMiniProgressCard(
    category: CategorySpend,
    currency: String,
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = MyExpenzTheme.colors
    SectionCard(
        modifier = modifier,
        contentPadding = 12.dp,
    ) {
        Text(
            text = category.category.displayName.substringBefore(" &"),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = MoneyFormat.format(category.amountMinor, currency, showDecimals = false),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.surfaceElevated)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((category.percentage / 100f).coerceIn(0.06f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor)
            )
        }
    }
}

/**
 * Monthly comparison bar chart used in the Insights screen.
 */
@Composable
fun MonthlyBarChart(
    series: List<MonthlyPoint>,
    currency: String,
    modifier: Modifier = Modifier,
) {
    val colors = MyExpenzTheme.colors
    val maxMinor = series.maxOfOrNull { it.amountMinor }?.takeIf { it > 0L } ?: 1L

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        series.forEachIndexed { idx, point ->
            val ratio = (point.amountMinor.toFloat() / maxMinor.toFloat()).coerceIn(0.04f, 1f)
            val isLatest = idx == series.lastIndex
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                if (point.amountMinor > 0L && isLatest) {
                    Text(
                        text = MoneyFormat.format(point.amountMinor, currency, showDecimals = false),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height((ratio * 100f).dp)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .background(
                            if (point.amountMinor == 0L) colors.surfaceElevated
                            else if (isLatest) colors.accent
                            else colors.accent.copy(alpha = 0.4f)
                        )
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = point.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isLatest) colors.textPrimary else colors.textSecondary,
                )
            }
        }
    }
}
