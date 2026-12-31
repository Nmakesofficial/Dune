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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AccountProfile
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
    var showWishlistSection by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var activeLegalDialog by remember { mutableStateOf<String?>(null) }
    val dividerColor = colors.inputBorder.copy(alpha = if (colors.isDark) 0.35f else 0.55f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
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
            // Minimal centered top bar with soft circular back button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(48.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onClose)
                        .testTag("account_back_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(colors.inputBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isArabic) "رجوع" else "Back",
                            tint = colors.headingInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = if (isArabic) "الحساب" else "Account",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 21.sp,
                        letterSpacing = 0.sp
                    ),
                    color = colors.headingInk,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 56.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                Spacer(modifier = Modifier.height(14.dp))

                // Centered Hero Avatar with overlapping edit pencil badge
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(112.dp)
                            .clickable(
                                enabled = canChangeName,
                                role = Role.Button,
                                onClick = { showRenameDialog = true }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val normalizedPhotoUrl = remember(account.photoUrl) {
                            AccountProfile.normalizePhotoUrl(account.photoUrl)
                        }
                        var photoLoaded by remember(normalizedPhotoUrl) { mutableStateOf(false) }
                        var photoFailed by remember(normalizedPhotoUrl) { mutableStateOf(false) }
                        val context = LocalContext.current

                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .clip(CircleShape)
                                .background(colors.inputBg)
                                .border(
                                    width = if (photoLoaded) 1.dp else 0.dp,
                                    color = if (photoLoaded) dividerColor else Color.Transparent,
                                    shape = CircleShape
                                )
                                .testTag("account_hero_avatar"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!photoLoaded || normalizedPhotoUrl.isBlank() || photoFailed) {
                                ThinAccountIcon(
                                    tint = colors.headingInk.copy(alpha = 0.9f),
                                    modifier = Modifier.size(54.dp)
                                )
                            }
                            if (normalizedPhotoUrl.isNotBlank() && !photoFailed) {
                                AsyncImage(
                                    model = remember(context, normalizedPhotoUrl) {
                                        ImageRequest.Builder(context)
                                            .data(normalizedPhotoUrl)
                                            .crossfade(true)
                                            .build()
                                    },
                                    contentDescription = if (isArabic) "صورة الحساب" else "Account photo",
                                    contentScale = ContentScale.Crop,
                                    onSuccess = { photoLoaded = true },
                                    onError = {
                                        photoLoaded = false
                                        photoFailed = true
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (colors.isDark) Color(0xFF343436) else colors.surfaceHigh)
                                .border(2.dp, colors.background, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (canChangeName) Icons.Outlined.Edit else Icons.Outlined.Lock,
                                contentDescription = if (isArabic) "تعديل" else "Edit",
                                tint = colors.headingInk,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = account.email,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = fonts.latin,
                                fontSize = 14.5.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            color = colors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) { showEmailDialog = true }
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .testTag("account_edit_email_button")
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = account.displayName,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            letterSpacing = (-0.2).sp,
                            textDirection = TextDirection.Content
                        ),
                        color = colors.headingInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))
                HorizontalDivider(color = dividerColor, thickness = 0.75.dp)
                Spacer(modifier = Modifier.height(6.dp))

                // Summary / Stats rows matching screenshot 1
                ProfileNavRow(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    title = if (isArabic) {
                        "$sessionCount محادثات محفوظة حالياً"
                    } else {
                        "$sessionCount saved conversation${if (sessionCount == 1) "" else "s"}"
                    },
                    uiFont = uiFont,
                    tag = "account_saved_chats_row",
                    onClick = onClose
                )
                ProfileNavRow(
                    icon = Icons.Outlined.FavoriteBorder,
                    title = if (isArabic) {
                        "${wishlist.size} عنصر في قائمة التسوق"
                    } else {
                        "${wishlist.size} saved shopping item${if (wishlist.size == 1) "" else "s"}"
                    },
                    uiFont = uiFont,
                    tag = "account_wishlist_summary_row",
                    onClick = { showWishlistSection = !showWishlistSection }
                )
                ProfileNavRow(
                    icon = Icons.Outlined.Smartphone,
                    title = if (isArabic) {
                        "تخزين خفي خاص على جهازك"
                    } else {
                        "Private on-device storage"
                    },
                    uiFont = uiFont,
                    tag = "account_storage_row",
                    onClick = onExportAllChats
                )

                // Optional expandable wishlist items inline when tapped
                if (showWishlistSection && wishlist.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        wishlist.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ShoppingBag,
                                    contentDescription = item.title,
                                    tint = colors.muted,
                                    modifier = Modifier.size(20.dp)
                                )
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
                                        tint = colors.headingInk,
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

                Spacer(modifier = Modifier.height(14.dp))

                // Full-width soft pill "Edit name" button matching screenshot 1
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(CircleShape)
                        .background(colors.inputBg)
                        .clickable(
                            enabled = canChangeName,
                            role = Role.Button,
                            onClick = { showRenameDialog = true }
                        )
                        .padding(horizontal = 20.dp)
                        .testTag("account_edit_name_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (canChangeName) {
                            if (isArabic) "تعديل الاسم" else "Edit name"
                        } else {
                            if (isArabic) "متبقي $remainingDays يوم" else "Locked · ${remainingDays}d left"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.5.sp
                        ),
                        color = if (canChangeName) colors.headingInk else colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = if (canChangeName) Icons.Outlined.Edit else Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = if (canChangeName) colors.headingInk else colors.muted,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(19.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (canChangeName) {
                        if (isArabic) {
                            "يمكن تغيير اسم العرض مرة واحدة كل 90 يوماً (3 أشهر)."
                        } else {
                            "Display name can be changed once every 90 days (3 months)."
                        }
                    } else {
                        if (isArabic) {
                            "تعديل الاسم مقفول لمدة $remainingDays يوماً (متاح في $nextEligibleLabel)."
                        } else {
                            "Name change locked · next eligible on $nextEligibleLabel."
                        }
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = uiFont,
                        fontSize = 12.5.sp
                    ),
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(34.dp))

                // AI Training Data Section (flat unboxed list matching screenshot 2)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = if (isArabic) "بيانات تدريب الذكاء الاصطناعي" else "AI training data",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            letterSpacing = (-0.2).sp
                        ),
                        color = colors.headingInk
                    )
                    Text(
                        text = if (isArabic) "الكل متوقف افتراضياً لحماية خصوصيتك" else "All off by default to protect your privacy",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            fontSize = 13.5.sp
                        ),
                        color = colors.muted
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                val t = preferences.trainingData
                AccountFlatToggleRow(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    title = if (isArabic) "المحادثات النصية" else "Text conversations",
                    subtitle = if (isArabic) "مشاركة محتوى محادثاتك مع نماذج الذكاء الاصطناعي" else "Share your chat content with AI models",
                    checked = t.shareTextChats,
                    onCheckedChange = { onUpdateTrainingData(t.copy(shareTextChats = it)) },
                    uiFont = uiFont,
                    tag = "train_text_switch"
                )
                HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                AccountFlatToggleRow(
                    icon = Icons.Outlined.MicNone,
                    title = if (isArabic) "المحادثات الصوتية" else "Voice conversations",
                    subtitle = if (isArabic) "مشاركة أصواتك مع نماذج الذكاء الاصطناعي" else "Share voice conversations with AI models",
                    checked = t.shareVoiceChats,
                    onCheckedChange = { onUpdateTrainingData(t.copy(shareVoiceChats = it)) },
                    uiFont = uiFont,
                    tag = "train_voice_switch"
                )
                HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                AccountFlatToggleRow(
                    icon = Icons.Outlined.Code,
                    title = if (isArabic) "مقاطع الكود والمشاريع" else "Code snippets & projects",
                    subtitle = if (isArabic) "مشاركة أكوادك ومشاريعك البرمجية" else "Share code snippets and software projects",
                    checked = t.shareCodeSnippets,
                    onCheckedChange = { onUpdateTrainingData(t.copy(shareCodeSnippets = it)) },
                    uiFont = uiFont,
                    tag = "train_code_switch"
                )
                HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                AccountFlatToggleRow(
                    icon = Icons.Outlined.FolderOpen,
                    title = if (isArabic) "الملفات والصور المرفوعة" else "Uploaded files & images",
                    subtitle = if (isArabic) "استخدام ملفاتك لتحسين التجربة" else "Use your files to improve the experience",
                    checked = t.shareUploadedFiles,
                    onCheckedChange = { onUpdateTrainingData(t.copy(shareUploadedFiles = it)) },
                    uiFont = uiFont,
                    tag = "train_files_switch"
                )
                HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                AccountFlatToggleRow(
                    icon = Icons.Outlined.ShoppingBag,
                    title = if (isArabic) "تفضيلات التسوق" else "Shopping preferences",
                    subtitle = if (isArabic) "تحليل اهتماماتك واقتراحات أفضل" else "Analyze interests for better recommendations",
                    checked = t.shareShoppingSignals,
                    onCheckedChange = { onUpdateTrainingData(t.copy(shareShoppingSignals = it)) },
                    uiFont = uiFont,
                    tag = "train_shopping_switch"
                )
                HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                AccountFlatToggleRow(
                    icon = Icons.Outlined.BarChart,
                    title = if (isArabic) "إحصاءات الاستخدام المجهولة" else "Anonymous usage stats",
                    subtitle = if (isArabic) "مساعدة في تحسين الخدمة عبر بيانات إحصائية مجهولة الهوية" else "Help improve the app with anonymous feature counts",
                    checked = preferences.analyticsConsent,
                    onCheckedChange = onSetAnalyticsConsent,
                    uiFont = uiFont,
                    tag = "analytics_consent_switch"
                )

                Spacer(modifier = Modifier.height(26.dp))

                // Legal & Privacy Section (flat unboxed list matching screenshot 2)
                Text(
                    text = if (isArabic) "القانونية والخصوصية" else "Legal & privacy",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        letterSpacing = (-0.2).sp
                    ),
                    color = colors.headingInk
                )
                Spacer(modifier = Modifier.height(6.dp))
                ProfileNavRow(
                    icon = Icons.Outlined.Description,
                    title = if (isArabic) "شروط الخدمة" else "Terms of Service",
                    uiFont = uiFont,
                    tag = "account_terms_row",
                    onClick = { activeLegalDialog = "terms" }
                )
                HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                ProfileNavRow(
                    icon = Icons.Outlined.PrivacyTip,
                    title = if (isArabic) "سياسة الخصوصية" else "Privacy Policy",
                    uiFont = uiFont,
                    tag = "account_privacy_row",
                    onClick = { activeLegalDialog = "privacy" }
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Quiet flat account management rows (retaining all existing functionality)
                ProfileNavRow(
                    icon = Icons.Outlined.Email,
                    title = if (isArabic) "تحديث البريد الإلكتروني" else "Update email",
                    uiFont = uiFont,
                    tag = "account_update_email_row",
                    onClick = { showEmailDialog = true }
                )
                if (sessionCount > 0) {
                    HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                    ProfileNavRow(
                        icon = Icons.Rounded.Download,
                        title = if (isArabic) "تصدير جميع المحادثات" else "Export all chats",
                        uiFont = uiFont,
                        tag = "account_export_chats_button",
                        onClick = onExportAllChats
                    )
                    HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                    ProfileNavRow(
                        icon = Icons.Outlined.DeleteOutline,
                        title = if (isArabic) "مسح المحادثات" else "Clear chats",
                        uiFont = uiFont,
                        tint = colors.danger,
                        tag = "account_clear_sessions_button",
                        onClick = { showClearConfirm = true }
                    )
                }
                HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                ProfileNavRow(
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    title = if (isArabic) "تسجيل الخروج" else "Sign out",
                    uiFont = uiFont,
                    enabled = !isDeletingAccount,
                    tag = "account_sign_out_button",
                    onClick = onSignOut
                )
                HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                ProfileNavRow(
                    icon = Icons.Outlined.DeleteOutline,
                    title = when {
                        isDeletingAccount && isArabic -> "جارٍ حذف الحساب..."
                        isDeletingAccount -> "Deleting account..."
                        isArabic -> "حذف الحساب نهائياً"
                        else -> "Delete account"
                    },
                    uiFont = uiFont,
                    tint = colors.danger,
                    enabled = !isDeletingAccount,
                    tag = "account_delete_button",
                    onClick = { showDeleteAccountConfirm = true }
                )

                Spacer(modifier = Modifier.height(32.dp))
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
private fun ProfileNavRow(
    icon: ImageVector,
    title: String,
    uiFont: FontFamily,
    tag: String,
    onClick: () -> Unit,
    tint: Color? = null,
    enabled: Boolean = true
) {
    val colors = DuneTheme.colors
    val effectiveTint = (tint ?: colors.headingInk).let { if (enabled) it else it.copy(alpha = 0.45f) }
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 15.dp, horizontal = 2.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = effectiveTint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                letterSpacing = 0.sp
            ),
            color = effectiveTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.muted.copy(alpha = if (enabled) 0.78f else 0.35f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun AccountFlatToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    uiFont: FontFamily,
    tag: String
) {
    val colors = DuneTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = 15.dp, horizontal = 2.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.headingInk,
            modifier = Modifier.size(23.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.5.sp,
                    letterSpacing = 0.sp
                ),
                color = colors.headingInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = uiFont,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    letterSpacing = 0.sp
                ),
                color = colors.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = colors.background,
                checkedTrackColor = colors.headingInk,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = if (colors.isDark) Color(0xFFD1D5DB) else Color.White,
                uncheckedTrackColor = if (colors.isDark) Color(0xFF2E2E30) else Color(0xFFD5D7DC),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}
