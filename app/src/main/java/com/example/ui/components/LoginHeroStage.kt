package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import com.example.ui.theme.appStringResource as stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.ui.theme.DuneTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

@Immutable
private data class ShowcaseCardSpec(
    val titleRes: Int,
    val subtitleRes: Int,
    val accentColor: Color,
    val secondaryColor: Color,
    val tertiaryColor: Color,
    val visualKind: ShowcaseVisualKind,
    val baseRotationDeg: Float,
    val driftXFraction: Float
)

private enum class ShowcaseVisualKind { CODE, TASKS, CONNECTORS, THINK }

private val ShowcaseCards = listOf(
    ShowcaseCardSpec(
        titleRes = R.string.login_card_code_title,
        subtitleRes = R.string.login_card_code_sub,
        accentColor = Color(0xFF3B82F6),
        secondaryColor = Color(0xFF10B981),
        tertiaryColor = Color(0xFFF59E0B),
        visualKind = ShowcaseVisualKind.CODE,
        baseRotationDeg = -3.2f,
        driftXFraction = -0.05f
    ),
    ShowcaseCardSpec(
        titleRes = R.string.login_card_tasks_title,
        subtitleRes = R.string.login_card_tasks_sub,
        accentColor = Color(0xFF22C55E),
        secondaryColor = Color(0xFF6366F1),
        tertiaryColor = Color(0xFFEC4899),
        visualKind = ShowcaseVisualKind.TASKS,
        baseRotationDeg = 2.8f,
        driftXFraction = 0.05f
    ),
    ShowcaseCardSpec(
        titleRes = R.string.login_card_connectors_title,
        subtitleRes = R.string.login_card_connectors_sub,
        accentColor = Color(0xFFC29B6B),
        secondaryColor = Color(0xFF0EA5E9),
        tertiaryColor = Color(0xFFF97316),
        visualKind = ShowcaseVisualKind.CONNECTORS,
        baseRotationDeg = -2.4f,
        driftXFraction = -0.04f
    ),
    ShowcaseCardSpec(
        titleRes = R.string.login_card_think_title,
        subtitleRes = R.string.login_card_think_sub,
        accentColor = Color(0xFF8B5CF6),
        secondaryColor = Color(0xFFC29B6B),
        tertiaryColor = Color(0xFF14B8A6),
        visualKind = ShowcaseVisualKind.THINK,
        baseRotationDeg = 3.0f,
        driftXFraction = 0.04f
    )
)

/**
 * Animated minimalist hero stage inspired by tactile organic brand onboarding:
 * floating capability cards rise smoothly one after another from behind a gently morphing
 * Dune camel emblem, fading softly upward as the next card emerges.
 */
