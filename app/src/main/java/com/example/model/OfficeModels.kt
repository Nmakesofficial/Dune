package com.example.model

import androidx.compose.runtime.Immutable

/**
 * Supported native document studio formats inside Dune Office Studio.
 */
enum class OfficeDocType(
    val primaryExtension: String,
    val badge: String,
    val mimeType: String,
    val labelEn: String,
    val labelAr: String,
    val suiteHintEn: String,
    val suiteHintAr: String
) {
    WORD_DOCX(
        primaryExtension = "docx",
        badge = "DOCX",
        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        labelEn = "Word / Docs",
        labelAr = "مستند Word / Docs",
        suiteHintEn = "Compatible with Microsoft Word & Google Docs",
        suiteHintAr = "متوافق مع Microsoft Word و Google Docs"
    ),
    EXCEL_XLSX(
        primaryExtension = "xlsx",
        badge = "XLSX",
        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        labelEn = "Excel / Sheets",
        labelAr = "جدول Excel / Sheets",
        suiteHintEn = "Compatible with Microsoft Excel & Google Sheets",
        suiteHintAr = "متوافق مع Microsoft Excel و Google Sheets"
    ),
    SLIDES_PPTX(
        primaryExtension = "pptx",
        badge = "PPTX",
        mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        labelEn = "PowerPoint / Slides",
        labelAr = "عرض PowerPoint / Slides",
        suiteHintEn = "Compatible with PowerPoint, Google Slides & Keynote",
        suiteHintAr = "متوافق مع PowerPoint و Google Slides و Keynote"
    )
}

/**
 * Export formats supported natively via zero-permission Android SAF CreateDocument.
 */
enum class OfficeExportFormat(
    val extension: String,
    val badge: String,
    val mimeType: String,
    val titleEn: String,
    val titleAr: String,
    val subtitleEn: String,
    val subtitleAr: String
) {
    DOCX(
        extension = "docx",
        badge = "DOCX",
        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        titleEn = "Microsoft Word (.docx)",
        titleAr = "ملف وورد (.docx)",
        subtitleEn = "Native styled document for Word & Google Docs",
        subtitleAr = "مستند منسق أصلي يعمل في Word و Google Docs"
    ),
    XLSX(
        extension = "xlsx",
        badge = "XLSX",
        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        titleEn = "Microsoft Excel (.xlsx)",
        titleAr = "ملف إكسل (.xlsx)",
        subtitleEn = "Multi-sheet workbook with live formulas & styling",
        subtitleAr = "مصنف متعدد الصفحات مع معادلات حية وتنسيق"
    ),
    PPTX(
        extension = "pptx",
        badge = "PPTX",
        mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        titleEn = "PowerPoint Deck (.pptx)",
        titleAr = "عرض باوربوينت (.pptx)",
        subtitleEn = "16:9 widescreen editable presentation & notes",
        subtitleAr = "عرض تقديمي 16:9 قابل للتعديل مع ملاحظات المتحدث"
    ),
    PDF(
        extension = "pdf",
        badge = "PDF",
        mimeType = "application/pdf",
        titleEn = "Print-Ready PDF (.pdf)",
        titleAr = "ملف PDF جاهز للطباعة",
        subtitleEn = "High-clarity vector pages ready to share or print",
        subtitleAr = "صفحات متجهية عالية الدقة للمشاركة والطباعة"
    ),
    CSV(
        extension = "csv",
        badge = "CSV",
        mimeType = "text/csv",
        titleEn = "Spreadsheet CSV (.csv)",
        titleAr = "جدول بيانات (.csv)",
        subtitleEn = "UTF-8 table compatible with any data tool",
        subtitleAr = "جدول بترميز UTF-8 متوافق مع جميع الأنظمة"
    ),
    MARKDOWN(
        extension = "md",
        badge = "MD",
        mimeType = "text/markdown",
        titleEn = "Markdown / Notion (.md)",
        titleAr = "ملف Markdown / Notion",
        subtitleEn = "Clean plain-text markup for Notion & GitHub",
        subtitleAr = "نص منسق نظيف لـ Notion و GitHub"
    )
}

/**
 * Curated minimal, high-craft document & slide visual palettes.
 * Stored as hex strings (without `#`) so the exact same colors render inside Compose,
 * OOXML (.docx/.xlsx/.pptx), and Android PdfDocument (.pdf).
 */
