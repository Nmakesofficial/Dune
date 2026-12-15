package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ChatSession
import com.example.model.GeneratedFileAttachment
import com.example.model.GeneratedImagePreview
import com.example.model.ThinkingNotes
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.isDominantlyArabic
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import java.util.Locale
import kotlin.math.abs

/**
 * One-line collapsed Thinking preview note by default (`maxLines = 1, ellipsis`).
 * Tap anywhere on the card to smoothly expand all internal reasoning steps.
 */
@Composable
fun CollapsibleThinkingBar(
    notes: ThinkingNotes,
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val summaryIsAr = isDominantlyArabic(notes.summaryLine)
    val barIsAr = summaryIsAr || (isArabic && notes.summaryLine.none { it in 'A'..'Z' || it in 'a'..'z' })
    val uiFont = if (barIsAr) fonts.arabic else fonts.latin
    val dir = if (barIsAr) LayoutDirection.Rtl else LayoutDirection.Ltr
    val textDir = if (barIsAr) TextDirection.Rtl else TextDirection.Ltr
    var expanded by rememberSaveable(notes.summaryLine) { mutableStateOf(false) }

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Column(
            modifier = modifier
                .minimumInteractiveComponentSize()
                .fillMaxWidth()
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 16.dp,
                    backgroundColor = if (soft.isDark) soft.cardSurface else soft.cardSurface,
                    elevation = if (soft.isDark) 0.dp else 3.dp
                )
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("collapsible_thinking_bar")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DisclosureTriangleIcon(
                    tint = soft.inkSecondary,
                    expanded = expanded,
                    modifier = Modifier.size(9.dp)
                )
                Text(
                    text = notes.summaryLine,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = uiFont,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp,
                        textAlign = TextAlign.Start,
                        textDirection = textDir
                    ),
                    color = soft.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                SoftPremiumPill(
                    text = "${String.format(Locale.US, "%.1f", notes.durationSeconds)}s",
                    fontFamily = fonts.mono,
                    fontSize = 10.5.sp,
                    horizontalPadding = 8.dp,
                    verticalPadding = 3.dp,
                    textDirection = TextDirection.Ltr
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    SoftPremiumDivider()
                    Spacer(modifier = Modifier.height(1.dp))
                    notes.steps.forEachIndexed { idx, step ->
                        val stepIsAr = isDominantlyArabic(step)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "0${idx + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fonts.mono,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    textDirection = TextDirection.Ltr
                                ),
                                maxLines = 1,
                                softWrap = false,
                                color = soft.inkMuted,
                                modifier = Modifier.padding(top = 2.5.dp)
                            )
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = if (stepIsAr) fonts.arabic else fonts.latin,
                                    fontSize = 12.5.sp,
                                    lineHeight = 19.sp,
                                    letterSpacing = 0.sp,
                                    textAlign = TextAlign.Start,
                                    textDirection = if (stepIsAr) TextDirection.Rtl else TextDirection.Ltr
                                ),
                                color = soft.inkSecondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Horizontal row of downloadable AI-generated file cards (ZIP, KT, PY, DOC, SHEET CSV, NOTION MD).
 */
