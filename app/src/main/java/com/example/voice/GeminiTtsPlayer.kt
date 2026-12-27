package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import com.example.security.AppLog
import com.example.data.GeminiAiService
import com.example.data.GeminiRateLimiterRegistry
import com.example.security.CrashlyticsReporter
import com.example.model.VoicePace
import com.example.model.VoicePreset
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.SpeechMetadata
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream

/**
 * Neural Text-to-Speech player powered by Firebase AI Logic (`gemini-3.8-flash-lite-tts`).
 *
 * Synthesizes expressive speech audio via Gemini and plays raw PCM (24 kHz 16-bit mono)
 * through [AudioTrack] or container audio (WAV/MP3/OGG) through [MediaPlayer].
 * If neural TTS fails (e.g., offline or unsupported audio part), notifies [onFallbackToDeviceTts]
 * so the caller can gracefully speak via Android's installed [android.speech.tts.TextToSpeech].
 */
class GeminiTtsPlayer(context: Context) {

    companion object {
        private const val TAG = "GeminiTtsPlayer"
        private const val TTS_TIMEOUT_MS = 18_000L
        private const val DEFAULT_PCM_SAMPLE_RATE = 24_000
        private const val MAX_TTS_CHARS = 900
    }

    private val appContext = context.applicationContext ?: context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioLock = Any()

