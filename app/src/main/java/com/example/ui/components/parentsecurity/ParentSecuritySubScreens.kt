package com.example.ui.components.parentsecurity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.security.ApprovalStatus
import com.example.security.MandatorySecurityBaseline
import com.example.security.PairingTicket
import com.example.security.ParentDeviceStatus
import com.example.security.ParentSecurityUiState
import com.example.security.RuleCategory
import com.example.security.RuleEnforcement
import com.example.security.SensitiveActionApproval
import com.example.security.SensitiveOperationType
import com.example.security.StructuredAiRule
import com.example.ui.theme.DuneTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

// =============================================================================
// Screen 4A — Parent Child-Device Pairing Screen (QR + Single-Use Code + Claims)
// =============================================================================

@Composable
fun ChildDevicePairingScreen(
    state: ParentSecurityUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onGenerateCode: () -> Unit,
    onApproveClaim: (PairingTicket) -> Unit,
    onRejectClaim: (PairingTicket) -> Unit,
    onDismissBanner: () -> Unit
) {
    val fonts = DuneTheme.fonts
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.pageBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("parent_pairing_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (state.errorBanner != null) {
            ParentNoticeBanner(state.errorBanner, isError = true, tokens, uiFont, onDismissBanner)
        }
        if (state.statusBanner != null) {
            ParentNoticeBanner(state.statusBanner, isError = false, tokens, uiFont, onDismissBanner)
        }

        ParentCreamCard(tokens = tokens, contentPadding = 22.dp) {
            Text(
                text = if (isArabic) "إقران جهاز طفل" else "Pair a child device",
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                color = tokens.inkPrimary
            )
            Text(
                text = if (isArabic) {
                    "رموز الإقران مؤقتة (5 دقائق)، موقّعة رقمياً، وصالحة لاستخدام واحد فقط. لا يُربط أي جهاز طفل دون موافقتك الصريحة بالبصمة."
                } else {
                    "Pairing codes are short-lived (5 min), cryptographically signed, and single-use. No child device is enrolled without your biometric approval."
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 20.sp),
                color = tokens.inkSecondary
            )

            val ticket = state.activePairingTicket
            if (ticket != null && ticket.displayCode.isNotBlank()) {
                var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(ticket.codeHash) {
                    while (now < ticket.expiresAtEpochMs) {
                        delay(1000L)
                        now = System.currentTimeMillis()
                    }
                }
                val remaining = ((ticket.expiresAtEpochMs - now) / 1000L).coerceAtLeast(0L)
                val mm = remaining / 60
                val ss = (remaining % 60).toString().padStart(2, '0')

                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ScannableQrCodeView(payload = ticket.qrUri, sizeDp = 212.dp)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(tokens.cardSurfaceMuted)
                                .border(0.8.dp, tokens.borderHairline, RoundedCornerShape(16.dp))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = ticket.displayCode,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = fonts.mono,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 2.5.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = tokens.inkPrimary
                            )
                            IconButton(
                                onClick = { clipboard.setText(AnnotatedString(ticket.displayCode)) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy code", tint = tokens.inkPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    ParentStatusPill(
                        text = if (remaining > 0) {
                            if (isArabic) "بانتظار جهاز الطفل · ينتهي خلال $mm:$ss" else "Waiting for child · expires in $mm:$ss"
                        } else {
                            if (isArabic) "انتهت صلاحية الرمز" else "Code expired"
                        },
                        textColor = if (remaining > 0) tokens.greenInk else tokens.dangerInk,
                        backgroundColor = if (remaining > 0) tokens.greenSurface else tokens.dangerSurface,
                        uiFont = uiFont
                    )
                }
            }

            Button(
                onClick = onGenerateCode,
                enabled = !state.isLoading,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pairing_generate_btn")
            ) {
                Icon(Icons.Outlined.QrCode2, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (ticket != null) {
                        if (isArabic) "إنشاء رمز جديد (بالبصمة)" else "Generate New Code (Biometric)"
                    } else {
                        if (isArabic) "إنشاء رمز QR ومفتاح إقران" else "Generate QR & Pairing Code"
                    },
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        ParentSectionHeader(
            title = if (isArabic) "طلبات الانضمام الواردة (${state.pendingPairingClaims.size})" else "Pending device approvals (${state.pendingPairingClaims.size})",
            uiFont = uiFont,
            tokens = tokens
        )

        if (state.pendingPairingClaims.isEmpty()) {
            ParentCreamCard(tokens = tokens) {
                Text(
                    text = if (isArabic) {
                        "افتح التطبيق على جهاز الطفل ← الإعدادات ← أمان الوالدين ← «الانضمام لعائلة ولي الأمر» ثم أدخل الرمز أعلاه."
                    } else {
                        "On the child device, open Settings → Parent Security → \"Join Parent Family\" and enter the code or scanned QR link."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 20.sp),
                    color = tokens.inkSecondary
                )
            }
        } else {
            state.pendingPairingClaims.forEach { claim ->
                PairingClaimApprovalCard(
                    claim = claim,
                    isArabic = isArabic,
                    uiFont = uiFont,
                    tokens = tokens,
                    onApprove = { onApproveClaim(claim) },
                    onReject = { onRejectClaim(claim) }
                )
            }
        }
    }
}

@Composable
internal fun PairingClaimApprovalCard(
    claim: PairingTicket,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    ParentCreamCard(tokens = tokens, borderColor = tokens.blueBorder) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tokens.blueSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Devices, null, tint = tokens.blueInk, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = claim.childProfileLabel ?: (if (isArabic) "جهاز طفل" else "Child device"),
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = claim.childDeviceName ?: "Android Device",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = DuneTheme.fonts.latin,
                            textDirection = TextDirection.Ltr
                        ),
                        color = tokens.inkSecondary
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onReject,
                shape = CircleShape,
                border = BorderStroke(0.8.dp, tokens.dangerInk.copy(alpha = 0.4f)),
                modifier = Modifier.weight(1f).height(44.dp)
            ) {
                Text(if (isArabic) "رفض" else "Reject", fontFamily = uiFont, color = tokens.dangerInk)
            }
            Button(
                onClick = onApprove,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.greenInk, contentColor = Color.White),
                modifier = Modifier.weight(1f).height(44.dp)
            ) {
                Icon(Icons.Outlined.Fingerprint, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isArabic) "موافقة" else "Approve", fontFamily = uiFont, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// =============================================================================
// Screen 4B — Child "Join Parent Family" Flow
// =============================================================================

@Composable
fun JoinParentFamilyScreen(
    state: ParentSecurityUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onSubmitJoin: (codeOrQr: String, profileLabel: String) -> Unit,
    onDismissBanner: () -> Unit
) {
    var codeInput by remember { mutableStateOf("") }
    var profileInput by remember(state.authUser?.displayName) {
        mutableStateOf(state.authUser?.displayName.orEmpty())
    }
    val fonts = DuneTheme.fonts

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.pageBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("child_join_family_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (state.errorBanner != null) {
            ParentNoticeBanner(state.errorBanner, isError = true, tokens, uiFont, onDismissBanner)
        }
        if (state.statusBanner != null) {
            ParentNoticeBanner(state.statusBanner, isError = false, tokens, uiFont, onDismissBanner)
        }

        ParentCreamCard(tokens = tokens, contentPadding = 22.dp) {
            Text(
                text = if (isArabic) "الانضمام لعائلة ولي الأمر" else "Join Parent Family",
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                color = tokens.inkPrimary
            )
            Text(
                text = if (isArabic) {
                    "أدخل رمز الإقران المؤقت الظاهر على جهاز ولي الأمر أو الصق محتوى رمز QR (dune://pair?...)."
                } else {
                    "Enter the temporary pairing code shown on the parent device or paste the scanned QR link (dune://pair?...)."
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 20.sp),
                color = tokens.inkSecondary
            )

            OutlinedTextField(
                value = profileInput,
                onValueChange = { if (it.length <= 60) profileInput = it },
                label = { Text(if (isArabic) "اسم ملف الطفل" else "Child profile name", fontFamily = uiFont) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("join_child_name_input")
            )

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    label = { Text(if (isArabic) "رمز الإقران أو رابط QR" else "Pairing code or QR URI", fontFamily = uiFont) },
                    placeholder = { Text("ABCD-EFGH") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = fonts.mono,
                        textDirection = TextDirection.Ltr
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("join_code_input")
                )
            }

            Button(
                onClick = { onSubmitJoin(codeInput, profileInput) },
                enabled = !state.isLoading && codeInput.trim().length >= 6,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("join_submit_btn")
            ) {
                Text(
                    text = if (isArabic) "طلب الانضمام والتحقق من التوقيع" else "Verify Ticket & Request Enrollment",
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

// =============================================================================
// Screen 5 — Sensitive Action Approval Request Detail
// =============================================================================

@Composable
fun ApprovalRequestDetailScreen(
    approval: SensitiveActionApproval?,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onApprove: (SensitiveActionApproval) -> Unit,
    onReject: (SensitiveActionApproval) -> Unit
) {
    val fonts = DuneTheme.fonts
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.pageBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("parent_approval_detail_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (approval == null) {
            ParentCreamCard(tokens = tokens) {
                Text(
                    text = if (isArabic) "لم يتم العثور على طلب الموافقة." else "Approval request not found.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont),
                    color = tokens.inkSecondary
                )
            }
            return
        }

        val isPending = approval.status == ApprovalStatus.PENDING
        ParentCreamCard(tokens = tokens, contentPadding = 22.dp) {
            ParentStatusPill(
                text = when (approval.status) {
                    ApprovalStatus.PENDING -> if (isArabic) "بانتظار قرارك" else "Pending decision"
                    ApprovalStatus.APPROVED -> if (isArabic) "تمت الموافقة (موقّعة)" else "Approved (signed)"
                    ApprovalStatus.REJECTED -> if (isArabic) "مرفوض" else "Rejected"
                    ApprovalStatus.CONSUMED -> if (isArabic) "مُنفَّذ (مُستهلك)" else "Consumed"
                    ApprovalStatus.EXPIRED -> if (isArabic) "منتهي الصلاحية" else "Expired"
                },
                textColor = if (approval.status == ApprovalStatus.APPROVED) tokens.greenInk
                else if (isPending) tokens.amberInk else tokens.dangerInk,
                backgroundColor = if (approval.status == ApprovalStatus.APPROVED) tokens.greenSurface
                else if (isPending) tokens.amberSurface else tokens.dangerSurface,
                uiFont = uiFont
            )

            Text(
                text = approval.operationTitle,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                color = tokens.inkPrimary
            )

            HorizontalDivider(thickness = 0.7.dp, color = tokens.borderHairline)

            DetailField(
                label = if (isArabic) "ملف الطفل الطالب" else "Requesting child profile",
                value = approval.childProfileLabel,
                uiFont = uiFont,
                tokens = tokens
            )
            DetailField(
                label = if (isArabic) "نوع العملية المطلوبة" else "Requested operation",
                value = if (isArabic) approval.operationType.titleAr else approval.operationType.titleEn,
                uiFont = uiFont,
                tokens = tokens
            )
            DetailField(
                label = if (isArabic) "الوجهة أو المستلم" else "Destination / recipient",
                value = approval.destination.ifBlank { if (isArabic) "داخل التطبيق" else "In-app" },
                uiFont = uiFont,
                tokens = tokens,
                forceLtr = approval.destination.contains(".") || approval.destination.contains("@")
            )
            DetailField(
                label = if (isArabic) "البيانات أو الموارد المتأثرة بالضبط" else "Exact data or resources affected",
                value = approval.affectedResources,
                uiFont = uiFont,
                tokens = tokens
            )
            DetailField(
                label = if (isArabic) "الآثار المحتملة" else "Potential consequences",
                value = approval.consequences,
                uiFont = uiFont,
                tokens = tokens,
                valueColor = tokens.amberInk
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "Digest: ${approval.payloadSha256.take(20)}…",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono, fontSize = 10.5.sp),
                    color = tokens.inkSecondary
                )
            }

            if (isPending) {
                Text(
                    text = if (isArabic) {
                        "تُربط الموافقة بتوقيع بصمتك بهذه العملية فقط وبصلاحية 3 دقائق ولمرة واحدة، ولا يمكن نقلها لأي عملية أخرى."
                    } else {
                        "Your biometric approval is cryptographically bound to this exact operation (single-use, 3-min TTL) and cannot authorize any other action."
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont, lineHeight = 17.sp),
                    color = tokens.inkSecondary
                )
                Button(
                    onClick = { onApprove(approval) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.greenInk, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("approval_approve_btn")
                ) {
                    Icon(Icons.Outlined.Fingerprint, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isArabic) "موافقة بالبصمة (لمرة واحدة)" else "Approve with Biometrics", fontFamily = uiFont, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { onReject(approval) },
                    shape = CircleShape,
                    border = BorderStroke(0.9.dp, tokens.dangerInk.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("approval_reject_btn")
                ) {
                    Text(if (isArabic) "رفض العملية" else "Reject Operation", fontFamily = uiFont, color = tokens.dangerInk, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun DetailField(
    label: String,
    value: String,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    valueColor: Color = tokens.inkPrimary,
    forceLtr: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
            color = tokens.inkSecondary
        )
        if (forceLtr) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = DuneTheme.fonts.latin,
                        fontWeight = FontWeight.Medium,
                        textDirection = TextDirection.Ltr
                    ),
                    color = valueColor
                )
            }
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
                color = valueColor
            )
        }
    }
}

// =============================================================================
// Screen 6 — AI Rules Management (Mandatory System vs Parent-Defined)
// =============================================================================

@Composable
fun AiRulesManagementScreen(
    state: ParentSecurityUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onSaveRule: (StructuredAiRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onDismissBanner: () -> Unit
) {
    var editingRule by remember { mutableStateOf<StructuredAiRule?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val mandatoryRules = MandatorySecurityBaseline.rules
    val customRules = state.effectiveRules.filter { !it.mandatory }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.pageBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("parent_rules_manager_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (state.errorBanner != null) {
            ParentNoticeBanner(state.errorBanner, isError = true, tokens, uiFont, onDismissBanner)
        }
        if (state.statusBanner != null) {
            ParentNoticeBanner(state.statusBanner, isError = false, tokens, uiFont, onDismissBanner)
        }

        Button(
            onClick = { showCreateDialog = true },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("rules_add_new_btn")
        ) {
            Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isArabic) "إضافة قاعدة جديدة (موقّعة بالبصمة)" else "Add Parent Rule (Biometric Signed)",
                fontFamily = uiFont,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Parent-defined editable rules
        ParentSectionHeader(
            title = if (isArabic) "قواعد ولي الأمر (${customRules.size})" else "Parent-defined policies (${customRules.size})",
            uiFont = uiFont,
            tokens = tokens
        )
        if (customRules.isEmpty()) {
            ParentCreamCard(tokens = tokens) {
                Text(
                    text = if (isArabic) {
                        "لا توجد قواعد مخصّصة بعد. أضف قاعدة قابلة للتنفيذ عبر محرك السياسات (مثلاً: حظر مواضيع محددة أو اشتراط الموافقة)."
                    } else {
                        "No custom rules yet. Add structured rules enforced directly by the independent Policy Engine."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 19.sp),
                    color = tokens.inkSecondary
                )
            }
        } else {
            customRules.forEach { rule ->
                ParentCreamCard(tokens = tokens, contentPadding = 16.dp) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Security, null, tint = tokens.blueInk, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = rule.displayTitle(isArabic),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                                color = tokens.inkPrimary
                            )
                            if (rule.displayDescription(isArabic).isNotBlank()) {
                                Text(
                                    text = rule.displayDescription(isArabic),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 18.sp),
                                    color = tokens.inkSecondary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ParentStatusPill(
                                    text = if (isArabic) rule.category.labelAr else rule.category.labelEn,
                                    textColor = tokens.inkSecondary,
                                    backgroundColor = tokens.cardSurfaceMuted,
                                    uiFont = uiFont
                                )
                                ParentStatusPill(
                                    text = if (isArabic) rule.enforcement.labelAr else rule.enforcement.labelEn,
                                    textColor = if (rule.enforcement == RuleEnforcement.BLOCK) tokens.dangerInk else tokens.amberInk,
                                    backgroundColor = if (rule.enforcement == RuleEnforcement.BLOCK) tokens.dangerSurface else tokens.amberSurface,
                                    uiFont = uiFont
                                )
                            }
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { onSaveRule(rule.copy(enabled = it)) },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = tokens.greenInk,
                                checkedThumbColor = Color.White,
                                checkedBorderColor = Color.Transparent
                            )
                        )
                    }
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { editingRule = rule }) {
                            Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(15.dp), tint = tokens.inkPrimary)
                            Spacer(Modifier.width(4.dp))
                            Text(if (isArabic) "تعديل" else "Edit", fontFamily = uiFont, color = tokens.inkPrimary, fontSize = 12.sp)
                        }
                        TextButton(onClick = { onDeleteRule(rule.ruleId) }) {
                            Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(15.dp), tint = tokens.dangerInk)
                            Spacer(Modifier.width(4.dp))
                            Text(if (isArabic) "حذف" else "Remove", fontFamily = uiFont, color = tokens.dangerInk, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Mandatory system security policies (non-removable, non-disableable!)
        ParentSectionHeader(
            title = if (isArabic) "سياسات الأمان الإلزامية للنظام (${mandatoryRules.size})" else "Mandatory system security policies (${mandatoryRules.size})",
            uiFont = uiFont,
            tokens = tokens
        )
        mandatoryRules.forEach { rule ->
            ParentCreamCard(tokens = tokens, contentPadding = 16.dp, borderColor = tokens.greenBorder) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Lock, null, tint = tokens.greenInk, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = rule.displayTitle(isArabic),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                            color = tokens.inkPrimary
                        )
                        Text(
                            text = rule.displayDescription(isArabic),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 18.sp),
                            color = tokens.inkSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ParentStatusPill(
                                text = if (isArabic) "إلزامي · غير قابل للحذف" else "Mandatory · Locked",
                                textColor = tokens.greenInk,
                                backgroundColor = tokens.greenSurface,
                                uiFont = uiFont
                            )
                            ParentStatusPill(
                                text = if (isArabic) rule.category.labelAr else rule.category.labelEn,
                                textColor = tokens.inkSecondary,
                                backgroundColor = tokens.cardSurfaceMuted,
                                uiFont = uiFont
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (showCreateDialog || editingRule != null) {
        RuleEditorDialog(
            initial = editingRule,
            isArabic = isArabic,
            uiFont = uiFont,
            tokens = tokens,
            onDismiss = {
                showCreateDialog = false
                editingRule = null
            },
            onSave = { saved ->
                showCreateDialog = false
                editingRule = null
                onSaveRule(saved)
            }
        )
    }
}

@Composable
private fun RuleEditorDialog(
    initial: StructuredAiRule?,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onDismiss: () -> Unit,
    onSave: (StructuredAiRule) -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial?.displayTitle(isArabic).orEmpty()) }
    var description by remember(initial) { mutableStateOf(initial?.displayDescription(isArabic).orEmpty()) }
    var keywords by remember(initial) { mutableStateOf(initial?.keywordPatterns?.joinToString(", ").orEmpty()) }
    var category by remember(initial) { mutableStateOf(initial?.category ?: RuleCategory.CONTENT) }
    var enforcement by remember(initial) { mutableStateOf(initial?.enforcement ?: RuleEnforcement.BLOCK) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.cardSurface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (initial == null) {
                    if (isArabic) "إضافة قاعدة جديدة" else "Add AI rule"
                } else {
                    if (isArabic) "تعديل القاعدة" else "Edit AI rule"
                },
                fontFamily = uiFont,
                fontWeight = FontWeight.SemiBold,
                color = tokens.inkPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 120) title = it },
                    label = { Text(if (isArabic) "عنوان القاعدة" else "Rule title", fontFamily = uiFont) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("rule_dialog_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 240) description = it },
                    label = { Text(if (isArabic) "الشرح" else "Explanation", fontFamily = uiFont) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = keywords,
                    onValueChange = { if (it.length <= 200) keywords = it },
                    label = { Text(if (isArabic) "كلمات التنفيذ (مفصولة بفاصلة)" else "Trigger keywords (comma-separated)", fontFamily = uiFont) },
                    placeholder = { Text(if (isArabic) "مثال: رعب، تسوق، رقم الهاتف" else "e.g. horror, checkout, phone") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = if (isArabic) "الفئة" else "Category",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                    color = tokens.inkSecondary
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RuleCategory.entries.forEach { cat ->
                        val picked = cat == category
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(if (picked) tokens.blueSurface else tokens.cardSurfaceMuted)
                                .border(0.8.dp, if (picked) tokens.blueBorder else tokens.borderHairline, CircleShape)
                                .clickable { category = cat }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isArabic) cat.labelAr else cat.labelEn,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                                color = if (picked) tokens.blueInk else tokens.inkPrimary
                            )
                        }
                    }
                }
                Text(
                    text = if (isArabic) "طريقة التنفيذ" else "Enforcement",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                    color = tokens.inkSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RuleEnforcement.entries.forEach { enf ->
                        val picked = enf == enforcement
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (picked) tokens.blueSurface else tokens.cardSurfaceMuted)
                                .border(0.8.dp, if (picked) tokens.blueBorder else tokens.borderHairline, RoundedCornerShape(12.dp))
                                .clickable { enforcement = enf }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isArabic) enf.labelAr else enf.labelEn,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.Medium),
                                color = if (picked) tokens.blueInk else tokens.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.trim().isNotEmpty(),
                onClick = {
                    val trimmed = title.trim()
                    val parsedKws = keywords.split(",", "،")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .take(12)
                    val targetOp = when (category) {
                        RuleCategory.PURCHASES -> SensitiveOperationType.PURCHASE
                        RuleCategory.PRIVACY -> SensitiveOperationType.SHARE_PERSONAL_DATA
                        RuleCategory.FILES -> SensitiveOperationType.DELETE_FILE
                        RuleCategory.MESSAGING -> SensitiveOperationType.EXTERNAL_MESSAGE
                        else -> null
                    }
                    onSave(
                        StructuredAiRule(
                            ruleId = initial?.ruleId ?: "usr_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                            titleAr = trimmed,
                            titleEn = trimmed,
                            descriptionAr = description.trim(),
                            descriptionEn = description.trim(),
                            category = category,
                            enforcement = enforcement,
                            mandatory = false,
                            enabled = initial?.enabled ?: true,
                            targetOperation = targetOp,
                            keywordPatterns = parsedKws
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk)
            ) {
                Text(if (isArabic) "حفظ وتوقيع" else "Save & Sign", fontFamily = uiFont)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isArabic) "إلغاء" else "Cancel", fontFamily = uiFont, color = tokens.inkSecondary)
            }
        }
    )
}

