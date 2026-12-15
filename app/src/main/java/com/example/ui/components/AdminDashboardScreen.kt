package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.example.data.AppError
import com.example.data.TinyFishSearchService
import com.example.data.WebSearchHit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.AccountApprovalStatus
import com.example.security.AccountRole
import com.example.security.AdminUiState
import com.example.security.AdminUserFilter
import com.example.security.ImageSubscriptionPlan
import com.example.security.AdminViewModel
import com.example.security.CrashlyticsReporter
import com.example.security.UserAccountRecord
import com.example.ui.theme.DuneTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AdminPage { HOME, USERS, PENDING, IMAGES, SEARCH }

private data class PendingModerationPrompt(
    val user: UserAccountRecord,
    val targetStatus: AccountApprovalStatus
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminDashboardSubPage(
    adminViewModel: AdminViewModel,
    isArabic: Boolean,
    uiFont: FontFamily,
    modifier: Modifier = Modifier
) {
    val state by adminViewModel.uiState.collectAsStateWithLifecycle()
    val soft = rememberSoftPremiumTokens()
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val scheme = MaterialTheme.colorScheme

    var moderationPrompt by remember { mutableStateOf<PendingModerationPrompt?>(null) }
    var moderationNote by remember { mutableStateOf("") }
    var deleteCandidate by remember { mutableStateOf<UserAccountRecord?>(null) }
    var page by remember { mutableStateOf(AdminPage.HOME) }
    BackHandler(enabled = page != AdminPage.HOME) { page = AdminPage.HOME }
    LaunchedEffect(page) {
        when (page) {
            AdminPage.USERS, AdminPage.IMAGES -> adminViewModel.selectFilter(AdminUserFilter.ALL)
            AdminPage.PENDING -> adminViewModel.selectFilter(AdminUserFilter.PENDING)
            else -> Unit
        }
    }

    if (!state.isVerifiedAdmin) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .softPremiumSurface(
                        tokens = soft,
                        cornerRadius = 24.dp,
                        backgroundColor = soft.cardSurface,
                        elevation = soft.cardShadow
                    )
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.GppBad,
                    contentDescription = null,
                    tint = scheme.error,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = if (isArabic) "الوصول مقتصر على المشرف فقط" else "Administrator access only",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = soft.inkPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isArabic) {
                        "يجب تسجيل الدخول بحساب مشرف موثّق بصلاحيات الخادم (Custom Claim أو وثيقة /admins)."
                    } else {
                        "Sign in with a server-verified administrator account (admin custom claim or /admins record)."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 19.sp),
                    color = soft.inkSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    val filtered = state.filteredUsers
    val approveTint = Color(0xFF1E8E4E)
    val pendingTint = Color(0xFFC27803)
    val suspendTint = Color(0xFF3F68B5)
    val dangerTint = scheme.error

    if (page == AdminPage.HOME) {
        AdminHomePage(state, isArabic, uiFont, soft, onOpen = { page = it }, onRefresh = { adminViewModel.refreshStatus() }, modifier = modifier)
        return
    }
    if (page == AdminPage.SEARCH) {
        AdminSearchPage(isArabic, uiFont, soft, onBack = { page = AdminPage.HOME }, modifier = modifier)
        return
    }
    val pageTitle = when (page) {
        AdminPage.USERS -> if (isArabic) "المستخدمون" else "Users"
        AdminPage.PENDING -> if (isArabic) "طلبات الانتظار" else "Pending requests"
        else -> if (isArabic) "خطط الصور" else "Image plans"
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("admin_dashboard_list"),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "admin_page_header") {
            AdminPageHeader(pageTitle, state.users.size, uiFont, soft, onBack = { page = AdminPage.HOME }, onRefresh = { adminViewModel.refreshStatus() })
        }

        // Status feedback banner (success or error)
        if (!state.bannerMessage.isNullOrBlank() || !state.errorMessage.isNullOrBlank()) {
            item(key = "admin_feedback_banner") {
                val isError = !state.errorMessage.isNullOrBlank()
                val text = state.errorMessage ?: state.bannerMessage.orEmpty()
                val accent = if (isError) dangerTint else approveTint
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(accent.copy(alpha = if (soft.isDark) 0.18f else 0.10f))
                        .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            lineHeight = 18.sp
                        ),
                        color = soft.inkPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { adminViewModel.clearBanner() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("admin_dismiss_banner")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = if (isArabic) "إغلاق التنبيه" else "Dismiss notice",
                            tint = soft.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 4 KPI summary cards (2x2 row grid)
        if (page == AdminPage.USERS) item(key = "admin_kpi_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdminKpiTile(
                        label = if (isArabic) "قيد الانتظار" else "Pending",
                        count = state.pendingCount,
                        accent = pendingTint,
                        icon = Icons.Outlined.HourglassTop,
                        uiFont = uiFont,
                        monoFont = fonts.mono,
                        soft = soft,
                        onClick = { adminViewModel.selectFilter(AdminUserFilter.PENDING) },
                        tag = "admin_kpi_pending",
                        modifier = Modifier.weight(1f)
                    )
                    AdminKpiTile(
                        label = if (isArabic) "مقبول" else "Approved",
                        count = state.approvedCount,
                        accent = approveTint,
                        icon = Icons.Outlined.CheckCircle,
                        uiFont = uiFont,
                        monoFont = fonts.mono,
                        soft = soft,
                        onClick = { adminViewModel.selectFilter(AdminUserFilter.APPROVED) },
                        tag = "admin_kpi_approved",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdminKpiTile(
                        label = if (isArabic) "موقوف" else "Suspended",
                        count = state.suspendedCount,
                        accent = suspendTint,
                        icon = Icons.Outlined.PauseCircle,
                        uiFont = uiFont,
                        monoFont = fonts.mono,
                        soft = soft,
                        onClick = { adminViewModel.selectFilter(AdminUserFilter.SUSPENDED) },
                        tag = "admin_kpi_suspended",
                        modifier = Modifier.weight(1f)
                    )
                    AdminKpiTile(
                        label = if (isArabic) "محظور / مرفوض" else "Banned",
                        count = state.bannedCount,
                        accent = dangerTint,
                        icon = Icons.Outlined.Block,
                        uiFont = uiFont,
                        monoFont = fonts.mono,
                        soft = soft,
                        onClick = { adminViewModel.selectFilter(AdminUserFilter.BANNED) },
                        tag = "admin_kpi_banned",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Search input
        if (page != AdminPage.PENDING) item(key = "admin_search_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .softPremiumSurface(
                        tokens = soft,
                        cornerRadius = 18.dp,
                        backgroundColor = soft.cardSurface,
                        elevation = soft.smallShadow
                    )
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = soft.inkMuted,
                    modifier = Modifier.size(20.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp)
                ) {
                    if (state.searchQuery.isEmpty()) {
                        Text(
                            text = if (isArabic) "ابحث بالبريد أو الاسم..." else "Search by email or name...",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = uiFont,
                                fontSize = 14.sp
                            ),
                            color = soft.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = state.searchQuery,
                        onValueChange = adminViewModel::updateSearchQuery,
                        singleLine = true,
                        cursorBrush = SolidColor(soft.inkPrimary),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = uiFont,
                            fontSize = 14.sp,
                            color = soft.inkPrimary,
                            textDirection = TextDirection.Content
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_search_input")
                    )
                }
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { adminViewModel.updateSearchQuery("") },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("admin_search_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = if (isArabic) "مسح البحث" else "Clear search",
                            tint = soft.inkMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Filter chips (horizontal scroll)
        if (page == AdminPage.USERS) item(key = "admin_filter_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    AdminUserFilter.ALL to (if (isArabic) "الكل (${state.users.size})" else "All (${state.users.size})"),
                    AdminUserFilter.PENDING to (if (isArabic) "قيد الانتظار (${state.pendingCount})" else "Pending (${state.pendingCount})"),
                    AdminUserFilter.APPROVED to (if (isArabic) "مقبول (${state.approvedCount})" else "Approved (${state.approvedCount})"),
                    AdminUserFilter.SUSPENDED to (if (isArabic) "موقوف (${state.suspendedCount})" else "Suspended (${state.suspendedCount})"),
                    AdminUserFilter.BANNED to (if (isArabic) "محظور (${state.bannedCount})" else "Banned (${state.bannedCount})")
                )
                tabs.forEach { (filter, title) ->
                    val selected = state.selectedFilter == filter
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) soft.primaryBg else soft.cardSurface)
                            .border(
                                width = 1.dp,
                                color = if (selected) soft.primaryBg else soft.hairline,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable(role = Role.Tab) { adminViewModel.selectFilter(filter) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("admin_filter_${filter.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = uiFont,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 12.5.sp
                            ),
                            color = if (selected) soft.primaryInk else soft.inkSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Loading / Empty / User cards
        if (state.isLoading && state.users.isEmpty()) {
            item(key = "admin_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 42.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = soft.inkPrimary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        } else if (filtered.isEmpty()) {
            item(key = "admin_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .softPremiumSurface(
                            tokens = soft,
                            cornerRadius = 22.dp,
                            backgroundColor = soft.cardSurface,
                            elevation = soft.smallShadow
                        )
                        .padding(horizontal = 20.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = soft.inkMuted,
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        text = if (isArabic) "لا توجد حسابات مطابقة" else "No matching accounts",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = soft.inkPrimary
                    )
                    Text(
                        text = if (isArabic) {
                            "أي مستخدم جديد يسجّل الدخول بحساب Google سيظهر هنا فوراً بانتظار موافقتك."
                        } else {
                            "Any new user signing in with Google will appear here automatically awaiting your approval."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            lineHeight = 19.sp
                        ),
                        color = soft.inkSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(items = filtered, key = { it.uid }) { record ->
                val isSelfOrAdmin = record.uid == state.signedInUser?.uid || record.role == AccountRole.ADMIN
                val isBusy = state.busyUid == record.uid
                AdminUserAccountCard(
                    record = record,
                    isSelfOrAdmin = isSelfOrAdmin,
                    isBusy = isBusy,
                    showImages = page == AdminPage.IMAGES,
                    showModeration = page != AdminPage.IMAGES,
                    isArabic = isArabic,
                    uiFont = uiFont,
                    monoFont = fonts.mono,
                    soft = soft,
                    approveTint = approveTint,
                    pendingTint = pendingTint,
                    suspendTint = suspendTint,
                    dangerTint = dangerTint,
                    onApprove = {
                        adminViewModel.moderateUser(
                            record = record,
                            newStatus = AccountApprovalStatus.APPROVED,
                            note = "",
                            isArabic = isArabic
                        )
                    },
                    onPromptStatus = { status ->
                        moderationNote = record.statusNote
                        moderationPrompt = PendingModerationPrompt(record, status)
                    },
                    onRequestDelete = { deleteCandidate = record },
                    onCycleImagePlan = {
                        val next = when (record.imagePlan) {
                            ImageSubscriptionPlan.FREE -> ImageSubscriptionPlan.PRO
                            ImageSubscriptionPlan.PRO -> ImageSubscriptionPlan.MAX
                            ImageSubscriptionPlan.MAX -> ImageSubscriptionPlan.FREE
                        }
                        adminViewModel.updateImagePlan(record, next, isArabic)
                    },
                    onToggleImageAccess = { adminViewModel.setImageGenerationEnabled(record, !record.imageGenerationEnabled, isArabic) }
                )
            }
        }

        // Footer disclaimer about server-side Auth deletion
        item(key = "admin_footer_note") {
            Text(
                text = if (isArabic) {
                    "ملاحظة أمنية: مسح السجل يلغي صلاحية دخول المستخدم للتطبيق فوراً. لحذف حساب المصادقة نهائياً من Firebase Authentication يلزم استخدام لوحة Firebase أو Admin SDK على الخادم."
                } else {
                    "Security note: Removing a record immediately revokes app access. Permanently deleting the underlying Firebase Auth identity requires Firebase Console or server-side Admin SDK."
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = uiFont,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp
                ),
                color = colors.muted,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Optional reason / note dialog for Reject, Suspend, or Ban
    moderationPrompt?.let { prompt ->
        val actionTitle = when (prompt.targetStatus) {
            AccountApprovalStatus.REJECTED -> if (isArabic) "رفض الحساب" else "Reject account"
            AccountApprovalStatus.SUSPENDED -> if (isArabic) "إيقاف مؤقت" else "Suspend account"
            AccountApprovalStatus.BANNED -> if (isArabic) "منع / حظر الحساب" else "Ban account"
            AccountApprovalStatus.APPROVED -> if (isArabic) "قبول الحساب" else "Approve account"
            AccountApprovalStatus.PENDING -> if (isArabic) "إعادة للانتظار" else "Move to pending"
        }
        val confirmTint = when (prompt.targetStatus) {
            AccountApprovalStatus.BANNED, AccountApprovalStatus.REJECTED -> dangerTint
            AccountApprovalStatus.SUSPENDED -> suspendTint
            else -> approveTint
        }
        AlertDialog(
            onDismissRequest = { moderationPrompt = null },
            containerColor = colors.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = actionTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = prompt.user.email,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = fonts.mono,
                                textDirection = TextDirection.Ltr
                            ),
                            color = soft.inkSecondary
                        )
                    }
                    OutlinedTextField(
                        value = moderationNote,
                        onValueChange = { moderationNote = it.take(300) },
                        label = {
                            Text(
                                text = if (isArabic) "سبب أو ملاحظة (اختياري)" else "Reason or note (optional)",
                                fontFamily = uiFont
                            )
                        },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_moderation_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = prompt
                        val note = moderationNote
                        moderationPrompt = null
                        adminViewModel.moderateUser(
                            record = target.user,
                            newStatus = target.targetStatus,
                            note = note,
                            isArabic = isArabic
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = confirmTint),
                    modifier = Modifier.testTag("admin_moderation_confirm")
                ) {
                    Text(if (isArabic) "تأكيد" else "Confirm", fontFamily = uiFont, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { moderationPrompt = null },
                    modifier = Modifier.testTag("admin_moderation_cancel")
                ) {
                    Text(if (isArabic) "إلغاء" else "Cancel", fontFamily = uiFont)
                }
            }
        )
    }

    // Delete confirmation dialog
    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = colors.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = if (isArabic) "مسح سجل المستخدم؟" else "Delete user record?",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = target.email,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = fonts.mono,
                                textDirection = TextDirection.Ltr
                            ),
                            color = soft.inkPrimary
                        )
                    }
                    Text(
                        text = if (isArabic) {
                            "سيتم حذف سجل هذا المستخدم من قاعدة البيانات وإلغاء وصوله فوراً. إذا أعاد تسجيل الدخول لاحقاً سيُوضع مرة أخرى قيد الانتظار. (الحذف النهائي لحساب المصادقة يتطلب Firebase Console أو Admin SDK.)"
                        } else {
                            "This removes the user's record and immediately revokes app access. Signing in again will place them back in pending approval. (Full Auth deletion requires Firebase Console or Admin SDK.)"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            lineHeight = 19.sp
                        ),
                        color = soft.inkSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toDelete = target
                        deleteCandidate = null
                        adminViewModel.deleteUser(toDelete, isArabic)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = dangerTint),
                    modifier = Modifier.testTag("admin_delete_confirm")
                ) {
                    Text(if (isArabic) "مسح" else "Delete", fontFamily = uiFont, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteCandidate = null },
                    modifier = Modifier.testTag("admin_delete_cancel")
                ) {
                    Text(if (isArabic) "إلغاء" else "Cancel", fontFamily = uiFont)
                }
            }
        )
    }
}

