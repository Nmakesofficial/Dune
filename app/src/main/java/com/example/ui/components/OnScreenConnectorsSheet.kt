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

private val VioletGlow = Color(0xFF7B57E5)
private val GradientStart = Color(0xFFB178FF)
private val GradientEnd = Color(0xFF765CF8)
private val ConnectedEmerald = Color(0xFF22C55E)

/**
 * Sleek bottom-sheet overlay for connecting apps with one-click Google OAuth right inside chat.
 * Features a floating trio of app tiles over a subtle ambient glow, a concise headline,
 * clean grouped one-tap Connect rows, and a prominent "+ Add connectors" CTA to open the full hub.
 */
@Composable
fun OnScreenConnectorsSheet(
    activeConnectorIds: Set<String>,
    isGoogleWorkspaceAuthorized: Boolean,
    isGoogleTaskAuthorized: Boolean,
    onConnectOneClick: (WorkspaceConnector) -> Unit,
    onAddConnectors: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val isDark = colors.isDark
    val isRtl = LocalAppLanguage.current.isRtl
    val appDir = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val uiFont = if (isRtl) CairoFontFamily else InterFontFamily

    val sheetBg = if (isDark) Color(0xFF121118) else Color(0xFFFCFBFF)
    val sheetBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF1A1633).copy(alpha = 0.08f)
    val cardBg = if (isDark) Color(0xFF191820) else Color(0xFFF3F2F8)
    val rowDivider = if (isDark) Color.White.copy(alpha = 0.07f) else Color(0xFF1A1633).copy(alpha = 0.07f)
    val tileDarkBg = if (isDark) Color(0xFF25242D) else Color(0xFFEEEBF6)
    val closeBg = if (isDark) Color(0xFF26252E) else Color(0xFFEDEBF4)
    val titleInk = if (isDark) Color(0xFFF7F6FB) else Color(0xFF141222)
    val bodyInk = if (isDark) Color(0xFF9F9CB0) else Color(0xFF625E78)
    val handleColor = if (isDark) Color.White.copy(alpha = 0.24f) else Color(0xFF1A1633).copy(alpha = 0.18f)

    val sheetShape = RoundedCornerShape(32.dp)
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
                .background(Color.Black.copy(alpha = if (isDark) 0.56f else 0.34f))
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
                    .clip(sheetShape)
                    .background(
                        Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(
                                    Color(0xFF191426),
                                    sheetBg,
                                    Color(0xFF110F17)
                                )
                            } else {
                                listOf(
                                    Color(0xFFF5F1FF),
                                    sheetBg,
                                    Color(0xFFF8F7FC)
                                )
                            }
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
                // Soft ambient radial glow & delicate orbital arc behind the floating icon trio
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                ) {
                    val centerX = size.width / 2f
                    val glowCenter = Offset(centerX, 118.dp.toPx())
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                VioletGlow.copy(alpha = if (isDark) 0.30f else 0.16f),
                                VioletGlow.copy(alpha = if (isDark) 0.08f else 0.04f),
                                Color.Transparent
                            ),
                            center = glowCenter,
                            radius = 165.dp.toPx()
                        ),
                        radius = 165.dp.toPx(),
                        center = glowCenter
                    )
                    drawArc(
                        color = (if (isDark) Color.White else VioletGlow).copy(alpha = if (isDark) 0.09f else 0.14f),
                        startAngle = 205f,
                        sweepAngle = 130f,
                        useCenter = false,
                        topLeft = Offset(centerX - 115.dp.toPx(), 42.dp.toPx()),
                        size = Size(230.dp.toPx(), 155.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(top = 10.dp, bottom = 22.dp),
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
                            .height(106.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HeroIconTile(
                                size = 68.dp,
                                cornerRadius = 20.dp,
                                background = tileDarkBg,
                                borderColor = sheetBorder,
                                elevated = false
                            ) {
                                DriveMulticolorEmblem(modifier = Modifier.size(38.dp))
                            }

                            HeroIconTile(
                                size = 90.dp,
                                cornerRadius = 25.dp,
                                background = Color.White,
                                borderColor = if (isDark) Color.White.copy(alpha = 0.2f) else Color(0xFFE7E3F5),
                                elevated = true,
                                modifier = Modifier.offset(y = (-6).dp)
                            ) {
                                GmailMulticolorEmblem(modifier = Modifier.size(54.dp))
                            }

                            HeroIconTile(
                                size = 68.dp,
                                cornerRadius = 20.dp,
                                background = tileDarkBg,
                                borderColor = sheetBorder,
                                elevated = false
                            ) {
                                DocsMulticolorEmblem(modifier = Modifier.size(38.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = stringResource(R.string.connectors_sheet_title),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 25.sp,
                            lineHeight = 31.sp,
                            textAlign = TextAlign.Center
                        ),
                        color = titleInk,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = stringResource(R.string.connectors_sheet_subtitle),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = uiFont,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            textAlign = TextAlign.Center
                        ),
                        color = bodyInk,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    // Clean grouped card with one-click OAuth rows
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
                                isDark = isDark,
                                titleInk = titleInk,
                                fontFamily = uiFont,
                                onClick = { onConnectOneClick(connector) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Prominent gradient pill CTA to browse/add all connectors & custom MCP
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .minimumInteractiveComponentSize()
                            .shadow(
                                elevation = if (isDark) 12.dp else 6.dp,
                                shape = CircleShape,
                                ambientColor = GradientEnd.copy(alpha = 0.4f),
                                spotColor = GradientEnd.copy(alpha = 0.4f)
                            )
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(GradientStart, GradientEnd)
                                )
                            )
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
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.connectors_add_more_cta),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                ),
                                color = Color.White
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
                        elevation = 18.dp,
                        shape = shape,
                        ambientColor = VioletGlow.copy(alpha = 0.45f),
                        spotColor = VioletGlow.copy(alpha = 0.45f)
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
    isDark: Boolean,
    titleInk: Color,
    fontFamily: FontFamily,
    onClick: () -> Unit
) {
    val isFullyConnected = isAuthorized && isActiveInChat
    val labelRes = when (connector) {
        WorkspaceConnector.GMAIL -> R.string.connector_gmail_name
        WorkspaceConnector.DRIVE -> R.string.connector_drive_name
        WorkspaceConnector.DOCS -> R.string.connector_docs_name
        WorkspaceConnector.SHEETS -> R.string.connectors_sheets_name
        else -> R.string.connectors_title
    }
    val actionLabel = when {
        isFullyConnected -> stringResource(R.string.connectors_action_connected)
        isAuthorized -> stringResource(R.string.connectors_action_enable)
        else -> stringResource(R.string.connectors_action_connect)
    }

    val pillBg by animateColorAsState(
        targetValue = when {
            isFullyConnected -> ConnectedEmerald.copy(alpha = if (isDark) 0.18f else 0.14f)
            isAuthorized -> if (isDark) Color(0xFF2B2A35) else Color(0xFFE7E5F0)
            else -> if (isDark) Color(0xFF2F2848) else Color(0xFFEBE5FF)
        },
        animationSpec = tween(180),
        label = "connector_pill_bg"
    )
    val pillInk by animateColorAsState(
        targetValue = when {
            isFullyConnected -> if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
            isAuthorized -> if (isDark) Color(0xFFDCD8EE) else Color(0xFF3E3858)
            else -> if (isDark) Color(0xFFE7DFFF) else Color(0xFF5436C6)
        },
        animationSpec = tween(180),
        label = "connector_pill_ink"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .clickable(role = Role.Button, onClick = onClick)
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
                else -> ConnectorCircleBadge(connector = connector, size = 28.dp, ringColor = Color.Transparent, ringWidth = 0.dp)
            }
        }

        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.5.sp
            ),
            color = titleInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 34.dp)
                .clip(CircleShape)
                .background(pillBg)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 15.dp, vertical = 7.dp)
                .testTag("sheet_connector_pill_${connector.id}"),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isFullyConnected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = pillInk,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    ),
                    color = pillInk,
                    maxLines = 1
                )
            }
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

        // Left vertical blue bar
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(leftX, topY + stroke * 0.15f),
            end = Offset(leftX, botY),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Right vertical green bar
        drawLine(
            color = Color(0xFF34A853),
            start = Offset(rightX, topY + stroke * 0.15f),
            end = Offset(rightX, botY),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Top-right yellow accent diagonal
        drawLine(
            color = Color(0xFFFBBC05),
            start = Offset(rightX, topY),
            end = Offset(w * 0.72f, h * 0.38f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Classic red M chevron across the top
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
        // Small deep-red corner cap on top-left for authentic ribbon look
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
