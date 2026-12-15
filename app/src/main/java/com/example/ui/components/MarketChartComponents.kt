package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MarketChartData
import com.example.model.MarketChartPoint
import com.example.model.MarketRegion
import com.example.model.MarketSignal
import com.example.ui.theme.MomentumAmber
import com.example.ui.theme.MomentumAmberInk
import com.example.ui.theme.MomentumGreen
import com.example.ui.theme.MomentumGreenDark
import com.example.ui.theme.DuneTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val MarketTimeframes = listOf("1D", "1W", "1M", "6M", "1Y")

/**
 * Seamless, borderless inline business & market chart designed to melt directly into the
 * conversation canvas (structured like a card, without looking or feeling like a heavy boxed card).
 * Includes an animated smooth cubic Bezier curve, whisper-soft volume bars, interactive touch
 * crosshair scrubbing, a visual "What to pay" entry-range guide, and crisp actionable business tips.
 */
@Composable
fun MarketChartInlineCard(
    data: MarketChartData,
    isRefreshing: Boolean,
    onSelectTicker: (String) -> Unit,
    onSelectTimeframe: (String) -> Unit,
    onRefresh: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val isArabic = data.isArabic
    val uiFont = if (isArabic) fonts.arabic else fonts.latin
    val isPositive = data.changePercent >= 0.0
    val lineColor = if (isPositive) {
        if (colors.isDark) MomentumGreen else MomentumGreenDark
    } else {
        colors.danger
    }
    val hairline = colors.inputBorder.copy(alpha = if (colors.isDark) 0.24f else 0.34f)

    var selectedIdx by remember(data.symbol, data.timeframe, data.points.size) {
        mutableIntStateOf(-1)
    }
    val activePoint = data.points.getOrNull(selectedIdx)
    val firstPrice = data.points.firstOrNull()?.price ?: data.currentPrice
    val displayPrice = activePoint?.price ?: data.currentPrice
    val displayDeltaAmt = if (activePoint != null) {
        activePoint.price - firstPrice
    } else {
        data.changeAmount
    }
    val displayDeltaPct = if (activePoint != null && firstPrice > 0.0001) {
        ((activePoint.price - firstPrice) / firstPrice) * 100.0
    } else {
        data.changePercent
    }
    val deltaIsPositive = displayDeltaPct >= 0.0
    val deltaTint = if (deltaIsPositive) {
        if (colors.isDark) MomentumGreen else MomentumGreenDark
    } else {
        colors.danger
    }

    // Left-to-right Bezier reveal whenever ticker or timeframe changes
    val chartSweep = remember(data.symbol, data.timeframe) { Animatable(0f) }
    LaunchedEffect(data.symbol, data.timeframe, data.points.size) {
        chartSweep.snapTo(0f)
        chartSweep.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
        )
    }

    // Subtle live pulse for active quotes
    val livePulse = if (data.isLive) {
        val transition = rememberInfiniteTransition(label = "market_live_dot")
        val anim by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "market_dot_alpha"
        )
        anim
    } else {
        0.9f
    }

    // Computed price guidance ("what to pay", support, target) derived cleanly from actual series
    val span = (data.highRange - data.lowRange).coerceAtLeast(data.currentPrice * 0.04)
    val entryLow = (data.lowRange + span * 0.22).coerceAtMost(data.currentPrice * 0.985)
    val entryHigh = when (data.signal) {
        MarketSignal.BUY -> (data.currentPrice * 1.008).coerceAtMost(data.highRange)
        MarketSignal.ACCUMULATE -> (data.lowRange + span * 0.56).coerceAtLeast(entryLow * 1.01)
        else -> (data.lowRange + span * 0.44).coerceAtLeast(entryLow * 1.01)
    }
    val supportLevel = (data.lowRange + span * 0.08).coerceAtMost(entryLow)
    val targetLevel = maxOf(data.highRange, data.currentPrice * 1.08)
    val rangeVolPct = if (data.lowRange > 0.001) {
        ((data.highRange - data.lowRange) / data.lowRange) * 100.0
    } else {
        0.0
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("market_chart_card_${data.symbol}"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1) Minimal borderless region underline tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MarketRegion.entries.forEach { region ->
                val isSelected = region == data.region
                val label = when (region) {
                    MarketRegion.WALL_STREET -> if (isArabic) "وول ستريت" else "Wall St"
                    MarketRegion.SAUDI -> if (isArabic) "تداول" else "Tadawul"
                    MarketRegion.UAE -> if (isArabic) "دبي" else "Dubai"
                    MarketRegion.EGYPT -> if (isArabic) "مصر" else "Egypt"
                    MarketRegion.CRYPTO -> if (isArabic) "كريبتو" else "Crypto"
                }
                Column(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(role = Role.Tab) { onSelectTicker(region.defaultSymbol) }
                        .padding(vertical = 4.dp)
                        .testTag("market_region_${region.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = uiFont,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 12.5.sp,
                            letterSpacing = 0.sp
                        ),
                        color = if (isSelected) colors.headingInk else colors.muted.copy(alpha = 0.72f),
                        maxLines = 1,
                        softWrap = false
                    )
                    Box(
                        modifier = Modifier
                            .width(if (isSelected) 18.dp else 0.dp)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) lineColor else Color.Transparent)
                    )
                }
            }
        }

        // 2) Editorial Hero Quote (no box, crisp typography)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = data.symbol,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = fonts.mono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            color = colors.headingInk,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = "${data.companyName} · ${data.exchangeLabel}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            fontSize = 12.5.sp,
                            letterSpacing = 0.sp
                        ),
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (data.isLive) lineColor.copy(alpha = livePulse)
                                else MomentumAmber
                            )
                    )
                    Text(
                        text = if (data.isLive) {
                            if (isArabic) "مباشر" else "Live"
                        } else {
                            if (isArabic) "لقطة" else "Snapshot"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = if (isArabic) fonts.arabic else fonts.mono,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.sp
                        ),
                        color = if (data.isLive) lineColor else if (colors.isDark) MomentumAmber else MomentumAmberInk,
                        maxLines = 1,
                        softWrap = false
                    )
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("market_refresh_button")
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.8.dp,
                                color = colors.accentSand
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = if (isArabic) "تحديث السعر" else "Refresh quote",
                                tint = colors.muted.copy(alpha = 0.78f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatPrice(displayPrice),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = fonts.latin,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 34.sp,
                            letterSpacing = (-1.1).sp,
                            lineHeight = 38.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = colors.headingInk,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = data.currency,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = fonts.mono,
                            fontSize = 12.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = colors.muted.copy(alpha = 0.8f),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }

                val sign = if (displayDeltaPct >= 0.0) "+" else ""
                val arrow = if (displayDeltaPct >= 0.0) "↗" else "↘"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$arrow $sign${String.format(Locale.US, "%.2f", displayDeltaAmt)} ($sign${String.format(Locale.US, "%.2f%%", displayDeltaPct)})",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = fonts.mono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = deltaTint,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = if (activePoint != null) {
                            "· ${activePoint.label}"
                        } else {
                            "· ${data.timeframe}"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fonts.mono,
                            fontSize = 11.5.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = colors.muted.copy(alpha = 0.72f),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 3) Seamless Full-Width Cubic Bezier Curve + Whisper Volume Bars (NO boxed card container!)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            SeamlessBezierMarketChart(
                points = data.points,
                lineColor = lineColor,
                baselineColor = hairline,
                labelInk = colors.muted.copy(alpha = 0.62f),
                surfaceInk = colors.background,
                sweepFraction = chartSweep.value,
                selectedIndex = selectedIdx,
                onSelectIndex = { selectedIdx = it },
                highPrice = data.highRange,
                lowPrice = data.lowRange,
                monoFont = fonts.mono
            )
        }

        // 4) Minimal Timeframe Switcher (borderless text with soft pill highlight on active)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MarketTimeframes.forEach { tf ->
                    val active = tf.equals(data.timeframe, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) lineColor.copy(alpha = if (colors.isDark) 0.14f else 0.11f)
                                else Color.Transparent
                            )
                            .clickable(role = Role.Tab) { onSelectTimeframe(tf) }
                            .padding(vertical = 7.dp)
                            .testTag("market_tf_$tf"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tf,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.mono,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.8.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            color = if (active) lineColor else colors.muted.copy(alpha = 0.75f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 5) Open Hairline Metrics Line (no solid rectangle behind it)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HorizontalDivider(color = hairline, thickness = 0.6.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricCell(
                    label = if (isArabic) "الأعلى" else "High",
                    value = formatPrice(data.highRange),
                    uiFont = uiFont,
                    monoFont = fonts.mono
                )
                MetricCell(
                    label = if (isArabic) "الأدنى" else "Low",
                    value = formatPrice(data.lowRange),
                    uiFont = uiFont,
                    monoFont = fonts.mono
                )
                MetricCell(
                    label = if (isArabic) "الحجم" else "Volume",
                    value = data.volumeLabel,
                    uiFont = uiFont,
                    monoFont = fonts.mono
                )
                MetricCell(
                    label = if (isArabic) "القيمة" else "Mkt Cap",
                    value = data.marketCapLabel,
                    uiFont = uiFont,
                    monoFont = fonts.mono
                )
            }
            HorizontalDivider(color = hairline, thickness = 0.6.dp)
        }

        // 6) Inline "What to Pay" Entry Range Bar (sleek, borderless visual guide)
        PriceZoneRangeStrip(
            lowRange = data.lowRange,
            highRange = targetLevel,
            entryLow = entryLow,
            entryHigh = entryHigh,
            currentPrice = data.currentPrice,
            supportLevel = supportLevel,
            currency = data.currency,
            accentColor = lineColor,
            isArabic = isArabic
        )

        // 7) Natural Editorial Business Analysis & Tips ("What to pay, momentum, peer play")
        val (signalColor, signalText) = when (data.signal) {
            MarketSignal.BUY -> (if (colors.isDark) MomentumGreen else MomentumGreenDark) to
                (if (isArabic) "شراء" else "BUY")
            MarketSignal.ACCUMULATE -> (if (colors.isDark) MomentumAmber else MomentumAmberInk) to
                (if (isArabic) "تجميع تدريجي" else "ACCUMULATE")
            MarketSignal.HOLD -> colors.accentSand to
                (if (isArabic) "احتفاظ" else "HOLD")
            MarketSignal.WATCH -> colors.danger to
                (if (isArabic) "مراقبة" else "WATCH")
        }

        val altPeer = data.peerTickers.firstOrNull { !it.equals(data.symbol, ignoreCase = true) }
        val inBuyZone = data.currentPrice <= entryHigh * 1.005

        val tipPayTitle = if (isArabic) "السعر المناسب للشراء:" else "What to pay:"
        val tipPayBody = if (isArabic) {
            if (inBuyZone) {
                "السعر الحالي (${formatPrice(data.currentPrice)} ${data.currency}) قريب من نطاق الدخول العادل (${formatPrice(entryLow)}–${formatPrice(entryHigh)}). فكّر بالتقسيم على دفعتين بدلاً من الدخول دفعة واحدة."
            } else {
                "انتظر تراجعاً هادئاً نحو ${formatPrice(entryLow)}–${formatPrice(entryHigh)} ${data.currency} للحصول على هامش أمان أفضل بدلاً من ملاحقة القمة."
            }
        } else {
            if (inBuyZone) {
                "Currently inside the fair entry band (${formatPrice(entryLow)}–${formatPrice(entryHigh)} ${data.currency}). Splitting entries across 2–3 tranches helps smooth intraday swings."
            } else {
                "Consider placing limit bids near ${formatPrice(entryLow)}–${formatPrice(entryHigh)} ${data.currency} rather than chasing the upper band."
            }
        }

        val tipRiskTitle = if (isArabic) "النطاق والمخاطرة:" else "Range & risk:"
        val tipRiskBody = if (isArabic) {
            "مدى التذبذب خلال ${data.timeframe} يبلغ ${String.format(Locale.US, "%.1f%%", rangeVolPct)}. راقب مستوى الدعم عند ${formatPrice(supportLevel)} ${data.currency} ومستهدف الزخم قرب ${formatPrice(targetLevel)}."
        } else {
            "${data.timeframe} swing span is ${String.format(Locale.US, "%.1f%%", rangeVolPct)}. Watch support around ${formatPrice(supportLevel)} ${data.currency} and upside resistance near ${formatPrice(targetLevel)}."
        }

        val tipAllocTitle = if (isArabic) "توزيع المحفظة:" else "Position tip:"
        val tipAllocBody = if (isArabic) {
            val peerNote = altPeer?.let { " ويمكن مقارنته مع $it لتنويع القطاع." } ?: "."
            "حافظ على وزن متزن لأي سهم منفرد (عادةً 3%–5% من المحفظة)$peerNote"
        } else {
            val peerNote = altPeer?.let { " Compare valuation momentum against $it before scaling up." } ?: ""
            "Keep single-name exposure disciplined (typically 3%–5% of portfolio).$peerNote"
        }

        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(signalColor)
                )
                Text(
                    text = signalText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = if (isArabic) fonts.arabic else fonts.mono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = if (isArabic) 0.sp else 0.7.sp
                    ),
                    color = signalColor,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "· ${data.signalHeadline}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        letterSpacing = 0.sp,
                        textDirection = TextDirection.Content
                    ),
                    color = colors.headingInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = data.signalRationale,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = uiFont,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    letterSpacing = 0.sp,
                    textDirection = TextDirection.Content
                ),
                color = colors.bodyInk.copy(alpha = 0.9f)
            )

            Spacer(modifier = Modifier.height(1.dp))

            BusinessTipBullet(
                accent = lineColor,
                lead = tipPayTitle,
                body = tipPayBody,
                uiFont = uiFont
            )
            BusinessTipBullet(
                accent = colors.accentSand,
                lead = tipRiskTitle,
                body = tipRiskBody,
                uiFont = uiFont
            )
            BusinessTipBullet(
                accent = colors.muted,
                lead = tipAllocTitle,
                body = tipAllocBody,
                uiFont = uiFont
            )
        }

        // 8) Quiet inline peer ticker links (one tap swaps the live chart seamlessly)
        if (data.peerTickers.isNotEmpty()) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = if (isArabic) "قارن:" else "Compare",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = uiFont,
                            fontSize = 11.5.sp,
                            letterSpacing = 0.sp
                        ),
                        color = colors.muted.copy(alpha = 0.68f),
                        maxLines = 1,
                        softWrap = false
                    )
                    data.peerTickers.forEach { ticker ->
                        val isCurrent = ticker.equals(data.symbol, ignoreCase = true)
                        Column(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(role = Role.Button) { onSelectTicker(ticker) }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = ticker,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fonts.mono,
                                    fontSize = 11.8.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = if (isCurrent) colors.headingInk else colors.muted,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (isCurrent) {
                                Box(
                                    modifier = Modifier
                                        .width(14.dp)
                                        .height(1.6.dp)
                                        .clip(CircleShape)
                                        .background(colors.accentSand)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Whisper-quiet honest disclaimer
        Text(
            text = if (isArabic) {
                "للمعلومات والتحليل فقط — ليس نصيحة مالية. اسحب على الخط لقراءة أي نقطة."
            } else {
                "Informational analysis only — not financial advice. Drag across the curve to inspect points."
            },
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = uiFont,
                fontSize = 10.5.sp,
                letterSpacing = 0.sp,
                textDirection = TextDirection.Content
            ),
            color = colors.muted.copy(alpha = 0.62f)
        )
    }
}

@Composable
private fun SeamlessBezierMarketChart(
    points: List<MarketChartPoint>,
    lineColor: Color,
    baselineColor: Color,
    labelInk: Color,
    surfaceInk: Color,
    sweepFraction: Float,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    highPrice: Double,
    lowPrice: Double,
    monoFont: androidx.compose.ui.text.font.FontFamily
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
    ) {
        if (points.size >= 2) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onSelectIndex((frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex))
                        }
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onDragEnd = { onSelectIndex(-1) },
                            onDragCancel = { onSelectIndex(-1) }
                        ) { change, _ ->
                            change.consume()
                            val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onSelectIndex((frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex))
                        }
                    }
            ) {
                val minVal = points.minOf { it.price }
                val maxVal = points.maxOf { it.price }
                val span = (maxVal - minVal).takeIf { it > 0.0001 } ?: 1.0
                val padTop = 18.dp.toPx()
                val padBottom = 26.dp.toPx()
                val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                val stepX = size.width / (points.size - 1).coerceAtLeast(1)

                fun pointAt(idx: Int): Offset {
                    val norm = ((points[idx].price - minVal) / span).toFloat()
                    return Offset(
                        x = idx * stepX,
                        y = padTop + usableH * (1f - norm)
                    )
                }

                // Subtle opening/baseline dashed guide directly on conversation background
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 9f))
                val openY = pointAt(0).y
                drawLine(
                    color = baselineColor,
                    start = Offset(0f, openY),
                    end = Offset(size.width, openY),
                    strokeWidth = 1f,
                    pathEffect = dash
                )

                // Whisper-soft vertical momentum/volume bars anchored along bottom 20%
                val barMaxH = size.height * 0.17f
                val barW = (stepX * 0.44f).coerceIn(1.8.dp.toPx(), 4.5.dp.toPx())
                val barBottom = size.height - 2.dp.toPx()
                val maxDelta = (1 until points.size)
                    .maxOfOrNull { abs(points[it].price - points[it - 1].price) }
                    ?.takeIf { it > 0.0001 } ?: 1.0

                clipRect(right = size.width * sweepFraction.coerceIn(0f, 1f)) {
                    for (i in points.indices) {
                        val delta = if (i == 0) maxDelta * 0.32 else abs(points[i].price - points[i - 1].price)
                        val rel = (0.18f + 0.82f * (delta / maxDelta).toFloat()).coerceIn(0.15f, 1f)
                        val bh = barMaxH * rel
                        val isFocusedBar = i == selectedIndex
                        drawRoundRect(
                            color = lineColor.copy(alpha = if (isFocusedBar) 0.42f else 0.11f),
                            topLeft = Offset(i * stepX - barW / 2f, barBottom - bh),
                            size = Size(barW, bh),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }

                    // Smooth cubic Bezier path
                    val pts = List(points.size) { pointAt(it) }
                    val linePath = Path().apply {
                        moveTo(pts.first().x, pts.first().y)
                        for (i in 0 until pts.lastIndex) {
                            val p0 = pts[i]
                            val p1 = pts[i + 1]
                            val cx = (p0.x + p1.x) * 0.5f
                            cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(pts.last().x, barBottom)
                        lineTo(pts.first().x, barBottom)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            0f to lineColor.copy(alpha = 0.22f),
                            0.65f to lineColor.copy(alpha = 0.05f),
                            1f to Color.Transparent,
                            startY = padTop,
                            endY = barBottom
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 2.3.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Active crosshair or resting glowing end dot
                if (sweepFraction > 0.92f) {
                    val focusIdx = if (selectedIndex in points.indices) selectedIndex else points.lastIndex
                    val focus = pointAt(focusIdx)
                    if (selectedIndex in points.indices) {
                        drawLine(
                            color = lineColor.copy(alpha = 0.52f),
                            start = Offset(focus.x, 4.dp.toPx()),
                            end = Offset(focus.x, barBottom),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dash
                        )
                    }
                    drawCircle(
                        color = lineColor.copy(alpha = 0.22f),
                        radius = 9.dp.toPx(),
                        center = focus
                    )
                    drawCircle(
                        color = surfaceInk,
                        radius = 5.dp.toPx(),
                        center = focus
                    )
                    drawCircle(
                        color = lineColor,
                        radius = 3.5.dp.toPx(),
                        center = focus
                    )
                }
            }

            // Quiet edge High / Low tags floating softly without boxes
            Text(
                text = formatPrice(highPrice),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = monoFont,
                    fontSize = 9.8.sp,
                    textDirection = TextDirection.Ltr
                ),
                color = labelInk,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 1.dp)
            )
            Text(
                text = formatPrice(lowPrice),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = monoFont,
                    fontSize = 9.8.sp,
                    textDirection = TextDirection.Ltr
                ),
                color = labelInk,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 26.dp)
            )
        }
    }
}