@Composable
private fun AdminKpiTile(
    label: String,
    count: Int,
    accent: Color,
    icon: ImageVector,
    uiFont: FontFamily,
    monoFont: FontFamily,
    soft: SoftPremiumTokens,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 18.dp,
                backgroundColor = soft.cardSurface,
                elevation = soft.smallShadow
            )
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = if (soft.isDark) 0.20f else 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = monoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                ),
                color = soft.inkPrimary,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = uiFont,
                    fontSize = 11.5.sp
                ),
                color = soft.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminUserAccountCard(
    record: UserAccountRecord,
    isSelfOrAdmin: Boolean,
    isBusy: Boolean,
    showImages: Boolean,
    showModeration: Boolean,
    isArabic: Boolean,
    uiFont: FontFamily,
    monoFont: FontFamily,
    soft: SoftPremiumTokens,
    approveTint: Color,
    pendingTint: Color,
    suspendTint: Color,
    dangerTint: Color,
    onApprove: () -> Unit,
    onPromptStatus: (AccountApprovalStatus) -> Unit,
    onRequestDelete: () -> Unit,
    onCycleImagePlan: () -> Unit,
    onToggleImageAccess: () -> Unit
) {
    val (badgeLabel, badgeTint) = when {
        record.role == AccountRole.ADMIN ->
            (if (isArabic) "مشرف" else "Admin") to soft.inkPrimary
        record.status == AccountApprovalStatus.PENDING ->
            (if (isArabic) "قيد الانتظار" else "Pending") to pendingTint
        record.status == AccountApprovalStatus.APPROVED ->
            (if (isArabic) "مقبول" else "Approved") to approveTint
        record.status == AccountApprovalStatus.SUSPENDED ->
            (if (isArabic) "موقوف" else "Suspended") to suspendTint
        record.status == AccountApprovalStatus.REJECTED ->
            (if (isArabic) "مرفوض" else "Rejected") to dangerTint
        else ->
            (if (isArabic) "محظور" else "Banned") to dangerTint
    }

    val initials = record.displayName.trim()
        .ifEmpty { record.email.substringBefore('@') }
        .take(2)
        .uppercase(Locale.ROOT)

    val formattedDate = remember(record.createdAtEpochMs, isArabic) {
        if (record.createdAtEpochMs <= 0L) {
            "—"
        } else {
            val fmt = SimpleDateFormat("yyyy-MM-dd · HH:mm", Locale.US)
            fmt.format(Date(record.createdAtEpochMs))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 22.dp,
                backgroundColor = soft.cardSurface,
                elevation = soft.smallShadow
            )
            .padding(16.dp)
            .testTag("admin_user_card_${record.uid}"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(badgeTint.copy(alpha = if (soft.isDark) 0.22f else 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = monoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    ),
                    color = badgeTint
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = record.displayName.ifBlank { record.email.substringBefore('@') },
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ),
                    color = soft.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = record.email,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = monoFont,
                            fontSize = 11.5.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = soft.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeTint.copy(alpha = if (soft.isDark) 0.22f else 0.12f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    ),
                    color = badgeTint,
                    maxLines = 1
                )
            }
        }

        // Metadata line (registered timestamp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isArabic) "تاريخ التسجيل" else "Joined",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont, fontSize = 11.sp),
                color = soft.inkMuted
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = monoFont,
                        fontSize = 11.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    color = soft.inkMuted
                )
            }
        }

        if (record.statusNote.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(soft.subtleFill)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = record.statusNote,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = uiFont,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        textDirection = TextDirection.Content
                    ),
                    color = soft.inkSecondary
                )
            }
        }

        // Cloudflare image subscription controls (admin only).
        if (showImages) Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isArabic) "حصة الصور اليومية" else "Daily image quota",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = soft.inkPrimary
                )
                Text(
                    text = "${record.imagePlan.name} · ${record.dailyImageLimit} ${if (isArabic) "صورة/يوم" else "images/day"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont, fontSize = 11.sp),
                    color = soft.inkSecondary
                )
            }
            if (!isSelfOrAdmin && !isBusy) {
                AdminActionChip(
                    label = if (isArabic) "تغيير الخطة" else "Change plan",
                    icon = Icons.Outlined.Refresh,
                    tint = soft.primaryInk,
                    background = soft.primaryBg,
                    uiFont = uiFont,
                    onClick = onCycleImagePlan,
                    tag = "admin_image_plan_${record.uid}"
                )
                AdminActionChip(
                    label = if (record.imageGenerationEnabled) (if (isArabic) "إيقاف الصور" else "Disable images") else (if (isArabic) "تفعيل الصور" else "Enable images"),
                    icon = if (record.imageGenerationEnabled) Icons.Outlined.Block else Icons.Outlined.CheckCircle,
                    tint = if (record.imageGenerationEnabled) dangerTint else approveTint,
                    background = if (record.imageGenerationEnabled) dangerTint.copy(alpha = 0.10f) else approveTint.copy(alpha = 0.10f),
                    uiFont = uiFont,
                    onClick = onToggleImageAccess,
                    tag = "admin_image_access_${record.uid}"
                )
            }
        }

        if (!showModeration) {
            // Image plans page: controls live in the quota row above.
        } else if (isSelfOrAdmin) {
            Text(
                text = if (isArabic) "حساب المشرف محمي من الإيقاف أو المسح." else "Protected administrator account.",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont, fontSize = 11.5.sp),
                color = soft.inkMuted
            )
        } else if (isBusy) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = soft.inkPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isArabic) "جارٍ الحفظ..." else "Updating...",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont),
                    color = soft.inkSecondary
                )
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                maxItemsInEachRow = 2,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (record.status != AccountApprovalStatus.APPROVED) {
                    val approveText = if (record.status == AccountApprovalStatus.PENDING) {
                        if (isArabic) "قبول" else "Approve"
                    } else {
                        if (isArabic) "إعادة تفعيل" else "Restore"
                    }
                    AdminActionChip(
                        label = approveText,
                        icon = Icons.Outlined.CheckCircle,
                        tint = Color.White,
                        background = approveTint,
                        uiFont = uiFont,
                        onClick = onApprove,
                        tag = "admin_approve_${record.uid}"
                    )
                }
                if (record.status == AccountApprovalStatus.PENDING) {
                    AdminActionChip(
                        label = if (isArabic) "رفض" else "Reject",
                        icon = Icons.Outlined.Close,
                        tint = dangerTint,
                        background = dangerTint.copy(alpha = if (soft.isDark) 0.18f else 0.10f),
                        uiFont = uiFont,
                        onClick = { onPromptStatus(AccountApprovalStatus.REJECTED) },
                        tag = "admin_reject_${record.uid}"
                    )
                }
                if (record.status != AccountApprovalStatus.SUSPENDED && record.status != AccountApprovalStatus.BANNED) {
                    AdminActionChip(
                        label = if (isArabic) "إيقاف" else "Suspend",
                        icon = Icons.Outlined.PauseCircle,
                        tint = suspendTint,
                        background = suspendTint.copy(alpha = if (soft.isDark) 0.18f else 0.10f),
                        uiFont = uiFont,
                        onClick = { onPromptStatus(AccountApprovalStatus.SUSPENDED) },
                        tag = "admin_suspend_${record.uid}"
                    )
                }
                if (record.status != AccountApprovalStatus.BANNED) {
                    AdminActionChip(
                        label = if (isArabic) "منع" else "Ban",
                        icon = Icons.Outlined.Block,
                        tint = dangerTint,
                        background = dangerTint.copy(alpha = if (soft.isDark) 0.18f else 0.10f),
                        uiFont = uiFont,
                        onClick = { onPromptStatus(AccountApprovalStatus.BANNED) },
                        tag = "admin_ban_${record.uid}"
                    )
                }
                AdminActionChip(
                    label = if (isArabic) "مسح" else "Delete",
                    icon = Icons.Outlined.DeleteOutline,
                    tint = soft.inkSecondary,
                    background = soft.subtleFill,
                    uiFont = uiFont,
                    onClick = onRequestDelete,
                    tag = "admin_delete_${record.uid}"
                )
            }
        }
    }
}

