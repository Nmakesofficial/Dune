package com.example.data

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.model.OfficeBlockType
import com.example.model.OfficeDocBlock
import com.example.model.OfficeDocType
import com.example.model.OfficeExportFormat
import com.example.model.OfficeSheet
import com.example.model.OfficeSlide
import com.example.model.OfficeSlideLayout
import com.example.model.OfficeWorkspaceDocument
import com.example.model.SheetColumnFormat
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Native zero-dependency Office document exporter that writes genuine, spec-compliant:
 * - `.docx` (Word / Google Docs OOXML archive with styled headings, tables, callouts, KPI cards & RTL Arabic support)
 * - `.xlsx` (Excel / Google Sheets OOXML archive with multiple sheets, styled headers, borders, live `<f>` formulas & cached `<v>` values, RTL sheet views)
 * - `.pptx` (PowerPoint / Google Slides 16:9 widescreen OOXML presentation with theme, master/layout, shapes, KPI cards, bar charts & RTL alignment)
 * - `.pdf` (Print-ready vector `android.graphics.pdf.PdfDocument` with Arabic shaping via `StaticLayout`)
 * - `.csv` (UTF-8 BOM spreadsheet table)
 * - `.md` (Clean Markdown / Notion document)
 */
object OfficeDocumentExporter {

    fun exportToUri(
        context: Context,
        uri: Uri,
        document: OfficeWorkspaceDocument,
        format: OfficeExportFormat
    ): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            when (format) {
                OfficeExportFormat.DOCX -> exportDocx(out, document)
                OfficeExportFormat.XLSX -> exportXlsx(out, document)
                OfficeExportFormat.PPTX -> exportPptx(out, document)
                OfficeExportFormat.PDF -> exportPdf(out, document)
                OfficeExportFormat.CSV -> exportCsv(out, document)
                OfficeExportFormat.MARKDOWN -> {
                    out.write(exportMarkdown(document).toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            }
        } ?: error("Unable to open output stream for export")
    }

    // -------------------------------------------------------------------------
    // 1. REAL OOXML .DOCX (Microsoft Word / Google Docs)
    // -------------------------------------------------------------------------

