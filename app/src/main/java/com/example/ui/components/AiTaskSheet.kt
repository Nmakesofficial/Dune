package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.AiTaskCategory
import com.example.model.AiTaskRunRecord
import com.example.model.AiTaskRunStatus
import com.example.model.AiTaskUiState
import com.example.model.WebsiteMcpSite
import com.example.model.WebsiteMcpTool
import com.example.ui.theme.DuneTheme
import org.json.JSONObject

/**
 * Full-screen AI Task Action Hub launched from the composer's Bread icon (`menu_item_ai_task`).
 *
 * Lets users connect and manage Gmail, Google Docs, Google Sheets, and Website MCP endpoints
 * (including building a new Website + built-in `/mcp` Cloudflare Worker project directly in Dune).
 */
@Composable
fun AiTaskSheet(
    state: AiTaskUiState,
    isArabic: Boolean,
    onClose: () -> Unit,
    onSelectTab: (AiTaskCategory) -> Unit,
    onConnectGoogleTasks: () -> Unit,
    onRefreshEmails: () -> Unit,
    onCreateDraftEmail: (to: String, subject: String, body: String) -> Unit,
    onRefreshDocs: () -> Unit,
    onCreateDoc: (title: String, initialText: String) -> Unit,
    onRefreshSheets: () -> Unit,
    onCreateSheet: (title: String, headersCsv: String, firstRowCsv: String) -> Unit,
    onAppendSheetRow: (spreadsheetId: String, rowCsv: String) -> Unit,
    onBuildWebsiteMcp: (siteName: String, goal: String) -> Unit,
    onAskAiBuildWebsite: (siteName: String, goal: String) -> Unit,
    onConnectWebsiteMcp: (name: String, siteUrl: String, mcpUrl: String, token: String) -> Unit,
    onSelectWebsite: (String) -> Unit,
    onRefreshWebsiteTools: (WebsiteMcpSite) -> Unit,
    onRemoveWebsite: (String) -> Unit,
    onRunWebsiteTool: (WebsiteMcpSite, WebsiteMcpTool, JSONObject) -> Unit,
    onManageWebsiteInChat: (WebsiteMcpSite) -> Unit,
    onSendTaskPromptToChat: (AiTaskCategory, String) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onClearMessages: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl || isArabic
    val uiFont = if (isRtl) fonts.arabic else fonts.latin

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(soft.sheetBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("ai_task_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val closeCd = if (isArabic) "إغلاق" else "Close AI Tasks"
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .semantics { contentDescription = closeCd }
                        .testTag("ai_task_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = soft.inkPrimary
                    )
                }

                SoftPremiumIconWell(size = 38.dp, cornerRadius = 12.dp, highlighted = true) {
                    BreadIcon(tint = soft.primaryInk, modifier = Modifier.size(20.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "مهام AI" else "AI Tasks",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            textDirection = TextDirection.Content
                        ),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = if (isArabic) {
                            "ربط وإدارة البريد والمستندات والجداول وموقع MCP"
                        } else {
                            "Emails, Docs, Sheets & Website MCP"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = uiFont,
                            textDirection = TextDirection.Content
                        ),
                        color = soft.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Segmented Category Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiTaskTabChip(
                    label = if (isArabic) "البريد" else "Email",
                    icon = Icons.Outlined.Email,
                    selected = state.activeTab == AiTaskCategory.EMAIL,
                    uiFont = uiFont,
                    tag = "ai_task_tab_email",
                    onClick = { onSelectTab(AiTaskCategory.EMAIL) }
                )
                AiTaskTabChip(
                    label = if (isArabic) "المستندات" else "Docs",
                    icon = Icons.Outlined.Description,
                    selected = state.activeTab == AiTaskCategory.DOCS,
                    uiFont = uiFont,
                    tag = "ai_task_tab_docs",
                    onClick = { onSelectTab(AiTaskCategory.DOCS) }
                )
                AiTaskTabChip(
                    label = if (isArabic) "الجداول" else "Sheets",
                    icon = Icons.Outlined.TableChart,
                    selected = state.activeTab == AiTaskCategory.SHEETS,
                    uiFont = uiFont,
                    tag = "ai_task_tab_sheets",
                    onClick = { onSelectTab(AiTaskCategory.SHEETS) }
                )
                AiTaskTabChip(
                    label = if (isArabic) "موقع MCP" else "Website MCP",
                    icon = Icons.Outlined.Language,
                    selected = state.activeTab == AiTaskCategory.WEBSITE_MCP,
                    uiFont = uiFont,
                    tag = "ai_task_tab_website_mcp",
                    onClick = { onSelectTab(AiTaskCategory.WEBSITE_MCP) }
                )
            }

            // Scrollable Body
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Status / error banners
                AnimatedVisibility(visible = !state.statusMessage.isNullOrBlank() || !state.errorMessage.isNullOrBlank()) {
                    val isErr = !state.errorMessage.isNullOrBlank()
                    val msg = state.errorMessage ?: state.statusMessage.orEmpty()
                    SoftPremiumSmallCard(
                        backgroundColor = if (isErr) Color(0x22DC2626) else Color(0x1E22C55E),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        onClick = onClearMessages
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.Medium,
                                textDirection = TextDirection.Content
                            ),
                            color = if (isErr) colors.accentWarm else soft.inkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Google Workspace connection banner for Email / Docs / Sheets
                if (state.activeTab != AiTaskCategory.WEBSITE_MCP) {
                    GoogleTasksAuthCard(
                        isAuthorized = state.isGoogleTaskAuthorized,
                        isBusy = state.isBusy,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onConnect = onConnectGoogleTasks,
                        onRefreshCurrent = {
                            when (state.activeTab) {
                                AiTaskCategory.EMAIL -> onRefreshEmails()
                                AiTaskCategory.DOCS -> onRefreshDocs()
                                AiTaskCategory.SHEETS -> onRefreshSheets()
                                AiTaskCategory.WEBSITE_MCP -> Unit
                            }
                        }
                    )
                }

                AnimatedContent(
                    targetState = state.activeTab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "ai_task_tab_content"
                ) { tab ->
                    when (tab) {
                        AiTaskCategory.EMAIL -> EmailTaskTab(
                            state = state,
                            isArabic = isArabic,
                            uiFont = uiFont,
                            onCreateDraft = onCreateDraftEmail,
                            onAskAi = { prompt -> onSendTaskPromptToChat(AiTaskCategory.EMAIL, prompt) }
                        )

                        AiTaskCategory.DOCS -> DocsTaskTab(
                            state = state,
                            isArabic = isArabic,
                            uiFont = uiFont,
                            onCreateDoc = onCreateDoc,
                            onOpenUrl = onOpenExternalUrl,
                            onAskAi = { prompt -> onSendTaskPromptToChat(AiTaskCategory.DOCS, prompt) }
                        )

                        AiTaskCategory.SHEETS -> SheetsTaskTab(
                            state = state,
                            isArabic = isArabic,
                            uiFont = uiFont,
                            onCreateSheet = onCreateSheet,
                            onAppendRow = onAppendSheetRow,
                            onOpenUrl = onOpenExternalUrl,
                            onAskAi = { prompt -> onSendTaskPromptToChat(AiTaskCategory.SHEETS, prompt) }
                        )

                        AiTaskCategory.WEBSITE_MCP -> AiTaskWebsiteMcpSection(
                            state = state,
                            isArabic = isArabic,
                            uiFont = uiFont,
                            onBuildWebsiteMcp = onBuildWebsiteMcp,
                            onAskAiBuildWebsite = onAskAiBuildWebsite,
                            onConnectWebsiteMcp = onConnectWebsiteMcp,
                            onSelectWebsite = onSelectWebsite,
                            onRefreshWebsiteTools = onRefreshWebsiteTools,
                            onRemoveWebsite = onRemoveWebsite,
                            onRunWebsiteTool = onRunWebsiteTool,
                            onManageWebsiteInChat = onManageWebsiteInChat,
                            onOpenExternalUrl = onOpenExternalUrl
                        )
                    }
                }

                // Recent activity log
                if (state.recentRuns.isNotEmpty()) {
                    RecentTaskRunsCard(
                        runs = state.recentRuns.take(8),
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onOpenUrl = onOpenExternalUrl
                    )
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AiTaskTabChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    uiFont: FontFamily,
    tag: String,
    onClick: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(if (selected) soft.primaryBg else soft.cardSurface)
            .border(0.6.dp, if (selected) Color.Transparent else soft.hairline, CircleShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) soft.primaryInk else soft.inkSecondary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = uiFont,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) soft.primaryInk else soft.inkSecondary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun GoogleTasksAuthCard(
    isAuthorized: Boolean,
    isBusy: Boolean,
    isArabic: Boolean,
    uiFont: FontFamily,
    onConnect: () -> Unit,
    onRefreshCurrent: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    SoftPremiumSmallCard(
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (isAuthorized) soft.statusDot else Color(0xFFF59E0B))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (isAuthorized) {
                    if (isArabic) "Google Workspace متصل" else "Google Workspace connected"
                } else {
                    if (isArabic) "اربط حساب Google للإدارة المباشرة" else "Connect Google to manage live"
                },
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold,
                    textDirection = TextDirection.Content
                ),
                color = soft.inkPrimary
            )
            Text(
                text = if (isArabic) {
                    "Gmail (قراءة ومسودات) · Docs · Sheets"
                } else {
                    "Gmail (read & drafts) · Docs · Sheets"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                color = soft.inkMuted
            )
        }
        if (isAuthorized) {
            IconButton(
                onClick = onRefreshCurrent,
                enabled = !isBusy,
                modifier = Modifier.testTag("ai_task_refresh_google_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = if (isArabic) "تحديث" else "Refresh",
                        tint = soft.inkPrimary
                    )
                }
            }
        } else {
            SoftPremiumPrimaryButton(
                onClick = onConnect,
                height = 40.dp,
                modifier = Modifier.testTag("ai_task_connect_google_button")
            ) {
                Text(
                    text = if (isArabic) "ربط" else "Connect",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont),
                    color = soft.primaryInk
                )
            }
        }
    }
}

