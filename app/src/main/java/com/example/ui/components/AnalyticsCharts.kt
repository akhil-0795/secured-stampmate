package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.DailyActivityPoint
import com.example.ui.theme.extraColors

@Composable
fun ActivityBarChartCard(
    series: List<DailyActivityPoint>,
    modifier: Modifier = Modifier,
) {
    val totalStamps = series.sumOf { it.stampsIssued }
    val totalRedeemed = series.sumOf { it.rewardsRedeemed }
    val maxVal = maxOf(1, series.maxOfOrNull { maxOf(it.stampsIssued, it.rewardsRedeemed) } ?: 1)

    val stampsColor = MaterialTheme.colorScheme.primary
    val redeemedColor = MaterialTheme.extraColors.success
    val trackColor = MaterialTheme.extraColors.border

    StampMateCard(modifier = modifier) {
        Text(
            text = "Last 7 days activity",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot(color = stampsColor, label = "Stamps ($totalStamps)")
            LegendDot(color = redeemedColor, label = "Redeemed ($totalRedeemed)")
        }

        if (series.isEmpty() || (totalStamps == 0 && totalRedeemed == 0)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                StampMateBody(
                    text = "No stamps or redemptions recorded in the last 7 days yet.",
                    muted = true,
                    center = true,
                )
            }
        } else {
            val chartDesc = "7-day chart: $totalStamps stamps issued and $totalRedeemed rewards redeemed"
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = chartDesc },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                ) {
                    val baselineY = size.height - 4f
                    // Subtle baseline
                    drawLine(
                        color = trackColor,
                        start = Offset(0f, baselineY),
                        end = Offset(size.width, baselineY),
                        strokeWidth = 2f,
                    )

                    val slotWidth = size.width / series.size.toFloat()
                    val pairWidth = slotWidth * 0.62f
                    val barGap = (slotWidth * 0.08f).coerceAtLeast(3f)
                    val barWidth = ((pairWidth - barGap) / 2f).coerceAtLeast(6f)
                    val maxBarHeight = baselineY - 12f
                    val radius = CornerRadius(6f, 6f)

                    series.forEachIndexed { index, point ->
                        val startX = index * slotWidth + (slotWidth - (barWidth * 2f + barGap)) / 2f

                        val stampHeight = if (point.stampsIssued > 0) {
                            ((point.stampsIssued.toFloat() / maxVal.toFloat()) * maxBarHeight).coerceAtLeast(8f)
                        } else 4f
                        drawRoundRect(
                            color = if (point.stampsIssued > 0) stampsColor else trackColor,
                            topLeft = Offset(startX, baselineY - stampHeight),
                            size = Size(barWidth, stampHeight),
                            cornerRadius = radius,
                        )

                        val redX = startX + barWidth + barGap
                        val redHeight = if (point.rewardsRedeemed > 0) {
                            ((point.rewardsRedeemed.toFloat() / maxVal.toFloat()) * maxBarHeight).coerceAtLeast(8f)
                        } else 4f
                        drawRoundRect(
                            color = if (point.rewardsRedeemed > 0) redeemedColor else trackColor,
                            topLeft = Offset(redX, baselineY - redHeight),
                            size = Size(barWidth, redHeight),
                            cornerRadius = radius,
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    series.forEach { point ->
                        Text(
                            text = point.label.take(3),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.extraColors.muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RetentionBreakdownCard(
    registered: Int,
    active: Int,
    repeat: Int,
    inactive: Int,
    inactiveDays: Int,
    modifier: Modifier = Modifier,
) {
    val denom = maxOf(1, registered)
    StampMateCard(modifier = modifier) {
        Text(
            text = "Customer retention breakdown",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        StampMateBody(
            text = "Inactive means no activity in the last $inactiveDays days.",
            muted = true,
        )
        if (registered == 0) {
            StampMateBody(text = "No customer records yet.", muted = true)
        } else {
            BreakdownBarRow("Active customers", active, denom, MaterialTheme.extraColors.success)
            BreakdownBarRow("Repeat customers", repeat, denom, MaterialTheme.colorScheme.primary)
            BreakdownBarRow("Inactive customers", inactive, denom, MaterialTheme.extraColors.muted)
        }
    }
}

@Composable
private fun BreakdownBarRow(
    label: String,
    value: Int,
    total: Int,
    color: androidx.compose.ui.graphics.Color,
) {
    val fraction = (value.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "$value / $total",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.extraColors.border.copy(alpha = 0.65f)),
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(color),
                )
            }
        }
    }
}

@Composable
private fun LegendDot(
    color: androidx.compose.ui.graphics.Color,
    label: String,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.extraColors.muted,
        )
    }
}
