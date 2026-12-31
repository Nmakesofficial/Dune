package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.model.AdsPreferences
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.ArabicFontStyle
import com.example.model.EnglishFontStyle
import com.example.model.DunePreferences
import com.example.model.ParentalControlsConfig
import com.example.model.SubscriptionPlan
import com.example.model.SystemVoiceOption
import com.example.model.VoicePace
import com.example.model.VoicePreset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.AdminViewModel
import com.example.security.ParentSecurityRoute
import com.example.security.ParentSecurityViewModel
import com.example.ui.components.parentsecurity.ParentSecurityRoot
import com.example.ui.components.parentsecurity.rememberParentSecurityTokens
import com.example.memory.AiMemoryState
import com.example.memory.MemoryCategory
import com.example.memory.MemorySettingsSubPage
import com.example.notifications.NotificationAutomation
import com.example.notifications.NotificationPreferences
import com.example.ui.theme.MomentumGreen
import com.example.ui.theme.MomentumGreenDark
import com.example.ui.theme.DuneTheme

internal enum class SettingsSubPage {
    OVERVIEW,
    APPEARANCE,
    VOICE,
    VOICE_PRIVACY,
    FONTS,
    PARENTAL,
    USAGE,
    PLANS,
    PLAN_DETAIL,
    PERMISSIONS,
    NOTIFICATIONS,
    MEMORY,
    ADS,
    ABOUT,
    ADMIN
}

