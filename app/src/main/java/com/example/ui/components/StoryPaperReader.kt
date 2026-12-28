package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import com.example.ui.theme.appStringResource as stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.HighlightTone
import com.example.model.PaperParagraph
import com.example.model.StoryPaperData
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.containsArabicScript
import java.util.UUID

private fun formatDurationMmSs(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}

private fun nextHighlightTone(current: HighlightTone): HighlightTone = when (current) {
    HighlightTone.NONE -> HighlightTone.BLUE
    HighlightTone.BLUE -> HighlightTone.ROSE
    HighlightTone.ROSE -> HighlightTone.SAND
    HighlightTone.SAND -> HighlightTone.MINT
    HighlightTone.MINT -> HighlightTone.NONE
}

@Composable
private fun highlightFillColor(tone: HighlightTone, isDark: Boolean): Color = when (tone) {
    HighlightTone.NONE -> Color.Transparent
    HighlightTone.BLUE -> if (isDark) Color(0xFF1F3B57) else Color(0xFFD6EAFC)
    HighlightTone.ROSE -> if (isDark) Color(0xFF4D2430) else Color(0xFFFCE2E8)
    HighlightTone.SAND -> if (isDark) Color(0xFF463722) else Color(0xFFFBEAD2)
    HighlightTone.MINT -> if (isDark) Color(0xFF1E3E33) else Color(0xFFD9F3E7)
}

@Composable
private fun highlightAccentColor(tone: HighlightTone, isDark: Boolean): Color = when (tone) {
    HighlightTone.NONE -> Color.Transparent
    HighlightTone.BLUE -> if (isDark) Color(0xFF6CB4F5) else Color(0xFF2B82D9)
    HighlightTone.ROSE -> if (isDark) Color(0xFFF08CA4) else Color(0xFFD64C6D)
    HighlightTone.SAND -> if (isDark) Color(0xFFFFCD8E) else Color(0xFFB87628)
    HighlightTone.MINT -> if (isDark) Color(0xFF6CD3A8) else Color(0xFF2B8A62)
}

/**
 * Compact, interactive Book / Story / Editable Paper preview card embedded directly inside
 * the conversation stream, matching the `Design Ideas` reference screenshot.
 */
