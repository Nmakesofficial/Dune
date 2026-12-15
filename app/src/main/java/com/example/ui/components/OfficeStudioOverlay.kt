package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.OfficeFormulaEngine
import com.example.model.OfficeBlockType
import com.example.model.OfficeChartBar
import com.example.model.OfficeDocBlock
import com.example.model.OfficeDocType
import com.example.model.OfficeExportFormat
import com.example.model.OfficeMetricItem
import com.example.model.OfficeSheet
import com.example.model.OfficeSlide
import com.example.model.OfficeSlideLayout
import com.example.model.OfficeThemePreset
import com.example.model.OfficeWorkspaceDocument
import com.example.model.SheetColumnFormat
import com.example.ui.theme.DuneTheme
import java.util.Locale
import java.util.UUID

private enum class OfficeActiveSheet {
    NONE,
    AI_EDIT,
    FILE_EXPORT,
    WORD_FORMAT,
    SHEET_FORMULA,
    SHEET_ADD,
    SLIDE_LAYOUT,
    SLIDE_EDIT
}

/**
 * Ultra-minimal distraction-free Office Studio overlay for Docs (.docx), Sheets (.xlsx),
 * and Slides (.pptx). Zero top chrome — only the pure document canvas fading softly into
 * a single floating bottom pill bar (`AI Edit` + contextual squircle tools).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficeStudioOverlay(
    document: OfficeWorkspaceDocument,
    canUndo: Boolean,
    isAiBusy: Boolean,
    onDocumentChange: (OfficeWorkspaceDocument) -> Unit,
    onUndo: () -> Unit,
    onRunAiCommand: (String) -> Unit,
    onExport: (OfficeExportFormat) -> Unit,
    onShareMarkdown: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val ar = document.isArabic
    val uiFont = if (ar) fonts.arabic else fonts.latin
    val textDir = if (ar) TextDirection.Rtl else TextDirection.Ltr
    val canvasBg = officeCanvasBackground(document.theme.pageBgHex, document.theme.isDarkCanvas)
    val isDarkCanvas = document.theme.isDarkCanvas

    var activeSheet by remember { mutableStateOf(OfficeActiveSheet.NONE) }
    var isPresentModeOpen by remember { mutableStateOf(false) }
    var aiPromptText by remember { mutableStateOf("") }

    // Word active block tracking (falls back to first paragraph/block so B/I/U always work)
    var selectedBlockId by remember(document.id) { mutableStateOf<String?>(null) }
    val targetWordBlock: OfficeDocBlock? = remember(document.docBlocks, selectedBlockId) {
        document.docBlocks.firstOrNull { it.id == selectedBlockId }
            ?: document.docBlocks.firstOrNull { it.type == OfficeBlockType.PARAGRAPH }
            ?: document.docBlocks.firstOrNull()
    }

    // Excel active cell & chart toggle
    val activeSheetIdx = document.activeSheetIndex.coerceIn(0, (document.sheets.size - 1).coerceAtLeast(0))
    val currentExcelSheet = document.sheets.getOrNull(activeSheetIdx)
    var selectedRow by remember(document.id, activeSheetIdx) { mutableIntStateOf(0) }
    var selectedCol by remember(document.id, activeSheetIdx) { mutableIntStateOf(0) }
    var showMiniChart by remember(document.id) { mutableStateOf(false) }

    val safeRow = selectedRow.coerceIn(0, ((currentExcelSheet?.rows?.size ?: 1) - 1).coerceAtLeast(0))
    val safeCol = selectedCol.coerceIn(0, ((currentExcelSheet?.headers?.size ?: 1) - 1).coerceAtLeast(0))
    val activeRawCell = currentExcelSheet?.rows?.getOrNull(safeRow)?.getOrNull(safeCol).orEmpty()
    val activeCellRef = if (currentExcelSheet != null && currentExcelSheet.rows.isNotEmpty()) {
        OfficeFormulaEngine.cellRef(safeCol, safeRow)
    } else "A1"

    // Slides active slide tracking
    val activeSlideIdx = document.activeSlideIndex.coerceIn(0, (document.slides.size - 1).coerceAtLeast(0))
    val currentSlide = document.slides.getOrNull(activeSlideIdx)

    fun mutateTargetWordBlock(transform: (OfficeDocBlock) -> OfficeDocBlock) {
        val target = targetWordBlock ?: return
        onDocumentChange(
            document.copy(
                docBlocks = document.docBlocks.map { if (it.id == target.id) transform(it) else it },
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        selectedBlockId = target.id
    }

    fun appendWordBlock(block: OfficeDocBlock) {
        onDocumentChange(
            document.copy(
                docBlocks = document.docBlocks + block,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        selectedBlockId = block.id
    }

    fun updateActiveExcelSheet(transform: (OfficeSheet) -> OfficeSheet) {
        val next = document.sheets.mapIndexed { i, s -> if (i == activeSheetIdx) transform(s) else s }
        onDocumentChange(document.copy(sheets = next, updatedAtMillis = System.currentTimeMillis()))
    }

    fun updateCurrentSlide(transform: (OfficeSlide) -> OfficeSlide) {
        val next = document.slides.mapIndexed { i, s -> if (i == activeSlideIdx) transform(s) else s }
        onDocumentChange(document.copy(slides = next, updatedAtMillis = System.currentTimeMillis()))
    }

    BackHandler(enabled = true) {
        when {
            isPresentModeOpen -> isPresentModeOpen = false
            activeSheet != OfficeActiveSheet.NONE -> activeSheet = OfficeActiveSheet.NONE
            else -> onClose()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg)
            .imePadding()
            .testTag("office_studio_overlay")
    ) {
        // FULL-BLEED DISTRACTION-FREE CANVAS
        when (document.type) {
            OfficeDocType.WORD_DOCX -> WordDocEditorPane(
                document = document,
                selectedBlockId = selectedBlockId,
                onSelectBlock = { selectedBlockId = it },
                onDocumentChange = onDocumentChange,
                modifier = Modifier.fillMaxSize()
            )
            OfficeDocType.EXCEL_XLSX -> ExcelSheetEditorPane(
                document = document,
                selectedRow = safeRow,
                selectedCol = safeCol,
                showMiniChart = showMiniChart,
                onSelectCell = { r, c ->
                    selectedRow = r
                    selectedCol = c
                },
                onDocumentChange = onDocumentChange,
                modifier = Modifier.fillMaxSize()
            )
            OfficeDocType.SLIDES_PPTX -> SlidesDeckEditorPane(
                document = document,
                onSelectSlide = { idx ->
                    onDocumentChange(document.copy(activeSlideIndex = idx))
                },
                onRequestEditSlide = { idx ->
                    onDocumentChange(document.copy(activeSlideIndex = idx))
                    activeSheet = OfficeActiveSheet.SLIDE_EDIT
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Subtle top status-bar smoke veil (no bar, no icons, pure soft fade)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(canvasBg.copy(alpha = 0.94f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(canvasBg.copy(alpha = 0.92f), canvasBg.copy(alpha = 0f))
                        )
                    )
            )
        }

        // Minimal floating top × button for quick exit
        val topCloseCd = if (ar) "إغلاق المحرر" else "Close editor"
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 7.dp, end = 11.dp)
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClose)
                .semantics { contentDescription = topCloseCd }
                .testTag("office_top_close_button"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .then(
                        if (!isDarkCanvas) {
                            Modifier.shadow(
                                elevation = 3.dp,
                                shape = CircleShape,
                                ambientColor = Color.Black.copy(alpha = 0.05f),
                                spotColor = Color.Black.copy(alpha = 0.09f)
                            )
                        } else Modifier
                    )
                    .clip(CircleShape)
                    .background(if (isDarkCanvas) Color(0xFF1F2127).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.94f))
                    .border(
                        width = 0.7.dp,
                        color = if (isDarkCanvas) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                ThinCloseIcon(
                    tint = if (isDarkCanvas) Color(0xFFF3F4F6) else Color(0xFF1A1C20),
                    modifier = Modifier.size(14.5.dp)
                )
            }
        }

        // Floating bottom pill bar with soft upward fade
        OfficeFloatingBottomBar(
            docType = document.type,
            canvasBg = canvasBg,
            isDarkCanvas = isDarkCanvas,
            isArabic = ar,
            uiFont = uiFont,
            monoFont = fonts.mono,
            isAiBusy = isAiBusy,
            canUndo = canUndo,
            isHeadingActive = targetWordBlock?.type == OfficeBlockType.HEADING_1 ||
                targetWordBlock?.type == OfficeBlockType.HEADING_2,
            isBoldActive = targetWordBlock?.isBold == true,
            isItalicActive = targetWordBlock?.isItalic == true,
            isUnderlineActive = targetWordBlock?.isUnderline == true,
            isFormulaActive = activeRawCell.startsWith("="),
            isChartVisible = showMiniChart,
            canDeleteSlide = document.slides.size > 1,
            onOpenAiEdit = { activeSheet = OfficeActiveSheet.AI_EDIT },
            onOpenFileSheet = { activeSheet = OfficeActiveSheet.FILE_EXPORT },
            onUndo = onUndo,
            onClose = onClose,
            onWordHeadingClick = { activeSheet = OfficeActiveSheet.WORD_FORMAT },
            onWordBoldClick = { mutateTargetWordBlock { it.copy(isBold = !it.isBold) } },
            onWordItalicClick = { mutateTargetWordBlock { it.copy(isItalic = !it.isItalic) } },
            onWordUnderlineClick = { mutateTargetWordBlock { it.copy(isUnderline = !it.isUnderline) } },
            onWordBulletClick = {
                appendWordBlock(
                    OfficeDocBlock(
                        id = UUID.randomUUID().toString(),
                        type = OfficeBlockType.BULLET_LIST,
                        items = if (ar) listOf("نقطة جديدة") else listOf("New item")
                    )
                )
            },
            onSheetFormulaClick = { activeSheet = OfficeActiveSheet.SHEET_FORMULA },
            onSheetAddClick = { activeSheet = OfficeActiveSheet.SHEET_ADD },
            onSheetAutoSumClick = {
                updateActiveExcelSheet { s ->
                    val lastExcelRow = s.rows.size + 1
                    val sumRow = List(s.headers.size) { ci ->
                        if (ci == 0) (if (ar) "الإجمالي" else "Total")
                        else {
                            val f = s.columnFormats.getOrNull(ci) ?: SheetColumnFormat.TEXT
                            val l = OfficeFormulaEngine.columnIndexToLetter(ci)
                            when (f) {
                                SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.NUMBER -> "=SUM(${l}2:${l}$lastExcelRow)"
                                SheetColumnFormat.PERCENT -> "=AVERAGE(${l}2:${l}$lastExcelRow)"
                                else -> ""
                            }
                        }
                    }
                    s.copy(rows = s.rows + listOf(sumRow))
                }
            },
            onSheetToggleChart = { showMiniChart = !showMiniChart },
            onSlideLayoutClick = { activeSheet = OfficeActiveSheet.SLIDE_LAYOUT },
            onSlideAddClick = {
                val nextSlide = OfficeSlide(
                    id = UUID.randomUUID().toString(),
                    layout = OfficeSlideLayout.CONTENT_BULLETS,
                    kicker = String.format(Locale.US, "%02d", document.slides.size + 1),
                    title = if (ar) "شريحة جديدة" else "New Slide",
                    bullets = if (ar) listOf("النقطة الأولى", "النقطة الثانية")
                    else listOf("First key point", "Second key point")
                )
                val next = document.slides.toMutableList().apply {
                    add((activeSlideIdx + 1).coerceAtMost(size), nextSlide)
                }
                onDocumentChange(document.copy(slides = next, activeSlideIndex = (activeSlideIdx + 1).coerceAtMost(next.lastIndex)))
            },
            onSlideEditClick = { activeSheet = OfficeActiveSheet.SLIDE_EDIT },
            onSlidePresentClick = { isPresentModeOpen = true },
            onSlideDuplicateClick = {
                val cur = currentSlide ?: return@OfficeFloatingBottomBar
                val copy = cur.copy(id = UUID.randomUUID().toString())
                val next = document.slides.toMutableList().apply { add(activeSlideIdx + 1, copy) }
                onDocumentChange(document.copy(slides = next, activeSlideIndex = activeSlideIdx + 1))
            },
            onSlideDeleteClick = {
                if (document.slides.size > 1) {
                    val next = document.slides.filterIndexed { i, _ -> i != activeSlideIdx }
                    onDocumentChange(document.copy(slides = next, activeSlideIndex = activeSlideIdx.coerceAtMost(next.lastIndex)))
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // ON-DEMAND MINIMAL BOTTOM SHEETS (triggered solely from the bottom bar)
    if (activeSheet != OfficeActiveSheet.NONE) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeSheet = OfficeActiveSheet.NONE },
            sheetState = sheetState,
            containerColor = tokens.sheetBg,
            contentColor = tokens.inkPrimary,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            when (activeSheet) {
                OfficeActiveSheet.AI_EDIT -> {
                    val quickAiCommands = remember(document.type, ar) {
                        when (document.type) {
                            OfficeDocType.WORD_DOCX -> if (ar) listOf(
                                "+ ملخص تنفيذي" to "أضف ملخص تنفيذي",
                                "+ جدول مقارنة" to "أضف جدول مقارنة",
                                "+ مؤشرات أداء" to "أضف مؤشرات أداء",
                                "+ توصيات" to "أضف المخاطر والتوصيات",
                                "+ توقيع" to "أضف توقيع"
                            ) else listOf(
                                "+ Summary" to "Add executive summary",
                                "+ Table" to "Add comparison table",
                                "+ KPIs" to "Add KPI metrics",
                                "+ Risks" to "Add risks and checklist",
                                "+ Sign-off" to "Add signature block"
                            )
                            OfficeDocType.EXCEL_XLSX -> if (ar) listOf(
                                "Σ صف الإجمالي" to "أضف صف الإجمالي =SUM",
                                "AVG المتوسط" to "أضف صف المتوسط",
                                "+ عمود نمو" to "أضف عمود جديد",
                                "+ ورقة تحليل" to "أضف ورقة تحليل ملخص",
                                "+ صف جديد" to "أضف صف جديد"
                            ) else listOf(
                                "Σ Total Row" to "Add total =SUM row",
                                "AVG Row" to "Add average row",
                                "+ Growth Col" to "Add new column",
                                "+ Analytics Sheet" to "Add summary sheet",
                                "+ New Row" to "Add row"
                            )
                            OfficeDocType.SLIDES_PPTX -> if (ar) listOf(
                                "+ شريحة مؤشرات" to "أضف شريحة مؤشرات أداء",
                                "+ شريحة رسم بياني" to "أضف شريحة رسم بياني",
                                "+ شريحة مقارنة" to "أضف شريحة مقارنة عمودين",
                                "+ شريحة خاتمة" to "أضف شريحة خاتمة"
                            ) else listOf(
                                "+ KPI Slide" to "Add KPI metrics slide",
                                "+ Chart Slide" to "Add chart slide",
                                "+ Compare Slide" to "Add two column comparison slide",
                                "+ Closing Slide" to "Add closing slide"
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 26.dp)
                            .testTag("office_ai_edit_sheet"),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = if (ar) "تعديل بالذكاء الاصطناعي" else "AI Edit",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 18.sp
                            ),
                            color = tokens.inkPrimary
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickAiCommands.forEach { (label, command) ->
                                SoftPremiumPill(
                                    text = label,
                                    fontFamily = uiFont,
                                    fontSize = 12.sp,
                                    horizontalPadding = 12.dp,
                                    verticalPadding = 7.dp,
                                    onClick = {
                                        if (!isAiBusy) {
                                            activeSheet = OfficeActiveSheet.NONE
                                            onRunAiCommand(command)
                                        }
                                    }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(tokens.subtleFill)
                                .border(0.6.dp, tokens.hairline, RoundedCornerShape(22.dp))
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = tokens.inkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (aiPromptText.isEmpty()) {
                                    Text(
                                        text = if (ar) "اطلب أي تعديل أو إضافة..." else "Describe your edit or addition...",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = uiFont,
                                            fontSize = 14.sp,
                                            textDirection = textDir
                                        ),
                                        color = tokens.inkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = aiPromptText,
                                    onValueChange = { aiPromptText = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = uiFont,
                                        fontSize = 14.sp,
                                        color = tokens.inkPrimary,
                                        textDirection = TextDirection.Content
                                    ),
                                    cursorBrush = SolidColor(tokens.primaryBg),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("office_ai_command_input")
                                )
                            }
                            val canSubmit = aiPromptText.isNotBlank() && !isAiBusy
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(if (canSubmit) tokens.primaryBg else tokens.subtleFillStrong)
                                    .clickable(enabled = canSubmit, role = Role.Button) {
                                        val cmd = aiPromptText.trim()
                                        aiPromptText = ""
                                        activeSheet = OfficeActiveSheet.NONE
                                        onRunAiCommand(cmd)
                                    }
                                    .testTag("office_ai_command_send"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = if (ar) "تنفيذ" else "Apply",
                                    tint = if (canSubmit) tokens.primaryInk else tokens.inkMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                OfficeActiveSheet.FILE_EXPORT -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 26.dp)
                            .testTag("office_export_sheet"),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = document.title.ifBlank { if (ar) "الملف والتصدير" else "File & Export" },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 18.sp,
                                    textDirection = textDir
                                ),
                                color = tokens.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${document.primaryFileName} · v${document.version} · ${document.estimatedSizeLabel}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fonts.mono,
                                    fontSize = 11.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = tokens.inkMuted
                            )
                        }

                        // Subtle Theme Swatches
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OfficeThemePreset.entries.forEach { preset ->
                                val selected = document.theme == preset
                                Row(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .background(if (selected) tokens.primaryBg else tokens.subtleFill)
                                        .border(0.6.dp, if (selected) tokens.primaryBg else tokens.hairline, CircleShape)
                                        .clickable(role = Role.Button) {
                                            onDocumentChange(document.copy(theme = preset, updatedAtMillis = System.currentTimeMillis()))
                                        }
                                        .padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(officeHexColor(preset.pageBgHex))
                                            .border(1.4.dp, officeHexColor(preset.accentHex), CircleShape)
                                    )
                                    Text(
                                        text = if (ar) preset.labelAr else preset.labelEn,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = uiFont,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            fontSize = 11.5.sp
                                        ),
                                        color = if (selected) tokens.primaryInk else tokens.inkSecondary
                                    )
                                }
                            }
                        }

                        // Export formats card
                        SoftPremiumCard(
                            cornerRadius = 22.dp,
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            document.availableExportFormats.forEachIndexed { idx, fmt ->
                                val isPrimary = fmt == document.primaryExportFormat
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 62.dp)
                                        .clickable(role = Role.Button) {
                                            activeSheet = OfficeActiveSheet.NONE
                                            onExport(fmt)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                        .testTag("export_format_${fmt.extension}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SoftPremiumIconWell(size = 38.dp, cornerRadius = 11.dp, highlighted = isPrimary) {
                                        Text(
                                            text = fmt.badge,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = fonts.mono,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                textDirection = TextDirection.Ltr
                                            ),
                                            color = if (isPrimary) tokens.primaryInk else tokens.inkPrimary
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = if (ar) fmt.titleAr else fmt.titleEn,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = uiFont,
                                                fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Medium,
                                                fontSize = 14.sp
                                            ),
                                            color = tokens.inkPrimary
                                        )
                                        Text(
                                            text = if (ar) fmt.subtitleAr else fmt.subtitleEn,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont, fontSize = 11.sp),
                                            color = tokens.inkMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Outlined.Download, contentDescription = null, tint = tokens.inkSecondary, modifier = Modifier.size(18.dp))
                                }
                                if (idx < document.availableExportFormats.lastIndex) {
                                    SoftPremiumDivider(insetStart = 64.dp)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SoftPremiumSecondaryButton(
                                onClick = {
                                    activeSheet = OfficeActiveSheet.NONE
                                    onShareMarkdown()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, tint = tokens.secondaryInk, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (ar) "مشاركة" else "Share",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont, fontSize = 13.sp),
                                    color = tokens.secondaryInk
                                )
                            }
                            SoftPremiumSecondaryButton(
                                onClick = {
                                    activeSheet = OfficeActiveSheet.NONE
                                    onClose()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (ar) "إغلاق" else "Close",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont, fontSize = 13.sp),
                                    color = tokens.secondaryInk
                                )
                            }
                        }
                    }
                }

                OfficeActiveSheet.WORD_FORMAT -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 26.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = if (ar) "النمط والإدراج" else "Style & Insert",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 18.sp
                            ),
                            color = tokens.inkPrimary
                        )

                        // Text style conversion pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Triple(OfficeBlockType.HEADING_1, if (ar) "عنوان 1" else "Heading 1", "H1"),
                                Triple(OfficeBlockType.HEADING_2, if (ar) "عنوان 2" else "Heading 2", "H2"),
                                Triple(OfficeBlockType.PARAGRAPH, if (ar) "نص عادي" else "Body", "T")
                            ).forEach { (type, label, _) ->
                                SoftPremiumPill(
                                    text = label,
                                    fontFamily = uiFont,
                                    selected = targetWordBlock?.type == type,
                                    fontSize = 12.5.sp,
                                    horizontalPadding = 14.dp,
                                    verticalPadding = 8.dp,
                                    onClick = {
                                        mutateTargetWordBlock { it.copy(type = type) }
                                        activeSheet = OfficeActiveSheet.NONE
                                    }
                                )
                            }
                        }

                        // Insert new blocks
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val insertItems = listOf(
                                (if (ar) "+ عنوان" else "+ Heading") to {
                                    appendWordBlock(OfficeDocBlock(UUID.randomUUID().toString(), OfficeBlockType.HEADING_1, if (ar) "عنوان جديد" else "New heading"))
                                },
                                (if (ar) "+ فقرة" else "+ Paragraph") to {
                                    appendWordBlock(OfficeDocBlock(UUID.randomUUID().toString(), OfficeBlockType.PARAGRAPH, ""))
                                },
                                (if (ar) "+ نقاط" else "+ List") to {
                                    appendWordBlock(OfficeDocBlock(UUID.randomUUID().toString(), OfficeBlockType.BULLET_LIST, items = if (ar) listOf("النقطة الأولى") else listOf("First item")))
                                },
                                (if (ar) "+ ملاحظة" else "+ Quote") to {
                                    appendWordBlock(OfficeDocBlock(UUID.randomUUID().toString(), OfficeBlockType.CALLOUT, text = if (ar) "ملاحظة مهمة" else "Important note"))
                                },
                                (if (ar) "+ جدول" else "+ Table") to {
                                    appendWordBlock(
                                        OfficeDocBlock(
                                            UUID.randomUUID().toString(),
                                            OfficeBlockType.TABLE,
                                            tableHeaders = if (ar) listOf("البند", "القيمة", "الحالة") else listOf("Item", "Value", "Status"),
                                            tableRows = listOf(
                                                if (ar) listOf("العنصر 1", "100", "مكتمل") else listOf("Row one", "100", "Done")
                                            )
                                        )
                                    )
                                },
                                (if (ar) "+ مؤشرات" else "+ KPIs") to {
                                    appendWordBlock(
                                        OfficeDocBlock(
                                            UUID.randomUUID().toString(),
                                            OfficeBlockType.KPI_ROW,
                                            metrics = listOf(
                                                OfficeMetricItem(if (ar) "المؤشر 1" else "Metric A", "95%", "+4%"),
                                                OfficeMetricItem(if (ar) "المؤشر 2" else "Metric B", "$24K", "+12%")
                                            )
                                        )
                                    )
                                },
                                (if (ar) "+ فاصل" else "+ Divider") to {
                                    appendWordBlock(OfficeDocBlock(UUID.randomUUID().toString(), OfficeBlockType.DIVIDER))
                                },
                                (if (ar) "+ توقيع" else "+ Sign-off") to {
                                    appendWordBlock(OfficeDocBlock(UUID.randomUUID().toString(), OfficeBlockType.SIGNATURE, text = document.author, subtext = document.dateLabel))
                                }
                            )
                            insertItems.forEach { (label, action) ->
                                SoftPremiumPill(
                                    text = label,
                                    fontFamily = uiFont,
                                    fontSize = 12.sp,
                                    horizontalPadding = 12.dp,
                                    verticalPadding = 7.dp,
                                    onClick = {
                                        action()
                                        activeSheet = OfficeActiveSheet.NONE
                                    }
                                )
                            }
                        }

                        if (targetWordBlock != null && document.docBlocks.size > 1) {
                            SoftPremiumSecondaryButton(
                                onClick = {
                                    val removeId = targetWordBlock.id
                                    onDocumentChange(
                                        document.copy(
                                            docBlocks = document.docBlocks.filterNot { it.id == removeId },
                                            updatedAtMillis = System.currentTimeMillis()
                                        )
                                    )
                                    selectedBlockId = null
                                    activeSheet = OfficeActiveSheet.NONE
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (ar) "حذف الفقرة المحددة" else "Delete selected block",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont, fontSize = 13.sp),
                                    color = Color(0xFFDC2626)
                                )
                            }
                        }
                    }
                }

                OfficeActiveSheet.SHEET_FORMULA -> {
                    val sheet = currentExcelSheet
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 26.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (ar) "الخلية $activeCellRef" else "Cell $activeCellRef",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = fonts.mono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            ),
                            color = tokens.inkPrimary
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(tokens.subtleFill)
                                .border(0.6.dp, tokens.hairline, RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "fx",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = fonts.mono, fontWeight = FontWeight.Bold),
                                color = if (activeRawCell.startsWith("=")) Color(0xFF16A34A) else tokens.inkMuted
                            )
                            BasicTextField(
                                value = activeRawCell,
                                onValueChange = { v ->
                                    if (sheet != null && sheet.rows.isNotEmpty()) {
                                        updateActiveExcelSheet { s ->
                                            val cols = s.headers.size.coerceAtLeast(safeCol + 1)
                                            val rows = s.rows.mapIndexed { ri, row ->
                                                if (ri == safeRow) List(cols) { ci -> if (ci == safeCol) v else row.getOrNull(ci).orEmpty() }
                                                else row
                                            }
                                            s.copy(rows = rows)
                                        }
                                    }
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = if (activeRawCell.startsWith("=")) fonts.mono else uiFont,
                                    fontSize = 14.5.sp,
                                    color = tokens.inkPrimary,
                                    textDirection = TextDirection.Content
                                ),
                                cursorBrush = SolidColor(tokens.primaryBg),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (sheet != null) {
                            val colL = OfficeFormulaEngine.columnIndexToLetter(safeCol)
                            val lastR = sheet.rows.size.coerceAtLeast(2)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                listOf("SUM", "AVERAGE", "MAX", "MIN", "COUNT").forEach { fn ->
                                    SoftPremiumPill(
                                        text = "=$fn",
                                        fontFamily = fonts.mono,
                                        fontSize = 11.5.sp,
                                        textDirection = TextDirection.Ltr,
                                        onClick = {
                                            val formula = "=$fn(${colL}2:${colL}$lastR)"
                                            updateActiveExcelSheet { s ->
                                                val cols = s.headers.size.coerceAtLeast(safeCol + 1)
                                                val rows = s.rows.mapIndexed { ri, row ->
                                                    if (ri == safeRow) List(cols) { ci -> if (ci == safeCol) formula else row.getOrNull(ci).orEmpty() }
                                                    else row
                                                }
                                                s.copy(rows = rows)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                OfficeActiveSheet.SHEET_ADD -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 26.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = if (ar) "الصفوف والأوراق" else "Rows & Sheets",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
                            color = tokens.inkPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SoftPremiumPill(
                                text = if (ar) "+ صف" else "+ Row",
                                fontFamily = uiFont,
                                fontSize = 12.5.sp,
                                horizontalPadding = 14.dp,
                                verticalPadding = 8.dp,
                                onClick = {
                                    updateActiveExcelSheet { s ->
                                        val newRow = List(s.headers.size) { ci ->
                                            if (ci == 0) (if (ar) "بند ${s.rows.size + 1}" else "Item ${s.rows.size + 1}") else "0"
                                        }
                                        s.copy(rows = s.rows + listOf(newRow))
                                    }
                                    selectedRow = currentExcelSheet?.rows?.size ?: 0
                                    activeSheet = OfficeActiveSheet.NONE
                                }
                            )
                            SoftPremiumPill(
                                text = if (ar) "+ عمود" else "+ Column",
                                fontFamily = uiFont,
                                fontSize = 12.5.sp,
                                horizontalPadding = 14.dp,
                                verticalPadding = 8.dp,
                                onClick = {
                                    updateActiveExcelSheet { s ->
                                        val nextL = OfficeFormulaEngine.columnIndexToLetter(s.headers.size)
                                        s.copy(
                                            headers = s.headers + (if (ar) "عمود $nextL" else "Col $nextL"),
                                            columnFormats = s.columnFormats + SheetColumnFormat.NUMBER,
                                            rows = s.rows.map { it + "0" }
                                        )
                                    }
                                    activeSheet = OfficeActiveSheet.NONE
                                }
                            )
                            SoftPremiumPill(
                                text = if (ar) "+ ورقة" else "+ Sheet",
                                fontFamily = uiFont,
                                fontSize = 12.5.sp,
                                horizontalPadding = 14.dp,
                                verticalPadding = 8.dp,
                                onClick = {
                                    val newSheet = OfficeSheet(
                                        id = UUID.randomUUID().toString(),
                                        name = if (ar) "ورقة ${document.sheets.size + 1}" else "Sheet ${document.sheets.size + 1}",
                                        headers = if (ar) listOf("البند", "القيمة", "ملاحظات") else listOf("Item", "Amount", "Notes"),
                                        columnFormats = listOf(SheetColumnFormat.TEXT, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.TEXT),
                                        rows = listOf(
                                            listOf(if (ar) "بند 1" else "Entry 1", "500", ""),
                                            listOf(if (ar) "بند 2" else "Entry 2", "750", ""),
                                            listOf(if (ar) "الإجمالي" else "Total", "=SUM(B2:B3)", "")
                                        )
                                    )
                                    onDocumentChange(document.copy(sheets = document.sheets + newSheet, activeSheetIndex = document.sheets.size))
                                    activeSheet = OfficeActiveSheet.NONE
                                }
                            )
                        }

                        if (document.sheets.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                document.sheets.forEachIndexed { idx, sh ->
                                    SoftPremiumPill(
                                        text = sh.name,
                                        fontFamily = uiFont,
                                        selected = idx == activeSheetIdx,
                                        fontSize = 12.sp,
                                        onClick = {
                                            onDocumentChange(document.copy(activeSheetIndex = idx))
                                            activeSheet = OfficeActiveSheet.NONE
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                OfficeActiveSheet.SLIDE_LAYOUT -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 26.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = if (ar) "تخطيط الشريحة ${activeSlideIdx + 1}" else "Slide ${activeSlideIdx + 1} Layout",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
                            color = tokens.inkPrimary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OfficeSlideLayout.entries.forEach { layoutOption ->
                                SoftPremiumPill(
                                    text = if (ar) layoutOption.labelAr else layoutOption.labelEn,
                                    fontFamily = uiFont,
                                    selected = currentSlide?.layout == layoutOption,
                                    fontSize = 12.5.sp,
                                    horizontalPadding = 14.dp,
                                    verticalPadding = 8.dp,
                                    onClick = {
                                        updateCurrentSlide { sl ->
                                            sl.copy(
                                                layout = layoutOption,
                                                metrics = if (layoutOption == OfficeSlideLayout.KPI_METRICS && sl.metrics.isEmpty()) {
                                                    listOf(
                                                        OfficeMetricItem(if (ar) "النمو" else "Growth", "+32%", "QoQ"),
                                                        OfficeMetricItem(if (ar) "الجودة" else "Score", "96%", "Verified"),
                                                        OfficeMetricItem(if (ar) "العائد" else "ROI", "3.1x", "12 mo")
                                                    )
                                                } else sl.metrics,
                                                chartBars = if (layoutOption == OfficeSlideLayout.CHART_BARS && sl.chartBars.isEmpty()) {
                                                    listOf(
                                                        OfficeChartBar("Q1", 80.0, "$80K"),
                                                        OfficeChartBar("Q2", 112.0, "$112K"),
                                                        OfficeChartBar("Q3", 148.0, "$148K")
                                                    )
                                                } else sl.chartBars,
                                                leftColumnTitle = if (layoutOption == OfficeSlideLayout.TWO_COLUMN && sl.leftColumnTitle.isBlank()) {
                                                    if (ar) "العمود الأول" else "Column A"
                                                } else sl.leftColumnTitle,
                                                leftColumnItems = if (layoutOption == OfficeSlideLayout.TWO_COLUMN && sl.leftColumnItems.isEmpty()) {
                                                    sl.bullets.take(3).ifEmpty { listOf(if (ar) "نقطة أولى" else "Point A1") }
                                                } else sl.leftColumnItems,
                                                rightColumnTitle = if (layoutOption == OfficeSlideLayout.TWO_COLUMN && sl.rightColumnTitle.isBlank()) {
                                                    if (ar) "العمود الثاني" else "Column B"
                                                } else sl.rightColumnTitle,
                                                rightColumnItems = if (layoutOption == OfficeSlideLayout.TWO_COLUMN && sl.rightColumnItems.isEmpty()) {
                                                    listOf(if (ar) "نقطة مقابلة" else "Point B1")
                                                } else sl.rightColumnItems,
                                                bullets = if ((layoutOption == OfficeSlideLayout.CONTENT_BULLETS || layoutOption == OfficeSlideLayout.AGENDA) && sl.bullets.isEmpty()) {
                                                    listOf(if (ar) "النقطة الرئيسية الأولى" else "First key takeaway")
                                                } else sl.bullets
                                            )
                                        }
                                        activeSheet = OfficeActiveSheet.NONE
                                    }
                                )
                            }
                        }
                    }
                }

                OfficeActiveSheet.SLIDE_EDIT -> {
                    val slide = currentSlide
                    if (slide != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(horizontal = 20.dp)
                                .padding(bottom = 26.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (ar) "الشريحة ${activeSlideIdx + 1} من ${document.slides.size}" else "Slide ${activeSlideIdx + 1} of ${document.slides.size}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
                                color = tokens.inkPrimary
                            )
                            SlideInspectorField(
                                label = if (ar) "العنوان" else "Title",
                                value = slide.title,
                                onValueChange = { v -> updateCurrentSlide { it.copy(title = v) } },
                                fontFamily = uiFont,
                                isArabic = ar
                            )
                            SlideInspectorField(
                                label = if (ar) "الوصف" else "Subtitle",
                                value = slide.subtitle,
                                onValueChange = { v -> updateCurrentSlide { it.copy(subtitle = v) } },
                                fontFamily = uiFont,
                                isArabic = ar
                            )
                            if (slide.layout == OfficeSlideLayout.CONTENT_BULLETS || slide.layout == OfficeSlideLayout.AGENDA) {
                                SlideInspectorField(
                                    label = if (ar) "النقاط (سطر لكل نقطة)" else "Bullets (one per line)",
                                    value = slide.bullets.joinToString("\n"),
                                    onValueChange = { v ->
                                        val lines = v.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                        updateCurrentSlide { it.copy(bullets = lines) }
                                    },
                                    fontFamily = uiFont,
                                    isArabic = ar,
                                    singleLine = false
                                )
                            }
                            SlideInspectorField(
                                label = if (ar) "ملاحظات المتحدث" else "Speaker notes",
                                value = slide.speakerNotes,
                                onValueChange = { v -> updateCurrentSlide { it.copy(speakerNotes = v) } },
                                fontFamily = uiFont,
                                isArabic = ar,
                                singleLine = false
                            )
                        }
                    }
                }

                OfficeActiveSheet.NONE -> Unit
            }
        }
    }

    if (isPresentModeOpen && document.type == OfficeDocType.SLIDES_PPTX) {
        OfficeSlidePresentDialog(
            document = document,
            onDismiss = { isPresentModeOpen = false }
        )
    }
}
