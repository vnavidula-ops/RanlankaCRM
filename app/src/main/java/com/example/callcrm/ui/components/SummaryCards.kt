package com.example.callcrm.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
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
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.util.CompanySummaryBreakdown
import com.example.callcrm.util.FormatUtils

// Light Luxury Ran Lanka palette (bright, clean, executive-friendly)
val SummaryLightPageBg = Color(0xFFFCFBF7)
val LuxuryObsidianCardBg = Color(0xFFFFFFFF) // Aliased to pearl white for backward compat
val SummaryCardSurface = Color(0xFFFFFFFF)
val SummaryCardBorder = Color(0xFFE5D5A8)
val SummaryTextPrimary = Color(0xFF1F1A1D)
val SummaryTextMuted = Color(0xFF685D63)
val SummarySoftMaroon = Color(0xFFF7EEF2)
val SummarySoftGold = Color(0xFFFCF5E3)
val SummarySoftEmerald = Color(0xFFEAF7F1)
val SummarySoftRose = Color(0xFFFCEEEE)
val SummarySoftBlue = Color(0xFFEEF4FF)
val SummaryGoldText = Color(0xFF9A6E10)

val LuxuryEmerald = Color(0xFF0B7A55)
val LuxuryBlue = Color(0xFF1D4ED8)
val LuxuryOrange = Color(0xFFC2410C)
val LuxuryRoseRed = Color(0xFFB42318)

