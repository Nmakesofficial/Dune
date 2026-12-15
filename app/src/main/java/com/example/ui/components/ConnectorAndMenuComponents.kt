package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import com.example.R
import com.example.model.ReplyMode
import com.example.model.WorkspaceConnector
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.InstrumentSerifFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.DuneTheme

private val OnlineGreenDot = Color(0xFF22C55E)

private enum class ComposerMenuPage {
    MAIN,
    CONNECTORS,
    MORE
}

@Composable
fun connectorTitle(connector: WorkspaceConnector): String = when (connector) {
    WorkspaceConnector.FIREBASE -> stringResource(R.string.connector_firebase_name)
    WorkspaceConnector.SHEETS -> stringResource(R.string.connector_sheets_name)
    WorkspaceConnector.MAPS -> stringResource(R.string.connector_maps_name)
    WorkspaceConnector.DRIVE -> stringResource(R.string.connector_drive_name)
    WorkspaceConnector.COLAB_MCP -> stringResource(R.string.connector_colab_mcp_name)
    WorkspaceConnector.GITHUB -> stringResource(R.string.connector_github_name)
    WorkspaceConnector.NOTION -> stringResource(R.string.connector_notion_name)
}

@Composable
fun connectorDescription(connector: WorkspaceConnector): String = when (connector) {
    WorkspaceConnector.FIREBASE -> stringResource(R.string.connector_firebase_desc)
    WorkspaceConnector.SHEETS -> stringResource(R.string.connector_sheets_desc)
    WorkspaceConnector.MAPS -> stringResource(R.string.connector_maps_desc)
    WorkspaceConnector.DRIVE -> stringResource(R.string.connector_drive_desc)
    WorkspaceConnector.COLAB_MCP -> stringResource(R.string.connector_colab_mcp_desc)
    WorkspaceConnector.GITHUB -> stringResource(R.string.connector_github_desc)
    WorkspaceConnector.NOTION -> stringResource(R.string.connector_notion_desc)
}

/**
 * Circular badge rendering the real uploaded icon drawables for Firebase, Google Sheets,
 * and Google Maps, plus crisp custom vector emblems for Drive, Colab MCP, GitHub, and Notion.
 */