/**
 * Sleek borderless visual guide answering "what should I pay?" at a glance:
 * shows support floor, fair entry band, current marker dot, and upside target zone.
 */
@Composable
private fun PriceZoneRangeStrip(
    lowRange: Double,
    highRange: Double,
    entryLow: Double,
    entryHigh: Double,
    currentPrice: Double,
    supportLevel: Double,
    currency: String,
    accentColor: Color,
    isArabic: Boolean
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val uiFont = if (isArabic) fonts.arabic else fonts.latin
    val minVal = minOf(lowRange, supportLevel, currentPrice)
    val maxVal = maxOf(highRange, currentPrice).coerceAtLeast(minVal + 0.01)
    val total = maxVal - minVal
    val entryStartFrac = ((entryLow - minVal) / total).toFloat().coerceIn(0f, 0.92f)
    val entryEndFrac = ((entryHigh - minVal) / total).toFloat().coerceIn(entryStartFrac + 0.06f, 1f)
    val currentFrac = ((currentPrice - minVal) / total).toFloat().coerceIn(0.02f, 0.98f)
    val trackBg = colors.inputBorder.copy(alpha = if (colors.isDark) 0.28f else 0.36f)
    val buyBandCol = if (colors.isDark) MomentumGreen else MomentumGreenDark

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isArabic) "نطاق الشراء العادل" else "Suggested entry zone",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = uiFont,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.sp
                ),
                color = colors.muted,
                maxLines = 1,
                softWrap = false
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "${formatPrice(entryLow)} – ${formatPrice(entryHigh)} $currency",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = fonts.mono,
                        fontSize = 11.8.sp,
                        fontWeight = FontWeight.SemiBold,
                        textDirection = TextDirection.Ltr
                    ),
                    color = buyBandCol,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            ) {
                val trackH = 4.5.dp.toPx()
                val cy = size.height / 2f
                val corner = CornerRadius(trackH / 2f, trackH / 2f)

                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(size.width, trackH),
                    cornerRadius = corner
                )
                val bandLeft = size.width * entryStartFrac
                val bandW = (size.width * (entryEndFrac - entryStartFrac)).coerceAtLeast(10.dp.toPx())
                drawRoundRect(
                    color = buyBandCol.copy(alpha = 0.58f),
                    topLeft = Offset(bandLeft, cy - trackH / 2f),
                    size = Size(bandW.coerceAtMost(size.width - bandLeft), trackH),
                    cornerRadius = corner
                )
                val dotX = size.width * currentFrac
                drawCircle(
                    color = colors.background,
                    radius = 6.dp.toPx(),
                    center = Offset(dotX, cy)
                )
                drawCircle(
                    color = accentColor,
                    radius = 4.2.dp.toPx(),
                    center = Offset(dotX, cy)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${if (isArabic) "دعم" else "Support"} ${formatPrice(supportLevel)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = if (isArabic) uiFont else fonts.mono,
                        fontSize = 10.sp,
                        letterSpacing = 0.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    color = colors.muted.copy(alpha = 0.7f),
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "${if (isArabic) "هدف" else "Target"} ${formatPrice(highRange)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = if (isArabic) uiFont else fonts.mono,
                        fontSize = 10.sp,
                        letterSpacing = 0.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    color = colors.muted.copy(alpha = 0.7f),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun BusinessTipBullet(
    accent: Color,
    lead: String,
    body: String,
    uiFont: androidx.compose.ui.text.font.FontFamily
) {
    val colors = DuneTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 7.5.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.85f))
        )
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = colors.headingInk,
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    append(lead)
                }
                append(" ")
                withStyle(SpanStyle(color = colors.bodyInk.copy(alpha = 0.86f))) {
                    append(body)
                }
            },
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = uiFont,
                fontSize = 13.2.sp,
                lineHeight = 19.5.sp,
                letterSpacing = 0.sp,
                textDirection = TextDirection.Content
            ),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    uiFont: androidx.compose.ui.text.font.FontFamily,
    monoFont: androidx.compose.ui.text.font.FontFamily
) {
    val colors = DuneTheme.colors
    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = uiFont,
                fontSize = 10.5.sp,
                letterSpacing = 0.sp
            ),
            maxLines = 1,
            softWrap = false,
            color = colors.muted.copy(alpha = 0.76f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = monoFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.2.sp,
                textDirection = TextDirection.Ltr
            ),
            maxLines = 1,
            softWrap = false,
            color = colors.headingInk
        )
    }
}

private fun formatPrice(price: Double): String = when {
    price >= 10_000 -> String.format(Locale.US, "%,.0f", price)
    price >= 100 -> String.format(Locale.US, "%,.2f", price)
    else -> String.format(Locale.US, "%.2f", price)
}
