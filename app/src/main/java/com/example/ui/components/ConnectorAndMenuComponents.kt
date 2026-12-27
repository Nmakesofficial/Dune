package com.example.ui.components

import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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
import com.example.ui.theme.appStringResource as stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.example.model.WorkspaceConnector
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.DuneTheme

private val OnlineGreenDot = Color(0xFF22C55E)

@Composable
fun connectorTitle(connector: WorkspaceConnector): String = when (connector) {
    WorkspaceConnector.FIREBASE -> stringResource(R.string.connector_firebase_name)
    WorkspaceConnector.SHEETS -> stringResource(R.string.connector_sheets_name)
    WorkspaceConnector.MAPS -> stringResource(R.string.connector_maps_name)
    WorkspaceConnector.DRIVE -> stringResource(R.string.connector_drive_name)
    WorkspaceConnector.COLAB_MCP -> stringResource(R.string.connector_colab_mcp_name)
    WorkspaceConnector.GITHUB -> stringResource(R.string.connector_github_name)
    WorkspaceConnector.GMAIL -> stringResource(R.string.connector_gmail_name)
    WorkspaceConnector.DOCS -> stringResource(R.string.connector_docs_name)
    WorkspaceConnector.WEBSITE_MCP -> stringResource(R.string.connector_website_mcp_name)
}

@Composable
fun connectorDescription(connector: WorkspaceConnector): String = when (connector) {
    WorkspaceConnector.FIREBASE -> stringResource(R.string.connector_firebase_desc)
    WorkspaceConnector.SHEETS -> stringResource(R.string.connector_sheets_desc)
    WorkspaceConnector.MAPS -> stringResource(R.string.connector_maps_desc)
    WorkspaceConnector.DRIVE -> stringResource(R.string.connector_drive_desc)
    WorkspaceConnector.COLAB_MCP -> stringResource(R.string.connector_colab_mcp_desc)
    WorkspaceConnector.GITHUB -> stringResource(R.string.connector_github_desc)
    WorkspaceConnector.GMAIL -> stringResource(R.string.connector_gmail_desc)
    WorkspaceConnector.DOCS -> stringResource(R.string.connector_docs_desc)
    WorkspaceConnector.WEBSITE_MCP -> stringResource(R.string.connector_website_mcp_desc)
}

/**
 * Circular badge rendering the real uploaded icon drawables for Firebase, Google Sheets,
 * and Google Maps, plus crisp custom vector emblems for Drive, Colab MCP, GitHub, Gmail, Docs, and Website MCP.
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
        WorkspaceConnector.COLAB_MCP,
        WorkspaceConnector.GMAIL,
        WorkspaceConnector.DOCS -> Color(0xFFFFFFFF)
        WorkspaceConnector.GITHUB -> Color(0xFF171717)
        WorkspaceConnector.WEBSITE_MCP -> Color(0xFF1F2937)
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
                    painter = painterResource(R.drawable.ic_svg_google_maps),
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
                androidx.compose.material3.Icon(
                    painter = painterResource(R.drawable.ic_svg_github),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.fillMaxSize().padding(size * 0.18f)
                )
            }
            WorkspaceConnector.GMAIL -> {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size * 0.22f)
                ) {
                    val w = this.size.width
                    val h = this.size.height
                    val strokeW = (w * 0.14f).coerceAtLeast(1.8f)
                    drawRoundRect(
                        color = Color(0xFFEA4335),
                        topLeft = Offset(w * 0.06f, h * 0.18f),
                        size = Size(w * 0.88f, h * 0.64f),
                        cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                        style = Stroke(width = strokeW)
                    )
                    val flap = Path().apply {
                        moveTo(w * 0.10f, h * 0.24f)
                        lineTo(w * 0.50f, h * 0.56f)
                        lineTo(w * 0.90f, h * 0.24f)
                    }
                    drawPath(
                        path = flap,
                        color = Color(0xFFEA4335),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
            WorkspaceConnector.DOCS -> {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(com.example.R.drawable.ic_svg_google_docs),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(size * 0.18f)
                )
            }
            WorkspaceConnector.WEBSITE_MCP -> {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size * 0.21f)
                ) {
                    val w = this.size.width
                    val h = this.size.height
                    val sand = Color(0xFFD6A76F)
                    val stroke = Stroke(width = (w * 0.10f).coerceAtLeast(1.5f), cap = StrokeCap.Round)
                    drawCircle(color = sand, radius = w * 0.38f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                    drawLine(
                        color = sand,
                        start = Offset(w * 0.14f, h * 0.5f),
                        end = Offset(w * 0.86f, h * 0.5f),
                        strokeWidth = stroke.width * 0.8f
                    )
                    drawOval(
                        color = sand,
                        topLeft = Offset(w * 0.32f, h * 0.12f),
                        size = Size(w * 0.36f, h * 0.76f),
                        style = Stroke(width = stroke.width * 0.78f)
                    )
                    drawCircle(color = Color(0xFF34D399), radius = w * 0.13f, center = Offset(w * 0.80f, h * 0.22f))
                }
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
    onManageConnectors: () -> Unit = {},
    onToggleConnector: (String) -> Unit,
    onToggleAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val density = LocalDensity.current
    val isRtl = LocalAppLanguage.current.isRtl
    val appDir = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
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
        CompositionLocalProvider(LocalLayoutDirection provides appDir) {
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(soft.subtleFill)
                    .clickable(role = Role.Button) {
                        onDismiss()
                        onManageConnectors()
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("top_popover_manage_connectors_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.connectors_manage_cta),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    ),
                    color = colors.headingInk
                )
                ThinChevronEndIcon(tint = colors.muted, modifier = Modifier.size(13.dp))
            }
        }
        }
    }
}

/**
 * Floating rounded composer controls popup anchored above the composer controls button:
 * - Two quick cards side by side: Photos & videos | Files (each opens its system picker directly)
 * - Use connectors card (opens the inline connectors page with live Switch toggles)
 * - Agent mode card
 * - Create image
 * - AI task (bread icon)
 */
