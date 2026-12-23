package com.example.callcrm.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.util.FormatUtils

data class FollowUpConversionStats(
    val dueTodayCount: Int,
    val overdueCount: Int,
    val totalDueCount: Int,
    val completedFollowUpCount: Int,
    val closedDealsCount: Int,
    val totalEligibleCount: Int,
    val completionRatePct: Int,
    val conversionRatePct: Int
)

fun computeFollowUpConversionStats(
    scopedRecords: List<CrmRecord>,
    allRecords: List<CrmRecord> = scopedRecords,
    today: String = FormatUtils.todayDate()
): FollowUpConversionStats {
    val deduped = scopedRecords.distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
    val dueList = CrmRepository.dueFollowUps(deduped, allRecords, today)
        .distinctBy { CrmRepository.customerDedupKey(it) }
    val overdueCount = dueList.count { CrmRepository.isPreviousDayFollowUp(it, allRecords, today) }
    val dueTodayCount = (dueList.size - overdueCount).coerceAtLeast(0)

    val eligible = deduped.filter { CrmRepository.isFollowUpEligible(it) }
    val completed = eligible.count { it.followUpDone || it.isClosedBusiness() }
    val closed = deduped.count { it.isClosedBusiness() }
    val completionRate = if (eligible.isNotEmpty()) {
        ((completed * 100f) / eligible.size).toInt().coerceIn(0, 100)
    } else 0
    val conversionDenominator = (eligible.size + closed).coerceAtLeast(1)
    val conversionBase = eligible.ifEmpty { deduped }
    val conversionRate = if (conversionBase.isNotEmpty()) {
        ((closed * 100f) / conversionDenominator.coerceAtLeast(conversionBase.size))
            .toInt().coerceIn(0, 100)
    } else 0

    return FollowUpConversionStats(
        dueTodayCount = dueTodayCount,
        overdueCount = overdueCount,
        totalDueCount = dueList.size,
        completedFollowUpCount = completed,
        closedDealsCount = closed,
        totalEligibleCount = eligible.size,
        completionRatePct = completionRate,
        conversionRatePct = conversionRate
    )
}

@Composable
fun FollowUpConversionCard(
    scopedRecords: List<CrmRecord>,
    allRecords: List<CrmRecord> = scopedRecords,
    today: String = FormatUtils.todayDate(),
    modifier: Modifier = Modifier
) {
    val stats = remember(scopedRecords, allRecords, today) {
        computeFollowUpConversionStats(scopedRecords, allRecords, today)
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = SummaryCardSurface,
        border = BorderStroke(1.dp, SummaryHairlineGold),
        shadowElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("followup_conversion_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = SummaryGoldText,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Follow-Up & Conversion",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SummaryTextPrimary
                        )
                        Text(
                            text = "Live pipeline health across scoped records",
                            style = MaterialTheme.typography.labelSmall,
                            color = SummaryTextMuted
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = SummarySoftEmerald,
                    border = BorderStroke(1.dp, LuxuryEmerald.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = "${stats.conversionRatePct}% conv.",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = LuxuryEmerald,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FollowUpMetricTile(
                    label = "Due Today",
                    value = "${stats.dueTodayCount}",
                    icon = Icons.Rounded.Schedule,
                    accent = MaroonPrimary,
                    bg = MaroonPrimary.copy(alpha = 0.08f),
                    modifier = Modifier.weight(1f)
                )
                FollowUpMetricTile(
                    label = "Overdue",
                    value = "${stats.overdueCount}",
                    icon = Icons.Rounded.WarningAmber,
                    accent = if (stats.overdueCount > 0) LuxuryRoseRed else SummaryTextMuted,
                    bg = if (stats.overdueCount > 0) LuxuryRoseRed.copy(alpha = 0.10f) else SummarySoftGold.copy(alpha = 0.55f),
                    modifier = Modifier.weight(1f)
                )
                FollowUpMetricTile(
                    label = "Completed",
                    value = "${stats.completedFollowUpCount}",
                    icon = Icons.Rounded.CheckCircle,
                    accent = LuxuryEmerald,
                    bg = SummarySoftEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Follow-Up Completion Rate",
                        style = MaterialTheme.typography.labelMedium,
                        color = SummaryTextMuted
                    )
                    Text(
                        text = "${stats.completionRatePct}% (${stats.completedFollowUpCount}/${stats.totalEligibleCount})",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = SummaryTextPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(SummarySoftGold)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction = (stats.completionRatePct / 100f).coerceIn(0f, 1f))
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(LuxuryEmerald)
                    )
                }
                Text(
                    text = "${stats.closedDealsCount} closed deal(s) recorded • Unified follow-up rule active",
                    style = MaterialTheme.typography.labelSmall,
                    color = SummaryTextMuted
                )
            }
        }
    }
}

@Composable
private fun FollowUpMetricTile(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.2f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = SummaryTextPrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = SummaryTextMuted,
                maxLines = 1
            )
        }
    }
}
