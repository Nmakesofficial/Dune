package com.example.data

import com.example.model.OfficeBlockType
import com.example.model.OfficeChartBar
import com.example.model.OfficeDocBlock
import com.example.model.OfficeDocType
import com.example.model.OfficeMetricItem
import com.example.model.OfficeSheet
import com.example.model.OfficeSlide
import com.example.model.OfficeSlideLayout
import com.example.model.OfficeTemplatePreset
import com.example.model.OfficeThemePreset
import com.example.model.OfficeWorkspaceDocument
import com.example.model.SheetColumnFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Generates publication-grade Word (.docx), Excel (.xlsx), and PowerPoint (.pptx)
 * documents tailored to the user's prompt in Arabic or English, and applies live
 * structural AI editing commands inside the Dune Office Studio workspace.
 */
object OfficeStudioBuilder {

    val starterTemplates: List<OfficeTemplatePreset> = listOf(
        OfficeTemplatePreset(
            id = "word_report",
            type = OfficeDocType.WORD_DOCX,
            titleEn = "Executive Report",
            titleAr = "تقرير تنفيذي",
            subtitleEn = "Cover, KPIs, table & recommendations",
            subtitleAr = "غلاف ومؤشرات أداء وجدول وتوصيات",
            badge = "DOCX",
            promptEn = "Create an executive Word report on Q4 product growth strategy",
            promptAr = "أنشئ ملف وورد تقرير تنفيذي حول استراتيجية نمو المنتج للربع الرابع"
        ),
        OfficeTemplatePreset(
            id = "word_cv",
            type = OfficeDocType.WORD_DOCX,
            titleEn = "Modern CV / Resume",
            titleAr = "سيرة ذاتية احترافية",
            subtitleEn = "Clean layout with impact metrics & skills",
            subtitleAr = "تصميم أنيق مع الخبرات والمهارات والإنجازات",
            badge = "DOCX",
            promptEn = "Create a modern Word resume for a Senior Product Designer",
            promptAr = "أنشئ ملف وورد سيرة ذاتية احترافية لمصمم منتجات أول"
        ),
        OfficeTemplatePreset(
            id = "word_proposal",
            type = OfficeDocType.WORD_DOCX,
            titleEn = "Business Proposal",
            titleAr = "عرض عمل ومشروع",
            subtitleEn = "Scope, milestones, pricing table & sign-off",
            subtitleAr = "النطاق والمراحل وجدول الأسعار والتوقيع",
            badge = "DOCX",
            promptEn = "Create a Word business proposal for a mobile app redesign",
            promptAr = "أنشئ مستند وورد عرض مشروع لتصميم وتطوير تطبيق جوال"
        ),
        OfficeTemplatePreset(
            id = "excel_budget",
            type = OfficeDocType.EXCEL_XLSX,
            titleEn = "Budget & Expense Model",
            titleAr = "ميزانية وتتبع المصاريف",
            subtitleEn = "Multi-sheet with live =SUM & variance formulas",
            subtitleAr = "متعدد الصفحات بمعادلات =SUM والانحراف الحية",
            badge = "XLSX",
            promptEn = "Create an Excel monthly budget and expense tracker spreadsheet",
            promptAr = "أنشئ ملف إكسل ميزانية شهرية وتتبع المصاريف بالمعادلات"
        ),
        OfficeTemplatePreset(
            id = "excel_sales",
            type = OfficeDocType.EXCEL_XLSX,
            titleEn = "Sales & Revenue Tracker",
            titleAr = "تقرير المبيعات والإيرادات",
            subtitleEn = "Quarterly revenue, margins & =AVERAGE formulas",
            subtitleAr = "الإيرادات الفصلية والهوامش ومعادلات =AVERAGE",
            badge = "XLSX",
            promptEn = "Create an Excel sales and quarterly revenue model",
            promptAr = "أنشئ جدول إكسل للمبيعات والإيرادات الفصلية"
        ),
        OfficeTemplatePreset(
            id = "excel_invoice",
            type = OfficeDocType.EXCEL_XLSX,
            titleEn = "Client Invoice Sheet",
            titleAr = "فاتورة عملاء تلقائية",
            subtitleEn = "Auto-calculated Qty × Rate, tax & total due",
            subtitleAr = "حساب تلقائي للكمية × السعر والضريبة والإجمالي",
            badge = "XLSX",
            promptEn = "Create an Excel client invoice spreadsheet with auto totals",
            promptAr = "أنشئ ملف إكسل فاتورة عملاء بحساب تلقائي للضريبة والإجمالي"
        ),
        OfficeTemplatePreset(
            id = "slides_pitch",
            type = OfficeDocType.SLIDES_PPTX,
            titleEn = "Startup Pitch Deck",
            titleAr = "عرض استثماري Pitch Deck",
            subtitleEn = "7 widescreen 16:9 slides with KPIs & chart",
            subtitleAr = "7 شرائح 16:9 مع مؤشرات أداء ورسم بياني",
            badge = "PPTX",
            promptEn = "Create a PowerPoint pitch deck for an AI productivity platform",
            promptAr = "أنشئ عرض باوربوينت استثماري لمنصة إنتاجية ذكية"
        ),
        OfficeTemplatePreset(
            id = "slides_qbr",
            type = OfficeDocType.SLIDES_PPTX,
            titleEn = "Quarterly Review Deck",
            titleAr = "عرض مراجعة ربع سنوية",
            subtitleEn = "Highlights, comparison, bar chart & roadmap",
            subtitleAr = "أبرز النتائج ومقارنة ورسم بياني وخارطة طريق",
            badge = "PPTX",
            promptEn = "Create Google Slides quarterly business review presentation",
            promptAr = "أنشئ عرض شرائح مراجعة أعمال ربع سنوية"
        )
    )

    private val docTriggers = listOf(
        "word file", "word doc", "word document", ".docx", "docx", "google docs", "google doc",
        "create a doc", "make a doc", "build a doc", "write a report", "executive report",
        "business proposal", "project proposal", "meeting minutes", "create a cv", "make a cv",
        "resume", "cover letter", "contract template", "formal letter", "pdf report", "export pdf",
        "office studio", "word report", "in word", "as word", "as docx",
        "وورد", "ملف وورد", "ملف word", "مستند وورد", "مستند docs", "قوقل دوكس", "جوجل دوكس",
        "تقرير تنفيذي", "تقرير عمل", "تقرير جاهز", "سيرة ذاتية", "سي في", "عرض مشروع", "عرض سعر",
        "محضر اجتماع", "عقد عمل", "ملف pdf", "مستند احترافي", "بيئة وورد", "استوديو المستندات"
    )

    private val excelTriggers = listOf(
        "excel", ".xlsx", "xlsx", "spreadsheet", "google sheets", "google sheet", "create a sheet",
        "make a sheet", "sheets file", ".csv", "csv file", "budget tracker", "expense tracker",
        "monthly budget", "financial model", "revenue model", "sales tracker", "invoice sheet",
        "create invoice", "project tracker", "inventory sheet", "timesheet", "as excel", "in excel",
        "اكسل", "إكسل", "ملف اكسل", "ملف إكسل", "ملف excel", "جدول اكسل", "جدول إكسل",
        "جدول بيانات", "شيت", "شيتس", "جوجل شيت", "قوقل شيت", "ميزانية شهرية", "جدول ميزانية",
        "تتبع المصاريف", "فاتورة", "جدول مبيعات", "جرد", "نموذج مالي", "جدول مهام"
    )

    private val slidesTriggers = listOf(
        "powerpoint", "power point", ".pptx", "pptx", "google slides", "slides deck", "slide deck",
        "create slides", "make slides", "presentation", "pitch deck", "keynote", "make a deck",
        "create a deck", "build a presentation", "as pptx", "in powerpoint", "qbr deck",
        "باوربوينت", "بوربوينت", "باور بوينت", "ملف باوربوينت", "ملف بوربوينت", "ملف ppt",
        "شرائح", "سلايدات", "سلايد", "عرض تقديمي", "عرض باوربوينت", "عرض شرائح", "برزنتيشن",
        "عرض استثماري", "بيتش ديك"
    )

    private val docWordRegex = Regex("\\bdocs?\\b", RegexOption.IGNORE_CASE)
    private val sheetWordRegex = Regex("\\bsheets?\\b", RegexOption.IGNORE_CASE)
    private val slideWordRegex = Regex("\\bslides?\\b", RegexOption.IGNORE_CASE)

    fun isOfficePrompt(raw: String): Boolean {
        val lower = raw.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return false
        if (lower.startsWith("/doc") || lower.startsWith("/word") ||
            lower.startsWith("/excel") || lower.startsWith("/sheet") ||
            lower.startsWith("/slides") || lower.startsWith("/ppt") ||
            lower.startsWith("/office") || lower.startsWith("/pdf")
        ) return true
        val hasCreateIntent = listOf(
            "create", "make", "write", "draft", "build", "generate", "prepare", "new",
            "أنشئ", "انشئ", "انشي", "أنشي", "اعمل", "سوي", "سوّ", "اكتب", "جهز", "جهّز", "صمم", "ملف", "مستند"
        ).any { lower.contains(it) }
        if (hasCreateIntent && (docWordRegex.containsMatchIn(lower) ||
                sheetWordRegex.containsMatchIn(lower) ||
                slideWordRegex.containsMatchIn(lower) ||
                lower.contains("دوكس") || lower.contains("مستند عن") || lower.contains("مستند حول"))
        ) return true
        return slidesTriggers.any { lower.contains(it) } ||
            excelTriggers.any { lower.contains(it) } ||
            docTriggers.any { lower.contains(it) }
    }

    fun isOfficeFollowUp(raw: String, previous: OfficeWorkspaceDocument): Boolean {
        val lower = raw.trim().lowercase(Locale.ROOT)
        if (lower.length < 3) return false
        val common = listOf(
            "add a section", "add summary", "add table", "add kpi", "add signature",
            "add row", "add total", "add average", "add sheet", "add column",
            "add slide", "add a slide", "add chart slide", "change theme", "make it dark",
            "warm theme", "slate theme", "light theme", "formal tone", "update the document",
            "edit the doc", "edit the sheet", "edit the slide", "remove last",
            "أضف قسم", "اضف قسم", "أضف ملخص", "اضف ملخص", "أضف جدول", "اضف جدول",
            "أضف توقيع", "اضف توقيع", "أضف صف", "اضف صف", "أضف مجموع", "اضف مجموع",
            "أضف متوسط", "أضف عمود", "أضف ورقة", "أضف شريحة", "اضف شريحة", "أضف سلايد",
            "غير الثيم", "غيّر الثيم", "اجعله داكن", "عدل الملف", "حدّث المستند", "حدث الجدول",
            "حدث العرض", "أضف مؤشرات"
        )
        if (common.any { lower.contains(it) }) return true
        return when (previous.type) {
            OfficeDocType.WORD_DOCX -> lower.contains("paragraph") || lower.contains("فقرة") || lower.contains("توصيات")
            OfficeDocType.EXCEL_XLSX -> lower.contains("formula") || lower.contains("=sum") || lower.contains("معادلة") || lower.contains("الإجمالي")
            OfficeDocType.SLIDES_PPTX -> lower.contains("slide") || lower.contains("شريحة") || lower.contains("خاتمة")
        }
    }

    fun detectDocType(raw: String): OfficeDocType {
        val lower = raw.trim().lowercase(Locale.ROOT)
        return when {
            lower.startsWith("/slides") || lower.startsWith("/ppt") -> OfficeDocType.SLIDES_PPTX
            lower.startsWith("/excel") || lower.startsWith("/sheet") -> OfficeDocType.EXCEL_XLSX
            lower.startsWith("/doc") || lower.startsWith("/word") -> OfficeDocType.WORD_DOCX
            slidesTriggers.any { lower.contains(it) } || slideWordRegex.containsMatchIn(lower) -> OfficeDocType.SLIDES_PPTX
            excelTriggers.any { lower.contains(it) } || sheetWordRegex.containsMatchIn(lower) -> OfficeDocType.EXCEL_XLSX
            else -> OfficeDocType.WORD_DOCX
        }
    }

