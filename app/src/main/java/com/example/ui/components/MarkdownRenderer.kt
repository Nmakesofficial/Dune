package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import com.example.ui.theme.appStringResource as stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.education.EduFormulaCard
import com.example.education.EduRichFormatter
import com.example.education.InlinePronunciationControl
import com.example.education.PronunciationPromptDetector
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.isDominantlyArabic
import kotlinx.coroutines.delay

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class FormulaBlock(val rawFormula: String) : MdBlock
    data class BlockQuote(val tag: String?, val text: String) : MdBlock
    data class BulletItem(val text: String, val checked: Boolean? = null) : MdBlock
    data class OrderedItem(val number: String, val text: String) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data object Divider : MdBlock
}

/**
 * Editorial, zero-dependency Jetpack Compose Markdown renderer supporting:
 * headings, bold/italic/strikethrough/inline-code/links, syntax-tinted fenced code blocks with
 * one-tap copy, blockquotes & callouts (`[!NOTE]`, `[!TIP]`, `[!KEY]`), bullet/ordered/task lists,
 * horizontally scrollable tables, horizontal rules, and per-block Arabic/English BiDi typography.
 */
@Composable
fun RichMarkdownText(
    markdown: String,
    onCopyCode: (String) -> Unit,
    modifier: Modifier = Modifier,
    isStreaming: Boolean = false
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val messageIsArabic = remember(markdown) { isDominantlyArabic(markdown) }
    // Map the last matching block index for each unique target phrase so we show one clean mic icon per exercise.
    val pronunciationTargetsByIndex = remember(blocks, markdown, isStreaming) {
        if (isStreaming) emptyMap()
        else {
            val lastIndexByTarget = mutableMapOf<String, Int>()
            blocks.forEachIndexed { idx, block ->
                val text = when (block) {
                    is MdBlock.Paragraph -> block.text
                    is MdBlock.BulletItem -> block.text
                    else -> null
                }
                if (text != null && PronunciationPromptDetector.isPronunciationLine(text)) {
                    val target = PronunciationPromptDetector.extractTargetPhrase(text, markdown)
                    lastIndexByTarget[target] = idx
                }
            }
            lastIndexByTarget.entries.associate { (target, idx) -> idx to target }
        }
    }
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val codeFg = soft.inkPrimary
    val codeBg = soft.subtleFill
    val noFontPad = remember { PlatformTextStyle(includeFontPadding = false) }
    val balancedLineHeight = remember {
        LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.Both
        )
    }

    val cursorAlpha = if (isStreaming) {
        val transition = rememberInfiniteTransition(label = "stream_cursor")
        val a by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 480),
                repeatMode = RepeatMode.Reverse
            ),
            label = "stream_cursor_alpha"
        )
        a
    } else {
        0f
    }

    fun AnnotatedString.withStreamingCursor(show: Boolean): AnnotatedString {
        if (!show) return this
        return buildAnnotatedString {
            append(this@withStreamingCursor)
            pushStyle(
                SpanStyle(
                    color = colors.accentSand.copy(alpha = cursorAlpha),
                    fontWeight = FontWeight.Bold
                )
            )
            append("\u2009▍")
            pop()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        if (blocks.isEmpty() && isStreaming) {
            Text(
                text = "▍",
                color = colors.accentSand.copy(alpha = cursorAlpha),
                fontSize = 15.sp
            )
        }
        val lastIndex = blocks.lastIndex
        blocks.forEachIndexed { index, block ->
            val showCursorHere = isStreaming && index == lastIndex
            when (block) {
                is MdBlock.Heading -> {
                    val isAr = isDominantlyArabic(block.text)
                    val dir = if (isAr) LayoutDirection.Rtl else LayoutDirection.Ltr
                    val textDir = if (isAr) TextDirection.Rtl else TextDirection.Ltr
                    val font = if (isAr) fonts.arabic else fonts.latin
                    val (size, lineH, topPad) = when (block.level) {
                        1 -> Triple(if (isAr) 18.5.sp else 19.5.sp, 26.sp, 6.dp)
                        2 -> Triple(if (isAr) 16.5.sp else 17.2.sp, 23.5.sp, 5.dp)
                        3 -> Triple(if (isAr) 15.sp else 15.5.sp, 21.5.sp, 3.dp)
                        else -> Triple(if (isAr) 14.2.sp else 14.6.sp, 20.5.sp, 2.dp)
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides dir) {
                        Text(
                            text = buildInlineMarkdown(
                                raw = block.text,
                                baseColor = colors.headingInk,
                                codeBg = codeBg,
                                codeColor = codeFg,
                                linkColor = colors.accentSand,
                                monoFont = fonts.mono
                            ).withStreamingCursor(showCursorHere),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = font,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = size,
                                lineHeight = lineH,
                                letterSpacing = if (isAr) 0.sp else (-0.18).sp,
                                textAlign = TextAlign.Start,
                                textDirection = textDir,
                                platformStyle = noFontPad,
                                lineHeightStyle = balancedLineHeight
                            ),
                            color = colors.headingInk,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = topPad)
                        )
                    }
                }

                is MdBlock.Paragraph -> {
                    val isAr = isDominantlyArabic(block.text)
                    val dir = if (isAr) LayoutDirection.Rtl else LayoutDirection.Ltr
                    val textDir = if (isAr) TextDirection.Rtl else TextDirection.Ltr
                    val pronTarget = pronunciationTargetsByIndex[index]
                    CompositionLocalProvider(LocalLayoutDirection provides dir) {
                        val paragraphText = buildInlineMarkdown(
                            raw = block.text,
                            baseColor = colors.bodyInk.copy(alpha = 0.93f),
                            codeBg = codeBg,
                            codeColor = codeFg,
                            linkColor = colors.accentSand,
                            monoFont = fonts.mono
                        ).withStreamingCursor(showCursorHere)
                        val paragraphStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = if (isAr) fonts.arabic else fonts.latin,
                            fontSize = if (isAr) 14.6.sp else 15.sp,
                            lineHeight = 23.5.sp,
                            letterSpacing = if (isAr) 0.sp else (-0.04).sp,
                            textAlign = TextAlign.Start,
                            textDirection = textDir,
                            platformStyle = noFontPad,
                            lineHeightStyle = balancedLineHeight
                        )
                        if (pronTarget != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = paragraphText,
                                    style = paragraphStyle,
                                    color = colors.bodyInk.copy(alpha = 0.93f),
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                InlinePronunciationControl(
                                    targetPhrase = pronTarget,
                                    isArabic = isAr
                                )
                            }
                        } else {
                            Text(
                                text = paragraphText,
                                style = paragraphStyle,
                                color = colors.bodyInk.copy(alpha = 0.93f),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                is MdBlock.CodeBlock -> {
                    MarkdownCodeCard(
                        language = block.language,
                        code = block.code,
                        onCopy = onCopyCode
                    )
                }

                is MdBlock.FormulaBlock -> {
                    EduFormulaCard(
                        rawFormula = block.rawFormula,
                        onCopy = onCopyCode,
                        isArabicContext = messageIsArabic
                    )
                }

                is MdBlock.BlockQuote -> {
                    MarkdownQuoteCard(
                        tag = block.tag,
                        text = block.text,
                        showCursor = showCursorHere,
                        cursorAlpha = cursorAlpha
                    )
                }

                is MdBlock.BulletItem -> {
                    val isAr = isDominantlyArabic(block.text)
                    val dir = if (isAr) LayoutDirection.Rtl else LayoutDirection.Ltr
                    val textDir = if (isAr) TextDirection.Rtl else TextDirection.Ltr
                    CompositionLocalProvider(LocalLayoutDirection provides dir) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(min = 20.dp)
                                    .height(23.5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (block.checked != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                if (block.checked) soft.primaryBg else Color.Transparent
                                            )
                                            .border(
                                                width = 1.2.dp,
                                                color = if (block.checked) soft.primaryBg else soft.inkMuted,
                                                shape = RoundedCornerShape(4.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (block.checked) {
                                            Text(
                                                text = "✓",
                                                fontSize = 10.sp,
                                                lineHeight = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = soft.primaryInk
                                            )
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(4.5.dp)
                                            .clip(CircleShape)
                                            .background(colors.muted.copy(alpha = 0.85f))
                                    )
                                }
                            }
                            val pronTarget = pronunciationTargetsByIndex[index]
                            if (pronTarget != null) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = buildInlineMarkdown(
                                            raw = block.text,
                                            baseColor = colors.bodyInk.copy(alpha = 0.92f),
                                            codeBg = codeBg,
                                            codeColor = codeFg,
                                            linkColor = colors.accentSand,
                                            monoFont = fonts.mono
                                        ).withStreamingCursor(showCursorHere),
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontFamily = if (isAr) fonts.arabic else fonts.latin,
                                            fontSize = if (isAr) 14.4.sp else 14.8.sp,
                                            lineHeight = 23.5.sp,
                                            letterSpacing = 0.sp,
                                            textAlign = TextAlign.Start,
                                            textDirection = textDir,
                                            platformStyle = noFontPad,
                                            lineHeightStyle = balancedLineHeight
                                        ),
                                        color = colors.bodyInk.copy(alpha = if (block.checked == true) 0.72f else 0.92f),
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    InlinePronunciationControl(
                                        targetPhrase = pronTarget,
                                        isArabic = isAr
                                    )
                                }
                            } else {
                                Text(
                                    text = buildInlineMarkdown(
                                        raw = block.text,
                                        baseColor = colors.bodyInk.copy(alpha = 0.92f),
                                        codeBg = codeBg,
                                        codeColor = codeFg,
                                        linkColor = colors.accentSand,
                                        monoFont = fonts.mono
                                    ).withStreamingCursor(showCursorHere),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = if (isAr) fonts.arabic else fonts.latin,
                                        fontSize = if (isAr) 14.4.sp else 14.8.sp,
                                        lineHeight = 23.5.sp,
                                        letterSpacing = 0.sp,
                                        textAlign = TextAlign.Start,
                                        textDirection = textDir,
                                        platformStyle = noFontPad,
                                        lineHeightStyle = balancedLineHeight
                                    ),
                                    color = colors.bodyInk.copy(alpha = if (block.checked == true) 0.72f else 0.92f),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is MdBlock.OrderedItem -> {
                    val isAr = isDominantlyArabic(block.text)
                    val dir = if (isAr) LayoutDirection.Rtl else LayoutDirection.Ltr
                    val textDir = if (isAr) TextDirection.Rtl else TextDirection.Ltr
                    CompositionLocalProvider(LocalLayoutDirection provides dir) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(min = 20.dp)
                                    .height(23.5.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = "${block.number}.",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = fonts.mono,
                                        fontSize = 12.8.sp,
                                        lineHeight = 23.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        textDirection = TextDirection.Ltr,
                                        platformStyle = noFontPad,
                                        lineHeightStyle = balancedLineHeight
                                    ),
                                    softWrap = false,
                                    maxLines = 1,
                                    color = colors.muted
                                )
                            }
                            Text(
                                text = buildInlineMarkdown(
                                    raw = block.text,
                                    baseColor = colors.bodyInk.copy(alpha = 0.92f),
                                    codeBg = codeBg,
                                    codeColor = codeFg,
                                    linkColor = colors.accentSand,
                                    monoFont = fonts.mono
                                ).withStreamingCursor(showCursorHere),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = if (isAr) fonts.arabic else fonts.latin,
                                    fontSize = if (isAr) 14.4.sp else 14.8.sp,
                                    lineHeight = 23.5.sp,
                                    letterSpacing = 0.sp,
                                    textAlign = TextAlign.Start,
                                    textDirection = textDir,
                                    platformStyle = noFontPad,
                                    lineHeightStyle = balancedLineHeight
                                ),
                                color = colors.bodyInk.copy(alpha = 0.92f),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is MdBlock.Table -> {
                    MarkdownTableCard(headers = block.headers, rows = block.rows)
                }

                MdBlock.Divider -> {
                    HorizontalDivider(
                        color = colors.inputBorder.copy(alpha = if (colors.isDark) 0.25f else 0.45f),
                        thickness = 0.6.dp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
        val last = blocks.lastOrNull()
        if (isStreaming && (last is MdBlock.CodeBlock || last is MdBlock.FormulaBlock || last is MdBlock.Table || last is MdBlock.Divider)) {
            Text(
                text = "▍",
                color = colors.accentSand.copy(alpha = cursorAlpha),
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun MarkdownCodeCard(
    language: String,
    code: String,
    onCopy: (String) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    var justCopied by remember(code) { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1500L)
            justCopied = false
        }
    }

    val cardBg = soft.cardSurface
    val barBg = soft.cardShell
    val highlighted = remember(code, colors.isDark) {
        highlightCodeSyntax(code, isDark = colors.isDark)
    }

    val copyLabel = stringResource(if (justCopied) R.string.code_copied else R.string.code_copy)
    val copyIsAr = isDominantlyArabic(copyLabel)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 20.dp,
                    backgroundColor = cardBg,
                    elevation = soft.smallShadow
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barBg)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language.ifBlank { "code" }.lowercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = fonts.mono,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp
                    ),
                    maxLines = 1,
                    softWrap = false,
                    color = soft.inkMuted
                )
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(if (justCopied) soft.primaryBg else soft.cardSurface)
                        .clickable(role = Role.Button) {
                            justCopied = true
                            onCopy(code)
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ThinCopyIcon(
                        tint = if (justCopied) soft.primaryInk else soft.inkSecondary,
                        modifier = Modifier.size(12.5.dp)
                    )
                    Text(
                        text = copyLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = if (copyIsAr) fonts.arabic else fonts.latin,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.sp
                        ),
                        maxLines = 1,
                        softWrap = false,
                        color = if (justCopied) soft.primaryInk else soft.inkSecondary
                    )
                }
            }
            SoftPremiumDivider()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = highlighted,
                    softWrap = false,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = fonts.mono,
                        fontSize = 12.5.sp,
                        lineHeight = 19.5.sp,
                        textDirection = TextDirection.Ltr
                    )
                )
            }
        }
    }
}

