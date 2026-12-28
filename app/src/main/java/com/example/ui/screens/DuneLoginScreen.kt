package com.example.ui.screens

import android.util.Patterns
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import com.example.ui.theme.appStringResource as stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.security.EmailAuthController
import com.example.security.EmailAuthError
import com.example.security.EmailAuthResult
import com.example.security.PasswordResetResult
import com.example.ui.components.DuneCompactEmblem
import com.example.ui.components.LoginHeroStage
import com.example.ui.theme.DuneTheme
import kotlinx.coroutines.launch

private enum class LoginStep {
    WELCOME,
    CHOOSE_NAME,
    EMAIL_SIGN_UP,
    EMAIL_SIGN_IN
}

/**
 * Minimal, effortless onboarding & login flow for Dune:
 * - Main welcome screen with a breathing organic Dune camel emblem, floating rising capability
 *   cards, one-tap Google sign-in, and quick Sign up / Sign in actions.
 * - Name-first Sign up flow ("What should we call you?") followed by Email & Password creation.
 * - Clean Sign in flow with Email, Password, and Forgot Password reset.
 */
@Composable
fun DuneLoginScreen(
    initialEmail: String = "",
    onContinueWithGoogle: () -> Unit,
    onSignInWithEmail: suspend (email: String, password: String) -> EmailAuthResult,
    onSignUpWithEmail: suspend (email: String, password: String, displayName: String?) -> EmailAuthResult,
    onSendPasswordReset: suspend (email: String) -> PasswordResetResult,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val uiFont = if (isRtl) fonts.arabic else fonts.latin
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val canvasBg = if (colors.isDark) Color(0xFF0F0E0D) else Color(0xFFF6F5F2)
    val primaryInk = if (colors.isDark) Color(0xFFF5F1EB) else Color(0xFF141312)
    val onPrimaryInk = if (colors.isDark) Color(0xFF141312) else Color(0xFFFCFBFA)
    val secondaryInk = if (colors.isDark) Color(0xFFA7A099) else Color(0xFF6B655E)
    val subtleSurface = if (colors.isDark) Color(0xFF1B1917) else Color(0xFFECEAE5)
    val fieldSurface = if (colors.isDark) Color(0xFF1A1816) else Color(0xFFFFFFFF)
    val hairline = if (colors.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f)
    val errorInk = if (colors.isDark) Color(0xFFFF8F7A) else Color(0xFFC23B22)
    val sandAccent = colors.accentSand

    var step by rememberSaveable { mutableStateOf(LoginStep.WELCOME) }
    var fullName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    // Passwords are held only in process memory (never written to saved instance state bundles).
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    var showNameError by remember { mutableStateOf(false) }
    var showEmailError by remember { mutableStateOf(false) }
    var showPasswordError by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<EmailAuthError?>(null) }
    var resetSent by remember { mutableStateOf(false) }
    var activeLegalModal by remember { mutableStateOf<String?>(null) }

    val nameFocus = remember { FocusRequester() }
    val emailFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }

    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val introAlpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "login_intro_alpha"
    )

    fun clearErrors() {
        showNameError = false
        showEmailError = false
        showPasswordError = false
        authError = null
        resetSent = false
    }

    fun navigateBack() {
        focusManager.clearFocus()
        clearErrors()
        step = when (step) {
            LoginStep.WELCOME -> LoginStep.WELCOME
            LoginStep.CHOOSE_NAME -> LoginStep.WELCOME
            LoginStep.EMAIL_SIGN_UP -> LoginStep.CHOOSE_NAME
            LoginStep.EMAIL_SIGN_IN -> LoginStep.WELCOME
        }
    }

    BackHandler(enabled = step != LoginStep.WELCOME) {
        navigateBack()
    }

    fun isEmailValid(value: String): Boolean =
        value.isNotEmpty() && Patterns.EMAIL_ADDRESS.matcher(value).matches()

    fun submitNameStep() {
        val trimmed = fullName.trim()
        if (trimmed.length < 2) {
            showNameError = true
            runCatching { nameFocus.requestFocus() }
            return
        }
        showNameError = false
        focusManager.clearFocus()
        step = LoginStep.EMAIL_SIGN_UP
    }

    fun submitEmail(isSignUp: Boolean) {
        if (isBusy) return
        val trimmed = email.trim()
        if (!isEmailValid(trimmed)) {
            showEmailError = true
            runCatching { emailFocus.requestFocus() }
            return
        }
        showEmailError = false
        val passwordOk = if (isSignUp) {
            password.length >= EmailAuthController.MIN_PASSWORD_LENGTH
        } else {
            password.isNotEmpty()
        }
        if (!passwordOk) {
            showPasswordError = true
            runCatching { passwordFocus.requestFocus() }
            return
        }
        showPasswordError = false
        focusManager.clearFocus()
        authError = null
        resetSent = false
        isBusy = true
        val nameOverride = if (isSignUp) fullName.trim().takeIf { it.length >= 2 } else null
        scope.launch {
            try {
                val result = if (isSignUp) {
                    onSignUpWithEmail(trimmed, password, nameOverride)
                } else {
                    onSignInWithEmail(trimmed, password)
                }
                when (result) {
                    is EmailAuthResult.Success -> password = ""
                    is EmailAuthResult.Failure -> authError = result.error
                }
            } finally {
                isBusy = false
            }
        }
    }

    fun requestPasswordReset() {
        if (isBusy) return
        val trimmed = email.trim()
        if (!isEmailValid(trimmed)) {
            showEmailError = true
            runCatching { emailFocus.requestFocus() }
            return
        }
        showEmailError = false
        focusManager.clearFocus()
        authError = null
        resetSent = false
        isBusy = true
        scope.launch {
            try {
                when (val result = onSendPasswordReset(trimmed)) {
                    PasswordResetResult.Sent -> resetSent = true
                    is PasswordResetResult.Failure -> authError = result.error
                }
            } finally {
                isBusy = false
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { focusManager.clearFocus() }
            .testTag("login_screen")
    ) {
        // Subtle warm ambient aura behind the upper hero stage
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        0.0f to sandAccent.copy(alpha = if (colors.isDark) 0.11f else 0.08f),
                        0.55f to Color.Transparent,
                        center = Offset(540f, 520f),
                        radius = 900f
                    )
                )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .alpha(introAlpha)
        ) {
            val compact = maxHeight < 700.dp
            val slideSign = if (isRtl) -1 else 1

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val enterX = if (forward) slideSign else -slideSign
                    (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 5 * enterX } +
                        fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 6 * enterX } +
                            fadeOut(tween(160)))
                },
                label = "login_step_transition",
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 440.dp)
                    .align(Alignment.Center)
            ) { activeStep ->
                when (activeStep) {
                    LoginStep.WELCOME -> {
                        val stageHeight = (maxHeight * if (compact) 0.44f else 0.50f).coerceIn(250.dp, 420.dp)
                        val badgeSize = if (compact) 82.dp else 94.dp

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(modifier = Modifier.weight(1f))

                            // Floating capability cards rising from behind the morphing Dune emblem
                            LoginHeroStage(
                                fontFamily = uiFont,
                                stageHeight = stageHeight,
                                badgeSize = badgeSize,
                                modifier = Modifier.testTag("login_brand_hero")
                            )

                            Spacer(modifier = Modifier.height(if (compact) 14.dp else 20.dp))

                            // Bold centered headline
                            Text(
                                text = stringResource(R.string.login_hero_headline),
                                style = TextStyle(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (compact) 28.sp else 32.sp,
                                    lineHeight = if (compact) 33.sp else 38.sp,
                                    letterSpacing = if (isRtl) 0.sp else (-0.7).sp,
                                    color = primaryInk,
                                    textAlign = TextAlign.Center
                                ),
                                maxLines = 2
                            )

                            Spacer(modifier = Modifier.height(if (compact) 22.dp else 28.dp))

                            // Primary solid pill button — Continue with Google
                            Surface(
                                onClick = {
                                    focusManager.clearFocus()
                                    onContinueWithGoogle()
                                },
                                shape = CircleShape,
                                color = primaryInk,
                                contentColor = onPrimaryInk,
                                shadowElevation = if (colors.isDark) 0.dp else 3.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("login_google_button")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    GoogleGMark(
                                        contentDescription = stringResource(R.string.cd_google_logo),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = stringResource(R.string.login_continue_google),
                                        style = TextStyle(
                                            fontFamily = uiFont,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.5.sp,
                                            color = onPrimaryInk
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(11.dp))

                            // Simple side-by-side Sign up | Sign in pill buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    onClick = {
                                        clearErrors()
                                        step = LoginStep.CHOOSE_NAME
                                    },
                                    shape = CircleShape,
                                    color = subtleSurface,
                                    contentColor = primaryInk,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("login_signup_choice_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        Text(
                                            text = stringResource(R.string.login_step_signup),
                                            style = TextStyle(
                                                fontFamily = uiFont,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.5.sp,
                                                color = primaryInk
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }

                                Surface(
                                    onClick = {
                                        clearErrors()
                                        step = LoginStep.EMAIL_SIGN_IN
                                    },
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    contentColor = primaryInk,
                                    border = BorderStroke(1.dp, hairline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("login_signin_choice_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        Text(
                                            text = stringResource(R.string.login_step_signin),
                                            style = TextStyle(
                                                fontFamily = uiFont,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.5.sp,
                                                color = primaryInk
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(if (compact) 12.dp else 18.dp))

                            // Quiet legal disclaimer row with tappable links
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(bottom = if (compact) 8.dp else 14.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.login_hero_tap_legal),
                                    style = TextStyle(
                                        fontFamily = uiFont,
                                        fontSize = 11.5.sp,
                                        color = secondaryInk
                                    ),
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.login_terms),
                                        style = TextStyle(
                                            fontFamily = uiFont,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 11.5.sp,
                                            color = primaryInk
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(role = Role.Button) { activeLegalModal = "terms" }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                            .testTag("login_terms_link")
                                    )
                                    Text(
                                        text = if (isRtl) " و " else " & ",
                                        style = TextStyle(fontFamily = uiFont, fontSize = 11.5.sp, color = secondaryInk)
                                    )
                                    Text(
                                        text = stringResource(R.string.login_privacy),
                                        style = TextStyle(
                                            fontFamily = uiFont,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 11.5.sp,
                                            color = primaryInk
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(role = Role.Button) { activeLegalModal = "privacy" }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                            .testTag("login_privacy_link")
                                    )
                                }
                            }
                        }
                    }

                    LoginStep.CHOOSE_NAME -> {
                        AuthStepScaffold(
                            stepIndex = 1,
                            totalSteps = 2,
                            uiFont = uiFont,
                            primaryInk = primaryInk,
                            secondaryInk = secondaryInk,
                            trackColor = subtleSurface,
                            onBack = ::navigateBack
                        ) {
                            Text(
                                text = stringResource(R.string.login_choose_name_title),
                                style = TextStyle(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 28.sp,
                                    lineHeight = 33.sp,
                                    letterSpacing = if (isRtl) 0.sp else (-0.5).sp,
                                    color = primaryInk,
                                    textAlign = TextAlign.Center
                                )
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.login_choose_name_subtitle),
                                style = TextStyle(
                                    fontFamily = uiFont,
                                    fontSize = 14.5.sp,
                                    lineHeight = 20.sp,
                                    color = secondaryInk,
                                    textAlign = TextAlign.Center
                                )
                            )

                            Spacer(modifier = Modifier.height(28.dp))

                            MinimalAuthField(
                                value = fullName,
                                onValueChange = {
                                    if (it.length <= 40) fullName = it
                                    if (showNameError) showNameError = false
                                },
                                placeholder = stringResource(R.string.login_name_hint),
                                leadingIcon = Icons.Outlined.Person,
                                fontFamily = uiFont,
                                surfaceColor = fieldSurface,
                                inkColor = primaryInk,
                                hintColor = secondaryInk,
                                hairline = hairline,
                                accentColor = primaryInk,
                                errorColor = errorInk,
                                isError = showNameError,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    keyboardType = KeyboardType.Text,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(onNext = { submitNameStep() }),
                                fieldTestTag = "login_name_input",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(nameFocus)
                            )

                            AnimatedVisibility(
                                visible = showNameError,
                                enter = fadeIn(tween(150)) + expandVertically(),
                                exit = fadeOut(tween(120)) + shrinkVertically()
                            ) {
                                Text(
                                    text = stringResource(R.string.login_choose_name_error),
                                    style = TextStyle(fontFamily = uiFont, fontSize = 12.5.sp, color = errorInk),
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, start = 6.dp)
                                )
                            }

                            AnimatedVisibility(
                                visible = fullName.trim().length >= 2,
                                enter = fadeIn(tween(180)) + expandVertically(),
                                exit = fadeOut(tween(140)) + shrinkVertically()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .padding(top = 14.dp)
                                        .clip(CircleShape)
                                        .background(sandAccent.copy(alpha = if (colors.isDark) 0.18f else 0.16f))
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = sandAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.login_choose_name_preview, fullName.trim()),
                                        style = TextStyle(
                                            fontFamily = uiFont,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            color = primaryInk
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(26.dp))

                            PrimaryPillAction(
                                label = stringResource(R.string.login_choose_name_continue),
                                isBusy = false,
                                enabled = true,
                                bg = primaryInk,
                                fg = onPrimaryInk,
                                fontFamily = uiFont,
                                testTag = "login_name_continue_button",
                                onClick = ::submitNameStep
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            ModeSwitchRow(
                                prefix = stringResource(R.string.login_have_account),
                                cta = stringResource(R.string.login_sign_in_cta),
                                fontFamily = uiFont,
                                mutedColor = secondaryInk,
                                ctaColor = primaryInk,
                                testTag = "login_toggle_mode_button",
                                onClick = {
                                    clearErrors()
                                    step = LoginStep.EMAIL_SIGN_IN
                                }
                            )
                        }
                    }

                    LoginStep.EMAIL_SIGN_UP, LoginStep.EMAIL_SIGN_IN -> {
                        val isSignUp = activeStep == LoginStep.EMAIL_SIGN_UP
                        AuthStepScaffold(
                            stepIndex = if (isSignUp) 2 else null,
                            totalSteps = if (isSignUp) 2 else null,
                            uiFont = uiFont,
                            primaryInk = primaryInk,
                            secondaryInk = secondaryInk,
                            trackColor = subtleSurface,
                            onBack = ::navigateBack
                        ) {
                            Text(
                                text = if (isSignUp && fullName.trim().isNotEmpty()) {
                                    stringResource(R.string.login_email_step_greeting, fullName.trim())
                                } else if (isSignUp) {
                                    stringResource(R.string.login_signup_welcome)
                                } else {
                                    stringResource(R.string.login_signin_step_title)
                                },
                                style = TextStyle(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 27.sp,
                                    lineHeight = 32.sp,
                                    letterSpacing = if (isRtl) 0.sp else (-0.5).sp,
                                    color = primaryInk,
                                    textAlign = TextAlign.Center
                                )
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(
                                    if (isSignUp) R.string.login_email_step_subtitle
                                    else R.string.login_signin_step_subtitle
                                ),
                                style = TextStyle(
                                    fontFamily = uiFont,
                                    fontSize = 14.5.sp,
                                    lineHeight = 20.sp,
                                    color = secondaryInk,
                                    textAlign = TextAlign.Center
                                )
                            )

                            if (isSignUp) {
                                TextButton(
                                    onClick = {
                                        clearErrors()
                                        step = LoginStep.CHOOSE_NAME
                                    },
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.login_edit_name),
                                        style = TextStyle(
                                            fontFamily = uiFont,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            color = sandAccent
                                        )
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.height(22.dp))
                            }

                            MinimalAuthField(
                                value = email,
                                onValueChange = {
                                    email = it
                                    if (showEmailError) showEmailError = false
                                    authError = null
                                    resetSent = false
                                },
                                placeholder = stringResource(R.string.login_email_hint),
                                leadingIcon = Icons.Outlined.Email,
                                fontFamily = uiFont,
                                surfaceColor = fieldSurface,
                                inkColor = primaryInk,
                                hintColor = secondaryInk,
                                hairline = hairline,
                                accentColor = primaryInk,
                                errorColor = errorInk,
                                isError = showEmailError,
                                forceLtrInput = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
                                fieldTestTag = "login_email_input",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(emailFocus)
                            )

                            AnimatedVisibility(
                                visible = showEmailError,
                                enter = fadeIn(tween(150)) + expandVertically(),
                                exit = fadeOut(tween(120)) + shrinkVertically()
                            ) {
                                Text(
                                    text = stringResource(R.string.login_error_invalid_email),
                                    style = TextStyle(fontFamily = uiFont, fontSize = 12.5.sp, color = errorInk),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, start = 6.dp)
                                        .testTag("login_email_error")
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            MinimalAuthField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    if (showPasswordError) showPasswordError = false
                                    authError = null
                                },
                                placeholder = stringResource(R.string.login_password_hint),
                                leadingIcon = Icons.Outlined.Lock,
                                fontFamily = uiFont,
                                surfaceColor = fieldSurface,
                                inkColor = primaryInk,
                                hintColor = secondaryInk,
                                hairline = hairline,
                                accentColor = primaryInk,
                                errorColor = errorInk,
                                isError = showPasswordError,
                                forceLtrInput = true,
                                visualTransformation = if (passwordVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                trailingIconDescription = stringResource(
                                    if (passwordVisible) R.string.login_hide_password else R.string.login_show_password
                                ),
                                onTrailingIconClick = { passwordVisible = !passwordVisible },
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { submitEmail(isSignUp) }),
                                fieldTestTag = "login_password_input",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(passwordFocus)
                            )

                            val feedbackText: String? = when {
                                showPasswordError && isSignUp ->
                                    stringResource(R.string.login_error_password_short, EmailAuthController.MIN_PASSWORD_LENGTH)
                                showPasswordError -> stringResource(R.string.login_error_password_required)
                                authError != null -> stringResource(authError!!.messageRes())
                                resetSent -> stringResource(R.string.login_reset_sent)
                                else -> null
                            }

                            AnimatedVisibility(
                                visible = feedbackText != null,
                                enter = fadeIn(tween(150)) + expandVertically(),
                                exit = fadeOut(tween(120)) + shrinkVertically()
                            ) {
                                Text(
                                    text = feedbackText.orEmpty(),
                                    style = TextStyle(
                                        fontFamily = uiFont,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (resetSent && authError == null && !showPasswordError) {
                                            sandAccent
                                        } else {
                                            errorInk
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp, start = 6.dp)
                                        .testTag("login_auth_feedback")
                                )
                            }

                            if (!isSignUp) {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Text(
                                        text = stringResource(R.string.login_forgot_password),
                                        style = TextStyle(
                                            fontFamily = uiFont,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            color = secondaryInk
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .padding(top = 4.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = !isBusy, role = Role.Button) { requestPasswordReset() }
                                            .padding(horizontal = 6.dp, vertical = 6.dp)
                                            .testTag("login_forgot_password")
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            PrimaryPillAction(
                                label = stringResource(
                                    when {
                                        isBusy -> R.string.login_busy
                                        isSignUp -> R.string.login_signup_email
                                        else -> R.string.login_continue_email
                                    }
                                ),
                                isBusy = isBusy,
                                enabled = !isBusy,
                                bg = primaryInk,
                                fg = onPrimaryInk,
                                fontFamily = uiFont,
                                testTag = "login_email_button",
                                onClick = { submitEmail(isSignUp) }
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            // Secondary quick Google pill so users can switch effortlessly anytime
                            Surface(
                                onClick = {
                                    focusManager.clearFocus()
                                    onContinueWithGoogle()
                                },
                                shape = CircleShape,
                                color = subtleSurface,
                                contentColor = primaryInk,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("login_google_button")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    GoogleGMark(
                                        contentDescription = stringResource(R.string.cd_google_logo),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(9.dp))
                                    Text(
                                        text = stringResource(R.string.login_continue_google),
                                        style = TextStyle(
                                            fontFamily = uiFont,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.5.sp,
                                            color = primaryInk
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            ModeSwitchRow(
                                prefix = stringResource(
                                    if (isSignUp) R.string.login_have_account
                                    else R.string.login_no_account
                                ),
                                cta = stringResource(
                                    if (isSignUp) R.string.login_sign_in_cta
                                    else R.string.login_sign_up_cta
                                ),
                                fontFamily = uiFont,
                                mutedColor = secondaryInk,
                                ctaColor = primaryInk,
                                testTag = "login_toggle_mode_button",
                                onClick = {
                                    clearErrors()
                                    step = if (isSignUp) LoginStep.EMAIL_SIGN_IN else LoginStep.CHOOSE_NAME
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (activeLegalModal != null) {
        val isTerms = activeLegalModal == "terms"
        AlertDialog(
            onDismissRequest = { activeLegalModal = null },
            containerColor = if (colors.isDark) Color(0xFF1F1C19) else Color(0xFFFFFFFF),
            titleContentColor = primaryInk,
            textContentColor = secondaryInk,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(if (isTerms) R.string.login_terms else R.string.login_privacy),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            },
            text = {
                Text(
                    text = stringResource(if (isTerms) R.string.login_terms_body else R.string.login_privacy_body),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = uiFont,
                        lineHeight = 22.sp,
                        textDirection = TextDirection.Content
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { activeLegalModal = null },
                    modifier = Modifier.testTag("login_legal_close_button")
                ) {
                    Text(
                        text = stringResource(R.string.close),
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryInk
                    )
                }
            }
        )
    }
}

@Composable
private fun AuthStepScaffold(
    stepIndex: Int?,
    totalSteps: Int?,
    uiFont: FontFamily,
    primaryInk: Color,
    secondaryInk: Color,
    trackColor: Color,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("login_step_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.login_back_cd),
                    tint = primaryInk
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (stepIndex != null && totalSteps != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    for (i in 1..totalSteps) {
                        Box(
                            modifier = Modifier
                                .height(4.dp)
                                .width(if (i <= stepIndex) 22.dp else 10.dp)
                                .clip(CircleShape)
                                .background(if (i <= stepIndex) primaryInk else trackColor)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        DuneCompactEmblem(size = 64.dp)

        Spacer(modifier = Modifier.height(20.dp))

        content()

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun PrimaryPillAction(
    label: String,
    isBusy: Boolean,
    enabled: Boolean,
    bg: Color,
    fg: Color,
    fontFamily: FontFamily,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (enabled) bg else bg.copy(alpha = 0.45f),
        contentColor = fg,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    color = fg,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.5.sp,
                    color = fg
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ModeSwitchRow(
    prefix: String,
    cta: String,
    fontFamily: FontFamily,
    mutedColor: Color,
    ctaColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = prefix,
            style = TextStyle(fontFamily = fontFamily, fontSize = 13.5.sp, color = mutedColor)
        )
        Text(
            text = cta,
            style = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                color = ctaColor
            )
        )
    }
}

@Composable
private fun MinimalAuthField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    fontFamily: FontFamily,
    surfaceColor: Color,
    inkColor: Color,
    hintColor: Color,
    hairline: Color,
    accentColor: Color,
    errorColor: Color,
    isError: Boolean,
    forceLtrInput: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: ImageVector? = null,
    trailingIconDescription: String? = null,
    onTrailingIconClick: (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    fieldTestTag: String? = null,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val borderColor = when {
        isError -> errorColor
        isFocused -> accentColor.copy(alpha = 0.65f)
        else -> hairline
    }

    Row(
        modifier = modifier
            .height(56.dp)
            .clip(shape)
            .background(surfaceColor)
            .border(width = if (isFocused || isError) 1.4.dp else 0.9.dp, color = borderColor, shape = shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = if (isFocused) inkColor else hintColor,
            modifier = Modifier.size(20.dp)
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = 15.sp,
                        color = hintColor,
                        textDirection = TextDirection.Content
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = if (forceLtrInput && value.isNotEmpty()) DuneTheme.fonts.latin else fontFamily,
                    fontSize = 15.5.sp,
                    color = inkColor,
                    textDirection = if (forceLtrInput && value.isNotEmpty()) TextDirection.Ltr else TextDirection.Content
                ),
                cursorBrush = SolidColor(accentColor),
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(fieldTestTag?.let { Modifier.testTag(it) } ?: Modifier)
                    .onFocusChanged { isFocused = it.isFocused }
            )
        }
        if (trailingIcon != null) {
            IconButton(onClick = { onTrailingIconClick?.invoke() }) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = trailingIconDescription,
                    tint = hintColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun EmailAuthError.messageRes(): Int = when (this) {
    EmailAuthError.INVALID_EMAIL -> R.string.login_error_invalid_email
    EmailAuthError.WEAK_PASSWORD -> R.string.login_error_weak_password
    EmailAuthError.EMAIL_IN_USE -> R.string.login_error_email_in_use
    EmailAuthError.WRONG_CREDENTIALS -> R.string.login_error_wrong_credentials
    EmailAuthError.USER_DISABLED -> R.string.login_error_user_disabled
    EmailAuthError.TOO_MANY_REQUESTS -> R.string.login_error_too_many_requests
    EmailAuthError.NETWORK -> R.string.login_error_network
    EmailAuthError.UNKNOWN -> R.string.login_error_unknown
}

/**
 * Crisp four-color Google "G" emblem drawn natively in Compose Canvas.
 */
@Composable
private fun GoogleGMark(
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.semantics {
            this.contentDescription = contentDescription
        }
    ) {
        val diameter = size.minDimension
        val strokeWidth = diameter * 0.21f
        val inset = strokeWidth / 2f
        val arcSize = Size(diameter - strokeWidth, diameter - strokeWidth)
        val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)

        drawArc(
            color = Color(0xFFEA4335),
            startAngle = -150f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 150f,
            sweepAngle = 60f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 42f,
            sweepAngle = 108f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -5f,
            sweepAngle = 49f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        val midY = size.height / 2f
        val bar = Path().apply {
            moveTo(size.width * 0.50f, midY - strokeWidth * 0.48f)
            lineTo(topLeft.x + arcSize.width + inset, midY - strokeWidth * 0.48f)
            lineTo(topLeft.x + arcSize.width + inset, midY + strokeWidth * 0.48f)
            lineTo(size.width * 0.50f, midY + strokeWidth * 0.48f)
            close()
        }
        drawPath(bar, color = Color(0xFF4285F4))
    }
}
