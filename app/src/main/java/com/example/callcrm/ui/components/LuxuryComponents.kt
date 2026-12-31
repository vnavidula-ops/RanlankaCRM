package com.example.callcrm.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.callcrm.ui.motion.RanLankaMotion
import com.example.callcrm.ui.motion.pressScale
import com.example.callcrm.ui.motion.rememberReduceMotion
import com.example.callcrm.ui.motion.rememberShakeOffsetPx
import com.example.callcrm.ui.theme.GlassBorderBottomDark
import com.example.callcrm.ui.theme.GlassBorderBottomLight
import com.example.callcrm.ui.theme.GlassBorderHighlightDark
import com.example.callcrm.ui.theme.GlassBorderHighlightLight
import com.example.callcrm.ui.theme.GlassBorderMidDark
import com.example.callcrm.ui.theme.GlassBorderMidLight
import com.example.callcrm.ui.theme.GlassDockFillDark
import com.example.callcrm.ui.theme.GlassDockFillLight
import com.example.callcrm.ui.theme.GlassFillBottomDark
import com.example.callcrm.ui.theme.GlassFillBottomLight
import com.example.callcrm.ui.theme.GlassFillTopDark
import com.example.callcrm.ui.theme.GlassFillTopLight
import com.example.callcrm.ui.theme.GlassInnerSheenDark
import com.example.callcrm.ui.theme.GlassInnerSheenLight
import com.example.callcrm.ui.theme.GlassOrbGoldDark
import com.example.callcrm.ui.theme.GlassOrbGoldLight
import com.example.callcrm.ui.theme.GlassOrbMaroonDark
import com.example.callcrm.ui.theme.GlassOrbMaroonLight
import com.example.callcrm.ui.theme.GlassOrbRoseDark
import com.example.callcrm.ui.theme.GlassOrbRoseLight
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.GoldBorderBottomDark
import com.example.callcrm.ui.theme.GoldBorderBottomLight
import com.example.callcrm.ui.theme.GoldBorderTopDark
import com.example.callcrm.ui.theme.GoldBorderTopLight
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.LocalIsDarkTheme
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonHeaderEnd
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.MaroonShadowTint
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusAmberBright
import com.example.callcrm.ui.theme.StatusBlue
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusGreenBright
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.ui.theme.StatusRedBright
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun brandAccentText(): Color = if (LocalIsDarkTheme.current) GoldBright else MaroonPrimary

@Composable
fun statusSuccessText(): Color = if (LocalIsDarkTheme.current) StatusGreenBright else StatusGreen

@Composable
fun statusWarningText(): Color = if (LocalIsDarkTheme.current) StatusAmberBright else StatusAmber

@Composable
fun statusErrorText(): Color = if (LocalIsDarkTheme.current) StatusRedBright else StatusRed

/**
 * Atmospheric brand background with slow-drifting Royal Maroon & Metallic Gold light orbs
 * so frosted glass cards reveal soft depth and refraction in both light and dark modes.
 */