@Composable
fun StoryPaperInlineCard(
    paper: StoryPaperData,
    isPlaying: Boolean,
    playingParagraphIndex: Int,
    onOpenReader: () -> Unit,
    onTogglePlay: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val isAr = paper.isArabic || containsArabicScript(paper.title)
    val font = if (isAr) CairoFontFamily else InterFontFamily
    val cardBg = soft.cardSurface
    val chipBg = soft.subtleFill
    val railColor = soft.divider

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 26.dp,
                backgroundColor = cardBg,
                elevation = soft.cardShadow
            )
            .clickable(role = Role.Button, onClick = onOpenReader)
            .padding(horizontal = 22.dp, vertical = 20.dp)
            .testTag("story_paper_card")
    ) {
        Text(
            text = paper.dateLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = font,
                fontSize = 12.sp
            ),
            color = soft.inkMuted
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = paper.title.ifBlank { stringResource(R.string.paper_title_hint) },
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = font,
                fontWeight = FontWeight.SemiBold,
                fontSize = 23.sp,
                lineHeight = 29.sp,
                letterSpacing = if (isAr) 0.sp else (-0.4).sp,
                textDirection = TextDirection.Content
            ),
            color = soft.inkPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Monochrome metadata pills: [Tag] [300 Words] [01:54]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PaperMetaPill(
                text = paper.categoryTag,
                bg = soft.primaryBg,
                textColor = soft.primaryInk,
                leadingDotColor = null,
                font = font
            )
            PaperMetaPill(
                text = stringResource(R.string.paper_words_count, paper.wordCount),
                bg = chipBg,
                textColor = soft.inkSecondary,
                font = font
            )
            PaperMetaPill(
                text = formatDurationMmSs(paper.estimatedDurationSeconds),
                bg = chipBg,
                textColor = soft.inkSecondary,
                font = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.weight(1f))
            val shareCd = stringResource(R.string.cd_share_paper)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(soft.iconWell)
                    .clickable(role = Role.Button, onClick = onShare)
                    .semantics { contentDescription = shareCd },
                contentAlignment = Alignment.Center
            ) {
                ThinShareIcon(tint = soft.inkPrimary, modifier = Modifier.size(14.dp))
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Miniature timeline preview (first 3 paragraphs)
        paper.paragraphs.take(3).forEachIndexed { idx, para ->
            val stamp = formatDurationMmSs(paper.paragraphStartSeconds(idx))
            val activeHere = isPlaying && playingParagraphIndex == idx
            val fill = if (activeHere) {
                highlightFillColor(HighlightTone.BLUE, colors.isDark)
            } else {
                highlightFillColor(para.highlight, colors.isDark)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = stamp,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    ),
                    color = if (activeHere) colors.primaryInk else colors.muted.copy(alpha = 0.72f),
                    modifier = Modifier
                        .width(36.dp)
                        .padding(top = 3.dp)
                )
                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(railColor)
                    )
                    if (activeHere || idx == 0) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .size(if (activeHere) 8.dp else 5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (activeHere) colors.primaryInk else colors.muted
                                )
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(fill)
                        .padding(
                            horizontal = if (fill != Color.Transparent) 7.dp else 0.dp,
                            vertical = if (fill != Color.Transparent) 3.dp else 0.dp
                        )
                ) {
                    Text(
                        text = para.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = if (containsArabicScript(para.text)) CairoFontFamily else InterFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 20.5.sp,
                            textDirection = TextDirection.Content
                        ),
                        color = colors.bodyInk.copy(alpha = if (idx == 2) 0.55f else 0.92f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Inline mini audio player + Open/Edit pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(soft.cardShell)
                .border(0.5.dp, soft.hairline, CircleShape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onTogglePlay)
                    .padding(end = 6.dp)
                    .testTag("paper_inline_play_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(soft.primaryBg),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPlaying) {
                        ThinPauseIcon(tint = soft.primaryInk, modifier = Modifier.size(13.dp))
                    } else {
                        ThinPlayIcon(tint = soft.primaryInk, modifier = Modifier.size(13.dp))
                    }
                }
                Text(
                    text = stringResource(if (isPlaying) R.string.paper_pause else R.string.paper_play),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = font,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp
                    ),
                    color = soft.inkPrimary
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(soft.cardSurface)
                    .border(0.5.dp, soft.hairline, CircleShape)
                    .clickable(role = Role.Button, onClick = onOpenReader)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("paper_open_reader_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ThinEditIcon(tint = soft.inkPrimary, modifier = Modifier.size(13.dp))
                Text(
                    text = stringResource(R.string.paper_open),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = font,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = soft.inkPrimary
                )
            }
        }
    }
}

/**
 * Full-screen Book / Story / Paper reader & live editor modeled after the `Design Ideas`
 * screenshot: vertical timeline rail with timestamps, highlighted passages, floating
 * `Tag | Copy | Edit | Share` action pill, full inline editing, and floating TTS Play scrubber bar.
 */
