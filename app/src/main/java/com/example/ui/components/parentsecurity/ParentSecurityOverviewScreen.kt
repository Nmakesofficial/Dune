package com.example.ui.components.parentsecurity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.SafetyLevel
import com.example.security.ApprovalStatus
import com.example.security.AuditOutcome
import com.example.security.ChildDeviceRecord
import com.example.security.ChildDeviceStatus
import com.example.security.DeviceSecurityRole
import com.example.security.ParentSecurityUiState
import com.example.security.PolicyVerificationStatus
import com.example.ui.theme.DuneTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Screen 1 — Parent Security Overview (أمان الوالدين / حالة الحماية).
 * Strictly enforces role boundaries:
 * - UNCONFIGURED -> Set Up Parent Protection or Join Parent Family
 * - UNTRUSTED_PARENT_SESSION -> Blocks authority even with matching email!
 * - PAIRED_CHILD -> Read-only verified policy status (zero editable parent controls)
 * - TRUSTED_PARENT -> Complete single-device parental authorization console
 */
@Composable
fun ParentSecurityOverviewScreen(
    state: ParentSecurityUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onStartSetup: () -> Unit,
    onOpenJoinFamily: () -> Unit,
    onSignInGoogle: () -> Unit,
    onRefresh: () -> Unit,
    onToggleProtection: (Boolean) -> Unit,
    onSelectSecurityLevel: (SafetyLevel) -> Unit,
    onOpenRulesManager: () -> Unit,
    onToggleSummaries: (Boolean) -> Unit,
    onOpenDigest: () -> Unit,
    onOpenPairing: () -> Unit,
    onOpenApprovalDetail: (String) -> Unit,
    onOpenAuditLog: () -> Unit,
    onOpenRecovery: () -> Unit,
    onRevokeChild: (ChildDeviceRecord) -> Unit,
    onDismissBanner: () -> Unit
) {
    val fonts = DuneTheme.fonts

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.pageBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("parent_security_overview"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (state.errorBanner != null) {
            ParentNoticeBanner(
                message = state.errorBanner,
                isError = true,
                tokens = tokens,
                uiFont = uiFont,
                onDismiss = onDismissBanner
            )
        }
        if (state.statusBanner != null) {
            ParentNoticeBanner(
                message = state.statusBanner,
                isError = false,
                tokens = tokens,
                uiFont = uiFont,
                onDismiss = onDismissBanner
            )
        }

        if (state.isOffline) {
            ParentCreamCard(
                tokens = tokens,
                backgroundColor = tokens.amberSurface,
                borderColor = tokens.amberInk.copy(alpha = 0.25f),
                contentPadding = 14.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = tokens.amberInk, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (isArabic) {
                            "وضع عدم الاتصال: تُطبّق آخر سياسة موقّعة محفوظة، وتُحظر الإجراءات التي تتطلب موافقة فورية من ولي الأمر."
                        } else {
                            "Offline mode: enforcing cached signed policy. Actions requiring live parent approval stay blocked."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 18.sp),
                        color = tokens.amberInk
                    )
                }
            }
        }

        if (state.isLoading) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = tokens.inkPrimary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isArabic) "جارٍ المزامنة والتحقق…" else "Syncing & verifying…",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont),
                    color = tokens.inkSecondary
                )
            }
        }

        when (state.role) {
            DeviceSecurityRole.UNCONFIGURED -> {
                UnconfiguredParentLanding(
                    state = state,
                    isArabic = isArabic,
                    uiFont = uiFont,
                    tokens = tokens,
                    onStartSetup = onStartSetup,
                    onOpenJoinFamily = onOpenJoinFamily,
                    onSignInGoogle = onSignInGoogle
                )
            }

            DeviceSecurityRole.UNTRUSTED_PARENT_SESSION -> {
                UntrustedSecondDeviceCard(
                    state = state,
                    isArabic = isArabic,
                    uiFont = uiFont,
                    tokens = tokens,
                    onOpenRecovery = onOpenRecovery,
                    onRefresh = onRefresh
                )
            }

            DeviceSecurityRole.REVOKED_PARENT_DEVICE -> {
                RevokedParentDeviceCard(
                    isArabic = isArabic,
                    uiFont = uiFont,
                    tokens = tokens,
                    onOpenRecovery = onOpenRecovery
                )
            }

            DeviceSecurityRole.PENDING_CHILD_PAIRING -> {
                PendingChildPairingCard(
                    isArabic = isArabic,
                    uiFont = uiFont,
                    tokens = tokens,
                    onRefresh = onRefresh
                )
            }

            DeviceSecurityRole.PAIRED_CHILD -> {
                PairedChildReadOnlyView(
                    state = state,
                    isArabic = isArabic,
                    uiFont = uiFont,
                    tokens = tokens,
                    onRefresh = onRefresh
                )
            }

            DeviceSecurityRole.TRUSTED_PARENT -> {
                TrustedParentFullOverview(
                    state = state,
                    isArabic = isArabic,
                    uiFont = uiFont,
                    monoFont = fonts.mono,
                    latinFont = fonts.latin,
                    tokens = tokens,
                    onToggleProtection = onToggleProtection,
                    onSelectSecurityLevel = onSelectSecurityLevel,
                    onOpenRulesManager = onOpenRulesManager,
                    onToggleSummaries = onToggleSummaries,
                    onOpenDigest = onOpenDigest,
                    onOpenPairing = onOpenPairing,
                    onOpenApprovalDetail = onOpenApprovalDetail,
                    onOpenAuditLog = onOpenAuditLog,
                    onOpenRecovery = onOpenRecovery,
                    onRevokeChild = onRevokeChild,
                    onFinishWizard = onStartSetup
                )
            }
        }

        // Application-only scope footnote
        Text(
            text = if (isArabic) {
                "نطاق الحماية: يحمي هذا النظام تطبيق Dune فقط، ولا يتحكم بنظام أندرويد أو التطبيقات الأخرى."
            } else {
                "Scope: Protects Dune only. Does not control Android or other installed applications."
            },
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = uiFont,
                lineHeight = 17.sp,
                letterSpacing = 0.sp
            ),
            color = tokens.inkSecondary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun UnconfiguredParentLanding(
    state: ParentSecurityUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onStartSetup: () -> Unit,
    onOpenJoinFamily: () -> Unit,
    onSignInGoogle: () -> Unit
) {
    ParentCreamCard(tokens = tokens, contentPadding = 22.dp) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(tokens.cardSurfaceMuted)
                .border(0.8.dp, tokens.borderHairline, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Shield, null, tint = tokens.inkPrimary, modifier = Modifier.size(26.dp))
        }
        Text(
            text = if (isArabic) "أمان الوالدين" else "Parent Security",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 21.sp,
                letterSpacing = 0.sp
            ),
            color = tokens.inkPrimary
        )
        Text(
            text = if (isArabic) {
                "احمِ تجربة الذكاء الاصطناعي داخل التطبيق بتفويض ولي الأمر، جهاز موثوق واحد، بصمة أندرويد الآمنة، وسياسات موقّعة رقمياً."
            } else {
                "Protect your AI experience with parental authorization and application-level safety controls."
            },
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = uiFont,
                lineHeight = 22.sp,
                letterSpacing = 0.sp
            ),
            color = tokens.inkSecondary
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(tokens.cardSurfaceMuted)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PrincipleRow(
                text = if (isArabic) "حساب ولي أمر واحد · بريد واحد · جهاز موثوق واحد" else "One parent account · One email · One trusted device",
                uiFont = uiFont,
                tokens = tokens
            )
            PrincipleRow(
                text = if (isArabic) "مفاتيح تشفير محمية بالبصمة لا تغادر الجهاز أبداً" else "Biometric-protected keys that never leave Android Keystore",
                uiFont = uiFont,
                tokens = tokens
            )
            PrincipleRow(
                text = if (isArabic) "لا يوجد رمز PIN افتراضي مثل 0000 ولا تراجع لوسيلة أضعف" else "No default PIN (such as 0000) and no weak auth fallback",
                uiFont = uiFont,
                tokens = tokens
            )
        }

        Button(
            onClick = onStartSetup,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = tokens.primaryButtonBg,
                contentColor = tokens.primaryButtonInk
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("parent_setup_start_btn")
        ) {
            Text(
                text = if (isArabic) "إعداد حماية الوالدين" else "Set Up Parent Protection",
                fontFamily = uiFont,
                fontWeight = FontWeight.SemiBold
            )
        }

        OutlinedButton(
            onClick = {
                if (state.authUser == null) onSignInGoogle() else onOpenJoinFamily()
            },
            shape = CircleShape,
            border = BorderStroke(0.8.dp, tokens.borderHairline),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("child_join_family_btn")
        ) {
            Icon(Icons.Outlined.QrCode2, null, modifier = Modifier.size(18.dp), tint = tokens.inkPrimary)
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isArabic) "الانضمام لعائلة ولي الأمر (جهاز طفل)" else "Join Parent Family (Child Device)",
                fontFamily = uiFont,
                color = tokens.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    // Show live biometric readiness info
    BiometricReadinessCompactCard(state = state, isArabic = isArabic, uiFont = uiFont, tokens = tokens)
}

