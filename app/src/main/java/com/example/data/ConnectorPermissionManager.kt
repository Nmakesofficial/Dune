package com.example.data

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Coarse risk/UX category displayed as icon color & section grouping.
 * Actual enforcement uses [ConnectorCapability] so each action is authorized independently.
 */
enum class ConnectorPermissionScope(
    val id: String,
    val labelEn: String,
    val labelAr: String
) {
    LOCATION("location", "Device location", "موقع الجهاز"),
    READ("read", "Read access", "صلاحية القراءة"),
    WRITE("write", "Write & send", "الكتابة والإرسال"),
    DELETE("delete", "Delete action", "إجراء حذف");

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn
}

/**
 * Granular per-capability permissions so granting one action (e.g. searching Gmail or reading
 * GitHub repo lists) never automatically authorizes unrelated actions (e.g. sending email or
 * modifying repository code).
 */
enum class ConnectorCapability(
    val id: String,
    val connector: ConnectorId,
    val scope: ConnectorPermissionScope,
    val labelEn: String,
    val labelAr: String,
    val accessSummaryEn: String,
    val accessSummaryAr: String
) {
    // Google Maps / Device Location
    MAPS_LOCATION(
        "maps:location", ConnectorId.MAPS, ConnectorPermissionScope.LOCATION,
        "Device location", "موقع الجهاز",
        "Reads your approximate or precise device coordinates once for this search/route.",
        "يستخدم إحداثيات موقع جهازك مرة واحدة للبحث عن الأماكن أو المسارات القريبة."
    ),

    // Gmail
    GMAIL_SEARCH_EMAILS(
        "gmail:search_emails", ConnectorId.GMAIL, ConnectorPermissionScope.READ,
        "Search emails", "البحث في البريد",
        "Lists matching Gmail subjects, senders, and snippets.",
        "يعرض عناوين الرسائل والمرسلين ومقتطفاتها المطابقة لبحثك."
    ),
    GMAIL_READ_EMAIL(
        "gmail:read_email", ConnectorId.GMAIL, ConnectorPermissionScope.READ,
        "Read email contents", "قراءة محتوى البريد",
        "Reads the full text and headers of emails you ask about.",
        "يقرأ النص الكامل وترويسات الرسائل التي تطلبها."
    ),
    GMAIL_CREATE_DRAFT(
        "gmail:create_draft", ConnectorId.GMAIL, ConnectorPermissionScope.WRITE,
        "Create email drafts", "إنشاء مسودات",
        "Saves draft emails without sending them.",
        "يحفظ مسودات رسائل في Gmail دون إرسالها."
    ),
    GMAIL_SEND_EMAIL(
        "gmail:send_email", ConnectorId.GMAIL, ConnectorPermissionScope.WRITE,
        "Send emails", "إرسال بريد إلكتروني",
        "Sends email messages on your behalf from Gmail.",
        "يرسل رسائل بريد إلكتروني نيابةً عنك عبر Gmail."
    ),
    GMAIL_READ_THREAD(
        "gmail:read_thread", ConnectorId.GMAIL, ConnectorPermissionScope.READ,
        "Read email threads", "قراءة سلاسل البريد",
        "Reads complete Gmail conversation threads and attachment lists.",
        "يقرأ سلاسل المحادثات الكاملة وقائمة المرفقات في Gmail."
    ),
    GMAIL_REPLY_FORWARD(
        "gmail:reply_forward", ConnectorId.GMAIL, ConnectorPermissionScope.WRITE,
        "Reply or forward emails", "الرد أو إعادة توجيه البريد",
        "Replies to or forwards Gmail messages (always confirms before sending).",
        "يرد على الرسائل أو يعيد توجيهها (يطلب التأكيد قبل الإرسال دائماً)."
    ),
    GMAIL_DELETE_DRAFT(
        "gmail:delete_draft", ConnectorId.GMAIL, ConnectorPermissionScope.DELETE,
        "Delete email drafts", "حذف المسودات",
        "Deletes saved Gmail drafts (always confirms before deleting).",
        "يحذف المسودات المحفوظة في Gmail (يطلب التأكيد دائماً)."
    ),

    // GitHub
    GITHUB_READ_REPOS(
        "github:read_repos", ConnectorId.GITHUB, ConnectorPermissionScope.READ,
        "Read repositories", "قراءة المستودعات",
        "Reads your GitHub profile, repo list, and branch names.",
        "يقرأ ملفك الشخصي وقائمة المستودعات والفروع."
    ),
    GITHUB_READ_CONTENTS(
        "github:read_contents", ConnectorId.GITHUB, ConnectorPermissionScope.READ,
        "Read repository contents", "قراءة محتوى المستودع",
        "Lists files, reads source files, and searches code.",
        "يعرض الملفات ويقرأ الشيفرة المصدرية ويبحث فيها."
    ),
    GITHUB_READ_ISSUES_PRS(
        "github:read_issues_prs", ConnectorId.GITHUB, ConnectorPermissionScope.READ,
        "Read issues & PRs", "قراءة المشكلات وطلبات الدمج",
        "Reads issue details, pull requests, and commit history.",
        "يقرأ تفاصيل المشكلات وطلبات الدمج وسجل الالتزامات."
    ),
    GITHUB_CREATE_REPO_BRANCH(
        "github:create_repo_branch", ConnectorId.GITHUB, ConnectorPermissionScope.WRITE,
        "Create repos or branches", "إنشاء مستودع أو فرع",
        "Creates a new repository or feature branch in GitHub.",
        "ينشئ مستودعاً أو فرعاً جديداً في GitHub."
    ),
    GITHUB_CREATE_ISSUES(
        "github:create_issues", ConnectorId.GITHUB, ConnectorPermissionScope.WRITE,
        "Create & comment issues", "إنشاء مشكلات والتعليق عليها",
        "Opens new GitHub issues or posts comments.",
        "يفتح مشكلات جديدة أو يضيف تعليقات في GitHub."
    ),
    GITHUB_MODIFY_CONTENTS(
        "github:modify_contents", ConnectorId.GITHUB, ConnectorPermissionScope.WRITE,
        "Modify repository contents", "تعديل محتوى المستودع",
        "Creates or updates files on a branch in GitHub.",
        "ينشئ أو يعدّل ملفات على فرع في GitHub."
    ),
    GITHUB_MANAGE_PRS(
        "github:manage_prs", ConnectorId.GITHUB, ConnectorPermissionScope.WRITE,
        "Manage pull requests", "إدارة طلبات الدمج",
        "Opens or updates pull requests in GitHub.",
        "يفتح أو يحدّث طلبات الدمج في GitHub."
    ),
    GITHUB_MERGE_PR(
        "github:merge_pr", ConnectorId.GITHUB, ConnectorPermissionScope.DELETE,
        "Merge pull requests", "دمج طلبات الدمج",
        "Merges a pull request into a branch (always confirms before merging).",
        "يدمج طلب الدمج في الفرع المستهدف (يطلب التأكيد دائماً)."
    ),

    // Google Docs
    DOCS_SEARCH(
        "google_docs:search", ConnectorId.GOOGLE_DOCS, ConnectorPermissionScope.READ,
        "Search Google Docs", "البحث في مستندات Google",
        "Finds Docs created or opened with Dune (drive.file scope).",
        "يبحث في المستندات المرتبطة بـ Dune."
    ),
    DOCS_READ(
        "google_docs:read", ConnectorId.GOOGLE_DOCS, ConnectorPermissionScope.READ,
        "Read Google Docs", "قراءة مستندات Google",
        "Reads text inside authorized Google Docs.",
        "يقرأ النص داخل مستندات Google المصرح بها."
    ),
    DOCS_CREATE(
        "google_docs:create", ConnectorId.GOOGLE_DOCS, ConnectorPermissionScope.WRITE,
        "Create Google Docs", "إنشاء مستند Google",
        "Creates new Google Docs in your Drive.",
        "ينشئ مستندات Google جديدة في Drive."
    ),
    DOCS_MODIFY(
        "google_docs:modify", ConnectorId.GOOGLE_DOCS, ConnectorPermissionScope.WRITE,
        "Modify Google Docs", "تعديل مستندات Google",
        "Appends or updates text inside Google Docs.",
        "يضيف أو يعدّل النص داخل مستندات Google."
    ),

    // Google Sheets
    SHEETS_SEARCH(
        "google_sheets:search", ConnectorId.GOOGLE_SHEETS, ConnectorPermissionScope.READ,
        "Search Google Sheets", "البحث في جداول Google",
        "Finds spreadsheets created or opened with Dune.",
        "يبحث في جداول البيانات المرتبطة بـ Dune."
    ),
    SHEETS_READ(
        "google_sheets:read", ConnectorId.GOOGLE_SHEETS, ConnectorPermissionScope.READ,
        "Read Google Sheets", "قراءة جداول Google",
        "Reads cell values from authorized spreadsheets.",
        "يقرأ قيم الخلايا من جداول البيانات المصرح بها."
    ),
    SHEETS_CREATE(
        "google_sheets:create", ConnectorId.GOOGLE_SHEETS, ConnectorPermissionScope.WRITE,
        "Create Google Sheets", "إنشاء جدول Google",
        "Creates new spreadsheets in your Drive.",
        "ينشئ جداول بيانات جديدة في Drive."
    ),
    SHEETS_MODIFY(
        "google_sheets:modify", ConnectorId.GOOGLE_SHEETS, ConnectorPermissionScope.WRITE,
        "Modify Google Sheets", "تعديل جداول Google",
        "Writes or appends rows to spreadsheets.",
        "يكتب أو يضيف صفوفاً في جداول البيانات."
    ),

    // Google Drive
    DRIVE_SEARCH(
        "google_drive:search", ConnectorId.GOOGLE_DRIVE, ConnectorPermissionScope.READ,
        "Search Drive files", "البحث في ملفات Drive",
        "Searches authorized Google Drive files.",
        "يبحث في ملفات Google Drive المصرح بها."
    ),
    DRIVE_READ(
        "google_drive:read", ConnectorId.GOOGLE_DRIVE, ConnectorPermissionScope.READ,
        "Read Drive files", "قراءة ملفات Drive",
        "Reads authorized Google Drive file contents.",
        "يقرأ محتوى ملفات Google Drive المصرح بها."
    ),
    DRIVE_WRITE(
        "google_drive:write", ConnectorId.GOOGLE_DRIVE, ConnectorPermissionScope.WRITE,
        "Create or modify Drive files", "إنشاء أو تعديل ملفات Drive",
        "Creates folders, uploads, renames, moves, or modifies authorized Drive files.",
        "ينشئ مجلدات أو يرفع أو يعيد تسمية أو ينقل أو يعدّل ملفات Drive المصرح بها."
    ),
    DRIVE_DELETE(
        "google_drive:delete", ConnectorId.GOOGLE_DRIVE, ConnectorPermissionScope.DELETE,
        "Delete Drive files", "حذف ملفات Drive",
        "Deletes or trashes authorized Drive files (always confirms first).",
        "يحذف ملفات Drive المصرح بها (يطلب التأكيد دائماً)."
    ),

    // Firebase
    FIREBASE_READ(
        "firebase:read", ConnectorId.FIREBASE, ConnectorPermissionScope.READ,
        "Read Firestore data", "قراءة بيانات Firestore",
        "Lists and reads documents in your connected project.",
        "يعرض ويقرأ المستندات في مشروعك المتصل."
    ),
    FIREBASE_WRITE(
        "firebase:write", ConnectorId.FIREBASE, ConnectorPermissionScope.WRITE,
        "Create or update Firestore docs", "إنشاء أو تعديل مستندات Firestore",
        "Creates or updates documents in your Firestore database.",
        "ينشئ أو يعدّل المستندات في قاعدة بيانات Firestore."
    ),
    FIREBASE_DELETE(
        "firebase:delete", ConnectorId.FIREBASE, ConnectorPermissionScope.DELETE,
        "Delete Firestore documents", "حذف مستندات Firestore",
        "Permanently removes documents (always asks before running).",
        "يحذف المستندات نهائياً (يطلب التأكيد في كل مرة)."
    ),

    // Custom & MCP Connectors
    CUSTOM_READ(
        "custom:read", ConnectorId.CUSTOM_CONNECTORS, ConnectorPermissionScope.READ,
        "List & discover connector tools", "عرض أدوات الرابط المخصص",
        "Lists connected endpoints and discovers tool schemas.",
        "يعرض الروابط المتصلة ويكتشف أدواتها."
    ),
    CUSTOM_CALL_TOOL(
        "custom:call_tool", ConnectorId.CUSTOM_CONNECTORS, ConnectorPermissionScope.WRITE,
        "Call custom connector tool", "تنفيذ أداة رابط مخصص",
        "Sends parameters to the configured external HTTPS endpoint.",
        "يرسل المعاملات إلى نقطة النهاية الخارجية المهيأة."
    ),
    WEBSITE_MCP_READ(
        "website_mcp:read", ConnectorId.WEBSITE_MCP, ConnectorPermissionScope.READ,
        "Inspect Website MCP tools", "فحص أدوات Website MCP",
        "Reads metadata and schemas from your Website MCP server.",
        "يقرأ تفاصيل أدوات Website MCP."
    ),
    WEBSITE_MCP_CALL(
        "website_mcp:call", ConnectorId.WEBSITE_MCP, ConnectorPermissionScope.WRITE,
        "Call Website MCP action", "تنفيذ إجراء Website MCP",
        "Runs an action on your connected Website MCP server.",
        "ينفّذ إجراءً على خادم Website MCP المتصل."
    ),
    COLAB_MCP_CALL(
        "colab_mcp:call", ConnectorId.COLAB_MCP, ConnectorPermissionScope.WRITE,
        "Run Colab MCP action", "تنفيذ إجراء Colab MCP",
        "Runs code or manages runtimes in Google Colab.",
        "يشغّل الشيفرة أو يدير بيئات Google Colab."
    );

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn
    fun accessSummary(isArabic: Boolean): String = if (isArabic) accessSummaryAr else accessSummaryEn

    companion object {
        fun forId(id: String): ConnectorCapability? = entries.firstOrNull { it.id == id }

        fun forTool(connector: ConnectorId, toolName: String, riskLevel: ToolRiskLevel): ConnectorCapability {
            val t = toolName.lowercase()
            return when (connector) {
                ConnectorId.MAPS -> MAPS_LOCATION
                ConnectorId.GMAIL -> when (t) {
                    "gmail_search_emails", "gmail_list_drafts" -> GMAIL_SEARCH_EMAILS
                    "gmail_read_email" -> GMAIL_READ_EMAIL
                    "gmail_read_thread" -> GMAIL_READ_THREAD
                    "gmail_create_draft", "gmail_update_draft" -> GMAIL_CREATE_DRAFT
                    "gmail_delete_draft" -> GMAIL_DELETE_DRAFT
                    "gmail_reply_email", "gmail_forward_email" -> GMAIL_REPLY_FORWARD
                    "gmail_send_email" -> GMAIL_SEND_EMAIL
                    else -> if (riskLevel == ToolRiskLevel.READ) GMAIL_READ_EMAIL else GMAIL_SEND_EMAIL
                }
                ConnectorId.GITHUB -> when (t) {
                    "github_get_profile", "github_list_repos", "github_list_branches" -> GITHUB_READ_REPOS
                    "github_list_files", "github_read_file", "github_search_code" -> GITHUB_READ_CONTENTS
                    "github_list_issues", "github_get_issue", "github_list_prs", "github_get_pr",
                    "github_list_commits", "github_get_commit" -> GITHUB_READ_ISSUES_PRS
                    "github_create_repo", "github_create_branch" -> GITHUB_CREATE_REPO_BRANCH
                    "github_create_issue", "github_update_issue", "github_comment_issue" -> GITHUB_CREATE_ISSUES
                    "github_push_file" -> GITHUB_MODIFY_CONTENTS
                    "github_create_pr", "github_update_pr" -> GITHUB_MANAGE_PRS
                    "github_merge_pr" -> GITHUB_MERGE_PR
                    else -> if (riskLevel == ToolRiskLevel.READ) GITHUB_READ_CONTENTS else GITHUB_MODIFY_CONTENTS
                }
                ConnectorId.GOOGLE_DOCS -> when (t) {
                    "docs_find" -> DOCS_SEARCH
                    "docs_read" -> DOCS_READ
                    "docs_create" -> DOCS_CREATE
                    "docs_append_text", "docs_insert_text", "docs_replace_text" -> DOCS_MODIFY
                    else -> if (riskLevel == ToolRiskLevel.READ) DOCS_READ else DOCS_MODIFY
                }
                ConnectorId.GOOGLE_SHEETS -> when (t) {
                    "sheets_find" -> SHEETS_SEARCH
                    "sheets_read", "sheets_get_metadata" -> SHEETS_READ
                    "sheets_create" -> SHEETS_CREATE
                    "sheets_write_values", "sheets_append_row", "sheets_add_sheet" -> SHEETS_MODIFY
                    else -> if (riskLevel == ToolRiskLevel.READ) SHEETS_READ else SHEETS_MODIFY
                }
                ConnectorId.GOOGLE_DRIVE -> when {
                    riskLevel == ToolRiskLevel.DESTRUCTIVE_CONFIRM || t.contains("delete") -> DRIVE_DELETE
                    t.contains("search") || t.contains("list") -> DRIVE_SEARCH
                    riskLevel == ToolRiskLevel.READ -> DRIVE_READ
                    else -> DRIVE_WRITE
                }
                ConnectorId.FIREBASE -> when {
                    riskLevel == ToolRiskLevel.DESTRUCTIVE_CONFIRM || t.contains("delete") -> FIREBASE_DELETE
                    riskLevel == ToolRiskLevel.READ -> FIREBASE_READ
                    else -> FIREBASE_WRITE
                }
                ConnectorId.CUSTOM_CONNECTORS ->
                    if (riskLevel == ToolRiskLevel.READ) CUSTOM_READ else CUSTOM_CALL_TOOL
                ConnectorId.WEBSITE_MCP ->
                    if (riskLevel == ToolRiskLevel.READ) WEBSITE_MCP_READ else WEBSITE_MCP_CALL
                ConnectorId.COLAB_MCP -> COLAB_MCP_CALL
            }
        }

        fun defaultForScope(connector: ConnectorId, scope: ConnectorPermissionScope): ConnectorCapability = when (connector) {
            ConnectorId.MAPS -> MAPS_LOCATION
            ConnectorId.GMAIL -> when (scope) {
                ConnectorPermissionScope.READ -> GMAIL_READ_EMAIL
                ConnectorPermissionScope.WRITE, ConnectorPermissionScope.DELETE, ConnectorPermissionScope.LOCATION -> GMAIL_SEND_EMAIL
            }
            ConnectorId.GITHUB -> when (scope) {
                ConnectorPermissionScope.READ -> GITHUB_READ_CONTENTS
                else -> GITHUB_MODIFY_CONTENTS
            }
            ConnectorId.GOOGLE_DOCS -> if (scope == ConnectorPermissionScope.READ) DOCS_READ else DOCS_MODIFY
            ConnectorId.GOOGLE_SHEETS -> if (scope == ConnectorPermissionScope.READ) SHEETS_READ else SHEETS_MODIFY
            ConnectorId.GOOGLE_DRIVE -> if (scope == ConnectorPermissionScope.READ) DRIVE_READ else DRIVE_WRITE
            ConnectorId.FIREBASE -> when (scope) {
                ConnectorPermissionScope.READ -> FIREBASE_READ
                ConnectorPermissionScope.DELETE -> FIREBASE_DELETE
                else -> FIREBASE_WRITE
            }
            ConnectorId.CUSTOM_CONNECTORS -> if (scope == ConnectorPermissionScope.READ) CUSTOM_READ else CUSTOM_CALL_TOOL
            ConnectorId.WEBSITE_MCP -> if (scope == ConnectorPermissionScope.READ) WEBSITE_MCP_READ else WEBSITE_MCP_CALL
            ConnectorId.COLAB_MCP -> COLAB_MCP_CALL
        }
    }
}