@Composable
private fun AdminActionChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    background: Color,
    uiFont: FontFamily,
    onClick: () -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            modifier = Modifier.requiredWidth(IntrinsicSize.Max),
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                lineHeight = 16.sp
            ),
            color = tint,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Full-screen calm approval gate shown to verified Google-authenticated non-admin users
 * until the administrator approves their account (`status == APPROVED`).
 * Automatically unlocks in real time via Firestore snapshot listener.
 */
@Composable
fun AccountApprovalGateScreen(
    adminState: AdminUiState,
    isArabic: Boolean,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
    isDeletingAccount: Boolean = false,
    onDeleteAccount: (() -> Unit)? = null,
    onResendVerification: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val scheme = MaterialTheme.colorScheme
    val uiFont = if (isArabic) fonts.arabic else fonts.latin
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val status = adminState.ownAccount?.status
    val needsEmailVerification = adminState.signedInUser?.let { !it.emailVerified } == true
    val (icon, accent, title, body) = when {
        needsEmailVerification -> Quadruple(
            Icons.Outlined.HourglassTop,
            Color(0xFFC27803),
            if (isArabic) "وثّق بريدك الإلكتروني" else "Verify your email",
            if (isArabic) {
                "أرسلنا رابط التوثيق إلى بريدك. افتح الرابط ثم اضغط تحديث للمتابعة."
            } else {
                "We sent a verification link to your email. Open it, then tap Refresh to continue."
            }
        )
        adminState.isLoading && adminState.ownAccount == null -> Quadruple(
            Icons.Outlined.HourglassTop,
            soft.inkPrimary,
            if (isArabic) "جارٍ التحقق من حالة الحساب..." else "Checking account status...",
            if (isArabic) "يرجى الانتظار لحظة بينما نؤكد صلاحية دخولك." else "Please wait a moment while we verify your approval status."
        )
        adminState.isRecordDeleted -> Quadruple(
            Icons.Outlined.GppBad,
            scheme.error,
            if (isArabic) "تم إلغاء صلاحية الحساب" else "Account access removed",
            if (isArabic) {
                "قام المشرف بإزالة سجل حسابك من التطبيق. يمكنك تحديث الطلب لإعادة التسجيل قيد الانتظار أو تسجيل الخروج."
            } else {
                "An administrator removed your access record. Refresh to submit a new pending request, or sign out."
            }
        )
        status == AccountApprovalStatus.REJECTED -> Quadruple(
            Icons.Outlined.GppBad,
            scheme.error,
            if (isArabic) "لم يتم قبول الطلب" else "Request not approved",
            if (isArabic) {
                "تم رفض طلب انضمام هذا الحساب من قِبل المشرف."
            } else {
                "Your request to access Dune was declined by the administrator."
            }
        )
        status == AccountApprovalStatus.SUSPENDED -> Quadruple(
            Icons.Outlined.PauseCircle,
            Color(0xFF3F68B5),
            if (isArabic) "الحساب موقوف مؤقتاً" else "Account temporarily suspended",
            if (isArabic) {
                "تم إيقاف حسابك مؤقتاً من قِبل المشرف. سيتم فتح التطبيق تلقائياً عند إعادة التفعيل."
            } else {
                "Your account is temporarily paused by the administrator. Access will resume automatically once restored."
            }
        )
        status == AccountApprovalStatus.BANNED -> Quadruple(
            Icons.Outlined.Block,
            scheme.error,
            if (isArabic) "الحساب محظور" else "Account banned",
            if (isArabic) {
                "تم منع هذا الحساب من استخدام التطبيق من قِبل المشرف."
            } else {
                "This account has been blocked from accessing Dune by the administrator."
            }
        )
        else -> Quadruple(
            Icons.Outlined.HourglassTop,
            Color(0xFFC27803),
            if (isArabic) "حسابك قيد المراجعة" else "Awaiting admin approval",
            if (isArabic) {
                "تم استلام تسجيلك بنجاح. يتم تفعيل الحسابات الجديدة بعد موافقة المشرف فقط، وسيُفتح التطبيق تلقائياً فور القبول."
            } else {
                "Your account has been registered. New accounts require administrator approval and this screen will unlock automatically once approved."
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(soft.sheetBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .testTag("account_approval_gate_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 28.dp,
                    backgroundColor = soft.cardSurface,
                    elevation = soft.cardShadow
                )
                .padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (soft.isDark) 0.20f else 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                if (adminState.isLoading && adminState.ownAccount == null) {
                    CircularProgressIndicator(
                        color = accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 21.sp
                ),
                color = soft.inkPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = uiFont,
                    fontSize = 14.sp,
                    lineHeight = 22.sp
                ),
                color = soft.inkSecondary,
                textAlign = TextAlign.Center
            )

            val email = adminState.signedInUser?.email.orEmpty()
            if (email.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(soft.subtleFill)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = email,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = fonts.mono,
                                fontSize = 12.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            color = soft.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val note = adminState.ownAccount?.statusNote.orEmpty()
            if (note.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.copy(alpha = if (soft.isDark) 0.14f else 0.08f))
                        .border(1.dp, accent.copy(alpha = 0.24f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isArabic) "ملاحظة المشرف" else "Administrator note",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = accent
                    )
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            lineHeight = 19.sp,
                            textDirection = TextDirection.Content
                        ),
                        color = soft.inkPrimary
                    )
                }
            }

            if (!adminState.errorMessage.isNullOrBlank()) {
                Text(
                    text = adminState.errorMessage,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = uiFont,
                        lineHeight = 17.sp
                    ),
                    color = scheme.error,
                    textAlign = TextAlign.Center
                )
            }

            if (needsEmailVerification && onResendVerification != null) {
                OutlinedButton(
                    onClick = onResendVerification,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("approval_gate_resend_verification_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = if (isArabic) "إعادة إرسال رابط التوثيق" else "Resend verification email",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("approval_gate_refresh_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isArabic) "تحديث" else "Refresh",
                        fontFamily = uiFont,
                        maxLines = 1
                    )
                }
                Button(
                    onClick = onSignOut,
                    enabled = !isDeletingAccount,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = soft.primaryBg,
                        contentColor = soft.primaryInk
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("approval_gate_signout_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isArabic) "خروج" else "Sign out",
                        fontFamily = uiFont,
                        maxLines = 1
                    )
                }
            }

            if (onDeleteAccount != null) {
                TextButton(
                    onClick = { showDeleteConfirm = true },
                    enabled = !isDeletingAccount,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("approval_gate_delete_account_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = scheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            isDeletingAccount && isArabic -> "جارٍ حذف الحساب..."
                            isDeletingAccount -> "Deleting account..."
                            isArabic -> "حذف الحساب نهائياً"
                            else -> "Delete account"
                        },
                        fontFamily = uiFont,
                        color = scheme.error
                    )
                }
            }
        }
    }

    if (showDeleteConfirm && onDeleteAccount != null) {
        AlertDialog(
            onDismissRequest = { if (!isDeletingAccount) showDeleteConfirm = false },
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
                        "سيتم حذف سجل حسابك في Firebase وإلغاء ربطه ومحو جميع بياناتك المحلية على هذا الجهاز نهائياً."
                    } else {
                        "This permanently deletes your Firebase account record, removes authentication access, and erases all local data on this device."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = uiFont,
                        lineHeight = 19.sp,
                        textDirection = TextDirection.Content
                    ),
                    color = soft.inkSecondary
                )
            },
            confirmButton = {
                Button(
                    enabled = !isDeletingAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.error),
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    modifier = Modifier.testTag("approval_gate_delete_confirm_button")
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
                    onClick = { showDeleteConfirm = false }
                ) {
                    Text(if (isArabic) "إلغاء" else "Cancel", fontFamily = uiFont)
                }
            }
        )
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)


