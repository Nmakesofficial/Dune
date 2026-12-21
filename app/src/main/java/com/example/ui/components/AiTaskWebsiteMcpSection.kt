package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AiTaskUiState
import com.example.model.WebsiteMcpSite
import com.example.model.WebsiteMcpTool
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import org.json.JSONObject

@Composable
internal fun AiTaskWebsiteMcpSection(
    state: AiTaskUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    onBuildWebsiteMcp: (siteName: String, goal: String) -> Unit,
    onAskAiBuildWebsite: (siteName: String, goal: String) -> Unit,
    onConnectWebsiteMcp: (name: String, siteUrl: String, mcpUrl: String, token: String) -> Unit,
    onSelectWebsite: (String) -> Unit,
    onRefreshWebsiteTools: (WebsiteMcpSite) -> Unit,
    onRemoveWebsite: (String) -> Unit,
    onRunWebsiteTool: (WebsiteMcpSite, WebsiteMcpTool, JSONObject) -> Unit,
    onManageWebsiteInChat: (WebsiteMcpSite) -> Unit,
    onOpenExternalUrl: (String) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors

    var buildName by rememberSaveable { mutableStateOf("") }
    var buildGoal by rememberSaveable { mutableStateOf("") }

    var connectName by rememberSaveable { mutableStateOf("") }
    var connectSiteUrl by rememberSaveable { mutableStateOf("") }
    var connectMcpUrl by rememberSaveable { mutableStateOf("") }
    var connectToken by remember { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = soft.inkPrimary,
        unfocusedBorderColor = soft.hairline,
        focusedTextColor = soft.inkPrimary,
        unfocusedTextColor = soft.inkPrimary,
        focusedLabelColor = soft.inkSecondary,
        unfocusedLabelColor = soft.inkMuted,
        cursorColor = soft.inkPrimary
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1) Website + MCP Builder Card
        SoftPremiumDualCard(
            topContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SoftPremiumIconWell(size = 36.dp, cornerRadius = 11.dp, highlighted = true) {
                        Icon(
                            imageVector = Icons.Outlined.Build,
                            contentDescription = null,
                            tint = soft.primaryInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) "بناء موقع مع MCP مدمج" else "Website + MCP Builder",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.SemiBold,
                                textDirection = TextDirection.Content
                            ),
                            color = soft.inkPrimary
                        )
                        Text(
                            text = if (isArabic) {
                                "يبني موقعك مع نقطة /mcp ليديره الذكاء الاصطناعي مباشرة"
                            } else {
                                "Scaffolds your site + built-in /mcp endpoint for direct AI edits"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = uiFont,
                                textDirection = TextDirection.Content
                            ),
                            color = soft.inkMuted
                        )
                    }
                }

                OutlinedTextField(
                    value = buildName,
                    onValueChange = { buildName = it },
                    label = {
                        Text(
                            if (isArabic) "اسم الموقع" else "Website name",
                            fontFamily = uiFont
                        )
                    },
                    placeholder = {
                        Text(
                            if (isArabic) "مثال: متجر سدرا" else "e.g. Studio Sahara",
                            fontFamily = uiFont
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_task_build_site_name")
                )

                OutlinedTextField(
                    value = buildGoal,
                    onValueChange = { buildGoal = it },
                    label = {
                        Text(
                            if (isArabic) "ماذا تريد أن يقدّم الموقع؟" else "What should the site do?",
                            fontFamily = uiFont
                        )
                    },
                    placeholder = {
                        Text(
                            if (isArabic) "مثال: صفحة هبوط لعرض أعمالي وتحديث الأخبار" else "e.g. Portfolio landing page with live editable sections",
                            fontFamily = uiFont
                        )
                    },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_task_build_site_goal")
                )
            },
            bottomContent = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SoftPremiumPrimaryButton(
                        onClick = { onBuildWebsiteMcp(buildName, buildGoal) },
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_task_scaffold_website_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Build,
                            contentDescription = null,
                            tint = soft.primaryInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = if (isArabic) "إنشاء القالب" else "Build Starter",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont),
                            color = soft.primaryInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    SoftPremiumSecondaryButton(
                        onClick = { onAskAiBuildWebsite(buildName, buildGoal) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_task_ai_build_website_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = soft.secondaryInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = if (isArabic) "بناء عبر AI" else "Ask AI Build",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont),
                            color = soft.secondaryInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        )

        // 2) Connect existing Website MCP server
        SoftPremiumCard(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SoftPremiumIconWell(size = 34.dp, cornerRadius = 10.dp) {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "ربط موقع MCP جاهز" else "Connect Website MCP",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            textDirection = TextDirection.Content
                        ),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = if (isArabic) {
                            "يُحفظ رمز الدخول في الذاكرة لهذه الجلسة فقط"
                        } else {
                            "HTTPS only · Token stays in session memory only"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = uiFont,
                            textDirection = TextDirection.Content
                        ),
                        color = soft.inkMuted
                    )
                }
            }

            OutlinedTextField(
                value = connectName,
                onValueChange = { connectName = it },
                label = { Text(if (isArabic) "الاسم" else "Site label", fontFamily = uiFont) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_task_connect_site_name")
            )

            OutlinedTextField(
                value = connectMcpUrl,
                onValueChange = { connectMcpUrl = it },
                label = { Text(if (isArabic) "رابط MCP (HTTPS)" else "MCP endpoint (HTTPS)", fontFamily = uiFont) },
                placeholder = { Text("https://my-site.workers.dev/mcp", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_task_connect_mcp_url")
            )

            OutlinedTextField(
                value = connectSiteUrl,
                onValueChange = { connectSiteUrl = it },
                label = { Text(if (isArabic) "رابط الموقع (اختياري)" else "Live site URL (optional)", fontFamily = uiFont) },
                placeholder = { Text("https://my-site.workers.dev", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_task_connect_site_url")
            )

            OutlinedTextField(
                value = connectToken,
                onValueChange = { connectToken = it },
                label = { Text(if (isArabic) "Bearer Token (اختياري)" else "Bearer token (optional)", fontFamily = uiFont) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_task_connect_mcp_token")
            )

            SoftPremiumPrimaryButton(
                onClick = {
                    onConnectWebsiteMcp(connectName, connectSiteUrl, connectMcpUrl, connectToken)
                    connectToken = ""
                },
                enabled = !state.isBusy && connectMcpUrl.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_task_connect_mcp_button")
            ) {
                if (state.isBusy) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = soft.primaryInk,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.size(8.dp))
                }
                Text(
                    text = if (isArabic) "اتصال واكتشاف الأدوات" else "Connect & Discover Tools",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont),
                    color = soft.primaryInk
                )
            }
        }

        // 3) Connected sites & live tool runner
        if (state.connectedWebsites.isNotEmpty()) {
            val activeSite = state.selectedWebsite
            SoftPremiumCard(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isArabic) "المواقع المتصلة (${state.connectedWebsites.size})" else "Connected Websites (${state.connectedWebsites.size})",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        textDirection = TextDirection.Content
                    ),
                    color = soft.inkPrimary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.connectedWebsites.forEach { site ->
                        SoftPremiumPill(
                            text = site.name,
                            fontFamily = uiFont,
                            selected = activeSite?.id == site.id,
                            onClick = { onSelectWebsite(site.id) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("website_mcp_pill_${site.id}")
                        )
                    }
                }

                if (activeSite != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (activeSite.tools.isNotEmpty()) soft.statusDot else colors.muted)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeSite.mcpEndpointUrl,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = soft.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeSite.lastStatus ?: if (isArabic) {
                                    "${activeSite.tools.size} أداة مكتشفة"
                                } else {
                                    "${activeSite.tools.size} tool(s) discovered"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                                color = soft.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onRemoveWebsite(activeSite.id) },
                            modifier = Modifier.testTag("website_mcp_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = if (isArabic) "إزالة الموقع" else "Remove website",
                                tint = soft.inkMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SoftPremiumSecondaryButton(
                            onClick = { onRefreshWebsiteTools(activeSite) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("website_mcp_refresh_button")
                        ) {
                            Text(
                                text = if (isArabic) "تحديث الأدوات" else "Sync Tools",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont),
                                color = soft.secondaryInk
                            )
                        }
                        SoftPremiumPrimaryButton(
                            onClick = { onManageWebsiteInChat(activeSite) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("website_mcp_manage_chat_button")
                        ) {
                            Text(
                                text = if (isArabic) "إدارة بالمحادثة" else "Manage in Chat",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont),
                                color = soft.primaryInk
                            )
                        }
                    }

                    if (activeSite.siteUrl.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) { onOpenExternalUrl(activeSite.siteUrl) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Language,
                                contentDescription = null,
                                tint = soft.inkSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = activeSite.siteUrl,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = soft.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (activeSite.tools.isNotEmpty()) {
                        WebsiteToolRunnerBox(
                            site = activeSite,
                            isBusy = state.isBusy,
                            lastOutput = state.lastToolOutput,
                            isArabic = isArabic,
                            uiFont = uiFont,
                            fieldColors = fieldColors,
                            onRunTool = { tool, args -> onRunWebsiteTool(activeSite, tool, args) }
                        )
                    }
                }
            }
        } else {
            SoftPremiumSmallCard(
                backgroundColor = soft.subtleFill,
                contentPadding = PaddingValues(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Language,
                    contentDescription = null,
                    tint = soft.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isArabic) {
                        "لا يوجد موقع MCP متصل بعد. أنشئ قالباً بالأعلى أو الصق رابط موقعك."
                    } else {
                        "No website MCP connected yet. Build a starter above or connect your HTTPS /mcp endpoint."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = uiFont,
                        textDirection = TextDirection.Content
                    ),
                    color = soft.inkSecondary
                )
            }
        }
    }
}

