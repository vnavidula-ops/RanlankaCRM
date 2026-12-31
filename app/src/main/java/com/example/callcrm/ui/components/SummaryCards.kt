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
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Verified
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.ui.motion.pressScale
import com.example.callcrm.ui.motion.rememberReduceMotion
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.util.CompanySummaryBreakdown
import com.example.callcrm.util.FormatUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Ran Lanka "Atelier Gold" Light-Luxury Glass Palette
val SummaryLightPageBg = Color(0xFFFAF7F2)
val LuxuryObsidianCardBg = Color(0xD8FFFFFF) // Aliased frosted glass surface
val SummaryCardSurface = Color(0xD8FFFFFF)
val SummaryCardBorder = Color(0xB8E6D9B8)
val SummaryHairlineGold = Color(0xCCE8D8B0)
val SummaryDividerLight = Color(0xFFF1EAE0)
val SummaryTextPrimary = Color(0xFF1E171B)
val SummaryTextMuted = Color(0xFF6E6268)
val SummarySoftMaroon = Color(0xFFF7EEF2)
val SummarySoftGold = Color(0xFFFDF6E4)
val SummarySoftEmerald = Color(0xFFEBF7F2)
val SummarySoftRose = Color(0xFFFBF0F1)
val SummarySoftBlue = Color(0xFFEEF3FC)
val SummaryGoldText = Color(0xFF8C630A)

val LuxuryEmerald = Color(0xFF0E7454)
val LuxuryBlue = Color(0xFF2352B8)
val LuxuryOrange = Color(0xFFB8541A)
val LuxuryRoseRed = Color(0xFFAE2F43)