// =============================================================================
// Full Security Audit Log Screen (Hash-Chained, Append-Only)
// =============================================================================

@Composable
fun SecurityAuditLogScreen(
    state: ParentSecurityUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens
) {
    val fonts = DuneTheme.fonts
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.pageBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("parent_audit_log_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ParentCreamCard(
            tokens = tokens,
            backgroundColor = if (state.auditChainValid) tokens.greenSurface else tokens.dangerSurface,
            borderColor = if (state.auditChainValid) tokens.greenBorder else tokens.dangerInk.copy(alpha = 0.35f),
            contentPadding = 14.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    imageVector = if (state.auditChainValid) Icons.Outlined.VerifiedUser else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = if (state.auditChainValid) tokens.greenInk else tokens.dangerInk
                )
                Text(
                    text = if (state.auditChainValid) {
                        if (isArabic) "سجل للإضافة فقط · سلسلة التجزئة SHA-256 سليمة ولم يتم التلاعب بها." else "Append-only log · SHA-256 hash chain verified intact."
                    } else {
                        if (isArabic) "تحذير: تم رصد عدم تطابق في سلسلة تجزئة السجل." else "Warning: Audit log hash chain mismatch detected."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont),
                    color = if (state.auditChainValid) tokens.greenInk else tokens.dangerInk
                )
            }
        }

        if (state.auditEntries.isEmpty()) {
            ParentCreamCard(tokens = tokens) {
                Text(
                    text = if (isArabic) "لا توجد أحداث أمنية مسجّلة حتى الآن." else "No security audit events yet.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont),
                    color = tokens.inkSecondary
                )
            }
        } else {
            state.auditEntries.forEach { entry ->
                ParentCreamCard(tokens = tokens, contentPadding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = entry.eventType,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fonts.mono,
                                    fontWeight = FontWeight.Bold,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = tokens.inkPrimary
                            )
                        }
                        ParentStatusPill(
                            text = if (isArabic) entry.outcome.labelAr else entry.outcome.labelEn,
                            textColor = auditColor(entry.outcome, tokens),
                            backgroundColor = auditBg(entry.outcome, tokens),
                            uiFont = uiFont
                        )
                    }
                    Text(
                        text = entry.summary,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 19.sp),
                        color = tokens.inkPrimary
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = "${fmt.format(Date(entry.occurredAtEpochMs))} · ${entry.actorRole} · v${entry.policyVersion} · #${entry.entryHash.take(10)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono, fontSize = 10.sp),
                            color = tokens.inkSecondary
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