@Composable
fun AmbientGlassBackground(
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val reduceMotion = rememberReduceMotion()
    val baseColor = MaterialTheme.colorScheme.background

    val phase = if (reduceMotion) {
        0f
    } else {
        val infinite = rememberInfiniteTransition(label = "ambientGlassOrbs")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2f * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orbPhase"
        ).value
    }

    val maroonOrb = if (isDark) GlassOrbMaroonDark else GlassOrbMaroonLight
    val goldOrb = if (isDark) GlassOrbGoldDark else GlassOrbGoldLight
    val roseOrb = if (isDark) GlassOrbRoseDark else GlassOrbRoseLight

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor)
    ) {
        val w = size.width
        val h = size.height
        val minDim = size.minDimension

        // Top-right drifting Royal Maroon orb
        val c1 = Offset(
            x = w * (0.86f + 0.08f * cos(phase)),
            y = h * (0.14f + 0.05f * sin(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(maroonOrb, Color.Transparent),
                center = c1,
                radius = minDim * 0.85f
            ),
            radius = minDim * 0.85f,
            center = c1
        )

        // Mid-left drifting Metallic Gold orb
        val c2 = Offset(
            x = w * (0.12f + 0.09f * sin(phase * 0.8f)),
            y = h * (0.46f + 0.06f * cos(phase * 0.8f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(goldOrb, Color.Transparent),
                center = c2,
                radius = minDim * 0.80f
            ),
            radius = minDim * 0.80f,
            center = c2
        )

        // Bottom-right warm Rose-Maroon orb anchoring the floating glass dock
        val c3 = Offset(
            x = w * (0.76f + 0.07f * cos(phase * 1.1f + 1.2f)),
            y = h * (0.86f + 0.04f * sin(phase * 1.1f + 1.2f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(roseOrb, Color.Transparent),
                center = c3,
                radius = minDim * 0.78f
            ),
            radius = minDim * 0.78f,
            center = c3
        )
    }
}

/**
 * Modern frosted glass card preserving Ran Lanka's Royal Maroon & Metallic Gold palette.
 * Features layered translucent glass fill, specular top-left rim border, delicate inner top sheen,
 * maroon-tinted ambient shadow, and tactile spring press scale.
 */
@Composable
fun GoldBorderCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    cornerRadius: Dp = 22.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val shape = RoundedCornerShape(cornerRadius)
    val fillBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(GlassFillTopDark, GlassFillBottomDark)
        } else {
            listOf(GlassFillTopLight, GlassFillBottomLight)
        }
    )
    val borderBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(GlassBorderHighlightDark, GlassBorderMidDark, GlassBorderBottomDark)
        } else {
            listOf(GlassBorderHighlightLight, GlassBorderMidLight, GlassBorderBottomLight)
        }
    )
    val innerSheenColor = if (isDark) GlassInnerSheenDark else GlassInnerSheenLight

    Box(
        modifier = modifier
            .shadow(
                elevation = if (isDark) 6.dp else 4.dp,
                shape = shape,
                ambientColor = MaroonShadowTint,
                spotColor = MaroonShadowTint
            )
            .clip(shape)
            .background(fillBrush)
            .border(width = 0.9.dp, brush = borderBrush, shape = shape)
            .then(if (onClick != null) Modifier.pressScale() else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        // Delicate top glass specular sheen line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = cornerRadius)
                .height(1.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, innerSheenColor, Color.Transparent)
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Centered low-opacity (4.5%) Ran Lanka logo watermark that never compromises readability.
 */
@Composable
fun AnimatedBackgroundWatermark(
    modifier: Modifier = Modifier
) {
    val reduceMotion = rememberReduceMotion()
    val alphaValue = if (reduceMotion) {
        0.045f
    } else {
        val infinite = rememberInfiniteTransition(label = "wmBreath")
        infinite.animateFloat(
            initialValue = 0.038f,
            targetValue = 0.056f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wmAlpha"
        ).value
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(id = R.drawable.ranlanka_watermark),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .graphicsLayer { alpha = alphaValue }
        )
    }
}

/**
 * Compact stat card with smooth 700ms count-up animation.
 */
@Composable
fun StatCard(
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
    valuePrefix: String = "",
    valueSuffix: String = "",
    icon: ImageVector? = null,
    accentColor: Color = MaroonPrimary,
    onClick: (() -> Unit)? = null
) {
    val reduceMotion = rememberReduceMotion()
    val animatedVal by animateIntAsState(
        targetValue = value,
        animationSpec = if (reduceMotion) {
            tween(0)
        } else {
            tween(durationMillis = RanLankaMotion.COUNT_UP_DURATION_MS, easing = FastOutSlowInEasing)
        },
        label = "statCountUp_$label"
    )

    GoldBorderCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "$valuePrefix$animatedVal$valueSuffix",
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Clean luxury section header with optional subtitle and pill badge.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badgeText: String? = null,
    badgeColor: Color = MaroonPrimary
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!badgeText.isNullOrBlank()) {
            StatusChip(text = badgeText, tint = badgeColor)
        }
    }
}

/**
 * Soft-tinted rounded pill chip for call types, statuses, and counts.
 */