@Composable
fun rememberAnimatedGoldGlowAlpha(): Float {
    val reduceMotion = rememberReduceMotion()
    if (reduceMotion) return 0.65f
    val transition = rememberInfiniteTransition(label = "goldGlow")
    val alpha by transition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.88f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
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
    val reduceMotion = rememberReduceMotion()
    val scale: Float
    val ringAlpha: Float
    if (reduceMotion) {
        scale = 1f
        ringAlpha = 0f
    } else {
        val pulse = rememberInfiniteTransition(label = "livePulse")
        scale = pulse.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.75f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "livePulseScale"
        ).value
        ringAlpha = pulse.animateFloat(
            initialValue = 0.60f,
            targetValue = 0.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "livePulseAlpha"
        ).value
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(14.dp)
    ) {
        if (ringAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .scale(scale)
                    .alpha(ringAlpha)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Box(
            modifier = Modifier
                .size(6.5.dp)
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
    positiveRatePercent: Float = 0f,
    totalCalls: Int = 0,
    activeRole: CrmUserRole,
    onOpenRoleSwitcher: () -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    val glowAlpha = rememberAnimatedGoldGlowAlpha()
    val shimmerOffset: Float
    val twinklePhase: Float
    if (reduceMotion) {
        shimmerOffset = -9999f
        twinklePhase = 0f
    } else {
        val heroAnim = rememberInfiniteTransition(label = "heroShimmer")
        shimmerOffset = heroAnim.animateFloat(
            initialValue = -320f,
            targetValue = 1280f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "heroShimmerOffset"
        ).value
        twinklePhase = heroAnim.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "twinklePhase"
        ).value
    }

    val animatedDealTotal by animateFloatAsState(
        targetValue = dealTotalLkr.toFloat(),
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 700, easing = FastOutSlowInEasing),
        label = "heroDealTotal"
    )
    val animatedDealsCount by animateIntAsState(
        targetValue = closedDealsCount,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 700, easing = FastOutSlowInEasing),
        label = "heroDealsCount"
    )
    val animatedWeight by animateFloatAsState(
        targetValue = totalWeightGrams.toFloat(),
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 700, easing = FastOutSlowInEasing),
        label = "heroWeight"
    )

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            GoldAccent.copy(alpha = glowAlpha),
            Color(0xFFF3E7C9),
            MaroonPrimary.copy(alpha = 0.25f),
            GoldAccent.copy(alpha = glowAlpha)
        )
    )

    val shimmerOverlay = Brush.linearGradient(
        colors = listOf(
            Color.Transparent,
            Color(0x16E8C252),
            Color.Transparent
        ),
        start = Offset(shimmerOffset, 0f),
        end = Offset(shimmerOffset + 340f, 340f)
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = SummaryCardSurface,
        shadowElevation = 2.dp,
        border = BorderStroke(width = 1.2.dp, brush = borderBrush),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFFFFFFF),
                            Color(0xFFFFFCF3),
                            Color(0xFFFAF0F4)
                        )
                    )
                )
                .background(shimmerOverlay)
        ) {
            // Subtle luxury gold facet sparkles drifting gently in corner
            Canvas(modifier = Modifier.matchParentSize()) {
                val specks = listOf(
                    Triple(0.86f, 0.18f, 3.0f),
                    Triple(0.92f, 0.34f, 2.0f),
                    Triple(0.76f, 0.12f, 1.8f),
                    Triple(0.08f, 0.84f, 2.2f),
                    Triple(0.18f, 0.90f, 1.6f)
                )
                specks.forEachIndexed { i, (fx, fy, r) ->
                    val pulse = 0.20f + 0.40f * ((sin(twinklePhase + i * 1.3f) + 1f) * 0.5f)
                    val cx = size.width * fx + cos(twinklePhase + i) * 2.5f
                    val cy = size.height * fy + sin(twinklePhase + i) * 2.5f
                    drawCircle(
                        color = GoldAccent.copy(alpha = pulse),
                        radius = r.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
                // Delicate luxury arc filigree behind right edge
                drawCircle(
                    color = GoldAccent.copy(alpha = 0.10f),
                    radius = size.width * 0.36f,
                    center = Offset(size.width * 0.98f, size.height * 0.08f),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(
                    color = MaroonPrimary.copy(alpha = 0.06f),
                    radius = size.width * 0.24f,
                    center = Offset(size.width * 0.98f, size.height * 0.08f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            Image(
                painter = painterResource(id = R.drawable.ranlanka_certified_stamp),
                contentDescription = "Ran Lanka Certified Stamp",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 10.dp)
                    .size(64.dp)
                    .rotate(-8f)
                    .alpha(0.24f)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Masthead row: Emblem + Brand Title + Role Switcher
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
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 1.2.dp,
                                        color = GoldAccent.copy(alpha = glowAlpha * 0.7f),
                                        shape = CircleShape
                                    )
                            )
                            Image(
                                painter = painterResource(id = R.drawable.ranlanka_logo),
                                contentDescription = "Ran Lanka Gem & Jewellery Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, GoldAccent, CircleShape)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "RAN LANKA",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    letterSpacing = 1.6.sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaroonPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Gem & Jewellery (Pvt) Ltd",
                                style = MaterialTheme.typography.labelSmall,
                                color = SummaryTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                LivePulseDot(color = LuxuryEmerald)
                                Text(
                                    text = "LIVE SUMMARY",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        letterSpacing = 0.8.sp
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = SummaryGoldText
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    Surface(
                        onClick = onOpenRoleSwitcher,
                        shape = RoundedCornerShape(999.dp),
                        color = SummarySoftMaroon,
                        border = BorderStroke(1.dp, MaroonPrimary.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("summary_role_switcher_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = "Switch CRM Role",
                                tint = MaroonPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = activeRole.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaroonPrimary,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaroonPrimary.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                GoldOrnamentDivider()

                // Primary Showcase: Animated Deal Volume + Conversion Gauge Ring
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "TOTAL DEAL VOLUME",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.0.sp),
                            color = SummaryTextMuted,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = FormatUtils.formatLkr(animatedDealTotal.toDouble()),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMono,
                                letterSpacing = (-0.5).sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaroonDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = periodDisplay,
                            style = MaterialTheme.typography.labelSmall,
                            color = SummaryGoldText,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    AnimatedConversionGauge(
                        percent = if (totalCalls > 0) positiveRatePercent else 0f,
                        label = "Positive",
                        accentColor = LuxuryEmerald,
                        size = 76.dp
                    )
                }

                // Clean hairline-separated KPI duo (Closed Deals & Gold Traded)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HeroMicroStat(
                        icon = Icons.Rounded.Verified,
                        text = "$animatedDealsCount Closed Deals",
                        tint = LuxuryEmerald,
                        bg = SummarySoftEmerald
                    )
                    HeroMicroStat(
                        icon = Icons.Rounded.Scale,
                        text = "${FormatUtils.formatWeight(animatedWeight.toDouble())} Gold Traded",
                        tint = SummaryGoldText,
                        bg = SummarySoftGold
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMicroStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color,
    bg: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(0.8.dp, tint.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.SemiBold,
                color = tint
            )
        }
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
            .padding(top = 6.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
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
        if (!badgeText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeColor.copy(alpha = 0.10f)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
        shape = RoundedCornerShape(18.dp),
        color = SummaryCardSurface,
        shadowElevation = if (isZero) 0.dp else 1.5.dp,
        border = BorderStroke(1.dp, SummaryHairlineGold),
        modifier = modifier
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = displayCount,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = if (isZero) SummaryTextMuted else accentColor
            )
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

@Composable
fun LuxuryCompanyBreakdownCard(
    company: CompanySummaryBreakdown,
    dateLabel: String,
    hideZeros: Boolean = true
) {
    val code = FormatUtils.extractCompanyCode(company.companyName)
    val (monogram, friendlyTitle, friendlySubtitle, brandTint) = when (code) {
        "RNLMLV" -> Quad("ML", "Mount Lavinia", "Ran Lanka • RNLMLV", MaroonPrimary)
        "RNLNWL" -> Quad("NW", "Nawala", "Ran Lanka • RNLNWL", MaroonPrimary)
        "CMG" -> Quad("CM", "Cash My Gold", "CMG • $dateLabel", SummaryGoldText)
        "JE" -> Quad("JE", "Jewell Exchange", "JE • $dateLabel", LuxuryBlue)
        "C4G" -> Quad("C4", "Cash For Gold", "C4G • $dateLabel", LuxuryOrange)
        "GB" -> Quad("GB", "Gold Brothers", "GB • $dateLabel", SummaryGoldText)
        "3CX" -> Quad("3C", "3CX VoIP Line", "3CX • $dateLabel", LuxuryEmerald)
        else -> Quad(code.take(2).uppercase(), company.companyName, dateLabel, MaroonPrimary)
    }

    val animatedVolume by animateFloatAsState(
        targetValue = company.dealVolumeLkr.toFloat(),
        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
        label = "companyDealVol"
    )
    val totalActivity = (company.positiveCalls + company.negativeCalls + company.enquiriesCalls).coerceAtLeast(1)
    val posFrac by animateFloatAsState(
        targetValue = company.positiveCalls.toFloat() / totalActivity,
        animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
        label = "posFrac"
    )
    val enqFrac by animateFloatAsState(
        targetValue = company.enquiriesCalls.toFloat() / totalActivity,
        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
        label = "enqFrac"
    )
    val negFrac by animateFloatAsState(
        targetValue = company.negativeCalls.toFloat() / totalActivity,
        animationSpec = tween(durationMillis = 760, easing = FastOutSlowInEasing),
        label = "negFrac"
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SummaryCardSurface,
        shadowElevation = 1.5.dp,
        border = BorderStroke(1.dp, SummaryHairlineGold),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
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
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(brandTint.copy(alpha = 0.11f))
                            .border(1.dp, brandTint.copy(alpha = 0.25f), CircleShape)
                    ) {
                        Text(
                            text = monogram,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = brandTint
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = friendlyTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SummaryTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = friendlySubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = SummaryTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!hideZeros || company.dealVolumeLkr > 0.0) {
                    Text(
                        text = FormatUtils.formatLkr(animatedVolume.toDouble()),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = if (company.dealVolumeLkr > 0.0) LuxuryEmerald else SummaryTextMuted,
                        maxLines = 1
                    )
                }
            }

            // Sleek animated call-mix hairline bar
            if (company.positiveCalls + company.negativeCalls + company.enquiriesCalls > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFFF2ECE3))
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
                if (!hideZeros || company.totalCalls > 0) add(Triple("Calls", company.totalCalls, SummaryTextPrimary))
                if (!hideZeros || company.positiveCalls > 0) add(Triple("Pos", company.positiveCalls, LuxuryEmerald))
                if (!hideZeros || company.enquiriesCalls > 0) add(Triple("Enq", company.enquiriesCalls, SummaryGoldText))
                if (!hideZeros || company.negativeCalls > 0) add(Triple("Neg", company.negativeCalls, LuxuryRoseRed))
                if (!hideZeros || company.appointments > 0) add(Triple("Appts", company.appointments, LuxuryBlue))
                if (!hideZeros || company.visits > 0) add(Triple("Visits", company.visits, LuxuryOrange))
                if (!hideZeros || company.closedBusiness > 0) add(Triple("Closed", company.closedBusiness, MaroonPrimary))
            }

            if (metrics.isNotEmpty()) {
                HorizontalDivider(color = SummaryDividerLight)
                val perRow = if (metrics.size <= 4) metrics.size else 4
                metrics.chunked(perRow).forEachIndexed { rowIdx, rowMetrics ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        rowMetrics.forEachIndexed { colIdx, (lbl, rawVal, color) ->
                            val animVal by animateIntAsState(
                                targetValue = rawVal,
                                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                                label = "coMetric"
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$animVal",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = if (rawVal == 0) SummaryTextMuted else color
                                )
                                Text(
                                    text = lbl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SummaryTextMuted,
                                    maxLines = 1
                                )
                            }
                            if (colIdx < rowMetrics.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(26.dp)
                                        .background(SummaryDividerLight)
                                )
                            }
                        }
                        repeat(perRow - rowMetrics.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    if (rowIdx < (metrics.size - 1) / perRow) {
                        HorizontalDivider(color = SummaryDividerLight.copy(alpha = 0.65f))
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

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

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
        shape = RoundedCornerShape(18.dp),
        color = SummaryCardSurface,
        border = BorderStroke(1.dp, SummaryHairlineGold),
        modifier = modifier
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = SummaryTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