@Composable
private fun PrincipleRow(text: String, uiFont: FontFamily, tokens: ParentSecurityTokens) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(tokens.greenInk)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 18.sp),
            color = tokens.inkPrimary
        )
    }
}

@Composable
private fun UntrustedSecondDeviceCard(
    state: ParentSecurityUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onOpenRecovery: () -> Unit,
    onRefresh: () -> Unit
) {
    val fam = state.family
    ParentCreamCard(
        tokens = tokens,
        borderColor = tokens.dangerInk.copy(alpha = 0.35f),
        contentPadding = 20.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.dangerSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Lock, null, tint = tokens.dangerInk, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isArabic) "هذا الجهاز غير مُصرَّح له" else "Untrusted parent device",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary
                )
                Text(
                    text = if (isArabic) "يُسمح بجهاز ولي أمر موثوق واحد فقط" else "Only one trusted parent device is allowed",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                    color = tokens.dangerInk
                )
            }
        }
        Text(
            text = if (isArabic) {
                "تسجيل الدخول ببريد ولي الأمر لا يمنح صلاحيات الإدارة على جهاز ثانٍ. الجهاز المسجّل حالياً هو: «${fam?.parentDeviceName ?: "غير معروف"}». لنقل الصلاحية بعد فقدان الجهاز القديم أو استبداله، استخدم إجراء الاسترداد عالي الموثوقية لإلغاء الجهاز السابق أولاً."
            } else {
                "Signing in with the parent email never grants parental permissions on a second device. The active registered parent device is \"${fam?.parentDeviceName ?: "Unknown"}\". Use high-assurance recovery to revoke the previous device before registering a replacement."
            },
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 20.sp),
            color = tokens.inkSecondary
        )
        Button(
            onClick = onOpenRecovery,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("parent_untrusted_open_recovery_btn")
        ) {
            Text(
                text = if (isArabic) "إجراء استرداد واستبدال الجهاز" else "Start High-Assurance Recovery",
                fontFamily = uiFont,
                fontWeight = FontWeight.SemiBold
            )
        }
        OutlinedButton(
            onClick = onRefresh,
            shape = CircleShape,
            border = BorderStroke(0.8.dp, tokens.borderHairline),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
        ) {
            Text(if (isArabic) "إعادة التحقق" else "Re-check status", fontFamily = uiFont, color = tokens.inkPrimary)
        }
    }
}

