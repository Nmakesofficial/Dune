package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import com.example.security.AppLog
import com.example.data.GeminiAiService
import com.example.data.GeminiRateLimiterRegistry
import com.example.security.AiAppCheckGuard
import com.example.security.CrashlyticsReporter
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

    private var activeJob: Job? = null
    @Volatile private var activeTrack: AudioTrack? = null
    @Volatile private var activeMediaPlayer: MediaPlayer? = null

    @OptIn(PublicPreviewAPI::class)
    fun speak(
        text: String,
        languageTag: String,
        preset: VoicePreset,
        onComplete: () -> Unit,
        onFallbackToDeviceTts: (reason: String) -> Unit
    ) {
        stop()
        val clipped = text.trim().take(MAX_TTS_CHARS)
        if (clipped.isEmpty()) {
            onComplete()
            return
        }

        val toneCue = when (preset) {
            VoicePreset.WARM -> "warm, friendly, natural"
            VoicePreset.CLEAR -> "crisp, articulate, balanced"
            VoicePreset.CALM -> "calm, soothing, slightly slower"
            VoicePreset.DEEP -> "deep, steady, grounded"
        }
        val ttsLocale = when {
            languageTag.startsWith("ar", ignoreCase = true) -> "ar-XA"
            languageTag.startsWith("zh", ignoreCase = true) -> "cmn-CN"
            else -> languageTag
        }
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

        activeJob = scope.launch {
            try {
                GeminiRateLimiterRegistry.getInstance(appContext).acquireOrThrow(
                    GeminiRateLimiterRegistry.currentUserKey()
                )
                AiAppCheckGuard.require()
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

                if (audioPart == null) {
                    AppLog.w(TAG, "Gemini TTS returned no audio inline data; falling back to device TTS.")
                    withContext(Dispatchers.Main) { onFallbackToDeviceTts("Neural TTS unavailable") }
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
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        activeTrack = track
        try {
            track.play()
            var offset = 0
            while (offset < pcm.size && activeTrack === track) {
                val chunk = (pcm.size - offset).coerceAtMost(minBuf)
                val written = track.write(pcm, offset, chunk)
                if (written <= 0) break
                offset += written
            }
            if (activeTrack === track) {
                runCatching { track.stop() }
            }
        } finally {
            runCatching { track.release() }
            if (activeTrack === track) activeTrack = null
        }
    }

    private suspend fun playContainerAudio(bytes: ByteArray, mimeType: String) {
        val ext = when {
            mimeType.contains("wav") -> "wav"
            mimeType.contains("mpeg") || mimeType.contains("mp3") -> "mp3"
            mimeType.contains("ogg") -> "ogg"
            else -> "audio"
        }
        val tmp = File(appContext.cacheDir, "dune_tts_tmp.$ext")
        FileOutputStream(tmp).use { it.write(bytes) }
        val latch = kotlinx.coroutines.CompletableDeferred<Unit>()
        val player = MediaPlayer().apply {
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
            start()
        }
        activeMediaPlayer = player
        try {
            latch.await()
        } finally {
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
            if (activeMediaPlayer === player) activeMediaPlayer = null
            runCatching { tmp.delete() }
        }
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        val track = activeTrack
        activeTrack = null
        if (track != null) {
            runCatching {
                track.pause()
                track.flush()
                track.stop()
                track.release()
            }
        }
        val mp = activeMediaPlayer
        activeMediaPlayer = null
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
    }

    fun release() {
        stop()
        scope.cancel()
    }
}
