package com.example.ui.screens

import android.os.Build
import android.util.Patterns
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import com.example.security.EmailAuthController
import com.example.security.EmailAuthError
import com.example.security.EmailAuthResult
import com.example.security.PasswordResetResult
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.OutfitFontFamily
import kotlin.math.roundToInt

private val DuneCreamInk = Color(0xFFF3E6D0)
private val DuneSoftWhite = Color(0xFFFFFFFF)
private val DuneGoogleInk = Color(0xFF1F1D1A)
private val DuneErrorWarm = Color(0xFFFFD1C4)

/**
 * Full-bleed photographic desert login screen for Dune with a live frosted-glass card,
 * email input validation, Google / Email actions, legal modals, and Sign-in / Sign-up toggle.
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
    val fonts = DuneTheme.fonts
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val uiFont = if (isRtl) fonts.arabic else fonts.latin
    val focusManager = LocalFocusManager.current
    val emailFocusRequester = remember { FocusRequester() }

    var isSignUpMode by rememberSaveable { mutableStateOf(false) }
    var fullName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    var showEmailError by remember { mutableStateOf(false) }
    // Never saved to instance state: a password must not land in a saved Bundle.
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var showPasswordError by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<EmailAuthError?>(null) }
    var resetSent by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val passwordFocusRequester = remember { FocusRequester() }
    var activeLegalModal by remember { mutableStateOf<String?>(null) }

    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }

    val heroAlpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "login_hero_alpha"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(560, delayMillis = 90, easing = FastOutSlowInEasing),
        label = "login_card_alpha"
    )

    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var rootOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var cardOffsetInRoot by remember { mutableStateOf(IntOffset.Zero) }

    fun isEmailValid(value: String): Boolean =
        value.isNotEmpty() && Patterns.EMAIL_ADDRESS.matcher(value).matches()

    fun submitEmail() {
        if (isBusy) return
        val trimmed = email.trim()
        if (!isEmailValid(trimmed)) {
            showEmailError = true
            runCatching { emailFocusRequester.requestFocus() }
            return
        }
        showEmailError = false
        val passwordOk = if (isSignUpMode) {
            password.length >= EmailAuthController.MIN_PASSWORD_LENGTH
        } else {
            password.isNotEmpty()
        }
        if (!passwordOk) {
            showPasswordError = true
            runCatching { passwordFocusRequester.requestFocus() }
            return
        }
        showPasswordError = false
        focusManager.clearFocus()
        authError = null
        resetSent = false
        isBusy = true
        val nameOverride = if (isSignUpMode && fullName.trim().length >= 2) fullName.trim() else null
        scope.launch {
            try {
                val result = if (isSignUpMode) {
                    onSignUpWithEmail(trimmed, password, nameOverride)
                } else {
                    onSignInWithEmail(trimmed, password)
                }
                when (result) {
                    // Success needs no navigation: the Firebase auth state listener hides this screen.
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
            runCatching { emailFocusRequester.requestFocus() }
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

    val cardShape = RoundedCornerShape(28.dp)
    val bgPainter = painterResource(id = R.drawable.img_dune_login_bg_1796724729202)
    val bgCd = stringResource(R.string.cd_login_background)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF2B2118))
            .onGloballyPositioned { coords ->
                rootSize = coords.size
                rootOriginInRoot = coords.positionInRoot()
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { focusManager.clearFocus() }
            .testTag("login_screen")
    ) {
        // 1) Crisp full-bleed desert canyon, dune, traveler & camel photograph
        Image(
            painter = bgPainter,
            contentDescription = bgCd,
            contentScale = ContentScale.Crop,
            alignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle atmospheric grounding gradient near bottom so footer copy stays effortless to read
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color(0x201E140C),
                        0.16f to Color(0x281E140C),
                        0.40f to Color.Transparent,
                        0.66f to Color(0x1F241B13),
                        0.88f to Color(0x6E201710),
                        1.00f to Color(0xA619120C)
                    )
                )
        )

        // 2) Responsive edge-to-edge layout keeping traveler & camel framed cleanly between logo and card
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Fit-to-screen: no scrolling. Spacing and logo shrink on short screens.
            val compact = maxHeight < 720.dp
            val topHeroSpacer = (maxHeight * 0.06f).coerceIn(8.dp, 72.dp)
            val centerSceneSpacer = (maxHeight * 0.03f).coerceIn(4.dp, 40.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(topHeroSpacer))

                // TOP BRAND HERO: Geometric Camel Mark + wide-tracked "DUNE" + "Explore the sands"
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .alpha(heroAlpha)
                        .testTag("login_brand_hero")
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_camel_logo),
                        contentDescription = stringResource(R.string.cd_brand_logo),
                        colorFilter = ColorFilter.tint(DuneCreamInk),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(width = if (compact) 104.dp else 148.dp, height = if (compact) 76.dp else 108.dp)
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = stringResource(R.string.login_brand_title),
                            style = TextStyle(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 35.sp,
                                lineHeight = 38.sp,
                                letterSpacing = 8.5.sp,
                                color = DuneCreamInk,
                                textDirection = TextDirection.Ltr,
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.28f),
                                    offset = Offset(0f, 2f),
                                    blurRadius = 10f
                                )
                            ),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 8.5.dp) // Visually centers trailing letterSpacing
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = stringResource(R.string.login_tagline),
                        style = TextStyle(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Normal,
                            fontSize = 15.5.sp,
                            lineHeight = 20.sp,
                            letterSpacing = if (isRtl) 0.sp else 0.35.sp,
                            color = DuneSoftWhite.copy(alpha = 0.92f),
                            textAlign = TextAlign.Center,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.34f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 8f
                            )
                        ),
                        maxLines = 1
                    )
                }

                // Open breathing space exposing the blue-robed Bedouin & camel walking on the dune ridge
                Spacer(modifier = Modifier.weight(1f, fill = true))
                Spacer(modifier = Modifier.height(centerSceneSpacer))

                // FROSTED GLASS LOGIN CARD
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                        .alpha(cardAlpha)
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            cardOffsetInRoot = IntOffset(
                                x = (pos.x - rootOriginInRoot.x).roundToInt(),
                                y = (pos.y - rootOriginInRoot.y).roundToInt()
                            )
                        }
                        .clip(cardShape)
                        .border(
                            width = 0.95.dp,
                            brush = Brush.verticalGradient(
                                0.0f to DuneSoftWhite.copy(alpha = 0.42f),
                                0.5f to DuneSoftWhite.copy(alpha = 0.20f),
                                1.0f to DuneSoftWhite.copy(alpha = 0.30f)
                            ),
                            shape = cardShape
                        )
                        .testTag("login_glass_card")
                ) {
                    // True GPU backdrop blur on Android 12+ (API 31+) aligned pixel-for-pixel to root background
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        rootSize.width > 0 &&
                        rootSize.height > 0
                    ) {
                        Box(modifier = Modifier.matchParentSize()) {
                            Image(
                                painter = bgPainter,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.Center,
                                modifier = Modifier
                                    .layout { measurable, _ ->
                                        val placeable = measurable.measure(
                                            Constraints.fixed(rootSize.width, rootSize.height)
                                        )
                                        layout(0, 0) {
                                            placeable.place(
                                                x = -cardOffsetInRoot.x,
                                                y = -cardOffsetInRoot.y
                                            )
                                        }
                                    }
                                    .blur(22.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                            )
                        }
                    }

                    // Warm translucent desert glass veil (adapts opacity gracefully on API < 31)
                    val topGlassAlpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.36f else 0.72f
                    val midGlassAlpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.46f else 0.78f
                    val botGlassAlpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.62f else 0.86f
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    0.00f to Color(0xFFB39B83).copy(alpha = topGlassAlpha),
                                    0.42f to Color(0xFF7D6854).copy(alpha = midGlassAlpha),
                                    1.00f to Color(0xFF332920).copy(alpha = botGlassAlpha)
                                )
                            )
                    )

                    // Inner specular top highlight for authentic glass depth
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to Color.Transparent,
                                    0.25f to DuneSoftWhite.copy(alpha = 0.28f),
                                    0.5f to DuneSoftWhite.copy(alpha = 0.44f),
                                    0.75f to DuneSoftWhite.copy(alpha = 0.28f),
                                    1.0f to Color.Transparent
                                )
                            )
                    )

                    // Card content
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AnimatedContent(
                            targetState = isSignUpMode,
                            transitionSpec = {
                                fadeIn(tween(180)).togetherWith(fadeOut(tween(140)))
                            },
                            label = "login_heading"
                        ) { signingUp ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = stringResource(
                                        if (signingUp) R.string.login_signup_welcome
                                        else R.string.login_welcome
                                    ),
                                    style = TextStyle(
                                        fontFamily = uiFont,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 25.sp,
                                        lineHeight = 30.sp,
                                        letterSpacing = if (isRtl) 0.sp else (-0.2).sp,
                                        color = DuneSoftWhite
                                    ),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = stringResource(
                                        if (signingUp) R.string.login_signup_subtitle
                                        else R.string.login_subtitle
                                    ),
                                    style = TextStyle(
                                        fontFamily = uiFont,
                                        fontWeight = FontWeight.Normal,
                                        fontSize = 14.5.sp,
                                        lineHeight = 20.sp,
                                        color = DuneSoftWhite.copy(alpha = 0.86f)
                                    ),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(19.dp))

                        // Full Name field slides in smoothly only in Sign Up mode
                        AnimatedVisibility(
                            visible = isSignUpMode,
                            enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                            exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
                        ) {
                            Column {
                                GlassTextField(
                                    value = fullName,
                                    onValueChange = { if (it.length <= 40) fullName = it },
                                    placeholder = stringResource(R.string.login_name_hint),
                                    leadingIcon = Icons.Outlined.Person,
                                    fontFamily = uiFont,
                                    isError = false,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Words,
                                        keyboardType = KeyboardType.Text,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { emailFocusRequester.requestFocus() }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("login_name_input")
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }

                        // Email address glass input
                        GlassTextField(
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
                            isError = showEmailError,
                            forceLtrInput = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { passwordFocusRequester.requestFocus() }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(emailFocusRequester),
                            fieldTestTag = "login_email_input"
                        )

                        AnimatedVisibility(
                            visible = showEmailError,
                            enter = fadeIn(tween(150)) + expandVertically(tween(150)),
                            exit = fadeOut(tween(120)) + shrinkVertically(tween(120))
                        ) {
                            Text(
                                text = stringResource(R.string.login_error_invalid_email),
                                style = TextStyle(
                                    fontFamily = uiFont,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = DuneErrorWarm,
                                    textDirection = TextDirection.Content
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, start = 4.dp, end = 4.dp)
                                    .testTag("login_email_error")
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Password glass input with show/hide toggle
                        GlassTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                if (showPasswordError) showPasswordError = false
                                authError = null
                            },
                            placeholder = stringResource(R.string.login_password_hint),
                            leadingIcon = Icons.Outlined.Lock,
                            fontFamily = uiFont,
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
                            keyboardActions = KeyboardActions(
                                onDone = { submitEmail() }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(passwordFocusRequester)
                                .testTag("login_password_input")
                        )

                        val feedbackText: String? = when {
                            showPasswordError && isSignUpMode ->
                                stringResource(R.string.login_error_password_short, EmailAuthController.MIN_PASSWORD_LENGTH)
                            showPasswordError -> stringResource(R.string.login_error_password_required)
                            authError != null -> stringResource(authError!!.messageRes())
                            resetSent -> stringResource(R.string.login_reset_sent)
                            else -> null
                        }
                        AnimatedVisibility(
                            visible = feedbackText != null,
                            enter = fadeIn(tween(150)) + expandVertically(tween(150)),
                            exit = fadeOut(tween(120)) + shrinkVertically(tween(120))
                        ) {
                            Text(
                                text = feedbackText.orEmpty(),
                                style = TextStyle(
                                    fontFamily = uiFont,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (resetSent && authError == null && !showPasswordError) {
                                        DuneCreamInk
                                    } else {
                                        DuneErrorWarm
                                    },
                                    textDirection = TextDirection.Content
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, start = 4.dp, end = 4.dp)
                                    .testTag("login_auth_feedback")
                            )
                        }

                        if (!isSignUpMode) {
                            Text(
                                text = stringResource(R.string.login_forgot_password),
                                style = TextStyle(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                    color = DuneSoftWhite.copy(alpha = 0.92f),
                                    textDirection = TextDirection.Content
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .align(Alignment.End)
                                    .padding(top = 4.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = !isBusy, role = Role.Button) { requestPasswordReset() }
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                                    .testTag("login_forgot_password")
                            )
                        }

                        Spacer(modifier = Modifier.height(11.dp))

                        // OR hairline divider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                thickness = 0.7.dp,
                                color = DuneSoftWhite.copy(alpha = 0.28f)
                            )
                            Text(
                                text = stringResource(R.string.login_or_divider),
                                style = TextStyle(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 12.sp,
                                    letterSpacing = if (isRtl) 0.sp else 0.8.sp,
                                    color = DuneSoftWhite.copy(alpha = 0.78f)
                                )
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                thickness = 0.7.dp,
                                color = DuneSoftWhite.copy(alpha = 0.28f)
                            )
                        }

                        Spacer(modifier = Modifier.height(15.dp))

                        // Primary solid white "Continue with Google" button
                        Surface(
                            onClick = {
                                focusManager.clearFocus()
                                onContinueWithGoogle()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = DuneSoftWhite,
                            contentColor = DuneGoogleInk,
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(49.dp)
                                .testTag("login_google_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                GoogleGMark(
                                    contentDescription = stringResource(R.string.cd_google_logo),
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.login_continue_google),
                                    style = TextStyle(
                                        fontFamily = uiFont,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.8.sp,
                                        color = DuneGoogleInk
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(11.dp))

                        // Secondary dark frosted glass "Continue with Email" button
                        Surface(
                            onClick = ::submitEmail,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF423528).copy(alpha = 0.56f),
                            contentColor = DuneSoftWhite,
                            border = BorderStroke(0.85.dp, DuneSoftWhite.copy(alpha = 0.36f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(49.dp)
                                .testTag("login_email_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Email,
                                    contentDescription = null,
                                    tint = DuneSoftWhite.copy(alpha = 0.94f),
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(
                                        when {
                                            isBusy -> R.string.login_busy
                                            isSignUpMode -> R.string.login_signup_email
                                            else -> R.string.login_continue_email
                                        }
                                    ),
                                    style = TextStyle(
                                        fontFamily = uiFont,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.8.sp,
                                        color = DuneSoftWhite
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Legal footer inside card
                        Text(
                            text = stringResource(R.string.login_legal_prefix),
                            style = TextStyle(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.Normal,
                                fontSize = 11.8.sp,
                                lineHeight = 16.sp,
                                color = DuneSoftWhite.copy(alpha = 0.78f)
                            ),
                            textAlign = TextAlign.Center
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.login_terms),
                                style = TextStyle(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.8.sp,
                                    lineHeight = 18.sp,
                                    color = DuneSoftWhite.copy(alpha = 0.95f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(role = Role.Button) { activeLegalModal = "terms" }
                                    .padding(horizontal = 3.dp, vertical = 2.dp)
                                    .testTag("login_terms_link")
                            )
                            Text(
                                text = if (isRtl) " و " else " & ",
                                style = TextStyle(
                                    fontFamily = uiFont,
                                    fontSize = 11.8.sp,
                                    color = DuneSoftWhite.copy(alpha = 0.75f)
                                )
                            )
                            Text(
                                text = stringResource(R.string.login_privacy),
                                style = TextStyle(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.8.sp,
                                    lineHeight = 18.sp,
                                    color = DuneSoftWhite.copy(alpha = 0.95f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(role = Role.Button) { activeLegalModal = "privacy" }
                                    .padding(horizontal = 3.dp, vertical = 2.dp)
                                    .testTag("login_privacy_link")
                            )
                        }
                    }
                }

                // BOTTOM FOOTER OUTSIDE CARD: "Don't have an account? Sign up"
                Row(
                    modifier = Modifier
                        .alpha(cardAlpha)
                        .padding(top = if (compact) 6.dp else 14.dp, bottom = if (compact) 4.dp else 12.dp)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) {
                            isSignUpMode = !isSignUpMode
                            showEmailError = false
                            showPasswordError = false
                            authError = null
                            resetSent = false
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("login_toggle_mode_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (isSignUpMode) R.string.login_have_account
                            else R.string.login_no_account
                        ),
                        style = TextStyle(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Normal,
                            fontSize = 13.5.sp,
                            color = DuneSoftWhite.copy(alpha = 0.80f)
                        )
                    )
                    Text(
                        text = stringResource(
                            if (isSignUpMode) R.string.login_sign_in_cta
                            else R.string.login_sign_up_cta
                        ),
                        style = TextStyle(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = DuneCreamInk
                        )
                    )
                }
            }
        }
    }

    // Legal info modal for Terms of Service / Privacy Policy
    if (activeLegalModal != null) {
        val isTerms = activeLegalModal == "terms"
        AlertDialog(
            onDismissRequest = { activeLegalModal = null },
            containerColor = Color(0xFF231D18),
            titleContentColor = DuneSoftWhite,
            textContentColor = DuneSoftWhite.copy(alpha = 0.84f),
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
                        color = DuneCreamInk
                    )
                }
            }
        )
    }
}

@Composable
private fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    fontFamily: FontFamily,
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
    val shape = RoundedCornerShape(12.dp)
    val borderColor = when {
        isError -> DuneErrorWarm.copy(alpha = 0.90f)
        isFocused -> DuneSoftWhite.copy(alpha = 0.82f)
        else -> DuneSoftWhite.copy(alpha = 0.36f)
    }
    val fillColor = if (isFocused) {
        Color(0xFF423528).copy(alpha = 0.44f)
    } else {
        Color(0xFF4F4032).copy(alpha = 0.28f)
    }

    Row(
        modifier = modifier
            .height(49.dp)
            .clip(shape)
            .background(fillColor)
            .border(width = if (isFocused || isError) 1.2.dp else 0.85.dp, color = borderColor, shape = shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = DuneSoftWhite.copy(alpha = if (isFocused) 0.96f else 0.84f),
            modifier = Modifier.size(19.dp)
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
                        fontWeight = FontWeight.Normal,
                        fontSize = 14.5.sp,
                        color = DuneSoftWhite.copy(alpha = 0.78f),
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
                    fontWeight = FontWeight.Normal,
                    fontSize = 14.8.sp,
                    color = DuneSoftWhite,
                    textDirection = if (forceLtrInput && value.isNotEmpty()) TextDirection.Ltr else TextDirection.Content
                ),
                cursorBrush = SolidColor(DuneCreamInk),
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
            Icon(
                imageVector = trailingIcon,
                contentDescription = trailingIconDescription,
                tint = DuneSoftWhite.copy(alpha = 0.84f),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) { onTrailingIconClick?.invoke() }
                    .padding(7.dp)
            )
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

        // Red top-left arc
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = -150f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        // Yellow left arc
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 150f,
            sweepAngle = 60f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        // Green bottom arc
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 42f,
            sweepAngle = 108f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        // Blue right arc
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -5f,
            sweepAngle = 49f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        // Blue horizontal crossbar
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
