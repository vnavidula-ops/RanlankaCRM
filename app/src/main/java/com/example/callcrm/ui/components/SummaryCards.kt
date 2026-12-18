package com.example.callcrm.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.util.CompanySummaryBreakdown
import com.example.callcrm.util.FormatUtils

val LuxuryObsidianCardBg = Color(0xFF1A1016)
val LuxuryPlumCardBg = Color(0xFF280D1E)
val LuxuryEmerald = Color(0xFF10B981)
val LuxuryBlue = Color(0xFF3B82F6)
val LuxuryOrange = Color(0xFFF97316)
val LuxuryRoseRed = Color(0xFFEF4444)

@Composable
fun rememberAnimatedGoldGlowAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "goldGlow")
    val alpha by transition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "goldBorderAlpha"
    )
    return alpha
}

@Composable
fun RanLankaSummaryHeroHeader(
    periodDisplay: String,
    dealTotalLkr: Double,
    closedDealsCount: Int,
    totalWeightGrams: Double,
    activeRole: CrmUserRole,
    onOpenRoleSwitcher: () -> Unit
) {
    val glowAlpha = rememberAnimatedGoldGlowAlpha()
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            GoldBright.copy(alpha = glowAlpha),
            GoldAccent.copy(alpha = 0.45f),
            GoldBright.copy(alpha = glowAlpha)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF3B0324), MaroonPrimary, Color(0xFF1A0B14))
                )
            )
            .border(width = 1.4.dp, brush = borderBrush, shape = RoundedCornerShape(22.dp))
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_ran_lanka_logo_1797593008386),
                        contentDescription = "Ran Lanka Gem & Jewellery Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, GoldBright, CircleShape)
                    )
                    Column {
                        Text(
                            text = "Ran Lanka Gem & Jewellery",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "(Pvt) Ltd. • Executive Summary",
                            style = MaterialTheme.typography.labelMedium,
                            color = GoldBright
                        )
                        Text(
                            text = "Colombo Time • $periodDisplay",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }

                Surface(
                    onClick = onOpenRoleSwitcher,
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("summary_role_switcher_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = "Switch CRM Role",
                            tint = GoldBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${activeRole.badgeEmoji} ${activeRole.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            HorizontalDivider(color = GoldAccent.copy(alpha = 0.25f))

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "PERIOD DEAL VOLUME ($periodDisplay)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f),
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = FormatUtils.formatLkr(dealTotalLkr),
                    style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.Bold,
                    color = GoldBright
                )
                Text(
                    text = "$closedDealsCount closed deals • ${FormatUtils.formatWeight(totalWeightGrams)} gold traded",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
        }
    }
}

@Composable
fun SummarySectionHeader(
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    badgeColor: Color = GoldBright
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!badgeText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LuxuryObsidianCardBg,
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.65f))
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
fun LuxuryStatGridCard(
    emoji: String,
    label: String,
    countText: String,
    accentColor: Color,
    containerGradient: List<Color>,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val glowAlpha = rememberAnimatedGoldGlowAlpha()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, accentColor.copy(alpha = (0.35f + glowAlpha * 0.25f).coerceAtMost(0.85f))),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(colors = containerGradient))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = emoji, fontSize = 18.sp)
                Text(
                    text = countText,
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun LuxuryCompanyBreakdownCard(
    company: CompanySummaryBreakdown,
    dateLabel: String
) {
    val glowAlpha = rememberAnimatedGoldGlowAlpha()
    val isCmg = company.companyCode.equals("CMG", ignoreCase = true)
    val isRnl = company.companyCode.startsWith("RNL", ignoreCase = true)
    val iconEmoji = when {
        isCmg -> "💰"
        isRnl -> "👑"
        else -> "🏢"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF230E1B), LuxuryObsidianCardBg)
                )
            )
            .border(
                width = 1.2.dp,
                color = GoldAccent.copy(alpha = 0.45f + glowAlpha * 0.3f),
                shape = RoundedCornerShape(18.dp)
            )
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$iconEmoji ${company.companyName}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = GoldBright
                    )
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
                if (company.dealVolumeLkr > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = LuxuryEmerald.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, LuxuryEmerald.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = FormatUtils.formatLkr(company.dealVolumeLkr),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF6EE7B7),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            val nonZeroMetrics = buildList {
                if (company.totalCalls > 0) add(Triple("Total Calls", "${company.totalCalls}", Color.White))
                if (company.positiveCalls > 0) add(Triple("Positive", "${company.positiveCalls}", Color(0xFF6EE7B7)))
                if (company.negativeCalls > 0) add(Triple("Negative", "${company.negativeCalls}", Color(0xFFFCA5A5)))
                if (company.enquiriesCalls > 0) add(Triple("Enquiries", "${company.enquiriesCalls}", GoldBright))
                if (company.appointments > 0) add(Triple("Appointments", "${company.appointments}", Color(0xFF93C5FD)))
                if (company.visits > 0) add(Triple("Visits", "${company.visits}", Color(0xFFFDBA74)))
                if (company.closedBusiness > 0) add(Triple("Closed", "${company.closedBusiness}", Color(0xFF6EE7B7)))
                if (company.dealVolumeLkr > 0.0) add(Triple("Deal Volume", FormatUtils.formatLkr(company.dealVolumeLkr), GoldBright))
            }

            if (nonZeroMetrics.isNotEmpty()) {
                HorizontalDivider(color = GoldAccent.copy(alpha = 0.2f))
                val colsPerRow = if (nonZeroMetrics.size <= 3) nonZeroMetrics.size else 4
                nonZeroMetrics.chunked(colsPerRow).forEach { rowMetrics ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowMetrics.forEach { (lbl, value, color) ->
                            val weight = if (lbl == "Deal Volume" && rowMetrics.size > 1) 1.35f else 1f
                            MiniCompanyMetric(
                                label = lbl,
                                value = value,
                                valueColor = color,
                                modifier = Modifier.weight(weight)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniCompanyMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.06f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.10f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun OverallSnapshotKpiCard(
    emoji: String,
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val glowAlpha = rememberAnimatedGoldGlowAlpha()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF310722), LuxuryObsidianCardBg)
                )
            )
            .border(
                width = 1.3.dp,
                color = GoldAccent.copy(alpha = 0.45f + glowAlpha * 0.4f),
                shape = RoundedCornerShape(18.dp)
            )
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(text = emoji, fontSize = 18.sp)
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomDateRangePickerModal(
    onDismiss: () -> Unit,
    onRangeSelected: (startDate: String, endDate: String) -> Unit
) {
    val state = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val startMillis = state.selectedStartDateMillis
                    val endMillis = state.selectedEndDateMillis ?: startMillis
                    if (startMillis != null && endMillis != null) {
                        val s = FormatUtils.formatDateFromMillis(startMillis)
                        val e = FormatUtils.formatDateFromMillis(endMillis)
                        onRangeSelected(s, e)
                    }
                    onDismiss()
                }
            ) {
                Text("Apply Range")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DateRangePicker(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
        )
    }
}
