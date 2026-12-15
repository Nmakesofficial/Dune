package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ChatSession
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.isDominantlyArabic
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen minimalist navigation menu (`fillMaxSize()`):
 * - Header (single line): Large clear SVG camel logo (no brand text!) + Search button on start;
 *   New chat + Close buttons on opposite side.
 * - Body: Clean, spacious conversation list with large, formatted typography.
 * - Footer: 3 buttons — Settings, Account, Artifacts.
 */
@Composable
fun DuneDrawerContent(
    sessions: List<ChatSession>,
    activeSessionId: String?,
    isGhostMode: Boolean,
    searchQuery: String,
    onSearchQueryChanged: (String) -> Unit,
    onCloseClick: () -> Unit,
    onNewChatClick: () -> Unit,
    onSelectSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onOpenSettingsClick: () -> Unit,
    onOpenAccountClick: () -> Unit,
    onOpenArtifactsClick: () -> Unit,
    onTransferSession: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val isRtlUi = LocalLayoutDirection.current == LayoutDirection.Rtl
    val uiFont = if (isRtlUi) fonts.arabic else fonts.latin
    var isSearchVisible by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearchVisible) {
        if (isSearchVisible) {
            searchFocusRequester.requestFocus()
        }
    }

    val filteredSessions = remember(sessions, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            sessions
        } else {
            sessions.filter { session ->
                session.title.contains(q, ignoreCase = true) ||
                    session.messages.any { it.text.contains(q, ignoreCase = true) }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .testTag("fullscreen_menu_drawer")
        ) {
            // HEADER: [Large SVG Camel Logo + Search] <------> [New Chat + Close]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_camel_logo),
                        contentDescription = stringResource(R.string.cd_brand_logo),
                        colorFilter = ColorFilter.tint(colors.primaryInk),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(width = 62.dp, height = 46.dp)
                            .testTag("drawer_camel_logo")
                    )

                    val searchCd = stringResource(R.string.cd_search_chats)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(if (isSearchVisible) colors.inputBg else Color.Transparent)
                            .clickable(role = Role.Button) {
                                isSearchVisible = !isSearchVisible
                                if (!isSearchVisible && searchQuery.isNotEmpty()) {
                                    onSearchQueryChanged("")
                                }
                            }
                            .semantics { contentDescription = searchCd }
                            .testTag("drawer_search_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        ThinSearchIcon(
                            tint = colors.primaryInk,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val newChatCd = stringResource(R.string.cd_new_chat)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onNewChatClick)
                            .semantics { contentDescription = newChatCd }
                            .testTag("drawer_new_chat_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        ThinNewChatIcon(
                            tint = colors.primaryInk,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    val closeCd = stringResource(R.string.cd_close_menu)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onCloseClick)
                            .semantics { contentDescription = closeCd }
                            .testTag("drawer_close_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        ThinCloseIcon(
                            tint = colors.primaryInk,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            // Inline expandable borderless search bar
            AnimatedVisibility(
                visible = isSearchVisible,
                enter = fadeIn(tween(180)) + expandVertically(),
                exit = fadeOut(tween(130)) + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 6.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.inputBg)
                        .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ThinSearchIcon(
                        tint = colors.muted,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_chats_hint),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = uiFont,
                                    fontSize = 15.5.sp,
                                    textDirection = TextDirection.Content
                                ),
                                color = colors.placeholder,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChanged,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = if (isDominantlyArabic(searchQuery)) fonts.arabic else uiFont,
                                fontSize = 15.5.sp,
                                color = colors.primaryInk,
                                textDirection = TextDirection.Content
                            ),
                            cursorBrush = SolidColor(colors.primaryInk),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                                .testTag("drawer_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        val clearCd = stringResource(R.string.cd_clear_search)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { onSearchQueryChanged("") }
                                .semantics { contentDescription = clearCd },
                            contentAlignment = Alignment.Center
                        ) {
                            ThinCloseIcon(
                                tint = colors.muted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // MIDDLE: Clean, large, formatted conversation list
            if (filteredSessions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(
                            if (searchQuery.isNotBlank()) R.string.search_no_results
                            else R.string.recent_chats_empty
                        ),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = uiFont,
                            fontSize = 17.sp,
                            lineHeight = 26.sp,
                            textDirection = TextDirection.Content
                        ),
                        color = colors.muted.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filteredSessions, key = { it.id }) { session ->
                        val isSelected = !isGhostMode && session.id == activeSessionId
                        DrawerConversationRow(
                            session = session,
                            isSelected = isSelected,
                            onSelect = { onSelectSession(session.id) },
                            onTransfer = { onTransferSession(session.id) },
                            onDelete = { onDeleteSession(session.id) }
                        )
                    }
                }
            }

            HorizontalDivider(
                color = colors.inputBorder.copy(alpha = if (colors.isDark) 0.35f else 0.5f),
                modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)
            )

            // FOOTER: Settings | Account | Artifacts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DrawerFooterButton(
                    label = stringResource(R.string.nav_settings),
                    fontFamily = uiFont,
                    onClick = onOpenSettingsClick,
                    tag = "drawer_settings_button",
                    modifier = Modifier.weight(1f)
                ) { tint ->
                    ThinSettingsIcon(tint = tint, modifier = Modifier.size(20.dp))
                }

                DrawerFooterButton(
                    label = stringResource(R.string.nav_account),
                    fontFamily = uiFont,
                    onClick = onOpenAccountClick,
                    tag = "drawer_account_button",
                    modifier = Modifier.weight(1f)
                ) { tint ->
                    ThinAccountIcon(tint = tint, modifier = Modifier.size(20.dp))
                }

                DrawerFooterButton(
                    label = stringResource(R.string.nav_artifacts),
                    fontFamily = uiFont,
                    onClick = onOpenArtifactsClick,
                    tag = "drawer_artifacts_button",
                    modifier = Modifier.weight(1f)
                ) { tint ->
                    ThinArtifactsIcon(tint = tint, modifier = Modifier.size(26.dp))
                }
            }
        }
    }
}