@Composable
fun GeneratedFilesRow(
    files: List<GeneratedFileAttachment>,
    onDownloadFile: (GeneratedFileAttachment) -> Unit,
    modifier: Modifier = Modifier
) {
    if (files.isEmpty()) return
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            files.forEach { file ->
                val icon = when {
                    file.isZipArchive -> Icons.Rounded.FolderZip
                    file.extension.equals("csv", true) -> Icons.Rounded.TableChart
                    else -> Icons.Rounded.Description
                }
                SoftPremiumSmallCard(
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    onClick = { onDownloadFile(file) },
                    modifier = Modifier.testTag("download_file_${file.fileName}")
                ) {
                    SoftPremiumIconWell(
                        size = 38.dp,
                        cornerRadius = 12.dp
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = soft.inkPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = file.fileName,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = fonts.mono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.2.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            color = soft.inkPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${file.badgeLabel} · ${file.sizeLabel}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.mono,
                                fontSize = 10.5.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            maxLines = 1,
                            softWrap = false,
                            color = soft.inkMuted
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(soft.subtleFill),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download ${file.fileName}",
                            tint = soft.inkPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Inline rendered artwork card matching [com.example.data.FileExportHelper.writeGeneratedImagePng].
 */
@Composable
fun GeneratedImageArtworkCanvas(
    preview: GeneratedImagePreview,
    modifier: Modifier = Modifier
) {
    val localPath = preview.localFilePath
    if (!localPath.isNullOrBlank()) {
        val imageFile = remember(localPath) { java.io.File(localPath) }
        coil.compose.AsyncImage(
            model = imageFile,
            contentDescription = preview.title,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = modifier
        )
        return
    }
    val palettes = listOf(
        listOf(Color(0xFF0E1117), Color(0xFF2B1F16), Color(0xFFFFCD8E), Color(0xFFE08A6D)),
        listOf(Color(0xFF071A2F), Color(0xFF143D66), Color(0xFF7DD3FC), Color(0xFF38BDF8)),
        listOf(Color(0xFF1A1025), Color(0xFF3B1F54), Color(0xFFF7C948), Color(0xFFC084FC)),
        listOf(Color(0xFF0F1F18), Color(0xFF1D4032), Color(0xFFA7F3D0), Color(0xFFFDE68A))
    )
    val p = palettes[abs(preview.paletteIndex) % palettes.size]

    Canvas(modifier = modifier) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(p[0], p[1]),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
        )
        val sunCenter = Offset(size.width * 0.68f, size.height * 0.30f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(p[2].copy(alpha = 0.7f), Color.Transparent),
                center = sunCenter,
                radius = size.width * 0.42f
            ),
            center = sunCenter,
            radius = size.width * 0.42f
        )
        drawCircle(
            color = p[2],
            radius = size.minDimension * 0.12f,
            center = sunCenter
        )
        val dune1 = Path().apply {
            moveTo(0f, size.height * 0.66f)
            cubicTo(
                size.width * 0.28f, size.height * 0.48f,
                size.width * 0.56f, size.height * 0.74f,
                size.width, size.height * 0.56f
            )
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(dune1, color = p[3].copy(alpha = 0.62f))
        val dune2 = Path().apply {
            moveTo(0f, size.height * 0.78f)
            cubicTo(
                size.width * 0.35f, size.height * 0.65f,
                size.width * 0.65f, size.height * 0.86f,
                size.width, size.height * 0.72f
            )
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(dune2, color = p[0].copy(alpha = 0.85f))
    }
}

@Composable
fun GeneratedImageCard(
    preview: GeneratedImagePreview,
    isArabic: Boolean,
    onOpenFullScreen: () -> Unit,
    onSavePng: () -> Unit,
    modifier: Modifier = Modifier
) {
    MatrixGeneratedImageView(
        preview = preview,
        isArabic = isArabic,
        onOpenFullScreen = onOpenFullScreen,
        onSavePng = onSavePng,
        modifier = modifier
    )
}

/**
 * Bottom sheet content to merge a conversation into an existing or new chat,
 * or hand it off to ChatGPT, Claude, Gemini, Perplexity, Markdown export, or Android Share.
 * Styled with the Minimal Soft Premium monochromatic card system.
 */
@Composable
fun ConversationTransferSheetContent(
    sourceSession: ChatSession,
    otherSessions: List<ChatSession>,
    isArabic: Boolean,
    onMergeIntoExisting: (targetId: String) -> Unit,
    onMergeIntoNew: (otherId: String) -> Unit,
    onSendToAssistant: (provider: String) -> Unit,
    onShareTranscript: () -> Unit,
    onExportMarkdown: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val uiFont = if (isArabic) fonts.arabic else fonts.latin

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .padding(bottom = 28.dp)
            .testTag("conversation_transfer_sheet"),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Sheet title + source chat summary card
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isArabic) "دمج ونقل المحادثة" else "Merge & hand off",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 22.sp,
                        letterSpacing = if (isArabic) 0.sp else (-0.4).sp
                    ),
                    color = soft.inkPrimary
                )
                Text(
                    text = if (isArabic) {
                        "انقل السياق إلى مساعد آخر أو ادمجه مع محادثة محفوظة."
                    } else {
                        "Continue context elsewhere or combine threads cleanly."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = uiFont,
                        fontSize = 13.sp,
                        letterSpacing = 0.sp
                    ),
                    color = soft.inkMuted
                )
            }

            SoftPremiumSmallCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SoftPremiumIconWell(size = 38.dp, cornerRadius = 12.dp) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = null,
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isArabic) "المحادثة الحالية" else "Current thread",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = uiFont,
                            fontSize = 11.sp,
                            letterSpacing = 0.sp
                        ),
                        color = soft.inkMuted
                    )
                    Text(
                        text = sourceSession.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            textDirection = TextDirection.Content
                        ),
                        color = soft.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SoftPremiumPill(
                    text = "${sourceSession.messages.size} msg",
                    fontFamily = fonts.mono,
                    fontSize = 10.5.sp,
                    textDirection = TextDirection.Ltr
                )
            }
        }

        // Continue in external AI apps (monochrome elevated cards)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = if (isArabic) "المتابعة في مساعد آخر" else "Continue in another AI",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    letterSpacing = 0.sp
                ),
                color = soft.inkPrimary
            )
            val providers = listOf(
                Triple("chatgpt", "ChatGPT", "G"),
                Triple("claude", "Claude", "C"),
                Triple("gemini", "Gemini", "Gm"),
                Triple("perplexity", "Perplexity", "P")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                providers.forEach { (id, label, monogram) ->
                    SoftPremiumSmallCard(
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(start = 10.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        onClick = { onSendToAssistant(id) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("handoff_$id")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(soft.iconWell),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = monogram,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fonts.latin,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = soft.inkPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = fonts.latin,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            maxLines = 1,
                            softWrap = false,
                            color = soft.inkPrimary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = soft.inkMuted,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SoftPremiumSecondaryButton(
                    onClick = onShareTranscript,
                    modifier = Modifier.weight(1f),
                    surfaceBg = soft.cardSurface,
                    cornerRadius = 18.dp
                ) {
                    Icon(
                        Icons.Rounded.Share,
                        contentDescription = null,
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = if (isArabic) "مشاركة النص" else "Share text",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            letterSpacing = 0.sp
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        color = soft.inkPrimary
                    )
                }
                SoftPremiumSecondaryButton(
                    onClick = onExportMarkdown,
                    modifier = Modifier.weight(1f),
                    surfaceBg = soft.cardSurface,
                    cornerRadius = 18.dp
                ) {
                    Icon(
                        Icons.Rounded.Download,
                        contentDescription = null,
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = if (isArabic) "حفظ Markdown" else "Export .md",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            letterSpacing = 0.sp
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        color = soft.inkPrimary
                    )
                }
            }
        }

        SoftPremiumDashedDivider(modifier = Modifier.padding(vertical = 2.dp))

        // Merge with another conversation (dual-tone soft-premium thread cards)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isArabic) "دمج مع محادثة أخرى" else "Merge with another chat",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        letterSpacing = 0.sp
                    ),
                    color = soft.inkPrimary
                )
                if (otherSessions.isNotEmpty()) {
                    SoftPremiumPill(
                        text = "${otherSessions.size}",
                        fontFamily = fonts.mono,
                        fontSize = 10.5.sp,
                        horizontalPadding = 9.dp,
                        verticalPadding = 3.dp,
                        textDirection = TextDirection.Ltr
                    )
                }
            }

            if (otherSessions.isEmpty()) {
                SoftPremiumCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SoftPremiumIconWell(size = 40.dp, cornerRadius = 13.dp) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MergeType,
                            contentDescription = null,
                            tint = soft.inkSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Text(
                        text = if (isArabic) {
                            "لا توجد محادثات أخرى للدمج بعد"
                        } else {
                            "No other threads available yet"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.sp
                        ),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = if (isArabic) {
                            "ابدأ محادثة ثانية لتتمكن من دمجها هنا في محادثة حالية أو جديدة."
                        } else {
                            "Create a second conversation to combine threads into an existing or brand-new chat."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            lineHeight = 19.sp,
                            letterSpacing = 0.sp
                        ),
                        color = soft.inkMuted
                    )
                }
            } else {
                otherSessions.forEach { target ->
                    val lastSnippet = target.messages.lastOrNull()?.text
                        ?.replace("\n", " ")
                        ?.trim()
                        .orEmpty()
                    SoftPremiumDualCard(
                        outerCorner = 24.dp,
                        innerCorner = 19.dp,
                        topPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        bottomPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        topContent = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SoftPremiumIconWell(size = 38.dp, cornerRadius = 12.dp) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.MergeType,
                                        contentDescription = null,
                                        tint = soft.inkPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = target.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = uiFont,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.8.sp,
                                            textDirection = TextDirection.Content
                                        ),
                                        color = soft.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (lastSnippet.isNotEmpty()) {
                                        Text(
                                            text = lastSnippet,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = uiFont,
                                                fontSize = 12.2.sp,
                                                textDirection = TextDirection.Content
                                            ),
                                            color = soft.inkMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                SoftPremiumPill(
                                    text = "${target.messages.size} msg",
                                    fontFamily = fonts.mono,
                                    fontSize = 10.5.sp,
                                    horizontalPadding = 9.dp,
                                    verticalPadding = 4.dp,
                                    textDirection = TextDirection.Ltr
                                )
                            }
                        },
                        bottomContent = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SoftPremiumSecondaryButton(
                                    onClick = { onMergeIntoExisting(target.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("merge_existing_${target.id}"),
                                    height = 48.dp,
                                    cornerRadius = 999.dp,
                                    surfaceBg = soft.cardSurface
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.MergeType,
                                        contentDescription = null,
                                        tint = soft.inkPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (isArabic) "دمج داخلها" else "Merge into it",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = uiFont,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.2.sp,
                                            letterSpacing = 0.sp
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        color = soft.inkPrimary
                                    )
                                }
                                SoftPremiumPrimaryButton(
                                    onClick = { onMergeIntoNew(target.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("merge_new_${target.id}"),
                                    height = 48.dp,
                                    cornerRadius = 999.dp
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = soft.primaryInk,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (isArabic) "دمج في جديدة" else "New merged chat",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = uiFont,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.2.sp,
                                            letterSpacing = 0.sp
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        color = soft.primaryInk
                                    )
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
