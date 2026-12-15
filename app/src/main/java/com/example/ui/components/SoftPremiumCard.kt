package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DuneTheme

/**
 * Shared Minimal Soft Premium UI design tokens.
 *
 * Strictly neutral, monochromatic palette:
 * - Light themes: crisp white elevated cards over very light gray / off-white canvas,
 *   whisper-quiet hairline separation, subtle diffused shadows, deep near-black primary actions.
 * - Dark themes: harmonious matte neutral elevated surfaces separated through gentle tonal lift,
 *   crisp near-white headings & primary actions, muted neutral gray secondary text.
 */
@Immutable
data class SoftPremiumTokens(
    val isDark: Boolean,
    val sheetBg: Color,
    val cardShell: Color,
    val cardSurface: Color,
    val cardElevated: Color,
    val subtleFill: Color,
    val subtleFillStrong: Color,
    val iconWell: Color,
    val hairline: Color,
    val divider: Color,
    val shadowAmbient: Color,
    val shadowSpot: Color,
    val cardShadow: Dp,
    val smallShadow: Dp,
    val popupShadow: Dp,
    val primaryBg: Color,
    val primaryInk: Color,
    val secondaryBg: Color,
    val secondaryInk: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val statusDot: Color
)

@Composable
fun rememberSoftPremiumTokens(): SoftPremiumTokens {
    val colors = DuneTheme.colors
    val isDark = colors.isDark
    val isPureBlack = isDark && colors.background.red < 0.015f && colors.background.green < 0.015f
    return remember(isDark, isPureBlack) {
        if (isDark) {
            SoftPremiumTokens(
                isDark = true,
                sheetBg = if (isPureBlack) Color(0xFF0A0A0C) else Color(0xFF131315),
                cardShell = if (isPureBlack) Color(0xFF0E0E10) else Color(0xFF17171A),
                cardSurface = if (isPureBlack) Color(0xFF161619) else Color(0xFF1F1F23),
                cardElevated = if (isPureBlack) Color(0xFF1E1E22) else Color(0xFF27272C),
                subtleFill = if (isPureBlack) Color(0xFF1E1E21) else Color(0xFF27272B),
                subtleFillStrong = if (isPureBlack) Color(0xFF2A2A2E) else Color(0xFF333338),
                iconWell = if (isPureBlack) Color(0xFF202024) else Color(0xFF28282D),
                hairline = Color(0x1AFFFFFF),
                divider = Color(0x14FFFFFF),
                shadowAmbient = Color(0x2E000000),
                shadowSpot = Color(0x42000000),
                cardShadow = 0.dp,
                smallShadow = 0.dp,
                popupShadow = 16.dp,
                primaryBg = Color(0xFFF5F5F7),
                primaryInk = Color(0xFF0E0E10),
                secondaryBg = if (isPureBlack) Color(0xFF222226) else Color(0xFF2B2B30),
                secondaryInk = Color(0xFFF2F2F5),
                inkPrimary = Color(0xFFF5F5F7),
                inkSecondary = Color(0xFFB4B4BC),
                inkMuted = Color(0xFF82828A),
                statusDot = Color(0xFF34C759)
            )
        } else {
            SoftPremiumTokens(
                isDark = false,
                sheetBg = Color(0xFFF4F4F6),
                cardShell = Color(0xFFF4F4F6),
                cardSurface = Color(0xFFFFFFFF),
                cardElevated = Color(0xFFFFFFFF),
                subtleFill = Color(0xFFF2F2F5),
                subtleFillStrong = Color(0xFFE7E7EC),
                iconWell = Color(0xFFF3F3F6),
                hairline = Color(0x12000000),
                divider = Color(0x10000000),
                shadowAmbient = Color(0x0C000000),
                shadowSpot = Color(0x17000000),
                cardShadow = 8.dp,
                smallShadow = 4.dp,
                popupShadow = 14.dp,
                primaryBg = Color(0xFF0E0E10),
                primaryInk = Color(0xFFFFFFFF),
                secondaryBg = Color(0xFFF0F0F3),
                secondaryInk = Color(0xFF141416),
                inkPrimary = Color(0xFF0E0E10),
                inkSecondary = Color(0xFF525258),
                inkMuted = Color(0xFF86868C),
                statusDot = Color(0xFF22C55E)
            )
        }
    }
}

/**
 * Consistent Minimal Soft Premium card surface modifier: soft rounded corner, subtle diffused shadow
 * on light themes, matte tonal lift on dark themes, and a whisper-quiet 0.5dp hairline edge.
 */