@Composable
fun StatusChip(
    text: String,
    tint: Color = MaroonPrimary,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val isDark = LocalIsDarkTheme.current
    val bgAlpha = if (isDark) 0.24f else 0.13f
    val textColor = if (isDark && tint == MaroonPrimary) GoldBright else tint
    val pillBorder = Brush.linearGradient(
        listOf(
            if (isDark) GlassBorderHighlightDark else Color.White.copy(alpha = 0.72f),
            tint.copy(alpha = 0.34f)
        )
    )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = bgAlpha),
        border = BorderStroke(0.8.dp, pillBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun statusTintForLabel(status: String): Color {
    val s = status.trim().lowercase()
    return when {
        s.contains("closed") -> StatusGreen
        s.contains("overdue") || s.contains("cancel") || s.contains("wrong") || s.contains("not interest") -> StatusRed
        s.contains("will come") || s.contains("appoint") || s.contains("follow") -> GoldAccent
        s.contains("visited") || s.contains("price") || s.contains("positive") -> StatusBlue
        s.contains("resched") || s.contains("pending") -> StatusAmber
        else -> MaroonPrimary
    }
}

/**
 * Gold-tinted shimmer skeleton placeholder for smooth loading states.
 */
@Composable
fun ShimmerSkeleton(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp
) {
    val isDark = LocalIsDarkTheme.current
    val baseColor = if (isDark) Color(0xFF2E1724) else Color(0xFFF3EAE0)
    val highlightColor = if (isDark) Color(0xFF472C1E) else Color(0xFFFAF2DF)
    val reduceMotion = rememberReduceMotion()

    val shift = if (reduceMotion) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "goldShimmer")
        transition.animateFloat(
            initialValue = -0.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmerShift"
        ).value
    }

    val brush = Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(shift * 600f, 0f),
        end = Offset((shift + 0.6f) * 600f, 200f)
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush)
    )
}

/**
 * Calm, minimal empty state with luxury diamond emblem and friendly copy.
 */
@Composable
fun EmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Diamond,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(GoldBright.copy(alpha = 0.28f), MaroonPrimary.copy(alpha = 0.10f))
                    )
                )
                .border(1.dp, GoldAccent.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = GoldAccent,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(Modifier.height(4.dp))
            PrimaryButton(
                text = actionLabel,
                onClick = onAction
            )
        }
    }
}

enum class PrimaryButtonState { IDLE, LOADING, SUCCESS }

/**
 * Luxury maroon primary button that morphs smoothly between Idle -> Spinner -> Self-drawing checkmark.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    state: PrimaryButtonState = PrimaryButtonState.IDLE,
    icon: ImageVector? = null
) {
    val reduceMotion = rememberReduceMotion()
    val checkProgress = remember { Animatable(0f) }

    LaunchedEffect(state) {
        if (state == PrimaryButtonState.SUCCESS) {
            if (reduceMotion) {
                checkProgress.snapTo(1f)
            } else {
                checkProgress.snapTo(0f)
                checkProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                )
            }
        } else {
            checkProgress.snapTo(0f)
        }
    }

    val containerColor by animateColorAsState(
        targetValue = when (state) {
            PrimaryButtonState.SUCCESS -> StatusGreen
            else -> MaroonPrimary
        },
        animationSpec = RanLankaMotion.defaultTween(220),
        label = "btnColor"
    )

    Button(
        onClick = onClick,
        enabled = enabled && state != PrimaryButtonState.LOADING,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = Color.White
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .pressScale(enabled = enabled && state == PrimaryButtonState.IDLE)
    ) {
        when (state) {
            PrimaryButtonState.LOADING -> {
                CircularProgressIndicator(
                    color = GoldBright,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp)
                )
            }
            PrimaryButtonState.SUCCESS -> {
                Canvas(modifier = Modifier.size(22.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.2f, size.height * 0.52f)
                        lineTo(size.width * 0.43f, size.height * 0.76f)
                        lineTo(size.width * 0.82f, size.height * 0.28f)
                    }
                    val dst = Path()
                    val measure = PathMeasure()
                    measure.setPath(path, false)
                    measure.getSegment(0f, measure.length * checkProgress.value, dst, true)
                    drawPath(
                        path = dst,
                        color = Color.White,
                        style = Stroke(
                            width = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
            PrimaryButtonState.IDLE -> {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = GoldBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Outlined input field with soft gold focus glow and short horizontal shake on validation errors.
 */