    fun buildBlankDocument(type: OfficeDocType, isArabic: Boolean): OfficeWorkspaceDocument {
        val dateStr = SimpleDateFormat(
            if (isArabic) "d MMMM yyyy" else "MMMM d, yyyy",
            if (isArabic) Locale.forLanguageTag("ar") else Locale.US
        ).format(Date())
        return when (type) {
            OfficeDocType.WORD_DOCX -> OfficeWorkspaceDocument(
                id = UUID.randomUUID().toString(),
                type = OfficeDocType.WORD_DOCX,
                title = if (isArabic) "مستند جديد" else "Untitled document",
                fileNameSlug = "untitled_document",
                dateLabel = dateStr,
                theme = OfficeThemePreset.EDITORIAL_LIGHT,
                isArabic = isArabic,
                docBlocks = listOf(
                    block(
                        OfficeBlockType.PARAGRAPH,
                        text = ""
                    )
                )
            )
            OfficeDocType.EXCEL_XLSX -> buildDocument(
                if (isArabic) "أنشئ جدول بيانات جديد" else "Create a new spreadsheet",
                isArabic,
                forcedType = type
            )
            OfficeDocType.SLIDES_PPTX -> buildDocument(
                if (isArabic) "أنشئ عرض شرائح جديد" else "Create a new slide deck",
                isArabic,
                forcedType = type
            )
        }
    }

    fun buildDocument(
        userPrompt: String,
        isArabic: Boolean,
        forcedType: OfficeDocType? = null
    ): OfficeWorkspaceDocument {
        val type = forcedType ?: detectDocType(userPrompt)
        val lower = userPrompt.lowercase(Locale.ROOT)
        val dateStr = SimpleDateFormat(
            if (isArabic) "d MMMM yyyy" else "MMMM d, yyyy",
            if (isArabic) Locale.forLanguageTag("ar") else Locale.US
        ).format(Date())
        val theme = when {
            lower.contains("dark") || lower.contains("obsidian") || lower.contains("black") || lower.contains("داكن") || lower.contains("أسود") ->
                OfficeThemePreset.OBSIDIAN_NOIR
            lower.contains("warm") || lower.contains("sand") || lower.contains("دافئ") || lower.contains("رملي") ->
                OfficeThemePreset.WARM_PAPER
            lower.contains("navy") || lower.contains("blue") || lower.contains("slate") || lower.contains("finance") || lower.contains("أزرق") || lower.contains("مالي") ->
                OfficeThemePreset.EXECUTIVE_SLATE
            type == OfficeDocType.SLIDES_PPTX -> OfficeThemePreset.OBSIDIAN_NOIR
            else -> OfficeThemePreset.EDITORIAL_LIGHT
        }

        val topic = extractCleanTopic(userPrompt, isArabic)
        return when (type) {
            OfficeDocType.WORD_DOCX -> buildWordDocument(userPrompt, topic, dateStr, theme, isArabic)
            OfficeDocType.EXCEL_XLSX -> buildExcelWorkbook(userPrompt, topic, dateStr, theme, isArabic)
            OfficeDocType.SLIDES_PPTX -> buildSlidesDeck(userPrompt, topic, dateStr, theme, isArabic)
        }
    }

    // -------------------------------------------------------------------------
    // WORD / DOCS BUILDER (.docx)
    // -------------------------------------------------------------------------