@Composable
fun LoginHeroStage(
    fontFamily: FontFamily,
    stageHeight: Dp,
    badgeSize: Dp,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "dune_login_stage")
    // Continuous normalized phase [0, ShowcaseCards.size) so cards loop seamlessly with zero jump.
    val cycleProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = ShowcaseCards.size.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "login_card_cycle"
    )
    val blobPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "login_blob_phase"
    )

    val density = LocalDensity.current
    val stageHeightPx = with(density) { stageHeight.toPx() }
    val cardRiseDistancePx = (stageHeightPx - with(density) { badgeSize.toPx() * 0.4f }).coerceAtLeast(180f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(stageHeight),
        contentAlignment = Alignment.BottomCenter
    ) {
        // 1) Floating rising cards rendered behind the organic Dune emblem
        ShowcaseCards.forEachIndexed { index, spec ->
            // localT in [0, N): 0 when spawning at badge center, 1 when resting in focus, 2 when drifted out
            val rawDiff = cycleProgress - index.toFloat()
            val localT = ((rawDiff % ShowcaseCards.size) + ShowcaseCards.size) % ShowcaseCards.size
            if (localT in 0f..1.85f) {
                val p = (localT / 1.85f).coerceIn(0f, 1f)
                // Ease-out rise into showcase spot, then smooth upward drift
                val riseCurve = if (p < 0.48f) {
                    val u = p / 0.48f
                    0.56f * (1f - (1f - u).pow(3f))
                } else {
                    val u = (p - 0.48f) / 0.52f
                    0.56f + 0.44f * (u * u * 0.45f + u * 0.55f)
                }
                val scale = when {
                    p < 0.28f -> 0.56f + 0.44f * easeOutBack(p / 0.28f)
                    p < 0.72f -> 1f
                    else -> 1f - 0.14f * ((p - 0.72f) / 0.28f)
                }
                val alpha = when {
                    p < 0.12f -> (p / 0.12f).coerceIn(0f, 1f)
                    p < 0.72f -> 1f
                    else -> (1f - (p - 0.72f) / 0.28f).coerceIn(0f, 1f)
                }
                val yOffset = -cardRiseDistancePx * riseCurve * 0.88f
                val xDrift = spec.driftXFraction * stageHeightPx * riseCurve
                val rotation = spec.baseRotationDeg * (0.45f + 0.75f * riseCurve)

                FloatingDuneCapabilityCard(
                    spec = spec,
                    fontFamily = fontFamily,
                    modifier = Modifier
                        .zIndex(if (p < 0.55f) 2f else 1f)
                        .padding(bottom = badgeSize * 0.22f)
                        .graphicsLayer {
                            translationY = yOffset
                            translationX = xDrift
                            scaleX = scale
                            scaleY = scale
                            rotationZ = rotation
                            this.alpha = alpha
                        }
                )
            }
        }

        // 2) Organic breathing black/ivory emblem cradling the real Dune camel logo in front of cards
        DuneMorphingEmblem(
            size = badgeSize,
            phase = blobPhase,
            modifier = Modifier
                .zIndex(5f)
                .padding(bottom = 2.dp)
        )
    }
}

/**
 * Compact static emblem used on the secondary steps (Choose Name, Email Sign Up, Sign In).
 */
@Composable
fun DuneCompactEmblem(
    size: Dp = 64.dp,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "dune_compact_badge")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "compact_blob_phase"
    )
    DuneMorphingEmblem(size = size, phase = phase, modifier = modifier)
}

@Composable
private fun DuneMorphingEmblem(
    size: Dp,
    phase: Float,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    // Match reference video: bold dark ink badge on light canvas, crisp warm ivory on dark canvas
    val badgeBg = if (colors.isDark) Color(0xFFF4F0E8) else Color(0xFF141312)
    val logoTint = if (colors.isDark) Color(0xFF161412) else Color(0xFFFDFBF7)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val baseR = this.size.minDimension * 0.44f
            val path = Path()
            val steps = 72
            for (i in 0..steps) {
                val theta = (i.toFloat() / steps) * (2f * PI.toFloat())
                // Gentle organic pebble modulation echoing the video's morphing logo mark
                val wobble =
                    1f +
                        0.055f * sin(3f * theta + phase) +
                        0.040f * cos(2f * theta - phase * 1.3f) +
                        0.022f * sin(5f * theta + phase * 0.8f)
                val r = baseR * wobble
                val x = cx + r * cos(theta)
                val y = cy + r * sin(theta)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path = path, color = badgeBg)
        }

        Image(
            painter = painterResource(id = R.drawable.ic_camel_logo),
            contentDescription = stringResource(R.string.cd_brand_logo),
            colorFilter = ColorFilter.tint(logoTint),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size * 0.56f)
                .padding(bottom = 1.dp)
        )
    }
}