@Composable
private fun MarkdownQuoteCard(
    tag: String?,
    text: String,
    showCursor: Boolean = false,
    cursorAlpha: Float = 0f
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val isAr = isDominantlyArabic(text)
    val dir = if (isAr) LayoutDirection.Rtl else LayoutDirection.Ltr
    val textDir = if (isAr) TextDirection.Rtl else TextDirection.Ltr
    val accent = soft.inkPrimary

    val bodyText = buildInlineMarkdown(
        raw = text,
        baseColor = soft.inkSecondary,
        codeBg = soft.subtleFill,
        codeColor = soft.inkPrimary,
        linkColor = soft.inkPrimary,
        monoFont = fonts.mono
    ).let { base ->
        if (!showCursor) base else buildAnnotatedString {
            append(base)
            pushStyle(SpanStyle(color = soft.inkPrimary.copy(alpha = cursorAlpha), fontWeight = FontWeight.Bold))
            append("\u2009▍")
            pop()
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 18.dp,
                    backgroundColor = soft.cardSurface,
                    elevation = soft.smallShadow
                )
        ) {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .padding(start = 12.dp)
                    .width(2.5.dp)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (tag != null) 0.78f else 0.30f))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (tag != null) {
                    SoftPremiumPill(
                        text = tag.uppercase(),
                        fontFamily = fonts.mono,
                        fontSize = 9.5.sp,
                        horizontalPadding = 8.dp,
                        verticalPadding = 2.5.dp,
                        textDirection = TextDirection.Ltr
                    )
                }
                Text(
                    text = bodyText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = if (isAr) fonts.arabic else fonts.latin,
                        fontSize = if (isAr) 13.6.sp else 14.sp,
                        lineHeight = 22.sp,
                        letterSpacing = 0.sp,
                        textAlign = TextAlign.Start,
                        textDirection = textDir,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.Both
                        )
                    ),
                    color = soft.inkSecondary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun MarkdownTableCard(
    headers: List<String>,
    rows: List<List<String>>
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    val headerBg = soft.cardShell
    val rowBg = soft.cardSurface
    val dividerColor = soft.divider

    val tableIsAr = remember(headers, rows) {
        isDominantlyArabic((headers + rows.flatten()).joinToString(" "))
    }
    val tableDir = if (tableIsAr) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides tableDir) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 20.dp,
                    backgroundColor = rowBg,
                    elevation = soft.smallShadow
                )
                .horizontalScroll(rememberScrollState())
        ) {
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBg)
                        .padding(horizontal = 12.dp, vertical = 11.dp)
                ) {
                    for (c in 0 until colCount) {
                        val cell = headers.getOrNull(c).orEmpty()
                        val isAr = isDominantlyArabic(cell)
                        Text(
                            text = buildInlineMarkdown(
                                raw = cell,
                                baseColor = soft.inkPrimary,
                                codeBg = soft.subtleFill,
                                codeColor = soft.inkPrimary,
                                linkColor = colors.accentSand,
                                monoFont = fonts.mono
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = if (isAr) fonts.arabic else fonts.latin,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = if (isAr) 12.2.sp else 12.6.sp,
                                lineHeight = 18.sp,
                                letterSpacing = 0.sp,
                                textAlign = TextAlign.Start,
                                textDirection = if (isAr) TextDirection.Rtl else TextDirection.Ltr,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle = LineHeightStyle(
                                    alignment = LineHeightStyle.Alignment.Center,
                                    trim = LineHeightStyle.Trim.Both
                                )
                            ),
                            color = soft.inkPrimary,
                            modifier = Modifier
                                .widthIn(min = 104.dp, max = 186.dp)
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                        )
                    }
                }
                rows.forEachIndexed { rowIdx, row ->
                    if (rowIdx >= 0) {
                        HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (c in 0 until colCount) {
                            val cell = row.getOrNull(c).orEmpty()
                            val isAr = isDominantlyArabic(cell)
                            Text(
                                text = buildInlineMarkdown(
                                    raw = cell,
                                    baseColor = soft.inkSecondary,
                                    codeBg = soft.subtleFill,
                                    codeColor = soft.inkPrimary,
                                    linkColor = colors.accentSand,
                                    monoFont = fonts.mono
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = if (isAr) fonts.arabic else fonts.latin,
                                    fontSize = if (isAr) 12.4.sp else 12.8.sp,
                                    lineHeight = 19.sp,
                                    letterSpacing = 0.sp,
                                    textAlign = TextAlign.Start,
                                    textDirection = if (isAr) TextDirection.Rtl else TextDirection.Ltr,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    lineHeightStyle = LineHeightStyle(
                                        alignment = LineHeightStyle.Alignment.Center,
                                        trim = LineHeightStyle.Trim.Both
                                    )
                                ),
                                color = soft.inkSecondary,
                                modifier = Modifier
                                    .widthIn(min = 104.dp, max = 186.dp)
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").split('\n')
    val blocks = mutableListOf<MdBlock>()
    var i = 0
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            blocks += MdBlock.Paragraph(paragraphBuffer.joinToString(" ").trim())
            paragraphBuffer.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        // Fenced code or formula block ```lang
        if (trimmed.startsWith("```")) {
            flushParagraph()
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines += lines[i]
                i++
            }
            if (i < lines.size) i++
            val body = codeLines.joinToString("\n").trimEnd()
            if (lang.lowercase() in FORMULA_FENCE_LANGS && body.isNotBlank()) {
                blocks += MdBlock.FormulaBlock(body)
            } else {
                blocks += MdBlock.CodeBlock(lang, body)
            }
            continue
        }

        // Display math block $$...$$ (single-line or multi-line)
        if (trimmed.startsWith("$$")) {
            flushParagraph()
            val afterOpen = trimmed.removePrefix("$$").trim()
            if (afterOpen.endsWith("$$") && afterOpen.length >= 2) {
                val formula = afterOpen.removeSuffix("$$").trim()
                if (formula.isNotEmpty()) blocks += MdBlock.FormulaBlock(formula)
                i++
            } else {
                val mathLines = mutableListOf<String>()
                if (afterOpen.isNotEmpty()) mathLines += afterOpen
                i++
                while (i < lines.size) {
                    val cur = lines[i].trim()
                    if (cur.endsWith("$$")) {
                        val beforeClose = cur.removeSuffix("$$").trim()
                        if (beforeClose.isNotEmpty()) mathLines += beforeClose
                        i++
                        break
                    }
                    mathLines += cur
                    i++
                }
                val formula = mathLines.joinToString(" ").trim()
                if (formula.isNotEmpty()) blocks += MdBlock.FormulaBlock(formula)
            }
            continue
        }

        // Display math block \[...\] (single-line or multi-line)
        if (trimmed.startsWith("\\[")) {
            flushParagraph()
            val afterOpen = trimmed.removePrefix("\\[").trim()
            if (afterOpen.endsWith("\\]") && afterOpen.length >= 2) {
                val formula = afterOpen.removeSuffix("\\]").trim()
                if (formula.isNotEmpty()) blocks += MdBlock.FormulaBlock(formula)
                i++
            } else {
                val mathLines = mutableListOf<String>()
                if (afterOpen.isNotEmpty()) mathLines += afterOpen
                i++
                while (i < lines.size) {
                    val cur = lines[i].trim()
                    if (cur.endsWith("\\]")) {
                        val beforeClose = cur.removeSuffix("\\]").trim()
                        if (beforeClose.isNotEmpty()) mathLines += beforeClose
                        i++
                        break
                    }
                    mathLines += cur
                    i++
                }
                val formula = mathLines.joinToString(" ").trim()
                if (formula.isNotEmpty()) blocks += MdBlock.FormulaBlock(formula)
            }
            continue
        }

        // Horizontal rule --- or ***
        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            flushParagraph()
            blocks += MdBlock.Divider
            i++
            continue
        }

        // Headings # ## ### ####
        val headingMatch = Regex("^(#{1,4})\\s+(.*)$").find(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            blocks += MdBlock.Heading(
                level = headingMatch.groupValues[1].length,
                text = headingMatch.groupValues[2].trim()
            )
            i++
            continue
        }

        // Markdown table
        if (trimmed.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1])) {
            flushParagraph()
            val headers = splitTableRow(trimmed)
            i += 2
            val tableRows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                tableRows += splitTableRow(lines[i].trim())
                i++
            }
            blocks += MdBlock.Table(headers, tableRows)
            continue
        }

        // Blockquote / Callout
        if (trimmed.startsWith(">")) {
            flushParagraph()
            var calloutTag: String? = null
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                val q = lines[i].trim().removePrefix(">").trim()
                val tagMatch = Regex("^\\[!(NOTE|TIP|KEY|WARNING|INFO)]$").find(q.uppercase())
                if (tagMatch != null && quoteLines.isEmpty() && calloutTag == null) {
                    calloutTag = tagMatch.groupValues[1]
                } else if (q.isNotEmpty()) {
                    quoteLines += q
                }
                i++
            }
            if (quoteLines.isNotEmpty()) {
                blocks += MdBlock.BlockQuote(calloutTag, quoteLines.joinToString("\n"))
            }
            continue
        }

        // Task list item - [x] or - [ ]
        val taskMatch = Regex("^[-*]\\s+\\[([ xX])]\\s+(.*)$").find(trimmed)
        if (taskMatch != null) {
            flushParagraph()
            blocks += MdBlock.BulletItem(
                text = taskMatch.groupValues[2].trim(),
                checked = taskMatch.groupValues[1].equals("x", ignoreCase = true)
            )
            i++
            continue
        }

        // Bullet list item - or *
        val bulletMatch = Regex("^[-*•]\\s+(.*)$").find(trimmed)
        if (bulletMatch != null) {
            flushParagraph()
            blocks += MdBlock.BulletItem(bulletMatch.groupValues[1].trim())
            i++
            continue
        }

        // Ordered list item 1. or 1) including Arabic-Indic digits ١.
        val ordMatch = Regex("^([0-9\\u0660-\\u0669]+)[.)]\\s+(.*)$").find(trimmed)
        if (ordMatch != null) {
            flushParagraph()
            val normalizedNum = ordMatch.groupValues[1].map { ch ->
                if (ch in '\u0660'..'\u0669') ('0'.code + (ch.code - 0x0660)).toChar() else ch
            }.joinToString("")
            blocks += MdBlock.OrderedItem(normalizedNum, ordMatch.groupValues[2].trim())
            i++
            continue
        }

        // Standalone chemical reaction equation line (e.g. 2H2 + O2 -> 2H2O)
        if (paragraphBuffer.isEmpty() && EduRichFormatter.isStandaloneReactionLine(trimmed)) {
            blocks += MdBlock.FormulaBlock(trimmed)
            i++
            continue
        }

        paragraphBuffer += trimmed
        i++
    }
    flushParagraph()
    return blocks
}