/** User choice from the unified permission bottom sheet. */
enum class ConnectorPermissionDecision {
    ALLOW_ONCE,
    ALWAYS_ALLOW,
    DENY
}

/** UI-safe snapshot for Dune's unified Material 3 permission bottom sheet. */
data class PendingPermissionRequestUi(
    val id: String,
    val connector: ConnectorId,
    val scope: ConnectorPermissionScope,
    val title: String,
    val description: String,
    val preview: String = "",
    val isDestructive: Boolean = scope == ConnectorPermissionScope.DELETE,
    val allowAlwaysOption: Boolean = scope != ConnectorPermissionScope.DELETE,
    val isPendingConfirmation: Boolean = false,
    val capability: ConnectorCapability = ConnectorCapability.defaultForScope(connector, scope)
)

/**
 * Persists granular app-level `ALWAYS_ALLOW` capability grants in [SharedPreferences]
 * (or in-memory during unit tests when [prefs] is null), plus single-use expiring
 * `ALLOW_ONCE` temporary authorizations.
 *
 * Security invariants:
 * - Authorizing one capability (e.g. `gmail:search_emails`) never authorizes another (`gmail:send_email`).
 * - [ConnectorPermissionDecision.ALLOW_ONCE] never persists to disk and expires immediately after consumption or TTL.
 * - [ConnectorPermissionScope.DELETE] never persists as always-allowed; destructive actions always prompt.
 * - App-level `ALWAYS_ALLOW` NEVER bypasses provider OAuth scopes or Android runtime permissions.
 */
