package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppAnalytics
import com.example.data.SymphonyPrompt
import com.example.notifications.AppNotificationManager
import com.example.notifications.NotificationDeepLink
import com.example.security.AccountApprovalStatus
import com.example.security.AccountDeletionOutcome
import com.example.security.AdminViewModel
import com.example.security.ApprovalCache
import com.example.security.AuthenticatedUserInfo
import com.example.security.CrashlyticsReporter
import com.example.security.EmailAuthController
import com.example.security.FirebaseAccountDeletionExecutor
import com.example.security.FirebaseParentAuthProvider
import com.example.security.GoogleSignInController
import com.example.security.ParentSecurityViewModel
import com.example.ui.components.AccountApprovalGateScreen
import com.example.ui.screens.DuneChatScreen
import com.example.ui.screens.DuneLoginScreen
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.resolveIsDarkTheme
import com.example.viewmodel.ChatViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private var pendingDeepLink by mutableStateOf<NotificationDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashlyticsReporter.configure(this)
        AppAnalytics.init(this)
        AppNotificationManager.init(this)
        SymphonyPrompt.initialize(this)
        pendingDeepLink = AppNotificationManager.extractDeepLink(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        setContent {
            val chatViewModel: ChatViewModel = viewModel()
            val deepLinkToHandle = pendingDeepLink
            LaunchedEffect(deepLinkToHandle) {
                if (deepLinkToHandle != null) {
                    chatViewModel.handleNotificationDeepLink(deepLinkToHandle)
                    pendingDeepLink = null
                }
            }
            val uiState by chatViewModel.uiState.collectAsStateWithLifecycle()
            val isDark = resolveIsDarkTheme(uiState.preferences.themeMode)

            // Firebase Auth is the single source of truth for "signed in"; there is no local session flag.
            val authProvider = remember { FirebaseParentAuthProvider() }
            val firebaseUser by authProvider.observeAuthUser()
                .collectAsStateWithLifecycle(initialValue = authProvider.currentUser())
            val isSignedIn = firebaseUser != null
            val showLoginScreen = !isSignedIn
            val useDarkStatusBar = isDark && !showLoginScreen
            val useDarkNavBar = showLoginScreen || isDark
            DisposableEffect(useDarkStatusBar, useDarkNavBar) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkStatusBar) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDarkNavBar) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            DuneTheme(
                themeMode = uiState.preferences.themeMode,
                language = uiState.preferences.language,
                englishFont = uiState.preferences.englishFont,
                arabicFont = uiState.preferences.arabicFont,
                fontScale = uiState.preferences.fontScale
            ) {
                val appScope = rememberCoroutineScope()
                val securityScopeKey = firebaseUser?.uid ?: "guest"

                // Chats belong to the signed-in account: load them per uid, clear them on sign-out / switch.
                LaunchedEffect(firebaseUser?.uid) {
                    chatViewModel.onAuthUserChanged(firebaseUser?.uid)
                }

                // Mirror the real account (including Google/Gmail photo) into the local display profile.
                LaunchedEffect(firebaseUser?.uid, firebaseUser?.photoUrl) {
                    firebaseUser?.let { user ->
                        chatViewModel.syncAccountFromAuth(user.email, user.displayName, user.photoUrl)
                    }
                }

                LaunchedEffect(Unit) {
                    GoogleSignInController.attemptSilentAutoSignIn(
                        context = this@MainActivity,
                        scope = appScope,
                        onAuthSuccess = { user: AuthenticatedUserInfo ->
                            chatViewModel.syncAccountFromAuth(user.email, user.displayName, user.photoUrl)
                        },
                        onUnauthenticated = { /* Stay on the login screen */ }
                    )
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (isSignedIn) {
                        key(securityScopeKey) {
                            val securityViewModel: ParentSecurityViewModel = viewModel(
                                key = "parent_security_$securityScopeKey",
                                factory = ParentSecurityViewModel.factory(applicationContext)
                            )
                            val adminViewModel: AdminViewModel = viewModel(
                                key = "admin_approval_$securityScopeKey",
                                factory = AdminViewModel.factory(applicationContext)
                            )
                            val adminState by adminViewModel.uiState.collectAsStateWithLifecycle()

                            LaunchedEffect(firebaseUser) {
                                adminViewModel.onAuthUserChanged(firebaseUser)
                            }
                            LaunchedEffect(adminState.isVerifiedAdmin) {
                                chatViewModel.setUnlimitedAccess(adminState.isVerifiedAdmin)
                            }

                            val performFullSignOut: () -> Unit = {
                                GoogleSignInController.signOut(
                                    context = this@MainActivity,
                                    scope = appScope,
                                    beforeFirebaseSignOut = {
                                        com.example.data.GoogleWorkspaceAuthManager.clearCachedToken()
                                        securityViewModel.detachCloudListeners()
                                        adminViewModel.detachCloudListeners()
                                    },
                                    onComplete = {
                                        chatViewModel.setUnlimitedAccess(false); chatViewModel.signOut()
                                    }
                                )
                            }

                            var isDeletingAccount by remember { mutableStateOf(false) }
                            val isArabicUi = uiState.preferences.language == com.example.model.AppLanguage.ARABIC
                            val performAccountDeletion: () -> Unit = {
                                if (!isDeletingAccount) {
                                    isDeletingAccount = true
                                    appScope.launch {
                                        try {
                                            val outcome = FirebaseAccountDeletionExecutor.deleteCurrentAccount(
                                                activity = this@MainActivity,
                                                detachCloudListeners = {
                                                    securityViewModel.detachCloudListeners()
                                                    adminViewModel.detachCloudListeners()
                                                },
                                                onResetUiState = {
                                                    chatViewModel.completeAccountDeletionReset()
                                                }
                                            )
                                            val toastMessage = when (outcome) {
                                                is AccountDeletionOutcome.Deleted -> if (isArabicUi) {
                                                    "تم حذف الحساب والبيانات المحلية نهائياً."
                                                } else {
                                                    "Account and local data permanently deleted."
                                                }
                                                AccountDeletionOutcome.Cancelled -> if (isArabicUi) {
                                                    "تم إلغاء حذف الحساب."
                                                } else {
                                                    "Account deletion cancelled."
                                                }
                                                AccountDeletionOutcome.AdminAccountProtected -> if (isArabicUi) {
                                                    "لا يمكن حذف حساب المشرف ذاتياً من داخل التطبيق."
                                                } else {
                                                    "Administrator accounts cannot be self-deleted from the app."
                                                }
                                                is AccountDeletionOutcome.ReauthFailed -> outcome.message
                                                is AccountDeletionOutcome.Error -> outcome.message
                                            }
                                            android.widget.Toast.makeText(
                                                this@MainActivity,
                                                toastMessage,
                                                android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        } finally {
                                            isDeletingAccount = false
                                        }
                                    }
                                }
                            }

                            // Remember a successful approval so later launches/logins open the app immediately
                            // instead of replaying the "verify / checking status" screen. The live observer still
                            // locks the app right away if the account is later suspended, rejected or deleted.
                            LaunchedEffect(adminState.ownAccount?.status, adminState.isVerifiedAdmin, adminState.isRecordDeleted) {
                                val uid = firebaseUser?.uid
                                when {
                                    adminState.isVerifiedAdmin -> ApprovalCache.remember(applicationContext, uid, true)
                                    adminState.ownAccount != null ->
                                        ApprovalCache.remember(
                                            applicationContext,
                                            uid,
                                            adminState.ownAccount?.status == AccountApprovalStatus.APPROVED
                                        )
                                    adminState.isRecordDeleted -> ApprovalCache.remember(applicationContext, uid, false)
                                }
                            }

                            // Pick up the e-mail verification automatically (reload() does not trigger the auth
                            // listener), so people don't have to leave and re-enter the app or tap Refresh.
                            LaunchedEffect(firebaseUser?.uid, adminState.signedInUser?.emailVerified) {
                                if (adminState.signedInUser?.emailVerified == false) {
                                    while (true) {
                                        delay(4_000)
                                        EmailAuthController.reloadCurrentUser()
                                        val refreshed = authProvider.currentUser()
                                        if (refreshed?.emailVerified == true) {
                                            adminViewModel.onAuthUserChanged(refreshed)
                                            break
                                        }
                                    }
                                }
                            }

                            val optimisticallyApproved = firebaseUser?.emailVerified == true &&
                                ApprovalCache.isKnownApproved(applicationContext, firebaseUser?.uid) &&
                                adminState.ownAccount == null &&
                                !adminState.isRecordDeleted &&
                                adminState.errorMessage == null

                            val requiresApprovalGate = firebaseUser != null &&
                                !adminState.isVerifiedAdmin &&
                                !optimisticallyApproved &&
                                (
                                    adminState.isLoading ||
                                        adminState.isRecordDeleted ||
                                        adminState.ownAccount?.status != AccountApprovalStatus.APPROVED
                                    )

                            if (requiresApprovalGate) {
                                AccountApprovalGateScreen(
                                    adminState = adminState,
                                    isArabic = isArabicUi,
                                    onRefresh = {
                                        appScope.launch {
                                            val wasUnverified = adminState.signedInUser?.emailVerified == false
                                            EmailAuthController.reloadCurrentUser()
                                            if (wasUnverified) {
                                                // AuthStateListener does not fire on reload, so push the fresh user in.
                                                adminViewModel.onAuthUserChanged(authProvider.currentUser())
                                            } else {
                                                adminViewModel.refreshStatus()
                                            }
                                        }
                                    },
                                    onResendVerification = {
                                        appScope.launch {
                                            val sent = EmailAuthController.resendVerificationEmail()
                                            android.widget.Toast.makeText(
                                                this@MainActivity,
                                                if (isArabicUi) {
                                                    if (sent) "أُرسل رابط التوثيق." else "تعذّر إرسال الرابط. حاول لاحقاً."
                                                } else {
                                                    if (sent) "Verification email sent." else "Couldn't send the email. Try again later."
                                                },
                                                android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    },
                                    onSignOut = performFullSignOut,
                                    isDeletingAccount = isDeletingAccount,
                                    onDeleteAccount = performAccountDeletion
                                )
                            } else {
                                DuneChatScreen(
                                    viewModel = chatViewModel,
                                    securityViewModel = securityViewModel,
                                    adminViewModel = adminViewModel,
                                    onPerformFullSignOut = performFullSignOut,
                                    isDeletingAccount = isDeletingAccount,
                                    onDeleteAccount = performAccountDeletion
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = showLoginScreen,
                        enter = fadeIn(animationSpec = tween(320, easing = FastOutSlowInEasing)),
                        exit = fadeOut(animationSpec = tween(360, easing = FastOutSlowInEasing)),
                        label = "dune_login_screen"
                    ) {
                        DuneLoginScreen(
                            initialEmail = "",
                            onContinueWithGoogle = {
                                GoogleSignInController.launchInteractiveGoogleSignIn(
                                    context = this@MainActivity,
                                    scope = appScope,
                                    onAuthSuccess = { user ->
                                        chatViewModel.syncAccountFromAuth(user.email, user.displayName, user.photoUrl)
                                    },
                                    onAuthCancelled = {
                                        /* Keep user safely on login screen; cancellation already logged in controller */
                                    },
                                    onAuthError = { message ->
                                        android.widget.Toast.makeText(
                                            this@MainActivity,
                                            message,
                                            android.widget.Toast.LENGTH_LONG
                                        ).show()
                                    }
                                )
                            },
                            onSignInWithEmail = { email, password ->
                                EmailAuthController.signIn(email, password)
                            },
                            onSignUpWithEmail = { email, password, displayName ->
                                EmailAuthController.signUp(email, password, displayName)
                            },
                            onSendPasswordReset = { email ->
                                EmailAuthController.sendPasswordReset(email)
                            }
                        )
                    }

                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLink = AppNotificationManager.extractDeepLink(intent)
    }
}
