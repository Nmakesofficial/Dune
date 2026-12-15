package com.example.data

import com.example.model.DevAgentProject
import com.example.model.DevFileItem
import com.example.model.GeneratedFileAttachment
import com.example.model.HighlightTone
import com.example.model.KnowledgeFact
import com.example.model.KnowledgePanelData
import com.example.model.OfficeBlockType
import com.example.model.OfficeDocBlock
import com.example.model.OfficeDocType
import com.example.model.OfficeMetricItem
import com.example.model.OfficeSheet
import com.example.model.OfficeSlide
import com.example.model.OfficeSlideLayout
import com.example.model.OfficeThemePreset
import com.example.model.OfficeWorkspaceDocument
import com.example.model.PaperParagraph
import com.example.model.SciencePaperData
import com.example.model.SellerListingData
import com.example.model.SheetColumnFormat
import com.example.model.StoryPaperData
import com.google.firebase.ai.type.Schema
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Strict Firebase AI Logic `Schema.obj(...)` schemas and direct `JSONObject` mappers
 * so Gemini seamlessly powers EVERY rich visual display mode in Dune.
 */
object GeminiSchemas {

    /** Output of the AI reply-mode router: which presentation (if any) best serves the user's message. */
    val replyRouteSchema: Schema = Schema.obj(
        properties = mapOf(
            "mode" to Schema.enumeration(
                listOf(
                    "CHAT", "SCIENCE", "PAPER", "MARKET", "DEV_AGENT", "IMAGE_GEN",
                    "SHOPPING", "SELLER_STUDIO", "KNOWLEDGE", "OFFICE_STUDIO"
                ),
                "CHAT for ordinary conversation, questions, explanations, advice, translation, short writing. " +
                    "Any other value only when the user clearly asks for that kind of rich output."
            ),
            "web" to Schema.boolean(
                "true only if a correct answer needs live or recent web information (news, today's prices, " +
                    "latest versions, recent events, unfamiliar entities); false for timeless knowledge, writing, code, math."
            )
        )
    )

