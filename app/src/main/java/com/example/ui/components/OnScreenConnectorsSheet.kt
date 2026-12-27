package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.WorkspaceConnector
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.appStringResource as stringResource

private val ConnectedEmerald = Color(0xFF22C55E)

/**
 * Bottom pop-up connectors card styled directly with Dune's active theme tokens
 * (Light, Dark, Pure Black, and Charcoal).
 * Supports one-tap Connect & Disconnect right inside chat and reflects live AI prompt changes.
 */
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
    val colors = DuneTheme.colors
    val isDark = colors.isDark
    val isRtl = LocalAppLanguage.current.isRtl
    val appDir = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val uiFont = if (isRtl) CairoFontFamily else InterFontFamily

    val sheetBg = colors.surface
    val sheetTopTint = if (isDark) colors.surfaceHigh else colors.surfaceLow
    val sheetBorder = colors.inputBorder.copy(alpha = if (isDark) 0.72f else 0.9f)
    val cardBg = if (isDark) colors.surfaceHigh.copy(alpha = 0.72f) else colors.surfaceLow
    val rowDivider = colors.dividerMid.copy(alpha = if (isDark) 0.75f else 0.85f)
    val sideTileBg = if (isDark) colors.controlFill else colors.surface
    val centerTileBg = if (isDark) colors.surfaceHigh else Color.White
    val closeBg = colors.controlFill
    val titleInk = colors.headingInk
    val bodyInk = colors.muted
    val handleColor = colors.muted.copy(alpha = 0.35f)
    val ambientGlow = colors.accentSand

    val sheetShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp, bottomStart = 28.dp, bottomEnd = 28.dp)
    val closeCd = stringResource(R.string.cd_close_connectors)

    val items = remember {
        listOf(
            WorkspaceConnector.GMAIL,
            WorkspaceConnector.DRIVE,
            WorkspaceConnector.DOCS,
            WorkspaceConnector.SHEETS
        )
    }

    CompositionLocalProvider(LocalLayoutDirection provides appDir) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.56f else 0.32f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp)
                    .shadow(
                        elevation = if (isDark) 20.dp else 14.dp,
                        shape = sheetShape,
                        ambientColor = Color.Black.copy(alpha = if (isDark) 0.5f else 0.16f),
                        spotColor = Color.Black.copy(alpha = if (isDark) 0.5f else 0.16f)
                    )
                    .clip(sheetShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(sheetTopTint, sheetBg, sheetBg)
                        )
                    )
                    .border(0.9.dp, sheetBorder, sheetShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("on_screen_connectors_sheet")
            ) {
                // Soft ambient dune radial glow & orbital arc behind the floating icon trio
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(235.dp)
                ) {
                    val centerX = size.width / 2f
                    val glowCenter = Offset(centerX, 114.dp.toPx())
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ambientGlow.copy(alpha = if (isDark) 0.18f else 0.22f),
                                ambientGlow.copy(alpha = if (isDark) 0.05f else 0.06f),
                                Color.Transparent
                            ),
                            center = glowCenter,
                            radius = 160.dp.toPx()
                        ),
                        radius = 160.dp.toPx(),
                        center = glowCenter
                    )
                    drawArc(
                        color = ambientGlow.copy(alpha = if (isDark) 0.14f else 0.24f),
                        startAngle = 205f,
                        sweepAngle = 130f,
                        useCenter = false,
                        topLeft = Offset(centerX - 112.dp.toPx(), 40.dp.toPx()),
                        size = Size(224.dp.toPx(), 150.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(top = 10.dp, bottom = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Drag handle pill
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(handleColor)
                    )

                    // Top close button row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onDismiss)
                                .semantics { contentDescription = closeCd }
                                .testTag("connectors_sheet_close_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(closeBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    tint = titleInk,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // Hero trio of floating rounded-square app icon tiles (Drive | Gmail | Docs)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(102.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HeroIconTile(
                                size = 66.dp,
                                cornerRadius = 20.dp,
                                background = sideTileBg,
                                borderColor = sheetBorder,
                                glowColor = ambientGlow,
                                elevated = false
                            ) {
                                DriveMulticolorEmblem(modifier = Modifier.size(36.dp))
                            }

                            HeroIconTile(
                                size = 86.dp,
                                cornerRadius = 24.dp,
                                background = centerTileBg,
                                borderColor = ambientGlow.copy(alpha = if (isDark) 0.28f else 0.35f),
                                glowColor = ambientGlow,
                                elevated = true,
                                modifier = Modifier.offset(y = (-6).dp)
                            ) {
                                GmailMulticolorEmblem(modifier = Modifier.size(50.dp))
                            }

                            HeroIconTile(
                                size = 66.dp,
                                cornerRadius = 20.dp,
                                background = sideTileBg,
                                borderColor = sheetBorder,
                                glowColor = ambientGlow,
                                elevated = false
                            ) {
                                DocsMulticolorEmblem(modifier = Modifier.size(36.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.connectors_sheet_title),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            textAlign = TextAlign.Center
                        ),
                        color = titleInk,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = stringResource(R.string.connectors_sheet_subtitle),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = uiFont,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center
                        ),
                        color = bodyInk,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // Clean grouped card with one-click Connect & Disconnect rows
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardBg)
                            .border(0.8.dp, sheetBorder, RoundedCornerShape(22.dp))
                    ) {
                        items.forEachIndexed { index, connector ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = rowDivider,
                                    thickness = 0.75.dp,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            val isAuthorized = when (connector) {
                                WorkspaceConnector.DRIVE -> isGoogleWorkspaceAuthorized
                                WorkspaceConnector.GMAIL,
                                WorkspaceConnector.DOCS,
                                WorkspaceConnector.SHEETS -> isGoogleTaskAuthorized
                                else -> connector.id in activeConnectorIds
                            }
                            val isActiveInChat = connector.id in activeConnectorIds
                            OneClickConnectorRow(
                                connector = connector,
                                isAuthorized = isAuthorized,
                                isActiveInChat = isActiveInChat,
                                fontFamily = uiFont,
                                onConnect = { onConnectOneClick(connector) },
                                onDisconnect = { onDisconnectOneClick(connector) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Primary theme-matched pill CTA to browse/add all connectors & custom MCP
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(colors.sendEnabledBg)
                            .clickable(role = Role.Button) {
                                onDismiss()
                                onAddConnectors()
                            }
                            .testTag("connectors_sheet_add_more_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = colors.sendEnabledInk,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.connectors_add_more_cta),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.5.sp
                                ),
                                color = colors.sendEnabledInk
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroIconTile(
    size: Dp,
    cornerRadius: Dp,
    background: Color,
    borderColor: Color,
    glowColor: Color,
    elevated: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .then(
                if (elevated) {
                    Modifier.shadow(
                        elevation = 16.dp,
                        shape = shape,
                        ambientColor = glowColor.copy(alpha = 0.35f),
                        spotColor = glowColor.copy(alpha = 0.35f)
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(background)
            .border(0.9.dp, borderColor, shape),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun OneClickConnectorRow(
    connector: WorkspaceConnector,
    isAuthorized: Boolean,
    isActiveInChat: Boolean,
    fontFamily: FontFamily,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit
) {
    val colors = DuneTheme.colors
    val isDark = colors.isDark
    val isConnected = isActiveInChat
    val labelRes = when (connector) {
        WorkspaceConnector.GMAIL -> R.string.connector_gmail_name
        WorkspaceConnector.DRIVE -> R.string.connector_drive_name
        WorkspaceConnector.DOCS -> R.string.connector_docs_name
        WorkspaceConnector.SHEETS -> R.string.connectors_sheets_name
        else -> R.string.connectors_title
    }
    val actionLabel = if (isConnected) {
        stringResource(R.string.connectors_action_disconnect)
    } else if (isAuthorized) {
        stringResource(R.string.connectors_action_connect)
    } else {
        stringResource(R.string.connectors_action_connect)
    }
    val rowClick = if (isConnected) onDisconnect else onConnect

    val pillBg by animateColorAsState(
        targetValue = if (isConnected) {
            colors.danger.copy(alpha = if (isDark) 0.16f else 0.11f)
        } else {
            colors.accentSand.copy(alpha = if (isDark) 0.22f else 0.28f)
        },
        animationSpec = tween(180),
        label = "connector_pill_bg"
    )
    val pillInk by animateColorAsState(
        targetValue = if (isConnected) {
            colors.danger
        } else {
            if (isDark) colors.accentSand else colors.accentSandOn
        },
        animationSpec = tween(180),
        label = "connector_pill_ink"
    )
    val statusColor = if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .clickable(role = Role.Button, onClick = rowClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("sheet_connector_row_${connector.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier.size(32.dp),
            contentAlignment = Alignment.Center
        ) {
            when (connector) {
                WorkspaceConnector.GMAIL -> GmailMulticolorEmblem(modifier = Modifier.size(28.dp))
                WorkspaceConnector.DRIVE -> DriveMulticolorEmblem(modifier = Modifier.size(28.dp))
                WorkspaceConnector.DOCS -> DocsMulticolorEmblem(modifier = Modifier.size(28.dp))
                WorkspaceConnector.SHEETS -> Image(
                    painter = painterResource(R.drawable.ic_connector_sheets),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(28.dp)
                )
                else -> ConnectorCircleBadge(
                    connector = connector,
                    size = 28.dp,
                    ringColor = Color.Transparent,
                    ringWidth = 0.dp
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                ),
                color = colors.headingInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isConnected) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = stringResource(R.string.connectors_action_connected),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.5.sp
                        ),
                        color = statusColor,
                        maxLines = 1
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 36.dp)
                .clip(CircleShape)
                .background(pillBg)
                .border(
                    width = 0.75.dp,
                    color = if (isConnected) {
                        colors.danger.copy(alpha = if (isDark) 0.30f else 0.22f)
                    } else {
                        colors.accentSand.copy(alpha = if (isDark) 0.35f else 0.45f)
                    },
                    shape = CircleShape
                )
                .clickable(role = Role.Button, onClick = rowClick)
                .padding(horizontal = 14.dp, vertical = 7.dp)
                .testTag("sheet_connector_pill_${connector.id}"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp
                ),
                color = pillInk,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GmailMulticolorEmblem(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = (w * 0.165f).coerceAtLeast(3f)
        val topY = h * 0.24f
        val botY = h * 0.80f
        val leftX = w * 0.14f
        val rightX = w * 0.86f
        val midX = w * 0.50f
        val midY = h * 0.56f

        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(leftX, topY + stroke * 0.15f),
            end = Offset(leftX, botY),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFF34A853),
            start = Offset(rightX, topY + stroke * 0.15f),
            end = Offset(rightX, botY),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFFFBBC05),
            start = Offset(rightX, topY),
            end = Offset(w * 0.72f, h * 0.38f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        val mPath = Path().apply {
            moveTo(leftX, topY)
            lineTo(midX, midY)
            lineTo(w * 0.76f, h * 0.34f)
        }
        drawPath(
            path = mPath,
            color = Color(0xFFEA4335),
            style = Stroke(
                width = stroke,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        drawLine(
            color = Color(0xFFC5221F),
            start = Offset(leftX, topY),
            end = Offset(w * 0.24f, h * 0.33f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun DriveMulticolorEmblem(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val leftPath = Path().apply {
            moveTo(w * 0.34f, h * 0.10f)
            lineTo(w * 0.50f, h * 0.40f)
            lineTo(w * 0.20f, h * 0.88f)
            lineTo(w * 0.04f, h * 0.60f)
            close()
        }
        drawPath(leftPath, color = Color(0xFFFBBC04))

        val rightPath = Path().apply {
            moveTo(w * 0.34f, h * 0.10f)
            lineTo(w * 0.66f, h * 0.10f)
            lineTo(w * 0.96f, h * 0.60f)
            lineTo(w * 0.64f, h * 0.60f)
            close()
        }
        drawPath(rightPath, color = Color(0xFF34A853))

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

@Composable
private fun DocsMulticolorEmblem(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = Color(0xFF4285F4),
            topLeft = Offset(w * 0.15f, h * 0.07f),
            size = Size(w * 0.70f, h * 0.86f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        val lineStroke = (w * 0.085f).coerceAtLeast(1.8f)
        drawLine(
            color = Color.White,
            start = Offset(w * 0.30f, h * 0.34f),
            end = Offset(w * 0.70f, h * 0.34f),
            strokeWidth = lineStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White,
            start = Offset(w * 0.30f, h * 0.52f),
            end = Offset(w * 0.70f, h * 0.52f),
            strokeWidth = lineStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White,
            start = Offset(w * 0.30f, h * 0.70f),
            end = Offset(w * 0.56f, h * 0.70f),
            strokeWidth = lineStroke,
            cap = StrokeCap.Round
        )
    }
}