@Composable
private fun RevokedParentDeviceCard(
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onOpenRecovery: () -> Unit
) {
    ParentCreamCard(tokens = tokens, borderColor = tokens.amberInk.copy(alpha = 0.4f)) {
        Text(
            text = if (isArabic) "تم إلغاء جهاز ولي الأمر السابق" else "Previous parent device revoked",
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
            color = tokens.inkPrimary
        )
        Text(
            text = if (isArabic) {
                "مفاتيح الجهاز السابق لم تعد صالحة. سجّل جهازاً بديلاً بمفتاح بصمة جديد لاستئناف إدارة السياسات."
            } else {
                "Previous device credentials are revoked. Register a replacement device with a fresh biometric key to resume policy management."
            },
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 20.sp),
            color = tokens.inkSecondary
        )
        Button(
            onClick = onOpenRecovery,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(
                text = if (isArabic) "تسجيل الجهاز البديل" else "Register Replacement Device",
                fontFamily = uiFont,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun PendingChildPairingCard(
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onRefresh: () -> Unit
) {
    ParentCreamCard(tokens = tokens) {
        ParentStatusPill(
            text = if (isArabic) "بانتظار موافقة ولي الأمر" else "Awaiting parent approval",
            textColor = tokens.amberInk,
            backgroundColor = tokens.amberSurface,
            uiFont = uiFont
        )
        Text(
            text = if (isArabic) "تم إرسال طلب ربط الجهاز" else "Pairing request sent",
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
            color = tokens.inkPrimary
        )
        Text(
            text = if (isArabic) {
                "افتح «أمان الوالدين» على جهاز ولي الأمر الموثوق ووافق على هذا الجهاز باستخدام البصمة."
            } else {
                "Open Parent Security on the trusted parent device and approve this device with biometric verification."
            },
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 20.sp),
            color = tokens.inkSecondary
        )
        OutlinedButton(
            onClick = onRefresh,
            shape = CircleShape,
            border = BorderStroke(0.8.dp, tokens.borderHairline),
            modifier = Modifier.fillMaxWidth().height(46.dp)
        ) {
            Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp), tint = tokens.inkPrimary)
            Spacer(Modifier.width(6.dp))
            Text(if (isArabic) "تحديث الحالة" else "Refresh status", fontFamily = uiFont, color = tokens.inkPrimary)
        }
    }
}

