package com.example.callcrm.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.callcrm.ui.motion.rememberReduceMotion
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.LocalIsDarkTheme
import com.example.callcrm.ui.theme.MaroonPrimary
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// Subtle breathing light-luxury gold & blush silk ambient background
@Composable
fun GoldAmbientAuraBackground(modifier: Modifier = Modifier) {
    val reduceMotion = rememberReduceMotion()
    val drift = if (reduceMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "silkAura")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "auraDrift"
        ).value
    }
    val isDark = LocalIsDarkTheme.current
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val goldCenter = Offset(
            x = w * (0.82f + 0.06f * cos(drift)),
            y = h * (0.10f + 0.03f * sin(drift))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(if (isDark) Color(0x14C59B27) else Color(0x20E8C766), Color.Transparent),
                center = goldCenter,
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = goldCenter
        )
        val roseCenter = Offset(
            x = w * (0.14f + 0.05f * sin(drift * 0.8f)),
            y = h * (0.28f + 0.03f * cos(drift * 0.8f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(if (isDark) Color(0x1C85004D) else Color(0x129C296E), Color.Transparent),
                center = roseCenter,
                radius = w * 0.65f
            ),
            radius = w * 0.65f,
            center = roseCenter
        )
        val bottomGold = Offset(
            x = w * 0.5f,
            y = h * 0.90f
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(if (isDark) Color(0x10C59B27) else Color(0x14D4A72C), Color.Transparent),
                center = bottomGold,
                radius = w * 0.68f
            ),
            radius = w * 0.68f,
            center = bottomGold
        )
    }
}

@Composable
fun StaggeredReveal(
    delayMillis: Int,
    content: @Composable () -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    if (reduceMotion) {
        content()
        return
    }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (delayMillis > 0) delay(delayMillis.toLong())
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { (it * 0.14f).toInt().coerceAtMost(48) }
            )
    ) {
        content()
    }
}

