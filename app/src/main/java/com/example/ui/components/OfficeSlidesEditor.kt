package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import com.example.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.OfficeSlide
import com.example.model.OfficeSlideLayout
import com.example.model.OfficeThemePreset
import com.example.model.OfficeWorkspaceDocument
import com.example.ui.theme.DuneTheme
import java.util.Locale

// =============================================================================
// 3. POWERPOINT / SLIDES 16:9 PRESENTATION EDITOR (.pptx)
// =============================================================================

@Composable
fun SlidesDeckEditorPane(
    document: OfficeWorkspaceDocument,
    onSelectSlide: (Int) -> Unit,
    onRequestEditSlide: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val fonts = DuneTheme.fonts
    val ar = document.isArabic
    val uiFont = if (ar) fonts.arabic else fonts.latin
    val t = document.theme
    val canvasBg = officeCanvasBackground(t.pageBgHex, t.isDarkCanvas)
    val inkPrimary = officeHexColor(t.primaryInkHex)
    val inkSecondary = officeHexColor(t.secondaryInkHex)
    val activeRing = if (t.isDarkCanvas) Color(0xFFF2F4F8) else Color(0xFF122238)

    val slides = document.slides
    if (slides.isEmpty()) return
    val activeIdx = document.activeSlideIndex.coerceIn(0, slides.lastIndex)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 60.dp, bottom = 148.dp)
            .testTag("office_slides_editor"),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Minimal borderless deck title
        if (document.title.isNotBlank()) {
            Text(
                text = document.title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 23.sp,
                    lineHeight = 30.sp,
                    letterSpacing = if (ar) 0.sp else (-0.3).sp,
                    textDirection = if (ar) TextDirection.Rtl else TextDirection.Ltr
                ),
                color = inkPrimary,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }

        slides.forEachIndexed { idx, slide ->
            val isSelected = idx == activeIdx
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(18.dp))
                        .then(
                            if (isSelected) {
                                Modifier.border(1.8.dp, activeRing, RoundedCornerShape(18.dp))
                            } else Modifier
                        )
                        .clickable {
                            if (isSelected) {
                                onRequestEditSlide(idx)
                            } else {
                                onSelectSlide(idx)
                            }
                        }
                        .testTag("office_slide_card_$idx")
                ) {
                    SlideCanvasCard(
                        slide = slide,
                        slideNumber = idx + 1,
                        totalSlides = slides.size,
                        deckTitle = document.title,
                        author = document.author,
                        dateLabel = document.dateLabel,
                        theme = document.theme,
                        isArabic = ar,
                        compact = false,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (slide.speakerNotes.isNotBlank()) {
                    Text(
                        text = slide.speakerNotes,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            textDirection = if (ar) TextDirection.Rtl else TextDirection.Ltr
                        ),
                        color = inkSecondary.copy(alpha = 0.72f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun SlideInspectorField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    isArabic: Boolean,
    singleLine: Boolean = true
) {
    val tokens = rememberSoftPremiumTokens()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.5.sp
            ),
            color = tokens.inkMuted
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(tokens.subtleFill)
                .border(0.6.dp, tokens.hairline, RoundedCornerShape(14.dp))
                .padding(horizontal = 13.dp, vertical = 10.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = fontFamily,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = tokens.inkPrimary,
                    textDirection = if (isArabic) TextDirection.Rtl else TextDirection.Ltr
                ),
                cursorBrush = SolidColor(tokens.primaryBg),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Reusable vector 16:9 slide renderer used for the full stage, thumbnails, inline chat preview,
 * and full-screen presentation mode.
 */
@Composable
fun SlideCanvasCard(
    slide: OfficeSlide,
    slideNumber: Int,
    totalSlides: Int,
    deckTitle: String,
    author: String,
    dateLabel: String,
    theme: OfficeThemePreset,
    isArabic: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val fonts = DuneTheme.fonts
    val tokens = rememberSoftPremiumTokens()
    val slideFont = if (isArabic) fonts.arabic else fonts.latin
    val dir = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    val textDir = if (isArabic) TextDirection.Rtl else TextDirection.Ltr

    val bg = officeHexColor(theme.pageBgHex)
    val surface = officeHexColor(theme.surfaceHex)
    val ink = officeHexColor(theme.primaryInkHex)
    val sub = officeHexColor(theme.secondaryInkHex)
    val accent = officeHexColor(theme.accentHex)
    val border = officeHexColor(theme.borderHex)
    val scale = if (compact) 0.36f else 1f
    val corner = if (compact) 6.dp else 16.dp

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Column(
            modifier = modifier
                .then(
                    if (!compact && !tokens.isDark) {
                        Modifier.shadow(8.dp, RoundedCornerShape(corner), ambientColor = tokens.shadowAmbient, spotColor = tokens.shadowSpot)
                    } else Modifier
                )
                .clip(RoundedCornerShape(corner))
                .background(bg)
                .border(if (compact) 0.dp else 0.7.dp, border, RoundedCornerShape(corner))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 1.8.dp else 3.5.dp)
                    .background(accent)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = if (compact) 5.dp else 16.dp, vertical = if (compact) 4.dp else 12.dp)
            ) {
                when (slide.layout) {
                    OfficeSlideLayout.TITLE_COVER -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(if (compact) 4.dp else 12.dp))
                                .background(surface)
                                .border(0.5.dp, border, RoundedCornerShape(if (compact) 4.dp else 12.dp))
                                .padding(if (compact) 5.dp else 16.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(if (compact) 12.dp else 28.dp)
                                    .height(if (compact) 1.5.dp else 3.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                            Spacer(modifier = Modifier.height(if (compact) 2.dp else 8.dp))
                            if (slide.kicker.isNotBlank() && !compact) {
                                Text(
                                    text = slide.kicker.uppercase(Locale.US),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = slideFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 8.sp,
                                        letterSpacing = if (isArabic) 0.sp else 0.9.sp,
                                        textDirection = textDir
                                    ),
                                    color = sub,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            Text(
                                text = slide.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = slideFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (18f * scale).coerceAtLeast(5.5f).sp,
                                    lineHeight = (22f * scale).coerceAtLeast(7f).sp,
                                    textDirection = textDir
                                ),
                                color = ink,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (slide.subtitle.isNotBlank() && !compact) {
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = slide.subtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = slideFont,
                                        fontSize = 10.sp,
                                        lineHeight = 13.5.sp,
                                        textDirection = textDir
                                    ),
                                    color = sub,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!compact) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = listOf(author, dateLabel).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = slideFont, fontSize = 7.5.sp),
                                    color = sub.copy(alpha = 0.75f),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    OfficeSlideLayout.QUOTE_CLOSING -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(if (compact) 4.dp else 12.dp))
                                .background(surface)
                                .padding(if (compact) 4.dp else 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (slide.kicker.isNotBlank() && !compact) {
                                Text(
                                    text = slide.kicker.uppercase(Locale.US),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = slideFont,
                                        fontSize = 7.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = accent
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            Text(
                                text = slide.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = slideFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (16f * scale).coerceAtLeast(5f).sp,
                                    textAlign = TextAlign.Center
                                ),
                                color = ink,
                                maxLines = 2
                            )
                            if (slide.subtitle.isNotBlank() && !compact) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = slide.subtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = slideFont,
                                        fontSize = 9.sp,
                                        textAlign = TextAlign.Center
                                    ),
                                    color = sub,
                                    maxLines = 2
                                )
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 7.dp)
                        ) {
                            if (slide.kicker.isNotBlank() && !compact) {
                                Text(
                                    text = slide.kicker.uppercase(Locale.US),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = slideFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 7.5.sp,
                                        textDirection = textDir
                                    ),
                                    color = accent,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = slide.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = slideFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (13.5f * scale).coerceAtLeast(4.8f).sp,
                                    lineHeight = (16.5f * scale).coerceAtLeast(6f).sp,
                                    textDirection = textDir
                                ),
                                color = ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                when (slide.layout) {
                                    OfficeSlideLayout.KPI_METRICS -> {
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            slide.metrics.take(4).forEach { m ->
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight(0.88f)
                                                        .clip(RoundedCornerShape(if (compact) 3.dp else 9.dp))
                                                        .background(surface)
                                                        .border(0.4.dp, border, RoundedCornerShape(if (compact) 3.dp else 9.dp))
                                                        .padding(if (compact) 2.dp else 7.dp),
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Text(
                                                        text = m.label,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = slideFont,
                                                            fontSize = (7.2f * scale).coerceAtLeast(3.2f).sp,
                                                            textDirection = textDir
                                                        ),
                                                        color = sub,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = m.value,
                                                        style = MaterialTheme.typography.titleSmall.copy(
                                                            fontFamily = fonts.latin,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = (13f * scale).coerceAtLeast(4.2f).sp,
                                                            textDirection = TextDirection.Ltr
                                                        ),
                                                        color = accent,
                                                        maxLines = 1
                                                    )
                                                    if (m.delta.isNotBlank() && !compact) {
                                                        Text(
                                                            text = m.delta,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = slideFont, fontSize = 6.5.sp),
                                                            color = sub,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    OfficeSlideLayout.CHART_BARS -> {
                                        val bars = slide.chartBars.take(5)
                                        val maxV = (bars.maxOfOrNull { it.value } ?: 1.0).coerceAtLeast(0.01)
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(if (compact) 3.dp else 10.dp))
                                                .background(surface)
                                                .padding(if (compact) 3.dp else 10.dp),
                                            verticalArrangement = Arrangement.SpaceEvenly
                                        ) {
                                            bars.forEach { bar ->
                                                val ratio = (bar.value / maxV).toFloat().coerceIn(0.08f, 1f)
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp)
                                                ) {
                                                    if (!compact) {
                                                        Text(
                                                            text = bar.label,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = slideFont, fontSize = 8.sp, fontWeight = FontWeight.Medium),
                                                            color = ink,
                                                            maxLines = 1,
                                                            modifier = Modifier.width(46.dp)
                                                        )
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(if (compact) 3.dp else 8.dp)
                                                            .clip(CircleShape)
                                                            .background(border.copy(alpha = 0.65f))
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth(ratio)
                                                                .fillMaxHeight()
                                                                .clip(CircleShape)
                                                                .background(accent)
                                                        )
                                                    }
                                                    if (!compact) {
                                                        Text(
                                                            text = bar.displayValue,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono, fontSize = 7.5.sp, textDirection = TextDirection.Ltr),
                                                            color = sub,
                                                            modifier = Modifier.width(36.dp),
                                                            textAlign = TextAlign.End
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    OfficeSlideLayout.TWO_COLUMN -> {
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 8.dp)
                                        ) {
                                            listOf(
                                                slide.leftColumnTitle to slide.leftColumnItems,
                                                slide.rightColumnTitle to slide.rightColumnItems
                                            ).forEach { (colTitle, colItems) ->
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .clip(RoundedCornerShape(if (compact) 3.dp else 9.dp))
                                                        .background(surface)
                                                        .border(0.4.dp, border, RoundedCornerShape(if (compact) 3.dp else 9.dp))
                                                        .padding(if (compact) 3.dp else 8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 4.dp)
                                                ) {
                                                    Text(
                                                        text = colTitle,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = slideFont,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = (8.5f * scale).coerceAtLeast(3.5f).sp,
                                                            textDirection = textDir
                                                        ),
                                                        color = accent,
                                                        maxLines = 1
                                                    )
                                                    colItems.take(3).forEach { item ->
                                                        Text(
                                                            text = "• $item",
                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                fontFamily = slideFont,
                                                                fontSize = (7.5f * scale).coerceAtLeast(3f).sp,
                                                                lineHeight = (10f * scale).coerceAtLeast(4f).sp,
                                                                textDirection = textDir
                                                            ),
                                                            color = ink,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    else -> {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(if (compact) 3.dp else 10.dp))
                                                .background(surface)
                                                .padding(if (compact) 3.dp else 10.dp),
                                            verticalArrangement = Arrangement.SpaceEvenly
                                        ) {
                                            slide.bullets.take(5).forEachIndexed { bi, item ->
                                                val prefix = if (slide.layout == OfficeSlideLayout.AGENDA) {
                                                    "${String.format(Locale.US, "%02d", bi + 1)}  "
                                                } else "•  "
                                                Text(
                                                    text = "$prefix$item",
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = slideFont,
                                                        fontSize = (8.5f * scale).coerceAtLeast(3.2f).sp,
                                                        lineHeight = (11.5f * scale).coerceAtLeast(4.2f).sp,
                                                        textDirection = textDir
                                                    ),
                                                    color = ink,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!compact) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = deckTitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = slideFont, fontSize = 7.5.sp),
                        color = sub.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "$slideNumber / $totalSlides",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fonts.mono,
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textDirection = TextDirection.Ltr
                        ),
                        color = sub.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

/**
 * Edge-to-edge swipeable Presentation Mode dialog.
 */
@Composable
fun OfficeSlidePresentDialog(
    document: OfficeWorkspaceDocument,
    onDismiss: () -> Unit
) {
    val slides = document.slides
    if (slides.isEmpty()) return
    val pagerState = rememberPagerState(
        initialPage = document.activeSlideIndex.coerceIn(0, slides.lastIndex),
        pageCount = { slides.size }
    )
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(12.dp)
        ) {
            HorizontalPager(
                state = pagerState,
                pageSpacing = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
            ) { idx ->
                SlideCanvasCard(
                    slide = slides[idx],
                    slideNumber = idx + 1,
                    totalSlides = slides.size,
                    deckTitle = document.title,
                    author = document.author,
                    dateLabel = document.dateLabel,
                    theme = document.theme,
                    isArabic = document.isArabic,
                    compact = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${pagerState.currentPage + 1} / ${slides.size}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = DuneTheme.fonts.mono,
                        color = Color.White.copy(alpha = 0.75f)
                    ),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
                val closeCd = stringResource(R.string.close)
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .semantics { contentDescription = closeCd }
                ) {
                    ThinCloseIcon(tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }

            val notes = slides.getOrNull(pagerState.currentPage)?.speakerNotes.orEmpty()
            if (notes.isNotBlank()) {
                Text(
                    text = notes,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = if (document.isArabic) DuneTheme.fonts.arabic else DuneTheme.fonts.latin,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        textDirection = if (document.isArabic) TextDirection.Rtl else TextDirection.Ltr
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    }
}
