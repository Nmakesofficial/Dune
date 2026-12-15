package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.OfficeFormulaEngine
import com.example.model.OfficeBlockType
import com.example.model.OfficeDocBlock
import com.example.model.OfficeSheet
import com.example.model.OfficeWorkspaceDocument
import com.example.model.SheetColumnFormat
import com.example.ui.theme.DuneTheme
import java.util.Locale
import java.util.UUID

internal fun officeHexColor(hex: String): Color {
    val clean = hex.trimStart('#')
    val argb = runCatching {
        when (clean.length) {
            6 -> (0xFF000000L or clean.toLong(16)).toInt()
            8 -> clean.toLong(16).toInt()
            else -> 0xFFFFFFFF.toInt()
        }
    }.getOrDefault(0xFFFFFFFF.toInt())
    return Color(argb)
}

// =============================================================================
// 1. WORD / DOCS — DISTRACTION-FREE FULL-BLEED EDITORIAL CANVAS (.docx)
// =============================================================================

@Composable
fun WordDocEditorPane(
    document: OfficeWorkspaceDocument,
    selectedBlockId: String?,
    onSelectBlock: (String) -> Unit,
    onDocumentChange: (OfficeWorkspaceDocument) -> Unit,
    modifier: Modifier = Modifier
) {
    val fonts = DuneTheme.fonts
    val ar = document.isArabic
    val docFont = if (ar) fonts.arabic else fonts.latin
    val dir = if (ar) LayoutDirection.Rtl else LayoutDirection.Ltr
    val textDir = if (ar) TextDirection.Rtl else TextDirection.Ltr

    val t = document.theme
    val canvasBg = officeCanvasBackground(t.pageBgHex, t.isDarkCanvas)
    val softSurface = if (t.isDarkCanvas) Color(0xFF1A1B1F) else officeHexColor(t.surfaceHex).copy(alpha = 0.72f)
    val inkPrimary = officeHexColor(t.primaryInkHex)
    val inkSecondary = officeHexColor(t.secondaryInkHex)
    val accent = officeHexColor(t.accentHex)
    val borderCol = officeHexColor(t.borderHex).copy(alpha = if (t.isDarkCanvas) 0.7f else 0.65f)

    fun updateBlock(id: String, transform: (OfficeDocBlock) -> OfficeDocBlock) {
        onDocumentChange(
            document.copy(
                docBlocks = document.docBlocks.map { if (it.id == id) transform(it) else it },
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .background(canvasBg)
                .statusBarsPadding()
                .testTag("office_word_editor"),
            contentPadding = PaddingValues(
                start = 24.dp,
                end = 24.dp,
                top = 60.dp,
                bottom = 148.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Borderless document title & optional subtitle
            item(key = "doc_title_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 660.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EditableCleanText(
                        value = document.title,
                        placeholder = if (ar) "عنوان المستند" else "Untitled document",
                        onChange = { onDocumentChange(document.copy(title = it, updatedAtMillis = System.currentTimeMillis())) },
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = docFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 24.sp,
                            lineHeight = 32.sp,
                            letterSpacing = if (ar) 0.sp else (-0.35).sp,
                            color = inkPrimary,
                            textDirection = textDir
                        ),
                        placeholderColor = inkSecondary.copy(alpha = 0.4f),
                        cursor = accent
                    )
                    if (document.subtitle.isNotBlank()) {
                        EditableCleanText(
                            value = document.subtitle,
                            placeholder = "",
                            onChange = { onDocumentChange(document.copy(subtitle = it, updatedAtMillis = System.currentTimeMillis())) },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = docFont,
                                fontSize = 14.5.sp,
                                lineHeight = 22.sp,
                                color = inkSecondary.copy(alpha = 0.8f),
                                textDirection = textDir
                            ),
                            placeholderColor = inkSecondary.copy(alpha = 0.35f),
                            cursor = accent
                        )
                    }
                }
            }

            // Flowing document blocks — zero borders, zero card boxes, pure calm page
            itemsIndexed(document.docBlocks, key = { _, b -> b.id }) { _, block ->
                val isFocused = selectedBlockId == block.id
                val textDecoration = if (block.isUnderline) TextDecoration.Underline else TextDecoration.None
                val fontStyle = if (block.isItalic) FontStyle.Italic else FontStyle.Normal

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .fillMaxWidth()
                        .widthIn(max = 660.dp)
                        .clickable { onSelectBlock(block.id) }
                ) {
                    when (block.type) {
                        OfficeBlockType.HEADING_1 -> {
                            EditableCleanText(
                                value = block.text,
                                placeholder = if (ar) "عنوان رئيسي" else "Heading",
                                onFocused = { onSelectBlock(block.id) },
                                onChange = { v -> updateBlock(block.id) { it.copy(text = v) } },
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = docFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontStyle = fontStyle,
                                    textDecoration = textDecoration,
                                    fontSize = 20.sp,
                                    lineHeight = 28.sp,
                                    letterSpacing = if (ar) 0.sp else (-0.25).sp,
                                    color = inkPrimary,
                                    textDirection = textDir
                                ),
                                placeholderColor = inkSecondary.copy(alpha = 0.4f),
                                cursor = accent,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }

                        OfficeBlockType.HEADING_2 -> {
                            EditableCleanText(
                                value = block.text,
                                placeholder = if (ar) "عنوان فرعي" else "Subheading",
                                onFocused = { onSelectBlock(block.id) },
                                onChange = { v -> updateBlock(block.id) { it.copy(text = v) } },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = docFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontStyle = fontStyle,
                                    textDecoration = textDecoration,
                                    fontSize = 17.5.sp,
                                    lineHeight = 25.sp,
                                    color = inkPrimary,
                                    textDirection = textDir
                                ),
                                placeholderColor = inkSecondary.copy(alpha = 0.4f),
                                cursor = accent,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        OfficeBlockType.PARAGRAPH -> {
                            EditableCleanText(
                                value = block.text,
                                placeholder = if (ar) "ابدأ الكتابة..." else "Start writing...",
                                onFocused = { onSelectBlock(block.id) },
                                onChange = { v -> updateBlock(block.id) { it.copy(text = v) } },
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = docFont,
                                    fontWeight = if (block.isBold) FontWeight.SemiBold else FontWeight.Normal,
                                    fontStyle = fontStyle,
                                    textDecoration = textDecoration,
                                    fontSize = 16.5.sp,
                                    lineHeight = 26.5.sp,
                                    letterSpacing = if (ar) 0.sp else (-0.1).sp,
                                    color = inkPrimary.copy(alpha = 0.92f),
                                    textDirection = textDir
                                ),
                                placeholderColor = inkSecondary.copy(alpha = 0.38f),
                                cursor = accent
                            )
                        }

                        OfficeBlockType.BULLET_LIST -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (block.text.isNotBlank()) {
                                    EditableCleanText(
                                        value = block.text,
                                        placeholder = "",
                                        onFocused = { onSelectBlock(block.id) },
                                        onChange = { v -> updateBlock(block.id) { it.copy(text = v) } },
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontFamily = docFont,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp,
                                            lineHeight = 24.sp,
                                            color = inkPrimary,
                                            textDirection = textDir
                                        ),
                                        placeholderColor = inkSecondary.copy(alpha = 0.38f),
                                        cursor = accent
                                    )
                                }
                                block.items.forEachIndexed { bIdx, item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 10.dp)
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(inkPrimary.copy(alpha = 0.55f))
                                        )
                                        EditableCleanText(
                                            value = item,
                                            placeholder = if (ar) "عنصر قائمة..." else "List item...",
                                            onFocused = { onSelectBlock(block.id) },
                                            onChange = { v ->
                                                updateBlock(block.id) { cur ->
                                                    cur.copy(items = cur.items.mapIndexed { i, s -> if (i == bIdx) v else s })
                                                }
                                            },
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontFamily = docFont,
                                                fontWeight = if (block.isBold) FontWeight.SemiBold else FontWeight.Normal,
                                                fontStyle = fontStyle,
                                                textDecoration = textDecoration,
                                                fontSize = 16.sp,
                                                lineHeight = 25.5.sp,
                                                color = inkPrimary.copy(alpha = 0.92f),
                                                textDirection = textDir
                                            ),
                                            placeholderColor = inkSecondary.copy(alpha = 0.38f),
                                            cursor = accent,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                if (isFocused) {
                                    Text(
                                        text = if (ar) "+ نقطة" else "+ Add item",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = docFont,
                                            fontSize = 12.5.sp
                                        ),
                                        color = inkSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                updateBlock(block.id) { cur ->
                                                    cur.copy(items = cur.items + "")
                                                }
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        OfficeBlockType.CALLOUT -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .heightIn(min = 38.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.5f))
                                )
                                EditableCleanText(
                                    value = block.text,
                                    placeholder = if (ar) "ملاحظة..." else "Note...",
                                    onFocused = { onSelectBlock(block.id) },
                                    onChange = { v -> updateBlock(block.id) { it.copy(text = v) } },
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = docFont,
                                        fontStyle = FontStyle.Italic,
                                        fontSize = 15.5.sp,
                                        lineHeight = 24.5.sp,
                                        color = inkSecondary,
                                        textDirection = textDir
                                    ),
                                    placeholderColor = inkSecondary.copy(alpha = 0.38f),
                                    cursor = accent,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        OfficeBlockType.KPI_ROW -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                block.metrics.forEach { m ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(softSurface)
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = m.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = docFont,
                                                fontSize = 10.5.sp,
                                                textDirection = textDir
                                            ),
                                            color = inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = m.value,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = fonts.latin,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 18.sp,
                                                textDirection = TextDirection.Ltr
                                            ),
                                            color = inkPrimary,
                                            maxLines = 1
                                        )
                                        if (m.delta.isNotBlank()) {
                                            Text(
                                                text = m.delta,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = docFont,
                                                    fontSize = 10.sp,
                                                    textDirection = textDir
                                                ),
                                                color = inkSecondary.copy(alpha = 0.8f),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OfficeBlockType.TABLE -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (block.text.isNotBlank()) {
                                    Text(
                                        text = block.text,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = docFont,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            textDirection = textDir
                                        ),
                                        color = inkSecondary
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(0.6.dp, borderCol, RoundedCornerShape(12.dp))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(softSurface)
                                            .padding(horizontal = 10.dp, vertical = 9.dp)
                                    ) {
                                        block.tableHeaders.forEach { h ->
                                            Text(
                                                text = h,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = docFont,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.sp,
                                                    textDirection = textDir
                                                ),
                                                color = inkPrimary,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(horizontal = 3.dp),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    HorizontalDivider(thickness = 0.6.dp, color = borderCol)
                                    block.tableRows.forEachIndexed { rIdx, row ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            block.tableHeaders.indices.forEach { cIdx ->
                                                val cellVal = row.getOrNull(cIdx).orEmpty()
                                                EditableCleanText(
                                                    value = cellVal,
                                                    placeholder = "—",
                                                    onFocused = { onSelectBlock(block.id) },
                                                    onChange = { v ->
                                                        updateBlock(block.id) { cur ->
                                                            val updatedRows = cur.tableRows.mapIndexed { ri, r ->
                                                                if (ri == rIdx) {
                                                                    List(cur.tableHeaders.size) { ci ->
                                                                        if (ci == cIdx) v else r.getOrNull(ci).orEmpty()
                                                                    }
                                                                } else r
                                                            }
                                                            cur.copy(tableRows = updatedRows)
                                                        }
                                                    },
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = docFont,
                                                        fontSize = 13.sp,
                                                        lineHeight = 18.sp,
                                                        color = inkPrimary.copy(alpha = 0.9f),
                                                        textDirection = textDir
                                                    ),
                                                    placeholderColor = inkSecondary.copy(alpha = 0.35f),
                                                    cursor = accent,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(horizontal = 3.dp)
                                                )
                                            }
                                        }
                                        if (rIdx < block.tableRows.lastIndex) {
                                            HorizontalDivider(thickness = 0.5.dp, color = borderCol.copy(alpha = 0.6f))
                                        }
                                    }
                                }
                            }
                        }

                        OfficeBlockType.DIVIDER -> {
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = borderCol,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }

                        OfficeBlockType.SIGNATURE -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(140.dp)
                                        .height(0.8.dp)
                                        .background(borderCol)
                                )
                                EditableCleanText(
                                    value = block.text,
                                    placeholder = if (ar) "الاسم" else "Name",
                                    onFocused = { onSelectBlock(block.id) },
                                    onChange = { v -> updateBlock(block.id) { it.copy(text = v) } },
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = docFont,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 14.sp,
                                        color = inkPrimary,
                                        textDirection = textDir
                                    ),
                                    placeholderColor = inkSecondary.copy(alpha = 0.4f),
                                    cursor = accent
                                )
                                if (block.subtext.isNotBlank()) {
                                    Text(
                                        text = block.subtext,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = docFont,
                                            fontSize = 12.sp,
                                            textDirection = textDir
                                        ),
                                        color = inkSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quiet tap zone below content to continue writing naturally
            item(key = "doc_append_space") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clickable {
                            val newBlock = OfficeDocBlock(
                                id = UUID.randomUUID().toString(),
                                type = OfficeBlockType.PARAGRAPH,
                                text = ""
                            )
                            onDocumentChange(
                                document.copy(
                                    docBlocks = document.docBlocks + newBlock,
                                    updatedAtMillis = System.currentTimeMillis()
                                )
                            )
                            onSelectBlock(newBlock.id)
                        }
                )
            }
        }
    }
}

