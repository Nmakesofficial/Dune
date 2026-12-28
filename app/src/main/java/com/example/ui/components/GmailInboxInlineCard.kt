package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.EmailSummaryItem
import com.example.model.GmailInboxWidgetData
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.isDominantlyArabic

private val GmailUnreadBadgeRed = Color(0xFFC5221F)
private val LightHeaderTint = Color(0xFFF6F7FA)

/**
 * Compact inline Gmail Inbox widget rendered right inside the chat conversation
 * when Gmail is connected and the user asks about their emails — no separate screen needed.
 */
@Composable
fun GmailInboxInlineCard(
    data: GmailInboxWidgetData,
    onOpenGmail: (String) -> Unit,
    onDraftReply: (EmailSummaryItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val isAr = data.isArabic
    val uiFont = if (isAr) fonts.arabic else fonts.latin

    var expandedEmailId by remember { mutableStateOf<String?>(null) }
    var showAllEmails by remember { mutableStateOf(false) }

    val cardBg = if (colors.isDark) colors.surfaceHigh else Color.White
    val headerBg = if (colors.isDark) colors.inputBg else LightHeaderTint
    val borderCol = colors.inputBorder.copy(alpha = if (colors.isDark) 0.45f else 0.55f)
    val dividerCol = colors.inputBorder.copy(alpha = if (colors.isDark) 0.3f else 0.45f)

    val visibleEmails = remember(data.emails, showAllEmails) {
        if (showAllEmails || data.emails.size <= 3) data.emails else data.emails.take(2)
    }
    val hasMore = data.emails.size > 3

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, borderCol, RoundedCornerShape(22.dp))
            .testTag("gmail_inbox_inline_card"),
        shape = RoundedCornerShape(22.dp),
        color = cardBg,
        shadowElevation = if (colors.isDark) 0.dp else 1.5.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header band: [M] Inbox        [99+]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .clickable(role = Role.Button) {
                        onOpenGmail("https://mail.google.com/mail/u/0/#inbox")
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_connector_gmail),
                        contentDescription = "Gmail",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isAr) "البريد الوارد" else "Inbox",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp
                        ),
                        color = colors.headingInk.copy(alpha = 0.8f)
                    )
                }

                if (data.unreadCount > 0) {
                    val badgeLabel = if (data.unreadCount > 99) "99+" else data.unreadCount.toString()
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(GmailUnreadBadgeRed)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.latin,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            ),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }

            if (data.emails.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = if (isAr) "لا توجد رسائل مطابقة حالياً." else "No matching messages right now.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            fontSize = 13.5.sp
                        ),
                        color = colors.muted
                    )
                }
            } else {
                visibleEmails.forEachIndexed { idx, email ->
                    if (idx > 0) {
                        HorizontalDivider(color = dividerCol, thickness = 0.75.dp)
                    }
                    val isExpanded = expandedEmailId == email.id
                    val senderName = remember(email.from) { formatSenderName(email.from) }
                    val isRowArabic = remember(email.subject, email.snippet) {
                        isDominantlyArabic(email.subject) || isDominantlyArabic(email.snippet)
                    }
                    val rowFont = if (isRowArabic) fonts.arabic else fonts.latin

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) {
                                expandedEmailId = if (isExpanded) null else email.id
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("gmail_inline_row_${email.id}"),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = senderName,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = rowFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                textDirection = TextDirection.Content
                            ),
                            color = colors.headingInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = email.subject,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = rowFont,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.5.sp,
                                textDirection = TextDirection.Content
                            ),
                            color = colors.headingInk.copy(alpha = 0.9f),
                            maxLines = if (isExpanded) 3 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (email.snippet.isNotBlank()) {
                            Text(
                                text = email.snippet,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = rowFont,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    textDirection = TextDirection.Content
                                ),
                                color = colors.muted,
                                maxLines = if (isExpanded) 6 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = fadeIn(tween(140)) + expandVertically(),
                            exit = fadeOut(tween(110)) + shrinkVertically()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (email.dateLabel.isNotBlank()) {
                                    Text(
                                        text = "${email.from} · ${email.dateLabel}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fonts.latin,
                                            fontSize = 11.sp
                                        ),
                                        color = colors.muted.copy(alpha = 0.78f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .background(colors.inputBg)
                                            .clickable(role = Role.Button) { onDraftReply(email) }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (isAr) "مسودة رد" else "Draft reply",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = uiFont,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 11.5.sp
                                            ),
                                            color = colors.headingInk
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .border(0.8.dp, borderCol, CircleShape)
                                            .clickable(role = Role.Button) {
                                                val thread = email.threadId.ifBlank { email.id }
                                                onOpenGmail("https://mail.google.com/mail/u/0/#inbox/$thread")
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (isAr) "فتح في Gmail" else "Open in Gmail",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = uiFont,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 11.5.sp
                                            ),
                                            color = colors.muted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (hasMore) {
                    HorizontalDivider(color = dividerCol, thickness = 0.75.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable(role = Role.Button) { showAllEmails = !showAllEmails }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (showAllEmails) {
                                if (isAr) "عرض أقل" else "Show less"
                            } else {
                                if (isAr) "عرض ${data.emails.size - 2} رسائل إضافية" else "Show ${data.emails.size - 2} more"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp
                            ),
                            color = colors.muted
                        )
                    }
                }
            }
        }
    }
}

private fun formatSenderName(rawFrom: String): String {
    val trimmed = rawFrom.trim().removeSurrounding("\"")
    val angleIdx = trimmed.indexOf('<')
    if (angleIdx > 0) {
        val display = trimmed.substring(0, angleIdx).trim().removeSurrounding("\"")
        if (display.isNotBlank()) return display
    }
    return trimmed.substringBefore('@').ifBlank { trimmed }
}
