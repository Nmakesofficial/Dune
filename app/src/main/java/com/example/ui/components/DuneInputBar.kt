package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material3.Icon
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AttachedUserFile
import com.example.model.ReplyMode
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.isDominantlyArabic

/**
 * Borderless, progressive-disclosure chat composer:
 * - Dark mode fill `#2A2A29`, Light mode soft warm stone `#EFEDE7` — zero border, zero divider line.
 * - Collapsed (idle & empty): minimal single-row pill (mode-aware placeholder + delicate outline mic,
 *   plus a tiny removable badge whenever a mode like Science, Paper, Agent, or Create image is active).
 * - Expanded (focused, typing, attaching, or dictating): reveals paperclip attach, the **More**
 *   composer controls button (`•••` opening [ComposerControlsPopup] with Add photos & files,
 *   Agent mode, Use connectors, Deep research, Create image, and More >), toggleable `Thinking`
 *   pill, and crisp arrow Send button.
 *
 * Keyboard Return/Enter ALWAYS inserts a newline (`ImeAction.Default`, `singleLine = false`);
 * ONLY tapping the arrow Send button submits the message.
 */
@Composable
fun DuneInputBar(
    inputText: String,
    pendingImageUris: List<String>,
    pendingFiles: List<AttachedUserFile>,
    isThinkingEnabled: Boolean,
    isAgentModeEnabled: Boolean,
    isCreateImageMode: Boolean,
    replyMode: ReplyMode,
    activeConnectorIds: Set<String>,
    isGoogleWorkspaceAuthorized: Boolean = false,
    onConnectGoogleWorkspace: () -> Unit = {},
    isDictating: Boolean,
    canSend: Boolean,
    isGenerating: Boolean,
    hasContentBehind: Boolean = false,
    onInputChanged: (String) -> Unit,
    onReplyModeChanged: (ReplyMode) -> Unit,
    onToggleAgentMode: () -> Unit,
    onToggleDeepResearch: () -> Unit,
    onToggleCreateImage: () -> Unit,
    onToggleConnector: (String) -> Unit,
    onToggleAllConnectors: () -> Unit,
    onOpenOfficeStudio: () -> Unit = {},
    onOpenVoiceMode: () -> Unit,
    onMicClick: () -> Unit,
    onCancelDictation: () -> Unit,
    onAttachClick: () -> Unit,
    onQuickSettingsClick: () -> Unit,
    onToggleThinking: () -> Unit,
    onSendClick: () -> Unit,
    onStopGenerating: () -> Unit = {},
    onRemovePendingImage: (String) -> Unit,
    onRemovePendingFile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val isRtlUi = LocalLayoutDirection.current == LayoutDirection.Rtl
    var isFocused by remember { mutableStateOf(false) }
    var isMoreMenuOpen by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val textScrollState = rememberScrollState()

    val isExpanded = isFocused ||
        isMoreMenuOpen ||
        inputText.isNotEmpty() ||
        pendingImageUris.isNotEmpty() ||
        pendingFiles.isNotEmpty() ||
        isDictating

    val isArabicInput = remember(inputText, isRtlUi) {
        if (inputText.isEmpty()) isRtlUi else isDominantlyArabic(inputText)
    }
    val inputFontFamily = if (isArabicInput) fonts.arabic else fonts.latin
    val uiFontFamily = if (isRtlUi) fonts.arabic else fonts.latin

    val placeholderRes = when {
        isCreateImageMode -> R.string.placeholder_image_mode
        isAgentModeEnabled -> R.string.placeholder_agent_mode
        replyMode == ReplyMode.SCIENCE -> R.string.placeholder_science
        replyMode == ReplyMode.PAPER -> R.string.placeholder_paper
        else -> R.string.input_placeholder
    }

    val boxShape = RoundedCornerShape(28.dp)
    val verticalTopPad by animateDpAsState(
        targetValue = if (isExpanded) 11.dp else 4.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "top_pad"
    )
    val verticalBottomPad by animateDpAsState(
        targetValue = if (isExpanded) 8.dp else 4.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "bottom_pad"
    )

    val hasActiveTool = isAgentModeEnabled ||
        isCreateImageMode ||
        replyMode != ReplyMode.CHAT ||
        activeConnectorIds.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = isDictating,
            enter = fadeIn(tween(180)) + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(150)) + shrinkVertically(shrinkTowards = Alignment.Bottom)
        ) {
            ListeningIndicatorStrip(onCancel = onCancelDictation)
        }

        val hasPendingStrip = pendingImageUris.isNotEmpty() || pendingFiles.isNotEmpty()
        AnimatedVisibility(
            visible = hasPendingStrip,
            enter = fadeIn(tween(180)) + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(150)) + shrinkVertically(shrinkTowards = Alignment.Bottom)
        ) {
            if (hasPendingStrip) {
                PendingAttachmentsStrip(
                    imageUris = pendingImageUris,
                    files = pendingFiles,
                    onRemoveImage = onRemovePendingImage,
                    onRemoveFile = onRemovePendingFile
                )
            }
        }

        // Smoked translucent floating composer pill — reveals conversation softly underneath when scrolling
        val composerAlpha by animateFloatAsState(
            targetValue = when {
                hasContentBehind && isFocused -> if (colors.isDark) 0.78f else 0.84f
                hasContentBehind -> if (colors.isDark) 0.66f else 0.74f
                else -> if (colors.isDark) 0.92f else 0.94f
            },
            animationSpec = tween(220),
            label = "composer_smoke_alpha"
        )
        val rimAlpha by animateFloatAsState(
            targetValue = if (hasContentBehind) {
                if (colors.isDark) 0.36f else 0.44f
            } else {
                if (colors.isDark) 0.14f else 0.18f
            },
            animationSpec = tween(220),
            label = "composer_rim_alpha"
        )
        Column(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .fillMaxWidth()
                .clip(boxShape)
                .background(colors.inputBg.copy(alpha = composerAlpha))
                .border(0.65.dp, colors.inputBorder.copy(alpha = rimAlpha), boxShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = !isFocused
                ) {
                    focusRequester.requestFocus()
                }
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = 0.86f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
                .padding(
                    start = 18.dp,
                    end = 8.dp,
                    top = verticalTopPad,
                    bottom = verticalBottomPad
                )
                .testTag("composer_container")
        ) {
            // TOP ROW: textarea + compact active-mode badge (when collapsed & tool active) + outline mic
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = if (isExpanded) Alignment.Top else Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = if (isExpanded) 34.dp else 44.dp, max = 128.dp)
                        .verticalScroll(textScrollState)
                        .padding(
                            top = if (isExpanded) 8.dp else 0.dp,
                            bottom = if (isExpanded) 4.dp else 0.dp
                        ),
                    contentAlignment = if (isExpanded) Alignment.TopStart else Alignment.CenterStart
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = stringResource(placeholderRes),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = uiFontFamily,
                                fontSize = 16.sp,
                                lineHeight = 23.sp,
                                textDirection = TextDirection.Content
                            ),
                            color = colors.placeholder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Multi-line BasicTextField with ImeAction.Default:
                    // Phone keyboard Enter/Return ALWAYS creates a new line and NEVER sends.
                    BasicTextField(
                        value = inputText,
                        onValueChange = onInputChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onFocusChanged { focusState ->
                                isFocused = focusState.isFocused
                            }
                            .testTag("chat_input"),
                        singleLine = false,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = inputFontFamily,
                            fontSize = 16.sp,
                            lineHeight = 23.sp,
                            color = colors.primaryInk,
                            textDirection = TextDirection.Content
                        ),
                        cursorBrush = SolidColor(colors.primaryInk),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Default
                        ),
                        keyboardActions = KeyboardActions.Default
                    )
                }

                // Collapsed subtle badge so user sees when Science, Paper, Agent, or Create image is active
                if (!isExpanded && (replyMode != ReplyMode.CHAT || isAgentModeEnabled || isCreateImageMode)) {
                    val modeTint = if (colors.isDark) colors.accentSand else colors.heroLogo
                    val badgeLabel = when {
                        isAgentModeEnabled -> stringResource(R.string.composer_agent_mode)
                        isCreateImageMode -> stringResource(R.string.composer_create_image)
                        replyMode == ReplyMode.SCIENCE -> stringResource(R.string.mode_science)
                        replyMode == ReplyMode.OFFICE_STUDIO -> if (isRtlUi) "Office" else "Office"
                        else -> stringResource(R.string.mode_paper)
                    }
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(colors.accentSand.copy(alpha = if (colors.isDark) 0.16f else 0.22f))
                            .clickable(role = Role.Button) {
                                when {
                                    isAgentModeEnabled -> onToggleAgentMode()
                                    isCreateImageMode -> onToggleCreateImage()
                                    else -> onReplyModeChanged(ReplyMode.CHAT)
                                }
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        when {
                            isAgentModeEnabled -> ThinAgentModeIcon(tint = modeTint, modifier = Modifier.size(13.dp))
                            isCreateImageMode -> ThinCreateImageIcon(tint = modeTint, modifier = Modifier.size(13.dp))
                            replyMode == ReplyMode.SCIENCE -> ThinDeepResearchIcon(tint = modeTint, modifier = Modifier.size(13.dp))
                            replyMode == ReplyMode.OFFICE_STUDIO -> Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = modeTint,
                                modifier = Modifier.size(13.dp)
                            )
                            else -> ThinPaperIcon(tint = modeTint, modifier = Modifier.size(13.dp))
                        }
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = uiFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.5.sp
                            ),
                            color = modeTint,
                            maxLines = 1
                        )
                    }
                }

                val micCd = stringResource(
                    if (isDictating) R.string.cd_mic_stop else R.string.cd_mic_dictation
                )
                val micTint by animateColorAsState(
                    targetValue = if (isDictating) colors.accentWarm else colors.iconTint,
                    animationSpec = tween(180),
                    label = "mic_icon_tint"
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(
                            if (isDictating) colors.accentWarm.copy(alpha = 0.16f)
                            else Color.Transparent
                        )
                        .clickable(role = Role.Button, onClick = onMicClick)
                        .semantics { contentDescription = micCd }
                        .testTag("mic_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isDictating) {
                        ThinStopCircleIcon(
                            tint = micTint,
                            modifier = Modifier.size(21.dp)
                        )
                    } else {
                        OutlineMicIcon(
                            tint = micTint,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                if (!isExpanded && !isDictating) {
                    if (isGenerating) {
                        val stopCd = if (isRtlUi) "إيقاف الرد" else "Stop generating"
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onStopGenerating)
                                .semantics { contentDescription = stopCd }
                                .testTag("stop_generating_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(colors.sendEnabledBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(colors.sendEnabledInk)
                                )
                            }
                        }
                    } else {
                        val voiceChatCd = stringResource(R.string.open_voice_mode_title)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onOpenVoiceMode)
                                .semantics { contentDescription = voiceChatCd }
                                .testTag("voice_chat_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(colors.sendEnabledBg),
                                contentAlignment = Alignment.Center
                            ) {
                                VoiceWaveIcon(
                                    tint = colors.sendEnabledInk,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }

            // EXPANDED TIER: clean divider-free mode strip + bottom toolbar
            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn(tween(180)) + expandVertically(
                    animationSpec = spring(
                        dampingRatio = 0.88f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
                exit = fadeOut(tween(130)) + shrinkVertically(
                    animationSpec = tween(160)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Removable active tool chips shown ONLY when explicitly enabled from the More menu
                    val hasExplicitModeChip = isAgentModeEnabled ||
                        isCreateImageMode ||
                        replyMode != ReplyMode.CHAT
                    if (hasExplicitModeChip) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(end = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (replyMode == ReplyMode.SCIENCE) {
                                ComposerModePill(
                                    label = stringResource(R.string.composer_deep_research),
                                    selected = true,
                                    fontFamily = uiFontFamily,
                                    tag = "mode_pill_science",
                                    onClick = { onReplyModeChanged(ReplyMode.CHAT) },
                                    icon = { tint ->
                                        ThinDeepResearchIcon(tint = tint, modifier = Modifier.size(14.dp))
                                    }
                                )
                            }
                            if (replyMode == ReplyMode.PAPER) {
                                ComposerModePill(
                                    label = stringResource(R.string.mode_paper),
                                    selected = true,
                                    fontFamily = uiFontFamily,
                                    tag = "mode_pill_paper",
                                    onClick = { onReplyModeChanged(ReplyMode.CHAT) },
                                    icon = { tint ->
                                        ThinPaperIcon(tint = tint, modifier = Modifier.size(14.dp))
                                    }
                                )
                            }
                            if (isAgentModeEnabled) {
                                ComposerModePill(
                                    label = stringResource(R.string.composer_agent_mode),
                                    selected = true,
                                    fontFamily = uiFontFamily,
                                    tag = "mode_pill_agent",
                                    onClick = onToggleAgentMode,
                                    icon = { tint ->
                                        ThinAgentModeIcon(tint = tint, modifier = Modifier.size(14.dp))
                                    }
                                )
                            }
                            if (isCreateImageMode) {
                                ComposerModePill(
                                    label = stringResource(R.string.composer_create_image),
                                    selected = true,
                                    fontFamily = uiFontFamily,
                                    tag = "mode_pill_create_image",
                                    onClick = onToggleCreateImage,
                                    icon = { tint ->
                                        ThinCreateImageIcon(tint = tint, modifier = Modifier.size(14.dp))
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            val attachCd = stringResource(R.string.cd_attach_menu)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button, onClick = onAttachClick)
                                    .semantics { contentDescription = attachCd }
                                    .testTag("attach_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                PaperclipAttachIcon(
                                    tint = colors.iconTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // Composer controls -> now "More" (`•••`) button anchored to floating controls menu
                            val moreCd = stringResource(R.string.cd_composer_more)
                            val moreBg by animateColorAsState(
                                targetValue = if (isMoreMenuOpen) {
                                    colors.controlFill.copy(alpha = if (colors.isDark) 0.95f else 0.9f)
                                } else {
                                    Color.Transparent
                                },
                                animationSpec = tween(150),
                                label = "more_btn_bg"
                            )
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(moreBg)
                                        .clickable(role = Role.Button) {
                                            isMoreMenuOpen = !isMoreMenuOpen
                                        }
                                        .semantics { contentDescription = moreCd }
                                        .testTag("quick_settings_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ThinMoreDotsIcon(
                                        tint = if (isMoreMenuOpen || hasActiveTool) {
                                            if (colors.isDark) colors.primaryInk else colors.headingInk
                                        } else {
                                            colors.iconTint
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    // Subtle green indicator dot when any connector is connected
                                    if (activeConnectorIds.isNotEmpty() && !isMoreMenuOpen) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 7.dp, end = 6.dp)
                                                .size(6.5.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF22C55E))
                                        )
                                    }
                                }

                                if (isMoreMenuOpen) {
                                    ComposerControlsPopup(
                                        replyMode = replyMode,
                                        isAgentModeEnabled = isAgentModeEnabled,
                                        isCreateImageMode = isCreateImageMode,
                                        activeConnectorIds = activeConnectorIds,
                                        isGoogleWorkspaceAuthorized = isGoogleWorkspaceAuthorized,
                                        onConnectGoogleWorkspace = onConnectGoogleWorkspace,
                                        onDismiss = { isMoreMenuOpen = false },
                                        onAddPhotosAndFiles = onAttachClick,
                                        onToggleAgentMode = onToggleAgentMode,
                                        onToggleDeepResearch = onToggleDeepResearch,
                                        onToggleCreateImage = onToggleCreateImage,
                                        onToggleConnector = onToggleConnector,
                                        onToggleAllConnectors = onToggleAllConnectors,
                                        onTogglePaperMode = {
                                            onReplyModeChanged(
                                                if (replyMode == ReplyMode.PAPER) ReplyMode.CHAT else ReplyMode.PAPER
                                            )
                                        },
                                        onOpenOfficeStudio = onOpenOfficeStudio,
                                        onOpenVoiceMode = onOpenVoiceMode,
                                        onOpenAppSettings = onQuickSettingsClick
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Thinking toggle pill
                            val thinkingCd = stringResource(R.string.cd_toggle_thinking)
                            val thinkingBg by animateColorAsState(
                                targetValue = if (isThinkingEnabled) {
                                    colors.accentSand.copy(alpha = if (colors.isDark) 0.18f else 0.22f)
                                } else {
                                    colors.controlFill.copy(alpha = if (colors.isDark) 0.8f else 0.72f)
                                },
                                animationSpec = tween(180),
                                label = "thinking_bg"
                            )
                            val thinkingInk by animateColorAsState(
                                targetValue = if (isThinkingEnabled) {
                                    if (colors.isDark) colors.accentSand else colors.heroLogo
                                } else {
                                    colors.iconTint
                                },
                                animationSpec = tween(180),
                                label = "thinking_ink"
                            )
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(thinkingBg)
                                    .clickable(role = Role.Switch, onClick = onToggleThinking)
                                    .padding(horizontal = 13.dp, vertical = 8.dp)
                                    .semantics {
                                        contentDescription = thinkingCd
                                        selected = isThinkingEnabled
                                    }
                                    .testTag("thinking_toggle_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                ThinThinkingIcon(
                                    tint = thinkingInk,
                                    isActive = isThinkingEnabled,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = stringResource(R.string.thinking_label),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = uiFontFamily,
                                        fontWeight = if (isThinkingEnabled) FontWeight.Medium else FontWeight.Normal,
                                        fontSize = 13.5.sp
                                    ),
                                    color = thinkingInk,
                                    maxLines = 1
                                )
                            }

                            val showStopAction = isGenerating
                            val showVoiceAction = !canSend && !isGenerating
                            val sendEnabled = canSend && !isGenerating
                            val actionActive = showStopAction || sendEnabled || showVoiceAction
                            val sendBg by animateColorAsState(
                                targetValue = if (actionActive) colors.sendEnabledBg else colors.sendDisabledBg,
                                animationSpec = tween(160),
                                label = "send_bg"
                            )
                            val sendTint by animateColorAsState(
                                targetValue = if (actionActive) colors.sendEnabledInk else colors.disabledInk,
                                animationSpec = tween(160),
                                label = "send_tint"
                            )
                            val actionCd = when {
                                showStopAction -> if (isRtlUi) "إيقاف الرد" else "Stop generating"
                                showVoiceAction -> stringResource(R.string.open_voice_mode_title)
                                else -> stringResource(R.string.cd_send_message)
                            }
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable(
                                        enabled = actionActive,
                                        role = Role.Button,
                                        onClick = {
                                            when {
                                                showStopAction -> onStopGenerating()
                                                showVoiceAction -> onOpenVoiceMode()
                                                else -> onSendClick()
                                            }
                                        }
                                    )
                                    .semantics { contentDescription = actionCd }
                                    .testTag(if (showStopAction) "stop_generating_button" else "send_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(sendBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        showStopAction -> Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(sendTint)
                                        )
                                        showVoiceAction -> VoiceWaveIcon(
                                            tint = sendTint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        else -> ThinSendArrowIcon(
                                            tint = sendTint,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerModePill(
    label: String,
    selected: Boolean,
    fontFamily: FontFamily,
    tag: String,
    onClick: () -> Unit,
    icon: (@Composable (Color) -> Unit)? = null
) {
    val colors = DuneTheme.colors
    val bg by animateColorAsState(
        targetValue = if (selected) {
            colors.accentSand.copy(alpha = if (colors.isDark) 0.18f else 0.24f)
        } else {
            colors.controlFill.copy(alpha = if (colors.isDark) 0.55f else 0.58f)
        },
        animationSpec = tween(160),
        label = "mode_pill_bg"
    )
    val ink by animateColorAsState(
        targetValue = if (selected) {
            if (colors.isDark) colors.accentSand else colors.heroLogo
        } else {
            colors.muted
        },
        animationSpec = tween(160),
        label = "mode_pill_ink"
    )
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 32.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics { this.selected = selected }
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            icon(ink)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = fontFamily,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                fontSize = 12.5.sp
            ),
            color = ink,
            maxLines = 1
        )
    }
}

@Composable
private fun ListeningIndicatorStrip(onCancel: () -> Unit) {
    val colors = DuneTheme.colors
    val transition = rememberInfiniteTransition(label = "listen_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_pulse"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.inputBg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.accentWarm.copy(alpha = pulse))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.listening_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.bodyInk,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("cancel_dictation_button")
            ) {
                Text(
                    text = stringResource(R.string.cancel),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.muted
                )
            }
        }
    }
}

@Composable
private fun PendingAttachmentsStrip(
    imageUris: List<String>,
    files: List<AttachedUserFile>,
    onRemoveImage: (String) -> Unit,
    onRemoveFile: (String) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val removeCd = stringResource(R.string.cd_remove_attachment)
    val attachedImgCd = stringResource(R.string.cd_attached_image)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        imageUris.forEachIndexed { idx, uri ->
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .testTag("pending_image_chip_$idx")
            ) {
                AsyncImage(
                    model = uri,
                    contentDescription = attachedImgCd,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .align(Alignment.BottomStart)
                        .clip(RoundedCornerShape(12.dp))
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(22.dp)
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(soft.primaryBg)
                        .border(1.dp, soft.cardSurface, CircleShape)
                        .clickable(role = Role.Button) { onRemoveImage(uri) }
                        .semantics { contentDescription = removeCd }
                        .testTag("remove_pending_image_button_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    ThinCloseIcon(
                        tint = soft.primaryInk,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }

        files.forEachIndexed { idx, file ->
            val isZip = file.extensionLabel in setOf("ZIP", "GZ", "RAR", "7Z")
            SoftPremiumSmallCard(
                modifier = Modifier
                    .height(52.dp)
                    .widthIn(min = 120.dp, max = 196.dp)
                    .testTag("pending_file_chip_$idx"),
                cornerRadius = 14.dp,
                contentPadding = PaddingValues(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SoftPremiumIconWell(size = 32.dp, cornerRadius = 9.dp) {
                    Icon(
                        imageVector = if (isZip) Icons.Outlined.FolderZip else Icons.Outlined.Description,
                        contentDescription = null,
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = file.displayName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = fonts.latin,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            textDirection = TextDirection.Content
                        ),
                        color = soft.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(file.extensionLabel)
                            val sz = formatCompactFileSize(file.sizeBytes)
                            if (sz.isNotEmpty()) append(" · $sz")
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fonts.latin,
                            fontSize = 10.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = soft.inkMuted,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(soft.subtleFill)
                        .clickable(role = Role.Button) { onRemoveFile(file.uri) }
                        .semantics { contentDescription = removeCd }
                        .testTag("remove_pending_file_button_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    ThinCloseIcon(
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }
    }
}

internal fun formatCompactFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    return when {
        bytes < 1024L -> "${bytes}B"
        bytes < 1024L * 1024L -> "${bytes / 1024L}KB"
        else -> String.format(java.util.Locale.US, "%.1fMB", bytes / (1024f * 1024f))
    }
}