    private fun buildWordDocument(
        prompt: String,
        topic: String,
        dateStr: String,
        theme: OfficeThemePreset,
        isArabic: Boolean
    ): OfficeWorkspaceDocument {
        val lower = prompt.lowercase(Locale.ROOT)
        val isResume = listOf("resume", "cv", "سيرة ذاتية", "سي في").any { lower.contains(it) }
        val isProposal = listOf("proposal", "quote", "عرض مشروع", "عرض عمل", "عرض سعر").any { lower.contains(it) }
        val isMinutes = listOf("meeting", "minutes", "محضر اجتماع", "اجتماع").any { lower.contains(it) }

        val title: String
        val subtitle: String
        val category: String
        val blocks: List<OfficeDocBlock>
        val slug: String

        when {
            isResume -> {
                title = if (isArabic) "سارة المنصور — مصممة منتجات أولى" else "Alex Carter — Senior Product Designer"
                subtitle = if (isArabic) "الرياض، المملكة العربية السعودية · alex@studio.co · +966 50 000 0000"
                else "San Francisco, CA · alex@studio.co · linkedin.com/in/alexcarter"
                category = if (isArabic) "السيرة الذاتية" else "CURRICULUM VITAE"
                slug = "modern_resume"
                blocks = if (isArabic) listOf(
                    block(OfficeBlockType.CALLOUT, "مصممة منتجات رقمية بخبرة تتجاوز 7 سنوات في بناء أنظمة التصميم وتطبيقات الجوال عالية النمو، مع تركيز على البساطة ووضوح التجربة ورفع معدلات التحويل.", subtext = "الملخص المهني"),
                    block(OfficeBlockType.KPI_ROW, metrics = listOf(
                        OfficeMetricItem("سنوات الخبرة", "+7", "تصميم أنظمة وتطبيقات"),
                        OfficeMetricItem("نمو التحويل", "+38%", "نتائج قابلة للقياس"),
                        OfficeMetricItem("المستخدمون", "2.4M", "عبر iOS و Android")
                    )),
                    block(OfficeBlockType.HEADING_1, "الخبرات العملية"),
                    block(OfficeBlockType.HEADING_2, "مصممة منتجات أولى — شركة مدى الرقمية (2023 – الآن)"),
                    block(OfficeBlockType.BULLET_LIST, items = listOf(
                        "قيادة إعادة تصميم تطبيق المدفوعات الرئيسي ورفع معدل إتمام العمليات بنسبة 38% خلال ربعين.",
                        "تأسيس مكتبة مكونات موحدة (140+ مكون) تدعم العربية والإنجليزية بسلاسة تامة.",
                        "إدارة اختبارات قابلية الاستخدام الأسبوعية مع أكثر من 60 مستخدماً لتحسين تدفقات الإعداد."
                    )),
                    block(OfficeBlockType.HEADING_2, "مصممة تجربة مستخدم — استوديو أفق (2020 – 2023)"),
                    block(OfficeBlockType.BULLET_LIST, items = listOf(
                        "تصميم 4 منتجات SaaS من مرحلة البحث وحتى الإطلاق التجاري الكامل.",
                        "تقليل زمن تسليم التصاميم للمطورين بنسبة 45% عبر التوثيق التفاعلي."
                    )),
                    block(OfficeBlockType.HEADING_1, "المهارات والأدوات"),
                    block(
                        OfficeBlockType.TABLE,
                        tableHeaders = listOf("المجال", "الأدوات والتقنيات", "المستوى"),
                        tableRows = listOf(
                            listOf("تصميم الواجهات", "Figma · Framer · Design Systems", "خبير"),
                            listOf("البحث والاختبار", "Maze · Hotjar · Interviews", "متقدم"),
                            listOf("التقنية والتكامل", "Jetpack Compose · SwiftUI · CSS", "متوسط متقدم")
                        )
                    ),
                    block(OfficeBlockType.HEADING_1, "التعليم والشهادات"),
                    block(OfficeBlockType.PARAGRAPH, "بكالوريوس علوم الحاسب وتصميم التفاعل — جامعة الملك سعود (مرتبة الشرف، 2019)."),
                    block(OfficeBlockType.SIGNATURE, "سارة المنصور", subtext = "جاهزة للمقابلات الفورية والعمل الهجين أو عن بُعد")
                ) else listOf(
                    block(OfficeBlockType.CALLOUT, "Product designer with 7+ years crafting minimal, high-conversion mobile and SaaS platforms. Proven track record uniting visual polish, accessible design systems, and measurable growth.", subtext = "Executive Summary"),
                    block(OfficeBlockType.KPI_ROW, metrics = listOf(
                        OfficeMetricItem("Experience", "7+ yrs", "Mobile & SaaS"),
                        OfficeMetricItem("Conversion Lift", "+38%", "Checkout redesign"),
                        OfficeMetricItem("Active Users", "2.4M", "iOS & Android")
                    )),
                    block(OfficeBlockType.HEADING_1, "Work Experience"),
                    block(OfficeBlockType.HEADING_2, "Senior Product Designer — Northstar Labs (2023 – Present)"),
                    block(OfficeBlockType.BULLET_LIST, items = listOf(
                        "Led end-to-end redesign of the core mobile workflow, lifting activation by 38% over two quarters.",
                        "Architected a unified 140-component design system supporting dark mode, RTL localization, and dynamic type.",
                        "Partnered with engineering leads and ran weekly user interviews with 60+ enterprise customers."
                    )),
                    block(OfficeBlockType.HEADING_2, "Product Designer — Meridian Digital (2020 – 2023)"),
                    block(OfficeBlockType.BULLET_LIST, items = listOf(
                        "Shipped 4 zero-to-one B2B productivity apps from discovery through public launch.",
                        "Cut design-to-engineering handoff time by 45% through tokenized Figma libraries."
                    )),
                    block(OfficeBlockType.HEADING_1, "Core Skills & Stack"),
                    block(
                        OfficeBlockType.TABLE,
                        tableHeaders = listOf("Domain", "Tools & Methods", "Proficiency"),
                        tableRows = listOf(
                            listOf("UI & Systems", "Figma · Variables · Tokens · Motion", "Expert"),
                            listOf("UX Research", "Usability Testing · Synthesis · Funnel Analysis", "Advanced"),
                            listOf("Prototyping", "Jetpack Compose · SwiftUI · React", "Working")
                        )
                    ),
                    block(OfficeBlockType.HEADING_1, "Education"),
                    block(OfficeBlockType.PARAGRAPH, "B.S. in Human-Computer Interaction — University of Washington (Cum Laude, 2019)."),
                    block(OfficeBlockType.SIGNATURE, "Alex Carter", subtext = "References & full portfolio available upon request")
                )
            }

            isProposal -> {
                val safeTopic = topic.ifBlank { if (isArabic) "تطوير وتحديث المنصة الرقمية" else "Digital Platform Redesign" }
                title = if (isArabic) "عرض مشروع: $safeTopic" else "Project Proposal: $safeTopic"
                subtitle = if (isArabic) "نطاق العمل، الجدول الزمني، الاستثمار المالي، ومعايير التسليم"
                else "Scope of work, delivery milestones, pricing schedule & terms"
                category = if (isArabic) "عرض عمل رسمي" else "BUSINESS PROPOSAL"
                slug = slugify(safeTopic, "business_proposal")
                blocks = if (isArabic) listOf(
                    block(OfficeBlockType.CALLOUT, "يقدّم هذا العرض خطة تنفيذية متكاملة لمشروع «$safeTopic» خلال 8 أسابيع، مع تسليمات مرحلية قابلة للمراجعة وضمان جودة شامل.", subtext = "نظرة سريعة"),
                    block(OfficeBlockType.KPI_ROW, metrics = listOf(
                        OfficeMetricItem("مدة التنفيذ", "8 أسابيع", "4 مراحل تسليم"),
                        OfficeMetricItem("إجمالي الاستثمار", "$18,500", "شامل الدعم الأولي"),
                        OfficeMetricItem("فترة الضمان", "90 يوماً", "صيانة وتحسين")
                    )),
                    block(OfficeBlockType.HEADING_1, "1. أهداف المشروع"),
                    block(OfficeBlockType.BULLET_LIST, items = listOf(
                        "رفع جودة تجربة المستخدم وتبسيط رحلة العميل الأساسية بنسبة 40%.",
                        "بناء واجهة عصرية متجاوبة تدعم العربية والإنجليزية والوضعين الفاتح والداكن.",
                        "ضمان أداء سريع وهيكلة قابلة للتوسع المستقبلي دون إعادة بناء."
                    )),
                    block(OfficeBlockType.HEADING_1, "2. المراحل والجدول المالي"),
                    block(
                        OfficeBlockType.TABLE,
                        tableHeaders = listOf("المرحلة", "المخرجات الرئيسية", "المدة", "التكلفة"),
                        tableRows = listOf(
                            listOf("الاكتشاف والتخطيط", "تحليل المتطلبات وخريطة التدفق", "أسبوعان", "$3,500"),
                            listOf("التصميم والنماذج", "نظام تصميم كامل وشاشات تفاعلية", "أسبوعان", "$5,000"),
                            listOf("التطوير والتكامل", "بناء التطبيق وربط البيانات والاختبار", "3 أسابيع", "$7,500"),
                            listOf("الإطلاق والدعم", "نشر النسخة النهائية والتدريب", "أسبوع واحد", "$2,500")
                        )
                    ),
                    block(OfficeBlockType.HEADING_1, "3. شروط الدفع والاعتماد"),
                    block(OfficeBlockType.PARAGRAPH, "تُسدد الدفعات على ثلاث مراحل: 40% عند توقيع العرض، 35% عند اعتماد النماذج التفاعلية، و25% عند التسليم النهائي. يسري هذا العرض لمدة 30 يوماً من تاريخ إصداره."),
                    block(OfficeBlockType.SIGNATURE, "اعتماد العميل والجهة المنفذة", subtext = "التاريخ: $dateStr · جاهز للتوقيع والتصدير بصيغة DOCX / PDF")
                ) else listOf(
                    block(OfficeBlockType.CALLOUT, "This proposal outlines an end-to-end 8-week execution plan for $safeTopic, combining discovery, minimal visual design, production engineering, and post-launch optimization.", subtext = "Executive Brief"),
                    block(OfficeBlockType.KPI_ROW, metrics = listOf(
                        OfficeMetricItem("Timeline", "8 Weeks", "4 milestones"),
                        OfficeMetricItem("Investment", "$18,500", "Fixed-scope"),
                        OfficeMetricItem("Warranty", "90 Days", "Post-launch care")
                    )),
                    block(OfficeBlockType.HEADING_1, "1. Objectives & Outcomes"),
                    block(OfficeBlockType.BULLET_LIST, items = listOf(
                        "Streamline core user journeys to lift task completion and retention by 40%.",
                        "Deliver a cohesive soft-minimal design system across mobile and web breakpoints.",
                        "Ship clean, documented, scalable production code with automated QA checks."
                    )),
                    block(OfficeBlockType.HEADING_1, "2. Milestones & Pricing Schedule"),
                    block(
                        OfficeBlockType.TABLE,
                        tableHeaders = listOf("Phase", "Key Deliverables", "Duration", "Fee"),
                        tableRows = listOf(
                            listOf("Discovery", "Audit, requirements & architecture brief", "2 Weeks", "$3,500"),
                            listOf("Design System", "High-fidelity UI kit & interactive flows", "2 Weeks", "$5,000"),
                            listOf("Engineering", "Full implementation, APIs & QA suite", "3 Weeks", "$7,500"),
                            listOf("Launch", "Release deployment, docs & handoff", "1 Week", "$2,500")
                        )
                    ),
                    block(OfficeBlockType.HEADING_1, "3. Payment Terms"),
                    block(OfficeBlockType.PARAGRAPH, "Invoices follow three milestone installments: 40% upon kickoff, 35% upon design sign-off, and 25% upon production release. Proposal valid for 30 calendar days from issue."),
                    block(OfficeBlockType.SIGNATURE, "Authorized Sign-Off", subtext = "Issued $dateStr · Valid for 30 days")
                )
            }

            isMinutes -> {
                val safeTopic = topic.ifBlank { if (isArabic) "الاجتماع الأسبوعي للمنتج" else "Weekly Product Sync" }
                title = if (isArabic) "محضر اجتماع: $safeTopic" else "Meeting Minutes: $safeTopic"
                subtitle = if (isArabic) "ملخص القرارات والمهام المسندة والمواعيد النهائية" else "Decisions, owners, risks & next milestone dates"
                category = if (isArabic) "محضر رسمي" else "MEETING MINUTES"
                slug = slugify(safeTopic, "meeting_minutes")
                blocks = if (isArabic) listOf(
                    block(OfficeBlockType.KPI_ROW, metrics = listOf(
                        OfficeMetricItem("الحضور", "6 أعضاء", "المنتج والهندسة"),
                        OfficeMetricItem("القرارات", "4 قرارات", "تم اعتمادها"),
                        OfficeMetricItem("المهام", "5 إجراءات", "مجدولة لهذا الأسبوع")
                    )),
                    block(OfficeBlockType.HEADING_1, "أهم القرارات المعتمدة"),
                    block(OfficeBlockType.BULLET_LIST, items = listOf(
                        "اعتماد إطلاق بيئة المستندات الجديدة في النسخة القادمة.",
                        "تثبيت معايير التوافق الكامل مع اللغة العربية واتجاه RTL.",
                        "إعطاء الأولوية لتصدير ملفات DOCX و XLSX و PPTX الأصلية."
                    )),
                    block(OfficeBlockType.HEADING_1, "جدول المهام والمسؤولين"),
                    block(
                        OfficeBlockType.TABLE,
                        tableHeaders = listOf("المهمة", "المسؤول", "الموعد", "الحالة"),
                        tableRows = listOf(
                            listOf("مراجعة نماذج التصميم النهائية", "سارة", "الأربعاء", "قيد التنفيذ"),
                            listOf("اختبار توافق ملفات Office", "خالد", "الخميس", "مجدول"),
                            listOf("إعداد ملاحظات الإطلاق للعملاء", "ليلى", "الأحد", "مفتوح")
                        )
                    ),
                    block(OfficeBlockType.SIGNATURE, "أمين الاجتماع — فريق المنتج", subtext = dateStr)
                ) else listOf(
                    block(OfficeBlockType.KPI_ROW, metrics = listOf(
                        OfficeMetricItem("Attendees", "6", "Product & Eng"),
                        OfficeMetricItem("Decisions", "4", "Approved"),
                        OfficeMetricItem("Action Items", "5", "Due this sprint")
                    )),
                    block(OfficeBlockType.HEADING_1, "Key Decisions"),
                    block(OfficeBlockType.BULLET_LIST, items = listOf(
                        "Approved shipping the internal Office Studio workspace in the next release.",
                        "Confirmed full RTL Arabic & LTR English parity across exported documents.",
                        "Prioritized native .docx, .xlsx, .pptx, and vector .pdf export fidelity."
                    )),
                    block(OfficeBlockType.HEADING_1, "Action Items"),
                    block(
                        OfficeBlockType.TABLE,
                        tableHeaders = listOf("Action Item", "Owner", "Due Date", "Status"),
                        tableRows = listOf(
                            listOf("Finalize design review QA", "Maya", "Wed", "In Progress"),
                            listOf("Verify OOXML desktop compatibility", "Daniel", "Thu", "Scheduled"),
                            listOf("Draft customer release guide", "Nadia", "Mon", "Open")
                        )
                    ),
                    block(OfficeBlockType.SIGNATURE, "Recorded by Product Operations", subtext = dateStr)
                )
            }

            listOf("خلايا الدم", "كريات الدم", "مكونات الدم", "blood cell", "blood cells", "hematology").any { lower.contains(it) } -> {
                title = if (isArabic) "خلايا الدم ومكوناته الأساسية" else "Blood Cells & Key Components"
                subtitle = if (isArabic) "ملخص علمي مبسّط للأنواع والوظائف الحيوية" else "Concise overview of types, structure, and vital functions"
                category = if (isArabic) "مستند علمي" else "SCIENCE BRIEF"
                slug = "blood_cells"
                blocks = if (isArabic) listOf(
                    block(OfficeBlockType.PARAGRAPH, "الدم نسيج ضام سائل يدور باستمرار داخل الأوعية الدموية لتزويد خلايا الجسم بالأكسجين والغذاء، ونقل الفضلات، وحماية الجسم من العدوى، والحفاظ على توازن الحرارة والحموضة. يتكوّن الدم من سائل البلازما (نحو 55%) وثلاثة أنواع رئيسية من الخلايا والمكونات الخلوية (نحو 45%)."),
                    block(OfficeBlockType.HEADING_1, "1. خلايا الدم الحمراء (Erythrocytes)"),
                    block(OfficeBlockType.PARAGRAPH, "أكثر خلايا الدم عدداً، وتأخذ شكل قرص مقعّر الوجهين يفتقر إلى النواة عند النضج لزيادة مساحة السطح واستيعاب أكبر كمية من بروتين الهيموغلوبين المسؤول عن نقل الأكسجين من الرئتين إلى أنسجة الجسم، وإعادة جزء من ثاني أكسيد الكربون."),
                    block(OfficeBlockType.HEADING_1, "2. خلايا الدم البيضاء (Leukocytes)"),
                    block(OfficeBlockType.PARAGRAPH, "تمثل خط الدفاع المناعي الأول ضد البكتيريا والفيروسات والأجسام الغريبة. وتنقسم إلى عدة أنواع متخصصة مثل العدلات، واللمفاويات (T و B)، والوحيدات، والحمضات، والقعدات، ولكل منها دور دقيق في الاستجابة المناعية."),
                    block(OfficeBlockType.HEADING_1, "3. الصفائح الدموية (Thrombocytes)"),
                    block(OfficeBlockType.PARAGRAPH, "أجزاء خلوية دقيقة تتكوّن في نخاع العظم، وتعمل بسرعة عند حدوث أي جرح على التجمّع وتشكيل جلطة دموية مؤقتة توقف النزيف وتساعد على التئام الأوعية الدموية."),
                    block(OfficeBlockType.HEADING_1, "مقارنة سريعة بين مكونات الدم الخلوية"),
                    block(
                        OfficeBlockType.TABLE,
                        tableHeaders = listOf("المكوّن", "الوظيفة الرئيسية", "متوسط العمر"),
                        tableRows = listOf(
                            listOf("الخلايا الحمراء", "نقل الأكسجين عبر الهيموغلوبين", "≈ 120 يوماً"),
                            listOf("الخلايا البيضاء", "المناعة ومقاومة العدوى", "أيام إلى سنوات"),
                            listOf("الصفائح الدموية", "تخثّر الدم وإيقاف النزيف", "7 – 10 أيام")
                        )
                    ),
                    block(OfficeBlockType.HEADING_1, "أين تُنتج خلايا الدم؟"),
                    block(OfficeBlockType.PARAGRAPH, "تُنتج جميع خلايا الدم من الخلايا الجذعية المكوّنة للدم داخل نخاع العظم الأحمر في عملية تُعرف بتكوّن الدم (Hematopoiesis)، وتتجدد باستمرار لتعويض الخلايا القديمة والحفاظ على صحة الجسم.")
                ) else listOf(
                    block(OfficeBlockType.PARAGRAPH, "Blood is a living fluid connective tissue that circulates continuously through vessels to deliver oxygen and nutrients, clear waste, defend against pathogens, and regulate body temperature. It consists of liquid plasma (~55%) and three main cellular components (~45%)."),
                    block(OfficeBlockType.HEADING_1, "1. Red Blood Cells (Erythrocytes)"),
                    block(OfficeBlockType.PARAGRAPH, "The most abundant blood cells. Their biconcave, nucleus-free shape maximizes surface area and hemoglobin capacity to carry oxygen from the lungs to tissues and return carbon dioxide."),
                    block(OfficeBlockType.HEADING_1, "2. White Blood Cells (Leukocytes)"),
                    block(OfficeBlockType.PARAGRAPH, "The immune system's primary defenders against bacteria, viruses, and abnormal cells. Major subtypes include neutrophils, lymphocytes (T and B cells), monocytes, eosinophils, and basophils."),
                    block(OfficeBlockType.HEADING_1, "3. Platelets (Thrombocytes)"),
                    block(OfficeBlockType.PARAGRAPH, "Small cytoplasmic fragments produced in bone marrow. When a vessel is injured, platelets adhere and aggregate to form a plug and trigger clotting to stop bleeding."),
                    block(OfficeBlockType.HEADING_1, "Quick Comparison"),
                    block(
                        OfficeBlockType.TABLE,
                        tableHeaders = listOf("Component", "Primary Role", "Average Lifespan"),
                        tableRows = listOf(
                            listOf("Red Blood Cells", "Oxygen transport via hemoglobin", "~120 days"),
                            listOf("White Blood Cells", "Immune defense & repair", "Days to years"),
                            listOf("Platelets", "Clotting & bleeding control", "7 – 10 days")
                        )
                    ),
                    block(OfficeBlockType.HEADING_1, "Where Blood Cells Form"),
                    block(OfficeBlockType.PARAGRAPH, "All blood cells originate from hematopoietic stem cells in the red bone marrow through a continuous renewal process called hematopoiesis.")
                )
            }

            listOf("executive", "strategy", "q1", "q2", "q3", "q4", "growth", "business", "roi", "kpi", "تنفيذي", "استراتيجية", "نمو", "شركة", "أعمال", "ربع").any { lower.contains(it) } -> {
                val safeTopic = topic.ifBlank {
                    if (isArabic) "استراتيجية النمو والأداء التنفيذي" else "Executive Strategy & Growth Report"
                }
                title = safeTopic
                subtitle = if (isArabic) "تقرير تحليلي شامل جاهز للتحرير والتصدير"
                else "Comprehensive executive brief ready to edit and export"
                category = if (isArabic) "تقرير تنفيذي" else "EXECUTIVE REPORT"
                slug = slugify(safeTopic, "executive_report")
                blocks = if (isArabic) listOf(
                    block(OfficeBlockType.CALLOUT, "يلخص هذا المستند الوضع الحالي لموضوع «$safeTopic»، مع مؤشرات الأداء الرئيسية، ومقارنة الخيارات الاستراتيجية، وخطة تنفيذ عملية قابلة للقياس خلال الأشهر الستة القادمة.", subtext = "الملخص التنفيذي"),
                    block(OfficeBlockType.KPI_ROW, metrics = listOf(
                        OfficeMetricItem("مؤشر النمو", "+28.4%", "مقارنة بالربع السابق"),
                        OfficeMetricItem("كفاءة التنفيذ", "92%", "أعلى من المستهدف"),
                        OfficeMetricItem("العائد المتوقع", "3.4x", "خلال 12 شهراً")
                    )),
                    block(OfficeBlockType.HEADING_1, "1. تحليل الوضع الحالي"),
                    block(OfficeBlockType.PARAGRAPH, "تشير البيانات التشغيلية الحديثة إلى تسارع واضح في الطلب على الحلول المتكاملة التي تقلل وقت الإعداد وتوحّد سير العمل في بيئة واحدة. كما تُظهر مؤشرات الاحتفاظ تحسناً ملموساً عند تقديم مخرجات جاهزة للاستخدام المباشر."),
                    block(OfficeBlockType.HEADING_2, "أبرز نقاط القوة والفرص"),
                    block(OfficeBlockType.BULLET_LIST, items = listOf(
                        "تقليص دورة إعداد المستندات والملفات الرسمية بنسبة تتجاوز 60%.",
                        "توحيد الهوية البصرية والتنسيق بين الفرق عبر قوالب معيارية دقيقة.",
                        "إمكانية التوسع السريع لأسواق ثنائية اللغة بدعم أصلي للغتين العربية والإنجليزية."
                    )),
                    block(OfficeBlockType.HEADING_1, "2. مصفوفة المبادرات والأولويات"),
                    block(
                        OfficeBlockType.TABLE,
                        text = "خطة التنفيذ المقترحة حسب الأثر والجهد:",
                        tableHeaders = listOf("المبادرة", "الأولوية", "الإطار الزمني", "الأثر المتوقع"),
                        tableRows = listOf(
                            listOf("أتمتة القوالب الأساسية", "عالية", "الربع الأول", "+35% سرعة"),
                            listOf("تطوير التحليلات الحية", "عالية", "الربع الثاني", "+22% دقة"),
                            listOf("توسيع التكاملات الخارجية", "متوسطة", "الربع الثالث", "+18% اعتماد")
                        )
                    ),
                    block(OfficeBlockType.HEADING_1, "3. التوصيات الختامية"),
                    block(OfficeBlockType.PARAGRAPH, "نوصي بالبدء الفوري في المرحلة التجريبية مع مجموعة مستخدمين مركّزة لقياس جودة المخرجات وتحديث المعايير أسبوعياً قبل التعميم الكامل على كافة الأقسام.")
                ) else listOf(
                    block(OfficeBlockType.CALLOUT, "This brief evaluates current momentum around $safeTopic, summarizing core KPIs, strategic trade-offs, and a prioritized six-month execution plan.", subtext = "Executive Summary"),
                    block(OfficeBlockType.KPI_ROW, metrics = listOf(
                        OfficeMetricItem("Growth Rate", "+28.4%", "QoQ momentum"),
                        OfficeMetricItem("Efficiency", "92%", "Above target"),
                        OfficeMetricItem("Projected ROI", "3.4x", "12-month horizon")
                    )),
                    block(OfficeBlockType.HEADING_1, "1. Strategic Context"),
                    block(OfficeBlockType.PARAGRAPH, "Recent performance indicates strong demand for unified, end-to-end workflows that eliminate manual formatting overhead and improve cross-team consistency."),
                    block(OfficeBlockType.HEADING_2, "Key Highlights"),
                    block(OfficeBlockType.BULLET_LIST, items = listOf(
                        "Reduce end-to-end document drafting cycle time by over 60%.",
                        "Maintain consistent visual hierarchy and typography across deliverables.",
                        "Support seamless bilingual English and Arabic distribution."
                    )),
                    block(OfficeBlockType.HEADING_1, "2. Prioritized Roadmap"),
                    block(
                        OfficeBlockType.TABLE,
                        tableHeaders = listOf("Initiative", "Priority", "Window", "Impact"),
                        tableRows = listOf(
                            listOf("Core workflow automation", "High", "Q1", "+35% velocity"),
                            listOf("Live metrics & reporting", "High", "Q2", "+22% accuracy"),
                            listOf("External sync", "Medium", "Q3", "+18% adoption")
                        )
                    ),
                    block(OfficeBlockType.HEADING_1, "3. Recommendations"),
                    block(OfficeBlockType.PARAGRAPH, "Begin with a focused 4-week pilot across priority teams to validate velocity and output quality before scaling.")
                )
            }

            else -> {
                val safeTopic = topic.ifBlank {
                    if (isArabic) "مستند جديد" else "Untitled Document"
                }
                title = safeTopic
                subtitle = ""
                category = if (isArabic) "مستند" else "DOCUMENT"
                slug = slugify(safeTopic, "dune_document")
                blocks = if (isArabic) listOf(
                    block(OfficeBlockType.PARAGRAPH, "يقدّم هذا المستند نظرة منظّمة ومبسّطة حول موضوع «$safeTopic»، بحيث يغطي المفاهيم الأساسية والمحاور الرئيسية والنقاط العملية المهمة بأسلوب واضح قابل للتعديل والتوسيع المباشر."),
                    block(OfficeBlockType.HEADING_1, "المفهوم الأساسي والأهمية"),
                    block(OfficeBlockType.PARAGRAPH, "يشكّل فهم «$safeTopic» نقطة انطلاق مهمة لاستيعاب تفاصيله وتطبيقاته اليومية أو العلمية. يمكنك تعديل هذه الفقرة مباشرة أو استخدام زر AI Edit بالأسفل لإضافة تفاصيل أعمق أو أمثلة محددة."),
                    block(OfficeBlockType.HEADING_1, "أبرز المحاور والنقاط"),
                    block(OfficeBlockType.BULLET_LIST, items = listOf(
                        "التعريف العام والعناصر المكوّنة لموضوع $safeTopic.",
                        "الوظائف الرئيسية وآلية العمل والعوامل المؤثرة.",
                        "أهم التطبيقات العملية والأمثلة الواقعية."
                    )),
                    block(OfficeBlockType.HEADING_1, "الخلاصة"),
                    block(OfficeBlockType.PARAGRAPH, "يلخّص هذا الإطار الأساسيات التي تساعد على قراءة ومراجعة «$safeTopic» بسرعة، مع إمكانية التصدير المباشر بصيغة Word (.docx) أو PDF في أي وقت.")
                ) else listOf(
                    block(OfficeBlockType.PARAGRAPH, "This document provides a clear, structured overview of $safeTopic, outlining its foundational ideas, key concepts, and main takeaways in a calm editable layout."),
                    block(OfficeBlockType.HEADING_1, "Overview & Background"),
                    block(OfficeBlockType.PARAGRAPH, "Understanding $safeTopic starts with its core definition and context. Edit any sentence directly on the page or tap AI Edit below to expand sections with examples or data."),
                    block(OfficeBlockType.HEADING_1, "Key Points"),
                    block(OfficeBlockType.BULLET_LIST, items = listOf(
                        "Core structure and essential components of $safeTopic.",
                        "Primary mechanisms, roles, and influencing factors.",
                        "Notable applications and practical observations."
                    )),
                    block(OfficeBlockType.HEADING_1, "Summary"),
                    block(OfficeBlockType.PARAGRAPH, "Use this draft as a living workspace for $safeTopic. When ready, export cleanly as a Word (.docx), PDF, or Markdown file.")
                )
            }
        }

        val steps = emptyList<String>()

        return OfficeWorkspaceDocument(
            id = UUID.randomUUID().toString(),
            type = OfficeDocType.WORD_DOCX,
            title = title,
            subtitle = subtitle,
            fileNameSlug = slug,
            dateLabel = dateStr,
            categoryTag = category,
            summary = if (isArabic) {
                "أنشأت لك مستنداً منظّماً حول **$title** يحتوي على أبرز المحاور والنقاط الأساسية بشكل واضح وجاهز للتعديل أو التصدير.\n\nاضغط على المستند أدناه لفتحه وقراءته بالكامل."
            } else {
                "I put together a clean document on **$title** with structured sections ready to read, edit, or export.\n\nTap below to open it in Docs."
            },
            theme = theme,
            isArabic = isArabic,
            buildSteps = steps,
            aiActivityLog = listOf(
                if (isArabic) "إنشاء المستند (${blocks.size} عناصر)" else "Created document (${blocks.size} blocks)"
            ),
            docBlocks = blocks
        )
    }