@Composable
private fun WebsiteToolRunnerBox(
    site: WebsiteMcpSite,
    isBusy: Boolean,
    lastOutput: String?,
    isArabic: Boolean,
    uiFont: FontFamily,
    fieldColors: androidx.compose.material3.TextFieldColors,
    onRunTool: (WebsiteMcpTool, JSONObject) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    var selectedToolName by remember(site.id) {
        mutableStateOf(site.tools.firstOrNull()?.name.orEmpty())
    }
    val selectedTool = site.tools.firstOrNull { it.name == selectedToolName } ?: site.tools.first()
    val paramValues = remember(site.id, selectedTool.name) {
        mutableStateMapOf<String, String>()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(soft.subtleFill)
            .border(0.6.dp, soft.hairline, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            site.tools.forEach { tool ->
                SoftPremiumPill(
                    text = tool.name,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    selected = tool.name == selectedTool.name,
                    onClick = { selectedToolName = tool.name },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
            }
        }

        if (selectedTool.description.isNotBlank()) {
            Text(
                text = selectedTool.description,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = uiFont,
                    textDirection = TextDirection.Content
                ),
                color = soft.inkSecondary
            )
        }

        selectedTool.parameterNames.forEach { param ->
            OutlinedTextField(
                value = paramValues[param].orEmpty(),
                onValueChange = { paramValues[param] = it },
                label = { Text(param, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.5.sp) },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SoftPremiumPrimaryButton(
            onClick = {
                val args = JSONObject()
                selectedTool.parameterNames.forEach { param ->
                    val v = paramValues[param]?.trim().orEmpty()
                    if (v.isNotEmpty()) args.put(param, v)
                }
                onRunTool(selectedTool, args)
            },
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("website_mcp_run_tool_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = null,
                tint = soft.primaryInk,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.size(6.dp))
            Text(
                text = if (isArabic) "تشغيل ${selectedTool.name}" else "Run ${selectedTool.name}",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.5.sp),
                color = soft.primaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        AnimatedVisibility(visible = !lastOutput.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(soft.cardSurface)
                    .border(0.5.dp, soft.hairline, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = soft.statusDot,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isArabic) "نتيجة الأداة" else "Tool output",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                        color = soft.inkPrimary
                    )
                }
                Text(
                    text = lastOutput.orEmpty().take(2000),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    color = soft.inkSecondary,
                    modifier = Modifier.heightIn(max = 220.dp)
                )
            }
        }
    }
}