@Composable
private fun EditableCleanText(
    value: String,
    placeholder: String,
    onChange: (String) -> Unit,
    style: TextStyle,
    placeholderColor: Color,
    cursor: Color,
    onFocused: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth()) {
        if (value.isEmpty() && placeholder.isNotEmpty()) {
            Text(
                text = placeholder,
                style = style.copy(color = placeholderColor),
                modifier = Modifier.fillMaxWidth()
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = style,
            cursorBrush = SolidColor(cursor),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { if (it.isFocused) onFocused() }
        )
    }
}

// =============================================================================
// 2. EXCEL / SHEETS — DISTRACTION-FREE FULL-BLEED GRID CANVAS (.xlsx)
// =============================================================================

@Composable
fun ExcelSheetEditorPane(
    document: OfficeWorkspaceDocument,
    selectedRow: Int,
    selectedCol: Int,
    showMiniChart: Boolean,
    onSelectCell: (Int, Int) -> Unit,
    onDocumentChange: (OfficeWorkspaceDocument) -> Unit,
    modifier: Modifier = Modifier
) {
    val fonts = DuneTheme.fonts
    val ar = document.isArabic
    val uiFont = if (ar) fonts.arabic else fonts.latin
    val dir = if (ar) LayoutDirection.Rtl else LayoutDirection.Ltr
    val textDir = if (ar) TextDirection.Rtl else TextDirection.Ltr

    val t = document.theme
    val canvasBg = officeCanvasBackground(t.pageBgHex, t.isDarkCanvas)
    val cellSurface = if (t.isDarkCanvas) Color(0xFF17181C) else Color.White
    val subtleSurface = if (t.isDarkCanvas) Color(0xFF1F2026) else Color(0xFFF1F2F5)
    val inkPrimary = officeHexColor(t.primaryInkHex)
    val inkSecondary = officeHexColor(t.secondaryInkHex)
    val gridLine = if (t.isDarkCanvas) Color(0xFF2B2D35) else Color(0xFFE5E7EC)
    val activeBorder = if (t.isDarkCanvas) Color(0xFFF2F4F8) else Color(0xFF122238)

    val sheets = document.sheets
    val activeIdx = document.activeSheetIndex.coerceIn(0, (sheets.size - 1).coerceAtLeast(0))
    val activeSheet = sheets.getOrNull(activeIdx) ?: return

    val safeRow = selectedRow.coerceIn(0, (activeSheet.rows.size - 1).coerceAtLeast(0))
    val safeCol = selectedCol.coerceIn(0, (activeSheet.headers.size - 1).coerceAtLeast(0))
    var editingCellKey by remember(document.id, activeIdx) { mutableStateOf<Pair<Int, Int>?>(null) }

    fun updateActiveSheet(transform: (OfficeSheet) -> OfficeSheet) {
        val next = document.sheets.mapIndexed { i, s -> if (i == activeIdx) transform(s) else s }
        onDocumentChange(document.copy(sheets = next, updatedAtMillis = System.currentTimeMillis()))
    }

    fun setCell(r: Int, c: Int, newValue: String) {
        updateActiveSheet { s ->
            val cols = s.headers.size.coerceAtLeast(c + 1)
            val rows = s.rows.mapIndexed { ri, row ->
                if (ri == r) List(cols) { ci -> if (ci == c) newValue else row.getOrNull(ci).orEmpty() }
                else row
            }
            s.copy(rows = rows)
        }
    }

    val hScroll = rememberScrollState()
    val colCount = activeSheet.headers.size.coerceAtLeast(1)
    val rowNumW = 34.dp

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .background(canvasBg)
                .statusBarsPadding()
                .testTag("office_excel_editor"),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 60.dp,
                bottom = 148.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Minimal borderless workbook title + sheet name
            item(key = "sheet_title_header") {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    EditableCleanText(
                        value = document.title,
                        placeholder = if (ar) "جدول بيانات بدون عنوان" else "Untitled sheet",
                        onChange = { onDocumentChange(document.copy(title = it, updatedAtMillis = System.currentTimeMillis())) },
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 23.sp,
                            lineHeight = 30.sp,
                            letterSpacing = if (ar) 0.sp else (-0.3).sp,
                            color = inkPrimary,
                            textDirection = textDir
                        ),
                        placeholderColor = inkSecondary.copy(alpha = 0.4f),
                        cursor = activeBorder
                    )
                    if (sheets.size > 1 || activeSheet.name.isNotBlank()) {
                        Text(
                            text = if (sheets.size > 1) "${activeSheet.name} · ${activeIdx + 1}/${sheets.size}" else activeSheet.name,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = uiFont,
                                fontSize = 13.sp,
                                textDirection = textDir
                            ),
                            color = inkSecondary.copy(alpha = 0.72f)
                        )
                    }
                }
            }

            // Optional inline chart (toggled only from bottom bar pill)
            item(key = "sheet_inline_chart") {
                AnimatedVisibility(visible = showMiniChart) {
                    val numColIdx = activeSheet.columnFormats.indexOfFirst {
                        it == SheetColumnFormat.CURRENCY_USD || it == SheetColumnFormat.NUMBER
                    }.takeIf { it >= 0 } ?: 1
                    val chartEntries = activeSheet.rows.mapIndexedNotNull { rIdx, row ->
                        val label = row.firstOrNull().orEmpty().trim()
                        val lower = label.lowercase(Locale.ROOT)
                        if (label.isEmpty() || lower.startsWith("total") || lower.startsWith("average") ||
                            lower.startsWith("الإجمالي") || lower.startsWith("المجموع") || lower.startsWith("المتوسط")
                        ) return@mapIndexedNotNull null
                        val ev = OfficeFormulaEngine.evaluateCell(activeSheet, rIdx, numColIdx)
                        val num = ev.numeric?.takeIf { it > 0.0 } ?: return@mapIndexedNotNull null
                        Triple(label, num, ev.display)
                    }.take(6)
                    val maxV = (chartEntries.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(cellSurface)
                            .border(0.6.dp, gridLine, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = activeSheet.headers.getOrElse(numColIdx) { activeSheet.name },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            ),
                            color = inkSecondary
                        )
                        chartEntries.forEach { (label, value, disp) ->
                            val ratio = (value / maxV).toFloat().coerceIn(0.05f, 1f)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont, fontSize = 11.5.sp),
                                    color = inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(82.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(subtleSurface)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ratio)
                                            .height(8.dp)
                                            .clip(CircleShape)
                                            .background(activeBorder)
                                    )
                                }
                                Text(
                                    text = disp,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = fonts.mono,
                                        fontSize = 10.5.sp,
                                        textDirection = TextDirection.Ltr
                                    ),
                                    color = inkPrimary,
                                    modifier = Modifier.width(62.dp),
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                    }
                }
            }

            // Crisp minimal spreadsheet grid with in-place cell editing
            item(key = "sheet_grid") {
                Column(
                    modifier = Modifier
                        .horizontalScroll(hScroll)
                        .clip(RoundedCornerShape(16.dp))
                        .border(0.6.dp, gridLine, RoundedCornerShape(16.dp))
                        .background(cellSurface)
                ) {
                    // Subtle column letters row (A, B, C...)
                    Row(modifier = Modifier.background(subtleSurface.copy(alpha = 0.7f))) {
                        Box(
                            modifier = Modifier
                                .width(rowNumW)
                                .height(26.dp)
                                .border(0.35.dp, gridLine)
                        )
                        for (c in 0 until colCount) {
                            val cellW = if (c == 0) 154.dp else 112.dp
                            val isActiveCol = c == safeCol
                            Box(
                                modifier = Modifier
                                    .width(cellW)
                                    .height(26.dp)
                                    .border(0.35.dp, gridLine),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = OfficeFormulaEngine.columnIndexToLetter(c),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = fonts.mono,
                                        fontWeight = if (isActiveCol) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 10.sp
                                    ),
                                    color = if (isActiveCol) inkPrimary else inkSecondary.copy(alpha = 0.65f)
                                )
                            }
                        }
                    }

                    // Header row (editable inline)
                    Row(modifier = Modifier.background(subtleSurface)) {
                        Box(
                            modifier = Modifier
                                .width(rowNumW)
                                .height(42.dp)
                                .border(0.35.dp, gridLine),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "1",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono, fontSize = 10.sp),
                                color = inkSecondary.copy(alpha = 0.65f)
                            )
                        }
                        activeSheet.headers.forEachIndexed { c, header ->
                            val cellW = if (c == 0) 154.dp else 112.dp
                            Box(
                                modifier = Modifier
                                    .width(cellW)
                                    .height(42.dp)
                                    .border(0.35.dp, gridLine)
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                BasicTextField(
                                    value = header,
                                    onValueChange = { v ->
                                        updateActiveSheet { s ->
                                            s.copy(headers = s.headers.mapIndexed { i, h -> if (i == c) v else h })
                                        }
                                    },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = uiFont,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        color = inkPrimary,
                                        textDirection = textDir
                                    ),
                                    cursorBrush = SolidColor(activeBorder),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    // Data rows
                    activeSheet.rows.forEachIndexed { rIdx, row ->
                        val firstLower = row.firstOrNull()?.trim()?.lowercase(Locale.ROOT).orEmpty()
                        val isTotalRow = firstLower.startsWith("total") ||
                            firstLower.startsWith("average") ||
                            firstLower.startsWith("subtotal") ||
                            firstLower.startsWith("الإجمالي") ||
                            firstLower.startsWith("المجموع") ||
                            firstLower.startsWith("المتوسط") ||
                            row.any { it.trim().uppercase(Locale.US).startsWith("=SUM(") }

                        val rowBg = if (isTotalRow) subtleSurface.copy(alpha = 0.72f) else cellSurface
                        Row(modifier = Modifier.background(rowBg)) {
                            Box(
                                modifier = Modifier
                                    .width(rowNumW)
                                    .height(42.dp)
                                    .background(subtleSurface.copy(alpha = 0.45f))
                                    .border(0.35.dp, gridLine),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${rIdx + 2}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = fonts.mono,
                                        fontWeight = if (rIdx == safeRow) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 10.sp
                                    ),
                                    color = if (rIdx == safeRow) inkPrimary else inkSecondary.copy(alpha = 0.6f)
                                )
                            }
                            for (c in 0 until colCount) {
                                val cellW = if (c == 0) 154.dp else 112.dp
                                val isSelected = rIdx == safeRow && c == safeCol
                                val isEditingThis = editingCellKey == (rIdx to c)
                                val rawVal = row.getOrNull(c).orEmpty()
                                val eval = OfficeFormulaEngine.evaluateCell(activeSheet, rIdx, c)
                                val isNumericCell = eval.numeric != null && c > 0

                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .width(cellW)
                                        .height(42.dp)
                                        .then(
                                            if (isSelected) {
                                                Modifier
                                                    .background(activeBorder.copy(alpha = 0.05f))
                                                    .border(1.5.dp, activeBorder)
                                            } else {
                                                Modifier.border(0.35.dp, gridLine)
                                            }
                                        )
                                        .clickable {
                                            if (isSelected) {
                                                editingCellKey = rIdx to c
                                            } else {
                                                editingCellKey = null
                                                onSelectCell(rIdx, c)
                                            }
                                        }
                                        .padding(horizontal = 10.dp),
                                    contentAlignment = if (isNumericCell && !isEditingThis) Alignment.CenterEnd else Alignment.CenterStart
                                ) {
                                    if (isEditingThis) {
                                        BasicTextField(
                                            value = rawVal,
                                            onValueChange = { setCell(rIdx, c, it) },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = if (rawVal.startsWith("=")) fonts.mono else uiFont,
                                                fontSize = 13.sp,
                                                color = inkPrimary,
                                                textDirection = TextDirection.Content
                                            ),
                                            cursorBrush = SolidColor(activeBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        Text(
                                            text = eval.display,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = if (isNumericCell) fonts.mono else uiFont,
                                                fontWeight = if (isTotalRow || eval.isFormula) FontWeight.SemiBold else FontWeight.Normal,
                                                fontSize = if (isNumericCell) 12.5.sp else 13.sp,
                                                textDirection = if (isNumericCell) TextDirection.Ltr else textDir
                                            ),
                                            color = when {
                                                eval.isError -> Color(0xFFDC2626)
                                                eval.isFormula && !isTotalRow -> if (t.isDarkCanvas) Color(0xFF86EFAC) else Color(0xFF15803D)
                                                else -> inkPrimary
                                            },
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

            if (activeSheet.summaryNote.isNotBlank()) {
                item(key = "sheet_summary_note") {
                    Text(
                        text = activeSheet.summaryNote,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            textDirection = textDir
                        ),
                        color = inkSecondary.copy(alpha = 0.78f)
                    )
                }
            }
        }
    }
}
