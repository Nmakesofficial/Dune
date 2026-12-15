package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppLanguage
import com.example.model.DunePreferences
import com.example.model.TrainingDataPrefs
import com.example.model.WishlistItem
import com.example.ui.theme.DuneTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AccountPage(
    preferences: DunePreferences,
    sessionCount: Int,
    wishlist: List<WishlistItem>,
    onClose: () -> Unit,
    onUpdateDisplayName: (String) -> Boolean,
    onUpdateEmail: (String) -> Unit,
    onUpdateTrainingData: (TrainingDataPrefs) -> Unit,
    onSetAnalyticsConsent: (Boolean) -> Unit = {},
    onOpenWishlistUrl: (String) -> Unit,
    onRemoveWishlistItem: (String) -> Unit,
    onExportAllChats: () -> Unit,
    onClearAllSessions: () -> Unit,
    onSignOut: () -> Unit = {},
    isDeletingAccount: Boolean = false,
    onDeleteAccount: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)
    val colors = DuneTheme.colors
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val isArabic = preferences.language == AppLanguage.ARABIC
    val uiFont = if (isArabic) fonts.arabic else fonts.latin
    val account = preferences.account
    val tileBg = soft.iconWell

    val canChangeName = remember(account.lastNameChangedMillis) { account.canChangeName() }
    val remainingDays = remember(account.lastNameChangedMillis) { account.remainingCooldownDays() }
    val nextEligibleLabel = remember(account.lastNameChangedMillis, isArabic) {
        val ms = account.nextEligibleChangeMillis()
        if (ms <= 0L) "" else SimpleDateFormat(
            "MMM d, yyyy",
            if (isArabic) Locale.forLanguageTag("ar") else Locale.US
        ).format(Date(ms))
    }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showEmailDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var activeLegalDialog by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(soft.sheetBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("account_fullscreen_page"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
        ) {
            // Centered clean top bar with circular elevated back button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onClose)
                        .testTag("account_back_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .softPremiumSurface(
                                tokens = soft,
                                cornerRadius = 20.dp,
                                backgroundColor = soft.cardSurface,
                                elevation = soft.smallShadow
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isArabic) "رجوع" else "Back",
                            tint = soft.inkPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                Text(
                    text = if (isArabic) "الحساب" else "Account",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 19.sp,
                        letterSpacing = 0.sp
                    ),
                    color = colors.headingInk,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.size(48.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Hero Profile Card (Minimal Soft Premium monochrome)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softPremiumSurface(
                            tokens = soft,
                            cornerRadius = 26.dp,
                            backgroundColor = soft.cardSurface,
                            elevation = soft.cardShadow
                        )
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Avatar with soft neutral surface & monochrome verified check
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(modifier = Modifier.size(68.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(CircleShape)
                                    .background(soft.iconWell)
                                    .border(0.8.dp, soft.hairline, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                ThinAccountIcon(
                                    tint = soft.inkPrimary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .background(soft.primaryBg)
                                    .border(2.dp, soft.cardSurface, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = soft.primaryInk,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }

                        // Monochrome Plan badge pill (non-wrapping)
                        SoftPremiumPill(
                            text = preferences.plan.name,
                            fontFamily = fonts.mono,
                            selected = true,
                            fontSize = 11.sp,
                            horizontalPadding = 12.dp,
                            verticalPadding = 5.dp,
                            textDirection = TextDirection.Ltr
                        )
                    }

                    // Name + Email block (Email strictly LTR so .com never wraps in Arabic RTL)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = account.email,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = fonts.latin,
                                    fontSize = 13.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = colors.muted,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = if (isArabic) TextAlign.End else TextAlign.Start,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Text(
                            text = account.displayName,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 22.sp,
                                letterSpacing = 0.sp,
                                textDirection = TextDirection.Content
                            ),
                            color = colors.headingInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Clean icon-meta stack (Constructor X style)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProfileMetaRow(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            text = if (isArabic) {
                                "$sessionCount محادثة محفوظة محلياً"
                            } else {
                                "$sessionCount saved conversation${if (sessionCount == 1) "" else "s"}"
                            },
                            uiFont = uiFont
                        )
                        ProfileMetaRow(
                            icon = Icons.Outlined.FavoriteBorder,
                            text = if (isArabic) {
                                "${wishlist.size} عنصر في قائمة التسوق"
                            } else {
                                "${wishlist.size} saved shopping item${if (wishlist.size == 1) "" else "s"}"
                            },
                            uiFont = uiFont
                        )
                        ProfileMetaRow(
                            icon = Icons.Outlined.Smartphone,
                            text = if (isArabic) {
                                "تخزين محلي خاص على جهازك"
                            } else {
                                "Local-first storage on this device"
                            },
                            uiFont = uiFont
                        )
                    }

                    // Action pills row (Primary Edit Name + Secondary Email, 48dp touch height)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SoftPremiumPrimaryButton(
                            onClick = { showRenameDialog = true },
                            enabled = canChangeName,
                            modifier = Modifier.testTag("account_edit_name_button")
                        ) {
                            Icon(
                                imageVector = if (canChangeName) Icons.Outlined.Edit else Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = if (canChangeName) soft.primaryInk else soft.inkMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (canChangeName) {
                                    if (isArabic) "تعديل الاسم" else "Edit name"
                                } else {
                                    if (isArabic) "متبقي $remainingDays يوم" else "${remainingDays}d lock"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = if (canChangeName) soft.primaryInk else soft.inkMuted,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        SoftPremiumSecondaryButton(
                            onClick = { showEmailDialog = true },
                            modifier = Modifier.testTag("account_edit_email_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Email,
                                contentDescription = null,
                                tint = soft.secondaryInk,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isArabic) "البريد" else "Email",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = soft.secondaryInk,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = if (canChangeName) {
                            if (isArabic) {
                                "يمكن تغيير اسم العرض مرة واحدة كل 90 يوماً (3 أشهر)."
                            } else {
                                "Display name can be changed once every 90 days."
                            }
                        } else {
                            if (isArabic) {
                                "تعديل الاسم مقفول لمدة $remainingDays يوماً (متاح في $nextEligibleLabel)."
                            } else {
                                "Name change locked · next eligible on $nextEligibleLabel."
                            }
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = uiFont,
                            fontSize = 11.5.sp,
                            letterSpacing = 0.sp
                        ),
                        color = if (canChangeName) soft.inkMuted else soft.inkSecondary
                    )
                }

                // AI Training Data Controls (Grouped Seva Kogaev style)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isArabic) "بيانات تدريب الذكاء الاصطناعي" else "AI Training Data",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                                letterSpacing = 0.sp
                            ),
                            color = colors.headingInk
                        )
                        Text(
                            text = if (isArabic) "الكل متوقف افتراضياً لحماية خصوصيتك" else "All off by default to keep your chats private",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = uiFont,
                                fontSize = 12.sp,
                                letterSpacing = 0.sp
                            ),
                            color = colors.muted
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .softPremiumSurface(
                                tokens = soft,
                                cornerRadius = 24.dp,
                                backgroundColor = soft.cardSurface,
                                elevation = soft.cardShadow
                            )
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        val t = preferences.trainingData
                        AccountIconToggleRow(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            tileBg = tileBg,
                            title = if (isArabic) "المحادثات النصية" else "Text conversations",
                            checked = t.shareTextChats,
                            onCheckedChange = { onUpdateTrainingData(t.copy(shareTextChats = it)) },
                            uiFont = uiFont,
                            tag = "train_text_switch"
                        )
                        AccountInsetDivider()
                        AccountIconToggleRow(
                            icon = Icons.Outlined.MicNone,
                            tileBg = tileBg,
                            title = if (isArabic) "المحادثات الصوتية" else "Voice conversations",
                            subtitle = if (isArabic) "متزامن مع خصوصية الصوت" else "Synced with Voice privacy",
                            checked = t.shareVoiceChats,
                            onCheckedChange = { onUpdateTrainingData(t.copy(shareVoiceChats = it)) },
                            uiFont = uiFont,
                            tag = "train_voice_switch"
                        )
                        AccountInsetDivider()
                        AccountIconToggleRow(
                            icon = Icons.Outlined.Code,
                            tileBg = tileBg,
                            title = if (isArabic) "مقاطع الكود والمشاريع" else "Code snippets & projects",
                            checked = t.shareCodeSnippets,
                            onCheckedChange = { onUpdateTrainingData(t.copy(shareCodeSnippets = it)) },
                            uiFont = uiFont,
                            tag = "train_code_switch"
                        )
                        AccountInsetDivider()
                        AccountIconToggleRow(
                            icon = Icons.Outlined.FolderOpen,
                            tileBg = tileBg,
                            title = if (isArabic) "الملفات والصور المرفوعة" else "Uploaded files & images",
                            checked = t.shareUploadedFiles,
                            onCheckedChange = { onUpdateTrainingData(t.copy(shareUploadedFiles = it)) },
                            uiFont = uiFont,
                            tag = "train_files_switch"
                        )
                        AccountInsetDivider()
                        AccountIconToggleRow(
                            icon = Icons.Outlined.ShoppingBag,
                            tileBg = tileBg,
                            title = if (isArabic) "تفضيلات التسوق" else "Shopping signals",
                            checked = t.shareShoppingSignals,
                            onCheckedChange = { onUpdateTrainingData(t.copy(shareShoppingSignals = it)) },
                            uiFont = uiFont,
                            tag = "train_shopping_switch"
                        )
                        AccountInsetDivider()
                        AccountIconToggleRow(
                            icon = Icons.Outlined.BarChart,
                            tileBg = tileBg,
                            title = if (isArabic) "إحصاءات الاستخدام المجهولة" else "Anonymous usage analytics",
                            subtitle = if (isArabic) "عدّاد الميزات والأخطاء فقط، بلا محتوى محادثات" else "Feature and error counts only, never message content",
                            checked = preferences.analyticsConsent,
                            onCheckedChange = onSetAnalyticsConsent,
                            uiFont = uiFont,
                            tag = "analytics_consent_switch"
                        )
                    }
                }

                // Saved Shopping Wishlist
                if (wishlist.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isArabic) "قائمة التسوق المحفوظة" else "Saved Wishlist",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                                letterSpacing = 0.sp
                            ),
                            color = colors.headingInk,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .softPremiumSurface(
                                    tokens = soft,
                                    cornerRadius = 24.dp,
                                    backgroundColor = soft.cardSurface,
                                    elevation = soft.cardShadow
                                )
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            wishlist.forEachIndexed { idx, item ->
                                if (idx > 0) {
                                    SoftPremiumDivider()
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SoftPremiumIconWell(
                                        size = 48.dp,
                                        cornerRadius = 12.dp
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ShoppingBag,
                                            contentDescription = item.title,
                                            tint = soft.inkPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = uiFont,
                                                fontWeight = FontWeight.Medium,
                                                textDirection = TextDirection.Content
                                            ),
                                            color = colors.headingInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                text = "${item.retailer} · ${item.selectedSize} · $${String.format(Locale.US, "%.2f", item.priceUsd)}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = fonts.mono,
                                                    fontSize = 11.sp,
                                                    textDirection = TextDirection.Ltr
                                                ),
                                                color = colors.muted,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = if (isArabic) TextAlign.End else TextAlign.Start,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onOpenWishlistUrl(item.externalUrl) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = if (isArabic) "فتح المتجر" else "Open store",
                                            tint = soft.inkPrimary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveWishlistItem(item.offerId) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = if (isArabic) "إزالة" else "Remove",
                                            tint = colors.muted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Legal grouped card
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isArabic) "القانونية والخصوصية" else "Legal",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp,
                            letterSpacing = 0.sp
                        ),
                        color = colors.headingInk,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .softPremiumSurface(
                                tokens = soft,
                                cornerRadius = 24.dp,
                                backgroundColor = soft.cardSurface,
                                elevation = soft.cardShadow
                            )
                            .padding(vertical = 4.dp)
                    ) {
                        AccountNavRow(
                            icon = Icons.Outlined.Description,
                            tileBg = tileBg,
                            title = if (isArabic) "شروط الخدمة" else "Terms of Service",
                            uiFont = uiFont,
                            tag = "account_terms_row",
                            onClick = { activeLegalDialog = "terms" }
                        )
                        AccountInsetDivider(horizontal = 16.dp)
                        AccountNavRow(
                            icon = Icons.Outlined.PrivacyTip,
                            tileBg = tileBg,
                            title = if (isArabic) "سياسة الخصوصية" else "Privacy Policy",
                            uiFont = uiFont,
                            tag = "account_privacy_row",
                            onClick = { activeLegalDialog = "privacy" }
                        )
                    }
                }

                // Bottom Data Actions — generous contentPadding + single-line non-wrapping text
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportAllChats,
                        enabled = sessionCount > 0,
                        shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(0.6.dp, soft.hairline),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = soft.cardSurface,
                            contentColor = soft.inkPrimary,
                            disabledContainerColor = soft.subtleFill,
                            disabledContentColor = soft.inkMuted
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("account_export_chats_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isArabic) "تصدير الكل" else "Export all",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                letterSpacing = 0.sp
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        enabled = sessionCount > 0,
                        shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(
                            0.6.dp,
                            if (sessionCount > 0) colors.danger.copy(alpha = 0.36f) else soft.hairline
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = soft.cardSurface,
                            contentColor = colors.danger,
                            disabledContainerColor = soft.subtleFill,
                            disabledContentColor = soft.inkMuted
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("account_clear_sessions_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isArabic) "مسح المحادثات" else "Clear chats",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                letterSpacing = 0.sp
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Sign out back to Dune Login Screen
                OutlinedButton(
                    onClick = onSignOut,
                    enabled = !isDeletingAccount,
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(0.6.dp, soft.hairline),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = soft.cardSurface,
                        contentColor = soft.inkPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("account_sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isArabic) "تسجيل الخروج" else "Sign out",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.5.sp,
                            letterSpacing = 0.sp
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Permanent In-App Account Deletion (Google Play policy)
                OutlinedButton(
                    onClick = { showDeleteAccountConfirm = true },
                    enabled = !isDeletingAccount,
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(
                        0.6.dp,
                        colors.danger.copy(alpha = 0.42f)
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = soft.cardSurface,
                        contentColor = colors.danger,
                        disabledContainerColor = soft.subtleFill,
                        disabledContentColor = soft.inkMuted
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("account_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            isDeletingAccount && isArabic -> "جارٍ حذف الحساب..."
                            isDeletingAccount -> "Deleting account..."
                            isArabic -> "حذف الحساب نهائياً"
                            else -> "Delete account"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.5.sp,
                            letterSpacing = 0.sp
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showRenameDialog) {
        var draft by remember { mutableStateOf(account.displayName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = soft.cardSurface,
            shape = RoundedCornerShape(26.dp),
            title = {
                Text(
                    text = if (isArabic) "تغيير الاسم" else "Change display name",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 40) draft = it },
                        label = { Text(if (isArabic) "الاسم الجديد" else "New name", fontFamily = uiFont) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_rename_input")
                    )
                    Text(
                        text = if (isArabic) {
                            "تنبيه: بعد الحفظ لن تتمكن من تعديل اسمك مرة أخرى إلا بعد 3 أشهر (90 يوماً)."
                        } else {
                            "Note: Once saved, you won't be able to change your display name again for 3 months (90 days)."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont),
                        color = soft.inkSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = draft.trim().length >= 2 && draft.trim() != account.displayName,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = soft.primaryBg,
                        contentColor = soft.primaryInk
                    ),
                    onClick = {
                        if (onUpdateDisplayName(draft.trim())) {
                            showRenameDialog = false
                        }
                    },
                    modifier = Modifier.testTag("account_rename_confirm_button")
                ) {
                    Text(
                        text = if (isArabic) "حفظ" else "Save",
                        fontFamily = uiFont,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel", fontFamily = uiFont, color = soft.inkSecondary)
                }
            }
        )
    }

    if (showEmailDialog) {
        var draft by remember { mutableStateOf(account.email) }
        AlertDialog(
            onDismissRequest = { showEmailDialog = false },
            containerColor = soft.cardSurface,
            shape = RoundedCornerShape(26.dp),
            title = {
                Text(
                    text = if (isArabic) "تحديث البريد الإلكتروني" else "Update email",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text(if (isArabic) "البريد الإلكتروني" else "Email", fontFamily = uiFont) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = fonts.latin,
                            textDirection = TextDirection.Ltr
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = draft.contains("@") && draft.contains("."),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = soft.primaryBg,
                        contentColor = soft.primaryInk
                    ),
                    onClick = {
                        onUpdateEmail(draft.trim())
                        showEmailDialog = false
                    }
                ) {
                    Text(if (isArabic) "حفظ" else "Save", fontFamily = uiFont)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmailDialog = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel", fontFamily = uiFont, color = soft.inkSecondary)
                }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = soft.cardSurface,
            shape = RoundedCornerShape(26.dp),
            title = {
                Text(
                    text = if (isArabic) "مسح جميع المحادثات؟" else "Clear all local chats?",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Text(
                    text = if (isArabic) "سيتم حذف جميع المحادثات المحلية نهائياً من هذا الجهاز." else "All local conversations will be permanently removed from this device.",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 19.sp),
                    color = colors.muted
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger),
                    onClick = {
                        onClearAllSessions()
                        showClearConfirm = false
                    }
                ) {
                    Text(if (isArabic) "مسح الكل" else "Clear all", fontFamily = uiFont)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel", fontFamily = uiFont)
                }
            }
        )
    }

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { if (!isDeletingAccount) showDeleteAccountConfirm = false },
            containerColor = soft.cardSurface,
            shape = RoundedCornerShape(26.dp),
            title = {
                Text(
                    text = if (isArabic) "حذف الحساب نهائياً؟" else "Delete account permanently?",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            },
            text = {
                Text(
                    text = if (isArabic) {
                        "سيؤدي هذا إلى حذف وصول حسابك في Dune نهائياً، وإزالة سجل حسابك من السحابة (عند تسجيل الدخول عبر Google)، ومسح جميع المحادثات والمفضلة والإعدادات والبيانات المحلية على هذا الجهاز.\n\nقد يُطلب منك إعادة التحقق عبر Google قبل إتمام الحذف. لن يُحذف أي شيء إذا ألغيت التحقق."
                    } else {
                        "This permanently deletes your Dune account access, removes your account record from Firebase (if signed in with Google), and erases all local chats, wishlist items, settings, and cached data on this device.\n\nYou may be asked to verify with Google first. Cancelling verification aborts deletion."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = uiFont,
                        lineHeight = 19.sp,
                        textDirection = TextDirection.Content
                    ),
                    color = colors.muted
                )
            },
            confirmButton = {
                Button(
                    enabled = !isDeletingAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger),
                    onClick = {
                        showDeleteAccountConfirm = false
                        onDeleteAccount()
                    },
                    modifier = Modifier.testTag("account_delete_confirm_button")
                ) {
                    Text(
                        text = if (isArabic) "حذف نهائياً" else "Delete permanently",
                        fontFamily = uiFont
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeletingAccount,
                    onClick = { showDeleteAccountConfirm = false }
                ) {
                    Text(if (isArabic) "إلغاء" else "Cancel", fontFamily = uiFont)
                }
            }
        )
    }

    activeLegalDialog?.let { kind ->
        LegalPolicyDialog(
            isTerms = kind == "terms",
            isArabic = isArabic,
            onDismiss = { activeLegalDialog = null }
        )
    }
}

@Composable
private fun ProfileMetaRow(
    icon: ImageVector,
    text: String,
    uiFont: FontFamily
) {
    val colors = DuneTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = uiFont,
                fontSize = 13.5.sp,
                letterSpacing = 0.sp
            ),
            color = colors.bodyInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AccountIconToggleRow(
    icon: ImageVector,
    tileBg: Color,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    uiFont: FontFamily,
    tag: String,
    subtitle: String? = null
) {
    val colors = DuneTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tileBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primaryInk.copy(alpha = 0.86f),
                modifier = Modifier.size(18.dp)
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            SettingsToggleItem(
                title = title,
                subtitle = subtitle,
                checked = checked,
                onCheckedChange = onCheckedChange,
                uiFont = uiFont,
                tag = tag
            )
        }
    }
}

@Composable
private fun AccountNavRow(
    icon: ImageVector,
    tileBg: Color,
    title: String,
    uiFont: FontFamily,
    tag: String,
    onClick: () -> Unit
) {
    val colors = DuneTheme.colors
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tileBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primaryInk.copy(alpha = 0.86f),
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.Medium,
                fontSize = 14.5.sp,
                letterSpacing = 0.sp
            ),
            color = colors.headingInk,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.muted.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun AccountInsetDivider(horizontal: androidx.compose.ui.unit.Dp = 0.dp) {
    val soft = rememberSoftPremiumTokens()
    HorizontalDivider(
        color = soft.divider,
        thickness = 0.6.dp,
        modifier = Modifier.padding(start = horizontal + 48.dp, end = horizontal)
    )
}