@Composable
fun ComposerControlsPopup(
    isAgentModeEnabled: Boolean,
    isCreateImageMode: Boolean,
    activeConnectorIds: Set<String>,
    isGoogleWorkspaceAuthorized: Boolean = false,
    onConnectGoogleWorkspace: () -> Unit = {},
    onManageConnectors: () -> Unit = {},
    onDismiss: () -> Unit,
    onTakePhoto: () -> Unit = {},
    onPickPhotosAndVideos: () -> Unit,
    onPickFiles: () -> Unit,
    onToggleAgentMode: () -> Unit,
    onToggleCreateImage: () -> Unit,
    onToggleConnector: (String) -> Unit,
    onToggleAllConnectors: () -> Unit,
    onOpenAiTask: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val isRtl = LocalAppLanguage.current.isRtl
    val uiFont = if (isRtl) CairoFontFamily else InterFontFamily

    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = soft.cardSurface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
                    .testTag("composer_controls_popup"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ComposerQuickCard(if (isRtl) "الصور" else "Photos", uiFont, "menu_item_photos_videos",
                        { Icon(androidx.compose.ui.res.painterResource(com.example.R.drawable.ic_svg_picture), null, tint = it, modifier = Modifier.size(22.dp)) }, Modifier.weight(1f)
                    ) { onDismiss(); onPickPhotosAndVideos() }
                    ComposerQuickCard(if (isRtl) "الكاميرا" else "Camera", uiFont, "menu_item_camera",
                        { Icon(Icons.Outlined.PhotoCamera, null, tint = it) }, Modifier.weight(1f)
                    ) { onDismiss(); onTakePhoto() }
                    ComposerQuickCard(if (isRtl) "الملفات" else "Files", uiFont, "menu_item_files",
                        { PaperclipAttachIcon(tint = it, modifier = Modifier.size(22.dp)) }, Modifier.weight(1f)
                    ) { onDismiss(); onPickFiles() }
                }

                @Composable
                fun item(ar: String, en: String, subAr: String, subEn: String, active: Boolean, tag: String,
                         icon: @Composable (Color) -> Unit, action: () -> Unit) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (active) soft.subtleFill else Color.Transparent)
                            .clickable(role = Role.Button) { onDismiss(); action() }
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .testTag(tag),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        icon(colors.primaryInk)
                        Column {
                            Text(if (isRtl) ar else en, fontFamily = uiFont, fontSize = 16.sp, color = colors.primaryInk)
                            Text(if (isRtl) subAr else subEn, fontFamily = uiFont, fontSize = 13.sp, color = colors.muted)
                        }
                    }
                }

                item("إنشاء الصور", "Create images", "إنشاء صور من وصفك", "Generate images from a prompt",
                    isCreateImageMode, "menu_item_create_image",
                    { ThinCreateImageIcon(tint = it, modifier = Modifier.size(22.dp)) }, onToggleCreateImage)
                item("وضع الوكيل", "Agent mode", "بناء مشاريع كاملة بملف ZIP", "Build full projects as ZIP",
                    isAgentModeEnabled, "menu_item_agent_mode",
                    { ThinAgentModeIcon(tint = it, modifier = Modifier.size(22.dp)) }, onToggleAgentMode)
                item("الموصلات", "Connectors", "ربط التطبيقات أو فك ربطها (${activeConnectorIds.size})",
                    "Link or unlink apps (${activeConnectorIds.size})", false, "menu_item_use_connectors",
                    { ThinConnectorsIcon(tint = it, modifier = Modifier.size(22.dp)) }, onManageConnectors)
                item("مهمة AI", "AI task", "تنفيذ المهام في تطبيقاتك", "Run tasks in your apps",
                    false, "menu_item_ai_task",
                    { BreadIcon(tint = it, modifier = Modifier.size(22.dp)) }, onOpenAiTask)
            }
        }
        }
    }
}

@Composable
private fun ComposerQuickCard(
    label: String,
    fontFamily: FontFamily,
    tag: String,
    leadingIcon: @Composable (Color) -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val ink = colors.primaryInk.copy(alpha = 0.92f)
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(80.dp)
            .clip(shape)
            .background(soft.subtleFill)
            .border(1.dp, soft.hairline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center
        ) {
            leadingIcon(ink)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                textDirection = TextDirection.Content
            ),
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ComposerWideCard(
    label: String,
    fontFamily: FontFamily,
    isActive: Boolean,
    tag: String,
    leadingIcon: @Composable (Color) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val ink = if (isActive) colors.headingInk else colors.primaryInk.copy(alpha = 0.92f)
    val accent = if (colors.isDark) colors.accentSand else colors.heroLogo
    val borderTint by animateColorAsState(
        targetValue = if (isActive) accent.copy(alpha = 0.55f) else soft.hairline,
        animationSpec = tween(150),
        label = "wide_card_border"
    )
    val shape = RoundedCornerShape(16.dp)

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(shape)
            .background(soft.subtleFill)
            .border(1.dp, borderTint, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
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
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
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
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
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
