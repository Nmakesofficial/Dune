package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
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
import com.example.model.KnowledgeCategory
import com.example.model.KnowledgeFact
import com.example.model.KnowledgePanelData
import com.example.model.KnowledgeReviewSnippet
import com.example.model.KnowledgeWorkItem
import com.example.ui.theme.DuneTheme
import java.net.URLEncoder
import java.util.Locale

/**
 * Interactive Google-style Knowledge Panel rendered inline inside chat conversations
 * using the Minimal Soft Premium monochromatic card system.
 * Supports Famous People (age, bio, movies/works), Places (highlights, map, facts),
 * Restaurants (hours, open status, menu with prices, reviews), and Hotels (stars, rooms, amenities).
 */
@Composable
fun KnowledgePanelInlineCard(
    data: KnowledgePanelData,
    onOpenUrl: (String) -> Unit,
    onExploreQuery: (String) -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val isAr = data.isArabic
    val uiFont = if (isAr) fonts.arabic else fonts.latin
    val dir = if (isAr) LayoutDirection.Rtl else LayoutDirection.Ltr
    val textDir = if (isAr) TextDirection.Rtl else TextDirection.Ltr
    val noFontPad = remember { PlatformTextStyle(includeFontPadding = false) }
    val lineStyle = remember {
        LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
    }

    val tabs = remember(data) {
        buildList {
            add("overview" to if (isAr) "نظرة عامة" else "Overview")
            if (data.works.isNotEmpty()) {
                val defaultWorks = when (data.category) {
                    KnowledgeCategory.PERSON -> if (isAr) "الأعمال" else "Works"
                    KnowledgeCategory.RESTAURANT -> if (isAr) "القائمة" else "Menu"
                    KnowledgeCategory.HOTEL -> if (isAr) "الغرف" else "Rooms"
                    KnowledgeCategory.PLACE -> if (isAr) "المعالم" else "Highlights"
                }
                add("works" to data.worksTabTitle.ifBlank { defaultWorks })
            }
            if (data.detailFacts.isNotEmpty() || data.amenitiesOrTags.isNotEmpty()) {
                add("details" to if (isAr) "التفاصيل" else "Details")
            }
            if (data.reviews.isNotEmpty()) {
                add("reviews" to if (isAr) "التقييمات" else "Reviews")
            }
        }
    }
    var activeTabIdx by rememberSaveable(data.title) { mutableIntStateOf(0) }
    val safeTabIdx = activeTabIdx.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    val activeTabId = tabs.getOrNull(safeTabIdx)?.first ?: "overview"

    val categoryIcon: ImageVector = when (data.category) {
        KnowledgeCategory.PERSON -> Icons.Outlined.Person
        KnowledgeCategory.PLACE -> Icons.Outlined.Place
        KnowledgeCategory.RESTAURANT -> Icons.Outlined.Restaurant
        KnowledgeCategory.HOTEL -> Icons.Outlined.Hotel
    }

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        SoftPremiumCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag("knowledge_panel_card"),
            cornerRadius = 26.dp,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1) Top identity header (thumbnail + category badge + title + rating/status)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(soft.subtleFill)
                        .border(0.6.dp, soft.hairline, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!data.imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = data.imageUrl,
                            contentDescription = data.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = categoryIcon,
                                contentDescription = null,
                                tint = soft.inkSecondary,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = data.title.take(2).uppercase(Locale.ROOT),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fonts.mono,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = soft.inkMuted
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SoftPremiumPill(
                            text = data.categoryLabel,
                            fontFamily = uiFont,
                            fontSize = 10.5.sp,
                            horizontalPadding = 9.dp,
                            verticalPadding = 3.dp
                        )
                        if (data.isLiveSearch) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(soft.statusDot)
                                )
                                Text(
                                    text = if (isAr) "مباشر" else "Live",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = uiFont,
                                        fontSize = 10.5.sp,
                                        platformStyle = noFontPad,
                                        lineHeightStyle = lineStyle
                                    ),
                                    color = soft.inkMuted
                                )
                            }
                        }
                    }

                    Text(
                        text = data.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isAr) 19.sp else 20.sp,
                            lineHeight = 24.sp,
                            letterSpacing = if (isAr) 0.sp else (-0.3).sp,
                            textDirection = textDir,
                            platformStyle = noFontPad,
                            lineHeightStyle = lineStyle
                        ),
                        color = soft.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = data.subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            fontSize = if (isAr) 12.2.sp else 12.8.sp,
                            lineHeight = 16.5.sp,
                            textDirection = textDir,
                            platformStyle = noFontPad,
                            lineHeightStyle = lineStyle
                        ),
                        color = soft.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Rating / Price / Open-now bar (Places, Restaurants, Hotels)
            if (data.rating != null || data.statusLabel != null || data.priceTier != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (data.rating != null) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%.1f", data.rating),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = fonts.latin,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp
                                    ),
                                    color = soft.inkPrimary
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = soft.inkPrimary,
                                    modifier = Modifier.size(13.5.dp)
                                )
                                if (!data.reviewCount.isNullOrBlank()) {
                                    Text(
                                        text = "(${data.reviewCount})",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fonts.latin,
                                            fontSize = 11.5.sp
                                        ),
                                        color = soft.inkMuted
                                    )
                                }
                            }
                        }
                    }
                    if (!data.priceTier.isNullOrBlank()) {
                        Text(text = "·", color = soft.inkMuted, fontSize = 12.sp)
                        Text(
                            text = data.priceTier,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = fonts.latin,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            color = soft.inkSecondary
                        )
                    }
                    if (!data.statusLabel.isNullOrBlank()) {
                        Text(text = "·", color = soft.inkMuted, fontSize = 12.sp)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (data.isOpenNow != null) {
                                Box(
                                    modifier = Modifier
                                        .size(6.5.dp)
                                        .clip(CircleShape)
                                        .background(if (data.isOpenNow) soft.statusDot else soft.inkMuted)
                                )
                            }
                            Text(
                                text = data.statusLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = uiFont,
                                    fontSize = 11.5.sp,
                                    platformStyle = noFontPad,
                                    lineHeightStyle = lineStyle
                                ),
                                color = soft.inkSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 2) Quick action capsules (Maps, Website, Call, Wikipedia, Share)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                data.mapQuery?.let { q ->
                    KnowledgeActionCapsule(
                        icon = Icons.Rounded.Directions,
                        label = if (isAr) "الاتجاهات" else "Directions",
                        highlighted = true,
                        uiFont = uiFont,
                        tag = "kp_action_maps",
                        onClick = {
                            val encoded = URLEncoder.encode(q, "UTF-8")
                            onOpenUrl("https://www.google.com/maps/search/?api=1&query=$encoded")
                        }
                    )
                }
                data.phone?.let { phone ->
                    KnowledgeActionCapsule(
                        icon = Icons.Outlined.Call,
                        label = if (isAr) "اتصال" else "Call",
                        uiFont = uiFont,
                        tag = "kp_action_call",
                        onClick = { onOpenUrl("tel:$phone") }
                    )
                }
                data.wikiUrl?.let { url ->
                    KnowledgeActionCapsule(
                        icon = Icons.Outlined.MenuBook,
                        label = if (isAr) "ويكيبيديا" else "Wikipedia",
                        highlighted = data.mapQuery == null,
                        uiFont = uiFont,
                        tag = "kp_action_wiki",
                        onClick = { onOpenUrl(url) }
                    )
                }
                data.websiteUrl?.takeIf { it != data.wikiUrl }?.let { url ->
                    KnowledgeActionCapsule(
                        icon = Icons.Outlined.Language,
                        label = if (isAr) "الموقع" else "Website",
                        uiFont = uiFont,
                        tag = "kp_action_web",
                        onClick = { onOpenUrl(url) }
                    )
                }
                KnowledgeActionCapsule(
                    icon = Icons.Outlined.Share,
                    label = if (isAr) "مشاركة" else "Share",
                    uiFont = uiFont,
                    tag = "kp_action_share",
                    onClick = onShare
                )
            }

            // 3) Interactive Google-style navigation tabs
            if (tabs.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tabs.forEachIndexed { idx, (id, label) ->
                        SoftPremiumPill(
                            text = label,
                            selected = idx == safeTabIdx,
                            fontFamily = uiFont,
                            fontSize = if (isAr) 11.8.sp else 12.2.sp,
                            horizontalPadding = 13.dp,
                            verticalPadding = 7.dp,
                            onClick = { activeTabIdx = idx },
                            modifier = Modifier.testTag("kp_tab_$id")
                        )
                    }
                }
            }

            SoftPremiumDivider()

            // 4) Animated tab panel body
            AnimatedContent(
                targetState = activeTabId,
                transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(130))) },
                label = "kp_tab_body"
            ) { tab ->
                when (tab) {
                    "overview" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = data.summary,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = uiFont,
                                fontSize = if (isAr) 13.6.sp else 14.sp,
                                lineHeight = 21.5.sp,
                                textAlign = TextAlign.Start,
                                textDirection = textDir,
                                platformStyle = noFontPad,
                                lineHeightStyle = lineStyle
                            ),
                            color = soft.inkSecondary
                        )

                        // 2-column Quick Facts bento grid
                        if (data.quickFacts.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                data.quickFacts.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pair.forEach { fact ->
                                            KnowledgeQuickFactTile(
                                                fact = fact,
                                                uiFont = uiFont,
                                                monoFont = fonts.latin,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (pair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }

                        // Compact address & hours footer rows for local entities
                        if (!data.address.isNullOrBlank() || !data.hoursSummary.isNullOrBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(soft.cardShell)
                                    .border(0.5.dp, soft.hairline, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                data.hoursSummary?.let { hrs ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = null,
                                            tint = soft.inkMuted,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = hrs,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = uiFont,
                                                fontSize = 12.sp,
                                                platformStyle = noFontPad,
                                                lineHeightStyle = lineStyle
                                            ),
                                            color = soft.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                data.address?.let { addr ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.LocationOn,
                                            contentDescription = null,
                                            tint = soft.inkMuted,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = addr,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = uiFont,
                                                fontSize = 12.sp,
                                                platformStyle = noFontPad,
                                                lineHeightStyle = lineStyle
                                            ),
                                            color = soft.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    "works" -> {
                        if (data.category == KnowledgeCategory.RESTAURANT || data.category == KnowledgeCategory.HOTEL) {
                            // Vertical crisp price-listed rows for Menu / Rooms
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(soft.cardShell)
                                    .border(0.5.dp, soft.hairline, RoundedCornerShape(18.dp))
                                    .padding(vertical = 4.dp)
                            ) {
                                data.works.forEachIndexed { idx, item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 13.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontFamily = uiFont,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = if (isAr) 13.2.sp else 13.6.sp,
                                                        platformStyle = noFontPad,
                                                        lineHeightStyle = lineStyle
                                                    ),
                                                    color = soft.inkPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (item.badge.isNotBlank()) {
                                                    SoftPremiumPill(
                                                        text = item.badge,
                                                        fontFamily = uiFont,
                                                        fontSize = 9.2.sp,
                                                        horizontalPadding = 6.dp,
                                                        verticalPadding = 2.dp
                                                    )
                                                }
                                            }
                                            if (item.subtitle.isNotBlank()) {
                                                Text(
                                                    text = item.subtitle,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = uiFont,
                                                        fontSize = 11.5.sp,
                                                        platformStyle = noFontPad,
                                                        lineHeightStyle = lineStyle
                                                    ),
                                                    color = soft.inkMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (item.meta.isNotBlank()) {
                                            Text(
                                                text = item.meta,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontFamily = fonts.latin,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    textDirection = TextDirection.Ltr
                                                ),
                                                color = soft.inkPrimary,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    if (idx < data.works.lastIndex) {
                                        SoftPremiumDivider(insetStart = 13.dp)
                                    }
                                }
                            }
                        } else {
                            // Horizontal carousel cards for Movies / Notable Works / City Highlights
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                data.works.forEach { item ->
                                    KnowledgeWorkCarouselCard(
                                        item = item,
                                        uiFont = uiFont,
                                        monoFont = fonts.latin
                                    )
                                }
                            }
                        }
                    }

                    "details" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (data.detailFacts.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(soft.cardShell)
                                    .border(0.5.dp, soft.hairline, RoundedCornerShape(18.dp))
                                    .padding(vertical = 4.dp)
                            ) {
                                data.detailFacts.forEachIndexed { idx, fact ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 13.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = fact.label,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = uiFont,
                                                fontSize = 12.2.sp,
                                                platformStyle = noFontPad,
                                                lineHeightStyle = lineStyle
                                            ),
                                            color = soft.inkMuted,
                                            modifier = Modifier.weight(0.42f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = fact.value,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = if (fact.isLtr) fonts.latin else uiFont,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 12.4.sp,
                                                textAlign = TextAlign.End,
                                                textDirection = if (fact.isLtr) TextDirection.Ltr else textDir,
                                                platformStyle = noFontPad,
                                                lineHeightStyle = lineStyle
                                            ),
                                            color = soft.inkPrimary,
                                            modifier = Modifier.weight(0.58f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (idx < data.detailFacts.lastIndex) {
                                        SoftPremiumDivider(insetStart = 13.dp)
                                    }
                                }
                            }
                        }
                        if (data.amenitiesOrTags.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                data.amenitiesOrTags.forEach { tag ->
                                    SoftPremiumPill(
                                        text = tag,
                                        fontFamily = uiFont,
                                        fontSize = 11.sp,
                                        horizontalPadding = 10.dp,
                                        verticalPadding = 5.dp
                                    )
                                }
                            }
                        }
                    }

                    "reviews" -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        data.reviews.forEach { rev ->
                            KnowledgeReviewCard(
                                review = rev,
                                uiFont = uiFont,
                                latinFont = fonts.latin,
                                textDir = textDir
                            )
                        }
                    }
                }
            }

            // 5) Related / Explore more follow-up query chips
            if (data.relatedQueries.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(
                        text = if (isAr) "بحث ذو صلة" else "People also search for",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.2.sp,
                            platformStyle = noFontPad,
                            lineHeightStyle = lineStyle
                        ),
                        color = soft.inkMuted
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        data.relatedQueries.forEachIndexed { idx, chip ->
                            SoftPremiumPill(
                                text = chip,
                                fontFamily = uiFont,
                                fontSize = 11.5.sp,
                                horizontalPadding = 11.dp,
                                verticalPadding = 6.dp,
                                onClick = { onExploreQuery(chip) },
                                modifier = Modifier.testTag("kp_related_$idx")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KnowledgeActionCapsule(
    icon: ImageVector,
    label: String,
    uiFont: androidx.compose.ui.text.font.FontFamily,
    tag: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val bg = if (highlighted) soft.primaryBg else soft.subtleFill
    val fg = if (highlighted) soft.primaryInk else soft.inkPrimary
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(36.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = uiFont,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 12.sp
            ),
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun KnowledgeQuickFactTile(
    fact: KnowledgeFact,
    uiFont: androidx.compose.ui.text.font.FontFamily,
    monoFont: androidx.compose.ui.text.font.FontFamily,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .background(soft.cardShell)
            .border(0.5.dp, soft.hairline, RoundedCornerShape(15.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = fact.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = uiFont,
                fontSize = 10.8.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = soft.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = fact.value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = if (fact.isLtr) monoFont else uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                textDirection = if (fact.isLtr) TextDirection.Ltr else TextDirection.Content,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = soft.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun KnowledgeWorkCarouselCard(
    item: KnowledgeWorkItem,
    uiFont: androidx.compose.ui.text.font.FontFamily,
    monoFont: androidx.compose.ui.text.font.FontFamily
) {
    val soft = rememberSoftPremiumTokens()
    Column(
        modifier = Modifier
            .width(152.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(soft.cardShell)
            .border(0.5.dp, soft.hairline, RoundedCornerShape(18.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (item.badge.isNotBlank()) {
                SoftPremiumPill(
                    text = item.badge,
                    fontFamily = monoFont,
                    fontSize = 9.5.sp,
                    horizontalPadding = 7.dp,
                    verticalPadding = 2.5.dp,
                    textDirection = TextDirection.Ltr
                )
            }
            if (item.meta.isNotBlank() && item.meta != item.badge) {
                Text(
                    text = item.meta,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = monoFont,
                        fontSize = 10.5.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    color = soft.inkMuted,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.2.sp,
                    lineHeight = 17.5.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                color = soft.inkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = uiFont,
                        fontSize = 11.2.sp,
                        lineHeight = 15.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    color = soft.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun KnowledgeReviewCard(
    review: KnowledgeReviewSnippet,
    uiFont: androidx.compose.ui.text.font.FontFamily,
    latinFont: androidx.compose.ui.text.font.FontFamily,
    textDir: TextDirection
) {
    val soft = rememberSoftPremiumTokens()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(soft.cardShell)
            .border(0.5.dp, soft.hairline, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = review.author,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp
                ),
                color = soft.inkPrimary
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f", review.rating),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = latinFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        ),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = "· ${review.dateLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = uiFont,
                            fontSize = 10.5.sp
                        ),
                        color = soft.inkMuted
                    )
                }
            }
        }
        Text(
            text = review.comment,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = uiFont,
                fontSize = 12.5.sp,
                lineHeight = 18.5.sp,
                textDirection = textDir,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = soft.inkSecondary
        )
    }
}
