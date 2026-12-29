package com.example.voice

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.example.model.SystemVoiceOption
import com.example.model.VoicePace
import com.example.model.VoicePreset
import java.util.Locale
import java.util.UUID

/**
 * Lifecycle-managed wrapper over Android's on-device [SpeechRecognizer] and [TextToSpeech].
 * Fixes:
 * - Honors the selected [languageTag] instead of hardcoding `Locale.getDefault()`.
 * - Queues speech requested before async [TextToSpeech] init finishes and flushes on ready.
 * - Buffers partial transcripts so stopping speech never silently drops the user's words.
 * - Recovers cleanly from recognizer busy errors and enumerates real installed TTS voices.
 */
class SpeechAssistant(
    context: Context,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onAmplitudeChanged: (Float) -> Unit,
    private val onError: (Int) -> Unit,
    private val onListeningStopped: () -> Unit,
    private val onTtsFinished: (String?) -> Unit,
    private val onVoicesLoaded: (List<SystemVoiceOption>) -> Unit = {}
) {
    private data class PendingSpeech(
        val text: String,
        val tagId: String?,
        val languageTag: String,
        val preset: VoicePreset,
        val pace: VoicePace,
        val systemVoiceName: String
    )

    private val appContext: Context = run {
        var cur: Context = context
        while (cur is ContextWrapper && cur.applicationContext == null) {
            cur = cur.baseContext
        }
        cur.applicationContext ?: cur
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val geminiTtsPlayer = GeminiTtsPlayer(appContext)
    companion object {
        private const val RECREATE_RELEASE_DELAY_MS = 280L
        private const val POST_TTS_MIC_COOLDOWN_MS = 320L
        private const val READY_WATCHDOG_TIMEOUT_MS = 5_000L
        private const val COMPLETE_SILENCE_MS = 1_150L
        private const val POSSIBLY_COMPLETE_SILENCE_MS = 850L
        private const val MIN_SPEECH_MS = 250L
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    @Volatile private var ttsReady = false
    @Volatile private var ttsInitFailed = false
    @Volatile private var isReleased = false
    @Volatile private var recognitionSessionId = 0L
    @Volatile private var lastRecognizerDestroyedAtMs = 0L
    @Volatile private var lastSpeechStoppedAtMs = 0L
    private var pendingSpeech: PendingSpeech? = null
    private data class PendingDeviceChunk(val text: String, val streamTag: String, val flush: Boolean)
    private val pendingDeviceStreamChunks = mutableListOf<PendingDeviceChunk>()
    @Volatile private var activeUtteranceId: String? = null
    @Volatile private var activeStreamTagId: String? = null
    @Volatile private var activeStreamLanguageTag: String = "en-US"
    @Volatile private var activeStreamPreset: VoicePreset = VoicePreset.WARM
    @Volatile private var activeStreamPace: VoicePace = VoicePace.NORMAL
    @Volatile private var activeStreamUsingDeviceTts: Boolean = false
    @Volatile private var activeStreamEnqueuedAny: Boolean = false
    @Volatile private var lastDeviceUtteranceId: String? = null
    @Volatile private var activeStreamFinalized: Boolean = false
    private var lastPartialText: String = ""
    private var stopRequestedByUser: Boolean = false
    private var deliveredFinalForTurn: Boolean = false
    private var pendingStartRunnable: Runnable? = null
    private var readyWatchdogRunnable: Runnable? = null

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun dispatchTtsFinished(tagId: String?) {
        runOnMain {
            if (!isReleased) runCatching { onTtsFinished(tagId) }
        }
    }

    private val fallbackFinalizeRunnable = Runnable {
        if (stopRequestedByUser && !deliveredFinalForTurn) {
            val buffered = lastPartialText.trim()
            stopRequestedByUser = false
            lastPartialText = ""
            cancelReadyWatchdog()
            destroyRecognizer()
            if (buffered.isNotEmpty()) {
                deliveredFinalForTurn = true
                onFinalResult(buffered)
            } else {
                onListeningStopped()
            }
        }
    }

    private fun cancelPendingStart() {
        pendingStartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingStartRunnable = null
    }

    private fun cancelReadyWatchdog() {
        readyWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        readyWatchdogRunnable = null
    }

    private fun armReadyWatchdog(sessionId: Long) {
        cancelReadyWatchdog()
        val runnable = Runnable {
            if (isReleased || sessionId != recognitionSessionId || deliveredFinalForTurn) return@Runnable
            stopRequestedByUser = false
            lastPartialText = ""
            destroyRecognizer()
            runCatching { onAmplitudeChanged(0f) }
            runCatching { onError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY) }
        }
        readyWatchdogRunnable = runnable
        mainHandler.postDelayed(runnable, READY_WATCHDOG_TIMEOUT_MS)
    }

    init {
        textToSpeech = runCatching {
            TextToSpeech(appContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    runCatching {
                        textToSpeech?.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                    }
                    runCatching {
                        textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) = Unit
                            override fun onDone(utteranceId: String?) {
                                mainHandler.post {
                                    handleDeviceUtteranceDone(utteranceId)
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                mainHandler.post {
                                    handleDeviceUtteranceDone(utteranceId)
                                }
                            }
                        })
                    }
                    val loadedVoices = collectInstalledVoices()
                    mainHandler.post {
                        onVoicesLoaded(loadedVoices)
                        val queued = pendingSpeech
                        pendingSpeech = null
                        if (queued != null) {
                            speak(
                                text = queued.text,
                                tagId = queued.tagId,
                                languageTag = queued.languageTag,
                                preset = queued.preset,
                                pace = queued.pace,
                                systemVoiceName = queued.systemVoiceName
                            )
                        }
                        if (pendingDeviceStreamChunks.isNotEmpty()) {
                            val chunks = pendingDeviceStreamChunks.toList()
                            pendingDeviceStreamChunks.clear()
                            val activeTag = activeStreamTagId
                            for (chunk in chunks) {
                                if (chunk.streamTag == activeTag) {
                                    enqueueDeviceTtsChunk(chunk.text, chunk.streamTag, chunk.flush)
                                }
                            }
                        }
                    }
                } else {
                    ttsInitFailed = true
                    mainHandler.post {
                        val queued = pendingSpeech
                        pendingSpeech = null
                        val hadStreamChunks = pendingDeviceStreamChunks.isNotEmpty()
                        val streamTag = pendingDeviceStreamChunks.lastOrNull()?.streamTag
                        pendingDeviceStreamChunks.clear()
                        if (queued != null) {
                            onTtsFinished(queued.tagId)
                        } else if (hadStreamChunks && streamTag != null && activeStreamTagId == streamTag) {
                            activeStreamTagId = null
                            activeUtteranceId = null
                            onTtsFinished(streamTag)
                        }
                    }
                }
            }
        }.getOrNull()
        if (textToSpeech == null) {
            ttsInitFailed = true
        }
    }

    private fun collectInstalledVoices(): List<SystemVoiceOption> {
        val raw = runCatching { textToSpeech?.voices.orEmpty() }.getOrDefault(emptySet())
        if (raw.isEmpty()) return emptyList()
        return raw
            .asSequence()
            .filter { it.locale != null && !it.name.isNullOrBlank() }
            .sortedWith(
                compareBy<android.speech.tts.Voice>(
                    { it.isNetworkConnectionRequired },
                    { it.locale.language },
                    { it.name }
                )
            )
            .distinctBy { "${it.locale.toLanguageTag()}-${it.name.takeLast(8)}" }
            .take(16)
            .mapIndexed { idx, voice ->
                val langName = voice.locale.getDisplayLanguage(Locale.ENGLISH)
                    .replaceFirstChar { ch -> ch.uppercaseChar() }
                val country = voice.locale.country.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                val modeTag = if (voice.isNetworkConnectionRequired) "HD" else "Local"
                val shortCode = voice.name.substringAfterLast("-").take(6).uppercase(Locale.US)
                SystemVoiceOption(
                    name = voice.name,
                    label = "$langName$country · $shortCode #$idx ($modeTag)".replace("#$idx ", ""),
                    localeTag = voice.locale.toLanguageTag()
                )
            }
            .toList()
    }

    fun isRecognitionAvailable(): Boolean = runCatching {
        SpeechRecognizer.isRecognitionAvailable(appContext)
    }.getOrDefault(false)

    fun hasRecordAudioPermission(): Boolean = runCatching {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun startListening(languageTag: String = "en-US") {
        // Invalidate any previously queued callbacks immediately, before mainHandler.post runs.
        val sessionId = synchronized(this) { ++recognitionSessionId }
        lastPartialText = ""
        stopRequestedByUser = false
        deliveredFinalForTurn = false

        mainHandler.post {
            if (isReleased || sessionId != recognitionSessionId) return@post
            cancelPendingStart()
            cancelReadyWatchdog()
            mainHandler.removeCallbacks(fallbackFinalizeRunnable)

            if (!hasRecordAudioPermission()) {
                runCatching { onError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) }
                return@post
            }
            if (!isRecognitionAvailable()) {
                runCatching { onError(SpeechRecognizer.ERROR_CLIENT) }
                return@post
            }
            val hadActiveAudio = activeStreamTagId != null || activeUtteranceId != null
            stopSpeaking(notifyListener = false)

            // Always destroy any previous recognizer instead of calling cancel()+startListening()
            // synchronously, which collides on Android Speech Services and stalls Turn 2+.
            val hadPreviousRecognizer = speechRecognizer != null
            destroyRecognizer()

            val now = SystemClock.elapsedRealtime()
            val sinceDestroyMs = if (lastRecognizerDestroyedAtMs > 0L) (now - lastRecognizerDestroyedAtMs).coerceAtLeast(0L) else Long.MAX_VALUE
            val sinceAudioStopMs = if (lastSpeechStoppedAtMs > 0L) (now - lastSpeechStoppedAtMs).coerceAtLeast(0L) else Long.MAX_VALUE
            val neededForRecognizer = if (hadPreviousRecognizer || sinceDestroyMs < RECREATE_RELEASE_DELAY_MS) {
                (RECREATE_RELEASE_DELAY_MS - if (hadPreviousRecognizer) 0L else sinceDestroyMs).coerceAtLeast(0L)
            } else 0L
            val neededForAudio = if (hadActiveAudio || sinceAudioStopMs < POST_TTS_MIC_COOLDOWN_MS) {
                (POST_TTS_MIC_COOLDOWN_MS - if (hadActiveAudio) 0L else sinceAudioStopMs).coerceAtLeast(0L)
            } else 0L
            val launchDelayMs = maxOf(neededForRecognizer, neededForAudio)

            val launchFreshRecognizer = Runnable {
                pendingStartRunnable = null
                if (isReleased || sessionId != recognitionSessionId) return@Runnable
                startFreshRecognizerSession(sessionId, languageTag)
            }
            if (launchDelayMs > 0L) {
                pendingStartRunnable = launchFreshRecognizer
                mainHandler.postDelayed(launchFreshRecognizer, launchDelayMs)
            } else {
                launchFreshRecognizer.run()
            }
        }
    }

    private fun startFreshRecognizerSession(sessionId: Long, languageTag: String) {
        val recognizer = runCatching {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        }.getOrNull()
        if (recognizer == null) {
            runCatching { onError(SpeechRecognizer.ERROR_CLIENT) }
            return
        }

        runCatching {
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    mainHandler.post {
                        if (isReleased || sessionId != recognitionSessionId) return@post
                        cancelReadyWatchdog()
                    }
                }

                override fun onBeginningOfSpeech() {
                    mainHandler.post {
                        if (isReleased || sessionId != recognitionSessionId) return@post
                        cancelReadyWatchdog()
                    }
                }

                override fun onRmsChanged(rmsdB: Float) {
                    if (isReleased || sessionId != recognitionSessionId) return
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    mainHandler.post {
                        if (!isReleased && sessionId == recognitionSessionId) {
                            runCatching { onAmplitudeChanged(normalized) }
                        }
                    }
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    mainHandler.post {
                        if (!isReleased && sessionId == recognitionSessionId) {
                            runCatching { onAmplitudeChanged(0f) }
                        }
                    }
                }

                override fun onError(error: Int) {
                    mainHandler.post {
                        if (isReleased || sessionId != recognitionSessionId) return@post
                        cancelReadyWatchdog()
                        mainHandler.removeCallbacks(fallbackFinalizeRunnable)
                        runCatching { onAmplitudeChanged(0f) }
                        val buffered = lastPartialText.trim()
                        val wasManualStop = stopRequestedByUser
                        stopRequestedByUser = false
                        lastPartialText = ""
                        destroyRecognizer()

                        // If the user spoke partial words and recognizer reports no-match/timeout on stop, rescue them!
                        if (
                            !deliveredFinalForTurn &&
                            buffered.isNotEmpty() &&
                            (error == SpeechRecognizer.ERROR_NO_MATCH ||
                                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                                wasManualStop)
                        ) {
                            deliveredFinalForTurn = true
                            runCatching { onFinalResult(buffered) }
                            return@post
                        }
                        if (!deliveredFinalForTurn) {
                            runCatching { onError(error) }
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    mainHandler.post {
                        if (isReleased || sessionId != recognitionSessionId) return@post
                        cancelReadyWatchdog()
                        mainHandler.removeCallbacks(fallbackFinalizeRunnable)
                        runCatching { onAmplitudeChanged(0f) }
                        val matches = runCatching {
                            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        }.getOrNull()
                        val best = matches?.firstOrNull()?.trim().orEmpty()
                            .ifBlank { lastPartialText.trim() }
                        stopRequestedByUser = false
                        lastPartialText = ""
                        destroyRecognizer()
                        if (!deliveredFinalForTurn) {
                            if (best.isNotEmpty()) {
                                deliveredFinalForTurn = true
                                runCatching { onFinalResult(best) }
                            } else {
                                runCatching { onListeningStopped() }
                            }
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    mainHandler.post {
                        if (isReleased || sessionId != recognitionSessionId) return@post
                        cancelReadyWatchdog()
                        val matches = runCatching {
                            partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        }.getOrNull()
                        val partial = matches?.firstOrNull()?.trim().orEmpty()
                        if (partial.isNotEmpty()) {
                            lastPartialText = partial
                            runCatching { onPartialResult(partial) }
                        }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }.onFailure {
            runCatching { recognizer.destroy() }
            runCatching { onError(SpeechRecognizer.ERROR_CLIENT) }
            return
        }

        val resolvedTag = languageTag.ifBlank { Locale.getDefault().toLanguageTag() }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, resolvedTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, resolvedTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, COMPLETE_SILENCE_MS)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, POSSIBLY_COMPLETE_SILENCE_MS)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, MIN_SPEECH_MS)
        }

        speechRecognizer = recognizer
        armReadyWatchdog(sessionId)
        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            cancelReadyWatchdog()
            destroyRecognizer()
            runCatching { onError(SpeechRecognizer.ERROR_CLIENT) }
        }
    }

    /**
     * Gracefully stops microphone capture while waiting briefly for [RecognitionListener.onResults]
     * (or rescuing [lastPartialText] via fallback timeout) so transcripts are never dropped.
     */
    fun stopListening() {
        mainHandler.post {
            cancelPendingStart()
            cancelReadyWatchdog()
            stopRequestedByUser = true
            onAmplitudeChanged(0f)
            val current = speechRecognizer
            val ran = current != null && runCatching {
                current.stopListening()
            }.isSuccess
            if (ran) {
                mainHandler.removeCallbacks(fallbackFinalizeRunnable)
                mainHandler.postDelayed(fallbackFinalizeRunnable, 500L)
            } else {
                fallbackFinalizeRunnable.run()
            }
        }
    }

    fun cancelListening() {
        // Bump sessionId synchronously so already-queued onPartialResult/onFinalResult callbacks are ignored.
        synchronized(this) { ++recognitionSessionId }
        stopRequestedByUser = false
        lastPartialText = ""
        deliveredFinalForTurn = false
        mainHandler.post {
            cancelPendingStart()
            cancelReadyWatchdog()
            mainHandler.removeCallbacks(fallbackFinalizeRunnable)
            destroyRecognizer()
            if (!isReleased) {
                runCatching { onAmplitudeChanged(0f) }
                runCatching { onListeningStopped() }
            }
        }
    }

    fun speak(
        text: String,
        tagId: String?,
        isArabic: Boolean,
        preset: VoicePreset = VoicePreset.WARM,
        systemVoiceName: String = ""
    ) {
        speak(
            text = text,
            tagId = tagId,
            languageTag = if (isArabic) "ar-SA" else "en-US",
            preset = preset,
            systemVoiceName = systemVoiceName
        )
    }

    fun speak(
        text: String,
        tagId: String?,
        languageTag: String,
        preset: VoicePreset = VoicePreset.WARM,
        pace: VoicePace = VoicePace.NORMAL,
        systemVoiceName: String = ""
    ) {
        if (text.isBlank()) {
            onTtsFinished(tagId)
            return
        }
        val cleanText = stripMarkdownForSpeech(text)
        if (cleanText.isBlank()) {
            onTtsFinished(tagId)
            return
        }
        val utteranceId = tagId ?: UUID.randomUUID().toString()
        // Route speech through Gemini neural TTS with automatic offline fallback.
        if (systemVoiceName.isBlank()) {
            runCatching { textToSpeech?.stop() }
            pendingSpeech = null
            activeUtteranceId = utteranceId
            geminiTtsPlayer.speak(
                text = cleanText,
                languageTag = languageTag,
                preset = preset,
                pace = pace,
                onComplete = {
                    if (activeUtteranceId == utteranceId) {
                        activeUtteranceId = null
                        onTtsFinished(utteranceId)
                    }
                },
                onFallbackToDeviceTts = {
                    if (activeUtteranceId == utteranceId) {
                        speakWithDeviceTts(cleanText, utteranceId, languageTag, preset, pace, "")
                    }
                }
            )
            return
        }
        geminiTtsPlayer.stop()
        speakWithDeviceTts(cleanText, utteranceId, languageTag, preset, pace, systemVoiceName)
    }

    /**
     * Begins a real-time multi-sentence speech session so TTS starts playing the very first
     * sentence while Gemini is still streaming the rest of the reply.
     */
    fun beginStreamSpeech(
        tagId: String,
        languageTag: String,
        preset: VoicePreset = VoicePreset.WARM,
        pace: VoicePace = VoicePace.NORMAL
    ) {
        runOnMain {
            if (isReleased) return@runOnMain
            stopSpeaking(notifyListener = false)
            activeUtteranceId = tagId
            activeStreamTagId = tagId
            activeStreamLanguageTag = languageTag
            activeStreamPreset = preset
            activeStreamPace = pace
            activeStreamUsingDeviceTts = false
            activeStreamEnqueuedAny = false
            activeStreamFinalized = false
            lastDeviceUtteranceId = null

            geminiTtsPlayer.beginStreamSession(
                languageTag = languageTag,
                preset = preset,
                pace = pace,
                onComplete = {
                    runOnMain {
                        if (activeStreamTagId == tagId && !activeStreamUsingDeviceTts) {
                            activeStreamTagId = null
                            activeUtteranceId = null
                            activeStreamEnqueuedAny = false
                            lastSpeechStoppedAtMs = SystemClock.elapsedRealtime()
                            onTtsFinished(tagId)
                        }
                    }
                },
                onFallbackToDeviceTts = { remainingText ->
                    runOnMain {
                        if (activeStreamTagId == tagId) {
                            activeStreamUsingDeviceTts = true
                            if (remainingText.isNotBlank()) {
                                enqueueDeviceTtsChunk(remainingText, tagId, flush = true)
                            } else if (activeStreamFinalized) {
                                activeStreamTagId = null
                                activeUtteranceId = null
                                activeStreamEnqueuedAny = false
                                lastSpeechStoppedAtMs = SystemClock.elapsedRealtime()
                                onTtsFinished(tagId)
                            }
                        }
                    }
                }
            )
        }
    }

    fun enqueueStreamSentence(tagId: String, rawSentence: String) {
        val clean = stripMarkdownForSpeech(rawSentence)
        if (clean.isEmpty()) return
        runOnMain {
            if (isReleased || activeStreamTagId != tagId) return@runOnMain
            if (activeStreamUsingDeviceTts) {
                activeStreamEnqueuedAny = true
                enqueueDeviceTtsChunk(clean, tagId, flush = false)
            } else {
                val accepted = geminiTtsPlayer.enqueueSegment(
                    text = clean,
                    languageTag = activeStreamLanguageTag,
                    preset = activeStreamPreset,
                    pace = activeStreamPace
                )
                activeStreamEnqueuedAny = true
                if (!accepted) {
                    activeStreamUsingDeviceTts = true
                    enqueueDeviceTtsChunk(clean, tagId, flush = false)
                }
            }
        }
    }

    fun finalizeStreamSpeech(tagId: String) {
        runOnMain {
            if (isReleased || activeStreamTagId != tagId) return@runOnMain
            activeStreamFinalized = true
            val nothingPendingDevice = activeStreamUsingDeviceTts &&
                lastDeviceUtteranceId == null &&
                pendingDeviceStreamChunks.none { it.streamTag == tagId }
            val nothingEnqueuedAtAll = !activeStreamEnqueuedAny &&
                lastDeviceUtteranceId == null &&
                pendingDeviceStreamChunks.none { it.streamTag == tagId }
            if (nothingPendingDevice || nothingEnqueuedAtAll) {
                activeStreamTagId = null
                activeUtteranceId = null
                activeStreamEnqueuedAny = false
                geminiTtsPlayer.stop()
                lastSpeechStoppedAtMs = SystemClock.elapsedRealtime()
                onTtsFinished(tagId)
            } else if (!activeStreamUsingDeviceTts) {
                geminiTtsPlayer.closeStreamSession()
            }
        }
    }

    private fun handleDeviceUtteranceDone(utteranceId: String?) {
        val streamTag = activeStreamTagId
        if (streamTag != null && activeStreamUsingDeviceTts) {
            if (utteranceId == lastDeviceUtteranceId) {
                lastDeviceUtteranceId = null
                if (activeStreamFinalized) {
                    activeStreamTagId = null
                    activeUtteranceId = null
                    onTtsFinished(streamTag)
                }
            }
            return
        }
        if (utteranceId == activeUtteranceId) {
            activeUtteranceId = null
            onTtsFinished(utteranceId)
        }
    }

    private fun applyBestDeviceTtsLanguage(tts: TextToSpeech, languageTag: String) {
        val targetLocale = Locale.forLanguageTag(languageTag.ifBlank { "en-US" })
        val res = tts.setLanguage(targetLocale)
        if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) return

        val base = Locale.forLanguageTag(targetLocale.language)
        val baseRes = tts.setLanguage(base)
        if (baseRes != TextToSpeech.LANG_MISSING_DATA && baseRes != TextToSpeech.LANG_NOT_SUPPORTED) return

        val matchingVoice = runCatching {
            tts.voices
                ?.filter { it.locale?.language.equals(targetLocale.language, ignoreCase = true) }
                ?.minByOrNull { if (it.isNetworkConnectionRequired) 1 else 0 }
        }.getOrNull()
        if (matchingVoice != null) {
            runCatching { tts.voice = matchingVoice }
            return
        }
        tts.setLanguage(Locale.US)
    }

    private fun enqueueDeviceTtsChunk(cleanText: String, streamTag: String, flush: Boolean) {
        val tts = textToSpeech
        if (tts == null || ttsInitFailed) {
            if (activeStreamFinalized) {
                activeStreamTagId = null
                activeUtteranceId = null
                activeStreamEnqueuedAny = false
                lastSpeechStoppedAtMs = SystemClock.elapsedRealtime()
                dispatchTtsFinished(streamTag)
            }
            return
        }
        if (!ttsReady) {
            // Buffer instead of dropping silently while Android TextToSpeech finishes async init.
            if (flush) pendingDeviceStreamChunks.clear()
            pendingDeviceStreamChunks.add(PendingDeviceChunk(cleanText, streamTag, flush))
            return
        }
        val chunkId = "$streamTag:${UUID.randomUUID()}"
        lastDeviceUtteranceId = chunkId
        runCatching {
            applyBestDeviceTtsLanguage(tts, activeStreamLanguageTag)
            tts.setPitch(activeStreamPreset.pitch)
            tts.setSpeechRate((activeStreamPreset.speechRate * activeStreamPace.rateMultiplier).coerceIn(0.65f, 1.5f))
            val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val result = tts.speak(cleanText, mode, null, chunkId)
            if (result == TextToSpeech.ERROR) {
                lastDeviceUtteranceId = null
                if (activeStreamFinalized) {
                    activeStreamTagId = null
                    activeUtteranceId = null
                    onTtsFinished(streamTag)
                }
            }
        }.onFailure {
            lastDeviceUtteranceId = null
            if (activeStreamFinalized) {
                activeStreamTagId = null
                activeUtteranceId = null
                onTtsFinished(streamTag)
            }
        }
    }

    private fun speakWithDeviceTts(
        cleanText: String,
        utteranceId: String,
        languageTag: String,
        preset: VoicePreset,
        pace: VoicePace,
        systemVoiceName: String
    ) {
        if (ttsInitFailed) {
            activeUtteranceId = null
            dispatchTtsFinished(utteranceId)
            return
        }
        if (!ttsReady) {
            pendingSpeech = PendingSpeech(cleanText, utteranceId, languageTag, preset, pace, systemVoiceName)
            return
        }
        val tts = textToSpeech
        if (tts == null) {
            activeUtteranceId = null
            dispatchTtsFinished(utteranceId)
            return
        }
        activeUtteranceId = utteranceId
        runCatching {
            val matchedVoice = if (systemVoiceName.isNotBlank()) {
                tts.voices?.firstOrNull { it.name == systemVoiceName }
            } else {
                null
            }
            if (matchedVoice != null) {
                tts.voice = matchedVoice
            } else {
                applyBestDeviceTtsLanguage(tts, languageTag)
            }
            tts.setPitch(preset.pitch)
            tts.setSpeechRate((preset.speechRate * pace.rateMultiplier).coerceIn(0.65f, 1.5f))
            val result = tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (result == TextToSpeech.ERROR) {
                activeUtteranceId = null
                onTtsFinished(utteranceId)
            }
        }.onFailure {
            activeUtteranceId = null
            onTtsFinished(utteranceId)
        }
    }

    fun testVoice(
        languageTag: String,
        preset: VoicePreset,
        pace: VoicePace = VoicePace.NORMAL,
        systemVoiceName: String = "",
        sampleText: String
    ) {
        speak(
            text = sampleText,
            tagId = "voice_test_sample",
            languageTag = languageTag,
            preset = preset,
            pace = pace,
            systemVoiceName = systemVoiceName
        )
    }

    fun stopSpeaking(notifyListener: Boolean = true) {
        pendingSpeech = null
        pendingDeviceStreamChunks.clear()
        val current = activeStreamTagId ?: activeUtteranceId
        val hadAudio = current != null
        activeUtteranceId = null
        activeStreamTagId = null
        activeStreamUsingDeviceTts = false
        activeStreamEnqueuedAny = false
        activeStreamFinalized = false
        lastDeviceUtteranceId = null
        geminiTtsPlayer.stop()
        runCatching { textToSpeech?.stop() }
        if (hadAudio) {
            lastSpeechStoppedAtMs = SystemClock.elapsedRealtime()
        }
        if (notifyListener && current != null && !isReleased) {
            dispatchTtsFinished(current)
        }
    }

    private fun stripMarkdownForSpeech(raw: String): String = raw
        .replace(Regex("```[\\s\\S]*?```"), " ")
        .replace(Regex("!\\[[^\\]]*]\\([^)]*\\)"), " ")
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
        .replace(Regex("(?m)^#{1,6}\\s+"), "")
        .replace(Regex("(?m)^>\\s*(\\[![A-Z]+])?\\s*"), "")
        .replace(Regex("(?m)^[-*]\\s+\\[[ xX]]\\s+"), "")
        .replace(Regex("(?m)^[-*]\\s+"), "")
        .replace(Regex("[*_~`|]+"), " ")
        .replace("🌙", "")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun destroyRecognizer() {
        val current = speechRecognizer
        speechRecognizer = null
        if (current != null) {
            runCatching { current.cancel() }
            runCatching { current.destroy() }
            lastRecognizerDestroyedAtMs = SystemClock.elapsedRealtime()
        }
    }

    fun release() {
        mainHandler.post {
            isReleased = true
            recognitionSessionId++
            cancelPendingStart()
            cancelReadyWatchdog()
            mainHandler.removeCallbacks(fallbackFinalizeRunnable)
            pendingSpeech = null
            geminiTtsPlayer.release()
            destroyRecognizer()
            runCatching {
                textToSpeech?.stop()
                textToSpeech?.shutdown()
            }
            textToSpeech = null
        }
    }
}