@Composable
fun AnimatedConversionGauge(
    percent: Float,
    label: String = "Positive",
    accentColor: Color = LuxuryEmerald,
    size: Dp = 74.dp
) {
    val reduceMotion = rememberReduceMotion()
    val clamped = percent.coerceIn(0f, 100f)
    val animatedPct by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 750, easing = FastOutSlowInEasing),
        label = "gaugePct"
    )
    val trackColor = summaryTrack()
    val textPrimary = summaryTextPrimary()
    val textMuted = summaryTextMuted()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(size)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 6.dp.toPx()
            val inset = strokePx / 2f + 1.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            val sweep = 270f * (animatedPct / 100f)
            if (sweep > 0.5f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(GoldAccent, accentColor, accentColor)
                    ),
                    startAngle = 135f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${animatedPct.roundToInt()}%",
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = textPrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = textMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SummaryCallMixDonutCard(
    totalCalls: Int,
    positiveCalls: Int,
    enquiriesCalls: Int,
    negativeCalls: Int,
    appointmentsCount: Int,
    visitsCount: Int,
    modifier: Modifier = Modifier
) {
    val reduceMotion = rememberReduceMotion()
    val categorizedTotal = (positiveCalls + enquiriesCalls + negativeCalls).coerceAtLeast(1)
    val animatedTotal by animateIntAsState(
        targetValue = totalCalls,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 700, easing = FastOutSlowInEasing),
        label = "donutTotal"
    )
    val posSweep by animateFloatAsState(
        targetValue = if (positiveCalls > 0) 360f * positiveCalls / categorizedTotal else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 760, easing = FastOutSlowInEasing),
        label = "posSweep"
    )
    val enqSweep by animateFloatAsState(
        targetValue = if (enquiriesCalls > 0) 360f * enquiriesCalls / categorizedTotal else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 800, easing = FastOutSlowInEasing),
        label = "enqSweep"
    )
    val negSweep by animateFloatAsState(
        targetValue = if (negativeCalls > 0) 360f * negativeCalls / categorizedTotal else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 840, easing = FastOutSlowInEasing),
        label = "negSweep"
    )

    val ringGlow = if (reduceMotion) {
        0.14f
    } else {
        val subtleBreath = rememberInfiniteTransition(label = "donutBreath")
        subtleBreath.animateFloat(
            initialValue = 0.08f,
            targetValue = 0.22f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ringGlow"
        ).value
    }

    val textPrimary = summaryTextPrimary()
    val textMuted = summaryTextMuted()
    val divider = summaryDivider()
    val track = summaryTrack()
    val emerald = summaryEmerald()
    val roseRed = summaryRoseRed()
    val blue = summaryBlue()
    val maroonTxt = summaryMaroonText()
    val goldTxt = summaryGoldText()

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = summaryCardSurface(),
        shadowElevation = 2.dp,
        border = BorderStroke(0.9.dp, summaryHairlineGold()),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Call Activity Pulse",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = textPrimary
                    )
                    Text(
                        text = "Live mix across positive, enquiries & other calls",
                        style = MaterialTheme.typography.labelSmall,
                        color = textMuted
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(summarySoftGold())
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    LivePulseDot(color = emerald)
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMono,
                            letterSpacing = 0.8.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = goldTxt
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(124.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 12.dp.toPx()
                        val inset = strokePx / 2f + 4.dp.toPx()
                        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)

                        drawCircle(
                            color = GoldAccent.copy(alpha = ringGlow),
                            radius = size.minDimension * 0.49f,
                            style = Stroke(width = 1.dp.toPx())
                        )

                        drawArc(
                            color = track,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx)
                        )

                        if (positiveCalls + enquiriesCalls + negativeCalls > 0) {
                            val gap = if (listOf(posSweep, enqSweep, negSweep).count { it > 1f } > 1) 3.5f else 0f
                            var start = -90f
                            if (posSweep > 0.5f) {
                                val sweep = (posSweep - gap).coerceAtLeast(1f)
                                drawArc(
                                    color = emerald,
                                    startAngle = start,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                )
                                start += posSweep
                            }
                            if (enqSweep > 0.5f) {
                                val sweep = (enqSweep - gap).coerceAtLeast(1f)
                                drawArc(
                                    color = GoldAccent,
                                    startAngle = start,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                )
                                start += enqSweep
                            }
                            if (negSweep > 0.5f) {
                                val sweep = (negSweep - gap).coerceAtLeast(1f)
                                drawArc(
                                    color = roseRed,
                                    startAngle = start,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                )
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$animatedTotal",
                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = textPrimary
                        )
                        Text(
                            text = "TOTAL CALLS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                letterSpacing = 0.7.sp
                            ),
                            color = textMuted
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DonutLegendRow(
                        label = "Positive Calls",
                        count = positiveCalls,
                        total = categorizedTotal,
                        color = emerald
                    )
                    DonutLegendRow(
                        label = "Item Enquiries",
                        count = enquiriesCalls,
                        total = categorizedTotal,
                        color = GoldAccent
                    )
                    DonutLegendRow(
                        label = "Other Calls",
                        count = negativeCalls,
                        total = categorizedTotal,
                        color = roseRed
                    )
                }
            }

            if (appointmentsCount > 0 || visitsCount > 0) {
                HorizontalDivider(color = divider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    InlineFooterMetric(
                        label = "Appointments",
                        value = "$appointmentsCount",
                        accent = blue,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(divider)
                            .align(Alignment.CenterVertically)
                    )
                    InlineFooterMetric(
                        label = "Showroom Visits",
                        value = "$visitsCount",
                        accent = maroonTxt,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DonutLegendRow(
    label: String,
    count: Int,
    total: Int,
    color: Color
) {
    val pct = if (total > 0 && count > 0) (count * 100f / total).roundToInt() else 0
    val animatedCount by animateIntAsState(
        targetValue = count,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "legendCount"
    )
    val barFraction by animateFloatAsState(
        targetValue = (count.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "legendBar"
    )
    val textPrimary = summaryTextPrimary()
    val textMuted = summaryTextMuted()
    val track = summaryTrack()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "$animatedCount  ($pct%)",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = if (count == 0) textMuted else textPrimary
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(track)
        ) {
            if (barFraction > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(color)
                )
            }
        }
    }
}

@Composable
private fun InlineFooterMetric(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val parsed = value.toIntOrNull()
    val animatedInt by animateIntAsState(
        targetValue = parsed ?: 0,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "footerMetric"
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = summaryTextMuted(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = if (parsed != null) "$animatedInt" else value,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

data class LedgerItemData(
    val label: String,
    val count: Int,
    val subtitle: String? = null
)

@Composable
fun EditorialLedgerCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    totalBadge: String,
    accentColor: Color,
    items: List<LedgerItemData>,
    modifier: Modifier = Modifier,
    warmGoldTint: Boolean = false
) {
    val isDark = LocalIsDarkTheme.current
    val textPrimary = summaryTextPrimary()
    val textMuted = summaryTextMuted()
    val divider = summaryDivider()
    val maxCount = (items.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
    val bgBrush = if (warmGoldTint) {
        if (isDark) Brush.linearGradient(colors = listOf(Color(0xFF2E1A1E), Color(0xFF33220E)))
        else Brush.linearGradient(colors = listOf(Color(0xFFFFFDF8), Color(0xFFFCF4E1)))
    } else {
        if (isDark) Brush.linearGradient(colors = listOf(Color(0xFF29121E), Color(0xFF26101B)))
        else Brush.linearGradient(colors = listOf(Color(0xFFFFFFFF), Color(0xFFFCFAF7)))
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = summaryCardSurface(),
        shadowElevation = if (isDark) 2.dp else 1.dp,
        border = BorderStroke(0.9.dp, if (warmGoldTint) GoldAccent.copy(alpha = 0.45f) else summaryHairlineGold()),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgBrush)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = totalBadge,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (items.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = divider)
                items.forEachIndexed { idx, item ->
                    EditorialLedgerRow(
                        item = item,
                        maxCount = maxCount,
                        accentColor = accentColor
                    )
                    if (idx < items.lastIndex) {
                        HorizontalDivider(color = divider.copy(alpha = 0.65f))
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialLedgerRow(
    item: LedgerItemData,
    maxCount: Int,
    accentColor: Color
) {
    val isZero = item.count == 0
    val textPrimary = summaryTextPrimary()
    val textMuted = summaryTextMuted()
    val track = summaryTrack()
    val animatedCount by animateIntAsState(
        targetValue = item.count,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "ledgerRowCount"
    )
    val barFrac by animateFloatAsState(
        targetValue = (item.count.toFloat() / maxCount).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
        label = "ledgerRowBar"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isZero) textMuted.copy(alpha = 0.45f) else accentColor)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isZero) FontWeight.Normal else FontWeight.SemiBold,
                        color = if (isZero) textMuted else textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!item.subtitle.isNullOrBlank()) {
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Text(
                text = "$animatedCount",
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = if (isZero) textMuted else accentColor
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(track)
        ) {
            if (barFrac > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barFrac)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(accentColor.copy(alpha = 0.65f), accentColor)
                            )
                        )
                )
            }
        }
    }
}