@Composable
fun ConnectorCircleBadge(
    connector: WorkspaceConnector,
    size: Dp,
    ringColor: Color,
    ringWidth: Dp = 1.8.dp,
    modifier: Modifier = Modifier
) {
    val bgColor = when (connector) {
        WorkspaceConnector.FIREBASE,
        WorkspaceConnector.SHEETS,
        WorkspaceConnector.MAPS,
        WorkspaceConnector.DRIVE,
        WorkspaceConnector.COLAB_MCP -> Color(0xFFFFFFFF)
        WorkspaceConnector.GITHUB -> Color(0xFF171717)
        WorkspaceConnector.NOTION -> Color(0xFF1E1E1D)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .border(ringWidth, ringColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when (connector) {
            WorkspaceConnector.FIREBASE -> {
                Image(
                    painter = painterResource(R.drawable.ic_connector_firebase),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size * 0.14f)
                )
            }
            WorkspaceConnector.SHEETS -> {
                Image(
                    painter = painterResource(R.drawable.ic_connector_sheets),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size * 0.15f)
                )
            }
            WorkspaceConnector.MAPS -> {
                Image(
                    painter = painterResource(R.drawable.ic_connector_maps),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size * 0.13f)
                )
            }
            WorkspaceConnector.DRIVE -> {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size * 0.22f)
                ) {
                    val w = this.size.width
                    val h = this.size.height
                    // Yellow left leg
                    val leftPath = Path().apply {
                        moveTo(w * 0.34f, h * 0.08f)
                        lineTo(w * 0.50f, h * 0.38f)
                        lineTo(w * 0.20f, h * 0.88f)
                        lineTo(w * 0.04f, h * 0.60f)
                        close()
                    }
                    drawPath(leftPath, color = Color(0xFFFBBC04))
                    // Green right leg
                    val rightPath = Path().apply {
                        moveTo(w * 0.34f, h * 0.08f)
                        lineTo(w * 0.66f, h * 0.08f)
                        lineTo(w * 0.96f, h * 0.60f)
                        lineTo(w * 0.64f, h * 0.60f)
                        close()
                    }
                    drawPath(rightPath, color = Color(0xFF34A853))
                    // Blue bottom bar
                    val bottomPath = Path().apply {
                        moveTo(w * 0.20f, h * 0.88f)
                        lineTo(w * 0.80f, h * 0.88f)
                        lineTo(w * 0.96f, h * 0.60f)
                        lineTo(w * 0.36f, h * 0.60f)
                        close()
                    }
                    drawPath(bottomPath, color = Color(0xFF4285F4))
                }
            }
            WorkspaceConnector.COLAB_MCP -> {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size * 0.21f)
                ) {
                    val w = this.size.width
                    val h = this.size.height
                    val strokeW = (w * 0.16f).coerceAtLeast(1.8f)
                    val stroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    // Google Colab interlocking C/infinity loops in amber + deep orange
                    drawArc(
                        color = Color(0xFFF9AB00),
                        startAngle = 42f,
                        sweepAngle = 276f,
                        useCenter = false,
                        topLeft = Offset(w * 0.05f, h * 0.22f),
                        size = Size(w * 0.56f, h * 0.56f),
                        style = stroke
                    )
                    drawArc(
                        color = Color(0xFFE8710A),
                        startAngle = 222f,
                        sweepAngle = 276f,
                        useCenter = false,
                        topLeft = Offset(w * 0.39f, h * 0.22f),
                        size = Size(w * 0.56f, h * 0.56f),
                        style = stroke
                    )
                }
            }
            WorkspaceConnector.GITHUB -> {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size * 0.24f)
                ) {
                    val w = this.size.width
                    val h = this.size.height
                    val stroke = Stroke(
                        width = (w * 0.14f).coerceAtLeast(1.5f),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    // Minimal crisp git-branch emblem
                    drawLine(
                        color = Color.White,
                        start = Offset(w * 0.30f, h * 0.28f),
                        end = Offset(w * 0.30f, h * 0.72f),
                        strokeWidth = stroke.width,
                        cap = StrokeCap.Round
                    )
                    val curve = Path().apply {
                        moveTo(w * 0.70f, h * 0.30f)
                        cubicTo(w * 0.70f, h * 0.58f, w * 0.30f, h * 0.48f, w * 0.30f, h * 0.72f)
                    }
                    drawPath(curve, color = Color.White, style = stroke)
                    drawCircle(Color.White, radius = w * 0.13f, center = Offset(w * 0.30f, h * 0.22f))
                    drawCircle(Color.White, radius = w * 0.13f, center = Offset(w * 0.70f, h * 0.24f))
                    drawCircle(Color.White, radius = w * 0.13f, center = Offset(w * 0.30f, h * 0.78f))
                }
            }
            WorkspaceConnector.NOTION -> {
                Text(
                    text = "N",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = InstrumentSerifFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = (size.value * 0.56f).sp,
                        lineHeight = (size.value * 0.6f).sp
                    ),
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Compact top-bar pill displayed right next to the Ghost icon whenever one or more
 * connectors are active in the current conversation.
 *
 * Strictly renders up to 3 overlapping circular icons (`connectors.take(3)`) with a crisp
 * green online status dot perched on the top-end edge. When more than 3 are active, tapping
 * opens [InConversationConnectorsPopup] to inspect all of them and toggle/disconnect.
 */
@Composable
fun ActiveConnectorsTopPill(
    connectors: List<WorkspaceConnector>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (connectors.isEmpty()) return
    val colors = DuneTheme.colors
    val visible = connectors.take(3)
    val iconSize = 26.dp
    val overlap = 7.dp
    val step = iconSize - overlap
    val stackWidth = iconSize + step * (visible.size - 1)
    val pillBg = if (colors.isDark) Color(0xFF262624) else Color(0xFFECECEE)
    val cutoutRing = if (colors.isDark) Color(0xFF1A1A18) else Color(0xFFFFFFFF)
    val cd = stringResource(R.string.cd_active_connectors, connectors.size)

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .minimumInteractiveComponentSize()
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = cd }
            .padding(horizontal = 2.dp, vertical = 4.dp)
            .testTag("active_connectors_top_pill"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.animateContentSize(
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            )
        ) {
            // Soft rounded capsule pill holding up to 3 overlapping connector icons
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(pillBg)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .width(stackWidth)
                        .height(iconSize),
                    contentAlignment = Alignment.CenterStart
                ) {
                    visible.forEachIndexed { idx, connector ->
                        ConnectorCircleBadge(
                            connector = connector,
                            size = iconSize,
                            ringColor = cutoutRing,
                            ringWidth = 2.dp,
                            modifier = Modifier
                                .offset(x = step * idx)
                                .zIndex((idx + 1).toFloat())
                        )
                    }
                }
            }

            // Crisp green active indicator dot on the top-end rim (matching reference screenshot)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 1.dp, y = (-1).dp)
                    .size(10.dp)
                    .zIndex(10f)
                    .clip(CircleShape)
                    .background(OnlineGreenDot)
                    .border(1.8.dp, colors.background, CircleShape)
            )
        }
    }
}

