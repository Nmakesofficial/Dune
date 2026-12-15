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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.SafetyLevel
import com.example.security.MandatorySecurityBaseline
import com.example.security.PairingTicket
import com.example.security.ParentSecurityUiState
import com.example.security.SensitiveOperationType
import com.example.ui.theme.DuneTheme
import kotlinx.coroutines.delay

/**
 * Screen 2 — Progressive 7-Step First-Time Setup Wizard.
 * Each step shows one clear title, one short explanation, one primary action, and a clean progress indicator.
 */
@Composable
fun ParentSecuritySetupWizardScreen(
    state: ParentSecurityUiState,
    isArabic: Boolean,
    uiFont: FontFamily,
    tokens: ParentSecurityTokens,
    onSignInGoogle: () -> Unit,
    onAdvanceStep: (Int) -> Unit,
    onEnrollBiometric: () -> Unit,
    onRegisterDevice: () -> Unit,
    onAcknowledgeRecovery: () -> Unit,
    onGeneratePairingCode: () -> Unit,
    onApprovePairingClaim: (PairingTicket) -> Unit,
    onRejectPairingClaim: (PairingTicket) -> Unit,
    onUpdateConfig: (SafetyLevel, Set<SensitiveOperationType>, Boolean) -> Unit,
    onActivateProtection: () -> Unit,
    onOpenJoinFamily: () -> Unit,
    onOpenSystemBiometricSettings: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val draft = state.setupDraft
    val step = draft.stepIndex.coerceIn(0, 6)
    val totalSteps = 7
    val clipboard = LocalClipboardManager.current
    val fonts = DuneTheme.fonts

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.pageBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("parent_setup_wizard"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Simple progress indicator
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isArabic) "الخطوة ${step + 1} من $totalSteps" else "Step ${step + 1} of $totalSteps",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = tokens.inkSecondary
                )
                Text(
                    text = "${((step + 1) * 100) / totalSteps}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono),
                    color = tokens.inkSecondary
                )
            }
            LinearProgressIndicator(
                progress = { (step + 1).toFloat() / totalSteps.toFloat() },
                color = tokens.inkPrimary,
                trackColor = tokens.borderHairline,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
            )
        }

        if (state.errorBanner != null) {
            ParentNoticeBanner(state.errorBanner, isError = true, tokens, uiFont, onDismissBanner)
        }
        if (state.statusBanner != null) {
            ParentNoticeBanner(state.statusBanner, isError = false, tokens, uiFont, onDismissBanner)
        }

        when (step) {
            // STEP 1 — Parent Introduction
            0 -> ParentCreamCard(tokens = tokens, contentPadding = 24.dp) {
                WizardStepIcon(Icons.Outlined.Shield, tokens)
                Text(
                    text = if (isArabic) "أمان الوالدين" else "Parent Security",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = tokens.inkPrimary
                )
                Text(
                    text = if (isArabic) {
                        "احمِ تجربة الذكاء الاصطناعي الخاصة بك عبر تفويض ولي الأمر وضوابط الأمان على مستوى التطبيق فقط."
                    } else {
                        "Protect your AI experience with parental authorization and application-level safety controls."
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont, lineHeight = 23.sp),
                    color = tokens.inkSecondary
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = { onAdvanceStep(1) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wizard_step1_next")
                ) {
                    Text(
                        text = if (isArabic) "إعداد حماية الوالدين" else "Set Up Parent Protection",
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                TextButton(
                    onClick = onOpenJoinFamily,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isArabic) "هل هذا جهاز طفل؟ انضم لعائلة ولي الأمر" else "Child device? Join Parent Family",
                        fontFamily = uiFont,
                        color = tokens.inkSecondary
                    )
                }
            }

            // STEP 2 — Parent Email Verification (via Google Sign-In Credential Manager)
            1 -> ParentCreamCard(tokens = tokens, contentPadding = 24.dp) {
                WizardStepIcon(Icons.Outlined.MailOutline, tokens)
                Text(
                    text = if (isArabic) "بريد ولي الأمر الموثّق" else "Parent Email",
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary
                )
                Text(
                    text = if (isArabic) {
                        "وثّق ملكية بريد ولي الأمر الوحيد عبر Google Sign-In. معرفة البريد أو تسجيل الدخول به لا يمنح صلاحيات ولي الأمر بمفرده أبداً."
                    } else {
                        "Verify ownership of the sole parent email via Google Sign-In. Email verification alone never grants parental permissions."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 21.sp),
                    color = tokens.inkSecondary
                )

                val user = state.authUser
                if (user != null && user.emailVerified && user.email.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(tokens.greenSurface)
                            .border(0.8.dp, tokens.greenBorder, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.CheckCircle, null, tint = tokens.greenInk, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isArabic) "بريد موثّق عبر Google" else "Verified via Google",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                                color = tokens.greenInk
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = user.email,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = fonts.latin,
                                        textDirection = TextDirection.Ltr
                                    ),
                                    color = tokens.inkPrimary
                                )
                            }
                        }
                    }
                    Button(
                        onClick = { onAdvanceStep(2) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wizard_step2_next")
                    ) {
                        Text(if (isArabic) "المتابعة" else "Continue", fontFamily = uiFont, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Button(
                        onClick = onSignInGoogle,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wizard_step2_google_btn")
                    ) {
                        Text(
                            text = if (isArabic) "تسجيل الدخول وتوثيق البريد عبر Google" else "Sign in with Google to verify",
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // STEP 3 — Biometric Enrollment & Keystore Key Generation
            2 -> ParentCreamCard(tokens = tokens, contentPadding = 24.dp) {
                WizardStepIcon(Icons.Outlined.Fingerprint, tokens)
                Text(
                    text = if (isArabic) "تفعيل البصمة ومفتاح التوقيع" else "Biometric Enrollment",
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary
                )
                Text(
                    text = if (isArabic) {
                        "تُستخدم المصادقة الحيوية القوية في أندرويد لإنشاء مفتاح تشفير خاص داخل Android Keystore لا يغادر جهازك أبداً. لن يتم التراجع تلقائياً لرمز PIN أو البريد."
                    } else {
                        "Strong Android biometrics protect a private signing key inside Android Keystore that never leaves your device. Setup will not fall back to weaker auth."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 21.sp),
                    color = tokens.inkSecondary
                )

                val avail = state.biometricAvailability
                if (!avail.strongAvailable) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(tokens.dangerSurface)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = tokens.dangerInk, modifier = Modifier.size(19.dp))
                        Text(
                            text = if (isArabic) avail.messageAr else avail.messageEn,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 19.sp),
                            color = tokens.dangerInk
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenSystemBiometricSettings,
                        shape = CircleShape,
                        border = BorderStroke(0.8.dp, tokens.borderHairline),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(
                            text = if (isArabic) "فتح إعدادات البصمة في أندرويد" else "Open Android Biometric Settings",
                            fontFamily = uiFont,
                            color = tokens.inkPrimary
                        )
                    }
                } else {
                    Button(
                        onClick = onEnrollBiometric,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wizard_step3_enroll_btn")
                    ) {
                        Icon(Icons.Outlined.Fingerprint, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (draft.biometricKeyReady) {
                                if (isArabic) "المفتاح جاهز · إعادة التحقق" else "Key ready · Verify again"
                            } else {
                                if (isArabic) "إنشاء المفتاح والتحقق بالبصمة" else "Create Key & Verify Biometrics"
                            },
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // STEP 4 — Single Trusted Parent Device Registration + One-Time Recovery Code
            3 -> ParentCreamCard(tokens = tokens, contentPadding = 24.dp) {
                WizardStepIcon(Icons.Outlined.Smartphone, tokens)
                Text(
                    text = if (isArabic) "تسجيل الجهاز الموثوق الوحيد" else "Trusted Device Registration",
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary
                )
                if (!draft.deviceRegistered) {
                    Text(
                        text = if (isArabic) {
                            "سيتم ربط «${state.localDeviceName}» ومفتاحه العام كجهاز ولي الأمر الوحيد المصرّح له. سيرفض الخادم أي محاولة لتسجيل جهاز ولي أمر ثانٍ."
                        } else {
                            "Bind \"${state.localDeviceName}\" and its public key as the sole trusted parent device. Any second parent device registration will be rejected."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 21.sp),
                        color = tokens.inkSecondary
                    )
                    Button(
                        onClick = onRegisterDevice,
                        enabled = !state.isLoading,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wizard_step4_register_btn")
                    ) {
                        Text(
                            text = if (isArabic) "تسجيل هذا الجهاز بالبصمة" else "Register This Device",
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    ParentStatusPill(
                        text = if (isArabic) "تم التسجيل كجهاز وحيد" else "Registered as sole parent device",
                        textColor = tokens.greenInk,
                        backgroundColor = tokens.greenSurface,
                        uiFont = uiFont
                    )
                    Text(
                        text = if (isArabic) {
                            "احفظ رمز الاسترداد عالي الموثوقية أدناه في مكان آمن الآن — يُعرض مرة واحدة فقط، ويُطلب لإلغاء هذا الجهاز واستبداله عند فقدانه."
                        } else {
                            "Save this single-use high-assurance recovery code somewhere safe now — it is shown once and is required to revoke & replace a lost parent device."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 20.sp),
                        color = tokens.inkSecondary
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(tokens.cardSurfaceMuted)
                                .border(0.8.dp, tokens.borderHairline, RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = draft.generatedRecoveryCodeOnce,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = fonts.mono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = tokens.inkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(draft.generatedRecoveryCodeOnce))
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy recovery code", tint = tokens.inkPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .fillMaxWidth()
                            .clickable { onAcknowledgeRecovery() },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = draft.recoveryCodeAcknowledged,
                            onCheckedChange = { onAcknowledgeRecovery() },
                            colors = CheckboxDefaults.colors(checkedColor = tokens.inkPrimary)
                        )
                        Text(
                            text = if (isArabic) "حفظت رمز الاسترداد في مكان آمن" else "I saved my recovery code safely",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont),
                            color = tokens.inkPrimary
                        )
                    }
                    Button(
                        onClick = { onAdvanceStep(4) },
                        enabled = draft.recoveryCodeAcknowledged,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wizard_step4_continue_btn")
                    ) {
                        Text(if (isArabic) "التالي: إقران جهاز الطفل" else "Next: Pair Child Device", fontFamily = uiFont, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // STEP 5 — Child Device Pairing (Optional during setup, single-use QR + code)
            4 -> ParentCreamCard(tokens = tokens, contentPadding = 22.dp) {
                WizardStepIcon(Icons.Outlined.QrCode2, tokens)
                Text(
                    text = if (isArabic) "إقران جهاز الطفل" else "Child Device Pairing",
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary
                )
                Text(
                    text = if (isArabic) {
                        "أنشئ رمز QR ورمز إقران مؤقتاً (صالحاً لمرة واحدة لمدة 5 دقائق). يمكنك أيضاً تخطي هذه الخطوة والإقران لاحقاً."
                    } else {
                        "Generate a single-use temporary QR and pairing code (5 min TTL). You can also skip and pair later."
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
                    val remainingSec = ((ticket.expiresAtEpochMs - now) / 1000L).coerceAtLeast(0L)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ScannableQrCodeView(payload = ticket.qrUri, sizeDp = 176.dp)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = ticket.displayCode,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = fonts.mono,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 2.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = tokens.inkPrimary
                            )
                        }
                        Text(
                            text = if (remainingSec > 0) {
                                if (isArabic) "ينتهي خلال ${remainingSec / 60}:${(remainingSec % 60).toString().padStart(2, '0')}"
                                else "Expires in ${remainingSec / 60}:${(remainingSec % 60).toString().padStart(2, '0')}"
                            } else {
                                if (isArabic) "انتهت الصلاحية" else "Expired"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                            color = if (remainingSec > 0) tokens.greenInk else tokens.dangerInk
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onGeneratePairingCode,
                        shape = CircleShape,
                        border = BorderStroke(0.8.dp, tokens.borderHairline),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Outlined.QrCode2, null, modifier = Modifier.size(18.dp), tint = tokens.inkPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isArabic) "إنشاء رمز إقران مؤقت" else "Generate Temporary Pairing Code", fontFamily = uiFont, color = tokens.inkPrimary)
                    }
                }

                state.pendingPairingClaims.forEach { claim ->
                    PairingClaimApprovalCard(
                        claim = claim,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        tokens = tokens,
                        onApprove = { onApprovePairingClaim(claim) },
                        onReject = { onRejectPairingClaim(claim) }
                    )
                }

                Button(
                    onClick = { onAdvanceStep(5) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wizard_step5_next")
                ) {
                    Text(
                        text = if (state.activeChildCount > 0) {
                            if (isArabic) "المتابعة" else "Continue"
                        } else {
                            if (isArabic) "المتابعة (تخطّ الآن)" else "Continue (Pair later)"
                        },
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // STEP 6 — Configure Protection
            5 -> ParentCreamCard(tokens = tokens, contentPadding = 22.dp) {
                WizardStepIcon(Icons.Outlined.Tune, tokens)
                Text(
                    text = if (isArabic) "ضبط مستوى الحماية" else "Configure Protection",
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary
                )
                Text(
                    text = if (isArabic) {
                        "اختر مستوى الأمان والعمليات التي تتطلب موافقتك الفورية بالبصمة."
                    } else {
                        "Choose the safety tier and which sensitive actions require your biometric approval."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 20.sp),
                    color = tokens.inkSecondary
                )
                SecurityLevelSelectorRow(
                    selectedLevel = draft.securityLevel,
                    isArabic = isArabic,
                    uiFont = uiFont,
                    tokens = tokens,
                    onSelect = { lvl ->
                        onUpdateConfig(
                            lvl,
                            MandatorySecurityBaseline.defaultApprovalActionsFor(lvl).toSet(),
                            draft.summaryEnabled
                        )
                    }
                )
                HorizontalDivider(thickness = 0.7.dp, color = tokens.borderHairline)
                Text(
                    text = if (isArabic) "عمليات تتطلب موافقة ولي الأمر:" else "Actions requiring approval:",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary
                )
                SensitiveOperationType.entries.filter { it != SensitiveOperationType.POLICY_CHANGE }.forEach { op ->
                    val mandatoryOp = op == SensitiveOperationType.PURCHASE ||
                        op == SensitiveOperationType.SHARE_PERSONAL_DATA ||
                        op == SensitiveOperationType.DELETE_FILE ||
                        draft.securityLevel == SafetyLevel.STRICT
                    val checked = mandatoryOp || op in draft.requireApprovalActions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isArabic) op.titleAr else op.titleEn,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont),
                            color = tokens.inkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = checked,
                            enabled = !mandatoryOp,
                            onCheckedChange = { on ->
                                val next = draft.requireApprovalActions.toMutableSet()
                                if (on) next.add(op) else next.remove(op)
                                onUpdateConfig(draft.securityLevel, next, draft.summaryEnabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = tokens.greenInk,
                                checkedThumbColor = Color.White,
                                checkedBorderColor = Color.Transparent
                            )
                        )
                    }
                }
                HorizontalDivider(thickness = 0.7.dp, color = tokens.borderHairline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isArabic) "تفعيل ملخص محادثات الطفل" else "Enable child conversation summaries",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, fontWeight = FontWeight.Medium),
                        color = tokens.inkPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = draft.summaryEnabled,
                        onCheckedChange = { onUpdateConfig(draft.securityLevel, draft.requireApprovalActions, it) },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = tokens.greenInk,
                            checkedThumbColor = Color.White,
                            checkedBorderColor = Color.Transparent
                        )
                    )
                }
                Button(
                    onClick = { onAdvanceStep(6) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonInk),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wizard_step6_next")
                ) {
                    Text(if (isArabic) "التالي: المراجعة والتفعيل" else "Next: Review & Activate", fontFamily = uiFont, fontWeight = FontWeight.SemiBold)
                }
            }

            // STEP 7 — Activate Protection (Sign initial policy & verify)
            6 -> ParentCreamCard(tokens = tokens, contentPadding = 24.dp) {
                WizardStepIcon(Icons.Outlined.GppGood, tokens, tint = tokens.greenInk, bg = tokens.greenSurface)
                Text(
                    text = if (isArabic) "توقيع وتفعيل الحماية" else "Activate Protection",
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = uiFont, fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary
                )
                Text(
                    text = if (isArabic) {
                        "سيتم إنشاء الإصدار الأول من السياسة، توقيعه بمفتاح جهازك المحمي بالبصمة، مزامنته، والتحقق من أصالته قبل التفعيل."
                    } else {
                        "Generates the initial policy version, signs it with your biometric-protected key, syncs it, and activates only after signature verification."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 21.sp),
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
                    StatusMetricRow(
                        label = if (isArabic) "مستوى الأمان" else "Security level",
                        value = levelTitle(draft.securityLevel, isArabic),
                        uiFont = uiFont,
                        tokens = tokens
                    )
                    StatusMetricRow(
                        label = if (isArabic) "القواعد الإلزامية للنظام" else "Mandatory baseline rules",
                        value = "${MandatorySecurityBaseline.rules.size}",
                        uiFont = uiFont,
                        tokens = tokens
                    )
                    StatusMetricRow(
                        label = if (isArabic) "إجراءات تتطلب موافقة" else "Approval-gated actions",
                        value = "${draft.requireApprovalActions.size}",
                        uiFont = uiFont,
                        tokens = tokens
                    )
                    StatusMetricRow(
                        label = if (isArabic) "ملخصات النشاط" else "Activity summaries",
                        value = if (draft.summaryEnabled) (if (isArabic) "مفعّلة" else "Enabled") else (if (isArabic) "متوقفة" else "Off"),
                        uiFont = uiFont,
                        tokens = tokens
                    )
                }
                Button(
                    onClick = onActivateProtection,
                    enabled = !state.isLoading,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.greenInk, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wizard_step7_activate_btn")
                ) {
                    Icon(Icons.Outlined.Fingerprint, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isArabic) "توقيع وتفعيل الحماية الآن" else "Sign & Activate Protection",
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun WizardStepIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tokens: ParentSecurityTokens,
    tint: Color = tokens.inkPrimary,
    bg: Color = tokens.cardSurfaceMuted
) {
    Box(
        modifier = Modifier
            .size(50.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(0.8.dp, tokens.borderHairline, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(25.dp))
    }
}