fun Modifier.softPremiumSurface(
    tokens: SoftPremiumTokens,
    cornerRadius: Dp = 24.dp,
    backgroundColor: Color = tokens.cardSurface,
    elevation: Dp = tokens.cardShadow,
    borderColor: Color = tokens.hairline,
    borderWidth: Dp = 0.6.dp
): Modifier {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    return this
        .then(
            if (elevation > 0.dp) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = tokens.shadowAmbient,
                    spotColor = tokens.shadowSpot,
                    clip = false
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(backgroundColor)
        .then(
            if (borderWidth > 0.dp && borderColor.alpha > 0f) {
                Modifier.border(borderWidth, borderColor, shape)
            } else {
                Modifier
            }
        )
}

/**
 * Large elevated soft-premium card container (`24.dp` corners, generous padding).
 */
@Composable
fun SoftPremiumCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    backgroundColor: Color? = null,
    elevation: Dp? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(14.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = rememberSoftPremiumTokens()
    val bg = backgroundColor ?: tokens.cardSurface
    val shadowDp = elevation ?: tokens.cardShadow
    Column(
        modifier = modifier
            .softPremiumSurface(
                tokens = tokens,
                cornerRadius = cornerRadius,
                backgroundColor = bg,
                elevation = shadowDp
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content
    )
}

/**
 * Dual-tone soft-premium card featuring a crisp elevated inner panel nestled inside
 * a gently tinted soft-gray outer shell (footer hosts pricing, metadata, or primary actions).
 */
@Composable
fun SoftPremiumDualCard(
    modifier: Modifier = Modifier,
    outerCorner: Dp = 26.dp,
    innerCorner: Dp = 22.dp,
    topPadding: PaddingValues = PaddingValues(18.dp),
    bottomPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
    topContent: @Composable ColumnScope.() -> Unit,
    bottomContent: @Composable ColumnScope.() -> Unit
) {
    val tokens = rememberSoftPremiumTokens()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .softPremiumSurface(
                tokens = tokens,
                cornerRadius = outerCorner,
                backgroundColor = tokens.cardShell,
                elevation = tokens.cardShadow
            )
            .padding(6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .softPremiumSurface(
                    tokens = tokens,
                    cornerRadius = innerCorner,
                    backgroundColor = tokens.cardSurface,
                    elevation = if (tokens.isDark) 0.dp else 2.dp,
                    borderColor = tokens.hairline.copy(alpha = if (tokens.isDark) 0.08f else 0.05f)
                )
                .padding(topPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = topContent
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = bottomContent
        )
    }
}

/**
 * Compact soft-premium card for small tiles, file pills, and utility rows (`16.dp` radius).
 */
@Composable
fun SoftPremiumSmallCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    backgroundColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(10.dp),
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val tokens = rememberSoftPremiumTokens()
    Row(
        modifier = modifier
            .softPremiumSurface(
                tokens = tokens,
                cornerRadius = cornerRadius,
                backgroundColor = backgroundColor ?: tokens.cardSurface,
                elevation = tokens.smallShadow
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(contentPadding),
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = verticalAlignment,
        content = content
    )
}

/**
 * Neutral monochromatic capsule pill label (tags, counts, metadata, statuses).
 */
@Composable
fun SoftPremiumPill(
    text: String,
    modifier: Modifier = Modifier,
    fontFamily: FontFamily? = null,
    selected: Boolean = false,
    fontSize: TextUnit = 11.5.sp,
    horizontalPadding: Dp = 11.dp,
    verticalPadding: Dp = 5.dp,
    textDirection: TextDirection = TextDirection.Content,
    onClick: (() -> Unit)? = null
) {
    val tokens = rememberSoftPremiumTokens()
    val bg = if (selected) tokens.primaryBg else tokens.subtleFill
    val fg = if (selected) tokens.primaryInk else tokens.inkSecondary
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = fontFamily ?: MaterialTheme.typography.labelSmall.fontFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = fontSize,
                letterSpacing = 0.sp,
                textDirection = textDirection
            ),
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Soft neutral rounded square container for monochrome icons (Settings UX reference style).
 */
@Composable
fun SoftPremiumIconWell(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    cornerRadius: Dp = 11.dp,
    highlighted: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = rememberSoftPremiumTokens()
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (highlighted) tokens.primaryBg else tokens.iconWell),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Confident solid deep near-black (light mode) / near-white (dark mode) pill CTA (`48.dp` min height).
 */
@Composable
fun SoftPremiumPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    cornerRadius: Dp = 999.dp,
    content: @Composable RowScope.() -> Unit
) {
    val tokens = rememberSoftPremiumTokens()
    val shape = if (cornerRadius >= 100.dp) CircleShape else RoundedCornerShape(cornerRadius)
    Row(
        modifier = modifier
            .heightIn(min = height)
            .minimumInteractiveComponentSize()
            .clip(shape)
            .background(if (enabled) tokens.primaryBg else tokens.subtleFill)
            .then(
                if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content
    )
}

/**
 * Quiet neutral soft-tinted secondary pill button (`48.dp` min height).
 */
@Composable
fun SoftPremiumSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    cornerRadius: Dp = 999.dp,
    surfaceBg: Color? = null,
    content: @Composable RowScope.() -> Unit
) {
    val tokens = rememberSoftPremiumTokens()
    val shape = if (cornerRadius >= 100.dp) CircleShape else RoundedCornerShape(cornerRadius)
    Row(
        modifier = modifier
            .heightIn(min = height)
            .minimumInteractiveComponentSize()
            .clip(shape)
            .background(surfaceBg ?: tokens.secondaryBg)
            .border(0.5.dp, tokens.hairline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content
    )
}

@Composable
fun SoftPremiumDivider(
    modifier: Modifier = Modifier,
    insetStart: Dp = 0.dp
) {
    val tokens = rememberSoftPremiumTokens()
    HorizontalDivider(
        modifier = modifier.padding(start = insetStart),
        thickness = 0.6.dp,
        color = tokens.divider
    )
}

/**
 * Subtle dashed horizontal divider for order summaries, receipts, and merge handoffs.
 */
@Composable
fun SoftPremiumDashedDivider(
    modifier: Modifier = Modifier
) {
    val tokens = rememberSoftPremiumTokens()
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
    ) {
        drawLine(
            color = tokens.inkMuted.copy(alpha = if (tokens.isDark) 0.28f else 0.26f),
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
        )
    }
}
