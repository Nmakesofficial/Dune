package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import com.example.ui.theme.appStringResource as stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.ChatMessage
import com.example.model.ChatRole
import com.example.model.GeneratedFileAttachment
import com.example.model.GeneratedImagePreview
import com.example.model.MessageFeedback
import com.example.model.ReplyMode
import com.example.model.SellerListingData
import com.example.model.ShoppingOffer
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.isDominantlyArabic
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DuneMessageItem(
    message: ChatMessage,
    isSpeaking: Boolean,
    isPlayingPaper: Boolean,
    playingParagraphIndex: Int,
    isStreaming: Boolean = false,
    activeConnectorIds: Set<String> = emptySet(),
    onConnectorAction: (id: String, connect: Boolean) -> Unit = { _, _ -> },
    isRefreshingMarket: Boolean = false,
    wishlistIds: Set<String> = emptySet(),
    onCopyClick: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    onShareText: (String) -> Unit,
    onShareConversation: () -> Unit = {},
    onSpeakToggle: (ChatMessage) -> Unit,
    onFeedbackClick: (String, MessageFeedback) -> Unit,
    onImageClick: (String) -> Unit,
    onOpenPaper: (String) -> Unit,
    onTogglePlayPaper: (ChatMessage) -> Unit,
    onPromoteToPaper: (String) -> Unit,
    onRefreshMarket: (messageId: String, symbol: String, timeframe: String) -> Unit = { _, _, _ -> },
    onSelectDevFile: (messageId: String, path: String) -> Unit = { _, _ -> },
    onOpenDevIde: (messageId: String) -> Unit = {},
    onSyncProjectToDrive: (messageId: String) -> Unit = {},
    onDownloadFile: (GeneratedFileAttachment) -> Unit = {},
    onOpenGeneratedImage: (GeneratedImagePreview) -> Unit = {},
    onSaveGeneratedImage: (GeneratedImagePreview) -> Unit = {},
    onToggleWishlist: (ShoppingOffer, String) -> Unit = { _, _ -> },
    onBuyNowOffer: (ShoppingOffer) -> Unit = {},
    onOpenExternalUrl: (String) -> Unit = {},
    onUpdateSellerListing: (messageId: String, SellerListingData) -> Unit = { _, _ -> },
    onConnectStore: (name: String, platform: String, url: String) -> Unit = { _, _, _ -> },
    onExportSellerJson: (SellerListingData) -> Unit = {},
    onExploreKnowledgeQuery: (String) -> Unit = {},
    onDraftEmailReply: (com.example.model.EmailSummaryItem) -> Unit = {},
    onEditUserMessage: (ChatMessage) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (message.role == ChatRole.USER) {
        UserMessageBubble(
            message = message,
            onImageClick = onImageClick,
            onCopyClick = onCopyClick,
            onEditClick = { onEditUserMessage(message) },
            modifier = modifier
        )
    } else {
        AssistantEditorialReply(
            message = message,
            isSpeaking = isSpeaking,
            isPlayingPaper = isPlayingPaper,
            playingParagraphIndex = playingParagraphIndex,
            isStreaming = isStreaming,
            activeConnectorIds = activeConnectorIds,
            onConnectorAction = onConnectorAction,
            isRefreshingMarket = isRefreshingMarket,
            wishlistIds = wishlistIds,
            onCopyClick = onCopyClick,
            onCopyCode = onCopyCode,
            onShareText = onShareText,
            onShareConversation = onShareConversation,
            onSpeakToggle = onSpeakToggle,
            onFeedbackClick = onFeedbackClick,
            onOpenPaper = onOpenPaper,
            onTogglePlayPaper = onTogglePlayPaper,
            onPromoteToPaper = onPromoteToPaper,
            onRefreshMarket = onRefreshMarket,
            onSelectDevFile = onSelectDevFile,
            onOpenDevIde = onOpenDevIde,
            onSyncProjectToDrive = onSyncProjectToDrive,
            onDownloadFile = onDownloadFile,
            onOpenGeneratedImage = onOpenGeneratedImage,
            onSaveGeneratedImage = onSaveGeneratedImage,
            onToggleWishlist = onToggleWishlist,
            onBuyNowOffer = onBuyNowOffer,
            onOpenExternalUrl = onOpenExternalUrl,
            onUpdateSellerListing = onUpdateSellerListing,
            onConnectStore = onConnectStore,
            onExportSellerJson = onExportSellerJson,
            onExploreKnowledgeQuery = onExploreKnowledgeQuery,
            onDraftEmailReply = onDraftEmailReply,
            modifier = modifier
        )
    }
}