@Composable
fun GoldTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    errorText: String? = null,
    errorShakeKey: Int = 0,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shakePx = rememberShakeOffsetPx(errorShakeKey)
    val glowBorderWidth by animateDpAsState(
        targetValue = if (isFocused) 2.dp else 1.dp,
        animationSpec = RanLankaMotion.defaultTween(180),
        label = "goldFocusGlow"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = shakePx }
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            isError = !errorText.isNullOrBlank(),
            singleLine = singleLine,
            keyboardOptions = keyboardOptions,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            interactionSource = interactionSource,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = GoldAccent,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                focusedLabelColor = GoldAccent,
                cursorColor = MaroonPrimary,
                errorBorderColor = StatusRed,
                errorLabelColor = StatusRed,
                focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = if (isFocused && errorText.isNullOrBlank()) glowBorderWidth else 0.dp,
                    color = if (isFocused && errorText.isNullOrBlank()) GoldBright.copy(alpha = 0.28f) else Color.Transparent,
                    shape = RoundedCornerShape(14.dp)
                )
        )
        if (!errorText.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = errorText,
                style = MaterialTheme.typography.labelSmall,
                color = StatusRed,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

/**
 * Animated circular target ring filling with a Maroon -> Gold gradient sweep.
 */
@Composable
fun TargetRing(
    progress: Float,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    strokeWidth: Dp = 8.dp
) {
    val reduceMotion = rememberReduceMotion()
    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = if (reduceMotion) {
            tween(0)
        } else {
            tween(durationMillis = RanLankaMotion.COUNT_UP_DURATION_MS, easing = FastOutSlowInEasing)
        },
        label = "targetRingProgress"
    )
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val pct = (animatedProgress * 100f).roundToInt()

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (animatedProgress > 0.001f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(MaroonPrimary, GoldAccent, GoldBright, MaroonPrimary)
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

private data class GoldParticle(
    val angleRad: Float,
    val speed: Float,
    val radius: Float,
    val isCoin: Boolean,
    val color: Color
)

/**
 * Deal Closed gold coins & sparkles burst overlay (1.2s, auto-dismisses cleanly).
 */
@Composable
fun CelebrationOverlay(
    visible: Boolean,
    customerName: String = "",
    amountLabel: String = "",
    onFinished: () -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    var burstProgress by remember { mutableFloatStateOf(0f) }

    val particles = remember {
        val rng = Random(42)
        val palette = listOf(GoldBright, GoldAccent, Color(0xFFFFE599), MaroonPrimary)
        List(28) { idx ->
            GoldParticle(
                angleRad = ((idx.toFloat() / 28f) * 2f * Math.PI.toFloat()) + (rng.nextFloat() - 0.5f) * 0.2f,
                speed = 0.45f + rng.nextFloat() * 0.85f,
                radius = if (idx % 2 == 0) 6f + rng.nextFloat() * 5f else 3f + rng.nextFloat() * 3f,
                isCoin = idx % 2 == 0,
                color = palette[idx % palette.size]
            )
        }
    }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        if (reduceMotion) {
            burstProgress = 1f
            delay(900L)
            onFinished()
            return@LaunchedEffect
        }
        val anim = Animatable(0f)
        anim.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = RanLankaMotion.CELEBRATION_DURATION_MS.toInt(),
                easing = FastOutSlowInEasing
            )
        ) {
            burstProgress = value
        }
        delay(250L)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.85f),
        exit = fadeOut(tween(220)) + scaleOut(tween(200), targetScale = 0.92f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onFinished
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxDist = size.minDimension * 0.42f
                val fade = (1f - burstProgress).coerceIn(0f, 1f)
                particles.forEach { p ->
                    val dist = maxDist * p.speed * burstProgress
                    val x = cx + cos(p.angleRad) * dist
                    val y = cy + sin(p.angleRad) * dist + (burstProgress * burstProgress * 90f)
                    if (p.isCoin) {
                        drawCircle(
                            color = p.color.copy(alpha = fade),
                            radius = p.radius.dp.toPx(),
                            center = Offset(x, y)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = fade * 0.55f),
                            radius = (p.radius * 0.45f).dp.toPx(),
                            center = Offset(x - 1.5.dp.toPx(), y - 1.5.dp.toPx())
                        )
                    } else {
                        drawCircle(
                            color = p.color.copy(alpha = fade),
                            radius = p.radius.dp.toPx(),
                            center = Offset(x, y)
                        )
                    }
                }
            }

            GoldBorderCard(
                modifier = Modifier
                    .fillMaxWidth(0.82f)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 22.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(GoldBright, GoldAccent))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Diamond,
                            contentDescription = "Deal Closed",
                            tint = MaroonDark,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Deal Closed!",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = brandAccentText()
                    )
                    if (customerName.isNotBlank()) {
                        Text(
                            text = customerName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (amountLabel.isNotBlank()) {
                        Text(
                            text = amountLabel,
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = statusSuccessText()
                        )
                    }
                    Text(
                        text = "Saved to CRM • syncing live",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Gentle pulsing notification bell with red count badge for due follow-ups.
 */
@Composable
fun PulsingBellButton(
    dueCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = GoldBright
) {
    val reduceMotion = rememberReduceMotion()
    val pulseScale = if (dueCount > 0 && !reduceMotion) {
        val infinite = rememberInfiniteTransition(label = "bellPulse")
        infinite.animateFloat(
            initialValue = 1f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bellScale"
        ).value
    } else {
        1f
    }

    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .testTag("header_followups_bell")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (dueCount > 0) Icons.Rounded.Notifications else Icons.Outlined.Notifications,
                contentDescription = if (dueCount > 0) "$dueCount follow-ups due" else "Follow-ups",
                tint = tint,
                modifier = Modifier
                    .size(23.dp)
                    .graphicsLayer {
                        scaleX = pulseScale
                        scaleY = pulseScale
                    }
            )
            if (dueCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 5.dp, y = (-4).dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(StatusRed)
                        .border(1.dp, MaroonDark, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (dueCount > 9) "9+" else "$dueCount",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

data class LuxuryNavTab(
    val key: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

/**
 * Floating frosted glass bottom navigation dock with sliding Royal Maroon pill indicator,
 * specular glass rim, selected icon spring bounce, and smooth label fade.
 */
@Composable
fun LuxuryBottomNavBar(
    tabs: List<LuxuryNavTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val reduceMotion = rememberReduceMotion()
    val dockShape = RoundedCornerShape(26.dp)
    val dockFill = if (isDark) GlassDockFillDark else GlassDockFillLight
    val dockBorder = Brush.linearGradient(
        colors = if (isDark) {
            listOf(GlassBorderHighlightDark, GoldBright.copy(alpha = 0.36f), GlassBorderBottomDark)
        } else {
            listOf(GlassBorderHighlightLight, GoldAccent.copy(alpha = 0.45f), GlassBorderBottomLight)
        }
    )
    val innerSheenColor = if (isDark) GlassInnerSheenDark else GlassInnerSheenLight

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (isDark) 16.dp else 12.dp,
                    shape = dockShape,
                    ambientColor = MaroonShadowTint,
                    spotColor = MaroonPrimary.copy(alpha = if (isDark) 0.32f else 0.18f)
                )
                .clip(dockShape)
                .background(dockFill)
                .border(1.dp, dockBorder, dockShape)
        ) {
            // Subtle top specular glass hairline along the dock
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp)
                    .height(1.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, innerSheenColor, Color.Transparent)
                        )
                    )
            )
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .height(56.dp)
            ) {
                val count = tabs.size.coerceAtLeast(1)
                val slotWidth = maxWidth / count
                val slotWidthPx = with(LocalDensity.current) { slotWidth.toPx() }
                val animatedOffsetPx by animateFloatAsState(
                    targetValue = selectedIndex * slotWidthPx,
                    animationSpec = if (reduceMotion) tween(0) else RanLankaMotion.snappySpring(),
                    label = "pillIndicatorOffset"
                )

                // Sliding refined burgundy-magenta active pill with subtle gold rim
                Box(
                    modifier = Modifier
                        .offset { IntOffset(animatedOffsetPx.roundToInt(), 0) }
                        .width(slotWidth)
                        .height(56.dp)
                        .padding(horizontal = 3.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (isDark) {
                                Brush.linearGradient(listOf(MaroonDark, MaroonPrimary))
                            } else {
                                Brush.linearGradient(listOf(MaroonDark, MaroonPrimary))
                            }
                        )
                        .border(0.85.dp, GoldAccent.copy(alpha = if (isDark) 0.72f else 0.58f), RoundedCornerShape(18.dp))
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    tabs.forEachIndexed { idx, tab ->
                        val isSelected = idx == selectedIndex
                        val bounceScale = remember { Animatable(1f) }
                        LaunchedEffect(isSelected) {
                            if (isSelected && !reduceMotion) {
                                bounceScale.snapTo(1f)
                                bounceScale.animateTo(1.10f, tween(95, easing = FastOutSlowInEasing))
                                bounceScale.animateTo(1f, RanLankaMotion.snappySpring())
                            } else {
                                bounceScale.snapTo(1f)
                            }
                        }

                        val iconTint by animateColorAsState(
                            targetValue = if (isSelected) GoldBright else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = RanLankaMotion.defaultTween(180),
                            label = "navIconTint_$idx"
                        )
                        val labelAlpha by animateFloatAsState(
                            targetValue = if (isSelected) 1f else 0.72f,
                            animationSpec = RanLankaMotion.defaultTween(180),
                            label = "navLabelAlpha_$idx"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onSelect(idx) }
                                )
                                .testTag("nav_${tab.key}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                    tint = iconTint,
                                    modifier = Modifier
                                        .size(21.dp)
                                        .graphicsLayer {
                                            scaleX = bounceScale.value
                                            scaleY = bounceScale.value
                                        }
                                )
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.graphicsLayer { alpha = labelAlpha }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Brief luxury splash overlay where the Ran Lanka logo scales in with a gold glow halo, then fades out.
 */
@Composable
fun LuxurySplashOverlay(
    isReady: Boolean = true,
    onFinished: () -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    val currentIsReady by rememberUpdatedState(isReady)
    val scale = remember { Animatable(if (reduceMotion) 1f else 0.72f) }
    val alpha = remember { Animatable(1f) }
    val glowAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            delay(220L)
            withTimeoutOrNull(4_000L) {
                snapshotFlow { currentIsReady }.first { it }
            }
            onFinished()
            return@LaunchedEffect
        }
        glowAlpha.animateTo(0.85f, tween(420, easing = FastOutSlowInEasing))
        scale.animateTo(1f, RanLankaMotion.defaultSpring())
        withTimeoutOrNull(4_000L) {
            snapshotFlow { currentIsReady }.first { it }
        }
        delay(180L)
        alpha.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha.value }
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF180A12), MaroonDark, Color(0xFF3E0A26))
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(136.dp)
                        .graphicsLayer {
                            this.alpha = glowAlpha.value
                            scaleX = scale.value
                            scaleY = scale.value
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(GoldBright.copy(alpha = 0.55f), Color.Transparent)
                            )
                        )
                )
                Image(
                    painter = painterResource(id = R.drawable.ranlanka_logo),
                    contentDescription = "Ran Lanka CRM",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(96.dp)
                        .graphicsLayer {
                            scaleX = scale.value
                            scaleY = scale.value
                        }
                        .clip(CircleShape)
                        .border(2.dp, GoldBright, CircleShape)
                )
            }
            Text(
                text = "RAN LANKA CRM",
                style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 2.4.sp),
                fontWeight = FontWeight.Bold,
                color = GoldBright
            )
            Text(
                text = "Gem & Jewellery (Pvt) Ltd",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.78f)
            )
        }
    }
}