data class QuadStatData(
    val label: String,
    val value: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
fun EditorialQuadGridCard(
    title: String,
    subtitle: String,
    headerIcon: ImageVector,
    headerAccent: Color,
    headerBadge: String? = null,
    items: List<QuadStatData>,
    modifier: Modifier = Modifier
) {
    val textPrimary = summaryTextPrimary()
    val textMuted = summaryTextMuted()
    val divider = summaryDivider()
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = summaryCardSurface(),
        shadowElevation = 2.dp,
        border = BorderStroke(0.9.dp, summaryHairlineGold()),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(headerAccent.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = headerIcon,
                            contentDescription = null,
                            tint = headerAccent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!headerBadge.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = headerAccent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = headerBadge,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = headerAccent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = divider)

            items.chunked(2).forEachIndexed { rowIdx, rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    rowItems.forEachIndexed { colIdx, stat ->
                        QuadCell(
                            stat = stat,
                            modifier = Modifier.weight(1f)
                        )
                        if (colIdx == 0 && rowItems.size == 2) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(62.dp)
                                    .background(divider)
                                    .align(Alignment.CenterVertically)
                            )
                        }
                    }
                    if (rowItems.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
                if (rowIdx < (items.size - 1) / 2) {
                    HorizontalDivider(color = divider.copy(alpha = 0.7f))
                }
            }
        }
    }
}

@Composable
private fun QuadCell(
    stat: QuadStatData,
    modifier: Modifier = Modifier
) {
    val parsed = stat.value.toIntOrNull()
    val animatedInt by animateIntAsState(
        targetValue = parsed ?: 0,
        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
        label = "quadCellInt"
    )
    val textMuted = summaryTextMuted()
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = stat.icon,
                contentDescription = null,
                tint = stat.accent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stat.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = if (parsed != null) "$animatedInt" else stat.value,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono),
            fontWeight = FontWeight.Bold,
            color = stat.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stat.subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SummaryEmptyStateCard(
    periodDisplay: String,
    modifier: Modifier = Modifier
) {
    val shimmer = rememberInfiniteTransition(label = "emptyGem")
    val alpha by shimmer.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emptyGemAlpha"
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = summaryCardSurface(),
        border = BorderStroke(0.9.dp, summaryHairlineGold()),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(summarySoftGold())
            ) {
                Icon(
                    imageVector = Icons.Rounded.Diamond,
                    contentDescription = null,
                    tint = GoldAccent.copy(alpha = alpha),
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = "No activity recorded yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = summaryTextPrimary()
            )
            Text(
                text = "Once calls, visits, or closed deals are saved for $periodDisplay, your live executive breakdown appears here automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = summaryTextMuted(),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun GoldOrnamentDivider(modifier: Modifier = Modifier) {
    val lineColor = summaryHairlineGold()
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(0.8.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, lineColor)
                    )
                )
        )
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = GoldAccent.copy(alpha = 0.72f),
            modifier = Modifier.size(12.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(0.8.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(lineColor, Color.Transparent)
                    )
                )
        )
    }
}
