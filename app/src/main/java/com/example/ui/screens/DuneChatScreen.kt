package com.example.ui.screens

import com.example.ui.components.OfflineBanner
import com.example.data.observeOnline
import com.example.model.ChatRole
import androidx.compose.material3.TextButton
import android.content.ContextWrapper
import android.app.Activity
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import com.example.ui.theme.appStringResource as stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.agent.AgentViewModel
import com.example.agent.ProjectAgentOverlay
import coil.compose.AsyncImage
import com.example.R
import com.example.data.FileExportHelper
import com.example.data.InputLimits
import com.example.model.AppLanguage
import com.example.model.AttachedUserFile
import com.example.model.ChatMessage
import com.example.model.WorkspaceConnector
import com.example.model.GeneratedFileAttachment
import com.example.model.GeneratedImagePreview
import com.example.model.SellerListingData
import com.example.model.VoiceSessionState
import com.example.ui.components.AccountPage
import com.example.ui.components.ActiveConnectorsTopPill
import com.example.ui.components.ArtifactItemAction
import com.example.ui.components.ArtifactsBrowserScreen
import com.example.ui.components.collectArtifactsByCategory
import com.example.ui.components.AssistantTypingRow
import com.example.ui.components.AsymmetricHamburgerIcon
import com.example.ui.components.ConversationTransferSheetContent
import com.example.ui.components.DevAgentFullScreenIde
import com.example.ui.components.GeneratedImageArtworkCanvas
import com.example.ui.components.GhostIcon
import com.example.ui.components.OnScreenConnectorsSheet
import com.example.ui.components.AiTaskSheet
import com.example.ui.components.ConnectorsHubSheet
import com.example.ui.components.DuneCamelSvgHero
import com.example.ui.components.DuneDrawerContent
import com.example.ui.components.DuneInputBar
import com.example.ui.components.DuneMessageItem
import com.example.ui.components.SettingsPage
import com.example.ui.components.StoryPaperFullScreenReader
import com.example.ui.components.ThinCloseIcon
import com.example.ui.components.ThinNewChatIcon
import com.example.ui.components.VoiceModeOverlay
import com.example.ui.components.rememberSoftPremiumTokens
import com.example.security.AiToolActionRequest
import com.example.security.ParentSecurityViewModel
import com.example.security.PolicyEvaluationResult
import com.example.security.SensitiveOperationType
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.ProvideAppLocale
import com.example.ui.theme.containsArabicScript
import com.example.ui.theme.isDominantlyArabic
import com.example.viewmodel.ChatViewModel
import com.example.voice.SpeechAssistant
import com.example.voice.VoiceLoopPolicy
import com.example.voice.VoiceSentenceStreamer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

private enum class PendingAudioAction {
    NONE,
    INLINE_DICTATION,
    VOICE_OVERLAY
}

private sealed interface PendingSafExport {
    val suggestedFileName: String

    data class Attachment(val file: GeneratedFileAttachment) : PendingSafExport {
        override val suggestedFileName: String get() = file.fileName
    }

    data class ImagePng(val preview: GeneratedImagePreview) : PendingSafExport {
        override val suggestedFileName: String
            get() {
                val slug = preview.title.lowercase(Locale.US)
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_')
                    .ifBlank { "dune_artwork" }
                    .take(28)
                return "$slug.png"
            }
    }

    data class TextFile(
        override val suggestedFileName: String,
        val content: String
    ) : PendingSafExport
}

