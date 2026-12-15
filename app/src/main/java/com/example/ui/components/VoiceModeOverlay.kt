package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.VoiceSessionState
import com.example.ui.theme.MomentumGreen
import com.example.ui.theme.DuneTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun VoiceModeOverlay(
    voiceState: VoiceSessionState,
    hasMicPermission: Boolean,
    isRecognitionAvailable: Boolean,
    voiceLanguage: AppLanguage = AppLanguage.ENGLISH,
    isPrivateVoice: Boolean = true,
    onRequestPermission: () -> Unit,
    onToggleListening: () -> Unit,
    onSendPartial: (String) -> Unit,
    onSubmitTypedFallback: (String) -> Unit = onSendPartial,
    onStopSpeaking: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)
    val colors = DuneTheme.colors
    val isUiArabic = voiceLanguage == AppLanguage.ARABIC
    var typedFallback by remember { mutableStateOf("") }

    val isListening = voiceState is VoiceSessionState.Listening
    val isProcessing = voiceState is VoiceSessionState.Processing
    val isSpeaking = voiceState is VoiceSessionState.Speaking
    val rawAmplitude = (voiceState as? VoiceSessionState.Listening)?.amplitude ?: 0f
    val smoothAmplitude by animateFloatAsState(
        targetValue = when {
            isListening -> rawAmplitude.coerceAtLeast(0.18f)
            isSpeaking -> 0.48f
            isProcessing -> 0.30f
            else -> 0.05f
        },
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 260f),
        label = "voice_amp"
    )

    val phaseTransition = rememberInfiniteTransition(label = "voice_wave")
    val wavePhase by phaseTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background.copy(alpha = 0.99f))
            .drawBehind {
                val baseRadius = size.minDimension * (0.36f + smoothAmplitude * 0.24f)
                val color = when {
                    isListening -> colors.accentWarm.copy(alpha = 0.14f + smoothAmplitude * 0.16f)
                    isSpeaking -> colors.accentSand.copy(alpha = 0.18f)
                    isProcessing -> MomentumGreen.copy(alpha = 0.13f)
                    else -> colors.accentSand.copy(alpha = 0.07f)
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color, Color.Transparent),
                        center = Offset(size.width / 2f, size.height * 0.44f),
                        radius = baseRadius
                    ),
                    center = Offset(size.width / 2f, size.height * 0.44f),
                    radius = baseRadius
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.voice_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.headingInk
                )
                val closeCd = stringResource(R.string.close)
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(colors.inputBg)
                        .semantics { contentDescription = closeCd }
                        .testTag("voice_close_button")
                ) {
                    ThinCloseIcon(
                        tint = colors.primaryInk,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // Language & Private voice status pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surfaceHigh)
                        .border(1.dp, colors.inputBorder.copy(alpha = 0.55f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${voiceLanguage.code.uppercase(Locale.US)} · ${voiceLanguage.speechTag}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = DuneTheme.fonts.mono,
                            fontSize = 11.sp
                        ),
                        color = colors.bodyInk
                    )
                }
                if (isPrivateVoice) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MomentumGreen.copy(alpha = if (colors.isDark) 0.14f else 0.12f))
                            .border(1.dp, MomentumGreen.copy(alpha = 0.35f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = if (colors.isDark) MomentumGreen else Color(0xFF15803D),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (isUiArabic) "خاص · غير مشارك" else "Private · Not shared",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = if (colors.isDark) MomentumGreen else Color(0xFF15803D)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 460.dp)
                .padding(bottom = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                colors.accentSand.copy(alpha = 0.14f),
                                colors.surface.copy(alpha = 0.85f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = when {
                            isListening -> colors.accentWarm.copy(alpha = 0.65f)
                            isProcessing -> MomentumGreen.copy(alpha = 0.55f)
                            else -> colors.inputBorder
                        },
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_camel_logo),
                    contentDescription = stringResource(R.string.cd_brand_logo),
                    colorFilter = ColorFilter.tint(
                        when {
                            isListening -> colors.accentWarm
                            isSpeaking -> colors.accentSand
                            isProcessing -> MomentumGreen
                            else -> colors.heroLogo
                        }
                    ),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(width = 116.dp, height = 86.dp)
                )

                // The sound animation is drawn through the Dune emblem itself,
                // rather than as a separate generic equalizer below the logo.
                Canvas(
                    modifier = Modifier.size(width = 116.dp, height = 86.dp)
                ) {
                    val activeColor = when {
                        isListening -> colors.accentWarm
                        isSpeaking -> colors.accentSand
                        isProcessing -> MomentumGreen
                        else -> colors.muted
                    }
                    val live = isListening || isSpeaking || isProcessing
                    val speakingPulse = 0.30f + ((sin(wavePhase * 0.72f) + 1f) * 0.5f) * 0.24f
                    val strength = when {
                        isListening -> smoothAmplitude
                        isSpeaking -> speakingPulse
                        isProcessing -> 0.24f + ((sin(wavePhase) + 1f) * 0.5f) * 0.10f
                        else -> 0.035f
                    }
                    val stroke = 1.25.dp.toPx()
                    for (lineIndex in 0 until 5) {
                        val baseline = size.height * (0.34f + lineIndex * 0.085f)
                        val lineAmplitude = size.height * (0.012f + strength * 0.045f) *
                            (1f - abs(lineIndex - 2) * 0.13f)
                        val path = Path()
                        val steps = 48
                        for (step in 0..steps) {
                            val x = size.width * step / steps
                            val normalizedX = step.toFloat() / steps
                            val envelope = sin(Math.PI * normalizedX).toFloat().coerceAtLeast(0.12f)
                            val y = baseline + sin(
                                normalizedX * (Math.PI * 2.15f) + wavePhase + lineIndex * 0.62f
                            ).toFloat() * lineAmplitude * envelope
                            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = activeColor.copy(alpha = if (live) 0.52f else 0.20f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = stroke,
                                cap = StrokeCap.Round
                            )
                        )
                    }
                }
            }

            when {
                !isRecognitionAvailable -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.voice_unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (isUiArabic) {
                                "يمكنك الكتابة بالأسفل وسيقرأ لك Dune الرد صوتياً."
                            } else {
                                "Type below to still test spoken replies via device text-to-speech."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.accentSand,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                !hasMicPermission -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.voice_permission_needed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onRequestPermission,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.sendEnabledBg,
                                contentColor = colors.sendEnabledInk
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("voice_grant_permission_button")
                        ) {
                            Text(stringResource(R.string.voice_grant_permission))
                        }
                    }
                }
                voiceState is VoiceSessionState.Listening -> {
                    val text = voiceState.partialText.ifBlank {
                        stringResource(R.string.voice_listening_prompt)
                    }
                    Text(
                        text = text,
                        style = if (voiceState.partialText.isNotBlank()) {
                            MaterialTheme.typography.headlineSmall.copy(textDirection = TextDirection.Content)
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        color = if (voiceState.partialText.isNotBlank()) colors.headingInk else colors.muted,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                voiceState is VoiceSessionState.Processing -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = MomentumGreen
                            )
                            Text(
                                text = if (isUiArabic) "جارٍ إنهاء التحويل الصوتي…" else "Finalizing transcript…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MomentumGreen
                            )
                        }
                        if (voiceState.partialText.isNotBlank()) {
                            Text(
                                text = voiceState.partialText,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    textDirection = TextDirection.Content
                                ),
                                color = colors.headingInk,
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                voiceState is VoiceSessionState.Speaking -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.voice_speaking_prompt),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accentSand
                        )
                        Text(
                            text = voiceState.text,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                textDirection = TextDirection.Content
                            ),
                            color = colors.bodyInk,
                            textAlign = TextAlign.Center,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                voiceState is VoiceSessionState.Error -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = voiceState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.danger,
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(
                            onClick = onToggleListening,
                            shape = CircleShape,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("voice_retry_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = colors.headingInk,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isUiArabic) "إعادة المحاولة" else "Retry listening",
                                color = colors.headingInk,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                else -> {
                    Text(
                        text = stringResource(R.string.voice_idle_prompt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!isRecognitionAvailable && !isSpeaking) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(colors.inputBg)
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (typedFallback.isBlank()) {
                            Text(
                                text = if (isUiArabic) "اكتب رسالتك ليقرأ الرد…" else "Type a voice prompt…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.placeholder
                            )
                        }
                        BasicTextField(
                            value = typedFallback,
                            onValueChange = { typedFallback = it },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = colors.headingInk,
                                textDirection = TextDirection.Content
                            ),
                            cursorBrush = SolidColor(colors.accentSand),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    val trimmed = typedFallback.trim()
                                    if (trimmed.isNotEmpty()) {
                                        typedFallback = ""
                                        onSubmitTypedFallback(trimmed)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("voice_fallback_input")
                        )
                    }
                    val canSend = typedFallback.isNotBlank()
                    val sendCd = stringResource(R.string.cd_send_message)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (canSend) colors.sendEnabledBg else colors.sendDisabledBg)
                            .clickable(enabled = canSend, role = Role.Button) {
                                val trimmed = typedFallback.trim()
                                if (trimmed.isNotEmpty()) {
                                    typedFallback = ""
                                    onSubmitTypedFallback(trimmed)
                                }
                            }
                            .semantics { contentDescription = sendCd }
                            .testTag("voice_fallback_send_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        ThinSendArrowIcon(
                            tint = if (canSend) colors.sendEnabledInk else colors.disabledInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSpeaking) {
                    Button(
                        onClick = onStopSpeaking,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceHigh,
                            contentColor = colors.bodyInk
                        ),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("voice_stop_speaking_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(stringResource(R.string.tap_to_stop))
                    }
                } else if (isRecognitionAvailable && hasMicPermission) {
                    val mainCd = stringResource(
                        if (isListening) R.string.cd_mic_stop else R.string.cd_mic_dictation
                    )
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isListening -> colors.accentWarm
                                    isProcessing -> colors.surfaceHigh
                                    else -> colors.sendEnabledBg
                                }
                            )
                            .clickable(enabled = !isProcessing, role = Role.Button, onClick = onToggleListening)
                            .semantics { contentDescription = mainCd }
                            .testTag("voice_orb_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isListening -> {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = null,
                                    tint = Color(0xFFFFFFFF),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            isProcessing -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    strokeWidth = 2.5.dp,
                                    color = MomentumGreen
                                )
                            }
                            else -> {
                                VoiceWaveIcon(
                                    tint = colors.sendEnabledInk,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }

                    val partial = when (voiceState) {
                        is VoiceSessionState.Listening -> voiceState.partialText
                        is VoiceSessionState.Processing -> voiceState.partialText
                        else -> ""
                    }
                    if (partial.isNotBlank()) {
                        val sendCd = stringResource(R.string.cd_send_message)
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(colors.accentSand)
                                .border(1.dp, colors.inputBorder, CircleShape)
                                .clickable(role = Role.Button) { onSendPartial(partial) }
                                .semantics { contentDescription = sendCd }
                                .testTag("voice_send_partial_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            ThinSendArrowIcon(
                                tint = colors.accentSandOn,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
