package com.example.data

import com.example.model.WorkspaceConnector
import java.util.Locale

enum class ConnectorAction {
    CONNECT,
    DISCONNECT
}

data class ConnectorCommand(
    val action: ConnectorAction,
    val connectors: List<WorkspaceConnector>,
    val isStandalone: Boolean
)

/**
 * Pure intent parser for natural-language requests to connect or disconnect
 * Dune's workspace connectors right from chat (English & Arabic, including common typos).
 */
internal object ConnectorIntentParser {

    private val questionOrCodePrefixes = listOf(
        "how ", "how to", "how do", "how can", "what ", "why ", "explain ", "write code",
        "build ", "create ", "implement ", "code ", "tutorial", "guide ",
        "كيف ", "ما هو", "ما هي", "اشرح ", "لماذا ", "اكتب كود"
    )

    private val disconnectRegex = Regex(
        "\\b(disconnect|unlink|disable|turn\\s+off|switch\\s+off|detach|remove|drop|shut\\s+off)\\b|" +
            "افصل|إفصل|اقطع\\s+الاتصال|ألغِ\\s*ربط|الغي\\s*ربط|الغاء\\s*ربط|إلغاء\\s*ربط|فك\\s*ربط|أوقف|اوقف|عطّل|عطل|ايقاف|إيقاف|أزل|ازل",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val connectRegex = Regex(
        "\\b(connect|link|enable|turn\\s+on|switch\\s+on|attach|hook\\s+up|pair|activate|reconnect)\\b|" +
            "اربط|إربط|وصّل|وصل|شغّل|شغل|فعّل|فعل|إعادة\\s*ربط|اعادة\\s*ربط",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val allTargetsRegex = Regex(
        "\\b(all\\s+connectors|all\\s+apps|all\\s+tools|everything|all\\s+of\\s+them|all)\\b|" +
            "كل\\s+الروابط|جميع\\s+الروابط|كل\\s+التطبيقات|الكل",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val compoundMarkers = Regex(
        "\\b(and\\s+(then\\s+)?(show|check|read|list|find|search|summarize|summary|draft|write|send|open|create|make|build|run|tell|get|fetch|give|explain|translate|analyze|compare|help)|then\\s+|also\\s+|after\\s+that|please\\s+check|please\\s+read|please\\s+show|please\\s+summarize)\\b|" +
            "ثم\\s+|وبعدها|و\\s*(اعرض|أعرض|شوف|افحص|لخص|لخّص|اكتب|أنشئ|انشئ|ابحث|اقرأ|أقرأ|ارسل|أرسل|احضر|هات|اعطني|أعطني|افتح|ساعدني)",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val connectorMatchers: List<Pair<WorkspaceConnector, Regex>> = listOf(
        WorkspaceConnector.GMAIL to Regex(
            "\\b(g-?mail|g-?e-?mail|gimail|gmial|e-?mail|emails|mail|inbox|my\\s+mail)\\b|" +
                "جيميل|جي\\s*ميل|البريد\\s+الإلكتروني|البريد\\s+الالكتروني|بريدي|البريد|الإيميل|الايميل|ايميلي|إيميلي|إيميل|ايميل",
            setOf(RegexOption.IGNORE_CASE)
        ),
        WorkspaceConnector.DRIVE to Regex(
            "\\b(google\\s+drive|g-?drive|drive|driv)\\b|جوجل\\s+درايف|غوغل\\s+درايف|درايف",
            setOf(RegexOption.IGNORE_CASE)
        ),
        WorkspaceConnector.DOCS to Regex(
            "\\b(google\\s+docs?|g-?docs?|docs|documents?)\\b|جوجل\\s+دوكس|غوغل\\s+دوكس|مستندات\\s+جوجل|مستندات|دوكس",
            setOf(RegexOption.IGNORE_CASE)
        ),
        WorkspaceConnector.SHEETS to Regex(
            "\\b(google\\s+sheets?|g-?sheets?|sheets|spreadsheet|spreadsheets)\\b|جوجل\\s+شيت|غوغل\\s+شيت|جداول\\s+جوجل|شيتس|شيت|جداول",
            setOf(RegexOption.IGNORE_CASE)
        ),
        WorkspaceConnector.COLAB_MCP to Regex(
            "\\b(google\\s+colab|colab\\s+mcp|colab|colaboratory)\\b|جوجل\\s+كولاب|غوغل\\s+كولاب|كولاب",
            setOf(RegexOption.IGNORE_CASE)
        ),
        WorkspaceConnector.GITHUB to Regex(
            "\\b(git-?hub|githb|git\\s+repo)\\b|جيت\\s*هاب|غيت\\s*هاب|جيتهاب",
            setOf(RegexOption.IGNORE_CASE)
        ),
        WorkspaceConnector.FIREBASE to Regex(
            "\\b(fire-?base|firestore)\\b|فاير\\s*بيس|فايربيس|فايرستور",
            setOf(RegexOption.IGNORE_CASE)
        ),
        WorkspaceConnector.MAPS to Regex(
            "\\b(google\\s+maps?|g-?maps?|maps)\\b|خرائط\\s+جوجل|خرائط\\s+غوغل|خرائط|مابز",
            setOf(RegexOption.IGNORE_CASE)
        ),
        WorkspaceConnector.WEBSITE_MCP to Regex(
            "\\b(website\\s+mcp|site\\s+mcp|my\\s+website|mcp\\s+site)\\b|موقع\\s+mcp|موقعي\\s+عبر\\s+mcp|ربط\\s+موقعي",
            setOf(RegexOption.IGNORE_CASE)
        )
    )

    fun parse(rawText: String): ConnectorCommand? {
        val text = rawText.trim()
        if (text.isEmpty() || text.length > 180) return null
        val lower = text.lowercase(Locale.ROOT)
        if (questionOrCodePrefixes.any { lower.startsWith(it) }) return null
        if (text.endsWith("?") || text.endsWith("؟")) return null

        val action = when {
            disconnectRegex.containsMatchIn(text) -> ConnectorAction.DISCONNECT
            connectRegex.containsMatchIn(text) -> ConnectorAction.CONNECT
            else -> return null
        }

        val matched = connectorMatchers
            .filter { (_, regex) -> regex.containsMatchIn(text) }
            .map { (connector, _) -> connector }

        val targets = if (matched.isNotEmpty()) {
            matched.distinct()
        } else if (allTargetsRegex.containsMatchIn(text)) {
            WorkspaceConnector.entries.toList()
        } else {
            return null
        }

        val wordCount = text.split(Regex("\\s+")).size
        val isStandalone = !compoundMarkers.containsMatchIn(text) && wordCount <= 10
        return ConnectorCommand(
            action = action,
            connectors = targets,
            isStandalone = isStandalone
        )
    }

    fun displayName(connector: WorkspaceConnector, isArabic: Boolean): String = when (connector) {
        WorkspaceConnector.GMAIL -> "Gmail"
        WorkspaceConnector.DRIVE -> "Google Drive"
        WorkspaceConnector.DOCS -> "Google Docs"
        WorkspaceConnector.SHEETS -> "Google Sheets"
        WorkspaceConnector.COLAB_MCP -> "Google Colab MCP"
        WorkspaceConnector.GITHUB -> "GitHub"
        WorkspaceConnector.FIREBASE -> "Firebase"
        WorkspaceConnector.MAPS -> "Google Maps"
        WorkspaceConnector.WEBSITE_MCP -> if (isArabic) "موقعك عبر MCP" else "Website MCP"
    }
}