@Composable
private fun EmailTaskTab(
    state: AiTaskUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    onCreateDraft: (String, String, String) -> Unit,
    onAskAi: (String) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    var to by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    val fieldColors = taskFieldColors(soft)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SoftPremiumCard(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isArabic) "إنشاء مسودة بريد (Gmail)" else "Draft an Email (Gmail)",
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                color = soft.inkPrimary
            )
            OutlinedTextField(
                value = to,
                onValueChange = { to = it },
                label = { Text(if (isArabic) "إلى" else "To", fontFamily = uiFont) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("ai_task_email_to")
            )
            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text(if (isArabic) "الموضوع" else "Subject", fontFamily = uiFont) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("ai_task_email_subject")
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text(if (isArabic) "نص الرسالة" else "Message body", fontFamily = uiFont) },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("ai_task_email_body")
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftPremiumPrimaryButton(
                    onClick = { onCreateDraft(to, subject, body) },
                    enabled = !state.isBusy && to.contains('@'),
                    modifier = Modifier.weight(1f).testTag("ai_task_save_draft_button")
                ) {
                    Text(
                        text = if (isArabic) "حفظ كمسودة" else "Save Draft",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont),
                        color = soft.primaryInk
                    )
                }
                SoftPremiumSecondaryButton(
                    onClick = {
                        val prompt = if (isArabic) {
                            "اكتب لي مسودة بريد إلكتروني احترافية إلى ${to.ifBlank { "المستلم" }} بعنوان: ${subject.ifBlank { "متابعة" }}. ${body}"
                        } else {
                            "Help me draft a concise, professional email to ${to.ifBlank { "the recipient" }} with subject \"${subject.ifBlank { "Follow-up" }}\". $body"
                        }
                        onAskAi(prompt.trim())
                    },
                    modifier = Modifier.weight(1f).testTag("ai_task_email_ask_ai_button")
                ) {
                    Icon(Icons.Outlined.AutoAwesome, null, tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = if (isArabic) "صياغة عبر AI" else "Draft with AI",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont),
                        color = soft.secondaryInk
                    )
                }
            }
        }

        if (state.recentEmails.isNotEmpty()) {
            SoftPremiumCard(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isArabic) "أحدث الرسائل (${state.recentEmails.size})" else "Recent Emails (${state.recentEmails.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = soft.inkPrimary
                )
                state.recentEmails.forEachIndexed { idx, mail ->
                    if (idx > 0) SoftPremiumDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) {
                                val prompt = if (isArabic) {
                                    "لخّص هذا البريد واقترح رداً مناسباً:\nالمرسل: ${mail.from}\nالموضوع: ${mail.subject}\nمقتطف: ${mail.snippet}"
                                } else {
                                    "Summarize this email and suggest a reply:\nFrom: ${mail.from}\nSubject: ${mail.subject}\nSnippet: ${mail.snippet}"
                                }
                                onAskAi(prompt)
                            }
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(mail.subject, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold), color = soft.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(mail.from, style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont), color = soft.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (mail.snippet.isNotBlank()) {
                            Text(mail.snippet, style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont), color = soft.inkSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocsTaskTab(
    state: AiTaskUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    onCreateDoc: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onAskAi: (String) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    var title by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    val fieldColors = taskFieldColors(soft)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SoftPremiumCard(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = if (isArabic) "إنشاء مستند Google جديد" else "Create Google Doc",
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                color = soft.inkPrimary
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(if (isArabic) "عنوان المستند" else "Document title", fontFamily = uiFont) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("ai_task_doc_title")
            )
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text(if (isArabic) "المحتوى الأولي" else "Initial content", fontFamily = uiFont) },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("ai_task_doc_content")
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftPremiumPrimaryButton(
                    onClick = { onCreateDoc(title, content) },
                    enabled = !state.isBusy && title.isNotBlank(),
                    modifier = Modifier.weight(1f).testTag("ai_task_create_doc_button")
                ) {
                    Text(if (isArabic) "إنشاء مستند" else "Create Doc", style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont), color = soft.primaryInk)
                }
                SoftPremiumSecondaryButton(
                    onClick = {
                        val prompt = if (isArabic) {
                            "اكتب لي مستنداً منظماً بعنوان \"${title.ifBlank { "مستند جديد" }}\". $content"
                        } else {
                            "Draft a clean, structured Google Doc titled \"${title.ifBlank { "Untitled Doc" }}\". $content"
                        }
                        onAskAi(prompt.trim())
                    },
                    modifier = Modifier.weight(1f).testTag("ai_task_doc_ask_ai_button")
                ) {
                    Icon(Icons.Outlined.AutoAwesome, null, tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(if (isArabic) "كتابة عبر AI" else "Write with AI", style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont), color = soft.secondaryInk)
                }
            }
        }

        if (state.recentDocs.isNotEmpty()) {
            SoftPremiumCard(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isArabic) "المستندات الأخيرة" else "Recent Docs",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = soft.inkPrimary
                )
                state.recentDocs.forEachIndexed { idx, doc ->
                    if (idx > 0) SoftPremiumDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(doc.name, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont), color = soft.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        doc.webViewLink?.let { url ->
                            IconButton(onClick = { onOpenUrl(url) }) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open doc", tint = soft.inkSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetsTaskTab(
    state: AiTaskUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    onCreateSheet: (String, String, String) -> Unit,
    onAppendRow: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onAskAi: (String) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    var title by rememberSaveable { mutableStateOf("") }
    var headers by rememberSaveable { mutableStateOf("Date, Task, Owner, Status") }
    var firstRow by rememberSaveable { mutableStateOf("") }
    var appendRowText by rememberSaveable { mutableStateOf("") }
    val fieldColors = taskFieldColors(soft)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SoftPremiumCard(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = if (isArabic) "إنشاء جدول Google Sheets" else "Create Google Sheet",
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                color = soft.inkPrimary
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(if (isArabic) "عنوان الجدول" else "Spreadsheet title", fontFamily = uiFont) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("ai_task_sheet_title")
            )
            OutlinedTextField(
                value = headers,
                onValueChange = { headers = it },
                label = { Text(if (isArabic) "الأعمدة (مفصولة بفاصلة)" else "Columns (comma-separated)", fontFamily = uiFont) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = firstRow,
                onValueChange = { firstRow = it },
                label = { Text(if (isArabic) "أول صف (اختياري)" else "First row (optional)", fontFamily = uiFont) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftPremiumPrimaryButton(
                    onClick = { onCreateSheet(title, headers, firstRow) },
                    enabled = !state.isBusy && title.isNotBlank(),
                    modifier = Modifier.weight(1f).testTag("ai_task_create_sheet_button")
                ) {
                    Text(if (isArabic) "إنشاء جدول" else "Create Sheet", style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont), color = soft.primaryInk)
                }
                SoftPremiumSecondaryButton(
                    onClick = {
                        val prompt = if (isArabic) {
                            "صمم لي جدول بيانات منظماً بعنوان \"${title.ifBlank { "جدول تتبع" }}\" بالأعمدة: $headers"
                        } else {
                            "Design a Google Sheet table titled \"${title.ifBlank { "Tracker" }}\" with columns: $headers"
                        }
                        onAskAi(prompt)
                    },
                    modifier = Modifier.weight(1f).testTag("ai_task_sheet_ask_ai_button")
                ) {
                    Icon(Icons.Outlined.AutoAwesome, null, tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(if (isArabic) "تصميم عبر AI" else "Plan with AI", style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont), color = soft.secondaryInk)
                }
            }
        }

        if (state.recentSheets.isNotEmpty()) {
            SoftPremiumCard(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isArabic) "الجداول الأخيرة" else "Recent Sheets",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = soft.inkPrimary
                )
                OutlinedTextField(
                    value = appendRowText,
                    onValueChange = { appendRowText = it },
                    label = { Text(if (isArabic) "إضافة صف (قيم مفصولة بفاصلة)" else "Quick append row (comma-separated)", fontFamily = uiFont) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                state.recentSheets.forEachIndexed { idx, sheet ->
                    if (idx > 0) SoftPremiumDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(sheet.name, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont), color = soft.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (appendRowText.isNotBlank()) {
                            SoftPremiumPill(
                                text = if (isArabic) "إضافة" else "Add row",
                                fontFamily = uiFont,
                                selected = true,
                                onClick = {
                                    onAppendRow(sheet.id, appendRowText)
                                    appendRowText = ""
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                        sheet.webViewLink?.let { url ->
                            IconButton(onClick = { onOpenUrl(url) }) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open sheet", tint = soft.inkSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentTaskRunsCard(
    runs: List<AiTaskRunRecord>,
    isArabic: Boolean,
    uiFont: FontFamily,
    onOpenUrl: (String) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    SoftPremiumCard(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = if (isArabic) "سجل المهام الأخيرة" else "Recent Activity",
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
            color = soft.inkPrimary
        )
        runs.forEachIndexed { idx, run ->
            if (idx > 0) SoftPremiumDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when (run.status) {
                                AiTaskRunStatus.DONE -> soft.statusDot
                                AiTaskRunStatus.NEEDS_AUTH -> Color(0xFFF59E0B)
                                AiTaskRunStatus.ERROR -> Color(0xFFEF4444)
                            }
                        )
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(run.title, style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold), color = soft.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(run.resultSummary, style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont), color = soft.inkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                run.targetUrl?.let { url ->
                    IconButton(onClick = { onOpenUrl(url) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open link", tint = soft.inkSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun taskFieldColors(soft: SoftPremiumTokens) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = soft.inkPrimary,
    unfocusedBorderColor = soft.hairline,
    focusedTextColor = soft.inkPrimary,
    unfocusedTextColor = soft.inkPrimary,
    focusedLabelColor = soft.inkSecondary,
    unfocusedLabelColor = soft.inkMuted,
    cursorColor = soft.inkPrimary
)