@Composable
private fun AdminPageHeader(
    title: String,
    count: Int,
    uiFont: FontFamily,
    soft: SoftPremiumTokens,
    onBack: () -> Unit,
    onRefresh: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("admin_page_back")) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = if (rtl) "رجوع" else "Back", tint = soft.inkPrimary, modifier = Modifier.size(20.dp))
        }
        Text(
            text = if (count > 0) "$title · $count" else title,
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
            color = soft.inkPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (onRefresh != null) {
            IconButton(onClick = onRefresh, modifier = Modifier.size(48.dp).testTag("admin_refresh_button")) {
                Icon(Icons.Outlined.Refresh, contentDescription = if (rtl) "تحديث" else "Refresh", tint = soft.inkPrimary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun AdminHomePage(
    state: AdminUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    soft: SoftPremiumTokens,
    onOpen: (AdminPage) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fonts = DuneTheme.fonts
    val pendingTint = Color(0xFFC27803)
    val approveTint = Color(0xFF1E8E4E)
    val suspendTint = Color(0xFF3F68B5)
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("admin_home_list"),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .softPremiumSurface(tokens = soft, cornerRadius = 22.dp, backgroundColor = soft.cardSurface, elevation = soft.cardShadow)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(soft.primaryBg), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, tint = soft.primaryInk, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (isArabic) "مركز الإدارة" else "Admin Center",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                        color = soft.inkPrimary
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            state.signedInUser?.email.orEmpty(),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono, fontSize = 11.5.sp, textDirection = TextDirection.Ltr),
                            color = soft.inkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onRefresh, modifier = Modifier.size(48.dp).testTag("admin_refresh_button")) {
                    Icon(Icons.Outlined.Refresh, contentDescription = if (isArabic) "تحديث" else "Refresh", tint = soft.inkPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminKpiTile(if (isArabic) "قيد الانتظار" else "Pending", state.pendingCount, pendingTint, Icons.Outlined.HourglassTop, uiFont, fonts.mono, soft, { onOpen(AdminPage.PENDING) }, "admin_kpi_pending", Modifier.weight(1f))
                    AdminKpiTile(if (isArabic) "مقبول" else "Approved", state.approvedCount, approveTint, Icons.Outlined.CheckCircle, uiFont, fonts.mono, soft, { onOpen(AdminPage.USERS) }, "admin_kpi_approved", Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminKpiTile(if (isArabic) "موقوف" else "Suspended", state.suspendedCount, suspendTint, Icons.Outlined.PauseCircle, uiFont, fonts.mono, soft, { onOpen(AdminPage.USERS) }, "admin_kpi_suspended", Modifier.weight(1f))
                    AdminKpiTile(if (isArabic) "محظور / مرفوض" else "Banned", state.bannedCount, MaterialTheme.colorScheme.error, Icons.Outlined.Block, uiFont, fonts.mono, soft, { onOpen(AdminPage.USERS) }, "admin_kpi_banned", Modifier.weight(1f))
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsGroupLabel(text = if (isArabic) "الإدارة" else "Manage", uiFont = uiFont)
                SettingsGroupedCard {
                    SettingsNavRow(
                        icon = Icons.Outlined.Groups,
                        title = if (isArabic) "المستخدمون والإجراءات" else "Users & actions",
                        trailingHint = state.users.size.toString(), trailingIsLtr = true,
                        uiFont = uiFont, tag = "admin_nav_users", onClick = { onOpen(AdminPage.USERS) }
                    )
                    SettingsInsetDivider()
                    SettingsNavRow(
                        icon = Icons.Outlined.HourglassTop,
                        title = if (isArabic) "طلبات الانتظار" else "Pending requests",
                        trailingHint = state.pendingCount.takeIf { it > 0 }?.toString(), trailingIsLtr = true,
                        uiFont = uiFont, tag = "admin_nav_pending", onClick = { onOpen(AdminPage.PENDING) }
                    )
                    SettingsInsetDivider()
                    SettingsNavRow(
                        icon = Icons.Outlined.Image,
                        title = if (isArabic) "خطط وحصص الصور" else "Image plans & quotas",
                        uiFont = uiFont, tag = "admin_nav_images", onClick = { onOpen(AdminPage.IMAGES) }
                    )
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsGroupLabel(text = if (isArabic) "النظام" else "System", uiFont = uiFont)
                SettingsGroupedCard {
                    SettingsNavRow(
                        icon = Icons.Outlined.TravelExplore,
                        title = if (isArabic) "محرك البحث TinyFish" else "TinyFish search",
                        trailingHint = if (TinyFishSearchService.isConfigured) (if (isArabic) "مفعّل" else "Active") else (if (isArabic) "غير مضبوط" else "No key"),
                        uiFont = uiFont, tag = "admin_nav_search", onClick = { onOpen(AdminPage.SEARCH) }
                    )
                }
            }
        }
        item {
            Text(
                text = if (isArabic) "مسح السجل يلغي وصول المستخدم فوراً. الحذف النهائي من Firebase Auth يتطلب Firebase Console أو Admin SDK."
                else "Removing a record revokes app access immediately. Permanent Firebase Auth deletion requires the Console or Admin SDK.",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont, fontSize = 11.5.sp, lineHeight = 17.sp),
                color = DuneTheme.colors.muted,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun AdminSearchPage(
    isArabic: Boolean,
    uiFont: FontFamily,
    soft: SoftPremiumTokens,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fonts = DuneTheme.fonts
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var hits by remember { mutableStateOf<List<WebSearchHit>>(emptyList()) }
    val ok = TinyFishSearchService.isConfigured
    val accent = if (ok) Color(0xFF1E8E4E) else MaterialTheme.colorScheme.error

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("admin_search_page"),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { AdminPageHeader(if (isArabic) "محرك البحث TinyFish" else "TinyFish search", 0, uiFont, soft, onBack) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .softPremiumSurface(tokens = soft, cornerRadius = 22.dp, backgroundColor = soft.cardSurface, elevation = soft.smallShadow)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.GppBad, null, tint = accent, modifier = Modifier.size(18.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (ok) (if (isArabic) "مفتاح API مضبوط" else "API key configured") else (if (isArabic) "مفتاح API غير موجود" else "API key missing"),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold), color = soft.inkPrimary
                    )
                    Text(
                        "SEARCH_PROXY_URL · Cloudflare Worker",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono, fontSize = 11.sp), color = soft.inkSecondary
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .softPremiumSurface(tokens = soft, cornerRadius = 18.dp, backgroundColor = soft.cardSurface, elevation = soft.smallShadow)
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.Search, null, tint = soft.inkMuted, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                    if (query.isEmpty()) Text(
                        if (isArabic) "جرّب استعلام بحث..." else "Try a test query...",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont, fontSize = 14.sp), color = soft.inkMuted
                    )
                    BasicTextField(
                        value = query, onValueChange = { query = it.take(200) }, singleLine = true,
                        cursorBrush = SolidColor(soft.inkPrimary),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont, fontSize = 14.sp, color = soft.inkPrimary, textDirection = TextDirection.Content),
                        modifier = Modifier.fillMaxWidth().testTag("admin_tinyfish_query")
                    )
                }
                if (loading) CircularProgressIndicator(strokeWidth = 2.dp, color = soft.inkPrimary, modifier = Modifier.size(18.dp))
                else AdminActionChip(
                    label = if (isArabic) "بحث" else "Search", icon = Icons.Outlined.Search,
                    tint = soft.primaryInk, background = soft.primaryBg, uiFont = uiFont, tag = "admin_tinyfish_run",
                    onClick = {
                        if (query.isBlank()) return@AdminActionChip
                        loading = true; error = null
                        scope.launch {
                            TinyFishSearchService.search(query.trim(), isArabic).fold(
                                onSuccess = { hits = it; if (it.isEmpty()) error = if (isArabic) "لا نتائج." else "No results." },
                                onFailure = {
                                    hits = emptyList()
                                    CrashlyticsReporter.recordNonFatal("admin_web_search", it)
                                    error = AppError.from(it).message(isArabic)
                                }
                            )
                            loading = false
                        }
                    }
                )
            }
        }
        error?.let { msg ->
            item {
                Text(msg, style = MaterialTheme.typography.bodySmall.copy(fontFamily = fonts.mono), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 6.dp))
            }
        }
        items(hits, key = { it.url }) { h ->
            Column(
                modifier = Modifier.fillMaxWidth()
                    .softPremiumSurface(tokens = soft, cornerRadius = 18.dp, backgroundColor = soft.cardSurface, elevation = soft.smallShadow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(h.title, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold), color = soft.inkPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(h.snippet, style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 18.sp), color = soft.inkSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(h.url, style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono, fontSize = 10.5.sp), color = soft.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