    // -------------------------------------------------------------------------
    // EXCEL / SHEETS BUILDER (.xlsx with REAL LIVE FORMULAS)
    // -------------------------------------------------------------------------

    private fun buildExcelWorkbook(
        prompt: String,
        topic: String,
        dateStr: String,
        theme: OfficeThemePreset,
        isArabic: Boolean
    ): OfficeWorkspaceDocument {
        val lower = prompt.lowercase(Locale.ROOT)
        val isInvoice = listOf("invoice", "billing", "فاتورة", "فواتير").any { lower.contains(it) }
        val isSales = listOf("sales", "revenue", "financial", "مبيعات", "إيرادات", "ايرادات", "مالي").any { lower.contains(it) }

        val title: String
        val subtitle: String
        val slug: String
        val sheets: List<OfficeSheet>

        when {
            isInvoice -> {
                title = if (isArabic) "فاتورة عملاء #INV-2026-042" else "Client Invoice #INV-2026-042"
                subtitle = if (isArabic) "حساب تلقائي للكمية × السعر والضريبة والإجمالي" else "Auto-calculated line items, tax & balance due"
                slug = "client_invoice_2026"
                sheets = if (isArabic) listOf(
                    OfficeSheet(
                        id = "sh_inv",
                        name = "الفاتورة",
                        headers = listOf("البند / الخدمة", "الكمية", "سعر الوحدة", "الإجمالي"),
                        columnFormats = listOf(SheetColumnFormat.TEXT, SheetColumnFormat.NUMBER, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.CURRENCY_USD),
                        rows = listOf(
                            listOf("تصميم واجهة وتجربة المستخدم", "40", "110", "=B2*C2"),
                            listOf("تطوير تطبيق أندرويد (Compose)", "65", "125", "=B3*C3"),
                            listOf("إعداد نظام التصدير والتقارير", "20", "120", "=B4*C4"),
                            listOf("اختبار الجودة وضمان الأداء", "15", "95", "=B5*C5"),
                            listOf("المجموع الفرعي", "=SUM(B2:B5)", "", "=SUM(D2:D5)"),
                            listOf("الضريبة (15%)", "", "", "=D6*0.15"),
                            listOf("الإجمالي المستحق", "", "", "=D6+D7")
                        )
                    ),
                    OfficeSheet(
                        id = "sh_terms",
                        name = "بيانات الدفع",
                        headers = listOf("الحقل", "التفاصيل"),
                        columnFormats = listOf(SheetColumnFormat.TEXT, SheetColumnFormat.TEXT),
                        rows = listOf(
                            listOf("رقم الفاتورة", "INV-2026-042"),
                            listOf("تاريخ الإصدار", dateStr),
                            listOf("مدة الاستحقاق", "14 يوماً من تاريخ الإصدار"),
                            listOf("العملة", "USD ($)"),
                            listOf("الحالة", "جاهزة للإرسال")
                        )
                    )
                ) else listOf(
                    OfficeSheet(
                        id = "sh_inv",
                        name = "Invoice",
                        headers = listOf("Description", "Hours / Qty", "Unit Rate", "Line Total"),
                        columnFormats = listOf(SheetColumnFormat.TEXT, SheetColumnFormat.NUMBER, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.CURRENCY_USD),
                        rows = listOf(
                            listOf("Product UI/UX Design System", "40", "110", "=B2*C2"),
                            listOf("Mobile App Engineering", "65", "125", "=B3*C3"),
                            listOf("Office Export Pipeline", "20", "120", "=B4*C4"),
                            listOf("QA Testing & Optimization", "15", "95", "=B5*C5"),
                            listOf("Subtotal", "=SUM(B2:B5)", "", "=SUM(D2:D5)"),
                            listOf("Tax (10%)", "", "", "=D6*0.10"),
                            listOf("Total Due", "", "", "=D6+D7")
                        )
                    ),
                    OfficeSheet(
                        id = "sh_terms",
                        name = "Payment Info",
                        headers = listOf("Field", "Value"),
                        columnFormats = listOf(SheetColumnFormat.TEXT, SheetColumnFormat.TEXT),
                        rows = listOf(
                            listOf("Invoice Number", "INV-2026-042"),
                            listOf("Issue Date", dateStr),
                            listOf("Payment Terms", "Net 14"),
                            listOf("Currency", "USD ($)"),
                            listOf("Status", "Ready to Send")
                        )
                    )
                )
            }

            isSales -> {
                val safeTopic = topic.ifBlank { if (isArabic) "نموذج المبيعات والإيرادات" else "Quarterly Sales & Revenue Model" }
                title = safeTopic
                subtitle = if (isArabic) "الإيرادات الفصلية، التكاليف، صافي الربح والهامش" else "Quarterly revenue, costs, net profit & margin %"
                slug = slugify(safeTopic, "sales_revenue_model")
                sheets = if (isArabic) listOf(
                    OfficeSheet(
                        id = "sh_rev",
                        name = "الإيرادات",
                        headers = listOf("القناة", "الربع 1", "الربع 2", "الربع 3", "الربع 4", "الإجمالي"),
                        columnFormats = listOf(
                            SheetColumnFormat.TEXT, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.CURRENCY_USD,
                            SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.CURRENCY_USD
                        ),
                        rows = listOf(
                            listOf("الاشتراكات المباشرة", "42000", "48500", "56200", "68400", "=SUM(B2:E2)"),
                            listOf("باقات الشركات", "28000", "34000", "41500", "53000", "=SUM(B3:E3)"),
                            listOf("المتجر والتكاملات", "12400", "15200", "18900", "24100", "=SUM(B4:E4)"),
                            listOf("الخدمات الاستشارية", "9600", "11000", "12400", "15500", "=SUM(B5:E5)"),
                            listOf("الإجمالي", "=SUM(B2:B5)", "=SUM(C2:C5)", "=SUM(D2:D5)", "=SUM(E2:E5)", "=SUM(F2:F5)"),
                            listOf("المتوسط", "=AVERAGE(B2:B5)", "=AVERAGE(C2:C5)", "=AVERAGE(D2:D5)", "=AVERAGE(E2:E5)", "=AVERAGE(F2:F5)")
                        )
                    ),
                    OfficeSheet(
                        id = "sh_margin",
                        name = "الربحية",
                        headers = listOf("الفترة", "الإيرادات", "التكاليف", "صافي الربح", "الهامش"),
                        columnFormats = listOf(
                            SheetColumnFormat.TEXT, SheetColumnFormat.CURRENCY_USD,
                            SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.PERCENT
                        ),
                        rows = listOf(
                            listOf("الربع 1", "92000", "58400", "=B2-C2", "=D2/B2"),
                            listOf("الربع 2", "108700", "64200", "=B3-C3", "=D3/B3"),
                            listOf("الربع 3", "129000", "71800", "=B4-C4", "=D4/B4"),
                            listOf("الربع 4", "161000", "84500", "=B5-C5", "=D5/B5"),
                            listOf("الإجمالي", "=SUM(B2:B5)", "=SUM(C2:C5)", "=SUM(D2:D5)", "=D6/B6")
                        )
                    )
                ) else listOf(
                    OfficeSheet(
                        id = "sh_rev",
                        name = "Revenue",
                        headers = listOf("Channel", "Q1", "Q2", "Q3", "Q4", "Annual Total"),
                        columnFormats = listOf(
                            SheetColumnFormat.TEXT, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.CURRENCY_USD,
                            SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.CURRENCY_USD
                        ),
                        rows = listOf(
                            listOf("Direct Subscriptions", "42000", "48500", "56200", "68400", "=SUM(B2:E2)"),
                            listOf("Enterprise Plans", "28000", "34000", "41500", "53000", "=SUM(B3:E3)"),
                            listOf("Marketplace Add-ons", "12400", "15200", "18900", "24100", "=SUM(B4:E4)"),
                            listOf("Advisory Services", "9600", "11000", "12400", "15500", "=SUM(B5:E5)"),
                            listOf("Total Revenue", "=SUM(B2:B5)", "=SUM(C2:C5)", "=SUM(D2:D5)", "=SUM(E2:E5)", "=SUM(F2:F5)"),
                            listOf("Average", "=AVERAGE(B2:B5)", "=AVERAGE(C2:C5)", "=AVERAGE(D2:D5)", "=AVERAGE(E2:E5)", "=AVERAGE(F2:F5)")
                        )
                    ),
                    OfficeSheet(
                        id = "sh_margin",
                        name = "Margins",
                        headers = listOf("Quarter", "Revenue", "Operating Cost", "Net Profit", "Margin %"),
                        columnFormats = listOf(
                            SheetColumnFormat.TEXT, SheetColumnFormat.CURRENCY_USD,
                            SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.PERCENT
                        ),
                        rows = listOf(
                            listOf("Q1", "92000", "58400", "=B2-C2", "=D2/B2"),
                            listOf("Q2", "108700", "64200", "=B3-C3", "=D3/B3"),
                            listOf("Q3", "129000", "71800", "=B4-C4", "=D4/B4"),
                            listOf("Q4", "161000", "84500", "=B5-C5", "=D5/B5"),
                            listOf("Total", "=SUM(B2:B5)", "=SUM(C2:C5)", "=SUM(D2:D5)", "=D6/B6")
                        )
                    )
                )
            }

            else -> {
                val safeTopic = topic.ifBlank { if (isArabic) "الميزانية الشهرية وتتبع المصاريف" else "Monthly Budget & Expense Tracker" }
                title = safeTopic
                subtitle = if (isArabic) "مصنف متعدد الأوراق مع معادلات حية للمجموع والانحراف" else "Multi-sheet workbook with live SUM, variance & ratio formulas"
                slug = slugify(safeTopic, "budget_tracker")
                sheets = if (isArabic) listOf(
                    OfficeSheet(
                        id = "sh_budget",
                        name = "الميزانية",
                        headers = listOf("الفئة", "المخطط", "الفعلي", "الفرق", "نسبة الصرف"),
                        columnFormats = listOf(
                            SheetColumnFormat.TEXT, SheetColumnFormat.CURRENCY_USD,
                            SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.PERCENT
                        ),
                        rows = listOf(
                            listOf("الرواتب والفريق", "18000", "17600", "=B2-C2", "=C2/B2"),
                            listOf("البنية السحابية والتقنية", "4200", "3890", "=B3-C3", "=C3/B3"),
                            listOf("التسويق والنمو", "6500", "7120", "=B4-C4", "=C4/B4"),
                            listOf("التشغيل والمكتب", "2800", "2450", "=B5-C5", "=C5/B5"),
                            listOf("الاشتراكات والأدوات", "1450", "1380", "=B6-C6", "=C6/B6"),
                            listOf("الاحتياطي والطوارئ", "2000", "850", "=B7-C7", "=C7/B7"),
                            listOf("الإجمالي", "=SUM(B2:B7)", "=SUM(C2:C7)", "=SUM(D2:D7)", "=C8/B8")
                        )
                    ),
                    OfficeSheet(
                        id = "sh_kpis",
                        name = "ملخص سريع",
                        headers = listOf("المؤشر", "القيمة", "الملاحظة"),
                        columnFormats = listOf(SheetColumnFormat.TEXT, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.TEXT),
                        rows = listOf(
                            listOf("إجمالي المخطط", "34950", "سقف الميزانية المعتمدة"),
                            listOf("إجمالي الفعلي", "33290", "أقل من السقف بنسبة 4.7%"),
                            listOf("صافي الوفر", "=B2-B3", "متاح للترحيل للشهر القادم")
                        )
                    )
                ) else listOf(
                    OfficeSheet(
                        id = "sh_budget",
                        name = "Budget",
                        headers = listOf("Category", "Planned", "Actual", "Variance", "Utilization"),
                        columnFormats = listOf(
                            SheetColumnFormat.TEXT, SheetColumnFormat.CURRENCY_USD,
                            SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.PERCENT
                        ),
                        rows = listOf(
                            listOf("Team & Payroll", "18000", "17600", "=B2-C2", "=C2/B2"),
                            listOf("Cloud & Infrastructure", "4200", "3890", "=B3-C3", "=C3/B3"),
                            listOf("Marketing & Growth", "6500", "7120", "=B4-C4", "=C4/B4"),
                            listOf("Operations & Office", "2800", "2450", "=B5-C5", "=C5/B5"),
                            listOf("Software Licenses", "1450", "1380", "=B6-C6", "=C6/B6"),
                            listOf("Contingency Reserve", "2000", "850", "=B7-C7", "=C7/B7"),
                            listOf("Total", "=SUM(B2:B7)", "=SUM(C2:C7)", "=SUM(D2:D7)", "=C8/B8")
                        )
                    ),
                    OfficeSheet(
                        id = "sh_summary",
                        name = "Summary",
                        headers = listOf("Metric", "Amount", "Status"),
                        columnFormats = listOf(SheetColumnFormat.TEXT, SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.TEXT),
                        rows = listOf(
                            listOf("Total Planned Budget", "34950", "Approved ceiling"),
                            listOf("Total Actual Spend", "33290", "Under budget by 4.7%"),
                            listOf("Remaining Savings", "=B2-B3", "Carry forward to next month")
                        )
                    )
                )
            }
        }

        val formulaCount = OfficeFormulaEngine.countFormulas(sheets)
        val steps = if (isArabic) listOf(
            "إنشاء أوراق العمل والأعمدة (${sheets.size} أوراق)",
            "تعبئة البيانات وضبط تنسيق العملة والنسب",
            "ربط المعادلات الحية ($formulaCount معادلة)",
            "تجهيز ملف Excel الأصلي (.xlsx)"
        ) else listOf(
            "Creating ${sheets.size} structured worksheets",
            "Formatting currency & percentage columns",
            "Wiring $formulaCount live Excel formulas",
            "Packaging native Excel workbook (.xlsx)"
        )

        return OfficeWorkspaceDocument(
            id = UUID.randomUUID().toString(),
            type = OfficeDocType.EXCEL_XLSX,
            title = title,
            subtitle = subtitle,
            fileNameSlug = slug,
            dateLabel = dateStr,
            categoryTag = if (isArabic) "مصنف بيانات" else "SPREADSHEET",
            summary = if (isArabic) {
                "جهّزت لك جدول **$title** (${sheets.size} ورقات مع $formulaCount معادلة حية).\n\nاضغط أدناه لفتحه وتعديله مباشرة."
            } else {
                "I prepared **$title** with ${sheets.size} sheets and $formulaCount live formulas.\n\nTap below to open it in Sheets."
            },
            theme = theme,
            isArabic = isArabic,
            buildSteps = emptyList(),
            aiActivityLog = listOf(
                if (isArabic) "إنشاء المصنف ($formulaCount معادلة)" else "Created workbook ($formulaCount formulas)"
            ),
            sheets = sheets
        )
    }