data class SpeedDialItem(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val onClick: () -> Unit
)

/**
 * Floating speed-dial FAB that fans out into mini labeled action pills (Call / Walk-In / Follow-Up).
 */
@Composable
fun SpeedDialFab(
    expanded: Boolean,
    onToggle: () -> Unit,
    items: List<SpeedDialItem>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val isDark = LocalIsDarkTheme.current
        items.forEachIndexed { idx, item ->
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(180, delayMillis = idx * 40)) +
                    slideInVertically(RanLankaMotion.snappySpring()) { it / 2 } +
                    scaleIn(RanLankaMotion.snappySpring(), initialScale = 0.78f),
                exit = fadeOut(tween(120)) +
                    slideOutVertically(tween(120)) { it / 2 } +
                    scaleOut(tween(120), targetScale = 0.78f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isDark) GlassDockFillDark else GlassDockFillLight,
                        shadowElevation = 6.dp,
                        border = BorderStroke(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                if (isDark) listOf(GlassBorderHighlightDark, GoldAccent.copy(alpha = 0.45f))
                                else listOf(GlassBorderHighlightLight, GoldAccent.copy(alpha = 0.55f))
                            )
                        ),
                        modifier = Modifier
                            .clickable {
                                onToggle()
                                item.onClick()
                            }
                            .pressScale()
                    ) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                    SmallFloatingActionButton(
                        onClick = {
                            onToggle()
                            item.onClick()
                        },
                        containerColor = MaroonPrimary,
                        contentColor = GoldBright,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                            .testTag(item.testTag)
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onToggle,
            shape = CircleShape,
            containerColor = MaroonPrimary,
            contentColor = GoldBright,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
            modifier = Modifier
                .size(56.dp)
                .border(1.dp, GoldBright.copy(alpha = 0.5f), CircleShape)
                .pressScale()
                .testTag("speed_dial_fab")
        ) {
            val rotation by animateFloatAsState(
                targetValue = if (expanded) 45f else 0f,
                animationSpec = RanLankaMotion.defaultSpring(),
                label = "fabRotate"
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.Close else Icons.Rounded.Add,
                contentDescription = if (expanded) "Close quick actions" else "Quick add",
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer { rotationZ = rotation }
            )
        }
    }
}