    private var activeJob: Job? = null
    @Volatile private var stopRequested = false
    @Volatile private var activeTrack: AudioTrack? = null
    @Volatile private var activeMediaPlayer: MediaPlayer? = null
    @Volatile private var activeMediaLatch: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    @OptIn(PublicPreviewAPI::class)
    fun speak(
        text: String,
        languageTag: String,
        preset: VoicePreset,
        pace: VoicePace = VoicePace.NORMAL,
        onComplete: () -> Unit,
        onFallbackToDeviceTts: (reason: String) -> Unit
    ) {
        stop()
        val clipped = text.trim().take(MAX_TTS_CHARS)
        if (clipped.isEmpty()) {
            onComplete()
            return
        }

        val baseCue = when (preset) {
            VoicePreset.WARM -> "warm, friendly, natural"
            VoicePreset.CLEAR -> "crisp, articulate, balanced"
            VoicePreset.CALM -> "calm, soothing, gentle"
            VoicePreset.DEEP -> "deep, steady, grounded"
        }
        val paceCue = when (pace) {
            VoicePace.SLOW -> "slow, unhurried pace"
            VoicePace.NORMAL -> "natural pace"
            VoicePace.FAST -> "brisk, lively pace"
        }
        val toneCue = "$baseCue, $paceCue"
        val ttsLocale = when {
            languageTag.startsWith("ar", ignoreCase = true) -> "ar-XA"
            languageTag.startsWith("zh", ignoreCase = true) -> "cmn-CN"
            else -> languageTag
        }
        stopRequested = false
        activeJob = scope.launch {
            try {
                val requestModel = Firebase.ai.generativeModel(
                    modelName = GeminiAiService.MODEL_TTS,
                    generationConfig = generationConfig {
                        responseModalities = listOf(ResponseModality.AUDIO)
                        speechConfig = SpeechConfig(
                            voice = Voice("Kore"),
                            languageCode = ttsLocale
                        )
                    }
                )
                GeminiRateLimiterRegistry.getInstance(appContext).acquireOrThrow(
                    GeminiRateLimiterRegistry.currentUserKey()
                )
                val audioPart = withTimeout(TTS_TIMEOUT_MS) {
                    val response = requestModel.generateContent(
                        content {
                            text(
                                text = clipped,
                                speechMetadata = SpeechMetadata(style = toneCue)
                            )
                        }
                    )
                    response.candidates.firstOrNull()
                        ?.content?.parts?.filterIsInstance<InlineDataPart>()
                        ?.firstOrNull { it.mimeType.startsWith("audio/", ignoreCase = true) && it.inlineData.isNotEmpty() }
                }

                if (stopRequested || !isActive) return@launch
                if (audioPart == null) {
                    AppLog.w(TAG, "Gemini TTS returned no audio inline data; falling back to device TTS.")
                    withContext(Dispatchers.Main) { runCatching { onFallbackToDeviceTts("Neural TTS unavailable") } }
                    return@launch
                }

                val mime = audioPart.mimeType.lowercase()
                if (mime.contains("pcm") || mime.contains("l16")) {
                    val sampleRate = parseSampleRate(mime) ?: DEFAULT_PCM_SAMPLE_RATE
                    playPcmBytes(audioPart.inlineData, sampleRate)
                } else {
                    playContainerAudio(audioPart.inlineData, mime)
                }

                if (isActive) {
                    withContext(Dispatchers.Main) { onComplete() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e(TAG, "Gemini neural TTS (${GeminiAiService.MODEL_TTS}) failed; falling back to device TTS", e)
                CrashlyticsReporter.recordNonFatal("gemini_tts", e)
                if (isActive) {
                    withContext(Dispatchers.Main) {
                        onFallbackToDeviceTts("Neural TTS unavailable")
                    }
                }
            }
        }
    }

    private fun parseSampleRate(mimeType: String): Int? =
        Regex("rate=(\\d+)").find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?.takeIf { it in 8_000..48_000 }

    private fun playPcmBytes(pcm: ByteArray, sampleRate: Int) {
        if (stopRequested || pcm.isEmpty()) return
        val safeRate = sampleRate.coerceIn(8_000, 48_000)
        val rawMinBuf = runCatching {
            AudioTrack.getMinBufferSize(
                safeRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
        }.getOrDefault(-1)
        val minBuf = if (rawMinBuf > 0) rawMinBuf.coerceAtLeast(4096) else maxOf((safeRate / 10) * 2, 4096)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(safeRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return
        }
        synchronized(audioLock) {
            if (stopRequested) {
                runCatching { track.release() }
                return
            }
            activeTrack = track
        }
        try {
            runCatching { track.play() }.onFailure { return }
            var offset = 0
            while (offset < pcm.size && !stopRequested && activeTrack === track) {
                val chunk = (pcm.size - offset).coerceAtMost(minBuf)
                val written = runCatching { track.write(pcm, offset, chunk) }.getOrDefault(-1)
                if (written <= 0) break
                offset += written
            }
            if (!stopRequested && activeTrack === track) {
                runCatching { track.stop() }
            }
        } finally {
            synchronized(audioLock) {
                if (activeTrack === track) {
                    activeTrack = null
                }
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    private suspend fun playContainerAudio(bytes: ByteArray, mimeType: String) {
        if (stopRequested || bytes.isEmpty()) return
        val ext = when {
            mimeType.contains("wav") -> "wav"
            mimeType.contains("mpeg") || mimeType.contains("mp3") -> "mp3"
            mimeType.contains("ogg") -> "ogg"
            else -> "audio"
        }
        val tmp = File(appContext.cacheDir, "dune_tts_tmp.$ext")
        runCatching { FileOutputStream(tmp).use { it.write(bytes) } }.onFailure { return }
        val latch = kotlinx.coroutines.CompletableDeferred<Unit>()
        val player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(tmp.absolutePath)
                setOnCompletionListener { latch.complete(Unit) }
                setOnErrorListener { _, _, _ ->
                    latch.complete(Unit)
                    true
                }
                prepare()
            }
        }.getOrNull() ?: run {
            runCatching { tmp.delete() }
            return
        }
        synchronized(audioLock) {
            if (stopRequested) {
                runCatching { player.release() }
                runCatching { tmp.delete() }
                return
            }
            activeMediaPlayer = player
            activeMediaLatch = latch
        }
        try {
            runCatching { player.start() }.onFailure { return }
            latch.await()
        } finally {
            synchronized(audioLock) {
                if (activeMediaPlayer === player) activeMediaPlayer = null
                if (activeMediaLatch === latch) activeMediaLatch = null
                runCatching {
                    if (player.isPlaying) player.stop()
                }
                runCatching { player.release() }
            }
            runCatching { tmp.delete() }
        }
    }

    fun stop() {
        stopRequested = true
        activeJob?.cancel()
        activeJob = null
        // Pause/stop playback without releasing from the wrong thread; the IO finally block owns release().
        synchronized(audioLock) {
            activeTrack?.let { track ->
                runCatching {
                    if (track.state == AudioTrack.STATE_INITIALIZED) {
                        track.pause()
                        track.flush()
                        track.stop()
                    }
                }
            }
            activeMediaLatch?.complete(Unit)
            activeMediaPlayer?.let { mp ->
                runCatching {
                    if (mp.isPlaying) mp.stop()
                }
            }
        }
    }

    fun release() {
        stop()
        scope.cancel()
    }
}