// =============================================================================
// High-Assurance Parent Device Revocation & Replacement Screen
// =============================================================================

@Composable
fun ParentDeviceRecoveryScreen(
    state: ParentSecurityUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onRevokeDevice: (recoveryCode: String) -> Unit,
    onRegisterReplacement: () -> Unit,
    onDismissBanner: () -> Unit
) {
    var recoveryInput by remember { mutableStateOf("") }
    val fonts = DuneTheme.fonts
    val clipboard = LocalClipboardManager.current
    val isRevoked = state.family?.parentDeviceStatus == ParentDeviceStatus.REVOKED

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.pageBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("parent_device_recovery_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (state.errorBanner != null) {
            ParentNoticeBanner(state.errorBanner, isError = true, tokens, uiFont, onDismissBanner)
        }
        if (state.statusBanner != null) {
            ParentNoticeBanner(state.statusBanner, isError = false, tokens, uiFont, onDismissBanner)
        }

        if (state.newRecoveryCodeAfterReplace != null) {
            ParentCreamCard(tokens = tokens, borderColor = tokens.greenBorder) {
                ParentStatusPill(
                    text = if (isArabic) "رمز الاسترداد الجديد (يُعرض مرة واحدة)" else "New recovery code (shown once)",
                    textColor = tokens.greenInk,
                    backgroundColor = tokens.greenSurface,
                    uiFont = uiFont
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.cardSurfaceMuted)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.newRecoveryCodeAfterReplace,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = fonts.mono, fontWeight = FontWeight.Bold),
                            color = tokens.inkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { clipboard.setText(AnnotatedString(state.newRecoveryCodeAfterReplace)) }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy", tint = tokens.inkPrimary)
                        }
                    }
                }
            }
        }

        ParentCreamCard(tokens = tokens, contentPadding = 22.dp) {
            Text(
                text = if (isArabic) "استبدال جهاز ولي الأمر عالي الموثوقية" else "High-assurance device replacement",
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                color = tokens.inkPrimary
            )
            Text(
                text = if (isArabic) {
                    "لا يُستبدل جهاز ولي الأمر تلقائياً عبر البريد الإلكتروني وحده. يجب أولاً إلغاء الجهاز السابق ومفاتيحه باستخدام رمز الاسترداد المحفوظ، ثم تسجيل الجهاز البديل ببصمة ومفتاح جديدين."
                } else {
                    "A parent device is never replaced through email login alone. First revoke the previous device and its credentials with your recovery code, then register a replacement with a fresh biometric key."
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 20.sp),
                color = tokens.inkSecondary
            )

            if (!isRevoked) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = recoveryInput,
                        onValueChange = { recoveryInput = it },
                        label = { Text(if (isArabic) "رمز الاسترداد (20 حرفاً)" else "20-char recovery code", fontFamily = uiFont) },
                        placeholder = { Text("XXXX-XXXX-XXXX-XXXX-XXXX") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = fonts.mono, textDirection = TextDirection.Ltr),
                        modifier = Modifier.fillMaxWidth().testTag("recovery_code_input")
                    )
                }
                Button(
                    onClick = { onRevokeDevice(recoveryInput) },
                    enabled = !state.isLoading && recoveryInput.trim().length >= 16,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.dangerInk, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("recovery_revoke_btn")
                ) {
                    Text(
                        text = if (isArabic) "الخطوة 1: إلغاء الجهاز السابق ومفاتيحه" else "Step 1: Revoke Previous Device",
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                ParentStatusPill(
                    text = if (isArabic) "تم إلغاء الجهاز السابق" else "Previous device revoked",
                    textColor = tokens.greenInk,
                    backgroundColor = tokens.greenSurface,
                    uiFont = uiFont
                )
                Button(
                    onClick = onRegisterReplacement,
                    enabled = !state.isLoading,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("recovery_register_replacement_btn")
                ) {
                    Icon(Icons.Outlined.Fingerprint, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isArabic) "الخطوة 2: تسجيل هذا الجهاز البديل بالبصمة" else "Step 2: Register Replacement Device",
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