    val storyPaperSchema: Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Compelling title for the reading paper / story / essay"),
            "categoryTag" to Schema.string("Short 1-2 word category label such as Essay, Story, Reflection, or مقال"),
            "paragraphs" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "text" to Schema.string("Well-written paragraph text without markdown symbols"),
                        "highlight" to Schema.enumeration(
                            listOf("NONE", "BLUE", "ROSE", "SAND", "MINT"),
                            "Use BLUE/SAND/MINT/ROSE sparingly on 1-2 standout passages, otherwise NONE"
                        ),
                        "tagLabel" to Schema.string("Optional short highlight tag", nullable = true)
                    ),
                    optionalProperties = listOf("tagLabel")
                ),
                description = "4 to 8 cohesive, rich reading paragraphs"
            )
        )
    )

    val scienceEnrichmentSchema: Schema = Schema.obj(
        properties = mapOf(
            "headlinePrimary" to Schema.string("Primary scientific headline"),
            "headlineSecondary" to Schema.string("Subtitle / taxonomy / discipline line"),
            "abstractText" to Schema.string("Detailed, accurate academic abstract (3 to 5 sentences)"),
            "keyFindings" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string("Short pin label (2-3 words)"),
                        "heading" to Schema.string("Anatomical / conceptual heading"),
                        "detail" to Schema.string("Accurate scientific explanation (2-3 sentences)")
                    )
                ),
                description = "3 to 4 structured pin explanations for the specimen / topic"
            ),
            "references" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 relevant scholarly reference topics or sources"
            )
        )
    )

    val knowledgeEnrichmentSchema: Schema = Schema.obj(
        properties = mapOf(
            "subtitle" to Schema.string("Concise descriptor line"),
            "summary" to Schema.string("Accurate, clear 3-4 sentence overview"),
            "highlights" to Schema.array(Schema.string(), "3 to 5 key takeaways or highlights"),
            "quickFacts" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string("Fact label"),
                        "value" to Schema.string("Fact value")
                    )
                ),
                description = "3 to 5 concise facts"
            ),
            "relatedQueries" to Schema.array(Schema.string(), "3 natural follow-up search topics")
        )
    )

    val marketInsightSchema: Schema = Schema.obj(
        properties = mapOf(
            "signal" to Schema.enumeration(listOf("BUY", "ACCUMULATE", "HOLD", "WATCH")),
            "signalHeadline" to Schema.string("Short objective market posture headline"),
            "signalRationale" to Schema.string("Concise 3-4 sentence analytical commentary grounded strictly in the provided quote metrics, including a brief educational non-financial-advice reminder")
        )
    )

    val officeWordSchema: Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Professional document title"),
            "subtitle" to Schema.string("Concise executive subtitle"),
            "categoryTag" to Schema.string("Short category tag e.g. Report, Brief, Guide, تقرير"),
            "fileNameSlug" to Schema.string("Lowercase ASCII filename slug using underscores only, max 28 chars"),
            "summary" to Schema.string("1-2 sentence chat reply summarizing what was created in Docs"),
            "blocks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.enumeration(
                            listOf("HEADING_1", "HEADING_2", "PARAGRAPH", "BULLET_LIST", "CALLOUT", "KPI_ROW", "TABLE")
                        ),
                        "text" to Schema.string("Primary block text or heading", nullable = true),
                        "subtext" to Schema.string("Secondary text or callout note", nullable = true),
                        "items" to Schema.array(Schema.string(), "Bullet items when type is BULLET_LIST", nullable = true),
                        "tableHeaders" to Schema.array(Schema.string(), "Column headers when type is TABLE", nullable = true),
                        "tableRows" to Schema.array(
                            Schema.array(Schema.string()),
                            "Rows of cell strings when type is TABLE",
                            nullable = true
                        ),
                        "metrics" to Schema.array(
                            Schema.obj(
                                properties = mapOf(
                                    "label" to Schema.string("Metric label"),
                                    "value" to Schema.string("Metric value"),
                                    "delta" to Schema.string("Optional trend delta", nullable = true)
                                ),
                                optionalProperties = listOf("delta")
                            ),
                            description = "2-3 metrics when type is KPI_ROW",
                            nullable = true
                        )
                    ),
                    optionalProperties = listOf("text", "subtext", "items", "tableHeaders", "tableRows", "metrics")
                ),
                description = "6 to 12 well-structured document blocks"
            )
        )
    )

    val officeExcelSchema: Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Workbook title"),
            "subtitle" to Schema.string("Brief workbook description"),
            "fileNameSlug" to Schema.string("Lowercase ASCII slug with underscores only, max 28 chars"),
            "summary" to Schema.string("1-2 sentence chat reply summarizing the created spreadsheet"),
            "sheets" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string("Short worksheet tab name"),
                        "headers" to Schema.array(Schema.string(), "3 to 6 column headers"),
                        "formats" to Schema.array(
                            Schema.enumeration(listOf("TEXT", "NUMBER", "CURRENCY_USD", "PERCENT")),
                            "Column format matching each header"
                        ),
                        "rows" to Schema.array(
                            Schema.array(Schema.string()),
                            "5 to 12 rows matching header count; formulas like =SUM(B2:B6) are supported"
                        ),
                        "summaryNote" to Schema.string("Short footer note explaining formulas or assumptions")
                    )
                ),
                description = "1 to 2 rich worksheets"
            )
        )
    )

    val officeSlidesSchema: Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Presentation deck title"),
            "subtitle" to Schema.string("Presentation deck subtitle"),
            "fileNameSlug" to Schema.string("Lowercase ASCII slug with underscores only, max 28 chars"),
            "summary" to Schema.string("1-2 sentence chat reply summarizing the created presentation"),
            "slides" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "layout" to Schema.enumeration(
                            listOf("TITLE_COVER", "AGENDA", "CONTENT_BULLETS", "TWO_COLUMN", "KPI_METRICS", "QUOTE_CLOSING")
                        ),
                        "kicker" to Schema.string("Short top eyebrow label", nullable = true),
                        "title" to Schema.string("Slide headline"),
                        "subtitle" to Schema.string("Slide subtitle or closing message", nullable = true),
                        "bullets" to Schema.array(Schema.string(), "3-5 concise bullets", nullable = true),
                        "leftTitle" to Schema.string("Left column heading for TWO_COLUMN", nullable = true),
                        "leftItems" to Schema.array(Schema.string(), "Left column items", nullable = true),
                        "rightTitle" to Schema.string("Right column heading for TWO_COLUMN", nullable = true),
                        "rightItems" to Schema.array(Schema.string(), "Right column items", nullable = true),
                        "speakerNotes" to Schema.string("Short presenter speaker notes", nullable = true)
                    ),
                    optionalProperties = listOf("kicker", "subtitle", "bullets", "leftTitle", "leftItems", "rightTitle", "rightItems", "speakerNotes")
                ),
                description = "5 to 8 structured widescreen slides starting with TITLE_COVER and ending with QUOTE_CLOSING"
            )
        )
    )

    val devAgentSchema: Schema = Schema.obj(
        properties = mapOf(
            "projectName" to Schema.string("Short project name"),
            "stackLabel" to Schema.string("Tech stack label e.g. Kotlin + Compose, HTML/CSS/JS, Python FastAPI"),
            "summary" to Schema.string("Clear 2-3 sentence summary explaining what was built"),
            "cliCommand" to Schema.string("Single command to run or test the project"),
            "files" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "path" to Schema.string("Relative file path such as index.html or src/Main.kt"),
                        "language" to Schema.string("Language tag e.g. kotlin, html, css, js, python, json"),
                        "content" to Schema.string("Complete, clean, runnable source file content")
                    )
                ),
                description = "2 to 5 complete project files"
            ),
            "editSteps" to Schema.array(Schema.string(), "3 to 5 brief step labels describing files created")
        )
    )

    val sellerListingSchema: Schema = Schema.obj(
        properties = mapOf(
            "productName" to Schema.string("High-converting SEO product title"),
            "description" to Schema.string("Polished persuasive e-commerce product description (3-5 sentences)"),
            "tags" to Schema.array(Schema.string(), "5 to 7 relevant storefront SEO tags")
        )
    )

    val officeEditSummarySchema: Schema = Schema.obj(
        properties = mapOf(
            "changeSummary" to Schema.string("1 sentence summary of the edit applied"),
            "updatedTitle" to Schema.string("Updated document title"),
            "updatedSubtitle" to Schema.string("Updated document subtitle"),
            "appendBlocks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.enumeration(listOf("HEADING_2", "PARAGRAPH", "BULLET_LIST", "CALLOUT")),
                        "text" to Schema.string("Block text", nullable = true),
                        "subtext" to Schema.string("Optional callout note", nullable = true),
                        "items" to Schema.array(Schema.string(), "Bullet items", nullable = true)
                    ),
                    optionalProperties = listOf("text", "subtext", "items")
                ),
                description = "New blocks or revised content blocks to apply",
                nullable = true
            ),
            "replaceAllWordBlocks" to Schema.boolean("True when rewriting/translating/summarizing the entire Word document"),
            "newSlideTitle" to Schema.string("Optional new slide title if document is SLIDES_PPTX", nullable = true),
            "newSlideBullets" to Schema.array(Schema.string(), "Bullets for the new slide", nullable = true),
            "newSheetNote" to Schema.string("Optional updated summary note if document is EXCEL_XLSX", nullable = true),
            "newSheetRows" to Schema.array(Schema.array(Schema.string()), "Optional rows to add to active sheet", nullable = true)
        ),
        optionalProperties = listOf("appendBlocks", "newSlideTitle", "newSlideBullets", "newSheetNote", "newSheetRows")
    )

    fun parseStoryPaper(jsonString: String, isArabic: Boolean): StoryPaperData {
        val obj = JSONObject(jsonString)
        val dateFormat = SimpleDateFormat(
            if (isArabic) "d MMMM yyyy" else "MMMM d yyyy",
            if (isArabic) Locale.forLanguageTag("ar") else Locale.US
        )
        val rawParagraphs = obj.optJSONArray("paragraphs") ?: JSONArray()
        val paragraphs = buildList {
            for (i in 0 until rawParagraphs.length()) {
                val p = rawParagraphs.optJSONObject(i) ?: continue
                val text = p.optString("text").trim()
                if (text.isEmpty()) continue
                val tone = HighlightTone.entries.firstOrNull { it.name == p.optString("highlight") }
                    ?: HighlightTone.NONE
                val tag = p.optString("tagLabel").takeIf { it.isNotBlank() && it != "null" }
                add(PaperParagraph(id = UUID.randomUUID().toString(), text = text, highlight = tone, tagLabel = tag))
            }
        }.ifEmpty {
            listOf(PaperParagraph(id = UUID.randomUUID().toString(), text = obj.optString("title", "Dune Paper")))
        }
        return StoryPaperData(
            id = UUID.randomUUID().toString(),
            dateLabel = dateFormat.format(Date()),
            title = obj.optString("title").ifBlank { if (isArabic) "ورقة قراءة" else "Reading Paper" },
            categoryTag = obj.optString("categoryTag").ifBlank { if (isArabic) "مقال" else "Paper" },
            paragraphs = paragraphs,
            isArabic = isArabic
        )
    }

    fun enrichSciencePaper(base: SciencePaperData, jsonString: String): SciencePaperData {
        val obj = JSONObject(jsonString)
        val findings = obj.optJSONArray("keyFindings")
        val updatedPins = if (findings != null && findings.length() > 0) {
            val coords = listOf(0.28f to 0.34f, 0.66f to 0.30f, 0.44f to 0.64f, 0.74f to 0.68f)
            buildList {
                for (i in 0 until findings.length().coerceAtMost(4)) {
                    val item = findings.optJSONObject(i) ?: continue
                    val (x, y) = base.pins.getOrNull(i)?.let { it.xFraction to it.yFraction } ?: coords[i % coords.size]
                    add(
                        com.example.model.SpecimenPin(
                            index = i + 1,
                            code = "0${i + 1}",
                            xFraction = x,
                            yFraction = y,
                            label = item.optString("label").ifBlank { "Point ${i + 1}" },
                            heading = item.optString("heading").ifBlank { item.optString("label") },
                            detail = item.optString("detail").trim()
                        )
                    )
                }
            }.ifEmpty { base.pins }
        } else {
            base.pins
        }
        val refs = obj.optJSONArray("references")?.toStringList().orEmpty().ifEmpty { base.references }
        return base.copy(
            headlinePrimary = obj.optString("headlinePrimary").ifBlank { base.headlinePrimary },
            headlineSecondary = obj.optString("headlineSecondary").ifBlank { base.headlineSecondary },
            abstractText = obj.optString("abstractText").ifBlank { base.abstractText },
            pins = updatedPins,
            references = refs,
            isLiveSearch = true
        )
    }

    fun enrichKnowledgePanel(base: KnowledgePanelData, jsonString: String): KnowledgePanelData {
        val obj = JSONObject(jsonString)
        val factsArr = obj.optJSONArray("quickFacts")
        val parsedFacts = buildList {
            if (factsArr != null) {
                for (i in 0 until factsArr.length()) {
                    val f = factsArr.optJSONObject(i) ?: continue
                    val label = f.optString("label").trim()
                    val value = f.optString("value").trim()
                    if (label.isNotEmpty() && value.isNotEmpty()) {
                        add(KnowledgeFact(label = label, value = value))
                    }
                }
            }
        }
        val highlights = obj.optJSONArray("highlights")?.toStringList().orEmpty()
        val related = obj.optJSONArray("relatedQueries")?.toStringList().orEmpty()
        return base.copy(
            subtitle = obj.optString("subtitle").ifBlank { base.subtitle },
            summary = obj.optString("summary").ifBlank { base.summary },
            quickFacts = parsedFacts.ifEmpty { base.quickFacts },
            highlights = highlights.ifEmpty { base.highlights },
            relatedQueries = related.ifEmpty { base.relatedQueries },
            isLiveSearch = true
        )
    }

    fun parseOfficeWordDocument(jsonString: String, isArabic: Boolean): OfficeWorkspaceDocument {
        val obj = JSONObject(jsonString)
        val title = obj.optString("title").ifBlank { if (isArabic) "مستند جديد" else "New Document" }
        val subtitle = obj.optString("subtitle").trim()
        val slug = sanitizeSlug(obj.optString("fileNameSlug"), "dune_document")
        val summary = obj.optString("summary").ifBlank {
            if (isArabic) "تم إنشاء المستند «$title» ويمكنك فتحه وتعديله وتصديره بصيغة DOCX أو PDF."
            else "Created \"$title\". Tap below to open, edit, or export as DOCX or PDF."
        }
        val rawBlocks = obj.optJSONArray("blocks") ?: JSONArray()
        val blocks = parseDocBlocks(rawBlocks)
        return OfficeWorkspaceDocument(
            id = UUID.randomUUID().toString(),
            type = OfficeDocType.WORD_DOCX,
            title = title,
            subtitle = subtitle,
            fileNameSlug = slug,
            dateLabel = formatDate(isArabic),
            categoryTag = obj.optString("categoryTag").ifBlank { if (isArabic) "مستند" else "Document" },
            summary = summary,
            theme = OfficeThemePreset.EDITORIAL_LIGHT,
            isArabic = isArabic,
            buildSteps = if (isArabic) {
                listOf("تحليل الموضوع بصياغة Symphony", "تنسيق الفقرات والعناوين والجداول", "تجهيز ملف $slug.docx للتصدير")
            } else {
                listOf("Drafting structured content with Symphony", "Formatting sections, bullets & tables", "Packaging native $slug.docx workspace")
            },
            aiActivityLog = listOf(if (isArabic) "تم الإنشاء بواسطة Symphony" else "Generated with Symphony"),
            docBlocks = blocks.ifEmpty {
                listOf(OfficeDocBlock(id = UUID.randomUUID().toString(), type = OfficeBlockType.PARAGRAPH, text = summary))
            }
        )
    }

    fun parseOfficeExcelDocument(jsonString: String, isArabic: Boolean): OfficeWorkspaceDocument {
        val obj = JSONObject(jsonString)
        val title = obj.optString("title").ifBlank { if (isArabic) "جدول بيانات" else "Spreadsheet" }
        val subtitle = obj.optString("subtitle").trim()
        val slug = sanitizeSlug(obj.optString("fileNameSlug"), "dune_sheet")
        val summary = obj.optString("summary").ifBlank {
            if (isArabic) "تم إنشاء جدول البيانات «$title» جاهزاً للتعديل والتصدير بصيغة XLSX."
            else "Created spreadsheet \"$title\" ready to edit or export as XLSX."
        }
        val rawSheets = obj.optJSONArray("sheets") ?: JSONArray()
        val sheets = buildList {
            for (i in 0 until rawSheets.length()) {
                val s = rawSheets.optJSONObject(i) ?: continue
                val headers = s.optJSONArray("headers")?.toStringList().orEmpty()
                if (headers.isEmpty()) continue
                val formats = s.optJSONArray("formats")?.toStringList().orEmpty().map { raw ->
                    SheetColumnFormat.entries.firstOrNull { it.name == raw } ?: SheetColumnFormat.TEXT
                }
                val paddedFormats = List(headers.size) { idx -> formats.getOrElse(idx) { SheetColumnFormat.TEXT } }
                val rawRows = s.optJSONArray("rows") ?: JSONArray()
                val rows = buildList {
                    for (r in 0 until rawRows.length()) {
                        val rowArr = rawRows.optJSONArray(r) ?: continue
                        val cells = rowArr.toStringList()
                        add(List(headers.size) { c -> cells.getOrElse(c) { "" } })
                    }
                }
                add(
                    OfficeSheet(
                        id = UUID.randomUUID().toString(),
                        name = s.optString("name").ifBlank { "Sheet ${i + 1}" }.take(28),
                        headers = headers,
                        rows = rows,
                        columnFormats = paddedFormats,
                        summaryNote = s.optString("summaryNote").trim()
                    )
                )
            }
        }
        return OfficeWorkspaceDocument(
            id = UUID.randomUUID().toString(),
            type = OfficeDocType.EXCEL_XLSX,
            title = title,
            subtitle = subtitle,
            fileNameSlug = slug,
            dateLabel = formatDate(isArabic),
            categoryTag = if (isArabic) "جدول" else "Workbook",
            summary = summary,
            theme = OfficeThemePreset.EXECUTIVE_SLATE,
            isArabic = isArabic,
            buildSteps = if (isArabic) {
                listOf("تصميم الأعمدة والمعادلات عبر Symphony", "تعبئة الصفوف وتنسيق القيم", "تجهيز ملف $slug.xlsx للتصدير")
            } else {
                listOf("Designing columns & formulas with Symphony", "Populating rows & formatting values", "Packaging native $slug.xlsx workbook")
            },
            aiActivityLog = listOf(if (isArabic) "تم الإنشاء بواسطة Symphony" else "Generated with Symphony"),
            sheets = sheets
        )
    }

    fun parseOfficeSlidesDocument(jsonString: String, isArabic: Boolean): OfficeWorkspaceDocument {
        val obj = JSONObject(jsonString)
        val title = obj.optString("title").ifBlank { if (isArabic) "عرض تقديمي" else "Presentation" }
        val subtitle = obj.optString("subtitle").trim()
        val slug = sanitizeSlug(obj.optString("fileNameSlug"), "dune_slides")
        val summary = obj.optString("summary").ifBlank {
            if (isArabic) "تم إعداد العرض التقديمي «$title» جاهزاً للتحرير والتصدير بصيغة PPTX."
            else "Built presentation \"$title\" ready to edit or export as PPTX."
        }
        val rawSlides = obj.optJSONArray("slides") ?: JSONArray()
        val slides = buildList {
            for (i in 0 until rawSlides.length()) {
                val s = rawSlides.optJSONObject(i) ?: continue
                val layout = OfficeSlideLayout.entries.firstOrNull { it.name == s.optString("layout") }
                    ?: if (i == 0) OfficeSlideLayout.TITLE_COVER else OfficeSlideLayout.CONTENT_BULLETS
                add(
                    OfficeSlide(
                        id = UUID.randomUUID().toString(),
                        layout = layout,
                        kicker = s.optString("kicker").cleanNull(),
                        title = s.optString("title").ifBlank { title },
                        subtitle = s.optString("subtitle").cleanNull(),
                        bullets = s.optJSONArray("bullets")?.toStringList().orEmpty(),
                        leftColumnTitle = s.optString("leftTitle").cleanNull(),
                        leftColumnItems = s.optJSONArray("leftItems")?.toStringList().orEmpty(),
                        rightColumnTitle = s.optString("rightTitle").cleanNull(),
                        rightColumnItems = s.optJSONArray("rightItems")?.toStringList().orEmpty(),
                        speakerNotes = s.optString("speakerNotes").cleanNull()
                    )
                )
            }
        }
        return OfficeWorkspaceDocument(
            id = UUID.randomUUID().toString(),
            type = OfficeDocType.SLIDES_PPTX,
            title = title,
            subtitle = subtitle,
            fileNameSlug = slug,
            dateLabel = formatDate(isArabic),
            categoryTag = if (isArabic) "عرض" else "Deck",
            summary = summary,
            theme = OfficeThemePreset.WARM_PAPER,
            isArabic = isArabic,
            buildSteps = if (isArabic) {
                listOf("بناء هيكل الشرائح بواسطة Symphony", "كتابة النقاط وملاحظات المتحدث", "تجهيز ملف $slug.pptx للتصدير")
            } else {
                listOf("Structuring slides with Symphony", "Drafting key points & speaker notes", "Packaging native $slug.pptx deck")
            },
            aiActivityLog = listOf(if (isArabic) "تم الإنشاء بواسطة Symphony" else "Generated with Symphony"),
            slides = slides
        )
    }

    fun applyOfficeEditJson(
        doc: OfficeWorkspaceDocument,
        jsonString: String
    ): Pair<OfficeWorkspaceDocument, String> {
        val obj = JSONObject(jsonString)
        val note = obj.optString("changeSummary").ifBlank {
            if (doc.isArabic) "تم تطبيق التعديل بالذكاء الاصطناعي." else "Applied AI edit."
        }
        val newTitle = obj.optString("updatedTitle").ifBlank { doc.title }
        val newSubtitle = obj.optString("updatedSubtitle").ifBlank { doc.subtitle }
        val updated = when (doc.type) {
            OfficeDocType.WORD_DOCX -> {
                val parsed = obj.optJSONArray("appendBlocks")?.let { parseDocBlocks(it) }.orEmpty()
                val replace = obj.optBoolean("replaceAllWordBlocks", false)
                val nextBlocks = when {
                    parsed.isEmpty() -> doc.docBlocks
                    replace -> parsed
                    else -> doc.docBlocks + parsed
                }
                doc.copy(title = newTitle, subtitle = newSubtitle, docBlocks = nextBlocks)
            }
            OfficeDocType.SLIDES_PPTX -> {
                val slideTitle = obj.optString("newSlideTitle").cleanNull()
                val bullets = obj.optJSONArray("newSlideBullets")?.toStringList().orEmpty()
                val nextSlides = if (slideTitle.isNotEmpty()) {
                    doc.slides + OfficeSlide(
                        id = UUID.randomUUID().toString(),
                        layout = OfficeSlideLayout.CONTENT_BULLETS,
                        kicker = if (doc.isArabic) "مضاف بالذكاء الاصطناعي" else "AI Update",
                        title = slideTitle,
                        bullets = bullets
                    )
                } else doc.slides
                doc.copy(title = newTitle, subtitle = newSubtitle, slides = nextSlides)
            }
            OfficeDocType.EXCEL_XLSX -> {
                val noteUpdate = obj.optString("newSheetNote").cleanNull()
                val newRowsArr = obj.optJSONArray("newSheetRows")
                val nextSheets = doc.sheets.mapIndexed { idx, sheet ->
                    if (idx != doc.activeSheetIndex) sheet else {
                        val addedRows = buildList {
                            if (newRowsArr != null) {
                                for (r in 0 until newRowsArr.length()) {
                                    val arr = newRowsArr.optJSONArray(r)?.toStringList().orEmpty()
                                    if (arr.isNotEmpty()) {
                                        add(List(sheet.headers.size) { c -> arr.getOrElse(c) { "" } })
                                    }
                                }
                            }
                        }
                        sheet.copy(
                            rows = sheet.rows + addedRows,
                            summaryNote = noteUpdate.ifBlank { sheet.summaryNote }
                        )
                    }
                }
                doc.copy(title = newTitle, subtitle = newSubtitle, sheets = nextSheets)
            }
        }.copy(
            version = doc.version + 1,
            updatedAtMillis = System.currentTimeMillis(),
            aiActivityLog = (doc.aiActivityLog + note).takeLast(12)
        )
        return updated to note
    }

    fun parseDevAgentProject(
        jsonString: String,
        promptNote: String,
        isArabic: Boolean
    ): Pair<DevAgentProject, List<GeneratedFileAttachment>> {
        val obj = JSONObject(jsonString)
        val projectName = obj.optString("projectName").ifBlank { "DuneProject" }
        val stackLabel = obj.optString("stackLabel").ifBlank { "Kotlin / Web" }
        val summary = obj.optString("summary").trim()
        val filesArr = obj.optJSONArray("files") ?: JSONArray()
        val files = buildList {
            for (i in 0 until filesArr.length()) {
                val f = filesArr.optJSONObject(i) ?: continue
                val path = f.optString("path").trim()
                val content = f.optString("content")
                if (path.isNotEmpty() && content.isNotBlank()) {
                    add(DevFileItem(path = path, language = f.optString("language", "text"), content = content))
                }
            }
        }
        val hasPython = files.any {
            it.path.endsWith(".py", ignoreCase = true) ||
                it.path.endsWith(".ipynb", ignoreCase = true) ||
                it.language.equals("python", ignoreCase = true)
        }
        val cliCommand = obj.optString("cliCommand").ifBlank {
            if (hasPython) "colab-mcp run main.py" else "sync to Google Drive"
        }
        val editSteps = obj.optJSONArray("editSteps")?.toStringList().orEmpty()
            .ifEmpty { files.map { "Creating ${it.path}" } }
        val project = DevAgentProject(
            id = UUID.randomUUID().toString(),
            projectName = projectName,
            stackLabel = stackLabel,
            summary = summary,
            progressPercent = 100,
            completedSteps = editSteps.size,
            totalSteps = editSteps.size,
            activeStage = if (isArabic) "جاهز للسحابة" else "Ready",
            cliCommand = cliCommand,
            apiSnippet = files.firstOrNull()?.content?.lines()?.take(12)?.joinToString("\n").orEmpty(),
            promptNote = promptNote,
            files = files,
            selectedFilePath = files.firstOrNull()?.path.orEmpty(),
            runLogs = listOf(
                "[gemini] Generated ${files.size} source file(s) ($stackLabel)",
                if (hasPython) "[colab-mcp] Ready to sync to Drive & run on Colab MCP"
                else "[drive] Ready to sync to Google Drive workspace"
            ),
            editSteps = editSteps,
            touchedFilePaths = files.map { it.path },
            isArabic = isArabic
        )
        val slug = sanitizeSlug(projectName, "dune_project")
        val zipAttachment = GeneratedFileAttachment(
            id = UUID.randomUUID().toString(),
            fileName = "$slug.zip",
            extension = "zip",
            mimeType = "application/zip",
            sizeLabel = "${(files.sumOf { it.content.length } / 1024).coerceAtLeast(1)} KB",
            badgeLabel = "ZIP",
            isZipArchive = true,
            zipEntries = files.associate { it.path to it.content }
        )
        return project to listOf(zipAttachment)
    }

    fun enrichSellerListing(base: SellerListingData, jsonString: String): SellerListingData {
        val obj = JSONObject(jsonString)
        return base.copy(
            productName = obj.optString("productName").ifBlank { base.productName },
            description = obj.optString("description").ifBlank { base.description },
            tags = obj.optJSONArray("tags")?.toStringList().orEmpty().ifEmpty { base.tags }
        )
    }

    private fun parseDocBlocks(rawBlocks: JSONArray): List<OfficeDocBlock> = buildList {
        for (i in 0 until rawBlocks.length()) {
            val b = rawBlocks.optJSONObject(i) ?: continue
            val type = OfficeBlockType.entries.firstOrNull { it.name == b.optString("type") }
                ?: OfficeBlockType.PARAGRAPH
            val metricsArr = b.optJSONArray("metrics")
            val metrics = buildList {
                if (metricsArr != null) {
                    for (m in 0 until metricsArr.length()) {
                        val mo = metricsArr.optJSONObject(m) ?: continue
                        val label = mo.optString("label").cleanNull()
                        val value = mo.optString("value").cleanNull()
                        if (label.isNotEmpty() && value.isNotEmpty()) {
                            add(OfficeMetricItem(label = label, value = value, delta = mo.optString("delta").cleanNull()))
                        }
                    }
                }
            }
            val rowsArr = b.optJSONArray("tableRows")
            val tableRows = buildList {
                if (rowsArr != null) {
                    for (r in 0 until rowsArr.length()) {
                        rowsArr.optJSONArray(r)?.toStringList()?.let { add(it) }
                    }
                }
            }
            add(
                OfficeDocBlock(
                    id = UUID.randomUUID().toString(),
                    type = type,
                    text = b.optString("text").cleanNull(),
                    subtext = b.optString("subtext").cleanNull(),
                    items = b.optJSONArray("items")?.toStringList().orEmpty(),
                    tableHeaders = b.optJSONArray("tableHeaders")?.toStringList().orEmpty(),
                    tableRows = tableRows,
                    metrics = metrics
                )
            )
        }
    }

    private fun JSONArray.toStringList(): List<String> = buildList {
        for (i in 0 until length()) {
            val v = optString(i).cleanNull()
            if (v.isNotEmpty()) add(v)
        }
    }

    private fun String.cleanNull(): String = if (this == "null") "" else trim()

    private fun sanitizeSlug(raw: String, fallback: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { fallback }

    private fun formatDate(isArabic: Boolean): String = SimpleDateFormat(
        if (isArabic) "d MMMM yyyy" else "MMMM d, yyyy",
        if (isArabic) Locale.forLanguageTag("ar") else Locale.US
    ).format(Date())
}