@Composable
private fun PairedChildReadOnlyView(
    state: ParentSecurityUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onRefresh: () -> Unit
) {
    val policy = state.activePolicy
    val verified = state.policyVerification == PolicyVerificationStatus.VERIFIED_ONLINE ||
        state.policyVerification == PolicyVerificationStatus.VERIFIED_OFFLINE_CACHE

    ParentCreamCard(
        tokens = tokens,
        borderColor = if (verified) tokens.greenBorder else tokens.amberInk.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.greenSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.GppGood, null, tint = tokens.greenInk, modifier = Modifier.size(22.dp))
                }
                Column {
                    Text(
                        text = if (isArabic) "جهاز طفل محمي" else "Protected child device",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                        color = tokens.inkPrimary
                    )
                    Text(
                        text = if (isArabic) "للقراءة فقط · يُدار من جهاز ولي الأمر" else "Read-only · Managed by parent device",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                        color = tokens.inkSecondary
                    )
                }
            }
            ParentStatusPill(
                text = if (verified) (if (isArabic) "توقيع موثّق" else "Verified") else (if (isArabic) "غير متزامن" else "Syncing"),
                textColor = if (verified) tokens.greenInk else tokens.amberInk,
                backgroundColor = if (verified) tokens.greenSurface else tokens.amberSurface,
                uiFont = uiFont
            )
        }
        HorizontalDivider(thickness = 0.7.dp, color = tokens.borderHairline)
        StatusMetricRow(
            label = if (isArabic) "مستوى الحماية" else "Security level",
            value = levelTitle(policy?.securityLevel ?: SafetyLevel.BALANCED, isArabic),
            uiFont = uiFont,
            tokens = tokens
        )
        StatusMetricRow(
            label = if (isArabic) "إصدار السياسة الموقّعة" else "Signed policy version",
            value = "v${policy?.version ?: state.lastTrustedPolicyVersion}",
            uiFont = uiFont,
            tokens = tokens
        )
        StatusMetricRow(
            label = if (isArabic) "القواعد النشطة" else "Active rules",
            value = "${state.effectiveRules.count { it.mandatory || it.enabled }}",
            uiFont = uiFont,
            tokens = tokens
        )
        OutlinedButton(
            onClick = onRefresh,
            shape = CircleShape,
            border = BorderStroke(0.8.dp, tokens.borderHairline),
            modifier = Modifier.fillMaxWidth().height(44.dp)
        ) {
            Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp), tint = tokens.inkPrimary)
            Spacer(Modifier.width(6.dp))
            Text(if (isArabic) "مزامنة السياسة" else "Sync signed policy", fontFamily = uiFont, color = tokens.inkPrimary)
        }
    }

    // Read-only rules list (child can inspect rules, NEVER edit or delete!)
    ParentSectionHeader(
        title = if (isArabic) "القواعد المطبّقة (محمية)" else "Active policies (locked)",
        uiFont = uiFont,
        tokens = tokens
    )
    ParentCreamCard(tokens = tokens, contentPadding = 14.dp) {
        state.effectiveRules.filter { it.mandatory || it.enabled }.forEachIndexed { idx, rule ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.Lock, null, tint = tokens.inkSecondary, modifier = Modifier.size(15.dp))
                Text(
                    text = rule.displayTitle(isArabic),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 19.sp),
                    color = tokens.inkPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
            if (idx < state.effectiveRules.count { it.mandatory || it.enabled } - 1) {
                HorizontalDivider(thickness = 0.6.dp, color = tokens.borderHairline)
            }
        }
    }
}