/**
 * Floating in-conversation connectors manager popover anchored directly beneath the
 * top-bar [ActiveConnectorsTopPill]. Lets the user see all active & available workspace
 * connectors, switch individual ones on/off, or toggle all in one tap without leaving chat.
 */
@Composable
fun InConversationConnectorsPopup(
    activeConnectorIds: Set<String>,
    isGoogleWorkspaceAuthorized: Boolean = false,
    onConnectGoogleWorkspace: () -> Unit = {},
    onToggleConnector: (String) -> Unit,
    onToggleAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val uiFont = if (isRtl) CairoFontFamily else InterFontFamily
    val yOffsetPx = with(density) { 46.dp.roundToPx() }
    val cardBg = soft.cardSurface
    val borderColor = soft.hairline
    val connectedCount = activeConnectorIds.size
    val anyConnected = connectedCount > 0

    Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(0, yOffsetPx),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Column(
            modifier = Modifier
                .width(312.dp)
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 24.dp,
                    backgroundColor = cardBg,
                    elevation = soft.popupShadow,
                    borderColor = borderColor
                )
                .padding(vertical = 14.dp)
                .testTag("connectors_top_popover")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.connectors_title),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            textDirection = TextDirection.Content
                        ),
                        color = colors.headingInk
                    )
                    Text(
                        text = if (anyConnected) {
                            stringResource(R.string.connectors_connected_count, connectedCount)
                        } else {
                            stringResource(R.string.connectors_none_connected)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = uiFont,
                            fontSize = 11.5.sp,
                            textDirection = TextDirection.Content
                        ),
                        color = if (anyConnected) OnlineGreenDot else colors.muted
                    )
                }

                ToggleAllConnectorsPill(
                    anyConnected = anyConnected,
                    fontFamily = uiFont,
                    onClick = onToggleAll,
                    tag = "top_popover_toggle_all_button"
                )
            }

            HorizontalDivider(
                color = borderColor.copy(alpha = 0.75f),
                modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 310.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                WorkspaceConnector.entries.forEach { connector ->
                    val enabled = connector.id in activeConnectorIds
                    ConnectorToggleRow(
                        connector = connector,
                        enabled = enabled,
                        ringColor = borderColor,
                        fontFamily = uiFont,
                        onToggle = { onToggleConnector(connector.id) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            WorkspaceOAuthStatusRow(
                isAuthorized = isGoogleWorkspaceAuthorized,
                fontFamily = uiFont,
                onConnect = onConnectGoogleWorkspace,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )
            Text(
                text = stringResource(R.string.connectors_scope_notice),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = uiFont,
                    fontSize = 11.sp,
                    textDirection = TextDirection.Content
                ),
                color = colors.muted.copy(alpha = 0.78f),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * Floating sleek rounded Composer Controls ("More") popup anchored right above the
 * composer controls button inside the text box, matching the reference card layout:
 * - Add photos & files
 * - (divider)
 * - Agent mode
 * - Use connectors  > (inline submenu with live Switch toggles + Toggle all!)
 * - Deep research
 * - Create image
 * - More  > (Story & paper, Voice mode, App settings)
 */
@Composable
fun ComposerControlsPopup(
    replyMode: ReplyMode,
    isAgentModeEnabled: Boolean,
    isCreateImageMode: Boolean,
    activeConnectorIds: Set<String>,
    isGoogleWorkspaceAuthorized: Boolean = false,
    onConnectGoogleWorkspace: () -> Unit = {},
    onDismiss: () -> Unit,
    onAddPhotosAndFiles: () -> Unit,
    onToggleAgentMode: () -> Unit,
    onToggleDeepResearch: () -> Unit,
    onToggleCreateImage: () -> Unit,
    onToggleConnector: (String) -> Unit,
    onToggleAllConnectors: () -> Unit,
    onTogglePaperMode: () -> Unit,
    onOpenOfficeStudio: () -> Unit = {},
    onOpenVoiceMode: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val uiFont = if (isRtl) CairoFontFamily else InterFontFamily
    var currentPage by remember { mutableStateOf(ComposerMenuPage.MAIN) }

    val yOffsetPx = with(density) { (-54).dp.roundToPx() }
    val cardBg = soft.cardSurface
    val borderColor = soft.hairline
    val activeRowBg = soft.subtleFill
    val slideSign = if (isRtl) -1 else 1

    Popup(
        alignment = Alignment.BottomStart,
        offset = IntOffset(0, yOffsetPx),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Box(
            modifier = Modifier
                .width(if (currentPage == ComposerMenuPage.CONNECTORS) 308.dp else 268.dp)
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 24.dp,
                    backgroundColor = cardBg,
                    elevation = soft.popupShadow,
                    borderColor = borderColor
                )
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = 0.88f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
                .testTag("composer_controls_popup")
        ) {
            AnimatedContent(
                targetState = currentPage,
                transitionSpec = {
                    val forward = targetState != ComposerMenuPage.MAIN
                    val dir = if (forward) slideSign else -slideSign
                    (slideInHorizontally(tween(190)) { it / 4 * dir } + fadeIn(tween(160)))
                        .togetherWith(
                            slideOutHorizontally(tween(150)) { -it / 5 * dir } + fadeOut(tween(120))
                        )
                },
                label = "composer_menu_page"
            ) { page ->
                when (page) {
                    ComposerMenuPage.MAIN -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ComposerMenuActionRow(
                                label = stringResource(R.string.composer_add_photos_files),
                                fontFamily = uiFont,
                                isActive = false,
                                activeBg = activeRowBg,
                                tag = "menu_item_add_photos",
                                leadingIcon = { tint ->
                                    PaperclipAttachIcon(tint = tint, modifier = Modifier.size(19.dp))
                                },
                                onClick = {
                                    onDismiss()
                                    onAddPhotosAndFiles()
                                }
                            )

                            HorizontalDivider(
                                color = borderColor.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )

                            ComposerMenuActionRow(
                                label = stringResource(R.string.composer_agent_mode),
                                fontFamily = uiFont,
                                isActive = isAgentModeEnabled,
                                activeBg = activeRowBg,
                                tag = "menu_item_agent_mode",
                                leadingIcon = { tint ->
                                    ThinAgentModeIcon(tint = tint, modifier = Modifier.size(19.dp))
                                },
                                onClick = {
                                    onToggleAgentMode()
                                    onDismiss()
                                }
                            )

                            val connectedCount = activeConnectorIds.size
                            ComposerMenuActionRow(
                                label = stringResource(R.string.composer_use_connectors),
                                fontFamily = uiFont,
                                isActive = false,
                                activeBg = activeRowBg,
                                tag = "menu_item_use_connectors",
                                leadingIcon = { tint ->
                                    ThinConnectorsIcon(tint = tint, modifier = Modifier.size(19.dp))
                                },
                                trailing = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (connectedCount > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(OnlineGreenDot.copy(alpha = 0.16f))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "$connectedCount",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = InterFontFamily,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 11.sp
                                                    ),
                                                    color = OnlineGreenDot
                                                )
                                            }
                                        }
                                        ThinChevronEndIcon(
                                            tint = colors.muted,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                },
                                onClick = { currentPage = ComposerMenuPage.CONNECTORS }
                            )

                            ComposerMenuActionRow(
                                label = stringResource(R.string.composer_deep_research),
                                fontFamily = uiFont,
                                isActive = replyMode == ReplyMode.SCIENCE,
                                activeBg = activeRowBg,
                                tag = "menu_item_deep_research",
                                leadingIcon = { tint ->
                                    ThinDeepResearchIcon(tint = tint, modifier = Modifier.size(19.dp))
                                },
                                onClick = {
                                    onToggleDeepResearch()
                                    onDismiss()
                                }
                            )

                            ComposerMenuActionRow(
                                label = stringResource(R.string.composer_create_image),
                                fontFamily = uiFont,
                                isActive = isCreateImageMode,
                                activeBg = activeRowBg,
                                tag = "menu_item_create_image",
                                leadingIcon = { tint ->
                                    ThinCreateImageIcon(tint = tint, modifier = Modifier.size(19.dp))
                                },
                                onClick = {
                                    onToggleCreateImage()
                                    onDismiss()
                                }
                            )

                            ComposerMenuActionRow(
                                label = if (isRtl) "استوديو Office" else "Office Studio",
                                fontFamily = uiFont,
                                isActive = replyMode == ReplyMode.OFFICE_STUDIO,
                                activeBg = activeRowBg,
                                tag = "menu_item_office_studio",
                                leadingIcon = { tint ->
                                    Icon(
                                        imageVector = Icons.Outlined.Description,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(19.dp)
                                    )
                                },
                                onClick = {
                                    onDismiss()
                                    onOpenOfficeStudio()
                                }
                            )

                            ComposerMenuActionRow(
                                label = stringResource(R.string.composer_more),
                                fontFamily = uiFont,
                                isActive = false,
                                activeBg = activeRowBg,
                                tag = "menu_item_more",
                                leadingIcon = { tint ->
                                    ThinMoreDotsIcon(tint = tint, modifier = Modifier.size(19.dp))
                                },
                                trailing = {
                                    ThinChevronEndIcon(
                                        tint = colors.muted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                onClick = { currentPage = ComposerMenuPage.MORE }
                            )
                        }
                    }

                    ComposerMenuPage.CONNECTORS -> {
                        val anyConnected = activeConnectorIds.isNotEmpty()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 8.dp, end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(role = Role.Button) {
                                            currentPage = ComposerMenuPage.MAIN
                                        }
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ThinChevronStartIcon(
                                        tint = colors.primaryInk,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.connectors_title),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = uiFont,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.5.sp
                                        ),
                                        color = colors.headingInk
                                    )
                                }

                                ToggleAllConnectorsPill(
                                    anyConnected = anyConnected,
                                    fontFamily = uiFont,
                                    onClick = onToggleAllConnectors,
                                    tag = "composer_connectors_toggle_all"
                                )
                            }

                            HorizontalDivider(
                                color = borderColor.copy(alpha = 0.8f),
                                modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 286.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                WorkspaceConnector.entries.forEach { connector ->
                                    ConnectorToggleRow(
                                        connector = connector,
                                        enabled = connector.id in activeConnectorIds,
                                        ringColor = borderColor,
                                        fontFamily = uiFont,
                                        onToggle = { onToggleConnector(connector.id) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            WorkspaceOAuthStatusRow(
                                isAuthorized = isGoogleWorkspaceAuthorized,
                                fontFamily = uiFont,
                                onConnect = onConnectGoogleWorkspace,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )
                            Text(
                                text = stringResource(R.string.connectors_scope_notice),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = uiFont,
                                    fontSize = 10.5.sp,
                                    textDirection = TextDirection.Content
                                ),
                                color = colors.muted.copy(alpha = 0.78f),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                            )
                        }
                    }

                    ComposerMenuPage.MORE -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(role = Role.Button) {
                                        currentPage = ComposerMenuPage.MAIN
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ThinChevronStartIcon(
                                    tint = colors.primaryInk,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.composer_more),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = uiFont,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.5.sp
                                    ),
                                    color = colors.headingInk
                                )
                            }

                            HorizontalDivider(
                                color = borderColor.copy(alpha = 0.8f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )

                            ComposerMenuActionRow(
                                label = stringResource(R.string.composer_paper_writer),
                                fontFamily = uiFont,
                                isActive = replyMode == ReplyMode.PAPER,
                                activeBg = activeRowBg,
                                tag = "menu_more_paper",
                                leadingIcon = { tint ->
                                    ThinPaperIcon(tint = tint, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    onTogglePaperMode()
                                    onDismiss()
                                }
                            )

                            ComposerMenuActionRow(
                                label = stringResource(R.string.composer_voice_mode),
                                fontFamily = uiFont,
                                isActive = false,
                                activeBg = activeRowBg,
                                tag = "menu_more_voice",
                                leadingIcon = { tint ->
                                    VoiceWaveIcon(tint = tint, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    onDismiss()
                                    onOpenVoiceMode()
                                }
                            )

                            ComposerMenuActionRow(
                                label = stringResource(R.string.composer_app_settings),
                                fontFamily = uiFont,
                                isActive = false,
                                activeBg = activeRowBg,
                                tag = "menu_more_settings",
                                leadingIcon = { tint ->
                                    ThinSettingsIcon(tint = tint, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    onDismiss()
                                    onOpenAppSettings()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerMenuActionRow(
    label: String,
    fontFamily: FontFamily,
    isActive: Boolean,
    activeBg: Color,
    tag: String,
    leadingIcon: @Composable (Color) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = DuneTheme.colors
    val rowBg by animateColorAsState(
        targetValue = if (isActive) activeBg else Color.Transparent,
        animationSpec = tween(150),
        label = "menu_row_bg"
    )
    val ink = if (isActive) colors.headingInk else colors.primaryInk.copy(alpha = 0.92f)

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(rowBg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics { selected = isActive }
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(22.dp),
            contentAlignment = Alignment.Center
        ) {
            leadingIcon(ink)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = fontFamily,
                fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                fontSize = 15.sp,
                textDirection = TextDirection.Content
            ),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            trailing()
        } else if (isActive) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = if (colors.isDark) colors.accentSand else colors.heroLogo,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun ConnectorToggleRow(
    connector: WorkspaceConnector,
    enabled: Boolean,
    ringColor: Color,
    fontFamily: FontFamily,
    onToggle: () -> Unit
) {
    val colors = DuneTheme.colors
    val rowBg by animateColorAsState(
        targetValue = if (enabled) {
            if (colors.isDark) Color(0xFF2D2D2A) else Color(0xFFEAEFF4)
        } else {
            Color.Transparent
        },
        animationSpec = tween(150),
        label = "connector_row_bg"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .clickable(role = Role.Switch, onClick = onToggle)
            .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
            .testTag("connector_row_${connector.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ConnectorCircleBadge(
            connector = connector,
            size = 34.dp,
            ringColor = ringColor,
            ringWidth = 1.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = connectorTitle(connector),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = fontFamily,
                    fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 14.sp,
                    textDirection = TextDirection.Content
                ),
                color = colors.headingInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = connectorDescription(connector),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = fontFamily,
                    fontSize = 11.sp,
                    textDirection = TextDirection.Content
                ),
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = enabled,
            onCheckedChange = { onToggle() },
            modifier = Modifier
                .scale(0.82f)
                .testTag("connector_switch_${connector.id}"),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = OnlineGreenDot,
                uncheckedThumbColor = if (colors.isDark) Color(0xFFB5B5B0) else Color.White,
                uncheckedTrackColor = if (colors.isDark) Color(0xFF3A3A36) else Color(0xFFD2D6DC),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

@Composable
private fun ToggleAllConnectorsPill(
    anyConnected: Boolean,
    fontFamily: FontFamily,
    onClick: () -> Unit,
    tag: String
) {
    val soft = rememberSoftPremiumTokens()
    SoftPremiumPill(
        text = stringResource(
            if (anyConnected) R.string.connectors_toggle_all_off else R.string.connectors_toggle_all_on
        ),
        fontFamily = fontFamily,
        selected = anyConnected,
        fontSize = 11.5.sp,
        horizontalPadding = 11.dp,
        verticalPadding = 5.dp,
        onClick = onClick,
        modifier = Modifier.testTag(tag)
    )
}

@Composable
private fun WorkspaceOAuthStatusRow(
    isAuthorized: Boolean,
    fontFamily: FontFamily,
    onConnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val statusText = stringResource(
        if (isAuthorized) R.string.workspace_oauth_connected else R.string.workspace_oauth_connect
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isAuthorized) OnlineGreenDot.copy(alpha = 0.12f)
                else if (colors.isDark) Color(0xFF282826) else Color(0xFFF2F2EE)
            )
            .clickable(enabled = !isAuthorized, role = Role.Button, onClick = onConnect)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag("workspace_oauth_status_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (isAuthorized) OnlineGreenDot else Color(0xFFF9AB00))
        )
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.5.sp,
                textDirection = TextDirection.Content
            ),
            color = if (isAuthorized) OnlineGreenDot else colors.headingInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

// ---------------------------------------------------------------------------
// Delicate thin-stroke outline icons matching the floating composer menu style
// ---------------------------------------------------------------------------

@Composable
fun ThinAgentModeIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (size.minDimension * 0.082f).coerceAtLeast(1.35f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val dash = PathEffect.dashPathEffect(floatArrayOf(w * 0.14f, w * 0.12f), 0f)
        // Outer soft rounded frame (open bottom-right for pointer)
        val boxPath = Path().apply {
            moveTo(w * 0.42f, h * 0.84f)
            lineTo(w * 0.24f, h * 0.84f)
            quadraticTo(w * 0.12f, h * 0.84f, w * 0.12f, h * 0.72f)
            lineTo(w * 0.12f, h * 0.26f)
            quadraticTo(w * 0.12f, h * 0.14f, w * 0.24f, h * 0.14f)
            lineTo(w * 0.72f, h * 0.14f)
            quadraticTo(w * 0.84f, h * 0.14f, w * 0.84f, h * 0.26f)
            lineTo(w * 0.84f, h * 0.42f)
        }
        drawPath(boxPath, color = tint, style = stroke)
        // Tiny action sparkle dots around top-left inside frame
        drawLine(
            tint,
            Offset(w * 0.34f, h * 0.32f),
            Offset(w * 0.42f, h * 0.40f),
            strokeWidth = sw * 0.9f,
            cap = StrokeCap.Round,
            pathEffect = dash
        )
        drawCircle(tint, radius = sw * 0.55f, center = Offset(w * 0.56f, h * 0.32f))
        drawCircle(tint, radius = sw * 0.55f, center = Offset(w * 0.31f, h * 0.56f))
        // Crisp cursor arrow at bottom-right
        val cursor = Path().apply {
            moveTo(w * 0.50f, h * 0.49f)
            lineTo(w * 0.88f, h * 0.65f)
            lineTo(w * 0.71f, h * 0.71f)
            lineTo(w * 0.65f, h * 0.88f)
            close()
        }
        drawPath(cursor, color = tint, style = stroke)
    }
}

@Composable
fun ThinConnectorsIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (size.minDimension * 0.082f).coerceAtLeast(1.35f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val r = w * 0.135f
        val tl = Offset(w * 0.26f, h * 0.26f)
        val tr = Offset(w * 0.74f, h * 0.26f)
        val bl = Offset(w * 0.26f, h * 0.74f)
        val br = Offset(w * 0.74f, h * 0.74f)
        // Connecting arms
        drawLine(tint, Offset(tl.x + r * 0.7f, tl.y + r * 0.7f), Offset(br.x - r * 0.7f, br.y - r * 0.7f), sw, StrokeCap.Round)
        drawLine(tint, Offset(tr.x - r * 0.7f, tr.y + r * 0.7f), Offset(bl.x + r * 0.7f, bl.y - r * 0.7f), sw, StrokeCap.Round)
        // Four crisp circular nodes
        drawCircle(tint, r, tl, style = stroke)
        drawCircle(tint, r, tr, style = stroke)
        drawCircle(tint, r, bl, style = stroke)
        drawCircle(tint, r, br, style = stroke)
    }
}

@Composable
fun ThinDeepResearchIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (size.minDimension * 0.082f).coerceAtLeast(1.35f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Sleek telescope tube angled slightly upward-right
        val tube = Path().apply {
            moveTo(w * 0.13f, h * 0.44f)
            lineTo(w * 0.74f, h * 0.18f)
            lineTo(w * 0.87f, h * 0.44f)
            lineTo(w * 0.22f, h * 0.60f)
            close()
        }
        drawPath(tube, color = tint, style = stroke)
        // Collar ring detail
        drawLine(
            tint,
            Offset(w * 0.56f, h * 0.26f),
            Offset(w * 0.66f, h * 0.49f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        // Tripod pivot & two crisp legs
        val pivot = Offset(w * 0.49f, h * 0.55f)
        drawLine(tint, pivot, Offset(w * 0.34f, h * 0.88f), sw, StrokeCap.Round)
        drawLine(tint, pivot, Offset(w * 0.64f, h * 0.88f), sw, StrokeCap.Round)
        drawLine(tint, pivot, Offset(w * 0.49f, h * 0.82f), sw * 0.85f, StrokeCap.Round)
    }
}

@Composable
fun ThinCreateImageIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (size.minDimension * 0.082f).coerceAtLeast(1.35f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Back offset photo card hint (top-right)
        val backPath = Path().apply {
            moveTo(w * 0.28f, h * 0.24f)
            lineTo(w * 0.28f, h * 0.20f)
            quadraticTo(w * 0.28f, h * 0.12f, w * 0.36f, h * 0.12f)
            lineTo(w * 0.78f, h * 0.12f)
            quadraticTo(w * 0.88f, h * 0.12f, w * 0.88f, h * 0.22f)
            lineTo(w * 0.88f, h * 0.62f)
            quadraticTo(w * 0.88f, h * 0.70f, w * 0.80f, h * 0.70f)
            lineTo(w * 0.76f, h * 0.70f)
        }
        drawPath(backPath, color = tint, style = stroke)
        // Front rounded photo frame
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.12f, h * 0.26f),
            size = Size(w * 0.64f, h * 0.60f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = stroke
        )
        // Sun dot
        drawCircle(tint, radius = w * 0.055f, center = Offset(w * 0.31f, h * 0.44f))
        // Minimal mountain horizon
        val mountain = Path().apply {
            moveTo(w * 0.16f, h * 0.76f)
            lineTo(w * 0.36f, h * 0.58f)
            lineTo(w * 0.50f, h * 0.70f)
            lineTo(w * 0.60f, h * 0.60f)
            lineTo(w * 0.73f, h * 0.75f)
        }
        drawPath(mountain, color = tint, style = stroke)
    }
}

@Composable
fun ThinMoreDotsIcon(tint: Color, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.ic_more_fill),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

@Composable
fun ThinChevronEndIcon(tint: Color, modifier: Modifier = Modifier) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (size.minDimension * 0.12f).coerceAtLeast(1.35f)
        val path = Path().apply {
            if (isRtl) {
                moveTo(w * 0.64f, h * 0.20f)
                lineTo(w * 0.32f, h * 0.50f)
                lineTo(w * 0.64f, h * 0.80f)
            } else {
                moveTo(w * 0.36f, h * 0.20f)
                lineTo(w * 0.68f, h * 0.50f)
                lineTo(w * 0.36f, h * 0.80f)
            }
        }
        drawPath(path, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun ThinChevronStartIcon(tint: Color, modifier: Modifier = Modifier) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (size.minDimension * 0.12f).coerceAtLeast(1.35f)
        val path = Path().apply {
            if (isRtl) {
                moveTo(w * 0.36f, h * 0.20f)
                lineTo(w * 0.68f, h * 0.50f)
                lineTo(w * 0.36f, h * 0.80f)
            } else {
                moveTo(w * 0.64f, h * 0.20f)
                lineTo(w * 0.32f, h * 0.50f)
                lineTo(w * 0.64f, h * 0.80f)
            }
        }
        drawPath(path, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
