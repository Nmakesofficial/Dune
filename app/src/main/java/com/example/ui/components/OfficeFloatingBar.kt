package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.OfficeDocType

private val MidnightPillTop = Color(0xFF1D324E)
private val MidnightPillBottom = Color(0xFF0E1D31)
private val MidnightInk = Color(0xFF0F1E33)
private val LightPillInk = Color(0xFF1A1C20)
private val DarkPillSurface = Color(0xFF1F2127)
private val DarkPillInk = Color(0xFFF3F4F6)

/**
 * Resolves the soft editorial canvas color so pure-white floating pill buttons
 * separate subtly on light pages while preserving dark/warm theme presets.
 */
internal fun officeCanvasBackground(pageBgHex: String, isDarkCanvas: Boolean): Color {
    if (isDarkCanvas) return officeHexColor(pageBgHex)
    return when (pageBgHex.uppercase()) {
        "FFFFFF" -> Color(0xFFF7F8FA)
        else -> officeHexColor(pageBgHex)
    }
}

/**
 * Full-width soft bottom fade ("smoke" veil) with the single floating pill bar
 * shared across Docs, Sheets, and Slides.
 */
@Composable
internal fun OfficeFloatingBottomBar(
    docType: OfficeDocType,
    canvasBg: Color,
    isDarkCanvas: Boolean,
    isArabic: Boolean,
    uiFont: FontFamily,
    monoFont: FontFamily,
    isAiBusy: Boolean,
    canUndo: Boolean,
    // Word formatting states
    isHeadingActive: Boolean,
    isBoldActive: Boolean,
    isItalicActive: Boolean,
    isUnderlineActive: Boolean,
    // Excel states
    isFormulaActive: Boolean,
    isChartVisible: Boolean,
    // Slides states
    canDeleteSlide: Boolean,
    // Callbacks
    onOpenAiEdit: () -> Unit,
    onOpenFileSheet: () -> Unit,
    onUndo: () -> Unit,
    onClose: () -> Unit,
    // Word actions
    onWordHeadingClick: () -> Unit,
    onWordBoldClick: () -> Unit,
    onWordItalicClick: () -> Unit,
    onWordUnderlineClick: () -> Unit,
    onWordBulletClick: () -> Unit,
    // Excel actions
    onSheetFormulaClick: () -> Unit,
    onSheetAddClick: () -> Unit,
    onSheetAutoSumClick: () -> Unit,
    onSheetToggleChart: () -> Unit,
    // Slides actions
    onSlideLayoutClick: () -> Unit,
    onSlideAddClick: () -> Unit,
    onSlideEditClick: () -> Unit,
    onSlidePresentClick: () -> Unit,
    onSlideDuplicateClick: () -> Unit,
    onSlideDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fadeBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to canvasBg.copy(alpha = 0f),
            0.30f to canvasBg.copy(alpha = 0.56f),
            0.58f to canvasBg.copy(alpha = 0.90f),
            0.78f to canvasBg.copy(alpha = 0.98f),
            1.00f to canvasBg
        )
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(fadeBrush)
            .navigationBarsPadding()
            .padding(top = 56.dp, bottom = 14.dp)
            .testTag("office_floating_bottom_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Primary AI Edit pill (matches deep midnight navy pill from reference)
            AiEditPrimaryPill(
                label = if (isArabic) "تعديل AI" else "AI Edit",
                fontFamily = uiFont,
                isDarkCanvas = isDarkCanvas,
                isBusy = isAiBusy,
                onClick = onOpenAiEdit
            )

            when (docType) {
                OfficeDocType.WORD_DOCX -> {
                    FloatingSquirclePill(
                        selected = isHeadingActive,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "العنوان وإدراج عنصر" else "Heading and insert",
                        tag = "office_pill_heading",
                        onClick = onWordHeadingClick
                    ) { tint ->
                        SerifHeadingHGlyph(tint = tint, modifier = Modifier.size(18.dp))
                    }

                    FloatingSquirclePill(
                        selected = false,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "الملف والتصدير" else "File and export",
                        tag = "office_export_button",
                        onClick = onOpenFileSheet
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.AttachFile,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(42f)
                        )
                    }

                    FloatingSquirclePill(
                        selected = isBoldActive,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "عريض" else "Bold",
                        tag = "office_pill_bold",
                        onClick = onWordBoldClick
                    ) { tint ->
                        Text(
                            text = "B",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 18.sp
                            ),
                            color = tint
                        )
                    }

                    FloatingSquirclePill(
                        selected = isItalicActive,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "مائل" else "Italic",
                        tag = "office_pill_italic",
                        onClick = onWordItalicClick
                    ) { tint ->
                        SerifItalicIGlyph(tint = tint, modifier = Modifier.size(18.dp))
                    }

                    FloatingSquirclePill(
                        selected = isUnderlineActive,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "تسطير" else "Underline",
                        tag = "office_pill_underline",
                        onClick = onWordUnderlineClick
                    ) { tint ->
                        UnderlineUGlyph(tint = tint, modifier = Modifier.size(18.dp))
                    }

                    // Scrolled trailing controls (off-viewport on initial phone frame)
                    FloatingSquirclePill(
                        selected = false,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "قائمة نقطية" else "Bullet list",
                        tag = "office_pill_bullets",
                        onClick = onWordBulletClick
                    ) { tint ->
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                OfficeDocType.EXCEL_XLSX -> {
                    FloatingSquirclePill(
                        selected = isFormulaActive,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "تحرير المعادلة" else "Edit formula",
                        tag = "office_pill_fx",
                        onClick = onSheetFormulaClick
                    ) { tint ->
                        Text(
                            text = "fx",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = monoFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp
                            ),
                            color = tint
                        )
                    }

                    FloatingSquirclePill(
                        selected = false,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "الملف والتصدير" else "File and export",
                        tag = "office_export_button",
                        onClick = onOpenFileSheet
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.AttachFile,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(42f)
                        )
                    }

                    FloatingSquirclePill(
                        selected = false,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "إضافة صف أو عمود أو ورقة" else "Add row, column, or sheet",
                        tag = "office_pill_sheet_add",
                        onClick = onSheetAddClick
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    FloatingSquirclePill(
                        selected = false,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "جمع تلقائي" else "AutoSum",
                        tag = "office_pill_autosum",
                        onClick = onSheetAutoSumClick
                    ) { tint ->
                        Text(
                            text = "Σ",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Medium,
                                fontSize = 18.sp
                            ),
                            color = tint
                        )
                    }

                    FloatingSquirclePill(
                        selected = isChartVisible,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "رسم بياني" else "Toggle chart",
                        tag = "office_pill_chart",
                        onClick = onSheetToggleChart
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.BarChart,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                OfficeDocType.SLIDES_PPTX -> {
                    FloatingSquirclePill(
                        selected = false,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "تخطيط الشريحة" else "Slide layout",
                        tag = "office_pill_slide_layout",
                        onClick = onSlideLayoutClick
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.GridView,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    FloatingSquirclePill(
                        selected = false,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "الملف والتصدير" else "File and export",
                        tag = "office_export_button",
                        onClick = onOpenFileSheet
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.AttachFile,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(42f)
                        )
                    }

                    FloatingSquirclePill(
                        selected = false,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "شريحة جديدة" else "Add slide",
                        tag = "office_pill_slide_add",
                        onClick = onSlideAddClick
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    FloatingSquirclePill(
                        selected = false,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "تحرير الشريحة" else "Edit slide",
                        tag = "office_pill_slide_edit",
                        onClick = onSlideEditClick
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    FloatingSquirclePill(
                        selected = false,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "عرض الشرائح" else "Present slides",
                        tag = "office_pill_slide_present",
                        onClick = onSlidePresentClick
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    // Scrolled trailing slide controls
                    FloatingSquirclePill(
                        selected = false,
                        isDarkCanvas = isDarkCanvas,
                        contentDesc = if (isArabic) "تكرار الشريحة" else "Duplicate slide",
                        tag = "office_pill_slide_duplicate",
                        onClick = onSlideDuplicateClick
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    if (canDeleteSlide) {
                        FloatingSquirclePill(
                            selected = false,
                            isDarkCanvas = isDarkCanvas,
                            contentDesc = if (isArabic) "حذف الشريحة" else "Delete slide",
                            tag = "office_pill_slide_delete",
                            onClick = onSlideDeleteClick
                        ) { _ ->
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Shared scrolled trailing actions: Undo, Export, Close
            FloatingSquirclePill(
                selected = false,
                enabled = canUndo,
                isDarkCanvas = isDarkCanvas,
                contentDesc = if (isArabic) "تراجع" else "Undo",
                tag = "office_undo_button",
                onClick = onUndo
            ) { tint ->
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
            }

            FloatingSquirclePill(
                selected = false,
                isDarkCanvas = isDarkCanvas,
                contentDesc = if (isArabic) "تصدير" else "Export",
                tag = "office_pill_export_shortcut",
                onClick = onOpenFileSheet
            ) { tint ->
                Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
            }

            FloatingSquirclePill(
                selected = false,
                isDarkCanvas = isDarkCanvas,
                contentDesc = if (isArabic) "إغلاق" else "Close",
                tag = "office_close_button",
                onClick = onClose
            ) { tint ->
                ThinCloseIcon(tint = tint, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun AiEditPrimaryPill(
    label: String,
    fontFamily: FontFamily,
    isDarkCanvas: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(17.dp)
    val bgBrush = if (isDarkCanvas) {
        Brush.verticalGradient(listOf(Color(0xFFF6F7FB), Color(0xFFE4E8F0)))
    } else {
        Brush.verticalGradient(listOf(MidnightPillTop, MidnightPillBottom))
    }
    val rimBrush = if (isDarkCanvas) {
        Brush.verticalGradient(listOf(Color.White, Color.Black.copy(alpha = 0.08f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.06f)))
    }
    val ink = if (isDarkCanvas) MidnightInk else Color.White

    Row(
        modifier = Modifier
            .height(48.dp)
            .minimumInteractiveComponentSize()
            .then(
                if (!isDarkCanvas) {
                    Modifier.shadow(
                        elevation = 8.dp,
                        shape = shape,
                        ambientColor = MidnightPillBottom.copy(alpha = 0.22f),
                        spotColor = MidnightPillBottom.copy(alpha = 0.30f)
                    )
                } else Modifier
            )
            .clip(shape)
            .background(bgBrush)
            .border(width = 1.dp, brush = rimBrush, shape = shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(PaddingValues(horizontal = 13.dp))
            .testTag("office_ai_edit_pill"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                color = ink,
                strokeWidth = 1.8.dp,
                modifier = Modifier.size(15.dp)
            )
        } else {
            SparklePencilGlyph(tint = ink, modifier = Modifier.size(18.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                letterSpacing = (-0.1).sp
            ),
            color = ink,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun FloatingSquirclePill(
    selected: Boolean,
    isDarkCanvas: Boolean,
    contentDesc: String,
    tag: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable (Color) -> Unit
) {
    val shape = RoundedCornerShape(15.dp)
    val targetBg = when {
        selected && isDarkCanvas -> Color(0xFFF2F4F8)
        selected && !isDarkCanvas -> MidnightPillBottom
        isDarkCanvas -> DarkPillSurface
        else -> Color.White
    }
    val targetInk = when {
        selected && isDarkCanvas -> MidnightInk
        selected && !isDarkCanvas -> Color.White
        isDarkCanvas -> DarkPillInk
        else -> LightPillInk
    }
    val bg by animateColorAsState(targetBg, tween(150), label = "pill_bg")
    val ink by animateColorAsState(targetInk, tween(150), label = "pill_ink")
    val borderCol = when {
        selected -> Color.Transparent
        isDarkCanvas -> Color.White.copy(alpha = 0.11f)
        else -> Color.Black.copy(alpha = 0.055f)
    }

    Box(
        modifier = Modifier
            .width(46.dp)
            .height(48.dp)
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else 0.36f)
            .then(
                if (!isDarkCanvas) {
                    Modifier.shadow(
                        elevation = if (selected) 5.dp else 3.5.dp,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = 0.05f),
                        spotColor = Color.Black.copy(alpha = 0.09f)
                    )
                } else Modifier
            )
            .clip(shape)
            .background(bg)
            .border(width = 0.75.dp, color = borderCol, shape = shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = contentDesc }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        content(ink)
    }
}

/**
 * Custom tilted pencil with two 4-point sparkles matching the reference AI Edit button.
 */
@Composable
private fun SparklePencilGlyph(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val sw = 1.75f * sx
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Tilted pencil body (bottom-left tip to upper-right)
        val body = Path().apply {
            moveTo(4.0f * sx, 20.0f * sy)
            lineTo(5.6f * sx, 14.7f * sy)
            lineTo(15.2f * sx, 5.1f * sy)
            lineTo(18.9f * sx, 8.8f * sy)
            lineTo(9.3f * sx, 18.4f * sy)
            close()
        }
        drawPath(body, color = tint, style = stroke)

        // Upper-right small 4-point sparkle
        val starTop = Path().apply {
            moveTo(19.0f * sx, 2.2f * sy)
            quadraticTo(19.0f * sx, 4.4f * sy, 21.2f * sx, 4.4f * sy)
            quadraticTo(19.0f * sx, 4.4f * sy, 19.0f * sx, 6.6f * sy)
            quadraticTo(19.0f * sx, 4.4f * sy, 16.8f * sx, 4.4f * sy)
            quadraticTo(19.0f * sx, 4.4f * sy, 19.0f * sx, 2.2f * sy)
            close()
        }
        drawPath(starTop, color = tint)

        // Small lower sparkle star near tip
        val starLow = Path().apply {
            moveTo(14.5f * sx, 17.5f * sy)
            quadraticTo(14.5f * sx, 19.1f * sy, 16.1f * sx, 19.1f * sy)
            quadraticTo(14.5f * sx, 19.1f * sy, 14.5f * sx, 20.7f * sy)
            quadraticTo(14.5f * sx, 19.1f * sy, 12.9f * sx, 19.1f * sy)
            quadraticTo(14.5f * sx, 19.1f * sy, 14.5f * sx, 17.5f * sy)
            close()
        }
        drawPath(starLow, color = tint)
    }
}

/**
 * Crisp serif-accented `H` glyph matching the reference heading button.
 */
@Composable
private fun SerifHeadingHGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val sw = 1.9f * sx
        // Stems
        drawLine(tint, Offset(6.6f * sx, 4.8f * sy), Offset(6.6f * sx, 19.2f * sy), sw, StrokeCap.Round)
        drawLine(tint, Offset(17.4f * sx, 4.8f * sy), Offset(17.4f * sx, 19.2f * sy), sw, StrokeCap.Round)
        // Crossbar
        drawLine(tint, Offset(6.6f * sx, 12.0f * sy), Offset(17.4f * sx, 12.0f * sy), sw, StrokeCap.Round)
        // Subtle serifs
        drawLine(tint, Offset(4.8f * sx, 4.8f * sy), Offset(8.4f * sx, 4.8f * sy), 1.5f * sx, StrokeCap.Round)
        drawLine(tint, Offset(15.6f * sx, 4.8f * sy), Offset(19.2f * sx, 4.8f * sy), 1.5f * sx, StrokeCap.Round)
        drawLine(tint, Offset(4.8f * sx, 19.2f * sy), Offset(8.4f * sx, 19.2f * sy), 1.5f * sx, StrokeCap.Round)
        drawLine(tint, Offset(15.6f * sx, 19.2f * sy), Offset(19.2f * sx, 19.2f * sy), 1.5f * sx, StrokeCap.Round)
    }
}

/**
 * Crisp slanted italic `I` glyph matching the reference button.
 */
@Composable
private fun SerifItalicIGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val sw = 1.9f * sx
        drawLine(tint, Offset(10.0f * sx, 4.8f * sy), Offset(16.6f * sx, 4.8f * sy), sw, StrokeCap.Round)
        drawLine(tint, Offset(7.4f * sx, 19.2f * sy), Offset(14.0f * sx, 19.2f * sy), sw, StrokeCap.Round)
        drawLine(tint, Offset(13.3f * sx, 4.8f * sy), Offset(10.7f * sx, 19.2f * sy), sw, StrokeCap.Round)
    }
}

/**
 * Crisp underlined `U` glyph matching the reference button.
 */
@Composable
private fun UnderlineUGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val sw = 1.9f * sx
        val uPath = Path().apply {
            moveTo(6.8f * sx, 4.5f * sy)
            lineTo(6.8f * sx, 11.4f * sy)
            cubicTo(6.8f * sx, 14.8f * sy, 9.1f * sx, 16.6f * sy, 12.0f * sx, 16.6f * sy)
            cubicTo(14.9f * sx, 16.6f * sy, 17.2f * sx, 14.8f * sy, 17.2f * sx, 11.4f * sy)
            lineTo(17.2f * sx, 4.5f * sy)
        }
        drawPath(uPath, color = tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(tint, Offset(5.6f * sx, 20.0f * sy), Offset(18.4f * sx, 20.0f * sy), sw, StrokeCap.Round)
    }
}