private const val PAPER_UTTERANCE_PREFIX = "paper:"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DuneChatScreen(
    viewModel: ChatViewModel,
    securityViewModel: ParentSecurityViewModel,
    adminViewModel: com.example.security.AdminViewModel? = null,
    onPerformFullSignOut: () -> Unit = { viewModel.signOut() },
    isDeletingAccount: Boolean = false,
    onDeleteAccount: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val securityState by securityViewModel.uiState.collectAsStateWithLifecycle()
    val agentViewModel: AgentViewModel = viewModel()
    val agentState by agentViewModel.uiState.collectAsStateWithLifecycle()
    val colors = DuneTheme.colors
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext ?: context }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    val isArabicUi = uiState.preferences.language == AppLanguage.ARABIC
    val isOnline by remember(appContext) { observeOnline(appContext) }
        .collectAsStateWithLifecycle(initialValue = true)
    var showOfflineBanner by remember { mutableStateOf(false) }
    var editingUserMessage by remember { mutableStateOf<ChatMessage?>(null) }

    LaunchedEffect(isOnline) {
        if (!isOnline) {
            showOfflineBanner = true
            delay(3_500L)
            showOfflineBanner = false
        } else {
            showOfflineBanner = false
        }
    }

    // Keep active long-running AI responses running even when the user switches away or exits the app.
    // Generation only stops when the user explicitly taps Stop (in-app or in the background notification).

    // Centralized AI Security Gateway hook: no chat prompt or checkout action bypasses the policy engine
    fun dispatchThroughSecurityGateway(
        promptText: String,
        onBlocked: (() -> Unit)? = null,
        onAllowed: () -> Unit
    ) {
        val trimmed = promptText.trim()
        if (trimmed.isEmpty()) {
            onAllowed()
            return
        }
        when (val decision = securityViewModel.evaluateChatPrompt(trimmed)) {
            is PolicyEvaluationResult.Allow -> onAllowed()
            is PolicyEvaluationResult.Deny -> {
                onBlocked?.invoke()
                scope.launch {
                    snackbarHostState.showSnackbar(
                        if (isArabicUi) decision.reasonAr else decision.reasonEn
                    )
                }
            }
            is PolicyEvaluationResult.RequireParentApproval -> {
                onBlocked?.invoke()
                if (securityState.isOffline || securityState.family == null) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (isArabicUi) {
                                "تم إيقاف الطلب: يتطلب موافقة ولي الأمر الحيوية عبر الاتصال بالخادم."
                            } else {
                                "Action paused: live biometric approval from the parent device is required."
                            }
                        )
                    }
                } else {
                    val toolReq = AiToolActionRequest(
                        requestId = "req_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                        operationType = decision.operationType,
                        title = if (isArabicUi) decision.operationType.titleAr else decision.operationType.titleEn,
                        destination = "Dune AI Chat",
                        affectedResources = trimmed.take(180),
                        consequences = if (isArabicUi) decision.reasonAr else decision.reasonEn,
                        rawPayload = trimmed,
                        requestedByModel = true,
                        isOffline = securityState.isOffline
                    )
                    securityViewModel.submitSensitiveActionForApproval(toolReq) { res ->
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (res.isSuccess) {
                                    if (isArabicUi) {
                                        "تم إرسال طلب موافقة إلى جهاز ولي الأمر الموثوق. لن يُنفَّذ قبل التحقق الحيوي."
                                    } else {
                                        "Approval request sent to the trusted parent device. Execution is paused until verified."
                                    }
                                } else {
                                    if (isArabicUi) {
                                        "تعذر إرسال طلب الموافقة؛ تم إيقاف التنفيذ تلقائياً."
                                    } else {
                                        "Could not submit approval request; execution stayed blocked."
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    var isDrawerOpen by remember { mutableStateOf(false) }
    var pendingAudioAction by remember { mutableStateOf(PendingAudioAction.NONE) }
    var pendingSafExport by remember { mutableStateOf<PendingSafExport?>(null) }
    var hasMicPermission by remember {
        mutableStateOf(
            runCatching {
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        )
    }

    // Collapse the expandable composer back to its simple pill when the keyboard closes while empty
    val isImeVisible = WindowInsets.isImeVisible
    var wasImeVisible by remember { mutableStateOf(false) }
    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible) {
            val s = viewModel.uiState.value
            if (s.inputText.isEmpty() && !s.hasPendingAttachments && !s.isDictatingInline) {
                focusManager.clearFocus()
            }
        }
        wasImeVisible = isImeVisible
    }

    val copiedText = stringResource(R.string.copied_feedback)
    val clearedText = stringResource(R.string.account_cleared_feedback)
    val voiceUnavailableText = stringResource(R.string.voice_unavailable)
    val voiceNoMatchText = stringResource(R.string.voice_error_no_match)
    val voicePermissionNeededText = stringResource(R.string.voice_permission_needed)

    val liveVoiceTurn = remember {
        object {
            @Volatile var activeTurnTag: String? = null
            @Volatile var streamStarted: Boolean = false
            @Volatile var autoResumeJob: Job? = null
            @Volatile var lastAcceptedTranscript: String? = null
            @Volatile var lastAcceptedAtMs: Long = 0L
            val policy = VoiceLoopPolicy()
            val streamer = VoiceSentenceStreamer()
            fun resetRetries() {
                policy.reset()
            }
            fun cancelAll() {
                activeTurnTag = null
                streamStarted = false
                autoResumeJob?.cancel()
                autoResumeJob = null
                streamer.reset()
            }
        }
    }

    fun scheduleVoiceAutoResume(
        assistant: SpeechAssistant,
        delayMs: Long = VoiceLoopPolicy.DEFAULT_POST_TTS_RESUME_DELAY_MS,
        isSilenceRetry: Boolean = false,
        isErrorRetry: Boolean = false,
        errorFallbackMessage: String? = null
    ) {
        val resolvedDelayMs = when {
            isSilenceRetry -> when (val decision = liveVoiceTurn.policy.onSilenceTimeout(delayMs)) {
                is VoiceLoopPolicy.Decision.ResumeListening -> decision.delayMs
                VoiceLoopPolicy.Decision.PauseToIdle -> {
                    liveVoiceTurn.autoResumeJob?.cancel()
                    liveVoiceTurn.autoResumeJob = null
                    if (viewModel.uiState.value.isVoiceModeOpen) {
                        viewModel.updateVoiceState(VoiceSessionState.Idle)
                    }
                    return
                }
                VoiceLoopPolicy.Decision.StopWithError -> return
            }
            isErrorRetry -> when (val decision = liveVoiceTurn.policy.onTransientRecognizerError()) {
                is VoiceLoopPolicy.Decision.ResumeListening -> maxOf(delayMs, decision.delayMs)
                VoiceLoopPolicy.Decision.StopWithError -> {
                    liveVoiceTurn.autoResumeJob?.cancel()
                    liveVoiceTurn.autoResumeJob = null
                    if (viewModel.uiState.value.isVoiceModeOpen) {
                        viewModel.updateVoiceState(
                            VoiceSessionState.Error(errorFallbackMessage ?: voiceUnavailableText)
                        )
                    }
                    return
                }
                VoiceLoopPolicy.Decision.PauseToIdle -> return
            }
            else -> delayMs
        }

        liveVoiceTurn.autoResumeJob?.cancel()
        liveVoiceTurn.autoResumeJob = scope.launch {
            delay(resolvedDelayMs)
            // Wait briefly if the previous reply is still finishing trailing cleanup so Turn 2+ never drops.
            var waitedMs = 0L
            while (viewModel.uiState.value.isGenerating && waitedMs < 3_000L) {
                delay(100L)
                waitedMs += 100L
            }
            val latest = viewModel.uiState.value
            if (
                latest.isVoiceModeOpen &&
                !latest.isSettingsSheetOpen &&
                !latest.isGenerating &&
                liveVoiceTurn.activeTurnTag == null &&
                assistant.hasRecordAudioPermission() &&
                assistant.isRecognitionAvailable()
            ) {
                viewModel.updateVoiceState(VoiceSessionState.Listening())
                assistant.startListening(latest.preferences.resolvedVoiceLanguage().speechTag)
            } else if (latest.isVoiceModeOpen && !latest.isGenerating && liveVoiceTurn.activeTurnTag == null) {
                viewModel.updateVoiceState(VoiceSessionState.Idle)
            }
        }
    }

    fun dispatchRealtimeVoiceTurn(transcript: String, assistant: SpeechAssistant) {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) return
        liveVoiceTurn.cancelAll()
        liveVoiceTurn.resetRetries()
        liveVoiceTurn.lastAcceptedTranscript = cleaned
        liveVoiceTurn.lastAcceptedAtMs = System.currentTimeMillis()
        // Never silently drop a user's voice turn if a previous reply is still wrapping up.
        if (viewModel.uiState.value.isGenerating) {
            viewModel.stopGenerating()
        }
        assistant.stopSpeaking(notifyListener = false)
        viewModel.setSpeakingMessageId(null)
        val turnTag = "voice_turn_${UUID.randomUUID()}"
        liveVoiceTurn.activeTurnTag = turnTag
        viewModel.updateVoiceState(VoiceSessionState.Processing(cleaned))

        viewModel.sendVoiceTranscript(
            transcript = cleaned,
            onVoiceStreamDelta = { accumulated ->
                scope.launch(Dispatchers.Main.immediate) {
                    if (liveVoiceTurn.activeTurnTag != turnTag) return@launch
                    val latest = viewModel.uiState.value
                    if (!latest.isVoiceModeOpen) return@launch
                    val prefs = latest.preferences
                    // Live Voice Mode always speaks replies aloud, independent of text-chat auto-read.
                    val readySentences = liveVoiceTurn.streamer.push(accumulated)
                    if (readySentences.isNotEmpty()) {
                        if (!liveVoiceTurn.streamStarted) {
                            liveVoiceTurn.streamStarted = true
                            val langTag = if (containsArabicScript(accumulated)) {
                                "ar-SA"
                            } else {
                                prefs.resolvedVoiceLanguage().speechTag
                            }
                            viewModel.setPaperPlayback(null, -1)
                            viewModel.setSpeakingMessageId(turnTag)
                            assistant.beginStreamSpeech(
                                tagId = turnTag,
                                languageTag = langTag,
                                preset = prefs.voicePreset,
                                pace = prefs.voicePace
                            )
                        }
                        readySentences.forEach { sentence ->
                            assistant.enqueueStreamSentence(turnTag, sentence)
                        }
                    }
                    viewModel.updateVoiceState(VoiceSessionState.Speaking(accumulated))
                }
            },
            onReplyReady = { reply ->
                scope.launch(Dispatchers.Main.immediate) {
                    if (liveVoiceTurn.activeTurnTag != turnTag) return@launch
                    val latest = viewModel.uiState.value
                    val prefs = latest.preferences
                    if (latest.isVoiceModeOpen) {
                        val tailSentences = liveVoiceTurn.streamer.flush(reply.text)
                        if (!liveVoiceTurn.streamStarted) {
                            liveVoiceTurn.streamStarted = true
                            val langTag = if (reply.isArabicReply) {
                                "ar-SA"
                            } else {
                                prefs.resolvedVoiceLanguage().speechTag
                            }
                            viewModel.setPaperPlayback(null, -1)
                            viewModel.setSpeakingMessageId(turnTag)
                            assistant.beginStreamSpeech(
                                tagId = turnTag,
                                languageTag = langTag,
                                preset = prefs.voicePreset,
                                pace = prefs.voicePace
                            )
                        }
                        tailSentences.forEach { sentence ->
                            assistant.enqueueStreamSentence(turnTag, sentence)
                        }
                        viewModel.updateVoiceState(VoiceSessionState.Speaking(reply.text))
                        assistant.finalizeStreamSpeech(turnTag)
                    } else {
                        liveVoiceTurn.cancelAll()
                    }
                }
            },
            onVoiceTurnFailed = { reason ->
                scope.launch(Dispatchers.Main.immediate) {
                    if (liveVoiceTurn.activeTurnTag != turnTag) return@launch
                    liveVoiceTurn.cancelAll()
                    assistant.stopSpeaking(notifyListener = false)
                    viewModel.setSpeakingMessageId(null)
                    if (viewModel.uiState.value.isVoiceModeOpen) {
                        if (reason.isNotBlank()) {
                            viewModel.updateVoiceState(VoiceSessionState.Error(reason))
                        } else {
                            // Transient/empty drop (e.g. interrupted turn): stay in continuous conversation.
                            scheduleVoiceAutoResume(
                                assistant = assistant,
                                delayMs = VoiceLoopPolicy.DEFAULT_SILENCE_RESUME_DELAY_MS
                            )
                        }
                    }
                }
            }
        )
    }

    val speechAssistant = remember(appContext) {
        lateinit var assistantRef: SpeechAssistant
        assistantRef = SpeechAssistant(
            context = appContext,
            onPartialResult = { partial ->
                val state = viewModel.uiState.value
                if (state.isVoiceModeOpen) {
                    if (liveVoiceTurn.policy.shouldAcceptPartial(liveVoiceTurn.activeTurnTag != null, true)) {
                        liveVoiceTurn.resetRetries()
                        val prevAmp = (state.voiceState as? VoiceSessionState.Listening)?.amplitude ?: 0.25f
                        viewModel.updateVoiceState(VoiceSessionState.Listening(partial, prevAmp))
                    }
                } else if (state.isDictatingInline) {
                    viewModel.applyDictationText(partial, isFinal = false)
                }
            },
            onFinalResult = { finalText ->
                val state = viewModel.uiState.value
                if (state.isVoiceModeOpen) {
                    val accepted = liveVoiceTurn.policy.shouldAcceptFinal(
                        transcript = finalText,
                        activeTurnTag = liveVoiceTurn.activeTurnTag,
                        lastAcceptedTranscript = liveVoiceTurn.lastAcceptedTranscript,
                        lastAcceptedAtMs = liveVoiceTurn.lastAcceptedAtMs,
                        nowMs = System.currentTimeMillis()
                    )
                    if (!accepted) return@SpeechAssistant
                    liveVoiceTurn.resetRetries()
                    dispatchThroughSecurityGateway(
                        promptText = finalText,
                        onBlocked = {
                            if (viewModel.uiState.value.isVoiceModeOpen) {
                                scheduleVoiceAutoResume(
                                    assistant = assistantRef,
                                    delayMs = 500L
                                )
                            }
                        }
                    ) {
                        dispatchRealtimeVoiceTurn(finalText, assistantRef)
                    }
                } else {
                    viewModel.applyDictationText(finalText, isFinal = true)
                    if (state.preferences.autoSendDictation) {
                        // Check everything that will be sent, including text typed before dictating.
                        dispatchThroughSecurityGateway(viewModel.uiState.value.inputText) {
                            viewModel.sendCurrentMessage()
                        }
                    }
                }
            },
            onAmplitudeChanged = { amp ->
                val state = viewModel.uiState.value
                if (state.isVoiceModeOpen &&
                    liveVoiceTurn.activeTurnTag == null &&
                    state.voiceState is VoiceSessionState.Listening
                ) {
                    viewModel.updateVoiceState(state.voiceState.copy(amplitude = amp))
                }
            },
            onError = { errorCode ->
                val state = viewModel.uiState.value
                val message = when (errorCode) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> voiceNoMatchText
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> voicePermissionNeededText
                    else -> voiceUnavailableText
                }
                if (state.isVoiceModeOpen) {
                    if (liveVoiceTurn.activeTurnTag != null) return@SpeechAssistant
                    when (errorCode) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            liveVoiceTurn.cancelAll()
                            viewModel.updateVoiceState(VoiceSessionState.Error(message))
                        }
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            // Keep hands-free conversations open across quiet pauses.
                            scheduleVoiceAutoResume(
                                assistant = assistantRef,
                                delayMs = VoiceLoopPolicy.DEFAULT_SILENCE_RESUME_DELAY_MS,
                                isSilenceRetry = true
                            )
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_CLIENT,
                        SpeechRecognizer.ERROR_AUDIO -> {
                            // Silently recycle a fresh recognizer with backoff on transient Android speech errors.
                            scheduleVoiceAutoResume(
                                assistant = assistantRef,
                                delayMs = 400L,
                                isErrorRetry = true,
                                errorFallbackMessage = message
                            )
                        }
                        else -> {
                            liveVoiceTurn.cancelAll()
                            viewModel.updateVoiceState(VoiceSessionState.Error(message))
                        }
                    }
                } else if (state.isDictatingInline) {
                    viewModel.setInlineDictating(false)
                    viewModel.showStatusBanner(message)
                }
            },
            onListeningStopped = {
                val state = viewModel.uiState.value
                if (state.isDictatingInline) {
                    viewModel.setInlineDictating(false)
                }
                if (state.isVoiceModeOpen && !state.isSettingsSheetOpen && liveVoiceTurn.activeTurnTag == null) {
                    when (state.voiceState) {
                        is VoiceSessionState.Listening -> {
                            // Empty final result: keep listening smoothly instead of dropping dead.
                            scheduleVoiceAutoResume(
                                assistant = assistantRef,
                                delayMs = VoiceLoopPolicy.DEFAULT_SILENCE_RESUME_DELAY_MS,
                                isSilenceRetry = true
                            )
                        }
                        is VoiceSessionState.Processing -> {
                            if (!state.isGenerating) {
                                scheduleVoiceAutoResume(
                                    assistant = assistantRef,
                                    delayMs = VoiceLoopPolicy.DEFAULT_SILENCE_RESUME_DELAY_MS
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            },
            onTtsFinished = { finishedId ->
                val state = viewModel.uiState.value
                val prefs = state.preferences
                if (finishedId != null && finishedId.startsWith(PAPER_UTTERANCE_PREFIX)) {
                    val payload = finishedId.removePrefix(PAPER_UTTERANCE_PREFIX)
                    val lastColon = payload.lastIndexOf(':')
                    if (lastColon > 0) {
                        val msgId = payload.substring(0, lastColon)
                        val doneIdx = payload.substring(lastColon + 1).toIntOrNull() ?: -1
                        if (state.playingPaperMessageId == msgId && state.playingParagraphIndex == doneIdx) {
                            val paper = state.activeMessages
                                .firstOrNull { it.id == msgId }
                                ?.storyPaper
                            if (paper != null) {
                                var nextIdx = doneIdx + 1
                                while (nextIdx < paper.paragraphs.size && paper.paragraphs[nextIdx].text.isBlank()) {
                                    nextIdx++
                                }
                                if (nextIdx < paper.paragraphs.size) {
                                    val nextText = paper.paragraphs[nextIdx].text
                                    val isAr = paper.isArabic || containsArabicScript(nextText)
                                    viewModel.setPaperPlayback(msgId, nextIdx)
                                    assistantRef.speak(
                                        text = nextText,
                                        tagId = "$PAPER_UTTERANCE_PREFIX$msgId:$nextIdx",
                                        languageTag = if (isAr) "ar-SA" else prefs.resolvedVoiceLanguage().speechTag,
                                        preset = prefs.voicePreset,
                                        pace = prefs.voicePace,
                                        systemVoiceName = ""
                                    )
                                    return@SpeechAssistant
                                }
                            }
                            viewModel.setPaperPlayback(null, -1)
                        }
                    }
                    return@SpeechAssistant
                }

                if (finishedId == null && state.playingPaperMessageId != null) {
                    viewModel.setPaperPlayback(null, -1)
                }
                if (state.speakingMessageId == finishedId || finishedId == null) {
                    viewModel.setSpeakingMessageId(null)
                }
                val canListen = assistantRef.hasRecordAudioPermission() && assistantRef.isRecognitionAvailable()
                val shouldResume = liveVoiceTurn.policy.shouldAutoResumeAfterTts(
                    finishedId = finishedId,
                    activeTurnTag = liveVoiceTurn.activeTurnTag,
                    isVoiceModeOpen = state.isVoiceModeOpen,
                    isSpeakingState = state.voiceState is VoiceSessionState.Speaking,
                    canListen = canListen
                )
                val isCompletedVoiceTurn = finishedId != null && finishedId == liveVoiceTurn.activeTurnTag
                if (isCompletedVoiceTurn || (finishedId == null && state.voiceState is VoiceSessionState.Speaking)) {
                    liveVoiceTurn.activeTurnTag = null
                    liveVoiceTurn.streamStarted = false
                    liveVoiceTurn.streamer.reset()
                }
                if (shouldResume) {
                    // Hands-free continuous conversation: brief echo-guard pause, wait for any
                    // trailing reply cleanup, then reopen a fresh recognizer automatically.
                    scheduleVoiceAutoResume(
                        assistant = assistantRef,
                        delayMs = VoiceLoopPolicy.DEFAULT_POST_TTS_RESUME_DELAY_MS
                    )
                } else if (state.isVoiceModeOpen && state.voiceState is VoiceSessionState.Speaking && !canListen) {
                    viewModel.updateVoiceState(VoiceSessionState.Idle)
                }
            },
            onVoicesLoaded = viewModel::setAvailableSystemVoices
        )
        assistantRef
    }

    val isRecognitionAvailable = remember(speechAssistant) {
        speechAssistant.isRecognitionAvailable()
    }

    DisposableEffect(speechAssistant) {
        onDispose {
            liveVoiceTurn.cancelAll()
            speechAssistant.release()
        }
    }

    LaunchedEffect(uiState.statusBannerMessage) {
        val msg = uiState.statusBannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.showStatusBanner(null)
    }

    LaunchedEffect(uiState.activeMessages.size, uiState.isGenerating, uiState.streamingMessageId) {
        val showTyping = uiState.isGenerating && uiState.streamingMessageId == null
        val total = uiState.activeMessages.size + if (showTyping) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    val streamingTailLength = uiState.activeMessages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(uiState.streamingMessageId, streamingTailLength) {
        if (uiState.streamingMessageId != null && uiState.activeMessages.isNotEmpty()) {
            val lastIdx = uiState.activeMessages.lastIndex
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: lastIdx
            if (lastVisible >= lastIdx - 1) {
                listState.scrollToItem(lastIdx, scrollOffset = 100_000)
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        val action = pendingAudioAction
        pendingAudioAction = PendingAudioAction.NONE
        if (granted) {
            if (!isRecognitionAvailable) {
                viewModel.showStatusBanner(voiceUnavailableText)
                return@rememberLauncherForActivityResult
            }
            val prefsSnapshot = viewModel.uiState.value.preferences
            when (action) {
                PendingAudioAction.INLINE_DICTATION -> {
                    viewModel.setInlineDictating(true)
                    speechAssistant.startListening(prefsSnapshot.resolvedDictationLanguage().speechTag)
                }
                PendingAudioAction.VOICE_OVERLAY -> {
                    viewModel.updateVoiceState(VoiceSessionState.Listening())
                    speechAssistant.startListening(prefsSnapshot.resolvedVoiceLanguage().speechTag)
                }
                PendingAudioAction.NONE -> Unit
            }
        } else if (action == PendingAudioAction.INLINE_DICTATION) {
            viewModel.showStatusBanner(voicePermissionNeededText)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onOsLocationPermissionResult(granted)
    }

    LaunchedEffect(uiState.osLocationPermissionRequestId) {
        if (uiState.osLocationPermissionRequestId > 0L) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val notificationPrefs by viewModel.notificationPrefs.collectAsStateWithLifecycle()
    val aiMemoryState by viewModel.aiMemoryState.collectAsStateWithLifecycle()
    val notificationAutomations by viewModel.notificationAutomations.collectAsStateWithLifecycle()
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission state is queried fresh from AppNotificationManager */ }
    LaunchedEffect(uiState.osNotificationPermissionRequestId) {
        if (uiState.osNotificationPermissionRequestId > 0L &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun describeAttachedFile(u: Uri): AttachedUserFile {
                var displayName = u.lastPathSegment?.substringAfterLast('/') ?: "file"
                var sizeBytes = -1L
                runCatching {
                    appContext.contentResolver.query(
                        u,
                        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) {
                                cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let {
                                    displayName = it
                                }
                            }
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                sizeBytes = cursor.getLong(sizeIdx)
                            }
                        }
                    }
                }
                val mimeType = runCatching {
                    appContext.contentResolver.getType(u)
                }.getOrNull() ?: "application/octet-stream"
                val rawExt = displayName.substringAfterLast('.', missingDelimiterValue = "")
                    .trim()
                    .uppercase(Locale.US)
                val extLabel = when {
                    rawExt.isNotEmpty() && rawExt.length <= 5 -> rawExt
                    mimeType.contains("zip", ignoreCase = true) -> "ZIP"
                    mimeType.contains("pdf", ignoreCase = true) -> "PDF"
                    mimeType.contains("json", ignoreCase = true) -> "JSON"
                    mimeType.startsWith("text/", ignoreCase = true) -> "TXT"
                    else -> "FILE"
                }
                return AttachedUserFile(
                    uri = u.toString(),
                    displayName = displayName,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes,
                    extensionLabel = extLabel
                )
    }

    // Zero-permission Android Photo Picker for images AND videos (Play Policy compliant).
    // Images go through the image pipeline; videos are attached as files and sent to Gemini as inline data.
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val (videoUris, imageUris) = uris.partition { u ->
                runCatching { appContext.contentResolver.getType(u) }
                    .getOrNull()
                    ?.startsWith("video/", ignoreCase = true) == true
            }
            if (imageUris.isNotEmpty()) {
                viewModel.onImagesSelected(imageUris.map { it.toString() })
            }
            if (videoUris.isNotEmpty()) {
                val videos = videoUris.map { describeAttachedFile(it) }
                val (accepted, tooBig) = videos.partition {
                    it.sizeBytes < 0 || it.sizeBytes <= InputLimits.MAX_VIDEO_TOTAL_BYTES
                }
                if (accepted.isNotEmpty()) viewModel.onFilesSelected(accepted)
                if (tooBig.isNotEmpty()) {
                    viewModel.showStatusBanner(
                        if (viewModel.uiState.value.preferences.language == AppLanguage.ARABIC) {
                            "الفيديو كبير جداً (الحد الأقصى 14 ميغابايت). اختر مقطعاً أقصر."
                        } else {
                            "That video is too large (max 14 MB). Pick a shorter clip."
                        }
                    )
                }
            }
        }
    }

    // Zero-permission Android SAF multi-file picker (ZIP, PDF, TXT, Markdown, code, docs)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onFilesSelected(uris.map { describeAttachedFile(it) })
        }
    }

    // Google Drive & Colab MCP OAuth consent flow (Play Services AuthorizationClient)
    val workspaceConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onWorkspaceAuthorizationResult(result.data, result.resultCode)
    }

    LaunchedEffect(uiState.pendingConsentId, uiState.pendingConsentIntentSender) {
        val consentId = uiState.pendingConsentId
        val sender = uiState.pendingConsentIntentSender
        if (consentId != null && sender != null) {
            viewModel.consumeConsentPrompt(consentId)
            runCatching {
                workspaceConsentLauncher.launch(IntentSenderRequest.Builder(sender).build())
            }.onFailure {
                viewModel.showStatusBanner(
                    if (isArabicUi) "تعذر فتح شاشة موافقة Google Workspace"
                    else "Could not open Google Workspace authorization prompt"
                )
            }
        }
    }

    // Zero-permission Android SAF CreateDocument for downloading .zip, source code, docs, .md, .json, and .png
    val safExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val task = pendingSafExport
        pendingSafExport = null
        if (uri == null || task == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                when (task) {
                    is PendingSafExport.Attachment ->
                        FileExportHelper.writeAttachmentToUri(appContext, uri, task.file)
                    is PendingSafExport.ImagePng ->
                        FileExportHelper.writeGeneratedImagePng(appContext, uri, task.preview)
                    is PendingSafExport.TextFile -> runCatching {
                        appContext.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(task.content.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } ?: error("Unable to write file")
                    }
                }
            }
            val ar = viewModel.uiState.value.preferences.language == AppLanguage.ARABIC
            val banner = if (result.isSuccess) {
                if (ar) "تم حفظ الملف: ${task.suggestedFileName}" else "Saved ${task.suggestedFileName}"
            } else {
                if (ar) "تعذر حفظ الملف" else "Could not save file"
            }
            snackbarHostState.showSnackbar(banner)
        }
    }

    fun launchSafExport(export: PendingSafExport) {
        pendingSafExport = export
        runCatching {
            safExportLauncher.launch(export.suggestedFileName)
        }.onFailure {
            pendingSafExport = null
            val ar = viewModel.uiState.value.preferences.language == AppLanguage.ARABIC
            scope.launch {
                snackbarHostState.showSnackbar(
                    if (ar) "تعذر فتح منتقي الحفظ" else "Could not open save picker"
                )
            }
        }
    }

    fun openExternalUrl(url: String) {
        val clean = url.trim()
        if (clean.isEmpty()) return
        val ar = viewModel.uiState.value.preferences.language == AppLanguage.ARABIC
        val lower = clean.lowercase(java.util.Locale.ROOT)
        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            val upgraded = if (lower.startsWith("http://")) "https://" + clean.substring(7) else clean
            val check = com.example.data.AiBrowserSecurityGuard.validateNavigationUrl(upgraded)
            if (check is com.example.data.UrlGuardDecision.Block) {
                scope.launch {
                    snackbarHostState.showSnackbar(check.reason)
                }
                return
            }
        }
        if (lower.startsWith("javascript:") || lower.startsWith("data:") ||
            lower.startsWith("file:") || lower.startsWith("content:") || lower.startsWith("intent:")
        ) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    if (ar) "تم حظر رابط غير آمن" else "Blocked unsafe link"
                )
            }
            return
        }
        val targetUri = if (lower.startsWith("http://")) {
            Uri.parse("https://" + clean.substring(7))
        } else {
            Uri.parse(clean)
        }
        val action = if (lower.startsWith("tel:")) {
            Intent.ACTION_DIAL
        } else {
            Intent.ACTION_VIEW
        }
        val intent = Intent(action, targetUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            scope.launch {
                snackbarHostState.showSnackbar(
                    if (ar) "لا يوجد متصفح لفتح الرابط" else "No app available to open link"
                )
            }
        }
    }

    BackHandler(enabled = uiState.isConnectorsPopoverOpen) {
        viewModel.dismissConnectorsPopover()
    }

    BackHandler(enabled = isDrawerOpen) {
        isDrawerOpen = false
    }

    fun copyToClipboard(text: String, feedback: String = copiedText) {
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Dune", text))
        scope.launch {
            snackbarHostState.showSnackbar(feedback)
        }
    }

    fun sharePlainText(text: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, null).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    fun shareParentalDigest(email: String, body: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            if (email.isNotBlank()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(email.trim()))
            }
            putExtra(
                Intent.EXTRA_SUBJECT,
                if (isArabicUi) "ملخص متابعة محادثات Dune" else "Dune Kids Conversation Summary"
            )
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val chooser = Intent.createChooser(sendIntent, null).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    fun buildSellerListingJson(listing: SellerListingData): String {
        val obj = JSONObject().apply {
            put("productName", listing.productName)
            put("description", listing.description)
            put("platform", listing.platform)
            put("storeName", listing.storeName)
            put("storeUrl", listing.storeUrl)
            put("supplierName", listing.supplierName)
            put("supplierUrl", listing.supplierUrl)
            put("supplierCostUsd", listing.supplierCostUsd)
            put("retailPriceUsd", listing.retailPriceUsd)
            put("estimatedProfitUsd", listing.profitUsd)
            put("marginPercent", listing.marginPercent)
            put("status", if (listing.isPublished) "ready_to_publish" else "draft")
            put("tags", JSONArray(listing.tags))
        }
        return obj.toString(2)
    }

    fun stopPaperPlayback() {
        speechAssistant.stopSpeaking()
        viewModel.setPaperPlayback(null, -1)
    }

    fun startPaperPlayback(messageId: String, startIndex: Int) {
        val state = viewModel.uiState.value
        val paper = state.activeMessages
            .firstOrNull { it.id == messageId }
            ?.storyPaper ?: return
        if (paper.paragraphs.isEmpty()) return

        var targetIdx = startIndex.coerceIn(0, paper.paragraphs.lastIndex)
        while (targetIdx < paper.paragraphs.size && paper.paragraphs[targetIdx].text.isBlank()) {
            targetIdx++
        }
        if (targetIdx >= paper.paragraphs.size) {
            stopPaperPlayback()
            return
        }
        val paragraphText = paper.paragraphs[targetIdx].text
        val isAr = paper.isArabic || containsArabicScript(paragraphText)
        val prefs = state.preferences
        viewModel.setSpeakingMessageId(null)
        viewModel.setPaperPlayback(messageId, targetIdx)
        speechAssistant.speak(
            text = paragraphText,
            tagId = "$PAPER_UTTERANCE_PREFIX$messageId:$targetIdx",
            languageTag = if (isAr) "ar-SA" else prefs.resolvedVoiceLanguage().speechTag,
            preset = prefs.voicePreset,
            pace = prefs.voicePace,
            systemVoiceName = ""
        )
    }

    fun togglePlayPaper(message: ChatMessage) {
        val state = viewModel.uiState.value
        if (state.playingPaperMessageId == message.id) {
            stopPaperPlayback()
        } else {
            startPaperPlayback(message.id, 0)
        }
    }

    fun toggleSpeakMessage(message: ChatMessage) {
        val prefs = viewModel.uiState.value.preferences
        if (uiState.speakingMessageId == message.id) {
            speechAssistant.stopSpeaking()
            viewModel.setSpeakingMessageId(null)
        } else {
            viewModel.setPaperPlayback(null, -1)
            viewModel.setSpeakingMessageId(message.id)
            speechAssistant.speak(
                text = message.text,
                tagId = message.id,
                languageTag = if (message.isArabicReply) "ar-SA" else prefs.resolvedVoiceLanguage().speechTag,
                preset = prefs.voicePreset,
                pace = prefs.voicePace,
                systemVoiceName = ""
            )
        }
    }

    fun handleInlineMicTap() {
        if (uiState.isDictatingInline) {
            speechAssistant.stopListening()
            return
        }
        if (!isRecognitionAvailable) {
            viewModel.showStatusBanner(voiceUnavailableText)
            return
        }
        if (speechAssistant.hasRecordAudioPermission()) {
            hasMicPermission = true
            viewModel.setInlineDictating(true)
            speechAssistant.startListening(viewModel.uiState.value.preferences.resolvedDictationLanguage().speechTag)
        } else {
            hasMicPermission = false
            pendingAudioAction = PendingAudioAction.INLINE_DICTATION
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun submitVoiceOverlayPrompt(promptText: String) {
        val cleaned = promptText.trim()
        if (cleaned.isEmpty()) return
        speechAssistant.cancelListening()
        dispatchRealtimeVoiceTurn(cleaned, speechAssistant)
    }

    fun handleOpenVoiceMode() {
        focusManager.clearFocus()
        if (uiState.isDictatingInline) {
            speechAssistant.cancelListening()
            viewModel.setInlineDictating(false)
        }
        stopPaperPlayback()
        isDrawerOpen = false
        viewModel.dismissSettingsSheet()
        viewModel.openVoiceMode()
        liveVoiceTurn.cancelAll()
        liveVoiceTurn.resetRetries()
        val micGrantedNow = speechAssistant.hasRecordAudioPermission()
        hasMicPermission = micGrantedNow
        if (micGrantedNow && isRecognitionAvailable) {
            viewModel.updateVoiceState(VoiceSessionState.Listening())
            speechAssistant.startListening(viewModel.uiState.value.preferences.resolvedVoiceLanguage().speechTag)
        }
    }

    val wishlistIds = remember(uiState.wishlist) {
        uiState.wishlist.map { it.offerId }.toSet()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Scaffold(
            containerColor = colors.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(bottom = 96.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = colors.inputBg,
                        contentColor = colors.headingInk,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            }
        ) { innerPadding ->
            val density = LocalDensity.current
            var topOverlayHeightPx by remember { mutableIntStateOf(0) }
            var bottomOverlayHeightPx by remember { mutableIntStateOf(0) }
            val topOverlayHeightDp = if (topOverlayHeightPx > 0) {
                with(density) { topOverlayHeightPx.toDp() }
            } else {
                92.dp
            }
            val bottomOverlayHeightDp = if (bottomOverlayHeightPx > 0) {
                with(density) { bottomOverlayHeightPx.toDp() }
            } else {
                96.dp
            }

            val hasContentBehindTop by remember(uiState.hasMessages) {
                derivedStateOf { uiState.hasMessages && listState.canScrollBackward }
            }
            val hasContentBehindBottom by remember(uiState.hasMessages) {
                derivedStateOf { uiState.hasMessages && listState.canScrollForward }
            }
            val topSmokeStrength by animateFloatAsState(
                targetValue = if (hasContentBehindTop) 1f else 0f,
                animationSpec = tween(220),
                label = "top_smoke_strength"
            )
            val bottomSmokeStrength by animateFloatAsState(
                targetValue = if (hasContentBehindBottom) 1f else if (uiState.hasMessages) 0.45f else 0f,
                animationSpec = tween(220),
                label = "bottom_smoke_strength"
            )

            // Full-bleed layered canvas so conversation text scrolls right under the translucent smoky top nav & textbox
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .padding(innerPadding)
                    .imePadding()
            ) {
                // CONVERSATION / EMPTY HERO — full height edge-to-edge behind floating overlays
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            focusManager.clearFocus()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = uiState.hasMessages,
                        transitionSpec = {
                            fadeIn(tween(240)).togetherWith(fadeOut(tween(180)))
                        },
                        label = "hero_or_chat"
                    ) { showingMessages ->
                        if (!showingMessages) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = topOverlayHeightDp, bottom = bottomOverlayHeightDp),
                                contentAlignment = Alignment.Center
                            ) {
                                DuneEmptyHero(
                                    isGhostMode = uiState.isGhostMode,
                                    verseSeed = uiState.verseSeed,
                                    onCycleVerse = {
                                        focusManager.clearFocus()
                                        viewModel.nextHeroVerse()
                                    }
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth()
                                        .widthIn(max = 640.dp),
                                    contentPadding = PaddingValues(
                                        start = 20.dp,
                                        end = 20.dp,
                                        top = topOverlayHeightDp + 10.dp,
                                        bottom = bottomOverlayHeightDp + 14.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(18.dp)
                                ) {
                                    items(
                                        items = uiState.activeMessages,
                                        key = { it.id }
                                    ) { message ->
                                        DuneMessageItem(
                                            message = message,
                                            isStreaming = uiState.streamingMessageId == message.id,
                                            isSpeaking = uiState.speakingMessageId == message.id,
                                            isPlayingPaper = uiState.playingPaperMessageId == message.id,
                                            playingParagraphIndex = if (uiState.playingPaperMessageId == message.id) {
                                                uiState.playingParagraphIndex
                                            } else {
                                                -1
                                            },
                                            isRefreshingMarket = uiState.isRefreshingMarketMessageId == message.id,
                                            wishlistIds = wishlistIds,
                                            onCopyClick = { copyToClipboard(it) },
                                            onCopyCode = { copyToClipboard(it) },
                                            onShareText = ::sharePlainText,
                                            onShareConversation = {
                                                val activeId = uiState.activeSessionId
                                                if (!uiState.isGhostMode && activeId != null) {
                                                    focusManager.clearFocus()
                                                    viewModel.dismissConnectorsPopover()
                                                    viewModel.openTransferSheet(activeId)
                                                } else {
                                                    sharePlainText(message.text)
                                                }
                                            },
                                            onSpeakToggle = ::toggleSpeakMessage,
                                            onFeedbackClick = viewModel::setMessageFeedback,
                                            onImageClick = viewModel::openImagePreview,
                                            onOpenPaper = {
                                                focusManager.clearFocus()
                                                viewModel.openPaperReader(it)
                                            },
                                            onTogglePlayPaper = ::togglePlayPaper,
                                            onPromoteToPaper = {
                                                focusManager.clearFocus()
                                                viewModel.promoteMessageToPaper(it)
                                            },
                                            onRefreshMarket = viewModel::refreshMarketChart,
                                            onSelectDevFile = viewModel::selectDevFile,
                                            onOpenDevIde = {
                                                focusManager.clearFocus()
                                                viewModel.openDevIde(it)
                                            },
                                            onSyncProjectToDrive = viewModel::syncDevProjectToDrive,
                                            onDownloadFile = { file ->
                                                launchSafExport(PendingSafExport.Attachment(file))
                                            },
                                            onOpenGeneratedImage = { preview ->
                                                focusManager.clearFocus()
                                                viewModel.openGeneratedImagePreview(preview)
                                            },
                                            onSaveGeneratedImage = { preview ->
                                                launchSafExport(PendingSafExport.ImagePng(preview))
                                            },
                                            onToggleWishlist = { offer, size ->
                                                val wasSaved = offer.id in wishlistIds
                                                viewModel.toggleWishlist(offer, size)
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        if (wasSaved) {
                                                            if (isArabicUi) "تمت الإزالة من القائمة" else "Removed from list"
                                                        } else {
                                                            if (isArabicUi) "تمت الإضافة لقائمة التسوق" else "Added to shopping list"
                                                        }
                                                    )
                                                }
                                            },
                                            onBuyNowOffer = { offer ->
                                                val formattedPrice = String.format(Locale.US, "$%.2f", offer.priceUsd)
                                                val purchaseRequest = AiToolActionRequest(
                                                    requestId = "buy_${offer.id}",
                                                    operationType = SensitiveOperationType.PURCHASE,
                                                    title = offer.title,
                                                    destination = offer.retailer.ifBlank { offer.externalUrl },
                                                    affectedResources = "${offer.title} ($formattedPrice)",
                                                    consequences = if (isArabicUi) {
                                                        SensitiveOperationType.PURCHASE.defaultConsequenceAr
                                                    } else {
                                                        SensitiveOperationType.PURCHASE.defaultConsequenceEn
                                                    },
                                                    rawPayload = "${offer.title}|$formattedPrice|${offer.externalUrl}",
                                                    requestedByModel = true,
                                                    isOffline = securityState.isOffline
                                                )
                                                when (val decision = securityViewModel.evaluateToolAction(purchaseRequest)) {
                                                    is PolicyEvaluationResult.Allow -> openExternalUrl(offer.externalUrl)
                                                    is PolicyEvaluationResult.Deny -> {
                                                        scope.launch {
                                                            snackbarHostState.showSnackbar(
                                                                if (isArabicUi) decision.reasonAr else decision.reasonEn
                                                            )
                                                        }
                                                    }
                                                    is PolicyEvaluationResult.RequireParentApproval -> {
                                                        if (securityState.isOffline || securityState.family == null) {
                                                            scope.launch {
                                                                snackbarHostState.showSnackbar(
                                                                    if (isArabicUi) {
                                                                        "عملية الشراء محظورة دون موافقة ولي الأمر المباشرة."
                                                                    } else {
                                                                        "Purchase blocked without live parent approval."
                                                                    }
                                                                )
                                                            }
                                                        } else {
                                                            securityViewModel.submitSensitiveActionForApproval(purchaseRequest) { res ->
                                                                scope.launch {
                                                                    snackbarHostState.showSnackbar(
                                                                        if (res.isSuccess) {
                                                                            if (isArabicUi) {
                                                                                "تم إرسال طلب موافقة الشراء إلى جهاز ولي الأمر الموثوق."
                                                                            } else {
                                                                                "Purchase approval request sent to the trusted parent device."
                                                                            }
                                                                        } else {
                                                                            if (isArabicUi) {
                                                                                "تعذر إرسال طلب الشراء؛ تم إيقاف العملية."
                                                                            } else {
                                                                                "Failed to send approval request; checkout stayed paused."
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            onOpenExternalUrl = ::openExternalUrl,
                                            onUpdateSellerListing = viewModel::updateSellerListing,
                                            onConnectStore = { name, platform, url ->
                                                viewModel.updateConnectedStore(name, platform, url)
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        if (isArabicUi) "تم حفظ إعدادات المتجر: $name" else "Store saved: $name ($platform)"
                                                    )
                                                }
                                            },
                                            onExportSellerJson = { listing ->
                                                val slug = listing.productName.lowercase(Locale.US)
                                                    .replace(Regex("[^a-z0-9]+"), "_")
                                                    .trim('_')
                                                    .ifBlank { "product_listing" }
                                                    .take(28)
                                                launchSafExport(
                                                    PendingSafExport.TextFile(
                                                        suggestedFileName = "$slug.json",
                                                        content = buildSellerListingJson(listing)
                                                    )
                                                )
                                            },
                                            onExploreKnowledgeQuery = { q ->
                                                viewModel.sendStarterPrompt(q)
                                            },
                                            onDraftEmailReply = { email ->
                                                val prompt = buildString {
                                                    append("Draft a concise, professional reply to the email from ${email.from} with subject \"${email.subject}\".")
                                                    if (isArabicUi) append(" Reply in Arabic.")
                                                }
                                                viewModel.sendStarterPrompt(prompt)
                                            },
                                            onEditUserMessage = { userMsg ->
                                                if (!uiState.isGenerating) {
                                                    editingUserMessage = userMsg
                                                }
                                            }
                                        )
                                        if (message.role == ChatRole.ASSISTANT &&
                                            message.isFailed &&
                                            message.id == uiState.activeMessages.lastOrNull()?.id
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    val targetIdx = uiState.activeMessages.indexOfFirst { it.id == message.id }
                                                    val prompt = if (targetIdx > 0) {
                                                        uiState.activeMessages.subList(0, targetIdx)
                                                            .lastOrNull { it.role == ChatRole.USER }?.text.orEmpty()
                                                    } else {
                                                        uiState.activeMessages.lastOrNull { it.role == ChatRole.USER }?.text.orEmpty()
                                                    }
                                                    dispatchThroughSecurityGateway(prompt) {
                                                        viewModel.retryMessage(message.id)
                                                    }
                                                },
                                                enabled = !uiState.isGenerating,
                                                modifier = Modifier.testTag("message_retry")
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.retry_label),
                                                    color = colors.headingInk
                                                )
                                            }
                                        }
                                    }
                                    if (uiState.isGenerating && uiState.streamingMessageId == null) {
                                        item(key = "generation_wait_hint") {
                                            GenerationWaitHint(isArabic = isArabicUi)
                                        }
                                    }
                                    if (uiState.isGenerating && uiState.browserActivity != null) {
                                        item(key = "browser_activity_indicator") {
                                            com.example.browser.ui.BrowserActivityIndicator(
                                                activity = uiState.browserActivity!!,
                                                isArabic = isArabicUi,
                                                onCancel = viewModel::stopGenerating
                                            )
                                        }
                                    } else if (uiState.isGenerating && uiState.liveProgress != null && uiState.streamingMessageId == null) {
                                        item(key = "live_thinking_progress") {
                                            com.example.ui.components.LiveThinkingProgressCard(
                                                progress = uiState.liveProgress!!,
                                                isArabic = isArabicUi
                                            )
                                        }
                                    } else if (uiState.isGenerating && uiState.streamingMessageId == null) {
                                        item(key = "typing_indicator") {
                                            AssistantTypingRow()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // TOP TRANSLUCENT SMOKE VEIL — lets scrolled messages softly peek through
                if (topSmokeStrength > 0.005f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(topOverlayHeightDp + 44.dp)
                            .background(
                                Brush.verticalGradient(
                                    0.00f to colors.background.copy(alpha = 0.98f * topSmokeStrength),
                                    0.42f to colors.background.copy(alpha = 0.92f * topSmokeStrength),
                                    0.70f to colors.background.copy(alpha = 0.62f * topSmokeStrength),
                                    0.88f to colors.background.copy(alpha = 0.24f * topSmokeStrength),
                                    1.00f to Color.Transparent
                                )
                            )
                    )
                }

                // FLOATING TOP BAR — transparent over the progressive smoke veil
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .onSizeChanged { topOverlayHeightPx = it.height }
                        .statusBarsPadding()
                ) {
                    DuneTopBar(
                        isGhostMode = uiState.isGhostMode,
                        hasContentBehind = hasContentBehindTop,
                        activeConnectors = uiState.activeConnectors,
                        activeConnectorIds = uiState.activeConnectorIds,
                        isGoogleWorkspaceAuthorized = uiState.isGoogleWorkspaceAuthorized,
                        isConnectorsPopoverOpen = uiState.isConnectorsPopoverOpen,
                        onGhostClick = {
                            speechAssistant.stopSpeaking()
                            viewModel.toggleGhostMode()
                        },
                        onNewChatClick = {
                            focusManager.clearFocus()
                            speechAssistant.stopSpeaking()
                            viewModel.startNewChat(ghost = false)
                        },
                        onConnectorsPillClick = {
                            focusManager.clearFocus()
                            if (uiState.isConnectorsPopoverOpen) {
                                viewModel.dismissConnectorsPopover()
                            } else {
                                viewModel.openConnectorsPopover()
                            }
                        },
                        onToggleConnector = viewModel::toggleConnector,
                        onToggleAllConnectors = viewModel::toggleAllConnectors,
                        onConnectGoogleWorkspace = viewModel::connectGoogleWorkspace,
                        onManageConnectors = {
                            focusManager.clearFocus()
                            viewModel.openConnectorsHub(null)
                        },
                        onDismissConnectorsPopover = viewModel::dismissConnectorsPopover,
                        onMenuClick = {
                            focusManager.clearFocus()
                            viewModel.dismissConnectorsPopover()
                            isDrawerOpen = true
                        }
                    )
                    AnimatedVisibility(
                        visible = showOfflineBanner,
                        enter = fadeIn(tween(180)) + expandVertically(),
                        exit = fadeOut(tween(220)) + shrinkVertically()
                    ) {
                        OfflineBanner(isArabic = isArabicUi)
                    }
                }

                // BOTTOM TRANSLUCENT SMOKE VEIL — feathers conversation gently behind the floating textbox
                if (bottomSmokeStrength > 0.005f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(bottomOverlayHeightDp + 52.dp)
                            .background(
                                Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    0.22f to colors.background.copy(alpha = 0.24f * bottomSmokeStrength),
                                    0.48f to colors.background.copy(alpha = 0.68f * bottomSmokeStrength),
                                    0.74f to colors.background.copy(alpha = 0.92f * bottomSmokeStrength),
                                    1.00f to colors.background.copy(alpha = 0.98f * bottomSmokeStrength)
                                )
                            )
                    )
                }

                // FLOATING BOTTOM COMPOSER — smoked translucent pill over live scrolling content
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { bottomOverlayHeightPx = it.height }
                        .navigationBarsPadding()
                        .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    DuneInputBar(
                        inputText = uiState.inputText,
                        pendingImageUris = uiState.allPendingImageUris,
                        pendingFiles = uiState.pendingFiles,
                        isThinkingEnabled = uiState.isThinkingEnabled,
                        isAgentModeEnabled = uiState.isAgentModeEnabled,
                        isCreateImageMode = uiState.isCreateImageMode,
                        replyMode = uiState.replyMode,
                        activeConnectorIds = uiState.activeConnectorIds,
                        isGoogleWorkspaceAuthorized = uiState.isGoogleWorkspaceAuthorized,
                        onConnectGoogleWorkspace = viewModel::connectGoogleWorkspace,
                        isDictating = uiState.isDictatingInline,
                        canSend = uiState.canSend,
                        isGenerating = uiState.isGenerating,
                        hasContentBehind = hasContentBehindBottom,
                        onInputChanged = viewModel::onInputChanged,
                        onReplyModeChanged = viewModel::setReplyMode,
                        onToggleAgentMode = viewModel::toggleAgentMode,
                        onToggleCreateImage = viewModel::toggleCreateImageMode,
                        onToggleConnector = viewModel::toggleConnector,
                        onToggleAllConnectors = viewModel::toggleAllConnectors,
                        onOpenVoiceMode = ::handleOpenVoiceMode,
                        onMicClick = ::handleInlineMicTap,
                        onCancelDictation = {
                            speechAssistant.cancelListening()
                            viewModel.setInlineDictating(false)
                        },
                        onPickPhotosAndVideos = {
                            focusManager.clearFocus()
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        onPickFiles = {
                            focusManager.clearFocus()
                            runCatching { filePickerLauncher.launch(arrayOf("*/*")) }
                                .onFailure {
                                    viewModel.showStatusBanner(
                                        if (isArabicUi) "تعذّر فتح منتقي الملفات" else "Couldn't open the file picker"
                                    )
                                }
                        },
                        onOpenAiTask = {
                            focusManager.clearFocus()
                            viewModel.openAiTaskSheet()
                        },
                        onManageConnectors = {
                            focusManager.clearFocus()
                            viewModel.openConnectorsPopover()
                        },
                        onToggleThinking = viewModel::toggleThinking,
                        onSendClick = {
                            if (uiState.isDictatingInline) {
                                speechAssistant.cancelListening()
                                viewModel.setInlineDictating(false)
                            }
                            dispatchThroughSecurityGateway(uiState.inputText) {
                                viewModel.sendCurrentMessage()
                            }
                        },
                        onStopGenerating = viewModel::stopGenerating,
                        onRemovePendingImage = viewModel::removePendingImage,
                        onRemovePendingFile = viewModel::removePendingFile
                    )
                }
            }
        }

        // FULL-SCREEN SLIDE-OVER SIDE MENU (slides in from the menu icon's edge)
        val slideDir = 1
        AnimatedVisibility(
            visible = isDrawerOpen,
            enter = slideInHorizontally(
                initialOffsetX = { it * slideDir },
                animationSpec = tween(250)
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                targetOffsetX = { it * slideDir },
                animationSpec = tween(210)
            ) + fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            DuneDrawerContent(
                sessions = uiState.sessions,
                activeSessionId = uiState.activeSessionId,
                isGhostMode = uiState.isGhostMode,
                searchQuery = uiState.drawerSearchQuery,
                onSearchQueryChanged = viewModel::onDrawerSearchQueryChanged,
                onCloseClick = { isDrawerOpen = false },
                onNewChatClick = {
                    speechAssistant.stopSpeaking()
                    viewModel.startNewChat(ghost = false)
                    isDrawerOpen = false
                },
                onSelectSession = { id ->
                    speechAssistant.stopSpeaking()
                    viewModel.selectSession(id)
                    isDrawerOpen = false
                },
                onDeleteSession = viewModel::deleteSession,
                onOpenSettingsClick = viewModel::openSettingsSheet,
                onOpenAccountClick = viewModel::openAccountSheet,
                onOpenArtifactsClick = viewModel::openArtifactsSheet,
                onTransferSession = { id ->
                    isDrawerOpen = false
                    viewModel.openTransferSheet(id)
                }
            )
        }

        // Full-screen Story / Book / Editable Paper Reader overlay
        val openPaperMsg = uiState.openPaperMessage
        val openStoryPaper = openPaperMsg?.storyPaper
        AnimatedVisibility(
            visible = openStoryPaper != null,
            enter = slideInVertically(tween(260)) { it / 10 } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(210)) { it / 10 } + fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            if (openPaperMsg != null && openStoryPaper != null) {
                StoryPaperFullScreenReader(
                    paper = openStoryPaper,
                    isPlaying = uiState.playingPaperMessageId == openPaperMsg.id,
                    playingParagraphIndex = if (uiState.playingPaperMessageId == openPaperMsg.id) {
                        uiState.playingParagraphIndex
                    } else {
                        -1
                    },
                    onPaperChanged = { updated ->
                        viewModel.updateStoryPaper(openPaperMsg.id, updated)
                    },
                    onPlayFromParagraph = { idx ->
                        startPaperPlayback(openPaperMsg.id, idx)
                    },
                    onPausePlayback = ::stopPaperPlayback,
                    onCopyText = { copyToClipboard(it) },
                    onShareText = ::sharePlainText,
                    onClose = {
                        viewModel.closePaperReader()
                    }
                )
            }
        }

        // Full-screen minimal code & file viewer overlay
        val openDevMsg = uiState.openDevMessage
        val openDevProject = openDevMsg?.devProject
        AnimatedVisibility(
            visible = openDevProject != null,
            enter = slideInVertically(tween(260)) { it / 10 } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(210)) { it / 10 } + fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            if (openDevMsg != null && openDevProject != null) {
                DevAgentFullScreenIde(
                    project = openDevProject,
                    isSyncingDrive = uiState.isSyncingDriveMessageId == openDevMsg.id,
                    isRunningColab = uiState.isRunningColabMessageId == openDevMsg.id,
                    colabAccelerator = uiState.colabAccelerator,
                    onToggleColabAccelerator = viewModel::toggleColabAccelerator,
                    onSyncToDrive = { viewModel.syncDevProjectToDrive(openDevMsg.id) },
                    isGitHubConnected = uiState.connectorsState.isGitHubConnected,
                    isPushingGitHub = uiState.connectorsState.isBusy,
                    onPushToGitHub = { viewModel.pushDevProjectToGitHub(openDevMsg.id) },
                    onOpenAgentBuilder = { agentViewModel.openForProject(openDevProject) },
                    onRunColabMcp = { file -> viewModel.runDevFileOnColabMcp(openDevMsg.id, file.path) },
                    onOpenExternalUrl = ::openExternalUrl,
                    onSelectFile = { path -> viewModel.selectDevFile(openDevMsg.id, path) },
                    onUpdateFile = { path, content ->
                        viewModel.updateDevFileContent(openDevMsg.id, path, content)
                    },
                    onCopyCode = { copyToClipboard(it) },
                    onShareCode = { fileName, content ->
                        sharePlainText("// $fileName\n\n$content")
                    },
                    onDownloadZip = {
                        val existingZip = openDevMsg.generatedFiles.firstOrNull { it.isZipArchive }
                        val entries = openDevProject.files.associate { it.path to it.content }
                        val zipFile = existingZip?.copy(zipEntries = entries) ?: GeneratedFileAttachment(
                            id = "${openDevProject.id}_zip",
                            fileName = "${openDevProject.projectName}.zip",
                            extension = "zip",
                            mimeType = "application/zip",
                            sizeLabel = "${(entries.values.sumOf { it.length } / 1024).coerceAtLeast(1)} KB",
                            badgeLabel = "ZIP",
                            isZipArchive = true,
                            zipEntries = entries
                        )
                        launchSafExport(PendingSafExport.Attachment(zipFile))
                    },
                    onDownloadFile = { devFile ->
                        val name = devFile.path.substringAfterLast('/')
                        launchSafExport(
                            PendingSafExport.TextFile(
                                suggestedFileName = name,
                                content = devFile.content
                            )
                        )
                    },
                    onClose = viewModel::closeDevIde
                )
            }
        }

        // Autonomous project-building agent overlay (plan, live tool steps, diffs, approvals, undo)
        AnimatedVisibility(
            visible = agentState.isVisible,
            enter = slideInVertically(tween(260)) { it / 10 } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(210)) { it / 10 } + fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            ProjectAgentOverlay(
                state = agentState,
                onClose = agentViewModel::close,
                onPromptChanged = agentViewModel::onPromptChanged,
                onStartBuild = agentViewModel::startBuild,
                onResumeBuild = agentViewModel::resumeBuild,
                onStopRun = agentViewModel::stopRun,
                onNewWorkspace = { agentViewModel.startNewWorkspace() },
                onUndo = agentViewModel::undoLatestSnapshot,
                onExportZip = {
                    val zip = agentViewModel.exportZip()
                    if (zip != null) {
                        launchSafExport(PendingSafExport.Attachment(zip))
                    } else {
                        scope.launch {
                            snackbarHostState.showSnackbar("No files to export yet.")
                        }
                    }
                },
                onResolveApproval = agentViewModel::resolveDeleteApproval,
                onSelectTab = agentViewModel::selectTab,
                onGitHubTargetChanged = agentViewModel::onGitHubTargetChanged,
                onReadFile = agentViewModel::readWorkspaceFile
            )
        }

        // Full-screen Settings page overlay (Themes, Voice, Fonts, Parental, Usage, Plans, Permissions, Ads, Legal)
        AnimatedVisibility(
            visible = uiState.isSettingsSheetOpen,
            enter = slideInHorizontally(
                initialOffsetX = { it * slideDir },
                animationSpec = tween(250)
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                targetOffsetX = { it * slideDir },
                animationSpec = tween(210)
            ) + fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            val digestText = remember(uiState.sessions, isArabicUi) {
                FileExportHelper.buildParentalDigestText(uiState.sessions, isArabicUi)
            }
            SettingsPage(
                preferences = uiState.preferences,
                isGhostMode = uiState.isGhostMode,
                availableSystemVoices = uiState.availableSystemVoices,
                parentalDigestText = digestText,
                onClose = viewModel::dismissSettingsSheet,
                onOpenVoiceMode = ::handleOpenVoiceMode,
                onThemeModeChanged = viewModel::setThemeMode,
                onLanguageChanged = viewModel::setLanguage,
                onVoiceLanguageAutoChanged = viewModel::setVoiceLanguageAuto,
                onVoiceLanguageChanged = viewModel::setVoiceLanguage,
                onVoicePaceChanged = viewModel::setVoicePace,
                onDictationLanguageAutoChanged = viewModel::setDictationLanguageAuto,
                onDictationLanguageChanged = viewModel::setDictationLanguage,
                onVoicePresetChanged = viewModel::setVoicePreset,
                onSystemVoiceChanged = viewModel::setSystemVoiceName,
                onTestVoice = { lang, preset, pace ->
                    val sample = when (lang) {
                        AppLanguage.ARABIC -> "مرحباً، هذا اختبار لصوت المحادثة في تطبيق دون."
                        AppLanguage.JAPANESE -> "こんにちは。Duneの音声テストです。"
                        AppLanguage.FRENCH -> "Bonjour, ceci est un test vocal de Dune."
                        AppLanguage.SPANISH -> "Hola, esta es una prueba de voz de Dune."
                        AppLanguage.GERMAN -> "Hallo, dies ist ein Sprachtest von Dune."
                        AppLanguage.TURKISH -> "Merhaba, bu Dune ses testidir."
                        AppLanguage.KOREAN -> "안녕하세요. Dune 음성 테스트입니다."
                        AppLanguage.CHINESE -> "你好，这是 Dune 的语音测试。"
                        AppLanguage.ENGLISH -> "Hello, this is your Dune voice conversation preview."
                    }
                    speechAssistant.testVoice(
                        languageTag = lang.speechTag,
                        preset = preset,
                        pace = pace,
                        systemVoiceName = "",
                        sampleText = sample
                    )
                },
                onDontShareVoiceChanged = viewModel::setDontShareVoiceConversations,
                onAutoReadChanged = viewModel::setAutoReadVoiceReplies,
                onAutoSendChanged = viewModel::setAutoSendDictation,
                onToggleGhostMode = {
                    speechAssistant.stopSpeaking()
                    viewModel.toggleGhostMode()
                },
                onEnglishFontChanged = viewModel::setEnglishFont,
                onArabicFontChanged = viewModel::setArabicFont,
                onFontScaleChanged = viewModel::setFontScale,
                onUpdateParental = viewModel::updateParental,
                onShareParentalDigest = ::shareParentalDigest,
                onSelectPlan = { plan -> viewModel.purchasePlan(context, plan) },
                onUpdateAds = viewModel::updateAds,
                notificationPrefs = notificationPrefs,
                notificationAutomations = notificationAutomations,
                onUpdateNotificationPrefs = viewModel::updateNotificationPreferences,
                onCheckStoreFeedNow = viewModel::checkStoreFeedNow,
                onUpsertAutomation = viewModel::upsertNotificationAutomation,
                onToggleAutomation = viewModel::toggleNotificationAutomation,
                onDeleteAutomation = viewModel::deleteNotificationAutomation,
                onRunAutomationNow = viewModel::runNotificationAutomationNow,
                openNotificationsInitially = uiState.openNotificationsSettingsRequestId > 0L,
                onConsumedInitialNotificationsPage = viewModel::consumeOpenNotificationsSettingsRequest,
                memoryState = aiMemoryState,
                onSetMemoryEnabled = viewModel::setAiMemoryEnabled,
                onUpsertMemory = viewModel::upsertAiMemory,
                onDeleteMemory = viewModel::deleteAiMemory,
                onClearAllMemories = viewModel::clearAllAiMemories,
                securityViewModel = securityViewModel,
                adminViewModel = adminViewModel
            )
        }

        // Full-screen Account page overlay (90-day name lock, email, wishlist, training data toggles, export/clear)
        AnimatedVisibility(
            visible = uiState.isAccountSheetOpen,
            enter = slideInHorizontally(
                initialOffsetX = { it * slideDir },
                animationSpec = tween(250)
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                targetOffsetX = { it * slideDir },
                animationSpec = tween(210)
            ) + fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            AccountPage(
                preferences = uiState.preferences,
                sessionCount = uiState.sessions.size,
                wishlist = uiState.wishlist,
                onClose = viewModel::dismissAccountSheet,
                onUpdateDisplayName = { newName ->
                    val ok = viewModel.updateDisplayNameWithCooldown(newName)
                    if (ok) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (isArabicUi) "تم تحديث الاسم (التغيير القادم بعد 90 يوماً)"
                                else "Display name updated (next change in 90 days)"
                            )
                        }
                    }
                    ok
                },
                onUpdateEmail = { newEmail ->
                    viewModel.updateEmail(newEmail)
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (isArabicUi) "تم تحديث البريد الإلكتروني" else "Email updated"
                        )
                    }
                },
                onUpdateTrainingData = viewModel::updateTrainingData,
                onSetAnalyticsConsent = viewModel::setAnalyticsConsent,
                onOpenWishlistUrl = ::openExternalUrl,
                onRemoveWishlistItem = viewModel::removeWishlistItem,
                onExportAllChats = {
                    if (uiState.sessions.isEmpty()) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (isArabicUi) "لا توجد محادثات لتصديرها" else "No saved chats to export"
                            )
                        }
                    } else {
                        val md = FileExportHelper.formatAllSessionsMarkdown(uiState.sessions)
                        launchSafExport(
                            PendingSafExport.TextFile(
                                suggestedFileName = "dune_conversations.md",
                                content = md
                            )
                        )
                    }
                },
                onClearAllSessions = {
                    speechAssistant.stopSpeaking()
                    viewModel.clearAllSessions()
                    viewModel.dismissAccountSheet()
                    scope.launch { snackbarHostState.showSnackbar(clearedText) }
                },
                onSignOut = {
                    speechAssistant.stopSpeaking()
                    isDrawerOpen = false
                    onPerformFullSignOut()
                },
                isDeletingAccount = isDeletingAccount,
                onDeleteAccount = {
                    speechAssistant.stopSpeaking()
                    isDrawerOpen = false
                    onDeleteAccount()
                }
            )
        }

        // Full-screen Voice Mode overlay
        AnimatedVisibility(
            visible = uiState.isVoiceModeOpen,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            VoiceModeOverlay(
                voiceState = uiState.voiceState,
                hasMicPermission = hasMicPermission,
                isRecognitionAvailable = isRecognitionAvailable,
                voiceLanguage = uiState.preferences.resolvedVoiceLanguage(),
                isPrivateVoice = uiState.preferences.dontShareVoiceConversations,
                onRequestPermission = {
                    pendingAudioAction = PendingAudioAction.VOICE_OVERLAY
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onToggleListening = {
                    val currentVoice = uiState.voiceState
                    if (currentVoice is VoiceSessionState.Listening) {
                        viewModel.updateVoiceState(VoiceSessionState.Processing(currentVoice.partialText))
                        speechAssistant.stopListening()
                    } else {
                        liveVoiceTurn.cancelAll()
                        liveVoiceTurn.resetRetries()
                        if (viewModel.uiState.value.isGenerating) {
                            viewModel.stopGenerating()
                        }
                        speechAssistant.stopSpeaking(notifyListener = false)
                        viewModel.setSpeakingMessageId(null)
                        viewModel.updateVoiceState(VoiceSessionState.Listening())
                        speechAssistant.startListening(uiState.preferences.resolvedVoiceLanguage().speechTag)
                    }
                },
                onSendPartial = ::submitVoiceOverlayPrompt,
                onSubmitTypedFallback = ::submitVoiceOverlayPrompt,
                onStopSpeaking = {
                    // Instant barge-in: cancel generation & audio queue, then listen immediately.
                    liveVoiceTurn.cancelAll()
                    liveVoiceTurn.resetRetries()
                    viewModel.stopGenerating()
                    speechAssistant.stopSpeaking(notifyListener = false)
                    viewModel.setSpeakingMessageId(null)
                    if (speechAssistant.hasRecordAudioPermission() && isRecognitionAvailable) {
                        viewModel.updateVoiceState(VoiceSessionState.Listening())
                        speechAssistant.startListening(uiState.preferences.resolvedVoiceLanguage().speechTag)
                    } else {
                        viewModel.updateVoiceState(VoiceSessionState.Idle)
                    }
                },
                onOpenSettings = {
                    liveVoiceTurn.cancelAll()
                    speechAssistant.cancelListening()
                    speechAssistant.stopSpeaking(notifyListener = false)
                    viewModel.updateVoiceState(VoiceSessionState.Idle)
                    viewModel.openSettingsSheet()
                },
                onDismiss = {
                    liveVoiceTurn.cancelAll()
                    speechAssistant.cancelListening()
                    speechAssistant.stopSpeaking(notifyListener = false)
                    viewModel.closeVoiceMode()
                }
            )
        }

        // Full-screen AI Task Action Hub (Gmail, Google Docs, Google Sheets, Website MCP)
        AnimatedVisibility(
            visible = uiState.isAiTaskSheetOpen,
            enter = slideInHorizontally(
                initialOffsetX = { it * slideDir },
                animationSpec = tween(250)
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                targetOffsetX = { it * slideDir },
                animationSpec = tween(210)
            ) + fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            AiTaskSheet(
                state = uiState.aiTaskState,
                isArabic = isArabicUi,
                onClose = viewModel::dismissAiTaskSheet,
                onSelectTab = viewModel::selectAiTaskTab,
                onConnectGoogleTasks = viewModel::connectGoogleTasks,
                onRefreshEmails = viewModel::refreshRecentEmails,
                onCreateDraftEmail = viewModel::createDraftEmail,
                onRefreshDocs = viewModel::refreshRecentDocs,
                onCreateDoc = viewModel::createGoogleDoc,
                onRefreshSheets = viewModel::refreshRecentSheets,
                onCreateSheet = viewModel::createGoogleSheet,
                onAppendSheetRow = viewModel::appendSheetRow,
                onBuildWebsiteMcp = viewModel::buildWebsiteMcpStarter,
                onAskAiBuildWebsite = viewModel::askAiToBuildWebsiteMcp,
                onConnectWebsiteMcp = viewModel::connectWebsiteMcp,
                onSelectWebsite = viewModel::selectWebsiteMcp,
                onRefreshWebsiteTools = viewModel::refreshWebsiteMcpTools,
                onRemoveWebsite = viewModel::removeWebsiteMcp,
                onRunWebsiteTool = viewModel::runWebsiteMcpTool,
                onManageWebsiteInChat = viewModel::manageWebsiteInChat,
                onSendTaskPromptToChat = viewModel::sendTaskPromptToChat,
                onOpenExternalUrl = ::openExternalUrl,
                onClearMessages = viewModel::clearAiTaskMessages
            )
        }

        // Minimal searchable Connectors bottom sheet (one-click connect + "+ Add connectors")
        if (uiState.isConnectorsPopoverOpen) {
            OnScreenConnectorsSheet(
                activeConnectorIds = uiState.activeConnectorIds,
                isGoogleWorkspaceAuthorized = uiState.isGoogleWorkspaceAuthorized,
                isGoogleTaskAuthorized = uiState.aiTaskState.isGoogleTaskAuthorized,
                onConnectOneClick = viewModel::connectOneClickConnector,
                onDisconnectOneClick = viewModel::disconnectOneClickConnector,
                onAddConnectors = {
                    viewModel.dismissConnectorsPopover()
                    viewModel.openConnectorsHub(null)
                },
                onDismiss = viewModel::dismissConnectorsPopover
            )
        }

        // Full-screen External Connectors Hub (GitHub, Firebase Firestore, Live Maps, Google Workspace)
        AnimatedVisibility(
            visible = uiState.isConnectorsHubOpen,
            enter = slideInHorizontally(
                initialOffsetX = { it * slideDir },
                animationSpec = tween(250)
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                targetOffsetX = { it * slideDir },
                animationSpec = tween(210)
            ) + fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            val grantsVersion by viewModel.connectorPermissionManager.grantsVersion.collectAsStateWithLifecycle()
            val savedCapabilities = remember(grantsVersion) {
                viewModel.connectorPermissionManager.allAlwaysAllowedCapabilities()
            }
            ConnectorsHubSheet(
                state = uiState.connectorsState,
                isGoogleWorkspaceAuthorized = uiState.isGoogleWorkspaceAuthorized,
                isArabic = isArabicUi,
                activeConnectorIds = uiState.activeConnectorIds,
                onToggleConnector = viewModel::toggleConnector,
                onClose = viewModel::dismissConnectorsHub,
                onSelectTab = viewModel::selectConnectorsHubTab,
                onAddCustomConnector = viewModel::addCustomConnector,
                onSelectCustomConnector = viewModel::selectCustomConnector,
                onReconnectCustomConnector = viewModel::reconnectCustomConnector,
                onRemoveCustomConnector = viewModel::removeCustomConnector,
                onRunCustomTool = viewModel::runCustomConnectorTool,
                onAskAiUseCustomConnector = viewModel::askAiWithCustomConnector,
                onAskAiBuildCustomConnector = viewModel::askAiBuildCustomConnector,
                onConnectGitHub = viewModel::connectGitHub,
                onDisconnectGitHub = viewModel::disconnectGitHub,
                onRefreshGitHubRepos = viewModel::refreshGitHubRepos,
                onSelectGitHubRepo = viewModel::selectGitHubRepo,
                onCreateGitHubRepo = viewModel::createGitHubRepo,
                onOpenGitHubTargetPicker = { viewModel.openGitHubTargetPicker() },
                onConnectFirebase = viewModel::connectFirebase,
                onDisconnectFirebase = viewModel::disconnectFirebase,
                onLoadFirebaseDocs = viewModel::loadFirebaseDocuments,
                onCreateFirebaseDoc = viewModel::createFirebaseDocument,
                onSetMapsApiKey = viewModel::setMapsApiKey,
                onClearMapsApiKey = viewModel::clearMapsApiKey,
                onSearchMaps = viewModel::searchMapsPlaces,
                onConnectGoogleWorkspace = viewModel::connectGoogleWorkspace,
                onDisconnectGoogleWorkspace = viewModel::disconnectGoogleWorkspace,
                onOpenAiTaskHub = {
                    viewModel.dismissConnectorsHub()
                    viewModel.openAiTaskSheet()
                },
                onAskAiWithContext = { prompt ->
                    viewModel.sendConnectorPromptToChat(uiState.connectorsState.activeTab, prompt)
                },
                onOpenExternalUrl = ::openExternalUrl,
                savedCapabilities = savedCapabilities,
                onRevokeCapability = viewModel::revokePermissionCapability,
                onResetAllPermissions = viewModel::resetAllConnectorPermissions
            )
        }

        // Smart GitHub Target Picker (New vs Existing repo + safe branch selector)
        AnimatedVisibility(
            visible = uiState.connectorsState.isGitHubTargetPickerOpen,
            enter = slideInHorizontally(
                initialOffsetX = { it * slideDir },
                animationSpec = tween(240)
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                targetOffsetX = { it * slideDir },
                animationSpec = tween(200)
            ) + fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize()
        ) {
            com.example.ui.components.GitHubTargetPickerSheet(
                state = uiState.connectorsState,
                isArabic = isArabicUi,
                onLoadBranches = viewModel::loadGitHubBranches,
                onConfirmExisting = viewModel::confirmGitHubTargetExisting,
                onConfirmNew = viewModel::confirmGitHubTargetNew,
                onDismiss = viewModel::dismissGitHubTargetPicker
            )
        }

        // In-chat GitHub PAT Connect Dialog (shown automatically when user asks to connect GitHub)
        AnimatedVisibility(
            visible = uiState.connectorsState.isGitHubPatSheetOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize()
        ) {
            com.example.ui.components.GitHubPatConnectDialog(
                state = uiState.connectorsState,
                isArabic = isArabicUi,
                onConnect = viewModel::connectGitHub,
                onDismiss = viewModel::dismissGitHubPatSheet
            )
        }

        // Unified Material 3 permission bottom sheet (Device Location, Gmail, GitHub, Docs, Sheets, Firebase, Custom)
        val activePermissionSheet = uiState.pendingPermissionRequest
            ?: uiState.pendingConnectorConfirmation?.let { pending ->
                com.example.data.PendingPermissionRequestUi(
                    id = pending.id,
                    connector = pending.connector,
                    scope = pending.scope,
                    title = if (isArabicUi) {
                        if (pending.isDestructive) "تأكيد الحذف (${pending.connector.displayName})"
                        else "السماح بهذا الإجراء (${pending.connector.displayName})؟"
                    } else {
                        if (pending.isDestructive) "Confirm delete (${pending.connector.displayName})"
                        else "Allow this ${pending.connector.displayName} action?"
                    },
                    description = pending.summary,
                    preview = pending.preview,
                    isDestructive = pending.isDestructive,
                    allowAlwaysOption = !pending.isDestructive && !pending.alwaysRequireConfirmation,
                    isPendingConfirmation = true,
                    capability = pending.capability
                )
            }
        activePermissionSheet?.let { request ->
            com.example.ui.components.ConnectorPermissionBottomSheet(
                request = request,
                isArabic = isArabicUi,
                onDecision = viewModel::resolvePendingPermission
            )
        }

        // Offer to connect or reconnect a connector when the model calls offer_connect_connector
        uiState.pendingConnectOffer?.let { offer ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = viewModel::dismissConnectOffer,
                title = {
                    androidx.compose.material3.Text(
                        text = if (isArabicUi) {
                            if (offer.isExpired) "إعادة ربط ${offer.connector.displayName}"
                            else "ربط ${offer.connector.displayName}"
                        } else {
                            if (offer.isExpired) "Reconnect ${offer.connector.displayName}"
                            else "Connect ${offer.connector.displayName}"
                        }
                    )
                },
                text = {
                    androidx.compose.material3.Text(text = offer.reason)
                },
                confirmButton = {
                    androidx.compose.material3.Button(
                        onClick = viewModel::acceptConnectOffer,
                        modifier = Modifier.testTag("connector_offer_connect_button")
                    ) {
                        androidx.compose.material3.Text(
                            if (isArabicUi) {
                                if (offer.isExpired) "إعادة الربط" else "ربط الآن"
                            } else {
                                if (offer.isExpired) "Reconnect" else "Connect"
                            }
                        )
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(
                        onClick = viewModel::dismissConnectOffer,
                        modifier = Modifier.testTag("connector_offer_dismiss_button")
                    ) {
                        androidx.compose.material3.Text(if (isArabicUi) "ليس الآن" else "Not now")
                    }
                }
            )
        }

        // Full-screen minimal Artifacts browser (categories list -> real AI-created items)
        AnimatedVisibility(
            visible = uiState.isArtifactsSheetOpen,
            enter = slideInHorizontally(
                initialOffsetX = { it * slideDir },
                animationSpec = tween(240)
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                targetOffsetX = { it * slideDir },
                animationSpec = tween(190)
            ) + fadeOut(tween(150))
        ) {
            val artifactsByCategory = remember(
                uiState.sessions,
                uiState.ghostMessages,
                uiState.aiTaskState.recentRuns,
                uiState.connectorsState.customConnectors,
                uiState.aiTaskState.connectedWebsites
            ) {
                collectArtifactsByCategory(
                    sessions = uiState.sessions,
                    ghostMessages = uiState.ghostMessages,
                    taskRuns = uiState.aiTaskState.recentRuns,
                    customConnectors = uiState.connectorsState.customConnectors,
                    websites = uiState.aiTaskState.connectedWebsites
                )
            }
            ProvideAppLocale(uiState.preferences.language) {
                ArtifactsBrowserScreen(
                    selectedCategory = uiState.selectedArtifact,
                    artifactsByCategory = artifactsByCategory,
                    isArabic = isArabicUi,
                    onSelectCategory = viewModel::selectArtifact,
                    onOpenArtifact = { item ->
                        when (val action = item.action) {
                            is ArtifactItemAction.OpenDevProject -> {
                                viewModel.dismissArtifactsSheet()
                                isDrawerOpen = false
                                action.sessionId?.let { viewModel.selectSession(it) }
                                viewModel.openDevIde(action.messageId)
                            }
                            is ArtifactItemAction.OpenPaper -> {
                                viewModel.dismissArtifactsSheet()
                                isDrawerOpen = false
                                action.sessionId?.let { viewModel.selectSession(it) }
                                viewModel.openPaperReader(action.messageId)
                            }
                            is ArtifactItemAction.OpenImage -> {
                                viewModel.openGeneratedImagePreview(action.preview)
                            }
                            is ArtifactItemAction.OpenMessage -> {
                                viewModel.dismissArtifactsSheet()
                                isDrawerOpen = false
                                action.sessionId?.let { viewModel.selectSession(it) }
                            }
                            ArtifactItemAction.OpenConnectors -> {
                                viewModel.dismissArtifactsSheet()
                                viewModel.openConnectorsHub(null)
                            }
                            ArtifactItemAction.OpenAiTasks -> {
                                viewModel.dismissArtifactsSheet()
                                viewModel.openAiTaskSheet()
                            }
                        }
                    },
                    onStartPrompt = { prompt ->
                        viewModel.dismissArtifactsSheet()
                        isDrawerOpen = false
                        viewModel.startNewChat(ghost = false)
                        viewModel.sendStarterPrompt(prompt)
                    },
                    onClose = viewModel::dismissArtifactsSheet
                )
            }
        }
    }

    // Minimal modal editor for editing and resending a previously sent user message
    editingUserMessage?.let { targetMsg ->
        var draftText by remember(targetMsg.id) { mutableStateOf(targetMsg.text) }
        val fonts = DuneTheme.fonts
        val isArDraft = isArabicUi || isDominantlyArabic(draftText)
        val draftDir = if (isArDraft) LayoutDirection.Rtl else LayoutDirection.Ltr
        Dialog(
            onDismissRequest = { editingUserMessage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides draftDir) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = colors.inputBg,
                    tonalElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.edit_message_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = if (isArabicUi) fonts.arabic else fonts.latin,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = colors.headingInk
                        )
                        androidx.compose.material3.OutlinedTextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_message_input"),
                            minLines = 2,
                            maxLines = 8,
                            shape = RoundedCornerShape(16.dp),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = if (isArDraft) fonts.arabic else fonts.latin,
                                textDirection = TextDirection.Content,
                                color = colors.primaryInk
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { editingUserMessage = null },
                                modifier = Modifier.testTag("edit_message_cancel_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.edit_message_cancel),
                                    color = colors.muted
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            androidx.compose.material3.Button(
                                onClick = {
                                    val updated = draftText.trim()
                                    if (updated.isNotEmpty() || targetMsg.allImageUris.isNotEmpty() || targetMsg.attachedFiles.isNotEmpty()) {
                                        editingUserMessage = null
                                        dispatchThroughSecurityGateway(updated) {
                                            viewModel.editAndResendUserMessage(targetMsg.id, updated)
                                        }
                                    }
                                },
                                enabled = draftText.trim().isNotEmpty() || targetMsg.allImageUris.isNotEmpty() || targetMsg.attachedFiles.isNotEmpty(),
                                shape = CircleShape,
                                modifier = Modifier.testTag("edit_message_save_send_button")
                            ) {
                                Text(text = stringResource(R.string.edit_message_save_send))
                            }
                        }
                    }
                }
            }
        }
    }

    // Conversation Merge & External AI Assistant Handoff Bottom Sheet
    val transferSession = remember(uiState.transferSessionId, uiState.sessions) {
        uiState.transferSessionId?.let { id -> uiState.sessions.firstOrNull { it.id == id } }
    }
    if (transferSession != null) {
        val sheetSoft = rememberSoftPremiumTokens()
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val otherSessions = remember(transferSession.id, uiState.sessions) {
            uiState.sessions.filterNot { it.id == transferSession.id }
        }
        val transcriptMd = remember(transferSession) {
            FileExportHelper.formatConversationMarkdown(
                title = transferSession.title,
                messages = transferSession.messages,
                languages = transferSession.detectedLanguages
            )
        }
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissTransferSheet,
            sheetState = sheetState,
            containerColor = sheetSoft.sheetBg,
            contentColor = sheetSoft.inkPrimary,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            ProvideAppLocale(uiState.preferences.language) {
                ConversationTransferSheetContent(
                    sourceSession = transferSession,
                    otherSessions = otherSessions,
                    isArabic = isArabicUi,
                    onMergeIntoExisting = { targetId ->
                        viewModel.mergeSessionsIntoExisting(transferSession.id, targetId)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (isArabicUi) "تم دمج المحادثتين" else "Conversations merged"
                            )
                        }
                    },
                    onMergeIntoNew = { otherId ->
                        viewModel.mergeSessionsIntoNew(transferSession.id, otherId)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (isArabicUi) "تم إنشاء محادثة مدمجة جديدة" else "Created merged conversation"
                            )
                        }
                    },
                    onSendToAssistant = { provider ->
                        copyToClipboard(
                            text = transcriptMd,
                            feedback = if (isArabicUi) {
                                "تم نسخ المحادثة وجارٍ الفتح..."
                            } else {
                                "Transcript copied — opening assistant..."
                            }
                        )
                        viewModel.dismissTransferSheet()
                        openExternalUrl(FileExportHelper.buildAssistantHandoffUrl(provider, transcriptMd))
                    },
                    onShareTranscript = {
                        viewModel.dismissTransferSheet()
                        sharePlainText(transcriptMd)
                    },
                    onExportMarkdown = {
                        viewModel.dismissTransferSheet()
                        val safeName = transferSession.title.lowercase(Locale.US)
                            .replace(Regex("[^a-z0-9]+"), "_")
                            .trim('_')
                            .ifBlank { "dune_chat" }
                            .take(30)
                        launchSafExport(
                            PendingSafExport.TextFile(
                                suggestedFileName = "$safeName.md",
                                content = transcriptMd
                            )
                        )
                    }
                )
            }
        }
    }



    // Full-screen attached image viewer dialog
    val previewUri = uiState.previewImageUri
    if (previewUri != null) {
        Dialog(
            onDismissRequest = viewModel::closeImagePreview,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.96f))
                    .clickable(onClick = viewModel::closeImagePreview)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                AsyncImage(
                    model = previewUri,
                    contentDescription = stringResource(R.string.cd_attached_image),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                )
                val closePreviewCd = stringResource(R.string.cd_close_preview)
                IconButton(
                    onClick = viewModel::closeImagePreview,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(Color(0xFF2A2A29).copy(alpha = 0.9f))
                        .semantics { contentDescription = closePreviewCd }
                ) {
                    ThinCloseIcon(
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    // Full-screen generated image artwork preview dialog with PNG export
    val previewArtwork = uiState.previewGeneratedImage
    if (previewArtwork != null) {
        val fonts = DuneTheme.fonts
        Dialog(
            onDismissRequest = viewModel::closeGeneratedImagePreview,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.96f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .widthIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GeneratedImageArtworkCanvas(
                        preview = previewArtwork,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(22.dp))
                    )
                    Text(
                        text = previewArtwork.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = if (isDominantlyArabic(previewArtwork.title)) fonts.arabic else fonts.latin,
                            fontWeight = FontWeight.Medium,
                            textDirection = TextDirection.Content
                        ),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${previewArtwork.styleTag} · ${previewArtwork.aspectLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono),
                        color = Color.White.copy(alpha = 0.65f)
                    )
                    Button(
                        onClick = { launchSafExport(PendingSafExport.ImagePng(previewArtwork)) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        ),
                        shape = CircleShape,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("save_generated_png_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isArabicUi) "حفظ PNG" else "Save PNG",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = if (isArabicUi) fonts.arabic else fonts.latin
                            )
                        )
                    }
                }
                val closePreviewCd = stringResource(R.string.cd_close_preview)
                IconButton(
                    onClick = viewModel::closeGeneratedImagePreview,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(Color(0xFF2A2A29).copy(alpha = 0.9f))
                        .semantics { contentDescription = closePreviewCd }
                ) {
                    ThinCloseIcon(
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DuneTopBar(
    isGhostMode: Boolean,
    hasContentBehind: Boolean,
    activeConnectors: List<WorkspaceConnector>,
    activeConnectorIds: Set<String>,
    isGoogleWorkspaceAuthorized: Boolean,
    isConnectorsPopoverOpen: Boolean,
    onGhostClick: () -> Unit,
    onNewChatClick: () -> Unit,
    onConnectorsPillClick: () -> Unit,
    onToggleConnector: (String) -> Unit,
    onToggleAllConnectors: () -> Unit,
    onConnectGoogleWorkspace: () -> Unit,
    onManageConnectors: () -> Unit = {},
    onDismissConnectorsPopover: () -> Unit,
    onMenuClick: () -> Unit
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val iconHaloAlpha by animateFloatAsState(
        targetValue = if (hasContentBehind) (if (colors.isDark) 0.82f else 0.92f) else 0f,
        animationSpec = tween(220),
        label = "top_icon_smoke_halo"
    )
    val iconHaloBg = colors.background.copy(alpha = iconHaloAlpha)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Start slot: Ghost icon + New Conversation icon right beside it + active connectors pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            val ghostCd = stringResource(R.string.cd_ghost_mode)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(iconHaloBg)
                    .clickable(role = Role.Button, onClick = onGhostClick)
                    .semantics { contentDescription = ghostCd }
                    .testTag("ghost_button"),
                contentAlignment = Alignment.Center
            ) {
                GhostIcon(
                    tint = if (isGhostMode) colors.accentSand else colors.primaryInk,
                    isActive = isGhostMode,
                    modifier = Modifier.size(26.dp)
                )
            }

            val newChatCd = stringResource(R.string.cd_new_chat)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(iconHaloBg)
                    .clickable(role = Role.Button, onClick = onNewChatClick)
                    .semantics { contentDescription = newChatCd }
                    .testTag("top_bar_new_chat_button"),
                contentAlignment = Alignment.Center
            ) {
                ThinNewChatIcon(
                    tint = colors.primaryInk,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(contentAlignment = Alignment.CenterStart) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = activeConnectors.isNotEmpty(),
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(140))
                ) {
                    ActiveConnectorsTopPill(
                        connectors = activeConnectors,
                        onClick = onConnectorsPillClick
                    )
                }
            }
        }

        // Center slot: Ghost mode badge
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isGhostMode) {
                    Surface(
                        shape = CircleShape,
                        color = colors.inputBg.copy(alpha = if (hasContentBehind) 0.72f else 0.94f)
                    ) {
                        Text(
                            text = stringResource(R.string.ghost_badge_active),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = if (isRtl) fonts.arabic else fonts.latin
                            ),
                            color = colors.accentSand,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp)
        ) {

            val menuCd = stringResource(R.string.cd_open_menu)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(iconHaloBg)
                    .clickable(role = Role.Button, onClick = onMenuClick)
                    .semantics { contentDescription = menuCd }
                    .testTag("menu_button"),
                contentAlignment = Alignment.Center
            ) {
                AsymmetricHamburgerIcon(
                    tint = colors.primaryInk,
                    modifier = Modifier.size(width = 24.dp, height = 18.dp)
                )
            }
        }
    }
    }
}

