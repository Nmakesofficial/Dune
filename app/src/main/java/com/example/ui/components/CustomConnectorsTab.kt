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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CustomConnectorTemplateBuilder
import com.example.model.CustomConnectorItem
import com.example.model.CustomConnectorProtocol
import com.example.model.CustomConnectorRuntime
import com.example.model.CustomConnectorTool
import java.net.URI

/**
 * Minimal Soft Premium form for adding a custom connector (Node.js, Python, Go, Rust, PHP, or any
 * HTTPS MCP / REST endpoint), opened from the `+` button in the Connectors header.
 */
@Composable
fun AddCustomConnectorContent(
    isBusy: Boolean,
    isArabic: Boolean,
    fontFamily: FontFamily,
    isRtl: Boolean,
    onAddConnector: (
        name: String,
        endpointUrl: String,
        protocol: CustomConnectorProtocol,
        runtime: CustomConnectorRuntime,
        authHeaderName: String,
        token: String
    ) -> Unit,
    onAskAiBuildConnector: (CustomConnectorRuntime) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var name by rememberSaveable { mutableStateOf("") }
    var endpointUrl by rememberSaveable { mutableStateOf("") }
    var protocol by rememberSaveable { mutableStateOf(CustomConnectorProtocol.MCP_JSON_RPC) }
    var runtime by rememberSaveable { mutableStateOf(CustomConnectorRuntime.NODE_JS) }
    var showAuth by rememberSaveable { mutableStateOf(false) }
    var authHeaderName by rememberSaveable { mutableStateOf("Authorization") }
    // Token is kept strictly in remember (never rememberSaveable) and cleared on submit.
    var tokenInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }

    var showTemplates by rememberSaveable { mutableStateOf(false) }
    var templateRuntime by rememberSaveable { mutableStateOf(CustomConnectorRuntime.NODE_JS) }
    var showSnippet by rememberSaveable { mutableStateOf(false) }
    var copiedNotice by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SoftPremiumCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                label = { Text(if (isArabic) "الاسم" else "Name", fontFamily = fontFamily) },
                placeholder = { Text(if (isArabic) "تطبيقي أو موقعي" else "My API or Website") },
                colors = minimalFieldColors(soft),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_connector_name_input")
            )

            OutlinedTextField(
                value = endpointUrl,
                onValueChange = { endpointUrl = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                label = { Text(if (isArabic) "رابط HTTPS" else "HTTPS URL", fontFamily = fontFamily) },
                placeholder = { Text("https://api.example.com/mcp", fontFamily = FontFamily.Monospace) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    textDirection = TextDirection.Ltr
                ),
                colors = minimalFieldColors(soft),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_connector_url_input")
            )

            // Protocol toggle pills
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CustomConnectorProtocol.entries.forEach { p ->
                    SoftPremiumPill(
                        text = if (p == CustomConnectorProtocol.MCP_JSON_RPC) "MCP" else "REST",
                        selected = protocol == p,
                        fontFamily = fontFamily,
                        fontSize = 12.5.sp,
                        horizontalPadding = 16.dp,
                        verticalPadding = 9.dp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("custom_protocol_${p.id}"),
                        onClick = { protocol = p }
                    )
                }
            }

            // Language / runtime chips
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CustomConnectorRuntime.entries.forEach { rt ->
                    SoftPremiumPill(
                        text = rt.label,
                        selected = runtime == rt,
                        fontFamily = fontFamily,
                        fontSize = 12.sp,
                        horizontalPadding = 14.dp,
                        verticalPadding = 9.dp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("custom_runtime_${rt.id}"),
                        onClick = { runtime = rt }
                    )
                }
            }

            SoftPremiumDivider()

            // Collapsible authentication row so simple endpoints stay ultra-clean
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { showAuth = !showAuth }
                    .padding(horizontal = 4.dp, vertical = 6.dp)
                    .testTag("custom_auth_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Key,
                    contentDescription = null,
                    tint = soft.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isArabic) "المصادقة (اختياري)" else "Authentication (optional)",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.Medium,
                        textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr
                    ),
                    color = soft.inkPrimary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (showAuth) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = soft.inkMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = showAuth) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = authHeaderName,
                        onValueChange = { authHeaderName = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(if (isArabic) "الترويسة" else "Header name", fontFamily = fontFamily) },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            textDirection = TextDirection.Ltr
                        ),
                        colors = minimalFieldColors(soft),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(if (isArabic) "مفتاح أو رمز الجلسة" else "Token or API key", fontFamily = fontFamily) },
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showToken) "Hide token" else "Show token",
                                    tint = soft.inkMuted
                                )
                            }
                        },
                        colors = minimalFieldColors(soft),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_connector_token_input")
                    )
                }
            }

            SoftPremiumPrimaryButton(
                enabled = !isBusy && name.isNotBlank() && endpointUrl.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_connector_connect_button"),
                onClick = {
                    val submittedToken = tokenInput
                    tokenInput = ""
                    onAddConnector(
                        name.trim(),
                        endpointUrl.trim(),
                        protocol,
                        runtime,
                        authHeaderName.trim().ifBlank { "Authorization" },
                        submittedToken
                    )
                }
            ) {
                Text(
                    text = if (isArabic) "اتصال" else "Connect",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    ),
                    color = if (!isBusy && name.isNotBlank() && endpointUrl.isNotBlank()) soft.primaryInk else soft.inkMuted
                )
            }
        }

        // Quiet collapsible Starter Templates card
        SoftPremiumCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { showTemplates = !showTemplates }
                    .padding(horizontal = 2.dp, vertical = 4.dp)
                    .testTag("custom_templates_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SoftPremiumIconWell(size = 36.dp, cornerRadius = 11.dp) {
                    Icon(
                        imageVector = Icons.Outlined.Terminal,
                        contentDescription = null,
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "قوالب البداية" else "Starter templates",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = "Node.js · Python · Go · Rust",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                        color = soft.inkMuted
                    )
                }
                Icon(
                    imageVector = if (showTemplates) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = soft.inkMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = showTemplates) {
                Column(
                    modifier = Modifier.padding(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            CustomConnectorRuntime.NODE_JS,
                            CustomConnectorRuntime.PYTHON,
                            CustomConnectorRuntime.GO,
                            CustomConnectorRuntime.RUST
                        ).forEach { rt ->
                            SoftPremiumPill(
                                text = rt.label,
                                selected = templateRuntime == rt,
                                fontFamily = fontFamily,
                                fontSize = 12.sp,
                                horizontalPadding = 13.dp,
                                verticalPadding = 8.dp,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("custom_template_${rt.id}"),
                                onClick = {
                                    templateRuntime = rt
                                    copiedNotice = false
                                }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SoftPremiumSecondaryButton(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_copy_template_button"),
                            onClick = {
                                clipboard.setText(AnnotatedString(CustomConnectorTemplateBuilder.starterSnippet(templateRuntime)))
                                copiedNotice = true
                                showSnippet = true
                            }
                        ) {
                            Icon(
                                imageVector = if (copiedNotice) Icons.Outlined.CheckCircle else Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                tint = soft.secondaryInk,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (copiedNotice) (if (isArabic) "تم النسخ" else "Copied") else (if (isArabic) "نسخ" else "Copy"),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily),
                                color = soft.secondaryInk,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                        SoftPremiumSecondaryButton(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_preview_template_button"),
                            onClick = { showSnippet = !showSnippet }
                        ) {
                            Text(
                                text = if (showSnippet) (if (isArabic) "إخفاء" else "Hide") else (if (isArabic) "معاينة" else "Preview"),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily),
                                color = soft.secondaryInk
                            )
                        }
                    }

                    AnimatedVisibility(visible = showSnippet) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(soft.subtleFill)
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Text(
                                text = CustomConnectorTemplateBuilder.starterSnippet(templateRuntime),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = soft.inkPrimary
                            )
                        }
                    }

                    SoftPremiumSecondaryButton(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_build_with_ai_button"),
                        onClick = { onAskAiBuildConnector(templateRuntime) }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = soft.secondaryInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isArabic) "ابنِ خادم ${templateRuntime.label} بالذكاء الاصطناعي" else "Build ${templateRuntime.label} server with AI",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily),
                            color = soft.secondaryInk,
                            modifier = Modifier.padding(start = 6.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean minimal detail page for an existing custom connector: live tool execution, reconnect/token
 * refresh, Use in chat, and removal.
 */
@Composable
fun CustomConnectorDetailContent(
    item: CustomConnectorItem,
    isBusy: Boolean,
    isArabic: Boolean,
    fontFamily: FontFamily,
    onReconnect: (String?) -> Unit,
    onRemove: () -> Unit,
    onRunTool: (CustomConnectorTool, String) -> Unit,
    onAskAiUse: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    var selectedToolName by remember(item.id, item.tools) { mutableStateOf(item.tools.firstOrNull()?.name.orEmpty()) }
    var argsJson by remember(item.id, selectedToolName) { mutableStateOf("{}") }
    var refreshToken by remember(item.id) { mutableStateOf("") }
    var showTokenUpdate by remember(item.id) { mutableStateOf(false) }

    val hostLabel = remember(item.endpointUrl) {
        runCatching { URI(item.endpointUrl).host ?: item.endpointUrl }.getOrDefault(item.endpointUrl)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SoftPremiumCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CustomRuntimeBadge(runtime = item.runtime)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = hostLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            textDirection = TextDirection.Ltr
                        ),
                        color = soft.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.runtime.label} · ${if (item.protocol == CustomConnectorProtocol.MCP_JSON_RPC) "MCP" else "REST"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                        color = soft.inkMuted
                    )
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (item.isConnected) soft.statusDot else soft.inkMuted.copy(alpha = 0.5f))
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SoftPremiumSecondaryButton(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_connector_reconnect_button"),
                    onClick = { showTokenUpdate = !showTokenUpdate }
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (isArabic) "إعادة اتصال" else "Reconnect",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily),
                        color = soft.secondaryInk,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                SoftPremiumSecondaryButton(
                    modifier = Modifier.testTag("custom_connector_remove_button"),
                    onClick = onRemove
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = if (isArabic) "حذف" else "Remove", tint = soft.secondaryInk, modifier = Modifier.size(18.dp))
                }
            }

            AnimatedVisibility(visible = showTokenUpdate) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = refreshToken,
                        onValueChange = { refreshToken = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text(if (isArabic) "رمز الجلسة" else "Token (optional)", fontFamily = fontFamily) },
                        colors = minimalFieldColors(soft),
                        modifier = Modifier.weight(1f)
                    )
                    SoftPremiumPrimaryButton(
                        modifier = Modifier.testTag("custom_connector_ping_${item.id}"),
                        onClick = {
                            val t = refreshToken.takeIf { it.isNotBlank() }
                            refreshToken = ""
                            showTokenUpdate = false
                            onReconnect(t)
                        }
                    ) {
                        Text(
                            text = if (isArabic) "اتصال" else "Ping",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily),
                            color = soft.primaryInk
                        )
                    }
                }
            }
        }

        // Tools section
        SoftPremiumCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (item.tools.isNotEmpty()) {
                Text(
                    text = if (isArabic) "الأدوات (${item.tools.size})" else "Tools (${item.tools.size})",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = fontFamily),
                    color = soft.inkMuted
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item.tools.forEach { tool ->
                        SoftPremiumPill(
                            text = tool.name,
                            selected = tool.name == selectedToolName,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            horizontalPadding = 12.dp,
                            verticalPadding = 8.dp,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("custom_tool_${tool.name}"),
                            onClick = { selectedToolName = tool.name }
                        )
                    }
                }

                val activeTool = item.tools.firstOrNull { it.name == selectedToolName } ?: item.tools.first()
                if (activeTool.description.isNotBlank()) {
                    Text(
                        text = activeTool.description,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
                        color = soft.inkSecondary
                    )
                }

                OutlinedTextField(
                    value = argsJson,
                    onValueChange = { argsJson = it },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text("JSON", fontFamily = fontFamily) },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        textDirection = TextDirection.Ltr
                    ),
                    colors = minimalFieldColors(soft),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_tool_args_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SoftPremiumPrimaryButton(
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_run_tool_button"),
                        onClick = { onRunTool(activeTool, argsJson) }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            tint = if (!isBusy) soft.primaryInk else soft.inkMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isArabic) "تشغيل" else "Run",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily),
                            color = if (!isBusy) soft.primaryInk else soft.inkMuted,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                    SoftPremiumSecondaryButton(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_use_in_chat_button"),
                        onClick = onAskAiUse
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = soft.secondaryInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isArabic) "في الشات" else "In chat",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily),
                            color = soft.secondaryInk,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            } else {
                Text(
                    text = if (isArabic) "لم يتم اكتشاف أدوات بعد." else "No tools discovered yet.",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
                    color = soft.inkMuted
                )
                SoftPremiumSecondaryButton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_discover_button"),
                    onClick = { onReconnect(null) }
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, tint = soft.secondaryInk, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (isArabic) "اكتشاف الأدوات" else "Discover tools",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily),
                        color = soft.secondaryInk,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }

            item.lastOutput?.let { out ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(soft.subtleFill)
                        .border(0.6.dp, soft.hairline, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = out,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 16.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = soft.inkPrimary,
                        maxLines = 10,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun CustomRuntimeBadge(runtime: CustomConnectorRuntime) {
    val soft = rememberSoftPremiumTokens()
    val code = when (runtime) {
        CustomConnectorRuntime.NODE_JS -> "JS"
        CustomConnectorRuntime.PYTHON -> "PY"
        CustomConnectorRuntime.GO -> "GO"
        CustomConnectorRuntime.RUST -> "RS"
        CustomConnectorRuntime.PHP -> "PHP"
        CustomConnectorRuntime.CUSTOM -> "API"
    }
    SoftPremiumIconWell(size = 38.dp, cornerRadius = 19.dp) {
        Text(
            text = code,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp
            ),
            color = soft.inkPrimary
        )
    }
}

@Composable
internal fun minimalFieldColors(soft: SoftPremiumTokens) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = soft.inkPrimary.copy(alpha = 0.65f),
    unfocusedBorderColor = soft.hairline,
    focusedContainerColor = soft.subtleFill.copy(alpha = 0.55f),
    unfocusedContainerColor = soft.subtleFill.copy(alpha = 0.4f),
    focusedTextColor = soft.inkPrimary,
    unfocusedTextColor = soft.inkPrimary,
    focusedLabelColor = soft.inkPrimary,
    unfocusedLabelColor = soft.inkMuted,
    cursorColor = soft.inkPrimary
)