@Composable
fun SettingsPage(
    preferences: DunePreferences,
    isGhostMode: Boolean,
    availableSystemVoices: List<SystemVoiceOption>,
    parentalDigestText: String,
    onClose: () -> Unit,
    onOpenVoiceMode: () -> Unit,
    onThemeModeChanged: (AppThemeMode) -> Unit,
    onLanguageChanged: (AppLanguage) -> Unit,
    onVoiceLanguageAutoChanged: (Boolean) -> Unit = {},
    onVoiceLanguageChanged: (AppLanguage) -> Unit,
    onVoicePaceChanged: (VoicePace) -> Unit = {},
    onDictationLanguageAutoChanged: (Boolean) -> Unit = {},
    onDictationLanguageChanged: (AppLanguage) -> Unit = {},
    onVoicePresetChanged: (VoicePreset) -> Unit,
    onSystemVoiceChanged: (String) -> Unit,
    onTestVoice: (AppLanguage, VoicePreset, VoicePace) -> Unit,
    onDontShareVoiceChanged: (Boolean) -> Unit,
    onAutoReadChanged: (Boolean) -> Unit,
    onAutoSendChanged: (Boolean) -> Unit,
    onToggleGhostMode: () -> Unit,
    onEnglishFontChanged: (EnglishFontStyle) -> Unit,
    onArabicFontChanged: (ArabicFontStyle) -> Unit,
    onFontScaleChanged: (Float) -> Unit,
    onUpdateParental: (ParentalControlsConfig) -> Unit,
    onShareParentalDigest: (String, String) -> Unit,
    onSelectPlan: (SubscriptionPlan) -> Unit,
    onUpdateAds: (AdsPreferences) -> Unit,
    notificationPrefs: NotificationPreferences = NotificationPreferences(),
    notificationAutomations: List<NotificationAutomation> = emptyList(),
    onUpdateNotificationPrefs: (NotificationPreferences) -> Unit = {},
    onCheckStoreFeedNow: () -> Unit = {},
    onUpsertAutomation: (NotificationAutomation) -> Unit = {},
    onToggleAutomation: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteAutomation: (String) -> Unit = {},
    onRunAutomationNow: (String) -> Unit = {},
    openNotificationsInitially: Boolean = false,
    onConsumedInitialNotificationsPage: () -> Unit = {},
    memoryState: AiMemoryState = AiMemoryState(),
    onSetMemoryEnabled: (Boolean) -> Unit = {},
    onUpsertMemory: (text: String, category: MemoryCategory, importance: Int, editingId: String?) -> Unit = { _, _, _, _ -> },
    onDeleteMemory: (String) -> Unit = {},
    onClearAllMemories: () -> Unit = {},
    securityViewModel: ParentSecurityViewModel,
    adminViewModel: AdminViewModel? = null,
    modifier: Modifier = Modifier
) {
    val securityState by securityViewModel.uiState.collectAsStateWithLifecycle()
    val adminState = adminViewModel?.uiState?.collectAsStateWithLifecycle()?.value
    var currentPage by remember {
        mutableStateOf(if (openNotificationsInitially) SettingsSubPage.NOTIFICATIONS else SettingsSubPage.OVERVIEW)
    }
    androidx.compose.runtime.LaunchedEffect(openNotificationsInitially) {
        if (openNotificationsInitially) {
            currentPage = SettingsSubPage.NOTIFICATIONS
            onConsumedInitialNotificationsPage()
        }
    }
    var selectedPlanDetail by remember { mutableStateOf(preferences.plan) }
    val handleBack: () -> Unit = {
        currentPage = when (currentPage) {
            SettingsSubPage.OVERVIEW -> {
                onClose()
                SettingsSubPage.OVERVIEW
            }
            SettingsSubPage.PARENTAL -> {
                if (securityViewModel.navigateBack()) {
                    SettingsSubPage.PARENTAL
                } else {
                    SettingsSubPage.OVERVIEW
                }
            }
            SettingsSubPage.PLAN_DETAIL -> SettingsSubPage.PLANS
            SettingsSubPage.VOICE_PRIVACY -> SettingsSubPage.VOICE
            else -> SettingsSubPage.OVERVIEW
        }
    }
    BackHandler(onBack = handleBack)

    val colors = DuneTheme.colors
    val soft = rememberSoftPremiumTokens()
    val parentTokens = rememberParentSecurityTokens()
    val fonts = DuneTheme.fonts
    val isArabic = preferences.language == AppLanguage.ARABIC
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val uiFont = if (isArabic) fonts.arabic else fonts.latin
    val context = LocalContext.current

    var hasMic by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasNotif by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasMic = granted }
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasNotif = granted }

    var activeLegalDialog by remember { mutableStateOf<String?>(null) }
    var showDigestDialog by remember { mutableStateOf(false) }

    val openAppSettings: () -> Unit = {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    val headerTitle = when (currentPage) {
        SettingsSubPage.OVERVIEW -> if (isArabic) "الإعدادات" else "Settings"
        SettingsSubPage.APPEARANCE -> if (isArabic) "المظهر واللغة" else "Appearance"
        SettingsSubPage.VOICE -> if (isArabic) "الصوت والإملاء" else "Voice and dictation"
        SettingsSubPage.VOICE_PRIVACY -> if (isArabic) "إعدادات الخصوصية" else "Privacy settings"
        SettingsSubPage.FONTS -> if (isArabic) "الخطوط" else "Fonts"
        SettingsSubPage.PARENTAL -> when (securityState.route) {
            ParentSecurityRoute.OVERVIEW -> if (isArabic) "أمان الوالدين" else "Parent Security"
            ParentSecurityRoute.SETUP_WIZARD -> if (isArabic) "إعداد أمان الوالدين" else "Parent Setup"
            ParentSecurityRoute.PAIRING -> if (isArabic) "ربط جهاز الطفل" else "Pair Child Device"
            ParentSecurityRoute.JOIN_FAMILY -> if (isArabic) "الانضمام كجهاز طفل" else "Join Family"
            ParentSecurityRoute.RULES_MANAGER -> if (isArabic) "قواعد الذكاء الاصطناعي" else "AI Safety Rules"
            ParentSecurityRoute.APPROVAL_DETAIL -> if (isArabic) "طلب موافقة حساسة" else "Approval Request"
            ParentSecurityRoute.AUDIT_LOG -> if (isArabic) "سجل التدقيق الأمني" else "Security Audit Log"
            ParentSecurityRoute.DEVICE_RECOVERY -> if (isArabic) "استبدال جهاز ولي الأمر" else "Device Recovery"
        }
        SettingsSubPage.USAGE -> if (isArabic) "الاستهلاك اليومي" else "Daily Usage"
        SettingsSubPage.PLANS -> if (isArabic) "الباقات والعروض" else "Subscription Plans"
        SettingsSubPage.PLAN_DETAIL -> planDisplayName(selectedPlanDetail, isArabic)
        SettingsSubPage.PERMISSIONS -> if (isArabic) "أذونات الهاتف" else "Permissions"
        SettingsSubPage.NOTIFICATIONS -> if (isArabic) "الإشعارات والأتمتة" else "Notifications"
        SettingsSubPage.MEMORY -> if (isArabic) "ذاكرة الذكاء الاصطناعي" else "AI Memory"
        SettingsSubPage.ADS -> if (isArabic) "الإعلانات" else "Ads Controls"
        SettingsSubPage.ABOUT -> if (isArabic) "عن التطبيق" else "About Dune"
        SettingsSubPage.ADMIN -> if (isArabic) "لوحة المشرف" else "Admin Dashboard"
    }

    val headerSubtitle = when (currentPage) {
        SettingsSubPage.OVERVIEW -> null
        SettingsSubPage.APPEARANCE -> if (isArabic) "6 مظاهر · لغتان" else "6 themes · bilingual"
        SettingsSubPage.VOICE -> null
        SettingsSubPage.VOICE_PRIVACY -> null
        SettingsSubPage.FONTS -> if (isArabic) "خطوط عربية وإنجليزية" else "English & Arabic"
        SettingsSubPage.PARENTAL -> when (securityState.route) {
            ParentSecurityRoute.OVERVIEW -> if (isArabic) "حالة الحماية" else "Protection status"
            ParentSecurityRoute.SETUP_WIZARD -> if (isArabic) "الخطوة ${securityState.setupDraft.stepIndex + 1} من 7" else "Step ${securityState.setupDraft.stepIndex + 1} of 7"
            ParentSecurityRoute.PAIRING -> if (isArabic) "رمز صالح لمرة واحدة" else "Single-use pairing"
            ParentSecurityRoute.JOIN_FAMILY -> if (isArabic) "جهاز للقراءة فقط" else "Read-only child link"
            ParentSecurityRoute.RULES_MANAGER -> if (isArabic) "قواعد ملزمة ومخصّصة" else "Mandatory & custom rules"
            ParentSecurityRoute.APPROVAL_DETAIL -> if (isArabic) "موافقة موقّعة لمرة واحدة" else "Signed one-time token"
            ParentSecurityRoute.AUDIT_LOG -> if (isArabic) "سلسلة غير قابلة للتعديل" else "Append-only hash chain"
            ParentSecurityRoute.DEVICE_RECOVERY -> if (isArabic) "إلغاء وتدوير المفاتيح" else "Revoke & rotate keys"
        }
        SettingsSubPage.USAGE -> if (isArabic) "باقة ${planDisplayName(preferences.plan, true)}" else "${preferences.plan.name} tier"
        SettingsSubPage.PLANS -> if (isArabic) "اختر باقة لعرض التفاصيل" else "Tap a plan for full details"
        SettingsSubPage.PLAN_DETAIL -> if (selectedPlanDetail.monthlyUsd == 0) {
            if (isArabic) "مجاني بالكامل" else "Free forever"
        } else {
            "$${selectedPlanDetail.monthlyUsd}/mo"
        }
        SettingsSubPage.PERMISSIONS -> if (isArabic) "صلاحيات النظام" else "System access"
        SettingsSubPage.NOTIFICATIONS -> if (isArabic) "التنبيهات والملخصات المجدولة" else "Alerts & scheduled briefings"
        SettingsSubPage.MEMORY -> if (isArabic) "تفاصيل مهمة فقط · حد صغير" else "Key details only · compact cap"
        SettingsSubPage.ADS -> if (isArabic) "الشفافية والخصوصية" else "Privacy controls"
        SettingsSubPage.ABOUT -> "v${BuildConfig.VERSION_NAME}"
        SettingsSubPage.ADMIN -> {
            val total = adminState?.users?.size ?: 0
            val pending = adminState?.pendingCount ?: 0
            if (isArabic) "$total مستخدم · $pending قيد الانتظار" else "$total users · $pending pending"
        }
    }

    val isFlatVoicePage = currentPage == SettingsSubPage.VOICE || currentPage == SettingsSubPage.VOICE_PRIVACY
    val activePageBg = when (currentPage) {
        SettingsSubPage.PARENTAL -> parentTokens.pageBackground
        SettingsSubPage.VOICE, SettingsSubPage.VOICE_PRIVACY -> colors.background
        else -> soft.sheetBg
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(activePageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("settings_fullscreen_page"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
        ) {
            if (isFlatVoicePage) {
                // Clean flat header matching the Voice and dictation reference screenshot
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = handleBack)
                            .testTag("settings_back_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isArabic) "رجوع" else "Back",
                            tint = colors.headingInk,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Normal,
                            fontSize = 21.sp,
                            letterSpacing = 0.sp
                        ),
                        color = colors.headingInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                // Centered header with circular elevated Back button & subtle subtitle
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
                            .clickable(role = Role.Button, onClick = handleBack)
                            .testTag("settings_back_button"),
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
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 19.sp,
                                letterSpacing = 0.sp
                            ),
                            color = colors.headingInk,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!headerSubtitle.isNullOrBlank()) {
                            Text(
                                text = headerSubtitle,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = if (currentPage == SettingsSubPage.ABOUT) fonts.mono else uiFont,
                                    fontSize = 11.5.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = colors.muted,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.size(48.dp))
                }
            }

            AnimatedContent(
                targetState = currentPage,
                transitionSpec = {
                    val forward = targetState != SettingsSubPage.OVERVIEW
                    val dir = if (isRtl) -1 else 1
                    if (forward) {
                        (slideInHorizontally(tween(220)) { it / 4 * dir } + fadeIn(tween(180)))
                            .togetherWith(slideOutHorizontally(tween(180)) { -it / 6 * dir } + fadeOut(tween(140)))
                    } else {
                        (slideInHorizontally(tween(220)) { -it / 4 * dir } + fadeIn(tween(180)))
                            .togetherWith(slideOutHorizontally(tween(180)) { it / 6 * dir } + fadeOut(tween(140)))
                    }
                },
                label = "settings_subpage",
                modifier = Modifier.weight(1f)
            ) { page ->
                when (page) {
                    SettingsSubPage.OVERVIEW -> SettingsOverviewContent(
                        preferences = preferences,
                        isGhostMode = isGhostMode,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        hasMic = hasMic,
                        pendingApprovalsCount = securityState.pendingApprovalsCount,
                        isVerifiedAdmin = adminState?.isVerifiedAdmin == true,
                        adminPendingUsersCount = adminState?.pendingCount ?: 0,
                        adminAccessWarning = adminState?.errorMessage,
                        memoryCountHint = if (memoryState.enabled) "${memoryState.items.size}/${memoryState.maxItems}" else if (isArabic) "متوقف" else "Off",
                        onNavigate = { currentPage = it },
                        onLanguageChanged = onLanguageChanged,
                        onToggleGhostMode = onToggleGhostMode,
                        onDontShareVoiceChanged = onDontShareVoiceChanged,
                        onAutoReadChanged = onAutoReadChanged
                    )

                    SettingsSubPage.APPEARANCE -> AppearanceSubPage(
                        preferences = preferences,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onThemeModeChanged = onThemeModeChanged,
                        onLanguageChanged = onLanguageChanged
                    )

                    SettingsSubPage.VOICE -> VoiceSubPage(
                        preferences = preferences,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onVoicePresetChanged = { preset, playPreview ->
                            onVoicePresetChanged(preset)
                            if (playPreview) {
                                onTestVoice(
                                    preferences.resolvedVoiceLanguage(),
                                    preset,
                                    preferences.voicePace
                                )
                            }
                        },
                        onVoiceLanguageAutoChanged = onVoiceLanguageAutoChanged,
                        onVoiceLanguageChanged = onVoiceLanguageChanged,
                        onVoicePaceChanged = onVoicePaceChanged,
                        onDictationLanguageAutoChanged = onDictationLanguageAutoChanged,
                        onDictationLanguageChanged = onDictationLanguageChanged,
                        onOpenPrivacySettings = { currentPage = SettingsSubPage.VOICE_PRIVACY }
                    )

                    SettingsSubPage.VOICE_PRIVACY -> VoicePrivacySubPage(
                        preferences = preferences,
                        isGhostMode = isGhostMode,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onDontShareVoiceChanged = onDontShareVoiceChanged,
                        onAutoReadChanged = onAutoReadChanged,
                        onAutoSendChanged = onAutoSendChanged,
                        onToggleGhostMode = onToggleGhostMode
                    )

                    SettingsSubPage.FONTS -> FontsSubPage(
                        preferences = preferences,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onEnglishFontChanged = onEnglishFontChanged,
                        onArabicFontChanged = onArabicFontChanged,
                        onFontScaleChanged = onFontScaleChanged
                    )

                    SettingsSubPage.PARENTAL -> ParentSecurityRoot(
                        securityViewModel = securityViewModel,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onOpenDigest = { showDigestDialog = true },
                        onSyncLegacyMirror = { enabled, parentEmail ->
                            val current = preferences.parental
                            if (current.enabled != enabled || current.parentEmail != parentEmail) {
                                onUpdateParental(
                                    current.copy(
                                        enabled = enabled,
                                        parentEmail = parentEmail
                                    )
                                )
                            }
                        }
                    )

                    SettingsSubPage.USAGE -> DailyUsageSubPage(
                        preferences = preferences,
                        isArabic = isArabic,
                        uiFont = uiFont
                    )

                    SettingsSubPage.PLANS -> PlansMenuSubPage(
                        activePlan = preferences.plan,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onOpenPlanDetail = { tier ->
                            selectedPlanDetail = tier
                            currentPage = SettingsSubPage.PLAN_DETAIL
                        }
                    )

                    SettingsSubPage.PLAN_DETAIL -> PlanDetailSubPage(
                        plan = selectedPlanDetail,
                        isActive = preferences.plan == selectedPlanDetail,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onSelectPlan = { onSelectPlan(selectedPlanDetail) }
                    )

                    SettingsSubPage.PERMISSIONS -> PermissionsSubPage(
                        hasMic = hasMic,
                        hasNotif = hasNotif,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onRequestMic = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onRequestNotifications = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openAppSettings()
                            }
                        },
                        onOpenAppSettings = openAppSettings
                    )

                    SettingsSubPage.NOTIFICATIONS -> NotificationsSettingsSubPage(
                        notificationPrefs = notificationPrefs,
                        automations = notificationAutomations,
                        connectedStoreName = preferences.connectedStoreName,
                        connectedStoreUrl = preferences.connectedStoreUrl,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onUpdatePrefs = onUpdateNotificationPrefs,
                        onCheckStoreFeedNow = onCheckStoreFeedNow,
                        onUpsertAutomation = onUpsertAutomation,
                        onToggleAutomation = onToggleAutomation,
                        onDeleteAutomation = onDeleteAutomation,
                        onRunAutomationNow = onRunAutomationNow,
                        onOpenAppSettings = openAppSettings
                    )

                    SettingsSubPage.MEMORY -> MemorySettingsSubPage(
                        memoryState = memoryState,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onToggleEnabled = onSetMemoryEnabled,
                        onSaveMemory = onUpsertMemory,
                        onDeleteMemory = onDeleteMemory,
                        onClearAll = onClearAllMemories
                    )

                    SettingsSubPage.ADS -> AdsSubPage(
                        preferences = preferences,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onUpdateAds = onUpdateAds
                    )

                    SettingsSubPage.ABOUT -> AboutSubPage(
                        isArabic = isArabic,
                        uiFont = uiFont,
                        onOpenTerms = { activeLegalDialog = "terms" },
                        onOpenPrivacy = { activeLegalDialog = "privacy" }
                    )

                    SettingsSubPage.ADMIN -> if (adminViewModel != null) {
                        AdminDashboardSubPage(
                            adminViewModel = adminViewModel,
                            isArabic = isArabic,
                            uiFont = uiFont
                        )
                    }

                }
            }
        }
    }

    if (showDigestDialog) {
        AlertDialog(
            onDismissRequest = { showDigestDialog = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = if (isArabic) "ملخص متابعة الأطفال" else "Kids Conversation Digest",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Text(
                    text = parentalDigestText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = uiFont,
                        textDirection = TextDirection.Content,
                        lineHeight = 19.sp
                    ),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDigestDialog = false
                        onShareParentalDigest(preferences.parental.parentEmail, parentalDigestText)
                    }
                ) {
                    Text(if (isArabic) "إرسال / مشاركة" else "Send / Share", fontFamily = uiFont)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDigestDialog = false }) {
                    Text(if (isArabic) "إغلاق" else "Close", fontFamily = uiFont)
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
private fun SettingsOverviewContent(
    preferences: DunePreferences,
    isGhostMode: Boolean,
    isArabic: Boolean,
    uiFont: FontFamily,
    hasMic: Boolean,
    pendingApprovalsCount: Int,
    isVerifiedAdmin: Boolean,
    adminPendingUsersCount: Int,
    adminAccessWarning: String?,
    memoryCountHint: String = "",
    onNavigate: (SettingsSubPage) -> Unit,
    onLanguageChanged: (AppLanguage) -> Unit,
    onToggleGhostMode: () -> Unit,
    onDontShareVoiceChanged: (Boolean) -> Unit,
    onAutoReadChanged: (Boolean) -> Unit
) {
    val fonts = DuneTheme.fonts
    val themeShort = themeDisplayLabel(preferences.themeMode, isArabic)
    val voicePresetShort = when (preferences.voicePreset) {
        VoicePreset.WARM -> if (isArabic) "دافئ" else "Warm"
        VoicePreset.CLEAR -> if (isArabic) "واضح" else "Clear"
        VoicePreset.CALM -> if (isArabic) "هادئ" else "Calm"
        VoicePreset.DEEP -> if (isArabic) "عميق" else "Deep"
    }
    val planShort = when (preferences.plan) {
        SubscriptionPlan.FREE -> if (isArabic) "مجاني" else "Free"
        SubscriptionPlan.STUDENT -> if (isArabic) "طالب" else "Student"
        SubscriptionPlan.MEDIUM -> if (isArabic) "متوسط" else "Medium"
        SubscriptionPlan.PRO -> "Pro"
        SubscriptionPlan.MAX -> "Max"
    }
    val fontHint = if (isArabic) {
        when (preferences.arabicFont) {
            ArabicFontStyle.IBM_PLEX_ARABIC -> "IBM Plex"
            ArabicFontStyle.DEFAULT -> "كايرو"
            ArabicFontStyle.CLASSICAL_NASKH -> "أميري"
            ArabicFontStyle.MODERN_TAJAWAL -> "تجوّل"
            ArabicFontStyle.ALMARAI -> "المرعى"
            ArabicFontStyle.READEX_PRO -> "ريدكس"
            ArabicFontStyle.NOTO_KUFI -> "كوفي"
            ArabicFontStyle.ALEXANDRIA -> "الإسكندرية"
        }
    } else {
        when (preferences.englishFont) {
            EnglishFontStyle.DEFAULT -> "Inter"
            EnglishFontStyle.EDITORIAL_SERIF -> "Lora"
            EnglishFontStyle.GEOMETRIC_SANS -> "Space"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        if (!isVerifiedAdmin && !adminAccessWarning.isNullOrBlank()) {
            Text(
                text = adminAccessWarning,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
            )
        }
        // Quick segmented Language pill (inspired by Rus | Eng mockup)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "عام" else "General",
                uiFont = uiFont
            )
            SettingsGroupedCard {
                SettingsNavRow(
                    icon = Icons.Outlined.Palette,
                    title = if (isArabic) "المظهر والثيمات" else "Appearance",
                    trailingHint = themeShort,
                    uiFont = uiFont,
                    tag = "settings_nav_appearance",
                    onClick = { onNavigate(SettingsSubPage.APPEARANCE) }
                )
                SettingsInsetDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconTile(icon = Icons.Outlined.Translate)
                        Text(
                            text = if (isArabic) "لغة الواجهة" else "Language",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.5.sp,
                                letterSpacing = 0.sp
                            ),
                            color = DuneTheme.colors.headingInk
                        )
                    }
                    SettingsSegmentedTwoOption(
                        leftLabel = "English",
                        leftFont = fonts.latin,
                        rightLabel = "العربية",
                        rightFont = fonts.arabic,
                        isLeftSelected = preferences.language == AppLanguage.ENGLISH,
                        onSelectLeft = { onLanguageChanged(AppLanguage.ENGLISH) },
                        onSelectRight = { onLanguageChanged(AppLanguage.ARABIC) },
                        leftTag = "app_lang_en",
                        rightTag = "app_lang_ar"
                    )
                }
                SettingsInsetDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.FontDownload,
                    title = if (isArabic) "الخطوط" else "Fonts",
                    trailingHint = fontHint,
                    uiFont = uiFont,
                    tag = "settings_nav_fonts",
                    onClick = { onNavigate(SettingsSubPage.FONTS) }
                )
            }
        }

        // Voice & Audio
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "الصوت" else "Voice & Audio",
                uiFont = uiFont
            )
            SettingsGroupedCard {
                SettingsNavRow(
                    icon = Icons.Outlined.RecordVoiceOver,
                    title = if (isArabic) "الصوت والإملاء" else "Voice and dictation",
                    trailingHint = "$voicePresetShort · ${if (preferences.voiceLanguageAuto) (if (isArabic) "تلقائي" else "Auto") else preferences.voiceLanguage.code.uppercase()}",
                    uiFont = uiFont,
                    tag = "settings_nav_voice",
                    onClick = { onNavigate(SettingsSubPage.VOICE) }
                )
                SettingsInsetDivider()
                SettingsIconToggleRow(
                    icon = Icons.AutoMirrored.Outlined.VolumeUp,
                    title = if (isArabic) "قراءة الردود تلقائياً" else "Auto-read replies",
                    checked = preferences.autoReadVoiceReplies,
                    onCheckedChange = onAutoReadChanged,
                    uiFont = uiFont,
                    tag = "settings_auto_read_switch"
                )
                SettingsInsetDivider()
                SettingsIconToggleRow(
                    icon = Icons.Outlined.Lock,
                    title = if (isArabic) "خصوصية الصوت" else "Don't share voice",
                    subtitle = if (isArabic) "عدم استخدام الصوت في التدريب" else "Exclude voice from training",
                    checked = preferences.dontShareVoiceConversations,
                    onCheckedChange = onDontShareVoiceChanged,
                    uiFont = uiFont,
                    tag = "settings_dont_share_voice_switch"
                )
            }
        }

        // Security & Safety (mirrors Seva Kogaev "Security" card with crisp green toggle!)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "الأمان والخصوصية" else "Security",
                uiFont = uiFont
            )
            SettingsGroupedCard {
                SettingsIconToggleRow(
                    icon = Icons.Outlined.VisibilityOff,
                    title = if (isArabic) "وضع الشبح" else "Ghost mode",
                    subtitle = if (isArabic) "محادثة مؤقتة لا تُحفظ" else "Ephemeral unlogged chat",
                    checked = isGhostMode,
                    onCheckedChange = { onToggleGhostMode() },
                    uiFont = uiFont,
                    tag = "settings_ghost_switch"
                )
                SettingsInsetDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.FamilyRestroom,
                    title = if (isArabic) "أمان الوالدين" else "Parent security",
                    trailingHint = when {
                        pendingApprovalsCount > 0 -> if (isArabic) "$pendingApprovalsCount بانتظار الموافقة" else "$pendingApprovalsCount pending"
                        preferences.parental.enabled -> if (isArabic) "مفعّل" else "Active"
                        else -> if (isArabic) "حالة الحماية" else "Status"
                    },
                    uiFont = uiFont,
                    tag = "settings_nav_parental",
                    onClick = { onNavigate(SettingsSubPage.PARENTAL) }
                )
                SettingsInsetDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.Security,
                    title = if (isArabic) "أذونات الهاتف" else "Permissions",
                    trailingHint = if (hasMic) {
                        if (isArabic) "مكتملة" else "Ready"
                    } else {
                        if (isArabic) "الميكروفون" else "Mic off"
                    },
                    uiFont = uiFont,
                    tag = "settings_nav_permissions",
                    onClick = { onNavigate(SettingsSubPage.PERMISSIONS) }
                )
            }
        }

        // Usage & Plan
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "الاستخدام والباقة" else "Usage & Plan",
                uiFont = uiFont
            )
            SettingsGroupedCard {
                SettingsNavRow(
                    icon = Icons.Outlined.Speed,
                    title = if (isArabic) "الاستهلاك اليومي" else "Daily usage",
                    trailingHint = "${preferences.usage.messagesToday}/${preferences.plan.dailyMessages}",
                    trailingIsLtr = true,
                    uiFont = uiFont,
                    tag = "settings_nav_usage_plans",
                    onClick = { onNavigate(SettingsSubPage.USAGE) }
                )
                SettingsInsetDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.WorkspacePremium,
                    title = if (isArabic) "الباقات والعروض" else "Subscription plans",
                    trailingHint = planShort,
                    uiFont = uiFont,
                    tag = "settings_nav_plans",
                    onClick = { onNavigate(SettingsSubPage.PLANS) }
                )
            }
        }

        // Preferences & Info
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "التفضيلات والمعلومات" else "More",
                uiFont = uiFont
            )
            SettingsGroupedCard {
                SettingsNavRow(
                    icon = Icons.Outlined.NotificationsNone,
                    title = if (isArabic) "الإشعارات والأتمتة" else "Notifications & automations",
                    uiFont = uiFont,
                    tag = "settings_nav_notifications",
                    onClick = { onNavigate(SettingsSubPage.NOTIFICATIONS) }
                )
                SettingsInsetDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.Psychology,
                    title = if (isArabic) "ذاكرة الذكاء الاصطناعي" else "AI Memory",
                    trailingHint = memoryCountHint,
                    uiFont = uiFont,
                    tag = "settings_nav_memory",
                    onClick = { onNavigate(SettingsSubPage.MEMORY) }
                )
                SettingsInsetDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.Campaign,
                    title = if (isArabic) "التحكم في الإعلانات" else "Ads controls",
                    uiFont = uiFont,
                    tag = "settings_nav_ads",
                    onClick = { onNavigate(SettingsSubPage.ADS) }
                )
                SettingsInsetDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.Info,
                    title = if (isArabic) "عن تطبيق Dune" else "About Dune",
                    trailingHint = "v${BuildConfig.VERSION_NAME}",
                    trailingIsLtr = true,
                    uiFont = uiFont,
                    tag = "settings_nav_about",
                    onClick = { onNavigate(SettingsSubPage.ABOUT) }
                )
            }
        }

        if (isVerifiedAdmin) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsGroupLabel(
                    text = if (isArabic) "الإدارة" else "Admin",
                    uiFont = uiFont
                )
                SettingsGroupedCard {
                    SettingsNavRow(
                        icon = Icons.Outlined.AdminPanelSettings,
                        title = if (isArabic) "لوحة إدارة المستخدمين" else "User approvals",
                        trailingHint = if (adminPendingUsersCount > 0) {
                            if (isArabic) "$adminPendingUsersCount بانتظار القبول" else "$adminPendingUsersCount pending"
                        } else {
                            if (isArabic) "المشرف" else "Admin"
                        },
                        uiFont = uiFont,
                        tag = "settings_nav_admin",
                        onClick = { onNavigate(SettingsSubPage.ADMIN) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
internal fun SettingsGroupLabel(
    text: String,
    uiFont: FontFamily,
    subtitle: String? = null
) {
    val colors = DuneTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = text,
            modifier = Modifier.requiredWidth(IntrinsicSize.Max),
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp,
                letterSpacing = 0.sp
            ),
            color = colors.headingInk
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = uiFont,
                    fontSize = 12.sp,
                    letterSpacing = 0.sp
                ),
                color = colors.muted
            )
        }
    }
}