enum class OfficeThemePreset(
    val labelEn: String,
    val labelAr: String,
    val pageBgHex: String,
    val surfaceHex: String,
    val primaryInkHex: String,
    val secondaryInkHex: String,
    val accentHex: String,
    val accentSoftHex: String,
    val borderHex: String,
    val isDarkCanvas: Boolean
) {
    EDITORIAL_LIGHT(
        labelEn = "Alabaster",
        labelAr = "أبيض تحريري",
        pageBgHex = "FFFFFF",
        surfaceHex = "F5F5F7",
        primaryInkHex = "111113",
        secondaryInkHex = "55555C",
        accentHex = "18181B",
        accentSoftHex = "ECECEF",
        borderHex = "E2E2E7",
        isDarkCanvas = false
    ),
    WARM_PAPER(
        labelEn = "Warm Sand",
        labelAr = "ورق دافئ",
        pageBgHex = "FAF7F2",
        surfaceHex = "F1EBE1",
        primaryInkHex = "1E1B18",
        secondaryInkHex = "5E564D",
        accentHex = "6E4E2E",
        accentSoftHex = "EDE3D5",
        borderHex = "E2D8C8",
        isDarkCanvas = false
    ),
    EXECUTIVE_SLATE(
        labelEn = "Slate Navy",
        labelAr = "أزرق تنفيذي",
        pageBgHex = "FFFFFF",
        surfaceHex = "F1F4F8",
        primaryInkHex = "0F172A",
        secondaryInkHex = "475569",
        accentHex = "1E3A5F",
        accentSoftHex = "E5ECF4",
        borderHex = "D8E0EA",
        isDarkCanvas = false
    ),
    OBSIDIAN_NOIR(
        labelEn = "Obsidian",
        labelAr = "أسود فاخر",
        pageBgHex = "111113",
        surfaceHex = "1C1C20",
        primaryInkHex = "F5F5F7",
        secondaryInkHex = "A5A5AE",
        accentHex = "E4D6BF",
        accentSoftHex = "27272C",
        borderHex = "2F2F35",
        isDarkCanvas = true
    )
}

enum class OfficeBlockType {
    HEADING_1,
    HEADING_2,
    PARAGRAPH,
    BULLET_LIST,
    CALLOUT,
    KPI_ROW,
    TABLE,
    DIVIDER,
    SIGNATURE
}

@Immutable
data class OfficeMetricItem(
    val label: String,
    val value: String,
    val delta: String = ""
)

@Immutable
data class OfficeChartBar(
    val label: String,
    val value: Double,
    val displayValue: String
)

/**
 * Rich structured block used by the Word / Docs studio and OOXML `.docx` exporter.
 */
@Immutable
data class OfficeDocBlock(
    val id: String,
    val type: OfficeBlockType,
    val text: String = "",
    val subtext: String = "",
    val items: List<String> = emptyList(),
    val tableHeaders: List<String> = emptyList(),
    val tableRows: List<List<String>> = emptyList(),
    val metrics: List<OfficeMetricItem> = emptyList(),
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val alignCenter: Boolean = false
)

/**
 * Number display formatting hints for spreadsheet columns / cells.
 */
enum class SheetColumnFormat {
    TEXT,
    NUMBER,
    CURRENCY_USD,
    PERCENT
}

/**
 * Single worksheet inside an Excel / Sheets workbook.
 * `rows` holds row-major raw cell strings; strings starting with `=` are evaluated as real formulas.
 */
@Immutable
data class OfficeSheet(
    val id: String,
    val name: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val columnFormats: List<SheetColumnFormat> = emptyList(),
    val summaryNote: String = ""
)

enum class OfficeSlideLayout(
    val labelEn: String,
    val labelAr: String
) {
    TITLE_COVER("Cover", "غلاف"),
    AGENDA("Agenda", "فهرس"),
    CONTENT_BULLETS("Bullets", "نقاط"),
    TWO_COLUMN("Split", "عمودين"),
    KPI_METRICS("Metrics", "مؤشرات"),
    CHART_BARS("Chart", "رسم بياني"),
    QUOTE_CLOSING("Closing", "خاتمة")
}

/**
 * Single 16:9 widescreen slide inside a PowerPoint / Slides deck.
 */
@Immutable
data class OfficeSlide(
    val id: String,
    val layout: OfficeSlideLayout,
    val kicker: String = "",
    val title: String,
    val subtitle: String = "",
    val bullets: List<String> = emptyList(),
    val leftColumnTitle: String = "",
    val leftColumnItems: List<String> = emptyList(),
    val rightColumnTitle: String = "",
    val rightColumnItems: List<String> = emptyList(),
    val metrics: List<OfficeMetricItem> = emptyList(),
    val chartBars: List<OfficeChartBar> = emptyList(),
    val speakerNotes: String = ""
)

/**
 * Unified professional Office workspace document manipulated live by both the AI and the user.
 */