@Composable
private fun DrawerConversationRow(
    session: ChatSession,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onTransfer: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val isRtlUi = LocalLayoutDirection.current == LayoutDirection.Rtl
    val isArabicTitle = remember(session.title) { isDominantlyArabic(session.title) }
    val timeLabel = remember(session.updatedAtMillis) {
        SimpleDateFormat("HH:mm", Locale.US).format(Date(session.updatedAtMillis))
    }

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isSelected) colors.inputBg else Color.Transparent)
            .clickable(role = Role.Button, onClick = onSelect)
            .padding(start = 12.dp, end = 2.dp, top = 12.dp, bottom = 12.dp)
            .testTag("session_item_${session.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = session.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = if (isArabicTitle) fonts.arabic else fonts.latin,
                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    fontSize = 20.sp,
                    lineHeight = 27.sp,
                    letterSpacing = (-0.25).sp,
                    textDirection = TextDirection.Content
                ),
                color = if (isSelected) colors.primaryInk else colors.bodyInk.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = fonts.latin,
                    fontSize = 12.sp
                ),
                color = colors.muted.copy(alpha = 0.68f)
            )
        }

        val transferCd = if (isRtlUi) "دمج أو نقل المحادثة" else "Merge or hand off chat"
        Box(
            modifier = Modifier
                .size(48.dp)
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onTransfer)
                .semantics { contentDescription = transferCd }
                .testTag("session_transfer_${session.id}"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.MergeType,
                contentDescription = null,
                tint = colors.muted.copy(alpha = 0.72f),
                modifier = Modifier.size(17.dp)
            )
        }

        val deleteCd = stringResource(R.string.cd_delete_chat)
        Box(
            modifier = Modifier
                .size(48.dp)
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onDelete)
                .semantics { contentDescription = deleteCd },
            contentAlignment = Alignment.Center
        ) {
            ThinDeleteIcon(
                tint = colors.muted.copy(alpha = 0.7f),
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun DrawerFooterButton(
    label: String,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    icon: @Composable (Color) -> Unit
) {
    val colors = DuneTheme.colors
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier.height(26.dp),
            contentAlignment = Alignment.Center
        ) {
            icon(colors.iconTint)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 12.5.sp
            ),
            color = colors.bodyInk.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