private val FORMULA_FENCE_LANGS = setOf("math", "latex", "tex", "chem", "chemistry", "mhchem")

private fun isTableSeparator(line: String): Boolean {
    val t = line.trim()
    return t.startsWith("|") && t.contains("---")
}

private fun splitTableRow(line: String): List<String> =
    line.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

private val InlineTokenRegex = Regex(
    """(\*\*\*[^*]+\*\*\*|\*\*[^*]+\*\*|\*[^*\n]+\*|~~[^~]+~~|`[^`\n]+`|\[[^\]]+\]\(https?://[^)\s]+\))"""
)

private fun buildInlineMarkdown(
    raw: String,
    baseColor: Color,
    codeBg: Color,
    codeColor: Color,
    linkColor: Color,
    monoFont: FontFamily = FontFamily.Monospace
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in InlineTokenRegex.findAll(raw)) {
        if (match.range.first > cursor) {
            append(EduRichFormatter.beautifyInlineProse(raw.substring(cursor, match.range.first)))
        }
        val token = match.value
        when {
            token.startsWith("***") && token.endsWith("***") -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic, color = baseColor))
                append(EduRichFormatter.beautifyInlineProse(token.substring(3, token.length - 3)))
                pop()
            }
            token.startsWith("**") && token.endsWith("**") -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = baseColor))
                append(EduRichFormatter.beautifyInlineProse(token.substring(2, token.length - 2)))
                pop()
            }
            token.startsWith("*") && token.endsWith("*") -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic, color = baseColor))
                append(EduRichFormatter.beautifyInlineProse(token.substring(1, token.length - 1)))
                pop()
            }
            token.startsWith("~~") && token.endsWith("~~") -> {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = baseColor.copy(alpha = 0.6f)))
                append(EduRichFormatter.beautifyInlineProse(token.substring(2, token.length - 2)))
                pop()
            }
            token.startsWith("`") && token.endsWith("`") -> {
                // Wrap inline code in Unicode LTR Isolate (LRI ... PDI) so English/code tokens inside Arabic stay ordered
                pushStyle(
                    SpanStyle(
                        fontFamily = monoFont,
                        fontSize = 12.2.sp,
                        background = codeBg,
                        color = codeColor
                    )
                )
                append("\u2066\u2009${token.substring(1, token.length - 1)}\u2009\u2069")
                pop()
            }
            token.startsWith("[") -> {
                val closeBracket = token.indexOf("](")
                if (closeBracket > 1) {
                    val label = token.substring(1, closeBracket)
                    val url = token.substring(closeBracket + 2, token.length - 1)
                    pushLink(
                        LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        )
                    )
                    append(EduRichFormatter.beautifyInlineProse(label))
                    pop()
                } else {
                    append(token)
                }
            }
            else -> append(token)
        }
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) {
        append(EduRichFormatter.beautifyInlineProse(raw.substring(cursor)))
    }
}