class ConnectorPermissionManager(
    private val prefs: SharedPreferences? = null,
    private val tempTtlMs: Long = DEFAULT_TEMP_TTL_MS
) {
    private val memoryGrants = ConcurrentHashMap<String, Boolean>()
    private val temporaryGrants = ConcurrentHashMap<String, Long>() // key -> expiresAtMs
    private val _grantsVersion = MutableStateFlow(0)
    val grantsVersion: StateFlow<Int> = _grantsVersion.asStateFlow()

    init {
        prefs?.all?.forEach { (key, value) ->
            if (key.startsWith(CAP_KEY_PREFIX) && value == true) {
                memoryGrants[key] = true
            }
        }
    }

    fun isAlwaysAllowed(capability: ConnectorCapability): Boolean {
        if (capability.scope == ConnectorPermissionScope.DELETE) return false
        return memoryGrants[capKey(capability)] == true
    }

    fun isAlwaysAllowed(connector: ConnectorId, scope: ConnectorPermissionScope): Boolean =
        isAlwaysAllowed(ConnectorCapability.defaultForScope(connector, scope))

    fun grantTemporaryOnce(capability: ConnectorCapability, nowMs: Long = System.currentTimeMillis()) {
        if (capability.scope == ConnectorPermissionScope.DELETE) return
        temporaryGrants[capKey(capability)] = nowMs + tempTtlMs
    }

    fun consumeTemporaryOnce(capability: ConnectorCapability, nowMs: Long = System.currentTimeMillis()): Boolean {
        val key = capKey(capability)
        val expiresAt = temporaryGrants.remove(key) ?: return false
        return nowMs < expiresAt
    }

    fun hasActiveAuthorization(capability: ConnectorCapability, nowMs: Long = System.currentTimeMillis()): Boolean =
        isAlwaysAllowed(capability) || consumeTemporaryOnce(capability, nowMs)

    fun recordDecision(
        capability: ConnectorCapability,
        decision: ConnectorPermissionDecision
    ) {
        when (decision) {
            ConnectorPermissionDecision.ALWAYS_ALLOW -> {
                if (capability.scope == ConnectorPermissionScope.DELETE) return
                val key = capKey(capability)
                memoryGrants[key] = true
                prefs?.edit()?.putBoolean(key, true)?.apply()
                _grantsVersion.value += 1
            }
            ConnectorPermissionDecision.ALLOW_ONCE -> {
                temporaryGrants.remove(capKey(capability))
            }
            ConnectorPermissionDecision.DENY -> {
                temporaryGrants.remove(capKey(capability))
            }
        }
    }

    fun recordDecision(
        connector: ConnectorId,
        scope: ConnectorPermissionScope,
        decision: ConnectorPermissionDecision
    ) = recordDecision(ConnectorCapability.defaultForScope(connector, scope), decision)

    fun revoke(capability: ConnectorCapability) {
        val key = capKey(capability)
        memoryGrants.remove(key)
        temporaryGrants.remove(key)
        prefs?.edit()?.remove(key)?.apply()
        _grantsVersion.value += 1
    }

    fun revoke(connector: ConnectorId, scope: ConnectorPermissionScope) =
        revoke(ConnectorCapability.defaultForScope(connector, scope))

    fun resetAll() {
        val keysToRemove = memoryGrants.keys.toList()
        memoryGrants.clear()
        temporaryGrants.clear()
        prefs?.edit()?.apply {
            keysToRemove.forEach { remove(it) }
            apply()
        }
        _grantsVersion.value += 1
    }

    fun allAlwaysAllowedCapabilities(): List<ConnectorCapability> =
        ConnectorCapability.entries.filter { isAlwaysAllowed(it) }

    fun allAlwaysAllowed(): List<Pair<ConnectorId, ConnectorPermissionScope>> =
        allAlwaysAllowedCapabilities().map { it.connector to it.scope }.distinct()

    companion object {
        const val PREFS_NAME = "dune_connector_permissions"
        const val DEFAULT_TEMP_TTL_MS = 2L * 60L * 1000L
        private const val CAP_KEY_PREFIX = "grant_cap_"

        private fun capKey(capability: ConnectorCapability): String =
            "$CAP_KEY_PREFIX${capability.id}"
    }
}