@Composable
fun rememberAnimatedGoldGlowAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "goldGlow")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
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
fun LivePulseDot(
    color: Color = LuxuryEmerald,
    modifier: Modifier = Modifier
) {
    val pulse = rememberInfiniteTransition(label = "livePulse")
    val scale by pulse.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "livePulseScale"
    )
    val ringAlpha by pulse.animateFloat(
        initialValue = 0.65f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "livePulseAlpha"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .scale(scale)
                .alpha(ringAlpha)
                .clip(CircleShape)
                .background(color)
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    val shimmerTransition = rememberInfiniteTransition(label = "heroShimmer")
    val shimmerOffset by shimmerTransition.animateFloat(
        initialValue = -280f,
        targetValue = 1150f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "heroShimmerOffset"
    )

    val animatedDealTotal by animateFloatAsState(
        targetValue = dealTotalLkr.toFloat(),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "heroDealTotal"
    )
    val animatedDealsCount by animateIntAsState(
        targetValue = closedDealsCount,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "heroDealsCount"
    )
    val animatedWeight by animateFloatAsState(
        targetValue = totalWeightGrams.toFloat(),
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "heroWeight"
    )

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            GoldAccent.copy(alpha = glowAlpha),
            SummaryCardBorder,
            GoldAccent.copy(alpha = glowAlpha)
        )
    )

    val shimmerOverlay = Brush.linearGradient(
        colors = listOf(
            Color.Transparent,
            GoldAccent.copy(alpha = 0.08f),
            Color.Transparent
        ),
        start = Offset(shimmerOffset, 0f),
        end = Offset(shimmerOffset + 320f, 320f)
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFFFFBF0), Color(0xFFF9EFF3))
                )
            )
            .background(shimmerOverlay)
            .border(width = 1.4.dp, brush = borderBrush, shape = RoundedCornerShape(22.dp))
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                        painter = painterResource(id = R.drawable.ranlanka_logo),
                        contentDescription = "Ran Lanka Gem & Jewellery Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .border(1.8.dp, GoldAccent, CircleShape)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Ran Lanka Gem & Jewellery",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaroonPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LivePulseDot(color = LuxuryEmerald)
                            Text(
                                text = "Live Executive Summary",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = SummaryGoldText
                            )
                        }
                        Text(
                            text = periodDisplay,
                            style = MaterialTheme.typography.labelSmall,
                            color = SummaryTextMuted
                        )
                    }
                }

                Surface(
                    onClick = onOpenRoleSwitcher,
                    shape = RoundedCornerShape(20.dp),
                    color = SummarySoftMaroon,
                    border = BorderStroke(1.dp, MaroonPrimary.copy(alpha = 0.28f)),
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
                            tint = MaroonPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${activeRole.badgeEmoji} ${activeRole.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaroonPrimary
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HeroBranchBadge(text = "📍 Mount Lavinia (RNLMLV)")
                HeroBranchBadge(text = "📍 Nawala (RNLNWL)")
            }

            HorizontalDivider(color = SummaryCardBorder.copy(alpha = 0.7f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "DEAL VOLUME • $periodDisplay",
                        style = MaterialTheme.typography.labelSmall,
                        color = SummaryTextMuted,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = FormatUtils.formatLkr(animatedDealTotal.toDouble()),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = MaroonPrimary
                    )
                    Text(
                        text = "$animatedDealsCount closed deals • ${FormatUtils.formatWeight(animatedWeight.toDouble())} gold traded",
                        style = MaterialTheme.typography.bodySmall,
                        color = SummaryTextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroBranchBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = SummarySoftGold,
        border = BorderStroke(0.9.dp, SummaryCardBorder)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = SummaryGoldText,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SummarySectionHeader(
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    badgeColor: Color = MaroonPrimary
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SummaryTextPrimary
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = SummaryTextMuted
                    )
                }
            }
        }
        if (!badgeText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeColor.copy(alpha = 0.11f),
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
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
    val parsedCount = countText.toIntOrNull()
    val animatedInt by animateIntAsState(
        targetValue = parsedCount ?: 0,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "statCardCount"
    )
    val displayCount = if (parsedCount != null) "$animatedInt" else countText
    val isZero = parsedCount == 0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        shadowElevation = if (isZero) 0.dp else 1.5.dp,
        border = BorderStroke(1.dp, accentColor.copy(alpha = if (isZero) 0.18f else 0.32f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(colors = containerGradient))
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .heightIn(min = 78.dp)
                    .fillMaxHeight()
                    .background(accentColor.copy(alpha = if (isZero) 0.25f else 0.85f))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.11f)
                    ) {
                        Text(
                            text = emoji,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = displayCount,
                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = if (isZero) SummaryTextMuted else accentColor,
                        maxLines = 1
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isZero) SummaryTextMuted else SummaryTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = SummaryTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun LuxuryCompanyBreakdownCard(
    company: CompanySummaryBreakdown,
    dateLabel: String,
    hideZeros: Boolean = true
) {
    val code = FormatUtils.extractCompanyCode(company.companyName)
    val (companyIcon, friendlyTitle, friendlySubtitle) = when (code) {
        "RNLMLV" -> Triple("👑", "Mount Lavinia (RNLMLV)", "Ran Lanka Gem & Jewellery • $dateLabel")
        "RNLNWL" -> Triple("👑", "Nawala (RNLNWL)", "Ran Lanka Gem & Jewellery • $dateLabel")
        "CMG" -> Triple("💰", "Cash My Gold (CMG)", "Company Summary • $dateLabel")
        "JE" -> Triple("💎", "Jewell Exchange (JE)", "Company Summary • $dateLabel")
        "C4G" -> Triple("🪙", "Cash For Gold (C4G)", "Company Summary • $dateLabel")
        "GB" -> Triple("✨", "Gold Brothers (GB)", "Company Summary • $dateLabel")
        "3CX" -> Triple("☎️", "3CX", "VoIP Line Summary • $dateLabel")
        else -> Triple("🏢", company.companyName, dateLabel)
    }
    val animatedVolume by animateFloatAsState(
        targetValue = company.dealVolumeLkr.toFloat(),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "companyDealVol"
    )
    val totalActivity = (company.positiveCalls + company.negativeCalls + company.enquiriesCalls).coerceAtLeast(1)
    val posFrac by animateFloatAsState(
        targetValue = company.positiveCalls.toFloat() / totalActivity,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "posFrac"
    )
    val enqFrac by animateFloatAsState(
        targetValue = company.enquiriesCalls.toFloat() / totalActivity,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "enqFrac"
    )
    val negFrac by animateFloatAsState(
        targetValue = company.negativeCalls.toFloat() / totalActivity,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "negFrac"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SummaryCardSurface,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, SummaryCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$companyIcon $friendlyTitle",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaroonPrimary
                    )
                    Text(
                        text = friendlySubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = SummaryTextMuted
                    )
                }
                if (!hideZeros || company.dealVolumeLkr > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SummarySoftEmerald,
                        border = BorderStroke(1.dp, LuxuryEmerald.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = FormatUtils.formatLkr(animatedVolume.toDouble()),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = LuxuryEmerald,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Animated live call-mix proportion bar
            if (company.positiveCalls + company.negativeCalls + company.enquiriesCalls > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFFEDE8E2))
                ) {
                    if (posFrac > 0.005f) {
                        Box(
                            modifier = Modifier
                                .weight(posFrac)
                                .fillMaxHeight()
                                .background(LuxuryEmerald)
                        )
                    }
                    if (enqFrac > 0.005f) {
                        Box(
                            modifier = Modifier
                                .weight(enqFrac)
                                .fillMaxHeight()
                                .background(GoldAccent)
                        )
                    }
                    if (negFrac > 0.005f) {
                        Box(
                            modifier = Modifier
                                .weight(negFrac)
                                .fillMaxHeight()
                                .background(LuxuryRoseRed)
                        )
                    }
                }
            }

            val metrics = buildList {
                if (!hideZeros || company.totalCalls > 0) add(Triple("Calls", "${company.totalCalls}", SummaryTextPrimary))
                if (!hideZeros || company.positiveCalls > 0) add(Triple("Positive", "${company.positiveCalls}", LuxuryEmerald))
                if (!hideZeros || company.negativeCalls > 0) add(Triple("Negative", "${company.negativeCalls}", LuxuryRoseRed))
                if (!hideZeros || company.enquiriesCalls > 0) add(Triple("Enquiries", "${company.enquiriesCalls}", SummaryGoldText))
                if (!hideZeros || company.appointments > 0) add(Triple("Appts", "${company.appointments}", LuxuryBlue))
                if (!hideZeros || company.visits > 0) add(Triple("Visits", "${company.visits}", LuxuryOrange))
                if (!hideZeros || company.closedBusiness > 0) add(Triple("Closed", "${company.closedBusiness}", LuxuryEmerald))
            }

            if (metrics.isNotEmpty()) {
                HorizontalDivider(color = Color(0xFFEEE8E2))
                val colsPerRow = if (metrics.size <= 3) metrics.size else 4
                metrics.chunked(colsPerRow).forEach { rowMetrics ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowMetrics.forEach { (lbl, value, color) ->
                            MiniCompanyMetric(
                                label = lbl,
                                value = value,
                                valueColor = if (value == "0") SummaryTextMuted else color,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(colsPerRow - rowMetrics.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                Text(
                    text = "No activity recorded in this period.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SummaryTextMuted
                )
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
        color = Color(0xFFF9F7F3),
        border = BorderStroke(0.8.dp, Color(0xFFEAE3DA)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = SummaryTextMuted,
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
    val parsedValue = value.toIntOrNull()
    val animatedInt by animateIntAsState(
        targetValue = parsedValue ?: 0,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "snapshotKpiInt"
    )
    val displayValue = if (parsedValue != null) "$animatedInt" else value

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SummaryCardSurface,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, SummaryCardBorder),
        modifier = modifier
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.11f)
                ) {
                    Text(
                        text = emoji,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(5.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = SummaryTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = displayValue,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = SummaryTextMuted,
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
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val startMillis = state.selectedStartDateMillis ?: return@TextButton
                    val endMillis = state.selectedEndDateMillis ?: startMillis
                    val startIso = FormatUtils.formatDateFromMillis(startMillis)
                    val endIso = FormatUtils.formatDateFromMillis(endMillis)
                    if (startIso <= endIso) {
                        onRangeSelected(startIso, endIso)
                    } else {
                        onRangeSelected(endIso, startIso)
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
            title = {
                Text(
                    text = "Select Summary Date Range",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp)
                )
            },
            modifier = Modifier.height(500.dp)
        )
    }
}
