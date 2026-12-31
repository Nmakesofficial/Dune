package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.ConnectorId
import com.example.data.ConnectorPermissionDecision
import com.example.data.ConnectorPermissionScope
import com.example.data.PendingPermissionRequestUi
import com.example.model.WorkspaceConnector
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.InterFontFamily

/** Maps a [ConnectorId] to the matching [WorkspaceConnector] logo badge when available. */
fun workspaceConnectorFor(connectorId: ConnectorId): WorkspaceConnector? = when (connectorId) {
    ConnectorId.GITHUB -> WorkspaceConnector.GITHUB
    ConnectorId.GMAIL -> WorkspaceConnector.GMAIL
    ConnectorId.MAPS -> WorkspaceConnector.MAPS
    ConnectorId.GOOGLE_DOCS -> WorkspaceConnector.DOCS
    ConnectorId.GOOGLE_SHEETS -> WorkspaceConnector.SHEETS
    ConnectorId.GOOGLE_DRIVE -> WorkspaceConnector.DRIVE
    ConnectorId.FIREBASE -> WorkspaceConnector.FIREBASE
    ConnectorId.COLAB_MCP -> WorkspaceConnector.COLAB_MCP
    ConnectorId.WEBSITE_MCP -> WorkspaceConnector.WEBSITE_MCP
    ConnectorId.CUSTOM_CONNECTORS -> null
}

/**
 * Unified Material 3 permission bottom sheet for device location and all connector
 * read/write/delete actions with `Allow once`, `Always allow`, and `Don't allow`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectorPermissionBottomSheet(
    request: PendingPermissionRequestUi,
    isArabic: Boolean,
    onDecision: (ConnectorPermissionDecision) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val fontFamily = if (isArabic) CairoFontFamily else InterFontFamily
    val layoutDir = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    val colorScheme = MaterialTheme.colorScheme
    val badgeConnector = workspaceConnectorFor(request.connector)
    val scopeIcon = when (request.scope) {
        ConnectorPermissionScope.LOCATION -> Icons.Rounded.LocationOn
        ConnectorPermissionScope.READ -> Icons.Rounded.Visibility
        ConnectorPermissionScope.WRITE -> Icons.Rounded.Edit
        ConnectorPermissionScope.DELETE -> Icons.Rounded.DeleteOutline
    }
    val scopeTint = when (request.scope) {
        ConnectorPermissionScope.LOCATION -> Color(0xFF0F9D58)
        ConnectorPermissionScope.READ -> colorScheme.primary
        ConnectorPermissionScope.WRITE -> colorScheme.tertiary
        ConnectorPermissionScope.DELETE -> colorScheme.error
    }

    ModalBottomSheet(
        onDismissRequest = { onDecision(ConnectorPermissionDecision.DENY) },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (badgeConnector != null) {
                        ConnectorCircleBadge(
                            connector = badgeConnector,
                            size = 48.dp,
                            ringColor = colorScheme.outlineVariant,
                            ringWidth = 1.dp
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(colorScheme.primaryContainer)
                                .border(1.dp, colorScheme.outlineVariant, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = request.connector.displayName,
                                tint = colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = request.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = request.connector.displayName,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = scopeTint.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = scopeIcon,
                            contentDescription = null,
                            tint = scopeTint,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = request.capability.label(isArabic),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.Medium
                            ),
                            color = scopeTint
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = request.description,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = fontFamily),
                    color = colorScheme.onSurface
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = request.capability.accessSummary(isArabic),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
                    color = colorScheme.onSurfaceVariant
                )

                if (request.preview.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surfaceContainerHigh,
                        tonalElevation = 1.dp
                    ) {
                        Text(
                            text = request.preview,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 8,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isArabic) {
                            if (request.allowAlwaysOption) {
                                "السماح هذه المرة مؤقت؛ السماح دائماً يخص هذه الصلاحية فقط ولا يغني عن إذن النظام أو OAuth. يمكنك الإلغاء في أي وقت من الروابط."
                            } else {
                                "إجراءات الحذف تتطلب موافقتك في كل مرة لحماية بياناتك."
                            }
                        } else {
                            if (request.allowAlwaysOption) {
                                "Allow once is temporary; Always allow saves this capability only (OAuth & Android permissions still apply). Revoke anytime in Connectors."
                            } else {
                                "Delete actions always ask for approval to protect your data."
                            }
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
                        color = colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(20.dp))

                Button(
                    onClick = { onDecision(ConnectorPermissionDecision.ALLOW_ONCE) },
                    shape = RoundedCornerShape(999.dp),
                    colors = if (request.isDestructive) {
                        ButtonDefaults.buttonColors(
                            containerColor = colorScheme.error,
                            contentColor = colorScheme.onError
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("permission_allow_once_button")
                ) {
                    Text(
                        text = if (isArabic) {
                            if (request.isDestructive) "السماح بالحذف هذه المرة" else "السماح هذه المرة"
                        } else {
                            if (request.isDestructive) "Allow delete once" else "Allow once"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                if (request.allowAlwaysOption) {
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = { onDecision(ConnectorPermissionDecision.ALWAYS_ALLOW) },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("permission_always_allow_button")
                    ) {
                        Text(
                            text = if (isArabic) "السماح دائماً" else "Always allow",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onDecision(ConnectorPermissionDecision.DENY) },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("permission_deny_button")
                ) {
                    Text(
                        text = if (isArabic) "عدم السماح" else "Don't allow",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily),
                        color = colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(1.dp))
            }
        }
    }
}