@Composable
private fun UserMessageBubble(
    message: ChatMessage,
    onImageClick: (String) -> Unit,
    onCopyClick: (String) -> Unit = {},
    onEditClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val soft = rememberSoftPremiumTokens()
    val isArabic = remember(message.text) { isDominantlyArabic(message.text) }
    val images = message.allImageUris
    val files = message.attachedFiles
    val shape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = 20.dp,
        bottomEnd = 6.dp
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("user_message_bubble"),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Frameless, compact uploaded images rendered directly on the canvas (zero dark bubble frame)
        if (images.isNotEmpty()) {
            val imgCd = stringResource(R.string.cd_attached_image)
            if (images.size == 1) {
                AsyncImage(
                    model = images.first(),
                    contentDescription = imgCd,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(144.dp)
                        .height(108.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onImageClick(images.first()) }
                        .testTag("user_uploaded_image_0")
                )
            } else {
                Row(
                    modifier = Modifier
                        .widthIn(max = 312.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    images.forEachIndexed { idx, uri ->
                        AsyncImage(
                            model = uri,
                            contentDescription = imgCd,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(88.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .clickable { onImageClick(uri) }
                                .testTag("user_uploaded_image_$idx")
                        )
                    }
                }
            }
        }

        // Attached user files rendered as clean soft-premium monochrome pills
        if (files.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .widthIn(max = 312.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                files.forEachIndexed { idx, file ->
                    val isZip = file.extensionLabel in setOf("ZIP", "GZ", "RAR", "7Z")
                    SoftPremiumSmallCard(
                        modifier = Modifier
                            .widthIn(max = 190.dp)
                            .testTag("user_attached_file_$idx"),
                        cornerRadius = 13.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        SoftPremiumIconWell(size = 26.dp, cornerRadius = 8.dp) {
                            Icon(
                                imageVector = if (isZip) Icons.Outlined.FolderZip else Icons.Outlined.Description,
                                contentDescription = null,
                                tint = soft.inkPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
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
                                    fontSize = 9.8.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = soft.inkMuted,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Text bubble is drawn only when the user actually typed text
        if (message.text.isNotBlank()) {
            Box(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(shape)
                    .background(colors.userBubble)
                    .border(
                        width = 0.65.dp,
                        color = colors.inputBorder.copy(alpha = if (colors.isDark) 0.28f else 0.35f),
                        shape = shape
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = if (isArabic) fonts.arabic else fonts.latin,
                            fontSize = if (isArabic) 14.6.sp else 15.sp,
                            lineHeight = 22.sp,
                            letterSpacing = 0.sp,
                            fontWeight = FontWeight.Normal,
                            color = colors.userBubbleInk,
                            textAlign = TextAlign.Start,
                            textDirection = if (isArabic) TextDirection.Rtl else TextDirection.Ltr,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both
                            )
                        )
                    )
                }
            }

            // Quiet Copy & Edit actions beneath the user bubble (48.dp min touch targets)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val copyCd = stringResource(R.string.cd_copy_message)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { onCopyClick(message.text) }
                        .semantics { contentDescription = copyCd }
                        .testTag("user_copy_button_${message.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    ThinCopyIcon(
                        tint = colors.muted.copy(alpha = 0.72f),
                        modifier = Modifier.size(14.5.dp)
                    )
                }
                val editCd = stringResource(R.string.cd_edit_message)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onEditClick)
                        .semantics { contentDescription = editCd }
                        .testTag("user_edit_button_${message.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = colors.muted.copy(alpha = 0.72f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun AssistantEditorialReply(
    activeConnectorIds: Set<String>,
    onConnectorAction: (String, Boolean) -> Unit,
    message: ChatMessage,
    isSpeaking: Boolean,
    isPlayingPaper: Boolean,
    playingParagraphIndex: Int,
    isStreaming: Boolean,
    isRefreshingMarket: Boolean,
    wishlistIds: Set<String>,
    onCopyClick: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    onShareText: (String) -> Unit,
    onShareConversation: () -> Unit,
    onSpeakToggle: (ChatMessage) -> Unit,
    onFeedbackClick: (String, MessageFeedback) -> Unit,
    onOpenPaper: (String) -> Unit,
    onTogglePlayPaper: (ChatMessage) -> Unit,
    onPromoteToPaper: (String) -> Unit,
    onRefreshMarket: (messageId: String, symbol: String, timeframe: String) -> Unit,
    onSelectDevFile: (messageId: String, path: String) -> Unit,
    onOpenDevIde: (messageId: String) -> Unit,
    onSyncProjectToDrive: (messageId: String) -> Unit,
    onDownloadFile: (GeneratedFileAttachment) -> Unit,
    onOpenGeneratedImage: (GeneratedImagePreview) -> Unit,
    onSaveGeneratedImage: (GeneratedImagePreview) -> Unit,
    onToggleWishlist: (ShoppingOffer, String) -> Unit,
    onBuyNowOffer: (ShoppingOffer) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onUpdateSellerListing: (messageId: String, SellerListingData) -> Unit,
    onConnectStore: (name: String, platform: String, url: String) -> Unit,
    onExportSellerJson: (SellerListingData) -> Unit,
    onExploreKnowledgeQuery: (String) -> Unit,
    onDraftEmailReply: (com.example.model.EmailSummaryItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val formattedTime = remember(message.timestampMillis) {
        SimpleDateFormat("HH:mm", Locale.US).format(Date(message.timestampMillis))
    }

    // Helper footer for rich cards
    @Composable
    fun CardFooter(
        copyPayload: String,
        showSpeak: Boolean = true,
        showPromoteToPaper: Boolean = false
    ) {
        if (isStreaming) return
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(modifier = Modifier.weight(1f)) {
                AssistantActionRow(
                    message = message,
                    isSpeaking = isSpeaking,
                    showSpeak = showSpeak,
                    showPromoteToPaper = showPromoteToPaper,
                    onFeedbackClick = onFeedbackClick,
                    onCopyClick = { onCopyClick(copyPayload) },
                    onSpeakToggle = { onSpeakToggle(message) },
                    onShareConversation = onShareConversation,
                    onPromoteToPaper = { onPromoteToPaper(message.id) }
                )
            }
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = fonts.latin,
                    fontSize = 11.5.sp,
                    textDirection = TextDirection.Ltr
                ),
                maxLines = 1,
                softWrap = false,
                color = colors.muted.copy(alpha = 0.65f)
            )
        }
    }

    // 0) Google-style Knowledge Panel inline card (People, Places, Restaurants, Hotels)
    val knowledge = message.knowledgePanel
    if (knowledge != null) {
        val sharePayload = remember(knowledge) {
            buildString {
                appendLine("${knowledge.title} — ${knowledge.subtitle}")
                appendLine()
                appendLine(knowledge.summary)
                knowledge.wikiUrl?.let {
                    appendLine()
                    append(it)
                }
            }
        }
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp)
                .testTag("assistant_message_bubble"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            message.thinkingNotes?.let { notes ->
                CollapsibleThinkingBar(notes = notes, isArabic = knowledge.isArabic)
            }
            KnowledgePanelInlineCard(
                data = knowledge,
                onOpenUrl = onOpenExternalUrl,
                onExploreQuery = onExploreKnowledgeQuery,
                onShare = { onShareText(sharePayload) }
            )
            CardFooter(copyPayload = sharePayload)
        }
        return
    }

    // 2) Market & Stock Analysis card
    val market = message.marketChart
    if (market != null) {
        val sharePayload = remember(market) {
            "${market.symbol} (${market.exchangeLabel}): ${market.currentPrice} ${market.currency} " +
                "(${String.format(Locale.US, "%+.2f%%", market.changePercent)}) · ${market.signal.name}\n${market.signalRationale}"
        }
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp)
                .testTag("assistant_message_bubble"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            message.thinkingNotes?.let { notes ->
                CollapsibleThinkingBar(notes = notes, isArabic = market.isArabic)
            }
            MarketChartInlineCard(
                data = market,
                isRefreshing = isRefreshingMarket,
                onSelectTicker = { sym -> onRefreshMarket(message.id, sym, market.timeframe) },
                onSelectTimeframe = { tf -> onRefreshMarket(message.id, market.symbol, tf) },
                onRefresh = { onRefreshMarket(message.id, market.symbol, market.timeframe) },
                onShare = { onShareText(sharePayload) }
            )
            CardFooter(copyPayload = sharePayload)
        }
        return
    }

    // 3) Inline Generated Image card (Dev Agent flows as normal conversation with Open IDE line below!)
    val genImg = message.generatedImage
    if (genImg != null) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp)
                .testTag("assistant_message_bubble"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            message.thinkingNotes?.let { notes ->
                CollapsibleThinkingBar(notes = notes, isArabic = message.isArabicReply)
            }
            GeneratedImageCard(
                preview = genImg,
                isArabic = message.isArabicReply,
                onOpenFullScreen = { onOpenGeneratedImage(genImg) },
                onSavePng = { onSaveGeneratedImage(genImg) }
            )
            CardFooter(copyPayload = "${genImg.title}: ${genImg.prompt}")
        }
        return
    }

    // 5) Shopping Results card (multi-retailer offers + Front/Back dress photos)
    val shopping = message.shoppingResults
    if (shopping != null) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp)
                .testTag("assistant_message_bubble"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            message.thinkingNotes?.let { notes ->
                CollapsibleThinkingBar(notes = notes, isArabic = shopping.isArabic)
            }
            ShoppingResultsInlineCard(
                data = shopping,
                wishlistIds = wishlistIds,
                onToggleWishlist = onToggleWishlist,
                onBuyNow = onBuyNowOffer,
                onOpenRetailerUrl = onOpenExternalUrl
            )
            CardFooter(copyPayload = shopping.summary)
        }
        return
    }

    // 6) Seller / Dropshipping Studio card
    val seller = message.sellerListing
    if (seller != null) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp)
                .testTag("assistant_message_bubble"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            message.thinkingNotes?.let { notes ->
                CollapsibleThinkingBar(notes = notes, isArabic = seller.isArabic)
            }
            SellerDropshippingCard(
                listing = seller,
                onUpdateListing = { updated -> onUpdateSellerListing(message.id, updated) },
                onConnectStore = onConnectStore,
                onOpenSupplierUrl = onOpenExternalUrl,
                onExportListingJson = onExportSellerJson
            )
            CardFooter(copyPayload = "${seller.productName} ($${seller.retailPriceUsd})\n${seller.description}")
        }
        return
    }

    // 7) Story / Book / Editable Paper inline card
    val story = message.storyPaper
    if (story != null && message.replyMode == ReplyMode.PAPER) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp)
                .testTag("assistant_message_bubble"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            message.thinkingNotes?.let { notes ->
                CollapsibleThinkingBar(notes = notes, isArabic = story.isArabic)
            }
            StoryPaperInlineCard(
                paper = story,
                isPlaying = isPlayingPaper,
                playingParagraphIndex = playingParagraphIndex,
                onOpenReader = { onOpenPaper(message.id) },
                onTogglePlay = { onTogglePlayPaper(message) },
                onShare = { onShareText(story.toPlainText()) }
            )
            CardFooter(copyPayload = story.toPlainText(), showSpeak = false)
        }
        return
    }

    // 8) Standard / Thinking Rich Markdown Editorial Reply (+ optional thinking bar & generated files)
    val isArabic = remember(message.text, message.isArabicReply) {
        if (message.text.isNotBlank()) isDominantlyArabic(message.text) else message.isArabicReply
    }
    val replyDir = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    val replyTextDir = if (isArabic) TextDirection.Rtl else TextDirection.Ltr
    val fontFamily = if (isArabic) fonts.arabic else fonts.latin
    var isExpanded by rememberSaveable(message.id) { mutableStateOf(true) }

    val fallbackHeader = stringResource(
        when {
            isArabic && message.wasThinkingMode -> R.string.reply_header_thinking_ar
            isArabic -> R.string.reply_header_default_ar
            message.wasThinkingMode -> R.string.reply_header_thinking
            else -> R.string.reply_header_default
        }
    )
    val headerTitle = message.headerTitle?.takeIf { it.isNotBlank() } ?: fallbackHeader
    val toggleCd = stringResource(R.string.cd_toggle_reply_expand)

    CompositionLocalProvider(LocalLayoutDirection provides replyDir) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp)
                .testTag("assistant_message_bubble"),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .padding(top = 5.dp)
                    .size(22.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button
                    ) { isExpanded = !isExpanded }
                    .semantics { contentDescription = toggleCd },
                contentAlignment = Alignment.CenterStart
            ) {
                DisclosureTriangleIcon(
                    tint = colors.muted.copy(alpha = 0.6f),
                    expanded = isExpanded,
                    modifier = Modifier.size(9.5.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 560.dp)
            ) {
                Column(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button
                        ) { isExpanded = !isExpanded }
                ) {
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.8.sp,
                            lineHeight = 22.5.sp,
                            letterSpacing = if (isArabic) 0.sp else (-0.18).sp,
                            textAlign = TextAlign.Start,
                            textDirection = replyTextDir
                        ),
                        color = colors.headingInk,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = fonts.latin,
                            fontWeight = FontWeight.Normal,
                            fontSize = 12.2.sp,
                            lineHeight = 15.sp,
                            letterSpacing = 0.2.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        maxLines = 1,
                        softWrap = false,
                        color = colors.muted.copy(alpha = 0.72f)
                    )
                }

                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn(tween(180)) + expandVertically(),
                    exit = fadeOut(tween(140)) + shrinkVertically()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        message.thinkingNotes?.let { notes ->
                            Spacer(modifier = Modifier.height(8.dp))
                            CollapsibleThinkingBar(notes = notes, isArabic = isArabic)
                        }

                        if (message.liveEditingStep != null || message.completedEditSteps.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            DevAgentLiveEditStrip(
                                activeStep = message.liveEditingStep,
                                completedSteps = message.completedEditSteps,
                                isArabic = isArabic
                            )
                        }

                        if (message.text.isNotBlank() || message.liveEditingStep == null) {
                            Spacer(modifier = Modifier.height(9.dp))
                            message.gmailInboxWidget?.let { inboxData ->
                                GmailInboxInlineCard(
                                    data = inboxData,
                                    onOpenGmail = onOpenExternalUrl,
                                    onDraftReply = onDraftEmailReply
                                )
                                if (message.text.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                }
                            }
                            if (message.text.isNotBlank()) {
                                val marker = Regex("\\[\\[(connect|disconnect):([a-z_]+)]]")
                                RichMarkdownText(
                                    markdown = message.text.replace(marker, "").trim(),
                                    onCopyCode = onCopyCode,
                                    isStreaming = isStreaming && message.liveEditingStep == null
                                )
                                marker.findAll(message.text).map { it.groupValues[2] }.distinct().forEach { id ->
                                    val linked = id in activeConnectorIds
                                    val name = id.removeSuffix("_mcp").replace('_', ' ').replaceFirstChar { it.uppercase() }
                                    androidx.compose.material3.FilledTonalButton(
                                        onClick = { onConnectorAction(id, !linked) },
                                        modifier = Modifier.padding(top = 8.dp)
                                    ) {
                                        androidx.compose.material3.Text(
                                            if (isArabic) (if (linked) "فك ربط $name" else "ربط $name")
                                            else (if (linked) "Disconnect $name" else "Connect $name")
                                        )
                                    }
                                }
                            }
                        }

                        if (!isStreaming) BrandStrip(message)

                        val attachedDevProject = message.devProject
                        if (!isStreaming && attachedDevProject != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            OpenIdeInlineLine(
                                project = attachedDevProject,
                                onClick = { onOpenDevIde(message.id) },
                                isArabic = isArabic,
                                onSyncToDrive = { onSyncProjectToDrive(message.id) },
                                onOpenColabUrl = onOpenExternalUrl
                            )
                        }

                        if (!isStreaming && attachedDevProject == null && message.generatedFiles.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            GeneratedFilesRow(
                                files = message.generatedFiles,
                                onDownloadFile = onDownloadFile
                            )
                        }

                        if (!isStreaming && message.isPreviewPlaceholder) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(
                                    if (isArabic) {
                                        R.string.reply_preview_footnote_ar
                                    } else {
                                        R.string.reply_preview_footnote
                                    }
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fontFamily,
                                    fontSize = 11.2.sp,
                                    letterSpacing = 0.sp,
                                    textAlign = TextAlign.Start,
                                    textDirection = replyTextDir
                                ),
                                color = colors.muted.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (!isStreaming) {
                            Spacer(modifier = Modifier.height(4.dp))
                            AssistantActionRow(
                                message = message,
                                isSpeaking = isSpeaking,
                                showSpeak = true,
                                showPromoteToPaper = true,
                                onFeedbackClick = onFeedbackClick,
                                onCopyClick = { onCopyClick(message.text) },
                                onSpeakToggle = { onSpeakToggle(message) },
                                onShareConversation = onShareConversation,
                                onPromoteToPaper = { onPromoteToPaper(message.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantActionRow(
    message: ChatMessage,
    isSpeaking: Boolean,
    showSpeak: Boolean,
    showPromoteToPaper: Boolean,
    onFeedbackClick: (String, MessageFeedback) -> Unit,
    onCopyClick: () -> Unit,
    onSpeakToggle: () -> Unit,
    onShareConversation: () -> Unit,
    onPromoteToPaper: () -> Unit
) {
    val colors = DuneTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        val isLiked = message.feedback == MessageFeedback.UP
        val isDisliked = message.feedback == MessageFeedback.DOWN

        val upTint by animateColorAsState(
            targetValue = if (isLiked) colors.headingInk else colors.muted.copy(alpha = 0.85f),
            animationSpec = tween(160),
            label = "thumbs_up_tint"
        )
        val downTint by animateColorAsState(
            targetValue = if (isDisliked) colors.accentWarm else colors.muted.copy(alpha = 0.85f),
            animationSpec = tween(160),
            label = "thumbs_down_tint"
        )

        val upCd = stringResource(R.string.cd_thumbs_up)
        Box(
            modifier = Modifier
                .size(38.dp)
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(role = Role.Button) {
                    onFeedbackClick(message.id, MessageFeedback.UP)
                }
                .semantics {
                    contentDescription = upCd
                    selected = isLiked
                }
                .testTag("thumbs_up_button_${message.id}"),
            contentAlignment = Alignment.Center
        ) {
            ThinThumbsUpIcon(
                tint = upTint,
                selected = isLiked,
                modifier = Modifier.size(17.dp)
            )
        }

        val downCd = stringResource(R.string.cd_thumbs_down)
        Box(
            modifier = Modifier
                .size(38.dp)
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(role = Role.Button) {
                    onFeedbackClick(message.id, MessageFeedback.DOWN)
                }
                .semantics {
                    contentDescription = downCd
                    selected = isDisliked
                }
                .testTag("thumbs_down_button_${message.id}"),
            contentAlignment = Alignment.Center
        ) {
            ThinThumbsDownIcon(
                tint = downTint,
                selected = isDisliked,
                modifier = Modifier.size(17.dp)
            )
        }

        val copyCd = stringResource(R.string.cd_copy_message)
        Box(
            modifier = Modifier
                .size(38.dp)
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onCopyClick)
                .semantics { contentDescription = copyCd }
                .testTag("copy_message_button"),
            contentAlignment = Alignment.Center
        ) {
            ThinCopyIcon(
                tint = colors.muted.copy(alpha = 0.85f),
                modifier = Modifier.size(15.5.dp)
            )
        }

        if (showSpeak) {
            val speakCd = stringResource(
                if (isSpeaking) R.string.cd_stop_speaking else R.string.cd_speak_message
            )
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onSpeakToggle)
                    .semantics { contentDescription = speakCd }
                    .testTag("speak_message_button"),
                contentAlignment = Alignment.Center
            ) {
                if (isSpeaking) {
                    ThinStopCircleIcon(
                        tint = colors.accentSand,
                        modifier = Modifier.size(16.5.dp)
                    )
                } else {
                    ThinSpeakIcon(
                        tint = colors.muted.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.5.dp)
                    )
                }
            }
        }

        val shareCd = stringResource(R.string.cd_share_message)
        Box(
            modifier = Modifier
                .size(38.dp)
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onShareConversation)
                .semantics { contentDescription = shareCd }
                .testTag("share_conversation_button_${message.id}"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Share,
                contentDescription = null,
                tint = colors.muted.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
        }

        if (showPromoteToPaper) {
            val paperCd = stringResource(R.string.cd_open_as_paper)
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onPromoteToPaper)
                    .semantics { contentDescription = paperCd }
                    .testTag("open_as_paper_button_${message.id}"),
                contentAlignment = Alignment.Center
            ) {
                ThinPaperIcon(
                    tint = if (message.storyPaper != null) colors.accentSand else colors.muted.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun AssistantTypingRow(modifier: Modifier = Modifier) {
    val colors = DuneTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        DisclosureTriangleIcon(
            tint = colors.muted.copy(alpha = 0.45f),
            expanded = true,
            modifier = Modifier.size(10.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        DuneTypingDots(dotColor = colors.muted)
    }
}
