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
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.LocalIsDarkTheme
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.ObsidianBackground
import com.example.callcrm.ui.theme.StatusGreenBright
import com.example.callcrm.ui.theme.StatusRedBright
import com.example.callcrm.ui.theme.TextPrimaryDark
import com.example.callcrm.ui.theme.TextSecondaryDark
import com.example.callcrm.ui.theme.VelvetSurface
import com.example.callcrm.util.CompanySummaryBreakdown
import com.example.callcrm.util.FormatUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Legacy light-mode token aliases kept for backwards compatibility
val SummaryLightPageBg = Color(0xFFFAF7F2)
val LuxuryObsidianCardBg = Color(0xD8FFFFFF)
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

// Theme-aware Summary palette (matches exact Ran Lanka dark obsidian burgundy spec in Dark mode)
@Composable fun summaryPageBg(): Color = if (LocalIsDarkTheme.current) ObsidianBackground else Color(0xFFFAF6F0)
@Composable fun summaryCardSurface(): Color = if (LocalIsDarkTheme.current) VelvetSurface else Color(0xF5FFFFFF)
@Composable fun summaryCardSurfaceAlt(): Color = if (LocalIsDarkTheme.current) Color(0xFF311624) else Color(0xFFFAF5EC)
@Composable fun summaryHairlineGold(): Color = if (LocalIsDarkTheme.current) Color(0x47C59B27) else Color(0xCCE3D2B6)
@Composable fun summaryDivider(): Color = if (LocalIsDarkTheme.current) Color(0x28D8C7B5) else Color(0xFFEDE4D8)
@Composable fun summaryTrack(): Color = if (LocalIsDarkTheme.current) Color(0xFF3C1D2D) else Color(0xFFEFE7DB)
@Composable fun summaryTextPrimary(): Color = if (LocalIsDarkTheme.current) TextPrimaryDark else Color(0xFF1E171B)
@Composable fun summaryTextMuted(): Color = if (LocalIsDarkTheme.current) TextSecondaryDark else Color(0xFF6B5962)
@Composable fun summaryGoldText(): Color = if (LocalIsDarkTheme.current) GoldBright else Color(0xFF8C630A)
@Composable fun summarySoftMaroon(): Color = if (LocalIsDarkTheme.current) MaroonDark else Color(0xFFF7EEF2)
@Composable fun summarySoftGold(): Color = if (LocalIsDarkTheme.current) Color(0xFF33250B) else Color(0xFFFDF5DF)
@Composable fun summarySoftEmerald(): Color = if (LocalIsDarkTheme.current) Color(0xFF123021) else Color(0xFFE9F6F0)
@Composable fun summaryEmerald(): Color = if (LocalIsDarkTheme.current) StatusGreenBright else LuxuryEmerald
@Composable fun summaryRoseRed(): Color = if (LocalIsDarkTheme.current) StatusRedBright else LuxuryRoseRed
@Composable fun summaryBlue(): Color = if (LocalIsDarkTheme.current) Color(0xFF7CB4FF) else LuxuryBlue
@Composable fun summaryOrange(): Color = if (LocalIsDarkTheme.current) Color(0xFFF5A962) else LuxuryOrange
@Composable fun summaryMaroonText(): Color = if (LocalIsDarkTheme.current) GoldBright else MaroonPrimary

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

    val isDark = LocalIsDarkTheme.current
    val emerald = summaryEmerald()
    val goldText = summaryGoldText()
    val textPrimary = summaryTextPrimary()
    val textMuted = summaryTextMuted()
    val cardBg = summaryCardSurface()

    val borderBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(
                GoldAccent.copy(alpha = 0.62f),
                GoldBright.copy(alpha = 0.25f),
                MaroonPrimary.copy(alpha = 0.45f),
                GoldAccent.copy(alpha = 0.55f)
            )
        } else {
            listOf(
                GoldAccent.copy(alpha = glowAlpha),
                Color(0xFFF3E7C9),
                MaroonPrimary.copy(alpha = 0.22f),
                GoldAccent.copy(alpha = glowAlpha)
            )
        }
    )

    val shimmerOverlay = Brush.linearGradient(
        colors = listOf(
            Color.Transparent,
            if (isDark) Color(0x0EC59B27) else Color(0x14E8C252),
            Color.Transparent
        ),
        start = Offset(shimmerOffset, 0f),
        end = Offset(shimmerOffset + 340f, 340f)
    )

    val heroGradient = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF2E1220),
                Color(0xFF29121E),
                Color(0xFF3E0F1D)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFFFFFFF),
                Color(0xFFFFFCF3),
                Color(0xFFFAF0F4)
            )
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cardBg,
        shadowElevation = if (isDark) 4.dp else 2.dp,
        border = BorderStroke(width = 1.dp, brush = borderBrush),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroGradient)
                .background(shimmerOverlay)
        ) {
            // Restrained gold filigree arc behind top-right corner
            Canvas(modifier = Modifier.matchParentSize()) {
                val specks = listOf(
                    Triple(0.88f, 0.22f, 2.0f),
                    Triple(0.93f, 0.40f, 1.5f),
                    Triple(0.10f, 0.88f, 1.6f)
                )
                specks.forEachIndexed { i, (fx, fy, r) ->
                    val pulse = 0.14f + 0.24f * ((sin(twinklePhase + i * 1.3f) + 1f) * 0.5f)
                    val cx = size.width * fx + cos(twinklePhase + i) * 2f
                    val cy = size.height * fy + sin(twinklePhase + i) * 2f
                    drawCircle(
                        color = GoldAccent.copy(alpha = pulse),
                        radius = r.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
                drawCircle(
                    color = GoldAccent.copy(alpha = if (isDark) 0.12f else 0.10f),
                    radius = size.width * 0.34f,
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
                    .size(58.dp)
                    .rotate(-8f)
                    .alpha(if (isDark) 0.16f else 0.22f)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top utility row: Live pulse pill + Role Switcher (prevents crowding company title)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = summarySoftGold(),
                        border = BorderStroke(0.75.dp, GoldAccent.copy(alpha = 0.32f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            LivePulseDot(color = emerald)
                            Text(
                                text = "LIVE SUMMARY",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    letterSpacing = 0.9.sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = goldText
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenRoleSwitcher,
                        shape = RoundedCornerShape(999.dp),
                        color = if (isDark) MaroonDark else summarySoftMaroon(),
                        border = BorderStroke(0.9.dp, if (isDark) GoldAccent.copy(alpha = 0.45f) else MaroonPrimary.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScale()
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
                                tint = if (isDark) GoldBright else MaroonPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = activeRole.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) Color.White else MaroonPrimary,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = if (isDark) GoldBright.copy(alpha = 0.85f) else MaroonPrimary.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Full-width Logo & Complete Company Name (never truncated!)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(13.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ranlanka_logo),
                        contentDescription = "Ran Lanka Gem & Jewellery Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, GoldAccent, CircleShape)
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "RAN LANKA",
                            style = MaterialTheme.typography.titleMedium.copy(
                                letterSpacing = 1.8.sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) GoldBright else MaroonPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "Gem & Jewellery (Pvt) Ltd",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = textMuted,
                            maxLines = 2
                        )
                    }
                }

                GoldOrnamentDivider()

                // Primary Showcase: Prominent Deal Volume + Conversion Gauge Ring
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
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                            color = textMuted,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = FormatUtils.formatLkr(animatedDealTotal.toDouble()),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMono,
                                letterSpacing = (-0.4).sp,
                                fontSize = 26.sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) Color.White else MaroonDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = periodDisplay,
                            style = MaterialTheme.typography.labelSmall,
                            color = goldText,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    AnimatedConversionGauge(
                        percent = if (totalCalls > 0) positiveRatePercent else 0f,
                        label = "Positive",
                        accentColor = emerald,
                        size = 78.dp
                    )
                }

                // Clean KPI chips (Closed Deals & Gold Traded)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HeroMicroStat(
                        icon = Icons.Rounded.Verified,
                        text = "$animatedDealsCount Closed Deals",
                        tint = emerald,
                        bg = summarySoftEmerald()
                    )
                    HeroMicroStat(
                        icon = Icons.Rounded.Scale,
                        text = "${FormatUtils.formatWeight(animatedWeight.toDouble())} Gold Traded",
                        tint = goldText,
                        bg = summarySoftGold()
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
    badgeColor: Color = summaryMaroonText()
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
                color = summaryTextPrimary()
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = summaryTextMuted()
                )
            }
        }
        if (!badgeText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeColor.copy(alpha = 0.14f),
                border = BorderStroke(0.75.dp, badgeColor.copy(alpha = 0.30f))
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
    val muted = summaryTextMuted()
    val primary = summaryTextPrimary()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = summaryCardSurface(),
        shadowElevation = if (isZero) 0.dp else 2.dp,
        border = BorderStroke(0.9.dp, summaryHairlineGold()),
        modifier = modifier
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = displayCount,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = if (isZero) muted else accentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isZero) muted else primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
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
    val maroonTxt = summaryMaroonText()
    val goldTxt = summaryGoldText()
    val emerald = summaryEmerald()
    val roseRed = summaryRoseRed()
    val blue = summaryBlue()
    val orange = summaryOrange()
    val textPrimary = summaryTextPrimary()
    val textMuted = summaryTextMuted()
    val divider = summaryDivider()
    val track = summaryTrack()

    val code = FormatUtils.extractCompanyCode(company.companyName)
    val (monogram, friendlyTitle, friendlySubtitle, brandTint) = when (code) {
        "RNLMLV" -> Quad("ML", "Mount Lavinia", "Ran Lanka • RNLMLV", maroonTxt)
        "RNLNWL" -> Quad("NW", "Nawala", "Ran Lanka • RNLNWL", maroonTxt)
        "CMG" -> Quad("CM", "Cash My Gold", "CMG • $dateLabel", goldTxt)
        "JE" -> Quad("JE", "Jewell Exchange", "JE • $dateLabel", blue)
        "C4G" -> Quad("C4", "Cash For Gold", "C4G • $dateLabel", orange)
        "GB" -> Quad("GB", "Gold Brothers", "GB • $dateLabel", goldTxt)
        "3CX" -> Quad("3C", "3CX VoIP Line", "3CX • $dateLabel", emerald)
        else -> Quad(code.take(2).uppercase(), company.companyName, dateLabel, maroonTxt)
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
        color = summaryCardSurface(),
        shadowElevation = 2.dp,
        border = BorderStroke(0.9.dp, summaryHairlineGold()),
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
                            .background(brandTint.copy(alpha = 0.14f))
                            .border(1.dp, brandTint.copy(alpha = 0.30f), CircleShape)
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
                            color = textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = friendlySubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = textMuted,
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
                        color = if (company.dealVolumeLkr > 0.0) emerald else textMuted,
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
                        .background(track)
                ) {
                    if (posFrac > 0.005f) {
                        Box(
                            modifier = Modifier
                                .weight(posFrac)
                                .fillMaxHeight()
                                .background(emerald)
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
                                .background(roseRed)
                        )
                    }
                }
            }

            val metrics = buildList {
                if (!hideZeros || company.totalCalls > 0) add(Triple("Calls", company.totalCalls, textPrimary))
                if (!hideZeros || company.positiveCalls > 0) add(Triple("Pos", company.positiveCalls, emerald))
                if (!hideZeros || company.enquiriesCalls > 0) add(Triple("Enq", company.enquiriesCalls, goldTxt))
                if (!hideZeros || company.negativeCalls > 0) add(Triple("Neg", company.negativeCalls, roseRed))
                if (!hideZeros || company.appointments > 0) add(Triple("Appts", company.appointments, blue))
                if (!hideZeros || company.visits > 0) add(Triple("Visits", company.visits, orange))
                if (!hideZeros || company.closedBusiness > 0) add(Triple("Closed", company.closedBusiness, maroonTxt))
            }

            if (metrics.isNotEmpty()) {
                HorizontalDivider(color = divider)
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
                                    color = if (rawVal == 0) textMuted else color
                                )
                                Text(
                                    text = lbl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textMuted,
                                    maxLines = 1
                                )
                            }
                            if (colIdx < rowMetrics.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(26.dp)
                                        .background(divider)
                                )
                            }
                        }
                        repeat(perRow - rowMetrics.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    if (rowIdx < (metrics.size - 1) / perRow) {
                        HorizontalDivider(color = divider.copy(alpha = 0.65f))
                    }
                }
            } else {
                Text(
                    text = "No activity recorded in this period.",
                    style = MaterialTheme.typography.bodySmall,
                    color = textMuted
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
    val textMuted = summaryTextMuted()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = summaryCardSurface(),
        border = BorderStroke(0.9.dp, summaryHairlineGold()),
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
                color = textMuted,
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
                color = textMuted,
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
