package com.example.voice

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var isReleased = false
    private var recognitionSessionId = 0L
    private var pendingSpeech: PendingSpeech? = null
    private var activeUtteranceId: String? = null
    private var lastPartialText: String = ""
    private var stopRequestedByUser: Boolean = false
    private var deliveredFinalForTurn: Boolean = false

    private val fallbackFinalizeRunnable = Runnable {
        if (stopRequestedByUser && !deliveredFinalForTurn) {
            val buffered = lastPartialText.trim()
            stopRequestedByUser = false
            lastPartialText = ""
            if (buffered.isNotEmpty()) {
                deliveredFinalForTurn = true
                onFinalResult(buffered)
            } else {
                onListeningStopped()
            }
        }
    }

    init {
        textToSpeech = runCatching {
            TextToSpeech(appContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    runCatching {
                        textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) = Unit
                            override fun onDone(utteranceId: String?) {
                                mainHandler.post {
                                    if (utteranceId == activeUtteranceId) {
                                        activeUtteranceId = null
                                        onTtsFinished(utteranceId)
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                mainHandler.post {
                                    if (utteranceId == activeUtteranceId) {
                                        activeUtteranceId = null
                                        onTtsFinished(utteranceId)
                                    }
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
                    }
                } else {
                    mainHandler.post {
                        val queued = pendingSpeech
                        pendingSpeech = null
                        if (queued != null) {
                            onTtsFinished(queued.tagId)
                        }
                    }
                }
            }
        }.getOrNull()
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
        mainHandler.post {
            if (isReleased) return@post
            mainHandler.removeCallbacks(fallbackFinalizeRunnable)
            lastPartialText = ""
            stopRequestedByUser = false
            deliveredFinalForTurn = false

            if (!hasRecordAudioPermission()) {
                runCatching { onError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) }
                return@post
            }
            if (!isRecognitionAvailable()) {
                runCatching { onError(SpeechRecognizer.ERROR_CLIENT) }
                return@post
            }
            stopSpeaking(notifyListener = false)
            destroyRecognizer()

            val sessionId = ++recognitionSessionId
            val recognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }.getOrNull()
            if (recognizer == null) {
                runCatching { onError(SpeechRecognizer.ERROR_CLIENT) }
                return@post
            }

            runCatching {
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit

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
                            mainHandler.removeCallbacks(fallbackFinalizeRunnable)
                            runCatching { onAmplitudeChanged(0f) }
                            val buffered = lastPartialText.trim()
                            val wasManualStop = stopRequestedByUser
                            stopRequestedByUser = false
                            lastPartialText = ""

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
                            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                                error == SpeechRecognizer.ERROR_CLIENT ||
                                error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                            ) {
                                destroyRecognizer()
                            }
                            if (!deliveredFinalForTurn) {
                                runCatching { onError(error) }
                            }
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        mainHandler.post {
                            if (isReleased || sessionId != recognitionSessionId) return@post
                            mainHandler.removeCallbacks(fallbackFinalizeRunnable)
                            runCatching { onAmplitudeChanged(0f) }
                            val matches = runCatching {
                                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            }.getOrNull()
                            val best = matches?.firstOrNull()?.trim().orEmpty()
                                .ifBlank { lastPartialText.trim() }
                            stopRequestedByUser = false
                            lastPartialText = ""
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
                return@post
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
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            }

            speechRecognizer = recognizer
            runCatching {
                recognizer.startListening(intent)
            }.onFailure {
                destroyRecognizer()
                runCatching { onError(SpeechRecognizer.ERROR_CLIENT) }
            }
        }
    }

    /**
     * Gracefully stops microphone capture while waiting briefly for [RecognitionListener.onResults]
     * (or rescuing [lastPartialText] via fallback timeout) so transcripts are never dropped.
     */
    fun stopListening() {
        mainHandler.post {
            stopRequestedByUser = true
            onAmplitudeChanged(0f)
            val ran = runCatching {
                speechRecognizer?.stopListening()
            }.isSuccess
            if (ran && speechRecognizer != null) {
                mainHandler.removeCallbacks(fallbackFinalizeRunnable)
                mainHandler.postDelayed(fallbackFinalizeRunnable, 1200L)
            } else {
                fallbackFinalizeRunnable.run()
            }
        }
    }

    fun cancelListening() {
        mainHandler.post {
            recognitionSessionId++
            mainHandler.removeCallbacks(fallbackFinalizeRunnable)
            stopRequestedByUser = false
            lastPartialText = ""
            deliveredFinalForTurn = false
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

    private fun speakWithDeviceTts(
        cleanText: String,
        utteranceId: String,
        languageTag: String,
        preset: VoicePreset,
        pace: VoicePace,
        systemVoiceName: String
    ) {
        if (!ttsReady) {
            pendingSpeech = PendingSpeech(cleanText, utteranceId, languageTag, preset, pace, systemVoiceName)
            return
        }
        val tts = textToSpeech
        if (tts == null) {
            activeUtteranceId = null
            onTtsFinished(utteranceId)
            return
        }
        val targetLocale = Locale.forLanguageTag(languageTag.ifBlank { "en-US" })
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
                val res = tts.setLanguage(targetLocale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    val base = Locale.forLanguageTag(targetLocale.language)
                    val baseRes = tts.setLanguage(base)
                    if (baseRes == TextToSpeech.LANG_MISSING_DATA || baseRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts.setLanguage(Locale.US)
                    }
                }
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
        val current = activeUtteranceId
        activeUtteranceId = null
        geminiTtsPlayer.stop()
        runCatching { textToSpeech?.stop() }
        if (notifyListener && current != null && !isReleased) {
            mainHandler.post {
                if (!isReleased) runCatching { onTtsFinished(current) }
            }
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
        }
    }

    fun release() {
        mainHandler.post {
            isReleased = true
            recognitionSessionId++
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
