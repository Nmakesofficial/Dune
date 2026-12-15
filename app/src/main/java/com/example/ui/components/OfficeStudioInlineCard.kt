package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.OfficeFormulaEngine
import com.example.model.OfficeDocType
import com.example.model.OfficeExportFormat
import com.example.model.OfficeTemplatePreset
import com.example.model.OfficeWorkspaceDocument
import com.example.ui.theme.DuneTheme

internal fun officeDocIcon(type: OfficeDocType): ImageVector = when (type) {
    OfficeDocType.WORD_DOCX -> Icons.Outlined.Description
    OfficeDocType.EXCEL_XLSX -> Icons.Outlined.TableChart
    OfficeDocType.SLIDES_PPTX -> Icons.Outlined.Slideshow
}

/**
 * Simple, calm, single-row inline document link displayed right below a normal AI reply.
 * Tapping anywhere opens the full-screen distraction-free Docs / Sheets / Slides editor.
 */
@Composable
fun OfficeStudioInlineCard(
    document: OfficeWorkspaceDocument,
    onOpenStudio: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onExportFormat: (OfficeExportFormat) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val ar = document.isArabic
    val uiFont = if (ar) fonts.arabic else fonts.latin
    val dir = if (ar) LayoutDirection.Rtl else LayoutDirection.Ltr
    val textDir = if (ar) TextDirection.Rtl else TextDirection.Ltr

    val kindLabel = when (document.type) {
        OfficeDocType.WORD_DOCX -> "Docs"
        OfficeDocType.EXCEL_XLSX -> "Sheets"
        OfficeDocType.SLIDES_PPTX -> "Slides"
    }

    val metaLabel = when (document.type) {
        OfficeDocType.WORD_DOCX -> if (ar) "$kindLabel · ${document.wordCount} كلمة"
        else "$kindLabel · ${document.wordCount} words"
        OfficeDocType.EXCEL_XLSX -> {
            val fCount = OfficeFormulaEngine.countFormulas(document.sheets)
            if (ar) "$kindLabel · ${document.sheets.size} ورقات · $fCount معادلة"
            else "$kindLabel · ${document.sheets.size} sheets · $fCount fx"
        }
        OfficeDocType.SLIDES_PPTX -> if (ar) "$kindLabel · ${document.slides.size} شرائح"
        else "$kindLabel · ${document.slides.size} slides"
    }

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(16.dp))
                .background(tokens.cardSurface)
                .border(0.7.dp, tokens.hairline, RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClick = onOpenStudio)
                .padding(horizontal = 13.dp, vertical = 11.dp)
                .testTag("office_open_studio_btn"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.subtleFill),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = officeDocIcon(document.type),
                    contentDescription = null,
                    tint = tokens.inkPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.Medium,
                        fontSize = if (ar) 14.sp else 14.2.sp,
                        lineHeight = 19.sp,
                        textDirection = textDir,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
                    ),
                    color = tokens.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = uiFont,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        textDirection = textDir,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
                    ),
                    color = tokens.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = if (ar) "فتح" else "Open",
                tint = tokens.inkMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Clean, minimal Office Hub content shown inside Artifacts → Office:
 * Only the 3 format launchers (Docs, Sheets, Slides) and recent documents from this chat.
 */
@Composable
fun OfficeStudioHubSheetContent(
    isArabic: Boolean,
    recentDocuments: List<Pair<String, OfficeWorkspaceDocument>>,
    onCreateBlank: (OfficeDocType) -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onSelectTemplate: (OfficeTemplatePreset) -> Unit = {},
    onOpenRecentMessageDoc: (String) -> Unit,
    showHeader: Boolean = true,
    modifier: Modifier = Modifier
) {
    val tokens = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val uiFont = if (isArabic) fonts.arabic else fonts.latin
    val textDir = if (isArabic) TextDirection.Rtl else TextDirection.Ltr

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 18.dp)
            .padding(bottom = 26.dp)
            .testTag("office_studio_hub_sheet"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (showHeader) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isArabic) "المكتب" else "Office",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp,
                        textDirection = textDir
                    ),
                    color = tokens.inkPrimary
                )
                Text(
                    text = if (isArabic) "افتح مساحة جديدة أو اطلب من الذكاء الاصطناعي إنشاء أي ملف في المحادثة"
                    else "Open a blank file or ask AI in chat to draft one for you",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = uiFont,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        textDirection = textDir
                    ),
                    color = tokens.inkMuted
                )
            }
        }

        // 3 Minimal Format Launcher Tiles (Docs / Sheets / Slides)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OfficeDocType.entries.forEach { docType ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .softPremiumSurface(tokens, cornerRadius = 18.dp, elevation = tokens.smallShadow)
                        .clickable(role = Role.Button) { onCreateBlank(docType) }
                        .padding(horizontal = 10.dp, vertical = 16.dp)
                        .testTag("hub_new_${docType.badge.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SoftPremiumIconWell(size = 40.dp, cornerRadius = 12.dp, highlighted = true) {
                        Icon(
                            imageVector = officeDocIcon(docType),
                            contentDescription = null,
                            tint = tokens.primaryInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = when (docType) {
                            OfficeDocType.WORD_DOCX -> "Docs"
                            OfficeDocType.EXCEL_XLSX -> "Sheets"
                            OfficeDocType.SLIDES_PPTX -> "Slides"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = fonts.latin,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = tokens.inkPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = ".${docType.primaryExtension}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fonts.mono,
                            fontSize = 10.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = tokens.inkMuted
                    )
                }
            }
        }

        // Recent documents from this conversation (shown only when present)
        if (recentDocuments.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isArabic) "ملفات هذه المحادثة" else "In this chat",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    ),
                    color = tokens.inkMuted
                )
                SoftPremiumCard(
                    cornerRadius = 20.dp,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    recentDocuments.forEachIndexed { idx, (msgId, doc) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable(role = Role.Button) { onOpenRecentMessageDoc(msgId) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SoftPremiumIconWell(size = 34.dp, cornerRadius = 10.dp) {
                                Icon(officeDocIcon(doc.type), contentDescription = null, tint = tokens.inkPrimary, modifier = Modifier.size(17.dp))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = doc.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = uiFont,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.5.sp,
                                        textDirection = textDir
                                    ),
                                    color = tokens.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = doc.primaryFileName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = fonts.mono,
                                        fontSize = 10.5.sp,
                                        textDirection = TextDirection.Ltr
                                    ),
                                    color = tokens.inkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = tokens.inkMuted, modifier = Modifier.size(18.dp))
                        }
                        if (idx < recentDocuments.lastIndex) {
                            SoftPremiumDivider(insetStart = 60.dp)
                        }
                    }
                }
            }
        } else {
            Text(
                text = if (isArabic) "جرّب في المحادثة: «أنشئ لي docs عن خلايا الدم»"
                else "Try in chat: “Create a doc about blood cells”",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = uiFont,
                    fontSize = 12.sp,
                    textDirection = textDir
                ),
                color = tokens.inkMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}
