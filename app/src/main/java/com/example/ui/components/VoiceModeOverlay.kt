package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import com.example.ui.theme.appStringResource as stringResource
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
import com.example.ui.theme.DuneTheme
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private data class StippleParticle(
    val baseAngle: Float,
    val radialOffset: Float,
    val radiusFraction: Float,
    val driftSpeed: Float,
    val driftPhase: Float,
    val alpha: Float,
    val isOuterDust: Boolean
)

/**
 * Generates a deterministic monochrome stippled ring of particles that clusters
 * densely along the circumference and scatters softly inward and outward.
 */
private fun generateStippleRing(count: Int = 520): List<StippleParticle> {
    val rng = Random(4207L)
    return List(count) { idx ->
        val angle = rng.nextFloat() * (2f * PI.toFloat())
        val bucket = idx % 10
        val (radialOffset, alpha, radiusFraction, isOuterDust) = when {
            // Core dense rim band (60%)
            bucket < 6 -> {
                val spread = (rng.nextGaussian().toFloat().coerceIn(-2.2f, 2.2f)) * 0.038f
                Quad(spread, 0.42f + rng.nextFloat() * 0.46f, 0.0046f + rng.nextFloat() * 0.0048f, false)
            }
            // Inner sparse stardust (20%)
            bucket < 8 -> {
                val inward = -rng.nextFloat().pow(1.45f) * 0.46f
                Quad(inward, 0.14f + rng.nextFloat() * 0.34f, 0.0038f + rng.nextFloat() * 0.0044f, false)
            }
            // Outer fine halo scatter (20%)
            else -> {
                val outward = 0.03f + rng.nextFloat().pow(1.9f) * 0.17f
                Quad(outward, 0.16f + rng.nextFloat() * 0.36f, 0.0038f + rng.nextFloat() * 0.0042f, true)
            }
        }
        StippleParticle(
            baseAngle = angle,
            radialOffset = radialOffset,
            radiusFraction = radiusFraction,
            driftSpeed = 0.35f + rng.nextFloat() * 0.9f,
            driftPhase = rng.nextFloat() * (2f * PI.toFloat()),
            alpha = alpha,
            isOuterDust = isOuterDust
        )
    }
}

private data class Quad(
    val radialOffset: Float,
    val alpha: Float,
    val radiusFraction: Float,
    val isOuterDust: Boolean
)

/**
 * Minimal full-screen voice conversation UX:
 * - Pure calm surface (`colors.background`).
 * - Top-end settings gear button.
 * - Center stippled monochrome particle ring that breathes and reacts live to voice state & amplitude.
 * - Bottom-start circular close (`×`) button and bottom-end circular microphone button.
 */
