package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.WorkspaceConnector
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.appStringResource as stringResource

private data class SearchableConnectorEntry(
    val connector: WorkspaceConnector,
    val title: String,
    val description: String
)

private val ConnectorDisplayOrder = listOf(
    WorkspaceConnector.GMAIL,
    WorkspaceConnector.DRIVE,
    WorkspaceConnector.DOCS,
    WorkspaceConnector.SHEETS,
    WorkspaceConnector.GITHUB,
    WorkspaceConnector.FIREBASE,
    WorkspaceConnector.MAPS,
    WorkspaceConnector.COLAB_MCP,
    WorkspaceConnector.WEBSITE_MCP
)

/**
 * Minimal, calm bottom sheet for searching and toggling connectors directly inside chat.
 * Styled strictly with Dune's Soft Premium neutral design tokens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnScreenConnectorsSheet(
    activeConnectorIds: Set<String>,
    isGoogleWorkspaceAuthorized: Boolean,
    isGoogleTaskAuthorized: Boolean,
    onConnectOneClick: (WorkspaceConnector) -> Unit,
    onDisconnectOneClick: (WorkspaceConnector) -> Unit,
    onAddConnectors: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val isRtl = LocalAppLanguage.current.isRtl
    val appDir = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val uiFont = if (isRtl) CairoFontFamily else InterFontFamily
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }

    val allEntries = ConnectorDisplayOrder.map { connector ->
        SearchableConnectorEntry(
            connector = connector,
            title = connectorTitle(connector),
            description = connectorDescription(connector)
        )
    }
    val trimmedQuery = searchQuery.trim()
    val filteredEntries = remember(trimmedQuery, allEntries) {
        if (trimmedQuery.isEmpty()) {
            allEntries
        } else {
            allEntries.filter { entry ->
                entry.title.contains(trimmedQuery, ignoreCase = true) ||
                    entry.connector.id.contains(trimmedQuery, ignoreCase = true) ||
                    entry.connector.name.contains(trimmedQuery, ignoreCase = true) ||
                    entry.description.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = soft.sheetBg,
        contentColor = soft.inkPrimary,
        scrimColor = Color.Black.copy(alpha = if (soft.isDark) 0.56f else 0.28f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(soft.inkMuted.copy(alpha = if (soft.isDark) 0.38f else 0.28f))
            )
        },
        modifier = modifier
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides appDir) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .align(Alignment.CenterHorizontally)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp)
                    .padding(top = 6.dp, bottom = 18.dp)
                    .testTag("on_screen_connectors_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Minimal top search bar to filter connectors by name
                ConnectorSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    fontFamily = uiFont,
                    soft = soft
                )

                // Clean scrollable connectors list directly beneath the search bar
                if (filteredEntries.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .softPremiumSurface(
                                tokens = soft,
                                cornerRadius = 22.dp,
                                backgroundColor = soft.cardSurface,
                                elevation = soft.smallShadow,
                                borderColor = soft.hairline,
                                borderWidth = 0.6.dp
                            )
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SearchOff,
                            contentDescription = null,
                            tint = soft.inkMuted,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = stringResource(R.string.connectors_search_empty, trimmedQuery),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = uiFont,
                                fontSize = 14.sp,
                                textDirection = TextDirection.Content
                            ),
                            color = soft.inkMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp)
                            .softPremiumSurface(
                                tokens = soft,
                                cornerRadius = 22.dp,
                                backgroundColor = soft.cardSurface,
                                elevation = soft.smallShadow,
                                borderColor = soft.hairline,
                                borderWidth = 0.6.dp
                            )
                            .verticalScroll(rememberScrollState())
                    ) {
                        filteredEntries.forEachIndexed { index, entry ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = soft.divider,
                                    thickness = 0.6.dp,
                                    modifier = Modifier.padding(start = 68.dp, end = 16.dp)
                                )
                            }
                            val isConnected = entry.connector.id in activeConnectorIds
                            MinimalConnectorRow(
                                entry = entry,
                                isConnected = isConnected,
                                soft = soft,
                                fontFamily = uiFont,
                                onConnect = { onConnectOneClick(entry.connector) },
                                onDisconnect = { onDisconnectOneClick(entry.connector) }
                            )
                        }
                    }
                }

                // Subtle bottom action to open the full connectors hub / add custom MCP
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .minimumInteractiveComponentSize()
                        .softPremiumSurface(
                            tokens = soft,
                            cornerRadius = 16.dp,
                            backgroundColor = soft.cardSurface,
                            elevation = 0.dp,
                            borderColor = soft.hairline,
                            borderWidth = 0.6.dp
                        )
                        .clickable(role = Role.Button) {
                            onDismiss()
                            onAddConnectors()
                        }
                        .padding(horizontal = 16.dp)
                        .testTag("connectors_sheet_add_more_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.connectors_add_more_cta),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.5.sp
                        ),
                        color = soft.inkPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectorSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    fontFamily: FontFamily,
    soft: SoftPremiumTokens
) {
    val hint = stringResource(R.string.connectors_search_hint)
    val clearCd = stringResource(R.string.cd_clear_search)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 16.dp,
                backgroundColor = soft.cardSurface,
                elevation = soft.smallShadow,
                borderColor = soft.hairline,
                borderWidth = 0.6.dp
            )
            .padding(start = 14.dp, end = if (query.isNotEmpty()) 2.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = soft.inkMuted,
            modifier = Modifier.size(19.dp)
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = fontFamily,
                        fontSize = 15.sp,
                        textDirection = TextDirection.Content
                    ),
                    color = soft.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = fontFamily,
                    fontSize = 15.sp,
                    color = soft.inkPrimary,
                    textDirection = TextDirection.Content
                ),
                cursorBrush = SolidColor(soft.inkPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("connectors_sheet_search_input")
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onQueryChange("") }
                    .semantics { contentDescription = clearCd }
                    .testTag("connectors_sheet_clear_search"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = soft.inkMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun MinimalConnectorRow(
    entry: SearchableConnectorEntry,
    isConnected: Boolean,
    soft: SoftPremiumTokens,
    fontFamily: FontFamily,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit
) {
    val connector = entry.connector
    val rowClick = if (isConnected) onDisconnect else onConnect
    val actionLabel = if (isConnected) {
        stringResource(R.string.connectors_action_connected)
    } else {
        stringResource(R.string.connectors_action_connect)
    }
    val actionCd = if (isConnected) {
        "${stringResource(R.string.connectors_action_disconnect)} ${entry.title}"
    } else {
        "${stringResource(R.string.connectors_action_connect)} ${entry.title}"
    }

    val pillBg by animateColorAsState(
        targetValue = if (isConnected) soft.subtleFill else soft.primaryBg,
        animationSpec = tween(180),
        label = "minimal_connector_pill_bg"
    )
    val pillInk by animateColorAsState(
        targetValue = if (isConnected) soft.inkSecondary else soft.primaryInk,
        animationSpec = tween(180),
        label = "minimal_connector_pill_ink"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = rowClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { contentDescription = actionCd }
            .testTag("sheet_connector_row_${connector.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ConnectorCircleBadge(
            connector = connector,
            size = 38.dp,
            ringColor = soft.hairline,
            ringWidth = 0.7.dp
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    textDirection = TextDirection.Content
                ),
                color = soft.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = entry.description,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = fontFamily,
                    fontSize = 12.sp,
                    textDirection = TextDirection.Content
                ),
                color = soft.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 34.dp)
                .clip(CircleShape)
                .background(pillBg)
                .clickable(role = Role.Button, onClick = rowClick)
                .padding(horizontal = 14.dp, vertical = 7.dp)
                .testTag("sheet_connector_pill_${connector.id}"),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isConnected) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(soft.statusDot)
                    )
                }
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp
                    ),
                    color = pillInk,
                    maxLines = 1
                )
            }
        }
    }
}