@Composable
internal fun SettingsGroupedCard(
    modifier: Modifier = Modifier,
    verticalPadding: Dp = 6.dp,
    content: @Composable () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 26.dp,
                backgroundColor = soft.cardSurface,
                elevation = soft.cardShadow
            )
            .padding(vertical = verticalPadding)
    ) {
        content()
    }
}

@Composable
internal fun SettingsIconTile(
    icon: ImageVector,
    tint: Color = Color.Unspecified
) {
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val isDanger = tint == colors.danger
    val resolvedTint = if (isDanger) colors.danger else soft.inkPrimary
    val tileBg = if (isDanger) {
        colors.danger.copy(alpha = if (soft.isDark) 0.16f else 0.10f)
    } else {
        soft.iconWell
    }
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tileBg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = resolvedTint,
            modifier = Modifier.size(18.5.dp)
        )
    }
}

@Composable
internal fun SettingsInsetDivider(startInset: Dp = 64.dp, endInset: Dp = 16.dp) {
    val soft = rememberSoftPremiumTokens()
    HorizontalDivider(
        color = soft.divider,
        thickness = 0.6.dp,
        modifier = Modifier.padding(start = startInset, end = endInset)
    )
}

@Composable
internal fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    uiFont: FontFamily,
    onClick: () -> Unit,
    trailingHint: String? = null,
    trailingIsLtr: Boolean = false,
    tag: String = ""
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .let { if (tag.isNotEmpty()) it.testTag(tag) else it },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIconTile(icon = icon)
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.Medium,
                fontSize = 14.5.sp,
                letterSpacing = 0.sp
            ),
            color = colors.headingInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!trailingHint.isNullOrBlank()) {
            Text(
                text = trailingHint,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = if (trailingIsLtr) fonts.mono else uiFont,
                    fontSize = if (trailingIsLtr) 11.5.sp else 12.5.sp,
                    letterSpacing = 0.sp,
                    textDirection = if (trailingIsLtr) TextDirection.Ltr else TextDirection.Content
                ),
                color = colors.muted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.muted.copy(alpha = 0.65f),
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
internal fun SettingsIconToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    uiFont: FontFamily,
    tag: String,
    subtitle: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIconTile(icon = icon)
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
internal fun SettingsSegmentedTwoOption(
    leftLabel: String,
    leftFont: FontFamily,
    rightLabel: String,
    rightFont: FontFamily,
    isLeftSelected: Boolean,
    onSelectLeft: () -> Unit,
    onSelectRight: () -> Unit,
    leftTag: String = "",
    rightTag: String = ""
) {
    val soft = rememberSoftPremiumTokens()
    val trackBg = soft.subtleFill
    val activeBg = if (soft.isDark) soft.primaryBg else soft.cardSurface
    val activeInk = if (soft.isDark) soft.primaryInk else soft.inkPrimary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(trackBg)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .then(
                    if (isLeftSelected) {
                        Modifier.softPremiumSurface(
                            tokens = soft,
                            cornerRadius = 12.dp,
                            backgroundColor = activeBg,
                            elevation = if (soft.isDark) 0.dp else 2.dp
                        )
                    } else {
                        Modifier.clip(RoundedCornerShape(12.dp))
                    }
                )
                .clickable(role = Role.RadioButton, onClick = onSelectLeft)
                .padding(vertical = 10.dp)
                .let { if (leftTag.isNotEmpty()) it.testTag(leftTag) else it },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = leftLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = leftFont,
                    fontWeight = if (isLeftSelected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 13.5.sp,
                    letterSpacing = 0.sp
                ),
                color = if (isLeftSelected) activeInk else soft.inkMuted,
                maxLines = 1,
                softWrap = false
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .then(
                    if (!isLeftSelected) {
                        Modifier.softPremiumSurface(
                            tokens = soft,
                            cornerRadius = 12.dp,
                            backgroundColor = activeBg,
                            elevation = if (soft.isDark) 0.dp else 2.dp
                        )
                    } else {
                        Modifier.clip(RoundedCornerShape(12.dp))
                    }
                )
                .clickable(role = Role.RadioButton, onClick = onSelectRight)
                .padding(vertical = 10.dp)
                .let { if (rightTag.isNotEmpty()) it.testTag(rightTag) else it },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rightLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = rightFont,
                    fontWeight = if (!isLeftSelected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 13.5.sp,
                    letterSpacing = 0.sp
                ),
                color = if (!isLeftSelected) activeInk else soft.inkMuted,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun SettingsToggleItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    uiFont: FontFamily,
    subtitle: String? = null,
    tag: String = ""
) {
    val colors = DuneTheme.colors
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.5.sp,
                    letterSpacing = 0.sp
                ),
                color = colors.headingInk
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = uiFont,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.sp
                    ),
                    color = colors.muted
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier,
            colors = SwitchDefaults.colors(
                checkedThumbColor = if (colors.isDark) Color(0xFF0A140D) else Color.White,
                checkedTrackColor = if (colors.isDark) MomentumGreen else MomentumGreenDark,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = if (colors.isDark) colors.muted else Color.White,
                uncheckedTrackColor = colors.controlFill,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

internal fun themeDisplayLabel(mode: AppThemeMode, isArabic: Boolean): String = when (mode) {
    AppThemeMode.DARK -> if (isArabic) "داكن" else "Dark"
    AppThemeMode.PURE_BLACK -> if (isArabic) "أسود خالص" else "Pure Black"
    AppThemeMode.CHARCOAL -> if (isArabic) "فحمي" else "Charcoal"
    AppThemeMode.LIGHT -> if (isArabic) "فاتح" else "Light"
    AppThemeMode.PURE_WHITE -> if (isArabic) "أبيض خالص" else "Pure White"
    AppThemeMode.SYSTEM -> if (isArabic) "النظام" else "System"
}

@Composable
internal fun LegalPolicyDialog(
    isTerms: Boolean,
    isArabic: Boolean,
    onDismiss: () -> Unit
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val uiFont = if (isArabic) fonts.arabic else fonts.latin
    val title = when {
        isTerms && isArabic -> "شروط الخدمة"
        isTerms -> "Terms of Service"
        isArabic -> "سياسة الخصوصية"
        else -> "Privacy Policy"
    }
    val body = when {
        isTerms && isArabic -> """
            1. يقدم Dune مساعداً ذكياً عبر Firebase AI Logic (Gemini) مع حفظ تفضيلاتك ومسوداتك على جهازك، واستخدام Firebase Auth وCloud Firestore للمصادقة وسجلات أمان العائلة وموافقة الحسابات.
            2. المعاينات التحليلية للأسهم والأسواق (عبر Yahoo Finance) والأوراق العلمية (عبر ويكيبيديا) مخصّصة للمعلومات والتعلّم وليست استشارة مالية أو طبية أو قانونية.
            3. روابط المتاجر الخارجية (مثل Amazon وASOS وNoon) وروابط المورّدين تنقلك إلى مواقعها الرسمية حيث يخضع الشراء لحسابك وشروط تلك المنصات. لا يعالج Dune عمليات دفع أو بطاقات ائتمان داخل التطبيق.
            4. يُسمح بتغيير اسم الحساب مرة واحدة كل 3 أشهر (90 يوماً) للحفاظ على ثبات ملفك الشخصي ومحادثاتك.
        """.trimIndent()
        isTerms -> """
            1. Dune provides AI assistance via Firebase AI Logic (Gemini) while keeping preferences and drafts on your device, and uses Firebase Auth and Cloud Firestore for Google Sign-In, account approvals, and family safety policies.
            2. Market charts & momentum commentary (from Yahoo Finance) and scientific specimen lookups (from Wikipedia) are provided for informational and educational use only — not financial, legal, or medical advice.
            3. External store links (Amazon, ASOS, Noon) and supplier links open official third-party websites where any purchase happens under your account and that retailer's terms. Dune never processes payments or stores credit card numbers inside the app.
            4. Account display name updates are limited to once every 3 months (90 days) to keep your profile and conversations consistent.
        """.trimIndent()
        isArabic -> """
            1. عند تسجيل الدخول عبر Google، تُستخدم خدمة Firebase Authentication وسحابة Cloud Firestore لإدارة حالة الحساب وسياسات الأمان العائلية، مع حماية الواجهة عبر Firebase App Check وتقارير الأعطال غير الشخصية في إصدار الإطلاق عبر Crashlytics.
            2. تُحفظ تفضيلاتك وقائمة المفضلة وخطوطك على جهازك عبر Android DataStore. عند تفعيل «عدم مشاركة محادثاتي الصوتية»، تبقى محادثاتك الصوتية خاصة ومستبعدة من تفضيلات التدريب.
            3. لا يطلب التطبيق أذونات تخزين واسعة؛ يعتمد على منتقي الصور الرسمي من أندرويد وإطار SAF لتصدير ملفات ZIP وMarkdown وPNG باختيارك الصريح.
            4. يمكنك في أي وقت تصدير جميع محادثاتك، أو مسح المحادثات المحلية، أو حذف حسابك نهائياً من صفحة الحساب.
        """.trimIndent()
        else -> """
            1. When you sign in with Google, Dune uses Firebase Authentication and Cloud Firestore for account approval and family security controls, protected by Firebase App Check and release-only Crashlytics diagnostics.
            2. Your preferences, wishlist, fonts, and chat drafts are stored locally on your device using Android DataStore. When "Don't share my voice conversation" is enabled, voice transcripts stay private and excluded from AI training preferences.
            3. Dune never requests broad storage permissions; it uses Android's zero-permission Photo Picker for images and Storage Access Framework (SAF) when you explicitly download ZIP, code, Markdown, or PNG files.
            4. You can export conversations, clear local chats, or permanently delete your account anytime from the Account page.
        """.trimIndent()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = uiFont,
                    lineHeight = 20.sp,
                    textDirection = TextDirection.Content
                ),
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isArabic) "إغلاق" else "Close", fontFamily = uiFont)
            }
        }
    )
}