@Composable
fun StoryPaperFullScreenReader(
    paper: StoryPaperData,
    isPlaying: Boolean,
    playingParagraphIndex: Int,
    onPaperChanged: (StoryPaperData) -> Unit,
    onPlayFromParagraph: (Int) -> Unit,
    onPausePlayback: () -> Unit,
    onCopyText: (String) -> Unit,
    onShareText: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)
    val colors = DuneTheme.colors
    val isAr = paper.isArabic || containsArabicScript(paper.title)
    val font = if (isAr) CairoFontFamily else InterFontFamily
    val pageBg = if (colors.isDark) Color(0xFF0E0E0D) else Color(0xFFFAF9F7)
    val pillBg = if (colors.isDark) Color(0xFF242422) else Color(0xFFF1F0EC)
    val floatingBg = if (colors.isDark) Color(0xFF282826) else Color(0xFFFFFFFF)
    val railColor = colors.inputBorder.copy(alpha = if (colors.isDark) 0.42f else 0.72f)

    var isEditMode by remember { mutableStateOf(false) }
    var selectedParagraphId by remember { mutableStateOf<String?>(null) }

    val totalCount = paper.paragraphs.size.coerceAtLeast(1)
    val activeIdx = when {
        isPlaying && playingParagraphIndex in paper.paragraphs.indices -> playingParagraphIndex
        selectedParagraphId != null -> paper.paragraphs.indexOfFirst { it.id == selectedParagraphId }
            .coerceAtLeast(0)
        else -> 0
    }
    val progressFraction = if (paper.paragraphs.size <= 1) {
        if (isPlaying) 0.5f else 0f
    } else {
        (activeIdx.toFloat() / (paper.paragraphs.size - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .testTag("story_paper_fullscreen")
        ) {
            // Scrollable editorial paper sheet
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { selectedParagraphId = null }
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                // Back chevron row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onClose)
                            .testTag("paper_back_button"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = colors.primaryInk,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    if (isEditMode) {
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(colors.sendEnabledBg)
                                .clickable(role = Role.Button) { isEditMode = false }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                .testTag("paper_done_edit_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.sendEnabledInk,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.paper_done),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = font,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = colors.sendEnabledInk
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Date caption
                Text(
                    text = paper.dateLabel,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = font,
                        fontSize = 13.sp
                    ),
                    color = colors.muted.copy(alpha = 0.8f)
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Bold editorial title (editable in Edit mode)
                if (isEditMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(pillBg)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        if (paper.title.isEmpty()) {
                            Text(
                                text = stringResource(R.string.paper_title_hint),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = font,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 27.sp
                                ),
                                color = colors.placeholder
                            )
                        }
                        BasicTextField(
                            value = paper.title,
                            onValueChange = { updated ->
                                onPaperChanged(paper.copy(title = updated))
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = font,
                                fontWeight = FontWeight.Bold,
                                fontSize = 27.sp,
                                color = colors.headingInk,
                                textDirection = TextDirection.Content
                            ),
                            cursorBrush = SolidColor(colors.primaryInk),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("paper_title_input")
                        )
                    }
                } else {
                    Text(
                        text = paper.title.ifBlank { stringResource(R.string.paper_title_hint) },
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = font,
                            fontWeight = FontWeight.Bold,
                            fontSize = 29.sp,
                            lineHeight = 35.sp,
                            letterSpacing = if (isAr) 0.sp else (-0.6).sp,
                            textDirection = TextDirection.Content
                        ),
                        color = colors.headingInk
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Metadata chips + Edit & Share round buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (isEditMode) {
                        Box(
                            modifier = Modifier
                                .widthIn(min = 66.dp, max = 120.dp)
                                .clip(CircleShape)
                                .background(highlightFillColor(HighlightTone.ROSE, colors.isDark))
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            BasicTextField(
                                value = paper.categoryTag,
                                onValueChange = { tag ->
                                    onPaperChanged(paper.copy(categoryTag = tag.take(18)))
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = font,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.headingInk
                                ),
                                cursorBrush = SolidColor(colors.primaryInk)
                            )
                        }
                    } else {
                        PaperMetaPill(
                            text = paper.categoryTag,
                            bg = highlightFillColor(HighlightTone.ROSE, colors.isDark).copy(alpha = 0.72f),
                            textColor = colors.headingInk,
                            leadingDotColor = highlightAccentColor(HighlightTone.ROSE, colors.isDark),
                            font = font
                        )
                    }
                    PaperMetaPill(
                        text = stringResource(R.string.paper_words_count, paper.wordCount),
                        bg = pillBg,
                        textColor = colors.muted,
                        font = font
                    )
                    PaperMetaPill(
                        text = formatDurationMmSs(paper.estimatedDurationSeconds),
                        bg = pillBg,
                        textColor = colors.muted,
                        font = FontFamily.Monospace
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    val editCd = stringResource(R.string.cd_edit_paper)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isEditMode) colors.sendEnabledBg else pillBg)
                            .clickable(role = Role.Button) {
                                selectedParagraphId = null
                                isEditMode = !isEditMode
                            }
                            .semantics { contentDescription = editCd }
                            .testTag("paper_edit_toggle_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        ThinEditIcon(
                            tint = if (isEditMode) colors.sendEnabledInk else colors.headingInk,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    val shareCd = stringResource(R.string.cd_share_paper)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .clickable(role = Role.Button) { onShareText(paper.toPlainText()) }
                            .semantics { contentDescription = shareCd }
                            .testTag("paper_share_all_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        ThinShareIcon(tint = colors.headingInk, modifier = Modifier.size(15.dp))
                    }
                }

                Spacer(modifier = Modifier.height(26.dp))

                // Vertical timeline paragraph rows
                paper.paragraphs.forEachIndexed { idx, para ->
                    val stamp = formatDurationMmSs(paper.paragraphStartSeconds(idx))
                    val isSelected = !isEditMode && selectedParagraphId == para.id
                    val isBeingRead = isPlaying && playingParagraphIndex == idx
                    val isDotHere = isBeingRead || isSelected || (!isPlaying && selectedParagraphId == null && idx == 0)

                    val activeFill by animateColorAsState(
                        targetValue = when {
                            isSelected -> highlightFillColor(
                                if (para.highlight == HighlightTone.NONE) HighlightTone.BLUE else para.highlight,
                                colors.isDark
                            )
                            isBeingRead -> highlightFillColor(HighlightTone.SAND, colors.isDark)
                            else -> highlightFillColor(para.highlight, colors.isDark)
                        },
                        animationSpec = tween(180),
                        label = "para_fill_${para.id}"
                    )
                    val dashedBorderColor = highlightAccentColor(
                        if (para.highlight == HighlightTone.NONE) HighlightTone.BLUE else para.highlight,
                        colors.isDark
                    )
                    val paraIsAr = containsArabicScript(para.text)
                    val paraFont = if (paraIsAr) CairoFontFamily else InterFontFamily

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.Top
                    ) {
                        // Timestamp label on left rail
                        Text(
                            text = stamp,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp
                            ),
                            color = if (isDotHere) colors.primaryInk else colors.muted.copy(alpha = 0.65f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .width(40.dp)
                                .padding(top = 6.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    if (!isEditMode) onPlayFromParagraph(idx)
                                }
                        )

                        // Vertical timeline line + indicator dot
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(railColor)
                            )
                            if (isDotHere) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 8.dp)
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(colors.primaryInk)
                                )
                            } else if (para.highlight != HighlightTone.NONE) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 9.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(highlightAccentColor(para.highlight, colors.isDark))
                                )
                            }
                        }

                        // Paragraph column + floating popover bar when tapped
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = 18.dp)
                        ) {
                            // Floating action popover (`Tag | Copy | Edit | Share`) like Design Ideas image
                            AnimatedVisibility(
                                visible = isSelected,
                                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.94f),
                                exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.94f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = floatingBg,
                                    modifier = Modifier
                                        .padding(bottom = 8.dp)
                                        .shadow(
                                            elevation = 8.dp,
                                            shape = RoundedCornerShape(14.dp),
                                            ambientColor = Color.Black.copy(alpha = 0.14f),
                                            spotColor = Color.Black.copy(alpha = 0.16f)
                                        )
                                        .border(
                                            0.75.dp,
                                            colors.inputBorder.copy(alpha = 0.35f),
                                            RoundedCornerShape(14.dp)
                                        )
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        val tagAccent = highlightAccentColor(
                                            if (para.highlight == HighlightTone.NONE) HighlightTone.BLUE else para.highlight,
                                            colors.isDark
                                        )
                                        PopoverActionItem(
                                            label = para.tagLabel ?: paper.categoryTag,
                                            color = tagAccent,
                                            font = font,
                                            onClick = {
                                                val updated = paper.paragraphs.map { item ->
                                                    if (item.id == para.id) {
                                                        val next = nextHighlightTone(item.highlight)
                                                        item.copy(
                                                            highlight = next,
                                                            tagLabel = if (next == HighlightTone.NONE) null else paper.categoryTag
                                                        )
                                                    } else item
                                                }
                                                onPaperChanged(paper.copy(paragraphs = updated))
                                            }
                                        )
                                        PopoverDivider()
                                        PopoverActionItem(
                                            label = stringResource(R.string.paper_copy),
                                            color = colors.headingInk,
                                            font = font,
                                            onClick = {
                                                onCopyText(para.text)
                                                selectedParagraphId = null
                                            }
                                        )
                                        PopoverDivider()
                                        PopoverActionItem(
                                            label = stringResource(R.string.paper_edit),
                                            color = colors.headingInk,
                                            font = font,
                                            onClick = {
                                                selectedParagraphId = null
                                                isEditMode = true
                                            }
                                        )
                                        PopoverDivider()
                                        PopoverActionItem(
                                            label = stringResource(R.string.paper_share),
                                            color = colors.headingInk,
                                            font = font,
                                            onClick = {
                                                onShareText(para.text)
                                                selectedParagraphId = null
                                            }
                                        )
                                    }
                                }
                            }

                            if (isEditMode) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(pillBg)
                                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (para.text.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.paper_paragraph_hint),
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontFamily = font,
                                                    fontSize = 15.5.sp
                                                ),
                                                color = colors.placeholder
                                            )
                                        }
                                        BasicTextField(
                                            value = para.text,
                                            onValueChange = { newText ->
                                                val updated = paper.paragraphs.map { item ->
                                                    if (item.id == para.id) item.copy(text = newText) else item
                                                }
                                                onPaperChanged(paper.copy(paragraphs = updated))
                                            },
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                fontFamily = paraFont,
                                                fontSize = 15.8.sp,
                                                lineHeight = if (paraIsAr) 27.sp else 24.5.sp,
                                                color = colors.headingInk,
                                                textDirection = TextDirection.Content
                                            ),
                                            cursorBrush = SolidColor(colors.primaryInk),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("paper_paragraph_input_$idx")
                                        )
                                    }
                                    if (paper.paragraphs.size > 1) {
                                        val delCd = stringResource(R.string.cd_delete_paragraph)
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .clickable(role = Role.Button) {
                                                    onPaperChanged(
                                                        paper.copy(
                                                            paragraphs = paper.paragraphs.filterNot { it.id == para.id }
                                                        )
                                                    )
                                                }
                                                .semantics { contentDescription = delCd },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            ThinDeleteIcon(
                                                tint = colors.muted,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                val hasBox = activeFill != Color.Transparent
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(activeFill)
                                        .then(
                                            if (isSelected) {
                                                Modifier.drawBehind {
                                                    drawRoundRect(
                                                        color = dashedBorderColor.copy(alpha = 0.72f),
                                                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                                                        style = Stroke(
                                                            width = 1.2.dp.toPx(),
                                                            pathEffect = PathEffect.dashPathEffect(
                                                                floatArrayOf(10f, 8f),
                                                                0f
                                                            )
                                                        )
                                                    )
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            selectedParagraphId = if (isSelected) null else para.id
                                        }
                                        .padding(
                                            horizontal = if (hasBox) 10.dp else 2.dp,
                                            vertical = if (hasBox) 7.dp else 2.dp
                                        )
                                        .testTag("paper_paragraph_$idx")
                                ) {
                                    Text(
                                        text = para.text,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontFamily = paraFont,
                                            fontWeight = FontWeight.Normal,
                                            fontSize = 16.5.sp,
                                            lineHeight = if (paraIsAr) 29.sp else 25.5.sp,
                                            textDirection = TextDirection.Content
                                        ),
                                        color = if (isSelected && !colors.isDark) {
                                            highlightAccentColor(
                                                if (para.highlight == HighlightTone.NONE) HighlightTone.BLUE else para.highlight,
                                                isDark = false
                                            )
                                        } else {
                                            colors.headingInk.copy(alpha = 0.92f)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Add paragraph button in edit mode
                if (isEditMode) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .padding(start = 60.dp, top = 4.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .clickable(role = Role.Button) {
                                val next = paper.paragraphs + PaperParagraph(
                                    id = UUID.randomUUID().toString(),
                                    text = ""
                                )
                                onPaperChanged(paper.copy(paragraphs = next))
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("paper_add_paragraph_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = colors.headingInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.paper_add_paragraph),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = font),
                            color = colors.headingInk
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }

            // Bottom floating audio player bar (matching Design Ideas capsule with colored highlight ticks!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = floatingBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 10.dp,
                            shape = CircleShape,
                            ambientColor = Color.Black.copy(alpha = 0.14f),
                            spotColor = Color.Black.copy(alpha = 0.16f)
                        )
                        .border(
                            0.75.dp,
                            colors.inputBorder.copy(alpha = if (colors.isDark) 0.3f else 0.45f),
                            CircleShape
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Solid circular Play / Pause button
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(colors.sendEnabledBg)
                                .clickable(role = Role.Button) {
                                    if (isPlaying) {
                                        onPausePlayback()
                                    } else {
                                        onPlayFromParagraph(activeIdx)
                                    }
                                }
                                .testTag("paper_fullscreen_play_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPlaying) {
                                ThinPauseIcon(tint = colors.sendEnabledInk, modifier = Modifier.size(15.dp))
                            } else {
                                ThinPlayIcon(tint = colors.sendEnabledInk, modifier = Modifier.size(15.dp))
                            }
                        }

                        Text(
                            text = stringResource(if (isPlaying) R.string.paper_pause else R.string.paper_play),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = font,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp
                            ),
                            color = colors.headingInk
                        )

                        // Interactive scrubber track with colored highlight tick marks
                        val trackInactive = colors.inputBorder.copy(alpha = 0.55f)
                        val trackActive = colors.headingInk
                        val markerPairs = paper.paragraphs.mapIndexedNotNull { idx, p ->
                            if (p.highlight != HighlightTone.NONE) {
                                val frac = (idx.toFloat() / totalCount.toFloat()).coerceIn(0.06f, 0.92f)
                                frac to highlightAccentColor(p.highlight, colors.isDark)
                            } else null
                        }

                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                                .pointerInput(totalCount) {
                                    detectTapGestures { offset ->
                                        val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val targetIdx = ((ratio * totalCount).toInt())
                                            .coerceIn(0, (totalCount - 1).coerceAtLeast(0))
                                        onPlayFromParagraph(targetIdx)
                                    }
                                }
                        ) {
                            val cy = size.height / 2f
                            val strokeW = 2.6.dp.toPx()
                            drawLine(
                                color = trackInactive,
                                start = Offset(0f, cy),
                                end = Offset(size.width, cy),
                                strokeWidth = strokeW,
                                cap = StrokeCap.Round
                            )
                            val activeX = size.width * progressFraction
                            drawLine(
                                color = trackActive,
                                start = Offset(0f, cy),
                                end = Offset(activeX, cy),
                                strokeWidth = strokeW,
                                cap = StrokeCap.Round
                            )
                            // Colored highlight segments along the track
                            markerPairs.forEach { (frac, color) ->
                                val mx = size.width * frac
                                val seg = (size.width * 0.08f).coerceAtLeast(6.dp.toPx())
                                drawLine(
                                    color = color,
                                    start = Offset(mx, cy),
                                    end = Offset((mx + seg).coerceAtMost(size.width), cy),
                                    strokeWidth = strokeW * 1.15f,
                                    cap = StrokeCap.Round
                                )
                            }
                            // Playhead knob
                            drawCircle(
                                color = trackActive,
                                radius = 5.dp.toPx(),
                                center = Offset(activeX.coerceIn(5.dp.toPx(), size.width - 5.dp.toPx()), cy)
                            )
                        }

                        Text(
                            text = formatDurationMmSs(paper.estimatedDurationSeconds),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.5.sp
                            ),
                            color = colors.muted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaperMetaPill(
    text: String,
    bg: Color,
    textColor: Color,
    font: FontFamily,
    leadingDotColor: Color? = null
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (leadingDotColor != null) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(leadingDotColor)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = font,
                fontWeight = FontWeight.Medium,
                fontSize = 11.5.sp
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PopoverActionItem(
    label: String,
    color: Color,
    font: FontFamily,
    onClick: () -> Unit
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(
            fontFamily = font,
            fontWeight = FontWeight.Medium,
            fontSize = 12.5.sp
        ),
        color = color,
        maxLines = 1,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 8.dp)
    )
}

@Composable
private fun PopoverDivider() {
    val colors = DuneTheme.colors
    Box(
        modifier = Modifier
            .width(0.8.dp)
            .height(16.dp)
            .background(colors.inputBorder.copy(alpha = 0.45f))
    )
}