    fun exportDocx(out: OutputStream, doc: OfficeWorkspaceDocument) {
        val entries = linkedMapOf<String, String>()
        entries["[Content_Types].xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
  <Override PartName="/word/footer1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/>
  <Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>
</Types>"""

        entries["_rels/.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>
</Relationships>"""

        entries["word/_rels/document.xml.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/>
</Relationships>"""

        entries["docProps/core.xml"] = buildCorePropsXml(doc.title, doc.author, doc.summary)

        val t = doc.theme
        val primaryFont = if (doc.isArabic) "Arial" else "Calibri"
        val inkHex = if (t.isDarkCanvas) "18181B" else t.primaryInkHex
        val subInkHex = if (t.isDarkCanvas) "52525B" else t.secondaryInkHex
        val accentHex = if (t.isDarkCanvas) "18181B" else t.accentHex
        val softHex = if (t.isDarkCanvas) "F2F2F5" else t.surfaceHex
        val borderHex = if (t.isDarkCanvas) "D4D4D8" else t.borderHex

        entries["word/styles.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault>
      <w:rPr>
        <w:rFonts w:ascii="$primaryFont" w:hAnsi="$primaryFont" w:cs="Arial"/>
        <w:color w:val="$inkHex"/>
        <w:sz w:val="22"/>
        <w:szCs w:val="22"/>
      </w:rPr>
    </w:rPrDefault>
    <w:pPrDefault>
      <w:pPr>
        <w:spacing w:after="140" w:line="300" w:lineRule="auto"/>
      </w:pPr>
    </w:pPrDefault>
  </w:docDefaults>
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading1">
    <w:name w:val="heading 1"/>
    <w:pPr><w:spacing w:before="280" w:after="100"/><w:keepNext/></w:pPr>
    <w:rPr><w:b/><w:color w:val="$accentHex"/><w:sz w:val="32"/><w:szCs w:val="32"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading2">
    <w:name w:val="heading 2"/>
    <w:pPr><w:spacing w:before="200" w:after="80"/><w:keepNext/></w:pPr>
    <w:rPr><w:b/><w:color w:val="$inkHex"/><w:sz w:val="26"/><w:szCs w:val="26"/></w:rPr>
  </w:style>
</w:styles>"""

        val footerText = "${doc.title}  ·  ${doc.author}  ·  ${doc.dateLabel}".trim(' ', '·')
        entries["word/footer1.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:p>
    <w:pPr>
      <w:pBdr><w:top w:val="single" w:sz="4" w:space="6" w:color="$borderHex"/></w:pBdr>
      <w:jc w:val="center"/>
    </w:pPr>
    <w:r>
      <w:rPr><w:color w:val="$subInkHex"/><w:sz w:val="17"/><w:szCs w:val="17"/></w:rPr>
      <w:t xml:space="preserve">${xmlEscape(footerText)}</w:t>
    </w:r>
  </w:p>
</w:ftr>"""

        val bidiTag = if (doc.isArabic) "<w:bidi/>" else ""
        val rtlRun = if (doc.isArabic) "<w:rtl/>" else ""
        val defaultJc = if (doc.isArabic) "right" else "left"

        val bodyXml = buildString {
            // Styled Document Header Card Table (Top accent bar + category + big title + subtitle + meta)
            append("""<w:tbl>
  <w:tblPr>
    <w:tblW w:w="9360" w:type="dxa"/>
    ${if (doc.isArabic) "<w:bidiVisual/>" else ""}
    <w:tblBorders>
      <w:top w:val="single" w:sz="24" w:space="0" w:color="$accentHex"/>
      <w:bottom w:val="single" w:sz="6" w:space="0" w:color="$borderHex"/>
      <w:left w:val="none"/><w:right w:val="none"/>
      <w:insideH w:val="none"/><w:insideV w:val="none"/>
    </w:tblBorders>
    <w:tblCellMar>
      <w:top w:w="220" w:type="dxa"/><w:bottom w:w="220" w:type="dxa"/>
      <w:left w:w="260" w:type="dxa"/><w:right w:w="260" w:type="dxa"/>
    </w:tblCellMar>
  </w:tblPr>
  <w:tblGrid><w:gridCol w:w="9360"/></w:tblGrid>
  <w:tr><w:tc>
    <w:tcPr><w:tcW w:w="9360" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$softHex"/></w:tcPr>""")
            if (doc.categoryTag.isNotBlank()) {
                append("""<w:p><w:pPr>$bidiTag<w:jc w:val="$defaultJc"/><w:spacing w:after="60"/></w:pPr>
      <w:r><w:rPr>$rtlRun<w:b/><w:color w:val="$accentHex"/><w:sz w:val="18"/><w:szCs w:val="18"/></w:rPr>
      <w:t>${xmlEscape(doc.categoryTag.uppercase(Locale.US))}</w:t></w:r></w:p>""")
            }
            append("""<w:p><w:pPr>$bidiTag<w:jc w:val="$defaultJc"/><w:spacing w:after="80"/></w:pPr>
      <w:r><w:rPr>$rtlRun<w:b/><w:color w:val="$inkHex"/><w:sz w:val="48"/><w:szCs w:val="46"/></w:rPr>
      <w:t>${xmlEscape(doc.title)}</w:t></w:r></w:p>""")
            if (doc.subtitle.isNotBlank()) {
                append("""<w:p><w:pPr>$bidiTag<w:jc w:val="$defaultJc"/><w:spacing w:after="100"/></w:pPr>
      <w:r><w:rPr>$rtlRun<w:color w:val="$subInkHex"/><w:sz w:val="24"/><w:szCs w:val="24"/></w:rPr>
      <w:t>${xmlEscape(doc.subtitle)}</w:t></w:r></w:p>""")
            }
            val metaLine = listOf(doc.author, doc.dateLabel, "v${doc.version}")
                .filter { it.isNotBlank() }.joinToString("  ·  ")
            append("""<w:p><w:pPr>$bidiTag<w:jc w:val="$defaultJc"/><w:spacing w:after="0"/></w:pPr>
      <w:r><w:rPr>$rtlRun<w:color w:val="$subInkHex"/><w:sz w:val="18"/><w:szCs w:val="18"/></w:rPr>
      <w:t xml:space="preserve">${xmlEscape(metaLine)}</w:t></w:r></w:p>""")
            append("</w:tc></w:tr></w:tbl>")
            append("<w:p><w:pPr><w:spacing w:after=\"120\"/></w:pPr></w:p>")

            // Content blocks
            doc.docBlocks.forEach { block ->
                append(renderDocxBlock(block, doc.isArabic, inkHex, subInkHex, accentHex, softHex, borderHex))
            }
        }

        entries["word/document.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <w:body>
    $bodyXml
    <w:sectPr>
      <w:footerReference w:type="default" r:id="rId2"/>
      <w:pgSz w:w="11906" w:h="16838"/>
      <w:pgMar w:top="1080" w:right="1273" w:bottom="1080" w:left="1273" w:header="600" w:footer="600" w:gutter="0"/>
      ${if (doc.isArabic) "<w:bidi/>" else ""}
    </w:sectPr>
  </w:body>
</w:document>"""

        writeZipXmlEntries(out, entries)
    }

    private fun renderDocxBlock(
        block: OfficeDocBlock,
        isArabic: Boolean,
        inkHex: String,
        subInkHex: String,
        accentHex: String,
        softHex: String,
        borderHex: String
    ): String {
        val bidi = if (isArabic) "<w:bidi/>" else ""
        val rtl = if (isArabic) "<w:rtl/>" else ""
        val jc = when {
            block.alignCenter -> "center"
            isArabic -> "right"
            else -> "left"
        }
        return when (block.type) {
            OfficeBlockType.HEADING_1 -> """<w:p>
  <w:pPr><w:pStyle w:val="Heading1"/>$bidi<w:jc w:val="$jc"/>
    <w:pBdr><w:bottom w:val="single" w:sz="6" w:space="4" w:color="$borderHex"/></w:pBdr>
  </w:pPr>
  <w:r><w:rPr>$rtl<w:b/><w:color w:val="$accentHex"/><w:sz w:val="31"/><w:szCs w:val="31"/></w:rPr>
    <w:t xml:space="preserve">${xmlEscape(block.text)}</w:t></w:r>
</w:p>"""

            OfficeBlockType.HEADING_2 -> """<w:p>
  <w:pPr><w:pStyle w:val="Heading2"/>$bidi<w:jc w:val="$jc"/></w:pPr>
  <w:r><w:rPr>$rtl<w:b/><w:color w:val="$inkHex"/><w:sz w:val="25"/><w:szCs w:val="25"/></w:rPr>
    <w:t xml:space="preserve">${xmlEscape(block.text)}</w:t></w:r>
</w:p>"""

            OfficeBlockType.PARAGRAPH -> """<w:p>
  <w:pPr>$bidi<w:jc w:val="$jc"/><w:spacing w:after="140" w:line="310" w:lineRule="auto"/></w:pPr>
  <w:r><w:rPr>$rtl${if (block.isBold) "<w:b/>" else ""}${if (block.isItalic) "<w:i/>" else ""}${if (block.isUnderline) """<w:u w:val="single"/>""" else ""}<w:color w:val="$inkHex"/><w:sz w:val="22"/><w:szCs w:val="22"/></w:rPr>
    <w:t xml:space="preserve">${xmlEscape(block.text)}</w:t></w:r>
</w:p>"""

            OfficeBlockType.BULLET_LIST -> buildString {
                if (block.text.isNotBlank()) {
                    append("""<w:p><w:pPr>$bidi<w:jc w:val="$jc"/><w:spacing w:before="100" w:after="60"/></w:pPr>
  <w:r><w:rPr>$rtl<w:b/><w:color w:val="$inkHex"/><w:sz w:val="22"/><w:szCs w:val="22"/></w:rPr>
    <w:t xml:space="preserve">${xmlEscape(block.text)}</w:t></w:r></w:p>""")
                }
                val indentAttr = if (isArabic) """w:right="360"""" else """w:left="360""""
                block.items.filter { it.isNotBlank() }.forEach { item ->
                    append("""<w:p>
  <w:pPr>$bidi<w:jc w:val="$jc"/><w:ind $indentAttr/><w:spacing w:after="80" w:line="290" w:lineRule="auto"/></w:pPr>
  <w:r><w:rPr>$rtl<w:b/><w:color w:val="$accentHex"/><w:sz w:val="22"/><w:szCs w:val="22"/></w:rPr><w:t xml:space="preserve">•  </w:t></w:r>
  <w:r><w:rPr>$rtl<w:color w:val="$inkHex"/><w:sz w:val="21"/><w:szCs w:val="21"/></w:rPr><w:t xml:space="preserve">${xmlEscape(item)}</w:t></w:r>
</w:p>""")
                }
            }

            OfficeBlockType.CALLOUT -> {
                val sideBorder = if (isArabic) {
                    """<w:right w:val="single" w:sz="24" w:space="12" w:color="$accentHex"/><w:left w:val="none"/>"""
                } else {
                    """<w:left w:val="single" w:sz="24" w:space="12" w:color="$accentHex"/><w:right w:val="none"/>"""
                }
                """<w:p>
  <w:pPr>$bidi<w:jc w:val="$jc"/>
    <w:shd w:val="clear" w:color="auto" w:fill="$softHex"/>
    <w:pBdr>$sideBorder<w:top w:val="single" w:sz="4" w:space="8" w:color="$borderHex"/><w:bottom w:val="single" w:sz="4" w:space="8" w:color="$borderHex"/></w:pBdr>
    <w:spacing w:before="140" w:after="160" w:line="300" w:lineRule="auto"/>
  </w:pPr>
  ${if (block.subtext.isNotBlank()) """<w:r><w:rPr>$rtl<w:b/><w:color w:val="$accentHex"/><w:sz w:val="20"/><w:szCs w:val="20"/></w:rPr><w:t xml:space="preserve">${xmlEscape(block.subtext)}:  </w:t></w:r>""" else ""}
  <w:r><w:rPr>$rtl<w:color w:val="$inkHex"/><w:sz w:val="21"/><w:szCs w:val="21"/></w:rPr><w:t xml:space="preserve">${xmlEscape(block.text)}</w:t></w:r>
</w:p>"""
            }

            OfficeBlockType.KPI_ROW -> {
                val metrics = block.metrics.takeIf { it.isNotEmpty() } ?: return ""
                val colW = (9360 / metrics.size).coerceAtLeast(1800)
                buildString {
                    append("""<w:tbl><w:tblPr><w:tblW w:w="9360" w:type="dxa"/>
  ${if (isArabic) "<w:bidiVisual/>" else ""}
  <w:tblBorders>
    <w:top w:val="single" w:sz="6" w:space="0" w:color="$borderHex"/>
    <w:bottom w:val="single" w:sz="6" w:space="0" w:color="$borderHex"/>
    <w:left w:val="single" w:sz="6" w:space="0" w:color="$borderHex"/>
    <w:right w:val="single" w:sz="6" w:space="0" w:color="$borderHex"/>
    <w:insideV w:val="single" w:sz="6" w:space="0" w:color="$borderHex"/>
    <w:insideH w:val="none"/>
  </w:tblBorders>
  <w:tblCellMar><w:top w:w="140" w:type="dxa"/><w:bottom w:w="140" w:type="dxa"/><w:left w:w="160" w:type="dxa"/><w:right w:w="160" w:type="dxa"/></w:tblCellMar>
</w:tblPr><w:tblGrid>""")
                    metrics.forEach { append("""<w:gridCol w:w="$colW"/>""") }
                    append("</w:tblGrid><w:tr>")
                    metrics.forEach { m ->
                        append("""<w:tc><w:tcPr><w:tcW w:w="$colW" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$softHex"/></w:tcPr>
  <w:p><w:pPr>$bidi<w:jc w:val="$jc"/><w:spacing w:after="40"/></w:pPr>
    <w:r><w:rPr>$rtl<w:color w:val="$subInkHex"/><w:sz w:val="17"/><w:szCs w:val="17"/></w:rPr><w:t>${xmlEscape(m.label)}</w:t></w:r></w:p>
  <w:p><w:pPr>$bidi<w:jc w:val="$jc"/><w:spacing w:after="20"/></w:pPr>
    <w:r><w:rPr><w:b/><w:color w:val="$accentHex"/><w:sz w:val="32"/><w:szCs w:val="30"/></w:rPr><w:t>${xmlEscape(m.value)}</w:t></w:r></w:p>
  ${if (m.delta.isNotBlank()) """<w:p><w:pPr>$bidi<w:jc w:val="$jc"/><w:spacing w:after="0"/></w:pPr><w:r><w:rPr>$rtl<w:color w:val="$subInkHex"/><w:sz w:val="16"/><w:szCs w:val="16"/></w:rPr><w:t>${xmlEscape(m.delta)}</w:t></w:r></w:p>""" else ""}
</w:tc>""")
                    }
                    append("</w:tr></w:tbl><w:p><w:pPr><w:spacing w:after=\"100\"/></w:pPr></w:p>")
                }
            }

            OfficeBlockType.TABLE -> {
                val headers = block.tableHeaders
                if (headers.isEmpty()) return ""
                val colW = (9360 / headers.size).coerceAtLeast(1100)
                buildString {
                    if (block.text.isNotBlank()) {
                        append("""<w:p><w:pPr>$bidi<w:jc w:val="$jc"/><w:spacing w:before="140" w:after="60"/></w:pPr>
  <w:r><w:rPr>$rtl<w:b/><w:color w:val="$inkHex"/><w:sz w:val="21"/><w:szCs w:val="21"/></w:rPr><w:t>${xmlEscape(block.text)}</w:t></w:r></w:p>""")
                    }
                    append("""<w:tbl><w:tblPr><w:tblW w:w="9360" w:type="dxa"/>
  ${if (isArabic) "<w:bidiVisual/>" else ""}
  <w:tblBorders>
    <w:top w:val="single" w:sz="8" w:space="0" w:color="$accentHex"/>
    <w:bottom w:val="single" w:sz="8" w:space="0" w:color="$accentHex"/>
    <w:left w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>
    <w:right w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>
    <w:insideH w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>
    <w:insideV w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>
  </w:tblBorders>
  <w:tblCellMar><w:top w:w="100" w:type="dxa"/><w:bottom w:w="100" w:type="dxa"/><w:left w:w="120" w:type="dxa"/><w:right w:w="120" w:type="dxa"/></w:tblCellMar>
</w:tblPr><w:tblGrid>""")
                    headers.forEach { append("""<w:gridCol w:w="$colW"/>""") }
                    append("</w:tblGrid>")
                    // Header row
                    append("<w:tr><w:trPr><w:tblHeader/></w:trPr>")
                    headers.forEach { h ->
                        append("""<w:tc><w:tcPr><w:tcW w:w="$colW" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$accentHex"/></w:tcPr>
  <w:p><w:pPr>$bidi<w:jc w:val="$jc"/><w:spacing w:after="0"/></w:pPr>
    <w:r><w:rPr>$rtl<w:b/><w:color w:val="FFFFFF"/><w:sz w:val="19"/><w:szCs w:val="19"/></w:rPr><w:t xml:space="preserve">${xmlEscape(h)}</w:t></w:r></w:p></w:tc>""")
                    }
                    append("</w:tr>")
                    // Data rows
                    block.tableRows.forEachIndexed { rIdx, row ->
                        val fill = if (rIdx % 2 == 1) softHex else "FFFFFF"
                        append("<w:tr>")
                        headers.indices.forEach { cIdx ->
                            val cell = row.getOrNull(cIdx).orEmpty()
                            append("""<w:tc><w:tcPr><w:tcW w:w="$colW" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$fill"/></w:tcPr>
  <w:p><w:pPr>$bidi<w:jc w:val="$jc"/><w:spacing w:after="0"/></w:pPr>
    <w:r><w:rPr>$rtl<w:color w:val="$inkHex"/><w:sz w:val="19"/><w:szCs w:val="19"/></w:rPr><w:t xml:space="preserve">${xmlEscape(cell)}</w:t></w:r></w:p></w:tc>""")
                        }
                        append("</w:tr>")
                    }
                    append("</w:tbl><w:p><w:pPr><w:spacing w:after=\"120\"/></w:pPr></w:p>")
                }
            }

            OfficeBlockType.DIVIDER -> """<w:p>
  <w:pPr><w:pBdr><w:bottom w:val="single" w:sz="6" w:space="1" w:color="$borderHex"/></w:pBdr><w:spacing w:before="120" w:after="160"/></w:pPr>
</w:p>"""

            OfficeBlockType.SIGNATURE -> """<w:p>
  <w:pPr>$bidi<w:jc w:val="$jc"/><w:spacing w:before="280" w:after="40"/>
    <w:pBdr><w:top w:val="single" w:sz="6" w:space="8" w:color="$borderHex"/></w:pBdr>
  </w:pPr>
  <w:r><w:rPr>$rtl<w:b/><w:color w:val="$inkHex"/><w:sz w:val="22"/><w:szCs w:val="22"/></w:rPr><w:t>${xmlEscape(block.text)}</w:t></w:r>
</w:p>
${if (block.subtext.isNotBlank()) """<w:p><w:pPr>$bidi<w:jc w:val="$jc"/><w:spacing w:after="60"/></w:pPr><w:r><w:rPr>$rtl<w:color w:val="$subInkHex"/><w:sz w:val="19"/><w:szCs w:val="19"/></w:rPr><w:t>${xmlEscape(block.subtext)}</w:t></w:r></w:p>""" else ""}"""
        }
    }

    // -------------------------------------------------------------------------
    // 2. REAL OOXML .XLSX (Microsoft Excel / Google Sheets)
    // -------------------------------------------------------------------------

    fun exportXlsx(out: OutputStream, doc: OfficeWorkspaceDocument) {
        val sheets = doc.sheets.ifEmpty {
            listOf(OfficeSheet(id = "s1", name = "Sheet1", headers = listOf("Item", "Value"), rows = emptyList()))
        }
        val sharedStrings = mutableListOf<String>()
        val sharedIndex = HashMap<String, Int>()
        fun internString(value: String): Int =
            sharedIndex.getOrPut(value) {
                val idx = sharedStrings.size
                sharedStrings += value
                idx
            }

        val t = doc.theme
        val headerFill = if (t.isDarkCanvas) "18181B" else t.accentHex
        val zebraFill = if (t.isDarkCanvas) "F4F4F6" else t.surfaceHex
        val totalFill = if (t.isDarkCanvas) "E7E7EC" else t.accentSoftHex
        val borderHex = if (t.isDarkCanvas) "D4D4D8" else t.borderHex

        val entries = linkedMapOf<String, String>()
        val sheetOverrides = sheets.indices.joinToString("\n") { i ->
            """  <Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
        }
        entries["[Content_Types].xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
  <Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>
$sheetOverrides
</Types>"""

        entries["_rels/.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>
</Relationships>"""

        entries["docProps/core.xml"] = buildCorePropsXml(doc.title, doc.author, doc.summary)

        val wbRels = buildString {
            sheets.indices.forEach { i ->
                appendLine("""  <Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>""")
            }
            appendLine("""  <Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
            appendLine("""  <Relationship Id="rId${sheets.size + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>""")
        }
        entries["xl/_rels/workbook.xml.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
$wbRels</Relationships>"""

        val usedNames = HashSet<String>()
        val sheetsXml = sheets.mapIndexed { i, s ->
            val safe = sanitizeSheetName(s.name, i + 1, usedNames)
            """    <sheet name="${xmlEscape(safe)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
        }.joinToString("\n")

        entries["xl/workbook.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
$sheetsXml
  </sheets>
</workbook>"""

        // Styles indices:
        // 0 = default text
        // 1 = header (bold white on accent fill)
        // 2 = body text white
        // 3 = body text zebra
        // 4 = currency white ($#,##0.00)
        // 5 = currency zebra
        // 6 = number white (#,##0.##)
        // 7 = number zebra
        // 8 = percent white (0.0%)
        // 9 = percent zebra
        // 10 = total text bold
        // 11 = total currency bold
        // 12 = total number bold
        // 13 = total percent bold
        val textHAlign = if (doc.isArabic) "right" else "left"
        entries["xl/styles.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="3">
    <numFmt numFmtId="164" formatCode="&quot;$&quot;#,##0.00"/>
    <numFmt numFmtId="165" formatCode="#,##0.##"/>
    <numFmt numFmtId="166" formatCode="0.0%"/>
  </numFmts>
  <fonts count="3">
    <font><sz val="11"/><color rgb="FF141416"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF141416"/><name val="Calibri"/></font>
  </fonts>
  <fills count="5">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF$headerFill"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF$zebraFill"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF$totalFill"/><bgColor indexed="64"/></patternFill></fill>
  </fills>
  <borders count="3">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FF$borderHex"/></left>
      <right style="thin"><color rgb="FF$borderHex"/></right>
      <top style="thin"><color rgb="FF$borderHex"/></top>
      <bottom style="thin"><color rgb="FF$borderHex"/></bottom>
    </border>
    <border>
      <left style="thin"><color rgb="FF$borderHex"/></left>
      <right style="thin"><color rgb="FF$borderHex"/></right>
      <top style="thin"><color rgb="FF$headerFill"/></top>
      <bottom style="double"><color rgb="FF$headerFill"/></bottom>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="14">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="$textHAlign" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="$textHAlign" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="3" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="$textHAlign" vertical="center"/></xf>
    <xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="0" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="165" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="165" fontId="0" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="166" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="166" fontId="0" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="4" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="$textHAlign" vertical="center"/></xf>
    <xf numFmtId="164" fontId="2" fillId="4" borderId="2" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="165" fontId="2" fillId="4" borderId="2" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="166" fontId="2" fillId="4" borderId="2" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
  </cellXfs>
</styleSheet>"""

        sheets.forEachIndexed { sIdx, sheet ->
            val colCount = maxOf(sheet.headers.size, sheet.rows.maxOfOrNull { it.size } ?: 0, 1)
            val colWidths = IntArray(colCount) { 14 }
            sheet.headers.forEachIndexed { c, h ->
                colWidths[c] = maxOf(colWidths[c], (h.length + 5).coerceIn(12, 34))
            }

            val rowsXml = buildString {
                // Header row (Excel row 1)
                append("""    <row r="1" ht="26" customHeight="1">""")
                for (c in 0 until colCount) {
                    val ref = "${OfficeFormulaEngine.columnIndexToLetter(c)}1"
                    val headerText = sheet.headers.getOrNull(c).orEmpty()
                    val ssIdx = internString(headerText)
                    append("""<c r="$ref" t="s" s="1"><v>$ssIdx</v></c>""")
                }
                appendLine("</row>")

                // Data rows (Excel rows 2..N+1)
                sheet.rows.forEachIndexed { rIdx, row ->
                    val excelRow = rIdx + 2
                    val firstLabel = row.firstOrNull()?.trim()?.lowercase(Locale.ROOT).orEmpty()
                    val isSummaryRow = firstLabel.startsWith("total") ||
                        firstLabel.startsWith("average") ||
                        firstLabel.startsWith("net ") ||
                        firstLabel.startsWith("الإجمالي") ||
                        firstLabel.startsWith("المجموع") ||
                        firstLabel.startsWith("المتوسط") ||
                        firstLabel.startsWith("الصافي") ||
                        row.any { it.trim().uppercase(Locale.US).startsWith("=SUM(") }
                    val isZebra = rIdx % 2 == 1

                    append("""    <row r="$excelRow" ht="${if (isSummaryRow) 24 else 21}" customHeight="1">""")
                    for (c in 0 until colCount) {
                        val ref = "${OfficeFormulaEngine.columnIndexToLetter(c)}$excelRow"
                        val raw = row.getOrNull(c)?.trim().orEmpty()
                        val colFmt = sheet.columnFormats.getOrNull(c) ?: SheetColumnFormat.TEXT
                        val evaluated = OfficeFormulaEngine.evaluateCell(sheet, rIdx, c)
                        colWidths[c] = maxOf(colWidths[c], (evaluated.display.length + 4).coerceIn(11, 36))

                        val styleIdx = when {
                            isSummaryRow -> when (colFmt) {
                                SheetColumnFormat.CURRENCY_USD -> 11
                                SheetColumnFormat.NUMBER -> 12
                                SheetColumnFormat.PERCENT -> 13
                                SheetColumnFormat.TEXT -> if (evaluated.numeric != null && c > 0) 12 else 10
                            }
                            colFmt == SheetColumnFormat.CURRENCY_USD -> if (isZebra) 5 else 4
                            colFmt == SheetColumnFormat.NUMBER -> if (isZebra) 7 else 6
                            colFmt == SheetColumnFormat.PERCENT -> if (isZebra) 9 else 8
                            else -> if (isZebra) 3 else 2
                        }

                        when {
                            raw.startsWith("=") -> {
                                val formulaBody = raw.substring(1).trim()
                                val cached = evaluated.numeric?.let {
                                    String.format(Locale.US, "%.4f", it).trimEnd('0').trimEnd('.')
                                } ?: "0"
                                append("""<c r="$ref" s="$styleIdx"><f>${xmlEscape(formulaBody)}</f><v>$cached</v></c>""")
                            }
                            evaluated.numeric != null && colFmt != SheetColumnFormat.TEXT -> {
                                val numStr = String.format(Locale.US, "%.4f", evaluated.numeric)
                                    .trimEnd('0').trimEnd('.')
                                append("""<c r="$ref" s="$styleIdx"><v>$numStr</v></c>""")
                            }
                            else -> {
                                val ssIdx = internString(raw)
                                append("""<c r="$ref" t="s" s="$styleIdx"><v>$ssIdx</v></c>""")
                            }
                        }
                    }
                    appendLine("</row>")
                }
            }

            val colsXml = colWidths.mapIndexed { c, w ->
                """    <col min="${c + 1}" max="${c + 1}" width="$w" customWidth="1"/>"""
            }.joinToString("\n")
            val rtlAttr = if (doc.isArabic) """ rightToLeft="1"""" else ""
            val tabSelected = if (sIdx == 0) """ tabSelected="1"""" else ""

            entries["xl/worksheets/sheet${sIdx + 1}.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetViews>
    <sheetView workbookViewId="0"$tabSelected$rtlAttr>
      <pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>
    </sheetView>
  </sheetViews>
  <sheetFormatPr defaultRowHeight="21"/>
  <cols>
$colsXml
  </cols>
  <sheetData>
$rowsXml  </sheetData>
</worksheet>"""
        }

        val ssItems = sharedStrings.joinToString("") { s ->
            """<si><t xml:space="preserve">${xmlEscape(s)}</t></si>"""
        }
        entries["xl/sharedStrings.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${sharedStrings.size}" uniqueCount="${sharedStrings.size}">$ssItems</sst>"""

        writeZipXmlEntries(out, entries)
    }

    private fun sanitizeSheetName(raw: String, fallbackIndex: Int, used: MutableSet<String>): String {
        val cleaned = raw.replace(Regex("[\\\\/?*\\[\\]:]"), " ").trim().take(28)
            .ifBlank { "Sheet$fallbackIndex" }
        var candidate = cleaned
        var suffix = 2
        while (!used.add(candidate.lowercase(Locale.ROOT))) {
            candidate = "${cleaned.take(25)} $suffix"
            suffix++
        }
        return candidate
    }

    // -------------------------------------------------------------------------
    // 3. REAL OOXML .PPTX (Microsoft PowerPoint / Google Slides — 16:9)
    // -------------------------------------------------------------------------

    fun exportPptx(out: OutputStream, doc: OfficeWorkspaceDocument) {
        val slides = doc.slides.ifEmpty {
            listOf(OfficeSlide(id = "sl1", layout = OfficeSlideLayout.TITLE_COVER, title = doc.title, subtitle = doc.subtitle))
        }
        val entries = linkedMapOf<String, String>()

        val slideOverrides = slides.indices.joinToString("\n") { i ->
            """  <Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>"""
        }
        entries["[Content_Types].xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
  <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>
  <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>
  <Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>
  <Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>
$slideOverrides
</Types>"""

        entries["_rels/.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>
</Relationships>"""

        entries["docProps/core.xml"] = buildCorePropsXml(doc.title, doc.author, doc.summary)

        val presRels = buildString {
            appendLine("""  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>""")
            slides.indices.forEach { i ->
                appendLine("""  <Relationship Id="rId${i + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>""")
            }
        }
        entries["ppt/_rels/presentation.xml.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
$presRels</Relationships>"""

        val sldIds = slides.indices.joinToString("\n") { i ->
            """    <p:sldId id="${256 + i}" r:id="rId${i + 2}"/>"""
        }
        entries["ppt/presentation.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>
  <p:sldIdLst>
$sldIds
  </p:sldIdLst>
  <p:sldSz cx="12192000" cy="6858000"/>
  <p:notesSz cx="6858000" cy="9144000"/>
</p:presentation>"""

        entries["ppt/slideMasters/_rels/slideMaster1.xml.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>
</Relationships>"""

        entries["ppt/slideMasters/slideMaster1.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
             xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
             xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:bg><p:bgPr><a:solidFill><a:srgbClr val="${doc.theme.pageBgHex}"/></a:solidFill><a:effectLst/></p:bgPr></p:bg>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr/>
    </p:spTree>
  </p:cSld>
  <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
  <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
</p:sldMaster>"""

        entries["ppt/slideLayouts/_rels/slideLayout1.xml.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
</Relationships>"""

        entries["ppt/slideLayouts/slideLayout1.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
             xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
             xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank">
  <p:cSld name="Blank">
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr/>
    </p:spTree>
  </p:cSld>
</p:sldLayout>"""

        entries["ppt/theme/theme1.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="DuneMinimal">
  <a:themeElements>
    <a:clrScheme name="Dune">
      <a:dk1><a:srgbClr val="111113"/></a:dk1>
      <a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
      <a:dk2><a:srgbClr val="27272A"/></a:dk2>
      <a:lt2><a:srgbClr val="F4F4F6"/></a:lt2>
      <a:accent1><a:srgbClr val="${doc.theme.accentHex}"/></a:accent1>
      <a:accent2><a:srgbClr val="52525B"/></a:accent2>
      <a:accent3><a:srgbClr val="71717A"/></a:accent3>
      <a:accent4><a:srgbClr val="A1A1AA"/></a:accent4>
      <a:accent5><a:srgbClr val="3F3F46"/></a:accent5>
      <a:accent6><a:srgbClr val="D4D4D8"/></a:accent6>
      <a:hlink><a:srgbClr val="${doc.theme.accentHex}"/></a:hlink>
      <a:folHlink><a:srgbClr val="52525B"/></a:folHlink>
    </a:clrScheme>
    <a:fontScheme name="DuneFonts">
      <a:majorFont><a:latin typeface="Calibri"/><a:ea typeface=""/><a:cs typeface="Arial"/></a:majorFont>
      <a:minorFont><a:latin typeface="Calibri"/><a:ea typeface=""/><a:cs typeface="Arial"/></a:minorFont>
    </a:fontScheme>
    <a:fmtScheme name="DuneFmt">
      <a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst>
      <a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln><a:ln w="12700"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln><a:ln w:val="19050" xmlns:w="http://schemas.openxmlformats.org/drawingml/2006/main"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst>
      <a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst>
      <a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst>
    </a:fmtScheme>
  </a:themeElements>
</a:theme>""".replace("""w:val="19050" xmlns:w="http://schemas.openxmlformats.org/drawingml/2006/main"""", """w="19050"""")

        slides.forEachIndexed { idx, slide ->
            entries["ppt/slides/_rels/slide${idx + 1}.xml.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
</Relationships>"""
            entries["ppt/slides/slide${idx + 1}.xml"] = buildPptxSlideXml(slide, idx + 1, slides.size, doc)
        }

        writeZipXmlEntries(out, entries)
    }

    private fun buildPptxSlideXml(
        slide: OfficeSlide,
        slideNumber: Int,
        totalSlides: Int,
        doc: OfficeWorkspaceDocument
    ): String {
        val t = doc.theme
        val rtl = doc.isArabic
        val align = if (rtl) "r" else "l"
        var shapeId = 2
        fun nextId() = shapeId++

        fun rectShape(
            x: Long, y: Long, cx: Long, cy: Long,
            fillHex: String, borderHex: String? = null, rounded: Boolean = false
        ): String {
            val geom = if (rounded) """<a:prstGeom prst="roundRect"><a:avLst><a:gd name="adj" fmla="val 12000"/></a:avLst></a:prstGeom>"""
            else """<a:prstGeom prst="rect"><a:avLst/></a:prstGeom>"""
            val ln = if (borderHex != null) """<a:ln w="9525"><a:solidFill><a:srgbClr val="$borderHex"/></a:solidFill></a:ln>"""
            else """<a:ln><a:noFill/></a:ln>"""
            return """<p:sp>
  <p:nvSpPr><p:cNvPr id="${nextId()}" name="Shape"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
  <p:spPr><a:xfrm><a:off x="$x" y="$y"/><a:ext cx="$cx" cy="$cy"/></a:xfrm>$geom<a:solidFill><a:srgbClr val="$fillHex"/></a:solidFill>$ln</p:spPr>
</p:sp>"""
        }

        fun textBox(
            x: Long, y: Long, cx: Long, cy: Long,
            lines: List<String>,
            sizePt: Int,
            colorHex: String,
            bold: Boolean = false,
            algn: String = align,
            lineSpacingPct: Int = 122000
        ): String {
            val sz = sizePt * 100
            val rtlAttr = if (rtl) """ rtl="1"""" else ""
            val bAttr = if (bold) """ b="1"""" else ""
            val paras = lines.joinToString("") { line ->
                """<a:p><a:pPr algn="$algn"$rtlAttr><a:lnSpc><a:spcPct val="$lineSpacingPct"/></a:lnSpc><a:spcAft><a:spcPts val="800"/></a:spcAft></a:pPr>
  <a:r><a:rPr lang="${if (rtl) "ar-SA" else "en-US"}" sz="$sz"$bAttr dirty="0"><a:solidFill><a:srgbClr val="$colorHex"/></a:solidFill><a:latin typeface="Calibri"/><a:cs typeface="Arial"/></a:rPr><a:t>${xmlEscape(line)}</a:t></a:r></a:p>"""
            }
            return """<p:sp>
  <p:nvSpPr><p:cNvPr id="${nextId()}" name="TextBox"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr>
  <p:spPr><a:xfrm><a:off x="$x" y="$y"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom><a:noFill/></p:spPr>
  <p:txBody><a:bodyPr wrap="square" lIns="45720" rIns="45720" tIns="22860" bIns="22860"/><a:lstStyle/>$paras</p:txBody>
</p:sp>"""
        }

        val shapes = buildString {
            // Subtle top accent hairline
            append(rectShape(0, 0, 12192000, 90000, t.accentHex))

            when (slide.layout) {
                OfficeSlideLayout.TITLE_COVER -> {
                    // Decorative soft surface panel
                    append(rectShape(680000, 1000000, 10832000, 4800000, t.surfaceHex, t.borderHex, rounded = true))
                    val barX = if (rtl) 10000000L else 1200000L
                    append(rectShape(barX, 1650000, 900000, 75000, t.accentHex, rounded = true))
                    if (slide.kicker.isNotBlank()) {
                        append(textBox(1200000, 1850000, 9700000, 450000, listOf(slide.kicker.uppercase(Locale.US)), 14, t.secondaryInkHex, bold = true))
                    }
                    append(textBox(1200000, 2350000, 9700000, 1500000, listOf(slide.title), 40, t.primaryInkHex, bold = true, lineSpacingPct = 112000))
                    if (slide.subtitle.isNotBlank()) {
                        append(textBox(1200000, 3950000, 9700000, 900000, listOf(slide.subtitle), 20, t.secondaryInkHex))
                    }
                    val meta = listOf(doc.author, doc.dateLabel).filter { it.isNotBlank() }.joinToString("  ·  ")
                    if (meta.isNotBlank()) {
                        append(textBox(1200000, 5050000, 9700000, 400000, listOf(meta), 13, t.secondaryInkHex))
                    }
                }

                OfficeSlideLayout.QUOTE_CLOSING -> {
                    append(rectShape(900000, 1300000, 10392000, 4200000, t.surfaceHex, t.borderHex, rounded = true))
                    if (slide.kicker.isNotBlank()) {
                        append(textBox(1500000, 1850000, 9192000, 420000, listOf(slide.kicker.uppercase(Locale.US)), 13, t.secondaryInkHex, bold = true, algn = "ctr"))
                    }
                    append(textBox(1500000, 2450000, 9192000, 1500000, listOf(slide.title), 34, t.primaryInkHex, bold = true, algn = "ctr"))
                    if (slide.subtitle.isNotBlank()) {
                        append(textBox(1800000, 4050000, 8592000, 800000, listOf(slide.subtitle), 18, t.secondaryInkHex, algn = "ctr"))
                    }
                }

                OfficeSlideLayout.KPI_METRICS -> {
                    if (slide.kicker.isNotBlank()) {
                        append(textBox(780000, 520000, 10632000, 360000, listOf(slide.kicker.uppercase(Locale.US)), 12, t.secondaryInkHex, bold = true))
                    }
                    append(textBox(780000, 860000, 10632000, 760000, listOf(slide.title), 30, t.primaryInkHex, bold = true))
                    if (slide.subtitle.isNotBlank()) {
                        append(textBox(780000, 1600000, 10632000, 450000, listOf(slide.subtitle), 15, t.secondaryInkHex))
                    }
                    val items = slide.metrics.take(4)
                    if (items.isNotEmpty()) {
                        val gap = 280000L
                        val totalW = 10632000L
                        val cardW = (totalW - gap * (items.size - 1)) / items.size
                        items.forEachIndexed { i, m ->
                            val cx = 780000L + i * (cardW + gap)
                            append(rectShape(cx, 2350000, cardW, 2900000, t.surfaceHex, t.borderHex, rounded = true))
                            append(rectShape(cx + 240000, 2650000, cardW - 480000, 55000, t.accentHex, rounded = true))
                            append(textBox(cx + 220000, 2950000, cardW - 440000, 550000, listOf(m.label), 14, t.secondaryInkHex, bold = true))
                            append(textBox(cx + 220000, 3550000, cardW - 440000, 900000, listOf(m.value), 32, t.primaryInkHex, bold = true))
                            if (m.delta.isNotBlank()) {
                                append(textBox(cx + 220000, 4480000, cardW - 440000, 450000, listOf(m.delta), 13, t.secondaryInkHex))
                            }
                        }
                    }
                }

                OfficeSlideLayout.CHART_BARS -> {
                    if (slide.kicker.isNotBlank()) {
                        append(textBox(780000, 520000, 10632000, 360000, listOf(slide.kicker.uppercase(Locale.US)), 12, t.secondaryInkHex, bold = true))
                    }
                    append(textBox(780000, 860000, 10632000, 760000, listOf(slide.title), 30, t.primaryInkHex, bold = true))
                    append(rectShape(780000, 1950000, 10632000, 3950000, t.surfaceHex, t.borderHex, rounded = true))
                    val bars = slide.chartBars.take(6)
                    val maxVal = (bars.maxOfOrNull { it.value } ?: 1.0).coerceAtLeast(0.01)
                    if (bars.isNotEmpty()) {
                        val rowH = 3350000L / bars.size
                        bars.forEachIndexed { i, bar ->
                            val y = 2250000L + i * rowH
                            val ratio = (bar.value / maxVal).coerceIn(0.06, 1.0)
                            val trackW = 6200000L
                            val barW = (trackW * ratio).toLong()
                            append(textBox(1100000, y + 60000, 2300000, rowH - 120000, listOf(bar.label), 14, t.primaryInkHex, bold = true))
                            append(rectShape(3550000, y + 100000, trackW, 240000, t.accentSoftHex, rounded = true))
                            append(rectShape(3550000, y + 100000, barW, 240000, t.accentHex, rounded = true))
                            append(textBox(9920000, y + 60000, 1200000, rowH - 120000, listOf(bar.displayValue), 14, t.secondaryInkHex, bold = true, algn = "r"))
                        }
                    }
                }

                OfficeSlideLayout.TWO_COLUMN -> {
                    if (slide.kicker.isNotBlank()) {
                        append(textBox(780000, 520000, 10632000, 360000, listOf(slide.kicker.uppercase(Locale.US)), 12, t.secondaryInkHex, bold = true))
                    }
                    append(textBox(780000, 860000, 10632000, 760000, listOf(slide.title), 30, t.primaryInkHex, bold = true))
                    // Left & Right cards
                    append(rectShape(780000, 1950000, 5120000, 3950000, t.surfaceHex, t.borderHex, rounded = true))
                    append(rectShape(6292000, 1950000, 5120000, 3950000, t.surfaceHex, t.borderHex, rounded = true))
                    append(textBox(1120000, 2250000, 4440000, 480000, listOf(slide.leftColumnTitle), 18, t.accentHex, bold = true))
                    append(textBox(1120000, 2850000, 4440000, 2750000, slide.leftColumnItems.map { "•  $it" }, 15, t.primaryInkHex, lineSpacingPct = 132000))
                    append(textBox(6632000, 2250000, 4440000, 480000, listOf(slide.rightColumnTitle), 18, t.accentHex, bold = true))
                    append(textBox(6632000, 2850000, 4440000, 2750000, slide.rightColumnItems.map { "•  $it" }, 15, t.primaryInkHex, lineSpacingPct = 132000))
                }

                OfficeSlideLayout.AGENDA, OfficeSlideLayout.CONTENT_BULLETS -> {
                    if (slide.kicker.isNotBlank()) {
                        append(textBox(780000, 520000, 10632000, 360000, listOf(slide.kicker.uppercase(Locale.US)), 12, t.secondaryInkHex, bold = true))
                    }
                    append(textBox(780000, 860000, 10632000, 760000, listOf(slide.title), 30, t.primaryInkHex, bold = true))
                    if (slide.subtitle.isNotBlank()) {
                        append(textBox(780000, 1580000, 10632000, 420000, listOf(slide.subtitle), 15, t.secondaryInkHex))
                    }
                    val bullets = slide.bullets.take(6)
                    if (slide.layout == OfficeSlideLayout.AGENDA) {
                        val rowH = (3650000L / bullets.size.coerceAtLeast(1)).coerceAtMost(820000L)
                        bullets.forEachIndexed { i, b ->
                            val y = 2180000L + i * rowH
                            append(rectShape(780000, y, 10632000, rowH - 120000, t.surfaceHex, t.borderHex, rounded = true))
                            val numStr = String.format(Locale.US, "%02d", i + 1)
                            append(textBox(1080000, y + 120000, 10032000, rowH - 260000, listOf("$numStr   $b"), 17, t.primaryInkHex, bold = false))
                        }
                    } else {
                        append(rectShape(780000, 2120000, 10632000, 3780000, t.surfaceHex, t.borderHex, rounded = true))
                        append(textBox(1180000, 2450000, 9832000, 3200000, bullets.map { "•  $it" }, 18, t.primaryInkHex, lineSpacingPct = 138000))
                    }
                }
            }

            // Footer: deck title + slide count
            append(textBox(780000, 6220000, 8400000, 360000, listOf(doc.title), 11, t.secondaryInkHex))
            append(textBox(9400000, 6220000, 2012000, 360000, listOf("$slideNumber / $totalSlides"), 11, t.secondaryInkHex, bold = true, algn = "r"))
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
       xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
       xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:bg><p:bgPr><a:solidFill><a:srgbClr val="${t.pageBgHex}"/></a:solidFill><a:effectLst/></p:bgPr></p:bg>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr/>
      $shapes
    </p:spTree>
  </p:cSld>
</p:sld>"""
    }

    // -------------------------------------------------------------------------
    // 4. REAL VECTOR .PDF (Android PdfDocument with Arabic StaticLayout shaping)
    // -------------------------------------------------------------------------

    fun exportPdf(out: OutputStream, doc: OfficeWorkspaceDocument) {
        val pdf = PdfDocument()
        try {
            when (doc.type) {
                OfficeDocType.WORD_DOCX -> renderWordPdf(pdf, doc)
                OfficeDocType.EXCEL_XLSX -> renderExcelPdf(pdf, doc)
                OfficeDocType.SLIDES_PPTX -> renderSlidesPdf(pdf, doc)
            }
            pdf.writeTo(out)
            out.flush()
        } finally {
            pdf.close()
        }
    }

    private fun renderWordPdf(pdf: PdfDocument, doc: OfficeWorkspaceDocument) {
        val pageW = 595
        val pageH = 842
        val margin = 44f
        val contentW = (pageW - margin * 2).toInt()
        val t = doc.theme
        val bgColor = parseHexColor(if (t.isDarkCanvas) "FFFFFF" else t.pageBgHex)
        val surfaceColor = parseHexColor(if (t.isDarkCanvas) "F4F4F6" else t.surfaceHex)
        val inkColor = parseHexColor(if (t.isDarkCanvas) "111113" else t.primaryInkHex)
        val subColor = parseHexColor(if (t.isDarkCanvas) "55555C" else t.secondaryInkHex)
        val accentColor = parseHexColor(if (t.isDarkCanvas) "18181B" else t.accentHex)
        val borderColor = parseHexColor(if (t.isDarkCanvas) "DFDFE4" else t.borderHex)
        val align = if (doc.isArabic) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas
        fun paintPageBg(c: Canvas) {
            c.drawColor(bgColor)
        }
        fun drawFooter(c: Canvas, num: Int) {
            val linePaint = Paint().apply { color = borderColor; strokeWidth = 0.8f }
            c.drawLine(margin, pageH - 36f, pageW - margin, pageH - 36f, linePaint)
            val fp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = subColor; textSize = 8.5f }
            c.drawText("${doc.title.take(46)}  ·  Page $num", margin, pageH - 21f, fp)
        }
        paintPageBg(canvas)
        var y = margin

        fun ensureSpace(needed: Float) {
            if (y + needed > pageH - 54f) {
                drawFooter(canvas, pageNum)
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                paintPageBg(canvas)
                y = margin
            }
        }

        // Header banner
        val titleLayout = makeStaticLayout(doc.title, contentW - 32, 20f, inkColor, true, align)
        val subLayout = if (doc.subtitle.isNotBlank()) {
            makeStaticLayout(doc.subtitle, contentW - 32, 11f, subColor, false, align)
        } else null
        val bannerH = 26f + titleLayout.height + (subLayout?.height?.plus(8f) ?: 0f) + 24f
        val rectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceColor }
        canvas.drawRoundRect(RectF(margin, y, pageW - margin, y + bannerH), 10f, 10f, rectPaint)
        val topBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        canvas.drawRect(margin, y, pageW - margin, y + 4f, topBar)
        var hy = y + 16f
        if (doc.categoryTag.isNotBlank()) {
            val tagL = makeStaticLayout(doc.categoryTag.uppercase(Locale.US), contentW - 32, 8f, accentColor, true, align)
            drawLayout(canvas, tagL, margin + 16f, hy)
            hy += tagL.height + 4f
        }
        drawLayout(canvas, titleLayout, margin + 16f, hy)
        hy += titleLayout.height + 6f
        subLayout?.let {
            drawLayout(canvas, it, margin + 16f, hy)
            hy += it.height + 6f
        }
        y += bannerH + 18f

        doc.docBlocks.forEach { block ->
            when (block.type) {
                OfficeBlockType.HEADING_1 -> {
                    val l = makeStaticLayout(block.text, contentW, 14.5f, accentColor, true, align)
                    ensureSpace(l.height + 20f)
                    y += 8f
                    drawLayout(canvas, l, margin, y)
                    y += l.height + 4f
                    val p = Paint().apply { color = borderColor; strokeWidth = 0.8f }
                    canvas.drawLine(margin, y, pageW - margin, y, p)
                    y += 10f
                }
                OfficeBlockType.HEADING_2 -> {
                    val l = makeStaticLayout(block.text, contentW, 12f, inkColor, true, align)
                    ensureSpace(l.height + 14f)
                    y += 4f
                    drawLayout(canvas, l, margin, y)
                    y += l.height + 6f
                }
                OfficeBlockType.PARAGRAPH -> {
                    val l = makeStaticLayout(block.text, contentW, 10f, inkColor, block.isBold, align)
                    ensureSpace(l.height + 10f)
                    drawLayout(canvas, l, margin, y)
                    y += l.height + 9f
                }
                OfficeBlockType.BULLET_LIST -> {
                    if (block.text.isNotBlank()) {
                        val hl = makeStaticLayout(block.text, contentW, 10.5f, inkColor, true, align)
                        ensureSpace(hl.height + 8f)
                        drawLayout(canvas, hl, margin, y)
                        y += hl.height + 5f
                    }
                    block.items.forEach { item ->
                        val l = makeStaticLayout("•  $item", contentW - 14, 9.8f, inkColor, false, align)
                        ensureSpace(l.height + 6f)
                        drawLayout(canvas, l, margin + 7f, y)
                        y += l.height + 5f
                    }
                    y += 5f
                }
                OfficeBlockType.CALLOUT -> {
                    val txt = if (block.subtext.isNotBlank()) "${block.subtext}: ${block.text}" else block.text
                    val l = makeStaticLayout(txt, contentW - 28, 9.8f, inkColor, false, align)
                    val boxH = l.height + 18f
                    ensureSpace(boxH + 12f)
                    canvas.drawRoundRect(RectF(margin, y, pageW - margin, y + boxH), 8f, 8f, rectPaint)
                    if (doc.isArabic) {
                        canvas.drawRect(pageW - margin - 3.5f, y, pageW - margin, y + boxH, topBar)
                    } else {
                        canvas.drawRect(margin, y, margin + 3.5f, y + boxH, topBar)
                    }
                    drawLayout(canvas, l, margin + 14f, y + 9f)
                    y += boxH + 12f
                }
                OfficeBlockType.KPI_ROW -> {
                    val ms = block.metrics.take(4)
                    if (ms.isNotEmpty()) {
                        val cardH = 56f
                        ensureSpace(cardH + 12f)
                        val gap = 8f
                        val cardW = (contentW - gap * (ms.size - 1)) / ms.size
                        ms.forEachIndexed { i, m ->
                            val x = margin + i * (cardW + gap)
                            canvas.drawRoundRect(RectF(x, y, x + cardW, y + cardH), 8f, 8f, rectPaint)
                            val ll = makeStaticLayout(m.label, (cardW - 14).toInt(), 7.8f, subColor, false, align)
                            val vl = makeStaticLayout(m.value, (cardW - 14).toInt(), 14f, accentColor, true, align)
                            drawLayout(canvas, ll, x + 7f, y + 9f)
                            drawLayout(canvas, vl, x + 7f, y + 24f)
                        }
                        y += cardH + 12f
                    }
                }
                OfficeBlockType.TABLE -> {
                    val headers = block.tableHeaders
                    if (headers.isNotEmpty()) {
                        val colW = contentW.toFloat() / headers.size
                        val rowH = 24f
                        ensureSpace(rowH * 2 + 12f)
                        canvas.drawRect(margin, y, pageW - margin, y + rowH, topBar)
                        headers.forEachIndexed { c, h ->
                            val hl = makeStaticLayout(h, (colW - 10).toInt().coerceAtLeast(24), 8.5f, Color.WHITE, true, align)
                            drawLayout(canvas, hl, margin + c * colW + 5f, y + 6f)
                        }
                        y += rowH
                        val borderP = Paint().apply { color = borderColor; style = Paint.Style.STROKE; strokeWidth = 0.6f }
                        block.tableRows.forEachIndexed { rIdx, row ->
                            ensureSpace(rowH + 4f)
                            if (rIdx % 2 == 1) {
                                canvas.drawRect(margin, y, pageW - margin, y + rowH, rectPaint)
                            }
                            canvas.drawRect(margin, y, pageW - margin, y + rowH, borderP)
                            headers.indices.forEach { c ->
                                val cell = row.getOrNull(c).orEmpty()
                                val cl = makeStaticLayout(cell, (colW - 10).toInt().coerceAtLeast(24), 8.5f, inkColor, false, align)
                                drawLayout(canvas, cl, margin + c * colW + 5f, y + 6f)
                            }
                            y += rowH
                        }
                        y += 12f
                    }
                }
                OfficeBlockType.DIVIDER -> {
                    ensureSpace(16f)
                    val p = Paint().apply { color = borderColor; strokeWidth = 0.8f }
                    canvas.drawLine(margin, y + 6f, pageW - margin, y + 6f, p)
                    y += 14f
                }
                OfficeBlockType.SIGNATURE -> {
                    ensureSpace(46f)
                    y += 12f
                    val p = Paint().apply { color = borderColor; strokeWidth = 0.9f }
                    canvas.drawLine(margin, y, margin + 180f, y, p)
                    y += 6f
                    val nl = makeStaticLayout(block.text, contentW, 10.5f, inkColor, true, align)
                    drawLayout(canvas, nl, margin, y)
                    y += nl.height + 2f
                    if (block.subtext.isNotBlank()) {
                        val sl = makeStaticLayout(block.subtext, contentW, 9f, subColor, false, align)
                        drawLayout(canvas, sl, margin, y)
                        y += sl.height + 8f
                    }
                }
            }
        }
        drawFooter(canvas, pageNum)
        pdf.finishPage(page)
    }

    private fun renderExcelPdf(pdf: PdfDocument, doc: OfficeWorkspaceDocument) {
        val pageW = 842 // A4 landscape
        val pageH = 595
        val margin = 36f
        val contentW = pageW - margin * 2
        val t = doc.theme
        val accentColor = parseHexColor(if (t.isDarkCanvas) "18181B" else t.accentHex)
        val zebraColor = parseHexColor(if (t.isDarkCanvas) "F4F4F6" else t.surfaceHex)
        val borderColor = parseHexColor(if (t.isDarkCanvas) "D4D4D8" else t.borderHex)
        val inkColor = Color.parseColor("#111113")
        val subColor = Color.parseColor("#55555C")
        val align = if (doc.isArabic) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL

        val headerPaint = Paint().apply { color = accentColor }
        val zebraPaint = Paint().apply { color = zebraColor }
        val borderPaint = Paint().apply { color = borderColor; style = Paint.Style.STROKE; strokeWidth = 0.6f }

        doc.sheets.forEachIndexed { sIdx, sheet ->
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, sIdx + 1).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)
            val titleL = makeStaticLayout("${doc.title}  —  ${sheet.name}", contentW.toInt(), 15f, inkColor, true, align)
            drawLayout(c, titleL, margin, margin)
            var y = margin + titleL.height + 14f

            val cols = sheet.headers.size.coerceAtLeast(1)
            val colW = contentW / cols
            val rowH = 23f
            c.drawRect(margin, y, pageW - margin, y + rowH, headerPaint)
            sheet.headers.forEachIndexed { ci, h ->
                val hl = makeStaticLayout(h, (colW - 8).toInt().coerceAtLeast(24), 8.8f, Color.WHITE, true, align)
                drawLayout(c, hl, margin + ci * colW + 4f, y + 6f)
            }
            y += rowH
            sheet.rows.forEachIndexed { ri, _ ->
                if (y + rowH > pageH - 36f) return@forEachIndexed
                if (ri % 2 == 1) c.drawRect(margin, y, pageW - margin, y + rowH, zebraPaint)
                c.drawRect(margin, y, pageW - margin, y + rowH, borderPaint)
                for (ci in 0 until cols) {
                    val eval = OfficeFormulaEngine.evaluateCell(sheet, ri, ci)
                    val cellAlign = if (eval.numeric != null && ci > 0) Layout.Alignment.ALIGN_OPPOSITE else align
                    val cl = makeStaticLayout(eval.display, (colW - 8).toInt().coerceAtLeast(24), 8.6f, inkColor, eval.isFormula, cellAlign)
                    drawLayout(c, cl, margin + ci * colW + 4f, y + 6f)
                }
                y += rowH
            }
            val fp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = subColor; textSize = 8f }
            c.drawText("Dune Office Studio  ·  ${sheet.name}  (${sIdx + 1}/${doc.sheets.size})", margin, pageH - 18f, fp)
            pdf.finishPage(page)
        }
    }

    private fun renderSlidesPdf(pdf: PdfDocument, doc: OfficeWorkspaceDocument) {
        val pageW = 960 // 16:9 widescreen
        val pageH = 540
        val t = doc.theme
        val bgColor = parseHexColor(t.pageBgHex)
        val surfaceColor = parseHexColor(t.surfaceHex)
        val inkColor = parseHexColor(t.primaryInkHex)
        val subColor = parseHexColor(t.secondaryInkHex)
        val accentColor = parseHexColor(t.accentHex)
        val align = if (doc.isArabic) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL

        val surfPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceColor }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }

        doc.slides.forEachIndexed { idx, slide ->
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create())
            val c = page.canvas
            c.drawColor(bgColor)
            c.drawRect(0f, 0f, pageW.toFloat(), 6f, accentPaint)

            if (slide.layout == OfficeSlideLayout.TITLE_COVER || slide.layout == OfficeSlideLayout.QUOTE_CLOSING) {
                val ctr = slide.layout == OfficeSlideLayout.QUOTE_CLOSING
                val a = if (ctr) Layout.Alignment.ALIGN_CENTER else align
                c.drawRoundRect(RectF(56f, 74f, pageW - 56f, pageH - 74f), 20f, 20f, surfPaint)
                val tl = makeStaticLayout(slide.title, pageW - 190, 30f, inkColor, true, a)
                drawLayout(c, tl, 95f, 185f)
                if (slide.subtitle.isNotBlank()) {
                    val sl = makeStaticLayout(slide.subtitle, pageW - 190, 15f, subColor, false, a)
                    drawLayout(c, sl, 95f, 195f + tl.height + 14f)
                }
            } else {
                val kl = makeStaticLayout(slide.kicker.uppercase(Locale.US), pageW - 112, 9.5f, subColor, true, align)
                drawLayout(c, kl, 56f, 40f)
                val tl = makeStaticLayout(slide.title, pageW - 112, 23f, inkColor, true, align)
                drawLayout(c, tl, 56f, 60f)
                c.drawRoundRect(RectF(56f, 146f, pageW - 56f, pageH - 64f), 16f, 16f, surfPaint)
                when (slide.layout) {
                    OfficeSlideLayout.KPI_METRICS -> {
                        val ms = slide.metrics.take(4)
                        val cw = (pageW - 160f) / ms.size.coerceAtLeast(1)
                        ms.forEachIndexed { i, m ->
                            val x = 80f + i * cw
                            drawLayout(c, makeStaticLayout(m.label, (cw - 20).toInt(), 11f, subColor, true, align), x, 200f)
                            drawLayout(c, makeStaticLayout(m.value, (cw - 20).toInt(), 26f, accentColor, true, align), x, 240f)
                            if (m.delta.isNotBlank()) {
                                drawLayout(c, makeStaticLayout(m.delta, (cw - 20).toInt(), 10.5f, subColor, false, align), x, 290f)
                            }
                        }
                    }
                    OfficeSlideLayout.CHART_BARS -> {
                        val bars = slide.chartBars.take(6)
                        val maxV = (bars.maxOfOrNull { it.value } ?: 1.0).coerceAtLeast(0.01)
                        bars.forEachIndexed { i, b ->
                            val y = 180f + i * 44f
                            drawLayout(c, makeStaticLayout(b.label, 170, 11.5f, inkColor, true, align), 82f, y)
                            val w = ((pageW - 390f) * (b.value / maxV).coerceIn(0.06, 1.0)).toFloat()
                            c.drawRoundRect(RectF(270f, y + 3f, 270f + w, y + 21f), 7f, 7f, accentPaint)
                            drawLayout(c, makeStaticLayout(b.displayValue, 90, 11f, subColor, true, Layout.Alignment.ALIGN_OPPOSITE), pageW - 170f, y)
                        }
                    }
                    OfficeSlideLayout.TWO_COLUMN -> {
                        val halfW = (pageW - 190) / 2
                        drawLayout(c, makeStaticLayout(slide.leftColumnTitle, halfW, 14f, accentColor, true, align), 84f, 174f)
                        drawLayout(c, makeStaticLayout(slide.leftColumnItems.joinToString("\n\n") { "•  $it" }, halfW, 12f, inkColor, false, align), 84f, 212f)
                        drawLayout(c, makeStaticLayout(slide.rightColumnTitle, halfW, 14f, accentColor, true, align), pageW / 2f + 16f, 174f)
                        drawLayout(c, makeStaticLayout(slide.rightColumnItems.joinToString("\n\n") { "•  $it" }, halfW, 12f, inkColor, false, align), pageW / 2f + 16f, 212f)
                    }
                    else -> {
                        val body = slide.bullets.mapIndexed { i, b ->
                            if (slide.layout == OfficeSlideLayout.AGENDA) "${String.format(Locale.US, "%02d", i + 1)}   $b" else "•  $b"
                        }.joinToString("\n\n")
                        drawLayout(c, makeStaticLayout(body, pageW - 170, 14f, inkColor, false, align), 84f, 182f)
                    }
                }
            }
            val fp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = subColor; textSize = 9.5f }
            c.drawText(doc.title.take(54), 56f, pageH - 24f, fp)
            c.drawText("${idx + 1} / ${doc.slides.size}", pageW - 96f, pageH - 24f, fp)
            pdf.finishPage(page)
        }
    }

    private fun makeStaticLayout(
        text: String,
        widthPx: Int,
        sizePx: Float,
        color: Int,
        bold: Boolean,
        alignment: Layout.Alignment
    ): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = sizePx
            this.typeface = if (bold) Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) else Typeface.SANS_SERIF
        }
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(32))
            .setAlignment(alignment)
            .setLineSpacing(2.5f, 1.15f)
            .setIncludePad(false)
            .build()
    }

    private fun drawLayout(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun parseHexColor(hex: String): Int =
        runCatching { Color.parseColor("#${hex.trimStart('#')}") }.getOrDefault(Color.WHITE)

    // -------------------------------------------------------------------------
    // 5. CSV (UTF-8 BOM) & MARKDOWN
    // -------------------------------------------------------------------------

    fun exportCsv(out: OutputStream, doc: OfficeWorkspaceDocument) {
        val sheet = doc.activeSheet() ?: doc.sheets.firstOrNull()
        val csv = buildString {
            // UTF-8 BOM ensures Microsoft Excel renders Arabic & Unicode cleanly
            append('\uFEFF')
            if (sheet != null) {
                appendLine(sheet.headers.joinToString(",") { csvCell(it) })
                sheet.rows.forEachIndexed { rIdx, _ ->
                    val line = sheet.headers.indices.joinToString(",") { cIdx ->
                        val eval = OfficeFormulaEngine.evaluateCell(sheet, rIdx, cIdx)
                        csvCell(eval.display)
                    }
                    appendLine(line)
                }
            }
        }
        out.write(csv.toByteArray(Charsets.UTF_8))
        out.flush()
    }

    private fun csvCell(v: String): String {
        val needsQuote = v.contains(',') || v.contains('"') || v.contains('\n') || v.contains('\r')
        return if (needsQuote) "\"${v.replace("\"", "\"\"")}\"" else v
    }

    fun exportMarkdown(doc: OfficeWorkspaceDocument): String = buildString {
        appendLine("# ${doc.title}")
        if (doc.subtitle.isNotBlank()) appendLine("*${doc.subtitle}*")
        appendLine()
        when (doc.type) {
            OfficeDocType.WORD_DOCX -> {
                doc.docBlocks.forEach { b ->
                    when (b.type) {
                        OfficeBlockType.HEADING_1 -> appendLine("## ${b.text}\n")
                        OfficeBlockType.HEADING_2 -> appendLine("### ${b.text}\n")
                        OfficeBlockType.PARAGRAPH -> appendLine("${b.text}\n")
                        OfficeBlockType.BULLET_LIST -> {
                            if (b.text.isNotBlank()) appendLine("**${b.text}**")
                            b.items.forEach { appendLine("- $it") }
                            appendLine()
                        }
                        OfficeBlockType.CALLOUT -> appendLine("> **${b.subtext.ifBlank { "Note" }}:** ${b.text}\n")
                        OfficeBlockType.KPI_ROW -> {
                            appendLine(b.metrics.joinToString(" | ") { "**${it.label}:** ${it.value}" })
                            appendLine()
                        }
                        OfficeBlockType.TABLE -> {
                            if (b.tableHeaders.isNotEmpty()) {
                                appendLine("| " + b.tableHeaders.joinToString(" | ") + " |")
                                appendLine("| " + b.tableHeaders.joinToString(" | ") { "---" } + " |")
                                b.tableRows.forEach { r ->
                                    appendLine("| " + b.tableHeaders.indices.joinToString(" | ") { r.getOrNull(it).orEmpty() } + " |")
                                }
                                appendLine()
                            }
                        }
                        OfficeBlockType.DIVIDER -> appendLine("---\n")
                        OfficeBlockType.SIGNATURE -> appendLine("---\n**${b.text}**  \n${b.subtext}\n")
                    }
                }
            }
            OfficeDocType.EXCEL_XLSX -> {
                doc.sheets.forEach { s ->
                    appendLine("## ${s.name}\n")
                    appendLine("| " + s.headers.joinToString(" | ") + " |")
                    appendLine("| " + s.headers.joinToString(" | ") { "---" } + " |")
                    s.rows.forEachIndexed { rIdx, _ ->
                        val cells = s.headers.indices.map { cIdx ->
                            OfficeFormulaEngine.evaluateCell(s, rIdx, cIdx).display
                        }
                        appendLine("| " + cells.joinToString(" | ") + " |")
                    }
                    appendLine()
                }
            }
            OfficeDocType.SLIDES_PPTX -> {
                doc.slides.forEachIndexed { i, s ->
                    appendLine("## Slide ${i + 1}: ${s.title}")
                    if (s.subtitle.isNotBlank()) appendLine("*${s.subtitle}*")
                    s.bullets.forEach { appendLine("- $it") }
                    s.metrics.forEach { appendLine("- **${it.label}:** ${it.value} ${it.delta}".trim()) }
                    s.chartBars.forEach { appendLine("- ${it.label}: **${it.displayValue}**") }
                    if (s.speakerNotes.isNotBlank()) appendLine("\n> Notes: ${s.speakerNotes}")
                    appendLine("\n---\n")
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun buildCorePropsXml(title: String, author: String, description: String): String {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties"
                   xmlns:dc="http://purl.org/dc/elements/1.1/"
                   xmlns:dcterms="http://purl.org/dc/terms/"
                   xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
  <dc:title>${xmlEscape(title)}</dc:title>
  <dc:creator>${xmlEscape(author.ifBlank { "Dune Studio" })}</dc:creator>
  <dc:description>${xmlEscape(description)}</dc:description>
  <dcterms:created xsi:type="dcterms:W3CDTF">$iso</dcterms:created>
  <dcterms:modified xsi:type="dcterms:W3CDTF">$iso</dcterms:modified>
</cp:coreProperties>"""
    }

    private fun writeZipXmlEntries(out: OutputStream, entries: Map<String, String>) {
        ZipOutputStream(out).use { zos ->
            entries.forEach { (path, xml) ->
                zos.putNextEntry(ZipEntry(path))
                zos.write(xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            zos.finish()
        }
    }

    private fun xmlEscape(raw: String): String = buildString(raw.length + 12) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> {
                    val code = ch.code
                    if (code == 0x09 || code == 0x0A || code == 0x0D || code >= 0x20) {
                        append(ch)
                    }
                }
            }
        }
    }
}