    // -------------------------------------------------------------------------
    // POWERPOINT / SLIDES BUILDER (.pptx — 16:9 WIDESCREEN)
    // -------------------------------------------------------------------------

    private fun buildSlidesDeck(
        prompt: String,
        topic: String,
        dateStr: String,
        theme: OfficeThemePreset,
        isArabic: Boolean
    ): OfficeWorkspaceDocument {
        val safeTopic = topic.ifBlank {
            if (isArabic) "عرض استراتيجية المنتج والنمو" else "Product Strategy & Growth Deck"
        }
        val slug = slugify(safeTopic, "presentation_deck")
        val slides = if (isArabic) listOf(
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.TITLE_COVER,
                kicker = "عرض تقديمي · $dateStr",
                title = safeTopic,
                subtitle = "رؤية تنفيذية مركّزة، مؤشرات الأداء، وخارطة الطريق للربع القادم",
                speakerNotes = "ابدأ بالترحيب واستعرض الهدف الرئيسي للعرض خلال 30 ثانية."
            ),
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.AGENDA,
                kicker = "01 / الفهرس",
                title = "محاور العرض الرئيسية",
                bullets = listOf(
                    "التحدي الحالي والفرصة السوقية",
                    "المقارنة بين الوضع القديم والحل المقترح",
                    "أبرز مؤشرات الأداء والنتائج المحققة",
                    "توزيع النمو حسب القطاعات",
                    "خارطة الطريق والخطوات القادمة"
                ),
                speakerNotes = "مرّ سريعاً على المحاور الخمسة لضبط توقعات الحضور."
            ),
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.TWO_COLUMN,
                kicker = "02 / التحليل",
                title = "من العمل المجزأ إلى بيئة موحدة",
                leftColumnTitle = "التحديات السابقة",
                leftColumnItems = listOf(
                    "تشتت المستندات والجداول بين عدة تطبيقات",
                    "ضياع ساعات أسبوعياً في التنسيق اليدوي",
                    "تعارض الهوية البصرية ودعم اللغة العربية"
                ),
                rightColumnTitle = "الحل المقترح",
                rightColumnItems = listOf(
                    "مساحة عمل واحدة متكاملة لـ Word و Excel و Slides",
                    "توليد وتعديل فوري بمساعدة الذكاء الاصطناعي",
                    "تصدير أصلي جاهز للإرسال بصيغ Office و PDF"
                ),
                speakerNotes = "ركّز على الفارق الزمني وجودة المخرجات بين العمودين."
            ),
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.KPI_METRICS,
                kicker = "03 / الأداء",
                title = "مؤشرات الأثر والنتائج",
                subtitle = "متوسط التحسن المقاس عبر فرق العمل خلال 90 يوماً",
                metrics = listOf(
                    OfficeMetricItem("سرعة الإنجاز", "3.2x", "تسليم أسرع للملفات"),
                    OfficeMetricItem("توفير الوقت", "64%", "تقليل التنسيق اليدوي"),
                    OfficeMetricItem("رضا الفريق", "96%", "تقييم جودة التصميم"),
                    OfficeMetricItem("نمو العائد", "+41%", "زيادة ربع سنوية")
                ),
                speakerNotes = "سلّط الضوء على رقم توفير الوقت لأنه الأكثر تأثيراً."
            ),
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.CHART_BARS,
                kicker = "04 / البيانات",
                title = "نمو الإيرادات حسب الربع",
                subtitle = "الأرقام بآلاف الدولارات (USD)",
                chartBars = listOf(
                    OfficeChartBar("الربع 1", 92.0, "$92K"),
                    OfficeChartBar("الربع 2", 118.0, "$118K"),
                    OfficeChartBar("الربع 3", 146.0, "$146K"),
                    OfficeChartBar("الربع 4", 194.0, "$194K")
                ),
                speakerNotes = "وضّح أن وتيرة النمو تضاعفت بين الربع الأول والرابع."
            ),
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.CONTENT_BULLETS,
                kicker = "05 / خارطة الطريق",
                title = "الأولويات التنفيذية القادمة",
                bullets = listOf(
                    "إطلاق مكتبة القوالب الاحترافية للقطاعات التعليمية والتجارية",
                    "توسيع أدوات التحليل المالي والرسوم البيانية التفاعلية",
                    "تعزيز التصدير المتعدد وتكامل مشاركة الملفات الفوري",
                    "قياس الأداء الأسبوعي وتحديث المعايير مع العملاء"
                ),
                speakerNotes = "حدّد المسؤوليات والجدول الزمني لكل بند."
            ),
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.QUOTE_CLOSING,
                kicker = "شكراً لحضوركم",
                title = "مستعدون للانطلاق معاً",
                subtitle = "أُعد هذا العرض بواسطة Dune Office Studio · $dateStr",
                speakerNotes = "افتح المجال للأسئلة والنقاش."
            )
        ) else listOf(
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.TITLE_COVER,
                kicker = "EXECUTIVE DECK · $dateStr",
                title = safeTopic,
                subtitle = "Strategic vision, performance metrics & next-quarter execution roadmap",
                speakerNotes = "Welcome stakeholders and state the core takeaway within the first 30 seconds."
            ),
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.AGENDA,
                kicker = "01 / AGENDA",
                title = "What We Will Cover",
                bullets = listOf(
                    "Market context & core problem statement",
                    "Before vs. after workflow transformation",
                    "Headline KPIs & measured team impact",
                    "Quarterly revenue momentum breakdown",
                    "Execution roadmap & immediate next steps"
                ),
                speakerNotes = "Briefly outline the narrative arc so executives know where decisions sit."
            ),
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.TWO_COLUMN,
                kicker = "02 / COMPARISON",
                title = "From Fragmented Tools to One Studio",
                leftColumnTitle = "Legacy Friction",
                leftColumnItems = listOf(
                    "Docs, sheets, and decks scattered across apps",
                    "Hours lost weekly to manual layout tweaking",
                    "Inconsistent brand styling and RTL alignment"
                ),
                rightColumnTitle = "Unified Solution",
                rightColumnItems = listOf(
                    "Single studio for Word, Excel, and Slides",
                    "Live AI drafting, formulas & slide formatting",
                    "One-tap native .docx, .xlsx, .pptx & .pdf export"
                ),
                speakerNotes = "Contrast manual formatting overhead against instant native export."
            ),
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.KPI_METRICS,
                kicker = "03 / TRACTION",
                title = "Headline Impact Metrics",
                subtitle = "Measured across active pilot teams over 90 days",
                metrics = listOf(
                    OfficeMetricItem("Delivery Speed", "3.2x", "Faster turnaround"),
                    OfficeMetricItem("Time Saved", "64%", "Less manual rework"),
                    OfficeMetricItem("Quality Score", "96%", "Stakeholder rating"),
                    OfficeMetricItem("Revenue Lift", "+41%", "Quarter over quarter")
                ),
                speakerNotes = "Highlight the 64% reduction in formatting effort as the primary ROI driver."
            ),
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.CHART_BARS,
                kicker = "04 / PERFORMANCE",
                title = "Quarterly Revenue Momentum",
                subtitle = "Reported figures in USD thousands",
                chartBars = listOf(
                    OfficeChartBar("Q1 2026", 92.0, "$92K"),
                    OfficeChartBar("Q2 2026", 118.0, "$118K"),
                    OfficeChartBar("Q3 2026", 146.0, "$146K"),
                    OfficeChartBar("Q4 2026", 194.0, "$194K")
                ),
                speakerNotes = "Point out the steady compounding growth doubling between Q1 and Q4."
            ),
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.CONTENT_BULLETS,
                kicker = "05 / ROADMAP",
                title = "Next-Quarter Priorities",
                bullets = listOf(
                    "Expand curated industry templates for business, academic, and startup teams",
                    "Deepen formula intelligence and visual chart layouts across sheets and decks",
                    "Streamline cross-format export to PowerPoint, Google Slides, and vector PDF",
                    "Review KPI milestones bi-weekly with key stakeholders"
                ),
                speakerNotes = "Align on owners and target launch dates before closing."
            ),
            OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.QUOTE_CLOSING,
                kicker = "THANK YOU",
                title = "Ready to Move Forward",
                subtitle = "Created in Dune Office Studio · $dateStr",
                speakerNotes = "Open the floor for Q&A and confirm immediate next actions."
            )
        )

        return OfficeWorkspaceDocument(
            id = UUID.randomUUID().toString(),
            type = OfficeDocType.SLIDES_PPTX,
            title = safeTopic,
            subtitle = if (isArabic) "${slides.size} شرائح احترافية 16:9 مع ملاحظات المتحدث"
            else "${slides.size} widescreen 16:9 slides with speaker notes",
            fileNameSlug = slug,
            dateLabel = dateStr,
            categoryTag = if (isArabic) "عرض تقديمي" else "PRESENTATION",
            summary = if (isArabic) {
                "أنشأت لك عرض **$safeTopic** مكوّناً من ${slides.size} شرائح منسّقة.\n\nاضغط أدناه لفتحه أو تعديله."
            } else {
                "I designed **$safeTopic** with ${slides.size} widescreen slides.\n\nTap below to open or edit it in Slides."
            },
            theme = theme,
            isArabic = isArabic,
            buildSteps = emptyList(),
            aiActivityLog = listOf(
                if (isArabic) "إنشاء العرض (${slides.size} شرائح)" else "Created deck (${slides.size} slides)"
            ),
            slides = slides
        )
    }

    // -------------------------------------------------------------------------
    // LIVE AI COMMAND ENGINE (Works inside Studio & via Chat follow-ups!)
    // -------------------------------------------------------------------------

    fun applyAiCommand(
        doc: OfficeWorkspaceDocument,
        rawInstruction: String
    ): Pair<OfficeWorkspaceDocument, String> {
        val instruction = rawInstruction.trim()
        if (instruction.isEmpty()) return doc to ""
        val lower = instruction.lowercase(Locale.ROOT)
        val ar = doc.isArabic || instruction.any { it in '\u0600'..'\u06FF' }

        // Global theme switching commands
        val requestedTheme = when {
            lower.contains("obsidian") || lower.contains("dark theme") || lower.contains("make it dark") || lower.contains("داكن") || lower.contains("أسود") ->
                OfficeThemePreset.OBSIDIAN_NOIR
            lower.contains("warm") || lower.contains("sand") || lower.contains("دافئ") || lower.contains("رملي") ->
                OfficeThemePreset.WARM_PAPER
            lower.contains("slate") || lower.contains("navy") || lower.contains("blue") || lower.contains("أزرق") || lower.contains("تنفيذي") ->
                OfficeThemePreset.EXECUTIVE_SLATE
            lower.contains("light theme") || lower.contains("white") || lower.contains("alabaster") || lower.contains("فاتح") || lower.contains("أبيض") ->
                OfficeThemePreset.EDITORIAL_LIGHT
            else -> null
        }
        if (requestedTheme != null && instruction.length < 48) {
            val label = if (ar) requestedTheme.labelAr else requestedTheme.labelEn
            val msg = if (ar) "تم تغيير القالب إلى «$label»" else "Switched theme to $label"
            return doc.withRevision(msg) { copy(theme = requestedTheme) } to msg
        }

        return when (doc.type) {
            OfficeDocType.WORD_DOCX -> applyWordAiCommand(doc, instruction, lower, ar)
            OfficeDocType.EXCEL_XLSX -> applyExcelAiCommand(doc, instruction, lower, ar)
            OfficeDocType.SLIDES_PPTX -> applySlidesAiCommand(doc, instruction, lower, ar)
        }
    }

    private fun applyWordAiCommand(
        doc: OfficeWorkspaceDocument,
        instruction: String,
        lower: String,
        ar: Boolean
    ): Pair<OfficeWorkspaceDocument, String> {
        return when {
            lower.contains("summary") || lower.contains("ملخص") -> {
                val b = block(
                    OfficeBlockType.CALLOUT,
                    text = if (ar) "يُلخّص «${doc.title}» أهم النقاط العملية ومؤشرات الأداء وخطة العمل المباشرة لتسريع اتخاذ القرار وضمان وضوح المخرجات."
                    else "${doc.title} synthesizes core insights, quantified performance benchmarks, and a concise action plan for rapid executive approval.",
                    subtext = if (ar) "ملخص تنفيذي" else "Executive Summary"
                )
                val msg = if (ar) "تمت إضافة ملخص تنفيذي في أعلى المستند" else "Inserted Executive Summary callout"
                doc.withRevision(msg) { copy(docBlocks = listOf(b) + docBlocks) } to msg
            }

            lower.contains("table") || lower.contains("comparison") || lower.contains("جدول") || lower.contains("مقارنة") -> {
                val b = block(
                    OfficeBlockType.TABLE,
                    text = if (ar) "جدول مقارنة الخيارات:" else "Options Comparison Matrix:",
                    tableHeaders = if (ar) listOf("المعيار", "الخيار أ", "الخيار ب", "التوصية")
                    else listOf("Criterion", "Option A", "Option B", "Recommended"),
                    tableRows = if (ar) listOf(
                        listOf("التكلفة الأولية", "منخفضة", "متوسطة", "الخيار أ"),
                        listOf("سرعة التنفيذ", "4 أسابيع", "8 أسابيع", "الخيار أ"),
                        listOf("القابلية للتوسع", "جيدة", "ممتازة", "الخيار ب")
                    ) else listOf(
                        listOf("Upfront Cost", "Low", "Moderate", "Option A"),
                        listOf("Time to Launch", "4 Weeks", "8 Weeks", "Option A"),
                        listOf("Scalability", "Good", "Enterprise", "Option B")
                    )
                )
                val msg = if (ar) "تمت إضافة جدول مقارنة منسق" else "Added comparison table"
                doc.withRevision(msg) { copy(docBlocks = docBlocks + b) } to msg
            }

            lower.contains("kpi") || lower.contains("metric") || lower.contains("مؤشر") || lower.contains("أرقام") -> {
                val b = block(
                    OfficeBlockType.KPI_ROW,
                    metrics = if (ar) listOf(
                        OfficeMetricItem("معدل الإنجاز", "94%", "+8% هذا الشهر"),
                        OfficeMetricItem("توفير التكلفة", "$14.2K", "سنوياً"),
                        OfficeMetricItem("تقييم الجودة", "4.9/5", "ممتاز")
                    ) else listOf(
                        OfficeMetricItem("Completion", "94%", "+8% this month"),
                        OfficeMetricItem("Cost Savings", "$14.2K", "Annualized"),
                        OfficeMetricItem("Quality Rating", "4.9/5", "Verified")
                    )
                )
                val msg = if (ar) "تمت إضافة شريط مؤشرات الأداء" else "Added KPI metrics strip"
                doc.withRevision(msg) { copy(docBlocks = docBlocks + b) } to msg
            }

            lower.contains("signature") || lower.contains("sign") || lower.contains("توقيع") || lower.contains("اعتماد") -> {
                val b = block(
                    OfficeBlockType.SIGNATURE,
                    text = if (ar) "الاعتماد والتوقيع الرسمي" else "Authorized Approval Signature",
                    subtext = "${doc.author} · ${doc.dateLabel}"
                )
                val msg = if (ar) "تمت إضافة خانة التوقيع والاعتماد" else "Added signature block"
                doc.withRevision(msg) { copy(docBlocks = docBlocks + b) } to msg
            }

            lower.contains("risk") || lower.contains("recommend") || lower.contains("checklist") ||
                lower.contains("توصي") || lower.contains("مخاطر") || lower.contains("قائمة") -> {
                val h = block(
                    OfficeBlockType.HEADING_1,
                    if (ar) "المخاطر وخطوات التخفيف" else "Risks & Next-Step Checklist"
                )
                val list = block(
                    OfficeBlockType.BULLET_LIST,
                    items = if (ar) listOf(
                        "مراجعة الجداول الزمنية أسبوعياً لتفادي أي تأخير في الاعتماد.",
                        "تخصيص احتياطي ميزانية بنسبة 10% للبنود الطارئة.",
                        "توثيق كل تسليم مرحلي ومشاركته بصيغة DOCX و PDF."
                    ) else listOf(
                        "Review milestone schedules weekly to flag blockers early.",
                        "Reserve a 10% contingency buffer for unexpected scope adjustments.",
                        "Archive each approved revision in native DOCX & PDF formats."
                    )
                )
                val msg = if (ar) "تمت إضافة قسم المخاطر والتوصيات" else "Added risks & checklist section"
                doc.withRevision(msg) { copy(docBlocks = docBlocks + h + list) } to msg
            }

            else -> {
                val heading = block(OfficeBlockType.HEADING_2, instruction.take(64))
                val body = block(
                    OfficeBlockType.PARAGRAPH,
                    if (ar) "تفصيل إضافي حول «$instruction»: تم إدراج هذا القسم لرفع شمولية المستند وتوضيح الخطوات العملية ومعايير القياس المرتبطة بـ «${doc.title}». يمكنك النقر على النص لتعديله مباشرة قبل التصدير."
                    else "Expanded details regarding \"$instruction\": This section strengthens ${doc.title} with clear execution criteria, owner alignment, and measurable deliverables. Tap directly to refine before exporting."
                )
                val msg = if (ar) "تمت إضافة قسم جديد: ${instruction.take(28)}" else "Added section: ${instruction.take(28)}"
                doc.withRevision(msg) { copy(docBlocks = docBlocks + heading + body) } to msg
            }
        }
    }

    private fun applyExcelAiCommand(
        doc: OfficeWorkspaceDocument,
        instruction: String,
        lower: String,
        ar: Boolean
    ): Pair<OfficeWorkspaceDocument, String> {
        val activeIdx = doc.activeSheetIndex.coerceIn(0, (doc.sheets.size - 1).coerceAtLeast(0))
        val sheet = doc.sheets.getOrNull(activeIdx) ?: return doc to ""
        val colCount = sheet.headers.size.coerceAtLeast(1)

        fun updateActiveSheet(newSheet: OfficeSheet, msg: String): Pair<OfficeWorkspaceDocument, String> {
            val nextSheets = doc.sheets.mapIndexed { i, s -> if (i == activeIdx) newSheet else s }
            return doc.withRevision(msg) { copy(sheets = nextSheets) } to msg
        }

        return when {
            lower.contains("sum") || lower.contains("total") || lower.contains("مجموع") || lower.contains("إجمالي") || lower.contains("اجمالي") -> {
                val lastDataRow = sheet.rows.size + 1 // Excel 1-based row of last existing row
                val totalRow = List(colCount) { c ->
                    if (c == 0) {
                        if (ar) "الإجمالي" else "Total"
                    } else {
                        val fmt = sheet.columnFormats.getOrNull(c) ?: SheetColumnFormat.TEXT
                        val letter = OfficeFormulaEngine.columnIndexToLetter(c)
                        when (fmt) {
                            SheetColumnFormat.CURRENCY_USD, SheetColumnFormat.NUMBER ->
                                if (lastDataRow >= 2) "=SUM(${letter}2:${letter}$lastDataRow)" else "0"
                            SheetColumnFormat.PERCENT ->
                                if (lastDataRow >= 2) "=AVERAGE(${letter}2:${letter}$lastDataRow)" else "0"
                            SheetColumnFormat.TEXT -> ""
                        }
                    }
                }
                val msg = if (ar) "تمت إضافة صف الإجمالي بمعادلة =SUM" else "Added =SUM total row"
                updateActiveSheet(sheet.copy(rows = sheet.rows + listOf(totalRow)), msg)
            }

            lower.contains("average") || lower.contains("avg") || lower.contains("متوسط") || lower.contains("معدل") -> {
                val lastDataRow = sheet.rows.size + 1
                val avgRow = List(colCount) { c ->
                    if (c == 0) {
                        if (ar) "المتوسط" else "Average"
                    } else {
                        val fmt = sheet.columnFormats.getOrNull(c) ?: SheetColumnFormat.TEXT
                        val letter = OfficeFormulaEngine.columnIndexToLetter(c)
                        if (fmt != SheetColumnFormat.TEXT && lastDataRow >= 2) {
                            "=AVERAGE(${letter}2:${letter}$lastDataRow)"
                        } else ""
                    }
                }
                val msg = if (ar) "تمت إضافة صف المتوسط بمعادلة =AVERAGE" else "Added =AVERAGE row"
                updateActiveSheet(sheet.copy(rows = sheet.rows + listOf(avgRow)), msg)
            }

            lower.contains("new sheet") || lower.contains("add sheet") || lower.contains("summary sheet") ||
                lower.contains("ورقة جديدة") || lower.contains("صفحة جديدة") || lower.contains("ملخص") -> {
                val firstNumCol = sheet.columnFormats.indexOfFirst {
                    it == SheetColumnFormat.CURRENCY_USD || it == SheetColumnFormat.NUMBER
                }.takeIf { it >= 0 } ?: 1
                val numericVals = sheet.rows.indices.mapNotNull { r ->
                    OfficeFormulaEngine.evaluateCell(sheet, r, firstNumCol).numeric
                }
                val sumVal = numericVals.sum()
                val avgVal = if (numericVals.isEmpty()) 0.0 else sumVal / numericVals.size
                val maxVal = numericVals.maxOrNull() ?: 0.0
                val summarySheet = OfficeSheet(
                    id = UUID.randomUUID().toString(),
                    name = if (ar) "تحليل ${doc.sheets.size + 1}" else "Analytics ${doc.sheets.size + 1}",
                    headers = if (ar) listOf("المقياس", "القيمة", "المصدر") else listOf("KPI Metric", "Value", "Source Sheet"),
                    columnFormats = listOf(SheetColumnFormat.TEXT, sheet.columnFormats.getOrElse(firstNumCol) { SheetColumnFormat.NUMBER }, SheetColumnFormat.TEXT),
                    rows = listOf(
                        listOf(if (ar) "عدد السجلات" else "Row Count", "${sheet.rows.size}", sheet.name),
                        listOf(if (ar) "المجموع التقديري" else "Computed Sum", String.format(Locale.US, "%.2f", sumVal), sheet.headers.getOrElse(firstNumCol) { "Col" }),
                        listOf(if (ar) "المتوسط" else "Average Value", String.format(Locale.US, "%.2f", avgVal), sheet.name),
                        listOf(if (ar) "أعلى قيمة" else "Peak Value", String.format(Locale.US, "%.2f", maxVal), sheet.name)
                    )
                )
                val msg = if (ar) "تم إنشاء ورقة تحليل جديدة «${summarySheet.name}»" else "Added new sheet \"${summarySheet.name}\""
                doc.withRevision(msg) {
                    copy(sheets = sheets + summarySheet, activeSheetIndex = sheets.size)
                } to msg
            }

            lower.contains("column") || lower.contains("عمود") -> {
                val colTitle = if (ar) "نسبة الزيادة" else "Growth +10%"
                val sourceCol = sheet.columnFormats.indexOfFirst {
                    it == SheetColumnFormat.CURRENCY_USD || it == SheetColumnFormat.NUMBER
                }.takeIf { it >= 0 } ?: 1
                val srcLetter = OfficeFormulaEngine.columnIndexToLetter(sourceCol)
                val nextHeaders = sheet.headers + colTitle
                val nextFormats = sheet.columnFormats + sheet.columnFormats.getOrElse(sourceCol) { SheetColumnFormat.NUMBER }
                val nextRows = sheet.rows.mapIndexed { rIdx, row ->
                    val padded = row + List((colCount - row.size).coerceAtLeast(0)) { "" }
                    padded + "=${srcLetter}${rIdx + 2}*1.10"
                }
                val msg = if (ar) "تمت إضافة عمود «$colTitle» بمعادلة تلقائية" else "Added \"$colTitle\" formula column"
                updateActiveSheet(sheet.copy(headers = nextHeaders, columnFormats = nextFormats, rows = nextRows), msg)
            }

            else -> {
                // Insert a smart new data row (extracting numbers if present in the instruction)
                val nums = Regex("[0-9]+(?:\\.[0-9]+)?").findAll(instruction).map { it.value }.toList()
                val label = instruction.replace(Regex("^(add row|add|أضف صف|اضف صف|أضف|اضف)\\s*", RegexOption.IGNORE_CASE), "")
                    .trim().take(28).ifBlank { if (ar) "بند جديد ${sheet.rows.size + 1}" else "New Item ${sheet.rows.size + 1}" }
                val newRow = List(colCount) { c ->
                    when {
                        c == 0 -> label
                        c - 1 < nums.size -> nums[c - 1]
                        sheet.columnFormats.getOrNull(c) == SheetColumnFormat.CURRENCY_USD -> "1250"
                        sheet.columnFormats.getOrNull(c) == SheetColumnFormat.NUMBER -> "10"
                        sheet.columnFormats.getOrNull(c) == SheetColumnFormat.PERCENT -> "0.15"
                        else -> ""
                    }
                }
                val msg = if (ar) "تمت إضافة صف: $label" else "Added row: $label"
                updateActiveSheet(sheet.copy(rows = sheet.rows + listOf(newRow)), msg)
            }
        }
    }

    private fun applySlidesAiCommand(
        doc: OfficeWorkspaceDocument,
        instruction: String,
        lower: String,
        ar: Boolean
    ): Pair<OfficeWorkspaceDocument, String> {
        val nextNum = String.format(Locale.US, "%02d", doc.slides.size)
        val newSlide = when {
            lower.contains("kpi") || lower.contains("metric") || lower.contains("مؤشر") || lower.contains("أرقام") -> OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.KPI_METRICS,
                kicker = if (ar) "$nextNum / المؤشرات" else "$nextNum / METRICS",
                title = if (ar) "أبرز مؤشرات الأداء الإضافية" else "Key Performance Snapshot",
                subtitle = if (ar) "تم التوليد تلقائياً عبر AI Studio" else "Generated inside Dune Office Studio",
                metrics = if (ar) listOf(
                    OfficeMetricItem("النمو الشهري", "+24%", "متسارع"),
                    OfficeMetricItem("الاحتفاظ", "93%", "+5% تحسن"),
                    OfficeMetricItem("صافي الترويج", "68 NPS", "رائد بالسوق")
                ) else listOf(
                    OfficeMetricItem("MoM Growth", "+24%", "Accelerating"),
                    OfficeMetricItem("Retention", "93%", "+5 pts"),
                    OfficeMetricItem("NPS Score", "68", "Top quartile")
                ),
                speakerNotes = if (ar) "اشرح أسباب التحسن المستمر في كل مؤشر." else "Walk through the drivers behind each headline metric."
            )

            lower.contains("chart") || lower.contains("graph") || lower.contains("رسم") || lower.contains("بياني") -> OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.CHART_BARS,
                kicker = if (ar) "$nextNum / رسم بياني" else "$nextNum / CHART",
                title = if (ar) "مقارنة الأداء حسب الفئة" else "Performance Breakdown by Segment",
                chartBars = if (ar) listOf(
                    OfficeChartBar("الشركات", 164.0, "$164K"),
                    OfficeChartBar("الأفراد", 128.0, "$128K"),
                    OfficeChartBar("التعليم", 86.0, "$86K"),
                    OfficeChartBar("الشركاء", 62.0, "$62K")
                ) else listOf(
                    OfficeChartBar("Enterprise", 164.0, "$164K"),
                    OfficeChartBar("Pro Teams", 128.0, "$128K"),
                    OfficeChartBar("Education", 86.0, "$86K"),
                    OfficeChartBar("Partners", 62.0, "$62K")
                )
            )

            lower.contains("compare") || lower.contains("split") || lower.contains("two column") ||
                lower.contains("مقارنة") || lower.contains("عمود") -> OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.TWO_COLUMN,
                kicker = if (ar) "$nextNum / مقارنة" else "$nextNum / COMPARISON",
                title = if (ar) "مقارنة استراتيجية سريعة" else "Side-by-Side Comparison",
                leftColumnTitle = if (ar) "الخيار القياسي" else "Baseline Plan",
                leftColumnItems = if (ar) listOf("تكلفة إطلاق محدودة", "تنفيذ تدريجي خلال 8 أسابيع", "تركيز على المزايا الأساسية")
                else listOf("Lower initial investment", "8-week phased rollout", "Core feature coverage"),
                rightColumnTitle = if (ar) "الخيار المتقدم" else "Accelerated Plan",
                rightColumnItems = if (ar) listOf("تغطية شاملة لكافة الفرق", "أتمتة كاملة وتكاملات مباشرة", "أثر أسرع على الإيرادات")
                else listOf("Full organization rollout", "Automated exports & workflows", "Faster revenue payback")
            )

            lower.contains("closing") || lower.contains("thank") || lower.contains("خاتمة") || lower.contains("شكر") -> OfficeSlide(
                id = UUID.randomUUID().toString(),
                layout = OfficeSlideLayout.QUOTE_CLOSING,
                kicker = if (ar) "الختام" else "NEXT STEPS",
                title = if (ar) "شكراً لاهتمامكم" else "Thank You & Q&A",
                subtitle = doc.title
            )

            else -> {
                val cleanTitle = instruction.replace(Regex("^(add a slide about|add slide about|add slide|أضف شريحة عن|اضف شريحة عن|أضف شريحة|اضف شريحة)\\s*", RegexOption.IGNORE_CASE), "")
                    .trim().take(54).ifBlank { if (ar) "شريحة جديدة" else "New Highlight Slide" }
                OfficeSlide(
                    id = UUID.randomUUID().toString(),
                    layout = OfficeSlideLayout.CONTENT_BULLETS,
                    kicker = if (ar) "$nextNum / محور إضافي" else "$nextNum / FOCUS",
                    title = cleanTitle,
                    bullets = if (ar) listOf(
                        "تعريف واضح للأهداف والنتائج القابلة للقياس حول «$cleanTitle».",
                        "تحديد الأولويات المباشرة ومراحل التنفيذ للفريق المسؤول.",
                        "مواءمة الموارد والجدول الزمني مع أهداف الربع الحالي."
                    ) else listOf(
                        "Define measurable outcomes and ownership for $cleanTitle.",
                        "Sequence high-impact deliverables across the upcoming sprint.",
                        "Align budget, timeline, and stakeholder review checkpoints."
                    ),
                    speakerNotes = if (ar) "أضف أمثلة عملية مرتبطة بـ $cleanTitle." else "Expand with one concrete example tied to $cleanTitle."
                )
            }
        }

        val insertAt = if (doc.slides.lastOrNull()?.layout == OfficeSlideLayout.QUOTE_CLOSING &&
            newSlide.layout != OfficeSlideLayout.QUOTE_CLOSING
        ) {
            (doc.slides.size - 1).coerceAtLeast(0)
        } else {
            doc.slides.size
        }
        val nextSlides = doc.slides.toMutableList().apply { add(insertAt, newSlide) }
        val msg = if (ar) "تمت إضافة الشريحة: ${newSlide.title}" else "Added slide: ${newSlide.title}"
        return doc.withRevision(msg) {
            copy(slides = nextSlides, activeSlideIndex = insertAt)
        } to msg
    }

    private fun OfficeWorkspaceDocument.withRevision(
        logEntry: String,
        transform: OfficeWorkspaceDocument.() -> OfficeWorkspaceDocument
    ): OfficeWorkspaceDocument = transform().copy(
        version = version + 1,
        updatedAtMillis = System.currentTimeMillis(),
        aiActivityLog = (listOf(logEntry) + aiActivityLog).take(12)
    )

    private fun block(
        type: OfficeBlockType,
        text: String = "",
        subtext: String = "",
        items: List<String> = emptyList(),
        tableHeaders: List<String> = emptyList(),
        tableRows: List<List<String>> = emptyList(),
        metrics: List<OfficeMetricItem> = emptyList()
    ) = OfficeDocBlock(
        id = UUID.randomUUID().toString(),
        type = type,
        text = text,
        subtext = subtext,
        items = items,
        tableHeaders = tableHeaders,
        tableRows = tableRows,
        metrics = metrics
    )

    private fun extractCleanTopic(raw: String, isArabic: Boolean): String {
        var s = raw.trim()
            .replace(Regex("^/(?:doc|word|excel|sheet|slides|ppt|office|pdf)\\s*", RegexOption.IGNORE_CASE), "")
        val prefixesEn = listOf(
            "create an ", "create a ", "create ", "make an ", "make a ", "make ",
            "build an ", "build a ", "build ", "generate an ", "generate a ", "generate ",
            "write an ", "write a ", "write ", "prepare an ", "prepare a ", "design a ", "draft a "
        )
        val prefixesAr = listOf(
            "أنشئ لي ", "انشئ لي ", "أنشي لي ", "انشي لي ", "أنشئ ", "انشئ ", "أنشي ", "انشي ",
            "اعمل لي ", "اعمل ", "سوّ لي ", "سوي لي ", "سوي ",
            "اصنع لي ", "اكتب لي ", "اكتب ", "صمم لي ", "صمم ", "جهّز لي ", "جهز لي ", "جهز "
        )
        val allPrefixes = if (isArabic) prefixesAr + prefixesEn else prefixesEn + prefixesAr
        for (p in allPrefixes) {
            if (s.lowercase(Locale.ROOT).startsWith(p)) {
                s = s.substring(p.length).trim()
                break
            }
        }
        s = s.replace(
            Regex("\\b(word document|word file|word doc|google docs|google doc|google sheets|google sheet|google slides|powerpoint|pitch deck|presentation|spreadsheet|excel file|excel sheet|excel|docx|xlsx|pptx|docs|doc|sheets|sheet|slides|slide|about|for|on)\\b", RegexOption.IGNORE_CASE),
            " "
        )
        s = s.replace(
            Regex("(ملف وورد|مستند وورد|ملف إكسل|ملف اكسل|جدول إكسل|جدول اكسل|جدول بيانات|عرض باوربوينت|عرض بوربوينت|عرض تقديمي|عرض شرائح|باوربوينت|بوربوينت|وورد|إكسل|اكسل|سلايدات|شرائح|دوكس|مستند|ملف|حول|عن|بصيغة|بالمعادلات)"),
            " "
        )
        s = s.replace(Regex("\\s+"), " ").trim(' ', ':', '-', '،', '.', '"', '\'')
        if (s.length < 3) return ""
        return if (!isArabic) {
            s.split(' ').joinToString(" ") { w ->
                w.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString() }
            }.take(60)
        } else {
            s.take(60)
        }
    }

    private fun slugify(topic: String, fallback: String): String {
        val ascii = topic.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(30)
        return ascii.ifBlank { fallback }
    }
}