@Composable
private fun TrustedParentFullOverview(
    state: ParentSecurityUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    monoFont: FontFamily,
    latinFont: FontFamily,
    tokens: ParentSecurityTokens,
    onToggleProtection: (Boolean) -> Unit,
    onSelectSecurityLevel: (SafetyLevel) -> Unit,
    onOpenRulesManager: () -> Unit,
    onToggleSummaries: (Boolean) -> Unit,
    onOpenDigest: () -> Unit,
    onOpenPairing: () -> Unit,
    onOpenApprovalDetail: (String) -> Unit,
    onOpenAuditLog: () -> Unit,
    onOpenRecovery: () -> Unit,
    onRevokeChild: (ChildDeviceRecord) -> Unit,
    onFinishWizard: () -> Unit
) {
    val fam = state.family ?: return
    val policy = state.activePolicy
    val enabled = policy?.protectionEnabled ?: fam.protectionEnabled
    val level = policy?.securityLevel ?: fam.securityLevel
    val summaryEnabled = policy?.summaryEnabled ?: fam.summaryEnabled
    val pendingReqs = state.approvalRequests.filter { it.status == ApprovalStatus.PENDING }
    val activeRulesCount = state.effectiveRules.count { it.mandatory || it.enabled }

    // 1. Main Protection Status Card
    ParentCreamCard(
        tokens = tokens,
        borderColor = if (enabled) tokens.greenBorder else tokens.borderHairline
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(if (enabled) tokens.greenSurface else tokens.cardSurfaceMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (enabled) Icons.Outlined.GppGood else Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = if (enabled) tokens.greenInk else tokens.inkSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (enabled) {
                        if (isArabic) "الحماية مفعّلة وموقّعة" else "Protection active & signed"
                    } else {
                        if (isArabic) "الحماية غير مفعّلة بعد" else "Protection paused"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.5.sp
                    ),
                    color = tokens.inkPrimary
                )
                Text(
                    text = if (isArabic) {
                        "يتطلب أي تغيير مصادقة حيوية فورية · الإصدار v${fam.activePolicyVersion}"
                    } else {
                        "Every change requires fresh biometrics · Policy v${fam.activePolicyVersion}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                    color = tokens.inkSecondary
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { onToggleProtection(it) },
                modifier = Modifier.testTag("settings_parental_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = tokens.greenInk,
                    checkedBorderColor = Color.Transparent,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = tokens.borderHairline,
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }

        HorizontalDivider(thickness = 0.7.dp, color = tokens.borderHairline)

        StatusMetricRow(
            label = if (isArabic) "اتصال جهاز ولي الأمر" else "Parent device status",
            value = if (isArabic) "متصل · موثوق (الوحيد)" else "Connected · Sole trusted",
            valueColor = tokens.greenInk,
            uiFont = uiFont,
            tokens = tokens
        )
        StatusMetricRow(
            label = if (isArabic) "أجهزة الأطفال المرتبطة" else "Enrolled child devices",
            value = if (state.activeChildCount == 0) {
                if (isArabic) "لا يوجد بعد" else "None yet"
            } else {
                if (isArabic) "${state.activeChildCount} جهاز نشط" else "${state.activeChildCount} active"
            },
            uiFont = uiFont,
            tokens = tokens
        )
        StatusMetricRow(
            label = if (isArabic) "تحقق التوقيع الرقمي" else "Policy signature",
            value = verificationLabel(state.policyVerification, isArabic),
            valueColor = if (state.policyVerification == PolicyVerificationStatus.VERIFIED_ONLINE ||
                state.policyVerification == PolicyVerificationStatus.VERIFIED_OFFLINE_CACHE
            ) tokens.greenInk else tokens.inkSecondary,
            uiFont = uiFont,
            tokens = tokens
        )

        if (fam.activePolicyVersion == 0) {
            Button(
                onClick = onFinishWizard,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Text(
                    text = if (isArabic) "إكمال التفعيل وتوقيع السياسة الأولى" else "Finish setup & sign Policy v1",
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    // 2. Pending Pairing Claims Alert (if a child device just scanned/entered code)
    if (state.pendingPairingClaims.isNotEmpty()) {
        ParentCreamCard(
            tokens = tokens,
            backgroundColor = tokens.blueSurface,
            borderColor = tokens.blueBorder,
            modifier = Modifier.minimumInteractiveComponentSize().clickable(onClick = onOpenPairing)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Devices, null, tint = tokens.blueInk, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "طلب ربط جهاز طفل بانتظارك" else "Child device pairing pending",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                        color = tokens.inkPrimary
                    )
                    Text(
                        text = if (isArabic) "اضغط للمراجعة والموافقة بالبصمة" else "Tap to review & approve with biometrics",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                        color = tokens.blueInk
                    )
                }
                ParentStatusPill(
                    text = "${state.pendingPairingClaims.size}",
                    textColor = Color.White,
                    backgroundColor = tokens.blueInk,
                    uiFont = uiFont
                )
            }
        }
    }

    // 3. Security Level (3-level visual design — soft blue for selected option)
    ParentSectionHeader(
        title = if (isArabic) "مستوى الأمان" else "Security level",
        uiFont = uiFont,
        tokens = tokens
    )
    SecurityLevelSelectorRow(
        selectedLevel = level,
        isArabic = isArabic,
        uiFont = uiFont,
        tokens = tokens,
        onSelect = onSelectSecurityLevel
    )
    Text(
        text = levelExplanation(level, isArabic),
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 19.sp),
        color = tokens.inkSecondary,
        modifier = Modifier.padding(horizontal = 4.dp)
    )

    // 4. Approval Requests Section
    ParentSectionHeader(
        title = if (isArabic) "طلبات الموافقة الحساسة" else "Approval requests",
        uiFont = uiFont,
        tokens = tokens,
        trailing = if (pendingReqs.isNotEmpty()) {
            {
                ParentStatusPill(
                    text = if (isArabic) "${pendingReqs.size} معلّق" else "${pendingReqs.size} pending",
                    textColor = tokens.amberInk,
                    backgroundColor = tokens.amberSurface,
                    uiFont = uiFont
                )
            }
        } else null
    )
    ParentCreamCard(tokens = tokens) {
        if (pendingReqs.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.NotificationsActive, null, tint = tokens.inkSecondary, modifier = Modifier.size(19.dp))
                Text(
                    text = if (isArabic) {
                        "لا توجد طلبات معلّقة حالياً. أي شراء أو مراسلة أو حذف حساس سيُعلَّق هنا لموافقتك بالبصمة."
                    } else {
                        "No pending requests. Purchases, external messages, or file deletions pause here for biometric approval."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 19.sp),
                    color = tokens.inkSecondary
                )
            }
        } else {
            pendingReqs.take(4).forEachIndexed { idx, req ->
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.cardSurfaceMuted)
                        .clickable { onOpenApprovalDetail(req.requestId) }
                        .padding(12.dp)
                        .testTag("approval_item_${req.requestId}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = req.operationTitle,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                            color = tokens.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${req.childProfileLabel} · ${if (isArabic) req.operationType.titleAr else req.operationType.titleEn}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                            color = tokens.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = req.consequences,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                            color = tokens.amberInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = tokens.inkSecondary
                    )
                }
                if (idx < pendingReqs.take(4).lastIndex) {
                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }

    // 5. Biometric Protection & Registered Device
    ParentSectionHeader(
        title = if (isArabic) "الحماية الحيوية والجهاز الموثوق" else "Biometric protection",
        uiFont = uiFont,
        tokens = tokens
    )
    ParentCreamCard(tokens = tokens) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (state.biometricAvailability.strongAvailable) tokens.greenSurface else tokens.amberSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Fingerprint,
                    contentDescription = null,
                    tint = if (state.biometricAvailability.strongAvailable) tokens.greenInk else tokens.amberInk,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isArabic) "مفتاح ECDSA P-256 داخل Android Keystore" else "Android Keystore ECDSA P-256",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary
                )
                Text(
                    text = if (fam.parentKeyHardwareBacked) {
                        if (isArabic) "محمي عتادياً (TEE / StrongBox) · البصمة القوية مطلوبة لكل إجراء" else "Hardware-backed · Strong biometric required per action"
                    } else {
                        if (isArabic) "محمي بالبصمة القوية · المفتاح الخاص لا يغادر الجهاز" else "Biometric-bound · Private key never leaves device"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                    color = tokens.inkSecondary
                )
            }
        }
        HorizontalDivider(thickness = 0.7.dp, color = tokens.borderHairline)
        StatusMetricRow(
            label = if (isArabic) "الجهاز الموثوق الوحيد" else "Registered parent device",
            value = fam.parentDeviceName,
            uiFont = uiFont,
            tokens = tokens,
            forceValueLtr = true
        )
        StatusMetricRow(
            label = if (isArabic) "حالة البصمة" else "Biometric status",
            value = if (state.keyInvalidatedNotice) {
                if (isArabic) "المفتاح مُبطل (تغيّرت البصمة)" else "Key invalidated"
            } else if (state.biometricAvailability.strongAvailable) {
                if (isArabic) "مُفعّلة وجاهزة" else "Active & ready"
            } else {
                if (isArabic) "غير متاحة" else "Unavailable"
            },
            valueColor = if (state.keyInvalidatedNotice) tokens.dangerInk
            else if (state.biometricAvailability.strongAvailable) tokens.greenInk
            else tokens.amberInk,
            uiFont = uiFont,
            tokens = tokens
        )
        TextButton(
            onClick = onOpenRecovery,
            modifier = Modifier.align(Alignment.End).testTag("parent_open_recovery_btn")
        ) {
            Text(
                text = if (isArabic) "إلغاء / استبدال الجهاز الموثوق" else "Revoke or replace parent device",
                fontFamily = uiFont,
                color = tokens.inkSecondary,
                fontSize = 12.5.sp
            )
        }
    }

    // 6. Mandatory & Parent-Defined AI Rules
    ParentSectionHeader(
        title = if (isArabic) "القواعد الملزمة للذكاء الاصطناعي ($activeRulesCount)" else "Mandatory AI rules ($activeRulesCount)",
        uiFont = uiFont,
        tokens = tokens,
        trailing = {
            TextButton(
                onClick = onOpenRulesManager,
                modifier = Modifier.testTag("parent_add_rule_nav_btn")
            ) {
                Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp), tint = tokens.inkPrimary)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isArabic) "إدارة / إضافة" else "Manage / Add",
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.inkPrimary,
                    fontSize = 12.5.sp
                )
            }
        }
    )
    ParentCreamCard(
        tokens = tokens,
        modifier = Modifier.minimumInteractiveComponentSize().clickable(onClick = onOpenRulesManager).testTag("parent_rules_card")
    ) {
        state.effectiveRules.take(4).forEachIndexed { idx, rule ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (rule.mandatory) Icons.Outlined.Lock else Icons.Outlined.Security,
                    contentDescription = null,
                    tint = if (rule.mandatory) tokens.greenInk else tokens.blueInk,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = rule.displayTitle(isArabic),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 19.sp),
                    color = tokens.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (idx < minOf(4, state.effectiveRules.size) - 1) {
                HorizontalDivider(thickness = 0.6.dp, color = tokens.borderHairline)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isArabic) "عرض جميع القواعد (${state.effectiveRules.size})" else "View all ${state.effectiveRules.size} rules",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.Medium),
                color = tokens.blueInk
            )
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = tokens.blueInk, modifier = Modifier.size(18.dp))
        }
    }

    // 7. Child Devices & Pairing
    ParentSectionHeader(
        title = if (isArabic) "أجهزة الأطفال والإقران" else "Child devices & pairing",
        uiFont = uiFont,
        tokens = tokens
    )
    ParentCreamCard(tokens = tokens) {
        val activeChildren = state.childDevices.filter { it.status == ChildDeviceStatus.ACTIVE }
        if (activeChildren.isEmpty()) {
            Text(
                text = if (isArabic) {
                    "لم يتم ربط أي جهاز طفل بعد. أنشئ رمز QR مؤقتاً صالحاً لمرة واحدة لربط جهاز الطفل بموافقتك."
                } else {
                    "No child devices enrolled yet. Generate a single-use QR & pairing code to enroll a child device."
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 19.sp),
                color = tokens.inkSecondary
            )
        } else {
            activeChildren.forEach { child ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.cardSurfaceMuted)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Smartphone, null, tint = tokens.inkPrimary, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = child.profileLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                            color = tokens.inkPrimary
                        )
                        Text(
                            text = "${child.deviceName} · v${child.appliedPolicyVersion}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = latinFont, textDirection = TextDirection.Ltr),
                            color = tokens.inkSecondary
                        )
                    }
                    TextButton(onClick = { onRevokeChild(child) }) {
                        Text(
                            text = if (isArabic) "إلغاء" else "Revoke",
                            fontFamily = uiFont,
                            color = tokens.dangerInk,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
        OutlinedButton(
            onClick = onOpenPairing,
            shape = CircleShape,
            border = BorderStroke(0.8.dp, tokens.borderHairline),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .testTag("parent_open_pairing_btn")
        ) {
            Icon(Icons.Outlined.QrCode2, null, modifier = Modifier.size(18.dp), tint = tokens.inkPrimary)
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isArabic) "إقران جهاز طفل جديد (QR)" else "Pair a Child Device (QR)",
                fontFamily = uiFont,
                fontWeight = FontWeight.SemiBold,
                color = tokens.inkPrimary
            )
        }
    }

    // 8. Child Activity Summary
    ParentSectionHeader(
        title = if (isArabic) "ملخص نشاط الطفل" else "Child activity summary",
        uiFont = uiFont,
        tokens = tokens
    )
    ParentCreamCard(tokens = tokens) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isArabic) "تفعيل ملخصات المحادثات" else "Enable conversation summaries",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary
                )
                Text(
                    text = if (isArabic) {
                        "يشارك عناوين المحادثات والطلبات المحظورة فقط عند اختيارك الإرسال."
                    } else {
                        "Shares topic headlines and blocked action counts only when you choose to share."
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont, lineHeight = 17.sp),
                    color = tokens.inkSecondary
                )
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = summaryEnabled,
                onCheckedChange = onToggleSummaries,
                modifier = Modifier.testTag("settings_parental_notes_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = tokens.greenInk,
                    checkedBorderColor = Color.Transparent,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = tokens.borderHairline,
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
        HorizontalDivider(thickness = 0.7.dp, color = tokens.borderHairline)
        StatusMetricRow(
            label = if (isArabic) "بريد ولي الأمر المسجّل" else "Configured parent email",
            value = fam.parentEmail,
            uiFont = uiFont,
            tokens = tokens,
            forceValueLtr = true
        )
        OutlinedButton(
            onClick = onOpenDigest,
            shape = CircleShape,
            border = BorderStroke(0.8.dp, tokens.borderHairline),
            modifier = Modifier.fillMaxWidth().height(45.dp).testTag("parent_preview_digest_btn")
        ) {
            Icon(Icons.Outlined.Share, null, modifier = Modifier.size(16.dp), tint = tokens.inkPrimary)
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isArabic) "معاينة ومشاركة الملخص" else "Preview & share summary",
                fontFamily = uiFont,
                color = tokens.inkPrimary
            )
        }
    }

    // 9. Security Audit Log Preview
    ParentSectionHeader(
        title = if (isArabic) "سجل التدقيق الأمني" else "Security audit log",
        uiFont = uiFont,
        tokens = tokens,
        trailing = {
            ParentStatusPill(
                text = if (state.auditChainValid) {
                    if (isArabic) "سلسلة سليمة" else "Chain valid"
                } else {
                    if (isArabic) "تحذير تكامل" else "Check chain"
                },
                textColor = if (state.auditChainValid) tokens.greenInk else tokens.dangerInk,
                backgroundColor = if (state.auditChainValid) tokens.greenSurface else tokens.dangerSurface,
                uiFont = uiFont
            )
        }
    )
    ParentCreamCard(
        tokens = tokens,
        modifier = Modifier.minimumInteractiveComponentSize().clickable(onClick = onOpenAuditLog).testTag("parent_audit_card")
    ) {
        if (state.auditEntries.isEmpty()) {
            Text(
                text = if (isArabic) "لا توجد أحداث مسجّلة بعد." else "No audit events recorded yet.",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont),
                color = tokens.inkSecondary
            )
        } else {
            val fmt = SimpleDateFormat("MM/dd HH:mm", Locale.US)
            state.auditEntries.take(3).forEachIndexed { idx, entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.History, null, tint = tokens.inkSecondary, modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.summary,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont),
                            color = tokens.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "${fmt.format(Date(entry.occurredAtEpochMs))} · ${entry.eventType}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont, fontSize = 10.sp),
                                color = tokens.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    ParentStatusPill(
                        text = if (isArabic) entry.outcome.labelAr else entry.outcome.labelEn,
                        textColor = auditColor(entry.outcome, tokens),
                        backgroundColor = auditBg(entry.outcome, tokens),
                        uiFont = uiFont
                    )
                }
                if (idx < minOf(3, state.auditEntries.size) - 1) {
                    HorizontalDivider(thickness = 0.6.dp, color = tokens.borderHairline)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isArabic) "عرض السجل الكامل (${state.auditEntries.size})" else "Open full audit log (${state.auditEntries.size})",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.Medium),
                color = tokens.blueInk
            )
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = tokens.blueInk, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun SecurityLevelSelectorRow(
    selectedLevel: SafetyLevel,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onSelect: (SafetyLevel) -> Unit
) {
    val ordered = listOf(SafetyLevel.STRICT, SafetyLevel.BALANCED, SafetyLevel.STANDARD)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ordered.forEach { lvl ->
            val selected = selectedLevel == lvl
            val icon: ImageVector = when (lvl) {
                SafetyLevel.STRICT -> Icons.Outlined.ChildCare
                SafetyLevel.BALANCED -> Icons.Outlined.VerifiedUser
                SafetyLevel.STANDARD -> Icons.Outlined.Shield
            }
            val sub = when (lvl) {
                SafetyLevel.STRICT -> if (isArabic) "للصغار" else "Younger kids"
                SafetyLevel.BALANCED -> if (isArabic) "موصى به" else "Recommended"
                SafetyLevel.STANDARD -> if (isArabic) "للأكبر سناً" else "Older users"
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(if (selected) tokens.blueSurface else tokens.cardSurface)
                    .border(
                        width = if (selected) 1.5.dp else 0.8.dp,
                        color = if (selected) tokens.blueBorder else tokens.borderHairline,
                        shape = RoundedCornerShape(22.dp)
                    )
                    .clickable(role = Role.RadioButton) { onSelect(lvl) }
                    .padding(horizontal = 8.dp, vertical = 14.dp)
                    .testTag("security_level_${lvl.name.lowercase(Locale.ROOT)}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (selected) tokens.blueInk.copy(alpha = 0.14f) else tokens.cardSurfaceMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) tokens.blueInk else tokens.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = levelTitle(lvl, isArabic),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        letterSpacing = 0.sp
                    ),
                    color = if (selected) tokens.blueInk else tokens.inkPrimary,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = uiFont,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.sp
                    ),
                    color = if (selected) tokens.blueInk.copy(alpha = 0.85f) else tokens.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BiometricReadinessCompactCard(
    state: ParentSecurityUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens
) {
    val ok = state.biometricAvailability.strongAvailable
    ParentCreamCard(tokens = tokens, contentPadding = 14.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Fingerprint,
                contentDescription = null,
                tint = if (ok) tokens.greenInk else tokens.amberInk,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (isArabic) state.biometricAvailability.messageAr else state.biometricAvailability.messageEn,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 18.sp),
                color = tokens.inkSecondary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun StatusMetricRow(
    label: String,
    value: String,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    valueColor: Color = tokens.inkPrimary,
    forceValueLtr: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont),
            color = tokens.inkSecondary
        )
        Spacer(Modifier.width(12.dp))
        if (forceValueLtr) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = DuneTheme.fonts.latin,
                        fontWeight = FontWeight.Medium,
                        textDirection = TextDirection.Ltr
                    ),
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.Medium
                ),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun levelTitle(level: SafetyLevel, isArabic: Boolean): String = when (level) {
    SafetyLevel.STRICT -> if (isArabic) "صارم" else "Strict"
    SafetyLevel.BALANCED -> if (isArabic) "متوازن" else "Balanced"
    SafetyLevel.STANDARD -> if (isArabic) "قياسي" else "Standard"
}