@Composable
private fun FloatingDuneCapabilityCard(
    spec: ShowcaseCardSpec,
    fontFamily: FontFamily,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val cardBg = if (colors.isDark) Color(0xFF1D1B19) else Color(0xFFFFFFFF)
    val cardBorder = if (colors.isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.055f)
    val shape = RoundedCornerShape(24.dp)
    val shadowAmbient = if (colors.isDark) Color.Black.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.09f)
    val shadowSpot = if (colors.isDark) Color.Black.copy(alpha = 0.6f) else Color.Black.copy(alpha = 0.14f)

    Box(
        modifier = modifier
            .width(206.dp)
            .shadow(
                elevation = 18.dp,
                shape = shape,
                ambientColor = shadowAmbient,
                spotColor = shadowSpot,
                clip = false
            )
            .clip(shape)
            .background(cardBg)
            .border(0.75.dp, cardBorder, shape)
            .padding(horizontal = 16.dp, vertical = 15.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            ShowcaseCardVisual(
                kind = spec.visualKind,
                accent = spec.accentColor,
                secondary = spec.secondaryColor,
                tertiary = spec.tertiaryColor,
                isDark = colors.isDark
            )

            Spacer(modifier = Modifier.height(11.dp))

            Text(
                text = stringResource(spec.titleRes),
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    lineHeight = 17.sp,
                    color = colors.primaryInk
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(5.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                MiniColorDot(spec.accentColor)
                Spacer(modifier = Modifier.width(3.dp))
                MiniColorDot(spec.secondaryColor)
                Spacer(modifier = Modifier.width(3.dp))
                MiniColorDot(spec.tertiaryColor)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(spec.subtitleRes),
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        color = colors.muted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ShowcaseCardVisual(
    kind: ShowcaseVisualKind,
    accent: Color,
    secondary: Color,
    tertiary: Color,
    isDark: Boolean
) {
    val ringBg = if (isDark) Color(0xFF282522) else Color(0xFFF6F4F0)
    val haloGrad = Brush.radialGradient(
        0.0f to accent.copy(alpha = if (isDark) 0.24f else 0.16f),
        1.0f to Color.Transparent
    )

    Box(
        modifier = Modifier
            .size(92.dp)
            .clip(CircleShape)
            .background(haloGrad)
            .padding(6.dp)
            .clip(CircleShape)
            .background(ringBg)
            .border(
                width = 0.8.dp,
                color = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.045f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        when (kind) {
            ShowcaseVisualKind.CODE -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniIconBadge(Icons.Outlined.Code, accent, isDark)
                    MiniIconBadge(Icons.Outlined.Terminal, secondary, isDark)
                }
            }

            ShowcaseVisualKind.TASKS -> {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        MiniPillNode(accent)
                        MiniPillNode(secondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        MiniPillNode(tertiary)
                        MiniIconBadge(Icons.Outlined.AutoAwesome, accent, isDark, size = 26.dp)
                    }
                }
            }

            ShowcaseVisualKind.CONNECTORS -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    MiniIconBadge(
                        Icons.Outlined.Hub,
                        accent,
                        isDark,
                        size = 34.dp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    MiniFloatingIcon(
                        Icons.Outlined.Storage,
                        tertiary,
                        Modifier.align(Alignment.TopEnd).padding(12.dp)
                    )
                    MiniFloatingIcon(
                        Icons.Outlined.Map,
                        secondary,
                        Modifier.align(Alignment.BottomStart).padding(12.dp)
                    )
                    MiniFloatingIcon(
                        Icons.Outlined.Cloud,
                        accent,
                        Modifier.align(Alignment.TopStart).padding(13.dp)
                    )
                }
            }

            ShowcaseVisualKind.THINK -> {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Psychology,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(38.dp)
                    )
                    Canvas(modifier = Modifier.size(66.dp)) {
                        drawCircle(
                            color = secondary.copy(alpha = 0.25f),
                            radius = size.minDimension * 0.45f,
                            center = Offset(size.width / 2f, size.height / 2f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniIconBadge(
    icon: ImageVector,
    tint: Color,
    isDark: Boolean,
    size: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = if (isDark) 0.22f else 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.56f)
        )
    }
}

@Composable
private fun MiniPillNode(color: Color) {
    Box(
        modifier = Modifier
            .size(width = 26.dp, height = 26.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(color.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
private fun MiniFloatingIcon(icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(16.dp)
    )
}

@Composable
private fun MiniColorDot(color: Color) {
    Box(
        modifier = Modifier
            .size(5.5.dp)
            .clip(CircleShape)
            .background(color)
    )
}

private fun easeOutBack(x: Float): Float {
    val c1 = 1.45f
    val c3 = c1 + 1f
    return (1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)).coerceIn(0f, 1.06f)
}