private val CodeKeywords = setOf(
    "fun", "val", "var", "data", "class", "object", "interface", "return", "if", "else",
    "when", "for", "while", "suspend", "private", "public", "override", "import", "package",
    "true", "false", "null", "const", "def", "async", "await", "function", "let", "enum"
)

private val CodeTokenRegex = Regex(
    """(//[^\n]*|#[^\n]*|"(?:\\.|[^"\\])*"|\b\d+(?:\.\d+)?f?\b|\b[A-Za-z_][A-Za-z0-9_]*\b)"""
)

private fun highlightCodeSyntax(code: String, isDark: Boolean): AnnotatedString {
    val base = if (isDark) Color(0xFFE6E3DC) else Color(0xFF23211E)
    val kw = if (isDark) Color(0xFFFFCD8E) else Color(0xFF8C4A19)
    val str = if (isDark) Color(0xFF9AC9A8) else Color(0xFF2B6B46)
    val num = if (isDark) Color(0xFFE08A6D) else Color(0xFF9C4128)
    val comment = if (isDark) Color(0xFF7D7B75) else Color(0xFF7B776F)
    val typeColor = if (isDark) Color(0xFFA7C4DA) else Color(0xFF2D5B7A)

    return buildAnnotatedString {
        pushStyle(SpanStyle(color = base))
        var cursor = 0
        for (m in CodeTokenRegex.findAll(code)) {
            if (m.range.first > cursor) append(code.substring(cursor, m.range.first))
            val tok = m.value
            val color = when {
                tok.startsWith("//") || tok.startsWith("#") -> comment
                tok.startsWith("\"") -> str
                tok.first().isDigit() -> num
                tok in CodeKeywords -> kw
                tok.first().isUpperCase() -> typeColor
                else -> base
            }
            pushStyle(
                SpanStyle(
                    color = color,
                    fontStyle = if (color == comment) FontStyle.Italic else FontStyle.Normal
                )
            )
            append(tok)
            pop()
            cursor = m.range.last + 1
        }
        if (cursor < code.length) append(code.substring(cursor))
        pop()
    }
}