@Immutable
data class OfficeWorkspaceDocument(
    val id: String,
    val type: OfficeDocType,
    val title: String,
    val subtitle: String = "",
    val fileNameSlug: String,
    val author: String = "Dune Studio",
    val dateLabel: String = "",
    val categoryTag: String = "",
    val summary: String = "",
    val theme: OfficeThemePreset = OfficeThemePreset.EDITORIAL_LIGHT,
    val isArabic: Boolean = false,
    val buildSteps: List<String> = emptyList(),
    val aiActivityLog: List<String> = emptyList(),
    val version: Int = 1,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    // Word / Docs payload
    val docBlocks: List<OfficeDocBlock> = emptyList(),
    // Excel / Sheets payload
    val sheets: List<OfficeSheet> = emptyList(),
    val activeSheetIndex: Int = 0,
    // PowerPoint / Slides payload
    val slides: List<OfficeSlide> = emptyList(),
    val activeSlideIndex: Int = 0
) {
    val primaryFileName: String
        get() = "${fileNameSlug.ifBlank { "dune_document" }}.${type.primaryExtension}"

    val primaryExportFormat: OfficeExportFormat
        get() = when (type) {
            OfficeDocType.WORD_DOCX -> OfficeExportFormat.DOCX
            OfficeDocType.EXCEL_XLSX -> OfficeExportFormat.XLSX
            OfficeDocType.SLIDES_PPTX -> OfficeExportFormat.PPTX
        }

    val availableExportFormats: List<OfficeExportFormat>
        get() = when (type) {
            OfficeDocType.WORD_DOCX -> listOf(
                OfficeExportFormat.DOCX,
                OfficeExportFormat.PDF,
                OfficeExportFormat.MARKDOWN
            )
            OfficeDocType.EXCEL_XLSX -> listOf(
                OfficeExportFormat.XLSX,
                OfficeExportFormat.PDF,
                OfficeExportFormat.CSV
            )
            OfficeDocType.SLIDES_PPTX -> listOf(
                OfficeExportFormat.PPTX,
                OfficeExportFormat.PDF,
                OfficeExportFormat.MARKDOWN
            )
        }

    val wordCount: Int
        get() = when (type) {
            OfficeDocType.WORD_DOCX -> {
                val all = buildString {
                    append(title).append(' ').append(subtitle).append(' ')
                    docBlocks.forEach { b ->
                        append(b.text).append(' ').append(b.subtext).append(' ')
                        b.items.forEach { append(it).append(' ') }
                        b.tableHeaders.forEach { append(it).append(' ') }
                        b.tableRows.forEach { row -> row.forEach { append(it).append(' ') } }
                        b.metrics.forEach { append(it.label).append(' ').append(it.value).append(' ') }
                    }
                }
                Regex("\\S+").findAll(all).count()
            }
            OfficeDocType.EXCEL_XLSX -> sheets.sumOf { s -> s.rows.sumOf { it.size } }
            OfficeDocType.SLIDES_PPTX -> {
                val all = buildString {
                    slides.forEach { s ->
                        append(s.title).append(' ').append(s.subtitle).append(' ')
                        s.bullets.forEach { append(it).append(' ') }
                        s.leftColumnItems.forEach { append(it).append(' ') }
                        s.rightColumnItems.forEach { append(it).append(' ') }
                    }
                }
                Regex("\\S+").findAll(all).count()
            }
        }

    val estimatedSizeLabel: String
        get() {
            val baseKb = when (type) {
                OfficeDocType.WORD_DOCX -> 14 + (docBlocks.size * 2) + (wordCount / 75)
                OfficeDocType.EXCEL_XLSX -> 12 + (sheets.size * 4) + (sheets.sumOf { it.rows.size } / 2)
                OfficeDocType.SLIDES_PPTX -> 28 + (slides.size * 7)
            }
            return "$baseKb KB"
        }

    fun fileNameFor(format: OfficeExportFormat): String =
        "${fileNameSlug.ifBlank { "dune_document" }}.${format.extension}"

    fun activeSheet(): OfficeSheet? =
        sheets.getOrNull(activeSheetIndex.coerceIn(0, (sheets.size - 1).coerceAtLeast(0)))

    fun activeSlide(): OfficeSlide? =
        slides.getOrNull(activeSlideIndex.coerceIn(0, (slides.size - 1).coerceAtLeast(0)))
}

/**
 * Curated starter template descriptor displayed in the Dune Office Studio Hub.
 */
@Immutable
data class OfficeTemplatePreset(
    val id: String,
    val type: OfficeDocType,
    val titleEn: String,
    val titleAr: String,
    val subtitleEn: String,
    val subtitleAr: String,
    val badge: String,
    val promptEn: String,
    val promptAr: String
)
