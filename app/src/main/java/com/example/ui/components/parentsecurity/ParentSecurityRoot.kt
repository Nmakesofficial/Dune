package com.example.ui.components.parentsecurity

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.GoogleSignInController
import com.example.security.ParentSecurityRoute
import com.example.security.ParentSecurityViewModel

/**
 * Root container for the redesigned Parent Security System inside Settings.
 * Handles safe BackHandler navigation across sub-screens and hosts the native Android BiometricPrompt bridge.
 */
@Composable
fun ParentSecurityRoot(
    securityViewModel: ParentSecurityViewModel,
    isArabic: Boolean,
    uiFont: FontFamily,
    onOpenDigest: () -> Unit,
    onSyncLegacyMirror: (enabled: Boolean, parentEmail: String) -> Unit = { _, _ -> }
) {
    val state by securityViewModel.uiState.collectAsStateWithLifecycle()
    val tokens = rememberParentSecurityTokens()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        securityViewModel.refreshBiometricStatus()
    }

    // Mirror active verified status into DunePreferences for Settings subtitle consistency
    LaunchedEffect(state.activePolicy?.protectionEnabled, state.family?.parentEmail) {
        val enabled = state.activePolicy?.protectionEnabled ?: state.family?.protectionEnabled ?: false
        val email = state.family?.parentEmail.orEmpty()
        onSyncLegacyMirror(enabled, email)
    }

    BackHandler(enabled = state.route != ParentSecurityRoute.OVERVIEW) {
        securityViewModel.navigateBack()
    }

    val launchGoogleSignIn: () -> Unit = {
        GoogleSignInController.launchInteractiveGoogleSignIn(
            context = context,
            scope = scope,
            onAuthSuccess = { securityViewModel.refreshNow() },
            onAuthCancelled = { /* Reset handled calmly; diagnostic Log.w logged inside controller */ },
            onAuthError = { /* Error surfaced via auth flow */ }
        )
    }

    val openBiometricSettings: () -> Unit = {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                putExtra(
                    Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                    BiometricManager.Authenticators.BIOMETRIC_STRONG
                )
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
        runCatching { context.startActivity(intent) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.pageBackground)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = state.route,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "parent_security_route"
            ) { route ->
                when (route) {
                    ParentSecurityRoute.OVERVIEW -> ParentSecurityOverviewScreen(
                        state = state,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        tokens = tokens,
                        onStartSetup = securityViewModel::startSetupWizard,
                        onOpenJoinFamily = { securityViewModel.navigateTo(ParentSecurityRoute.JOIN_FAMILY) },
                        onSignInGoogle = launchGoogleSignIn,
                        onRefresh = securityViewModel::refreshNow,
                        onToggleProtection = securityViewModel::requestToggleProtection,
                        onSelectSecurityLevel = securityViewModel::requestChangeSecurityLevel,
                        onOpenRulesManager = { securityViewModel.navigateTo(ParentSecurityRoute.RULES_MANAGER) },
                        onToggleSummaries = { enabled ->
                            securityViewModel.requestToggleSummaries(
                                enabled = enabled,
                                shareEmail = state.family?.parentEmail.orEmpty()
                            )
                        },
                        onOpenDigest = onOpenDigest,
                        onOpenPairing = { securityViewModel.navigateTo(ParentSecurityRoute.PAIRING) },
                        onOpenApprovalDetail = securityViewModel::openApprovalDetail,
                        onOpenAuditLog = { securityViewModel.navigateTo(ParentSecurityRoute.AUDIT_LOG) },
                        onOpenRecovery = { securityViewModel.navigateTo(ParentSecurityRoute.DEVICE_RECOVERY) },
                        onRevokeChild = securityViewModel::revokeChildDevice,
                        onDismissBanner = securityViewModel::clearBanners
                    )

                    ParentSecurityRoute.SETUP_WIZARD -> ParentSecuritySetupWizardScreen(
                        state = state,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        tokens = tokens,
                        onSignInGoogle = launchGoogleSignIn,
                        onAdvanceStep = securityViewModel::advanceWizardStep,
                        onEnrollBiometric = securityViewModel::wizardEnrollBiometricKey,
                        onRegisterDevice = securityViewModel::wizardRegisterTrustedParentDevice,
                        onAcknowledgeRecovery = securityViewModel::acknowledgeRecoveryCode,
                        onGeneratePairingCode = securityViewModel::generatePairingTicket,
                        onApprovePairingClaim = securityViewModel::approveChildPairingClaim,
                        onRejectPairingClaim = securityViewModel::rejectChildPairingClaim,
                        onUpdateConfig = securityViewModel::updateWizardConfig,
                        onActivateProtection = securityViewModel::wizardActivateSignedProtection,
                        onOpenJoinFamily = { securityViewModel.navigateTo(ParentSecurityRoute.JOIN_FAMILY) },
                        onOpenSystemBiometricSettings = openBiometricSettings,
                        onDismissBanner = securityViewModel::clearBanners
                    )

                    ParentSecurityRoute.PAIRING -> ChildDevicePairingScreen(
                        state = state,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        tokens = tokens,
                        onGenerateCode = securityViewModel::generatePairingTicket,
                        onApproveClaim = securityViewModel::approveChildPairingClaim,
                        onRejectClaim = securityViewModel::rejectChildPairingClaim,
                        onDismissBanner = securityViewModel::clearBanners
                    )

                    ParentSecurityRoute.JOIN_FAMILY -> JoinParentFamilyScreen(
                        state = state,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        tokens = tokens,
                        onSubmitJoin = securityViewModel::submitChildJoinRequest,
                        onDismissBanner = securityViewModel::clearBanners
                    )

                    ParentSecurityRoute.RULES_MANAGER -> AiRulesManagementScreen(
                        state = state,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        tokens = tokens,
                        onSaveRule = securityViewModel::requestAddOrUpdateCustomRule,
                        onDeleteRule = securityViewModel::requestDeleteCustomRule,
                        onDismissBanner = securityViewModel::clearBanners
                    )

                    ParentSecurityRoute.APPROVAL_DETAIL -> ApprovalRequestDetailScreen(
                        approval = state.selectedApproval,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        tokens = tokens,
                        onApprove = { securityViewModel.decideApprovalRequest(it, approve = true) },
                        onReject = { securityViewModel.decideApprovalRequest(it, approve = false) }
                    )

                    ParentSecurityRoute.AUDIT_LOG -> SecurityAuditLogScreen(
                        state = state,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        tokens = tokens
                    )

                    ParentSecurityRoute.DEVICE_RECOVERY -> ParentDeviceRecoveryScreen(
                        state = state,
                        isArabic = isArabic,
                        uiFont = uiFont,
                        tokens = tokens,
                        onRevokeDevice = securityViewModel::revokeCurrentParentDevice,
                        onRegisterReplacement = securityViewModel::registerReplacementParentDevice,
                        onDismissBanner = securityViewModel::clearBanners
                    )
                }
            }
        }

        // Screen 3 — Biometric Verification Pre-Prompt leading into native Android BiometricPrompt
        val pendingBio = state.pendingBiometricPrompt
        if (pendingBio != null) {
            NativeBiometricPrePromptDialog(
                prompt = pendingBio,
                isArabic = isArabic,
                uiFont = uiFont,
                tokens = tokens,
                onLaunchSystemPrompt = {
                    securityViewModel.triggerNativeBiometricPrompt(context, isArabic)
                },
                onCancel = securityViewModel::dismissBiometricPrompt
            )
        }
    }
}