/**
 * Adaptive empty state showing the SVG camel logo (matching Dark or Light mode)
 * and a rotating poetic verse line with content-aware BiDi direction.
 * Science papers, live markets, dev agent, shopping, and story papers can be triggered via prompt or More menu.
 */
@Composable
private fun DuneEmptyHero(
    isGhostMode: Boolean,
    verseSeed: Int,
    onCycleVerse: () -> Unit
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val darkVerses = stringArrayResource(R.array.hero_verses_dark)
    val lightVerses = stringArrayResource(R.array.hero_verses_light)
    val ghostVerses = stringArrayResource(R.array.hero_verses_ghost)

    val activePool = when {
        isGhostMode -> ghostVerses
        colors.isDark -> darkVerses
        else -> lightVerses
    }
    val currentVerse = if (activePool.isEmpty()) {
        stringResource(R.string.app_name)
    } else {
        activePool[Math.floorMod(verseSeed, activePool.size)]
    }
    val nextVerseCd = stringResource(R.string.cd_next_verse)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onCycleVerse
                )
                .semantics { contentDescription = "$currentVerse. $nextVerseCd" }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DuneCamelSvgHero(
                isGhostMode = isGhostMode,
                width = 124.dp
            )

            Spacer(modifier = Modifier.height(16.dp))

            AnimatedContent(
                targetState = currentVerse,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 5 })
                        .togetherWith(fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 6 })
                },
                label = "hero_verse_transition"
            ) { verse ->
                val isArabicVerse = isDominantlyArabic(verse)
                Text(
                    text = verse,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFamily = if (isArabicVerse) fonts.arabic else fonts.latinDisplay,
                        fontWeight = FontWeight.Normal,
                        fontSize = if (isArabicVerse) 26.sp else 33.sp,
                        lineHeight = if (isArabicVerse) 38.sp else 40.sp,
                        letterSpacing = if (isArabicVerse) 0.sp else (-0.25).sp,
                        textDirection = TextDirection.Content
                    ),
                    color = if (isGhostMode) colors.heroTextGhost else colors.heroText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .testTag("hero_title")
                )
            }

            AnimatedVisibility(
                visible = isGhostMode,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(150))
            ) {
                val ghostSubtitle = stringResource(R.string.hero_subtitle_ghost)
                Text(
                    text = ghostSubtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = if (isDominantlyArabic(ghostSubtitle)) fonts.arabic else fonts.latin,
                        textDirection = TextDirection.Content
                    ),
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

/** Elapsed time and reassurance while no answer text is visible yet. */
@Composable
private fun GenerationWaitHint(isArabic: Boolean) {
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val start = android.os.SystemClock.elapsedRealtime()
        while (true) {
            kotlinx.coroutines.delay(1000)
            seconds = ((android.os.SystemClock.elapsedRealtime() - start) / 1000).toInt()
        }
    }
    if (seconds < 4) return
    val label = when {
        seconds < 20 -> if (isArabic) "يعمل على الإجابة" else "Working on your answer"
        else -> if (isArabic) "الإجابة طويلة وما زال يعمل عليها" else "Long answer, still working"
    }
    Text(
        text = "$label · $seconds ${if (isArabic) "ث" else "s"}",
        fontSize = 12.sp,
        color = DuneTheme.colors.headingInk.copy(alpha = 0.65f),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
}