internal fun levelExplanation(level: SafetyLevel, isArabic: Boolean): String = when (level) {
    SafetyLevel.STRICT -> if (isArabic) {
        "صارم: قيود قوية على العمليات الحساسة، وموافقة ولي الأمر لجميع الإجراءات عالية الخطورة، وسياسات محتوى صارمة."
    } else {
        "Strict: strong restrictions on sensitive operations, parent approval for all high-risk actions, and strict content safety."
    }
    SafetyLevel.BALANCED -> if (isArabic) {
        "متوازن (موصى به): استخدام طبيعي للذكاء الاصطناعي مع طلب موافقة للمشتريات والرسائل الخارجية ومشاركة البيانات."
    } else {
        "Balanced (recommended): normal AI usage with parent approval for purchases, external messages, and personal data sharing."
    }
    SafetyLevel.STANDARD -> if (isArabic) {
        "قياسي: مرونة أكبر للمستخدمين الأكبر سناً، مع بقاء القواعد الأمنية الإلزامية مفعّلة دائماً."
    } else {
        "Standard: greater flexibility for older users while keeping the mandatory security baseline always enabled."
    }
}

private fun verificationLabel(status: PolicyVerificationStatus, isArabic: Boolean): String = when (status) {
    PolicyVerificationStatus.VERIFIED_ONLINE -> if (isArabic) "موثّق (متصل)" else "Verified (online)"
    PolicyVerificationStatus.VERIFIED_OFFLINE_CACHE -> if (isArabic) "موثّق (نسخة محلية)" else "Verified (offline)"
    PolicyVerificationStatus.NONE -> if (isArabic) "بانتظار التفعيل" else "Not signed yet"
    PolicyVerificationStatus.REJECTED_ROLLBACK -> if (isArabic) "رُفض (إصدار قديم)" else "Rejected (rollback)"
    PolicyVerificationStatus.REJECTED_INVALID_SIGNATURE -> if (isArabic) "رُفض (توقيع غير صالح)" else "Rejected (bad sig)"
    PolicyVerificationStatus.REJECTED_TAMPERED_PAYLOAD -> if (isArabic) "رُفض (محتوى معدّل)" else "Rejected (tampered)"
    PolicyVerificationStatus.REJECTED_KEY_MISMATCH -> if (isArabic) "رُفض (مفتاح مختلف)" else "Rejected (key mismatch)"
}

internal fun auditColor(outcome: AuditOutcome, tokens: ParentSecurityTokens): Color = when (outcome) {
    AuditOutcome.ALLOWED, AuditOutcome.VERIFIED -> tokens.greenInk
    AuditOutcome.PENDING -> tokens.amberInk
    AuditOutcome.DENIED, AuditOutcome.REVOKED, AuditOutcome.ERROR -> tokens.dangerInk
}

internal fun auditBg(outcome: AuditOutcome, tokens: ParentSecurityTokens): Color = when (outcome) {
    AuditOutcome.ALLOWED, AuditOutcome.VERIFIED -> tokens.greenSurface
    AuditOutcome.PENDING -> tokens.amberSurface
    AuditOutcome.DENIED, AuditOutcome.REVOKED, AuditOutcome.ERROR -> tokens.dangerSurface
}
