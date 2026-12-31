package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notifications.AppNotificationManager
import com.example.notifications.AutomationFrequency
import com.example.notifications.AutomationType
import com.example.notifications.NotificationAutomation
import com.example.notifications.NotificationPreferences
import com.example.ui.theme.DuneTheme
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationsSettingsSubPage(
    notificationPrefs: NotificationPreferences,
    automations: List<NotificationAutomation>,
    connectedStoreName: String,
    connectedStoreUrl: String,
    isArabic: Boolean,
    uiFont: FontFamily,
    onUpdatePrefs: (NotificationPreferences) -> Unit,
    onCheckStoreFeedNow: () -> Unit,
    onUpsertAutomation: (NotificationAutomation) -> Unit,
    onToggleAutomation: (String, Boolean) -> Unit,
    onDeleteAutomation: (String) -> Unit,
    onRunAutomationNow: (String) -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val context = LocalContext.current
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors

    var hasNotifPerm by remember {
        mutableStateOf(AppNotificationManager.hasNotificationPermission(context))
    }
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        hasNotifPerm = AppNotificationManager.hasNotificationPermission(context)
    }

    var feedUrlDraft by remember(notificationPrefs.storeFeedUrl) {
        mutableStateOf(notificationPrefs.storeFeedUrl.ifBlank { "" })
    }
    var feedNameDraft by remember(notificationPrefs.storeFeedName) {
        mutableStateOf(notificationPrefs.storeFeedName.ifBlank { connectedStoreName })
    }
    var urlError by remember { mutableStateOf<String?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .testTag("settings_notifications_page"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Permission banner card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 24.dp,
                    backgroundColor = soft.cardSurface,
                    elevation = soft.cardShadow
                )
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SoftPremiumIconWell(
                size = 44.dp,
                cornerRadius = 14.dp,
                highlighted = hasNotifPerm
            ) {
                Icon(
                    imageVector = if (hasNotifPerm) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                    contentDescription = null,
                    tint = if (hasNotifPerm) soft.primaryInk else soft.inkPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (hasNotifPerm) {
                        if (isArabic) "الإشعارات مفعّلة" else "Notifications enabled"
                    } else {
                        if (isArabic) "الإشعارات متوقفة" else "Notifications off"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ),
                    color = soft.inkPrimary
                )
                Text(
                    text = if (hasNotifPerm) {
                        if (isArabic) "تصلك التنبيهات عند خروجك من التطبيق أو في مواعيدك المجدولة." else "Delivered only when you're away or on schedule."
                    } else {
                        if (isArabic) "اسمح بالإشعارات لتصلك الإجابات الجاهزة والملخصات المجدولة." else "Allow notifications for ready replies and briefings."
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                    color = soft.inkMuted
                )
            }
            if (!hasNotifPerm) {
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onOpenAppSettings()
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("notif_enable_permission_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = if (isArabic) "تفعيل" else "Enable",
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // Answer ready alerts
        SettingsGroupLabel(
            text = if (isArabic) "تنبيهات المحادثة" else "Conversation alerts",
            uiFont = uiFont
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 24.dp,
                    backgroundColor = soft.cardSurface,
                    elevation = soft.cardShadow
                )
                .clickable {
                    onUpdatePrefs(notificationPrefs.copy(answerReadyEnabled = !notificationPrefs.answerReadyEnabled))
                }
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("notif_answer_ready_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isArabic) "إشعار عند جاهزية الإجابة" else "Answer ready alerts",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ),
                    color = soft.inkPrimary
                )
                Text(
                    text = if (isArabic) "يُرسل فقط عندما تكون خارج التطبيق — أبداً أثناء استخدامك له." else "Only when you're not in the app — never while you're viewing Dune.",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                    color = soft.inkMuted
                )
            }
            Switch(
                checked = notificationPrefs.answerReadyEnabled,
                onCheckedChange = {
                    onUpdatePrefs(notificationPrefs.copy(answerReadyEnabled = it))
                },
                modifier = Modifier.testTag("notif_answer_ready_switch")
            )
        }

        // Store / official website updates (strictly opt-in)
        SettingsGroupLabel(
            text = if (isArabic) "تحديثات المتجر والموقع الرسمي (اختياري)" else "Store & official website updates (opt-in)",
            uiFont = uiFont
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SoftPremiumIconWell(
                    size = 40.dp,
                    cornerRadius = 12.dp,
                    highlighted = notificationPrefs.storeUpdatesEnabled
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Storefront,
                        contentDescription = null,
                        tint = if (notificationPrefs.storeUpdatesEnabled) soft.primaryInk else soft.inkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "إعلانات وعروض الموقع" else "Website announcements & offers",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp
                        ),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = if (isArabic) "يجلب فقط من رابط HTTPS الذي تقدّمه (RSS / Atom / JSON)." else "Polls only an HTTPS feed URL you provide (RSS / Atom / JSON).",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                        color = soft.inkMuted
                    )
                }
                Switch(
                    checked = notificationPrefs.storeUpdatesEnabled,
                    onCheckedChange = { enabled ->
                        val cleanUrl = feedUrlDraft.trim()
                        if (enabled && !cleanUrl.startsWith("https://")) {
                            urlError = if (isArabic) {
                                "أدخل رابط HTTPS صالح أولاً."
                            } else {
                                "Enter a valid HTTPS feed URL first."
                            }
                        } else {
                            urlError = null
                            onUpdatePrefs(
                                notificationPrefs.copy(
                                    storeUpdatesEnabled = enabled,
                                    storeFeedUrl = cleanUrl,
                                    storeFeedName = feedNameDraft.trim()
                                )
                            )
                        }
                    },
                    modifier = Modifier.testTag("notif_store_updates_switch")
                )
            }

            OutlinedTextField(
                value = feedNameDraft,
                onValueChange = { feedNameDraft = it },
                label = { Text(if (isArabic) "اسم المتجر أو الموقع" else "Store or website name", fontFamily = uiFont) },
                placeholder = { Text(if (isArabic) "مثال: متجري الرسمي" else "e.g. Official Store", fontFamily = uiFont) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notif_store_name_input")
            )
            OutlinedTextField(
                value = feedUrlDraft,
                onValueChange = {
                    feedUrlDraft = it
                    urlError = null
                },
                label = { Text(if (isArabic) "رابط التحديثات (HTTPS)" else "Feed URL (HTTPS)", fontFamily = uiFont) },
                placeholder = {
                    Text(
                        connectedStoreUrl.takeIf { it.startsWith("https://") } ?: "https://example.com/feed.xml",
                        fontFamily = uiFont
                    )
                },
                isError = urlError != null,
                supportingText = urlError?.let { err -> { Text(err, fontFamily = uiFont) } },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notif_store_url_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val cleanUrl = feedUrlDraft.trim()
                        if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://")) {
                            urlError = if (isArabic) {
                                "يجب أن يبدأ الرابط بـ https://"
                            } else {
                                "URL must start with https://"
                            }
                            return@OutlinedButton
                        }
                        urlError = null
                        onUpdatePrefs(
                            notificationPrefs.copy(
                                storeFeedUrl = cleanUrl,
                                storeFeedName = feedNameDraft.trim(),
                                storeUpdatesEnabled = cleanUrl.startsWith("https://") && notificationPrefs.storeUpdatesEnabled
                            )
                        )
                        if (cleanUrl.startsWith("https://")) {
                            onCheckStoreFeedNow()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("notif_store_save_check_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = if (isArabic) "حفظ وفحص الآن" else "Save & check now",
                        fontFamily = uiFont,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Scheduled automations
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SettingsGroupLabel(
                text = if (isArabic) "الأتمتة المجدولة" else "Scheduled automations",
                uiFont = uiFont
            )
            TextButton(
                onClick = { showAddSheet = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("notif_add_automation_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(4.dp))
                Text(
                    text = if (isArabic) "جديد" else "New",
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (automations.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .softPremiumSurface(
                        tokens = soft,
                        cornerRadius = 24.dp,
                        backgroundColor = soft.cardSurface,
                        elevation = soft.cardShadow
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isArabic) "لا توجد أتمتة مجدولة بعد" else "No automations scheduled yet",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = soft.inkPrimary
                )
                Text(
                    text = if (isArabic) {
                        "جرّب أن تطلب في المحادثة: \"أرسل لي كل صباح آخر تحديثات بريدي\" أو أضف واحدة يدوياً."
                    } else {
                        "Ask in chat: \"send me every morning the last update on my email\" or tap New above."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont),
                    color = soft.inkMuted
                )
            }
        } else {
            automations.forEach { automation ->
                AutomationItemCard(
                    automation = automation,
                    isArabic = isArabic,
                    uiFont = uiFont,
                    onToggle = { enabled -> onToggleAutomation(automation.id, enabled) },
                    onRunNow = { onRunAutomationNow(automation.id) },
                    onDelete = { onDeleteAutomation(automation.id) }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showAddSheet) {
        AddAutomationBottomSheet(
            connectedStoreUrl = connectedStoreUrl,
            isArabic = isArabic,
            uiFont = uiFont,
            onDismiss = { showAddSheet = false },
            onSave = { automation ->
                onUpsertAutomation(automation)
                showAddSheet = false
            }
        )
    }
}

@Composable
private fun AutomationItemCard(
    automation: NotificationAutomation,
    isArabic: Boolean,
    uiFont: FontFamily,
    onToggle: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onDelete: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val icon = when (automation.type) {
        AutomationType.GMAIL_DAILY_SUMMARY -> Icons.Outlined.MailOutline
        AutomationType.STORE_WEBSITE_UPDATES -> Icons.Outlined.Storefront
        AutomationType.CUSTOM_WEB_BRIEFING -> Icons.Outlined.Public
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
            .padding(16.dp)
            .testTag("automation_card_${automation.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SoftPremiumIconWell(
                size = 40.dp,
                cornerRadius = 12.dp,
                highlighted = automation.enabled
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (automation.enabled) soft.primaryInk else soft.inkMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = automation.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp
                    ),
                    color = soft.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = soft.inkMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${automation.frequency.label(isArabic)} · ${automation.formattedTime()}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                        color = soft.inkMuted
                    )
                }
            }
            Switch(
                checked = automation.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("automation_toggle_${automation.id}")
            )
        }

        if (automation.lastResultSummary.isNotBlank()) {
            val formattedDate = if (automation.lastRunAtMillis > 0L) {
                remember(automation.lastRunAtMillis) {
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(automation.lastRunAtMillis))
                }
            } else ""
            Text(
                text = if (formattedDate.isNotBlank()) {
                    "$formattedDate — ${automation.lastResultSummary}"
                } else {
                    automation.lastResultSummary
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, fontSize = 12.sp),
                color = soft.inkMuted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onRunNow,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("automation_run_${automation.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(4.dp))
                Text(
                    text = if (isArabic) "تشغيل الآن" else "Run now",
                    fontFamily = uiFont,
                    fontSize = 13.sp
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("automation_delete_${automation.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = if (isArabic) "حذف الأتمتة" else "Delete automation",
                    tint = Color(0xFFDC2626),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAutomationBottomSheet(
    connectedStoreUrl: String,
    isArabic: Boolean,
    uiFont: FontFamily,
    onDismiss: () -> Unit,
    onSave: (NotificationAutomation) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedType by remember { mutableStateOf(AutomationType.GMAIL_DAILY_SUMMARY) }
    var selectedFreq by remember { mutableStateOf(AutomationFrequency.DAILY) }
    var title by remember { mutableStateOf("") }
    var promptOrUrl by remember {
        mutableStateOf(
            if (connectedStoreUrl.startsWith("https://")) connectedStoreUrl else ""
        )
    }
    var hour by remember { mutableIntStateOf(8) }
    var minute by remember { mutableIntStateOf(0) }
    var errorText by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("add_automation_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isArabic) "إضافة أتمتة جديدة" else "New automation",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold
                )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AutomationType.entries.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = {
                            selectedType = type
                            errorText = null
                            if (type == AutomationType.STORE_WEBSITE_UPDATES && promptOrUrl.isBlank() && connectedStoreUrl.startsWith("https://")) {
                                promptOrUrl = connectedStoreUrl
                            } else if (type == AutomationType.CUSTOM_WEB_BRIEFING && promptOrUrl.startsWith("https://")) {
                                promptOrUrl = ""
                            }
                        },
                        label = { Text(type.label(isArabic), fontFamily = uiFont, fontSize = 12.5.sp) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("automation_type_${type.id}")
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(if (isArabic) "العنوان (اختياري)" else "Title (optional)", fontFamily = uiFont) },
                placeholder = { Text(selectedType.label(isArabic), fontFamily = uiFont) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("automation_title_input")
            )

            if (selectedType != AutomationType.GMAIL_DAILY_SUMMARY) {
                OutlinedTextField(
                    value = promptOrUrl,
                    onValueChange = {
                        promptOrUrl = it
                        errorText = null
                    },
                    label = {
                        Text(
                            if (selectedType == AutomationType.STORE_WEBSITE_UPDATES) {
                                if (isArabic) "رابط التحديثات (HTTPS)" else "Feed URL (HTTPS)"
                            } else {
                                if (isArabic) "الموضوع أو البحث" else "Topic or search query"
                            },
                            fontFamily = uiFont
                        )
                    },
                    placeholder = {
                        Text(
                            if (selectedType == AutomationType.STORE_WEBSITE_UPDATES) {
                                "https://example.com/feed.xml"
                            } else {
                                if (isArabic) "مثال: آخر أخبار الذكاء الاصطناعي" else "e.g. Latest AI news"
                            },
                            fontFamily = uiFont
                        )
                    },
                    isError = errorText != null,
                    supportingText = errorText?.let { err -> { Text(err, fontFamily = uiFont) } },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("automation_payload_input")
                )
            }

            // Frequency chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AutomationFrequency.entries.forEach { freq ->
                    FilterChip(
                        selected = selectedFreq == freq,
                        onClick = { selectedFreq = freq },
                        label = { Text(freq.label(isArabic), fontFamily = uiFont, fontSize = 12.5.sp) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("automation_freq_${freq.id}")
                    )
                }
            }

            // Hour & minute steppers with 48.dp+ touch targets
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isArabic) "الوقت" else "Time",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { hour = (hour + 23) % 24 },
                        modifier = Modifier.testTag("automation_hour_minus")
                    ) {
                        Icon(Icons.Outlined.Remove, contentDescription = if (isArabic) "إنقاص الساعة" else "Decrease hour")
                    }
                    Text(
                        text = String.format("%02d", hour),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    IconButton(
                        onClick = { hour = (hour + 1) % 24 },
                        modifier = Modifier.testTag("automation_hour_plus")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = if (isArabic) "زيادة الساعة" else "Increase hour")
                    }
                    Text(":", style = MaterialTheme.typography.titleMedium)
                    IconButton(
                        onClick = { minute = (minute + 45) % 60 },
                        modifier = Modifier.testTag("automation_minute_minus")
                    ) {
                        Icon(Icons.Outlined.Remove, contentDescription = if (isArabic) "إنقاص الدقائق" else "Decrease minute")
                    }
                    Text(
                        text = String.format("%02d", minute),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    IconButton(
                        onClick = { minute = (minute + 15) % 60 },
                        modifier = Modifier.testTag("automation_minute_plus")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = if (isArabic) "زيادة الدقائق" else "Increase minute")
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (isArabic) "إلغاء" else "Cancel", fontFamily = uiFont)
                }
                Button(
                    onClick = {
                        val payload = promptOrUrl.trim()
                        when (selectedType) {
                            AutomationType.STORE_WEBSITE_UPDATES -> {
                                if (!payload.startsWith("https://")) {
                                    errorText = if (isArabic) {
                                        "أدخل رابط HTTPS صالح للمتجر أو الموقع."
                                    } else {
                                        "Enter a valid HTTPS store or website feed URL."
                                    }
                                    return@Button
                                }
                            }
                            AutomationType.CUSTOM_WEB_BRIEFING -> {
                                if (payload.isBlank()) {
                                    errorText = if (isArabic) {
                                        "اكتب الموضوع الذي تريد متابعته."
                                    } else {
                                        "Enter a topic or search query to track."
                                    }
                                    return@Button
                                }
                            }
                            AutomationType.GMAIL_DAILY_SUMMARY -> Unit
                        }
                        onSave(
                            NotificationAutomation(
                                title = title.trim().ifBlank { selectedType.label(isArabic) },
                                type = selectedType,
                                promptOrUrl = payload,
                                hourOfDay = hour,
                                minute = minute,
                                frequency = selectedFreq,
                                enabled = true
                            )
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("automation_save_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = if (isArabic) "حفظ وجدولة" else "Save & schedule",
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