@Composable
fun VoiceModeOverlay(
    voiceState: VoiceSessionState,
    hasMicPermission: Boolean,
    isRecognitionAvailable: Boolean,
    voiceLanguage: AppLanguage = AppLanguage.ENGLISH,
    @Suppress("UNUSED_PARAMETER") isPrivateVoice: Boolean = true,
    onRequestPermission: () -> Unit,
    onToggleListening: () -> Unit,
    onSendPartial: (String) -> Unit,
    onSubmitTypedFallback: (String) -> Unit = onSendPartial,
    onStopSpeaking: () -> Unit,
    onOpenSettings: () -> Unit = {},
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
            isListening -> rawAmplitude.coerceIn(0.16f, 1f)
            isSpeaking -> 0.56f
            isProcessing -> 0.32f
            else -> 0.04f
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 220f),
        label = "voice_particle_amp"
    )

    val phaseTransition = rememberInfiniteTransition(label = "voice_particles")
    val slowRotation by phaseTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 36_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particle_rotation"
    )
    val pulsePhase by phaseTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particle_pulse"
    )

    val particles = remember { generateStippleRing(520) }

    val partialText = when (voiceState) {
        is VoiceSessionState.Listening -> voiceState.partialText
        is VoiceSessionState.Processing -> voiceState.partialText
        else -> ""
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 14.dp)
            .testTag("voice_mode_overlay")
    ) {
        // Top-end minimal settings gear button
        val settingsCd = stringResource(R.string.nav_settings)
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(48.dp)
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .semantics { contentDescription = settingsCd }
                .testTag("voice_settings_button")
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_settings_gear),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colors.primaryInk.copy(alpha = 0.78f)),
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(22.dp)
            )
        }

        // Center stippled particle ring + minimal contextual caption only when active/needed
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(bottom = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .fillMaxWidth(0.76f)
                    .aspectRatio(1f)
                    .clickable(
                        enabled = hasMicPermission && isRecognitionAvailable,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (isSpeaking || isProcessing) onStopSpeaking() else onToggleListening()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                val dotColor = colors.primaryInk
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val baseR = size.minDimension * 0.365f
                    val idleBreath = sin(pulsePhase) * 0.012f
                    val speedBoost = when {
                        isProcessing -> 3.0f
                        isSpeaking -> 2.1f
                        isListening -> 1.5f
                        else -> 1.0f
                    }
                    val radialWaveStrength = when {
                        isListening -> smoothAmplitude * 0.095f
                        isSpeaking -> 0.045f + (sin(pulsePhase * 2.2f) * 0.5f + 0.5f) * 0.048f
                        isProcessing -> 0.028f + (sin(pulsePhase * 3f) * 0.5f + 0.5f) * 0.022f
                        else -> 0.012f
                    }

                    for (p in particles) {
                        val angle = p.baseAngle + slowRotation * (if (p.isOuterDust) -0.55f else 1f) * speedBoost
                        val ripple = sin(angle * 5f + pulsePhase * 2f + p.driftPhase) * radialWaveStrength
                        val drift = sin(pulsePhase * p.driftSpeed + p.driftPhase) *
                            (if (isListening || isSpeaking) 0.022f else 0.008f)
                        val r = baseR * (1f + p.radialOffset + idleBreath + ripple + drift)
                        val px = cx + cos(angle) * r
                        val py = cy + sin(angle) * r
                        val dotRadius = size.minDimension * p.radiusFraction *
                            (1f + if (isListening || isSpeaking) smoothAmplitude * 0.25f else 0f)
                        val effectiveAlpha = (p.alpha * when {
                            isListening -> 0.85f + smoothAmplitude * 0.25f
                            isSpeaking -> 0.92f
                            isProcessing -> 0.72f + (sin(pulsePhase * 2f + p.driftPhase) * 0.5f + 0.5f) * 0.25f
                            else -> 0.78f
                        }).coerceIn(0.08f, 0.96f)

                        drawCircle(
                            color = dotColor.copy(alpha = effectiveAlpha),
                            radius = dotRadius,
                            center = Offset(px, py)
                        )
                    }
                }
            }

            // Minimal whisper-quiet state / transcript / error line only when active or action needed
            when {
                !isRecognitionAvailable -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.voice_unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (isUiArabic) {
                                "اكتب رسالتك بالأسفل وسيقرأ الرد صوتياً."
                            } else {
                                "Type below for spoken replies."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
                !hasMicPermission -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 16.dp)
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
                voiceState is VoiceSessionState.Error -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = voiceState.message,
                            style = MaterialTheme.typography.bodySmall,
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
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isUiArabic) "إعادة المحاولة" else "Retry",
                                color = colors.headingInk,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                voiceState is VoiceSessionState.Listening && voiceState.partialText.isNotBlank() -> {
                    Text(
                        text = voiceState.partialText,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            textDirection = TextDirection.Content,
                            fontSize = 18.sp,
                            lineHeight = 26.sp
                        ),
                        color = colors.headingInk.copy(alpha = 0.88f),
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .padding(horizontal = 12.dp)
                    )
                }
                voiceState is VoiceSessionState.Processing && voiceState.partialText.isNotBlank() -> {
                    Text(
                        text = voiceState.partialText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDirection = TextDirection.Content
                        ),
                        color = colors.muted,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .padding(horizontal = 12.dp)
                    )
                }
                voiceState is VoiceSessionState.Speaking -> {
                    Text(
                        text = voiceState.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDirection = TextDirection.Content
                        ),
                        color = colors.muted.copy(alpha = 0.86f),
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .padding(horizontal = 12.dp)
                    )
                }
            }
        }

        // Bottom controls: optional fallback input + two soft circular corner buttons (× and mic)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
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
                            cursorBrush = SolidColor(colors.primaryInk),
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Bottom-start: soft circular close (×) button
                val closeCd = stringResource(R.string.close)
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(colors.inputBg)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .semantics { contentDescription = closeCd }
                        .testTag("voice_close_button"),
                    contentAlignment = Alignment.Center
                ) {
                    ThinCloseIcon(
                        tint = colors.primaryInk,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Optional centered send action while speaking/capturing live transcript
                AnimatedVisibility(
                    visible = partialText.isNotBlank() && !isSpeaking && isRecognitionAvailable && hasMicPermission,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(140))
                ) {
                    val sendCd = stringResource(R.string.cd_send_message)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(colors.sendEnabledBg)
                            .clickable(role = Role.Button) { onSendPartial(partialText) }
                            .semantics { contentDescription = sendCd }
                            .testTag("voice_send_partial_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        ThinSendArrowIcon(
                            tint = colors.sendEnabledInk,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Bottom-end: soft circular mic / stop button
                val actionCd = stringResource(
                    when {
                        isSpeaking -> R.string.tap_to_stop
                        isListening -> R.string.cd_mic_stop
                        else -> R.string.cd_mic_dictation
                    }
                )
                val micBg = when {
                    isListening -> colors.primaryInk
                    isSpeaking -> colors.primaryInk
                    else -> colors.inputBg
                }
                val micInk = when {
                    isListening || isSpeaking -> colors.background
                    else -> colors.primaryInk
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(micBg)
                        .then(
                            if (isListening) {
                                Modifier.border(2.dp, colors.primaryInk.copy(alpha = 0.2f), CircleShape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable(
                            enabled = isSpeaking || isProcessing || (hasMicPermission && isRecognitionAvailable),
                            role = Role.Button,
                            onClick = {
                                if (isSpeaking || isProcessing) onStopSpeaking() else onToggleListening()
                            }
                        )
                        .semantics { contentDescription = actionCd }
                        .testTag(if (isSpeaking || isProcessing) "voice_stop_speaking_button" else "voice_orb_button"),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isProcessing -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = colors.primaryInk
                            )
                        }
                        isSpeaking -> {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = null,
                                tint = micInk,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        else -> {
                            OutlineMicIcon(
                                tint = micInk.copy(alpha = if (!hasMicPermission || !isRecognitionAvailable) 0.42f else 1f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
