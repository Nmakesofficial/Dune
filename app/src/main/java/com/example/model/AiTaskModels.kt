package com.example.model

import androidx.compose.runtime.Immutable

enum class AiTaskCategory(val id: String) {
    EMAIL("email"),
    DOCS("docs"),
    SHEETS("sheets"),
    WEBSITE_MCP("website_mcp")
}

enum class AiTaskRunStatus {
    DONE,
    NEEDS_AUTH,
    ERROR
}

@Immutable
data class WebsiteMcpTool(
    val name: String,
    val description: String = "",
    val parameterNames: List<String> = emptyList(),
    /** Raw JSON Schema of the tool input, as advertised by `tools/list` (empty when unknown). */
    val inputSchemaJson: String = "",
    /** True for tools that delete/remove data: never run automatically by the AI agent. */
    val isDestructive: Boolean = false
)

@Immutable
data class WebsiteMcpSite(
    val id: String,
    val name: String,
    val siteUrl: String,
    val mcpEndpointUrl: String,
    val hasTokenInSession: Boolean = false,
    val isBuiltByDune: Boolean = false,
    val tools: List<WebsiteMcpTool> = emptyList(),
    val lastConnectedAtMillis: Long? = null,
    val lastStatus: String? = null
)

@Immutable
data class EmailSummaryItem(
    val id: String,
    val threadId: String = "",
    val from: String,
    val subject: String,
    val dateLabel: String = "",
    val snippet: String = ""
)

@Immutable
data class GmailInboxWidgetData(
    val unreadCount: Int = 0,
    val emails: List<EmailSummaryItem> = emptyList(),
    val query: String = "",
    val isArabic: Boolean = false
)

@Immutable
data class WorkspaceDocItem(
    val id: String,
    val name: String,
    val webViewLink: String? = null,
    val modifiedTime: String? = null
)

@Immutable
data class WorkspaceSheetItem(
    val id: String,
    val name: String,
    val webViewLink: String? = null,
    val modifiedTime: String? = null
)

@Immutable
data class AiTaskRunRecord(
    val id: String,
    val category: AiTaskCategory,
    val title: String,
    val resultSummary: String,
    val status: AiTaskRunStatus,
    val targetUrl: String? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Immutable
data class AiTaskUiState(
    val activeTab: AiTaskCategory = AiTaskCategory.EMAIL,
    val isGoogleTaskAuthorized: Boolean = false,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val recentEmails: List<EmailSummaryItem> = emptyList(),
    val recentDocs: List<WorkspaceDocItem> = emptyList(),
    val recentSheets: List<WorkspaceSheetItem> = emptyList(),
    val connectedWebsites: List<WebsiteMcpSite> = emptyList(),
    val selectedWebsiteId: String? = null,
    val lastToolOutput: String? = null,
    val recentRuns: List<AiTaskRunRecord> = emptyList()
) {
    val selectedWebsite: WebsiteMcpSite?
        get() = connectedWebsites.firstOrNull { it.id == selectedWebsiteId }
            ?: connectedWebsites.firstOrNull()
}
