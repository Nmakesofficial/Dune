package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import com.example.data.GeminiAiService
import com.example.data.GeminiRateLimiterRegistry
import com.example.model.VoicePace
import com.example.model.VoicePreset
import com.example.security.AppLog
import com.example.security.CrashlyticsReporter
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Low-latency streaming neural Text-to-Speech player powered by Firebase AI Logic
 * (`gemini-3.8-flash-lite-tts`).
 *
 * Upgrades for near-real-time conversation:
 * - Caches [GenerativeModel] instances per locale instead of rebuilding every turn.
 * - Uses `generateContentStream()` and feeds PCM chunks directly into a low-latency [AudioTrack]
 *   so speech begins the moment the first audio bytes arrive.
 * - Supports pipelined sentence queues: while sentence N plays, sentence N+1 streams from the
 *   network into a bounded channel so playback transitions with zero dead air.
 * - Falls back immediately to on-device TTS if first-audio latency exceeds [FIRST_CHUNK_TIMEOUT_MS].
 */
class GeminiTtsPlayer(context: Context) {

    companion object {
        private const val TAG = "GeminiTtsPlayer"
        private const val FIRST_CHUNK_TIMEOUT_MS = 4_500L
        private const val TTS_SEGMENT_TIMEOUT_MS = 16_000L
        private const val DEFAULT_PCM_SAMPLE_RATE = 24_000
        private const val MAX_TTS_CHARS = 900
    }

    private sealed interface AudioStreamPacket {
        data class Chunk(val mimeType: String, val bytes: ByteArray) : AudioStreamPacket
        data class Failed(val error: Throwable) : AudioStreamPacket
    }

    private class PendingSegment(
        val text: String,
        val producerJob: Job,
        val packetChannel: Channel<AudioStreamPacket>
    ) {
        fun cancel() {
            producerJob.cancel()
            packetChannel.close()
        }
    }

    private val appContext = context.applicationContext ?: context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioLock = Any()
    private val modelCache = ConcurrentHashMap<String, GenerativeModel>()

    private var activeJob: Job? = null
    private var streamQueueChannel: Channel<PendingSegment>? = null
    private val activeProducerJobs = ConcurrentHashMap.newKeySet<Job>()
    @Volatile private var activeSessionId = 0L
    @Volatile private var stopRequested = false
    @Volatile private var activeTrack: AudioTrack? = null
    @Volatile private var activeMediaPlayer: MediaPlayer? = null
    @Volatile private var activeMediaLatch: CompletableDeferred<Unit>? = null

    @OptIn(PublicPreviewAPI::class)
    private fun getOrCreateModel(ttsLocale: String): GenerativeModel =
        modelCache.getOrPut(ttsLocale) {
            Firebase.ai.generativeModel(
                modelName = GeminiAiService.MODEL_TTS,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(
                        voice = Voice("Kore"),
                        languageCode = ttsLocale
                    )
                }
            )
        }

    private fun resolveToneCue(preset: VoicePreset, pace: VoicePace): String {
        val baseCue = when (preset) {
            VoicePreset.WARM -> "warm, friendly, natural"
            VoicePreset.CLEAR -> "crisp, articulate, balanced"
            VoicePreset.CALM -> "calm, soothing, gentle"
            VoicePreset.DEEP -> "deep, steady, grounded"
        }
        val paceCue = when (pace) {
            VoicePace.SLOW -> "slow, unhurried pace"
            VoicePace.NORMAL -> "natural conversational pace"
            VoicePace.FAST -> "brisk, lively pace"
        }
        return "$baseCue, $paceCue"
    }

    private fun resolveTtsLocale(languageTag: String): String = when {
        languageTag.startsWith("ar", ignoreCase = true) -> "ar-XA"
        languageTag.startsWith("zh", ignoreCase = true) -> "cmn-CN"
        languageTag.isBlank() -> "en-US"
        else -> languageTag
    }

    /**
     * Opens a pipelined multi-sentence TTS playback session. Call [enqueueSegment] as each
     * sentence finishes streaming from the LLM, then [closeStreamSession] once generation ends.
     */
    fun beginStreamSession(
        languageTag: String,
        preset: VoicePreset,
        pace: VoicePace = VoicePace.NORMAL,
        onComplete: () -> Unit,
        onFallbackToDeviceTts: (remainingText: String) -> Unit
    ) {
        stop()
        stopRequested = false
        val sessionId = ++activeSessionId
        val queue = Channel<PendingSegment>(capacity = Channel.UNLIMITED)
        streamQueueChannel = queue

        activeJob = scope.launch {
            val bufferedForFallback = mutableListOf<String>()
            var activeSegmentText = ""
            try {
                for (segment in queue) {
                    if (stopRequested || sessionId != activeSessionId || !isActive) {
                        segment.cancel()
                        break
                    }
                    activeSegmentText = segment.text
                    val playedAny = playPacketChannel(segment.packetChannel, isFirstRequired = true)
                    if (!playedAny && !stopRequested && sessionId == activeSessionId && isActive) {
                        segment.cancel()
                        // Drain remaining queued texts so device TTS picks up seamlessly
                        bufferedForFallback.add(segment.text)
                        while (true) {
                            val next = queue.tryReceive().getOrNull() ?: break
                            next.cancel()
                            bufferedForFallback.add(next.text)
                        }
                        val combined = bufferedForFallback.joinToString(" ").trim()
                        withContext(Dispatchers.Main) {
                            if (!stopRequested && sessionId == activeSessionId) {
                                onFallbackToDeviceTts(combined)
                            }
                        }
                        return@launch
                    }
                    activeSegmentText = ""
                }
                if (!stopRequested && sessionId == activeSessionId && isActive) {
                    withContext(Dispatchers.Main) {
                        if (!stopRequested && sessionId == activeSessionId) {
                            onComplete()
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e(TAG, "Streaming Gemini TTS failed; falling back to device TTS", e)
                CrashlyticsReporter.recordNonFatal("gemini_tts_stream", e)
                if (!stopRequested && sessionId == activeSessionId && isActive) {
                    if (activeSegmentText.isNotBlank()) bufferedForFallback.add(activeSegmentText)
                    while (true) {
                        val next = queue.tryReceive().getOrNull() ?: break
                        next.cancel()
                        bufferedForFallback.add(next.text)
                    }
                    val combined = bufferedForFallback.joinToString(" ").trim()
                    withContext(Dispatchers.Main) {
                        if (!stopRequested && sessionId == activeSessionId) {
                            onFallbackToDeviceTts(combined)
                        }
                    }
                }
            } finally {
                queue.close()
                if (streamQueueChannel === queue) {
                    streamQueueChannel = null
                }
            }
        }
    }

    /**
     * Immediately begins prefetching/streaming neural audio for a sentence in the background
     * while earlier sentences play through [AudioTrack].
     */
    fun enqueueSegment(
        text: String,
        languageTag: String,
        preset: VoicePreset,
        pace: VoicePace = VoicePace.NORMAL
    ): Boolean {
        val queue = streamQueueChannel ?: return false
        val clipped = text.trim().take(MAX_TTS_CHARS)
        if (clipped.isEmpty()) return true
        val ttsLocale = resolveTtsLocale(languageTag)
        val toneCue = resolveToneCue(preset, pace)
        val segment = startSegmentFetch(clipped, ttsLocale, toneCue)
        val accepted = queue.trySend(segment).isSuccess
        if (!accepted) segment.cancel()
        return accepted
    }

    fun closeStreamSession() {
        streamQueueChannel?.close()
    }

    /**
     * Single-utterance streaming neural TTS (used for Paper reader and voice preview).
     */
    fun speak(
        text: String,
        languageTag: String,
        preset: VoicePreset,
        pace: VoicePace = VoicePace.NORMAL,
        onComplete: () -> Unit,
        onFallbackToDeviceTts: (reason: String) -> Unit
    ) {
        val clipped = text.trim().take(MAX_TTS_CHARS)
        if (clipped.isEmpty()) {
            onComplete()
            return
        }
        beginStreamSession(
            languageTag = languageTag,
            preset = preset,
            pace = pace,
            onComplete = onComplete,
            onFallbackToDeviceTts = { onFallbackToDeviceTts("Neural TTS unavailable") }
        )
        enqueueSegment(clipped, languageTag, preset, pace)
        closeStreamSession()
    }

    @OptIn(PublicPreviewAPI::class)
    private fun startSegmentFetch(
        clipped: String,
        ttsLocale: String,
        toneCue: String
    ): PendingSegment {
        val sessionId = activeSessionId
        val packetChannel = Channel<AudioStreamPacket>(capacity = 32)
        val producerJob = scope.launch(Dispatchers.IO) {
            try {
                if (stopRequested || sessionId != activeSessionId) return@launch
                GeminiRateLimiterRegistry.getInstance(appContext).acquireOrThrow(
                    GeminiRateLimiterRegistry.currentUserKey()
                )
                if (stopRequested || sessionId != activeSessionId) return@launch
                val model = getOrCreateModel(ttsLocale)
                val request = content {
                    text(
                        text = clipped,
                        speechMetadata = SpeechMetadata(style = toneCue)
                    )
                }
                withTimeout(TTS_SEGMENT_TIMEOUT_MS) {
                    model.generateContentStream(request).collect { response ->
                        if (stopRequested || sessionId != activeSessionId || !isActive) return@collect
                        val audioParts = response.candidates.firstOrNull()
                            ?.content?.parts?.filterIsInstance<InlineDataPart>()
                            .orEmpty()
                        for (part in audioParts) {
                            if (part.mimeType.startsWith("audio/", ignoreCase = true) && part.inlineData.isNotEmpty()) {
                                packetChannel.send(AudioStreamPacket.Chunk(part.mimeType, part.inlineData))
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                packetChannel.trySend(AudioStreamPacket.Failed(e))
            } finally {
                packetChannel.close()
            }
        }
        activeProducerJobs.add(producerJob)
        producerJob.invokeOnCompletion { activeProducerJobs.remove(producerJob) }
        return PendingSegment(clipped, producerJob, packetChannel)
    }

    private suspend fun playPacketChannel(
        packetChannel: Channel<AudioStreamPacket>,
        isFirstRequired: Boolean
    ): Boolean {
        val firstPacket = runCatching {
            withTimeout(FIRST_CHUNK_TIMEOUT_MS) {
                packetChannel.receiveCatching().getOrNull()
            }
        }.getOrNull() ?: return false

        if (firstPacket is AudioStreamPacket.Failed) {
            throw firstPacket.error
        }
        val firstChunk = firstPacket as AudioStreamPacket.Chunk
        val mime = firstChunk.mimeType.lowercase()

        return if (mime.contains("pcm") || mime.contains("l16")) {
            val sampleRate = parseSampleRate(mime) ?: DEFAULT_PCM_SAMPLE_RATE
            streamPcmPackets(firstChunk.bytes, packetChannel, sampleRate)
        } else {
            val baos = ByteArrayOutputStream(firstChunk.bytes.size * 4)
            baos.write(firstChunk.bytes)
            for (pkt in packetChannel) {
                if (stopRequested) break
                if (pkt is AudioStreamPacket.Chunk) baos.write(pkt.bytes)
                if (pkt is AudioStreamPacket.Failed) break
            }
            if (stopRequested) {
                isFirstRequired
            } else {
                playContainerAudio(baos.toByteArray(), mime)
            }
        }
    }

    private suspend fun streamPcmPackets(
        firstBytes: ByteArray,
        packetChannel: Channel<AudioStreamPacket>,
        sampleRate: Int
    ): Boolean {
        if (stopRequested) return true
        if (firstBytes.isEmpty()) return false
        val safeRate = sampleRate.coerceIn(8_000, 48_000)
        val rawMinBuf = runCatching {
            AudioTrack.getMinBufferSize(
                safeRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
        }.getOrDefault(-1)
        // Use a comfortable ~250ms PCM buffer so real devices and emulators never underrun or fail init.
        val minBuf = if (rawMinBuf > 0) {
            maxOf(rawMinBuf * 2, (safeRate / 4) * 2)
        } else {
            maxOf((safeRate / 4) * 2, 8192)
        }
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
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
        }.getOrElse { e ->
            AppLog.w(TAG, "AudioTrack creation failed: ${e.message}")
            return false
        }

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            AppLog.w(TAG, "AudioTrack failed to initialize (state=${track.state}, rate=$safeRate)")
            runCatching { track.release() }
            return false
        }
        synchronized(audioLock) {
            if (stopRequested) {
                runCatching { track.release() }
                return true
            }
            activeTrack = track
        }
        var totalBytesWritten = 0L
        try {
            runCatching { track.play() }.onFailure { e ->
                AppLog.w(TAG, "AudioTrack.play() failed: ${e.message}")
                return false
            }
            totalBytesWritten += writePcmToTrack(track, firstBytes, minBuf)
            for (pkt in packetChannel) {
                if (stopRequested || activeTrack !== track) break
                when (pkt) {
                    is AudioStreamPacket.Chunk -> totalBytesWritten += writePcmToTrack(track, pkt.bytes, minBuf)
                    is AudioStreamPacket.Failed -> {
                        AppLog.w(TAG, "Mid-stream TTS chunk failed: ${pkt.error.message}")
                        break
                    }
                }
            }
            if (!stopRequested && activeTrack === track && totalBytesWritten > 0L) {
                // Drain remaining buffered PCM before releasing so short spoken replies are never cut off.
                val totalFrames = (totalBytesWritten / 2L).coerceAtLeast(0L)
                val maxDrainWaitMs = ((totalFrames * 1000L) / safeRate).coerceIn(250L, 4_000L) + 350L
                val deadline = System.currentTimeMillis() + maxDrainWaitMs
                while (!stopRequested && activeTrack === track && System.currentTimeMillis() < deadline) {
                    val head = runCatching { track.playbackHeadPosition.toLong() and 0xFFFFFFFFL }.getOrDefault(totalFrames)
                    if (head >= totalFrames) break
                    kotlinx.coroutines.delay(25L)
                }
                runCatching { track.stop() }
            }
            return stopRequested || totalBytesWritten > 0L
        } finally {
            synchronized(audioLock) {
                if (activeTrack === track) activeTrack = null
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    private fun writePcmToTrack(track: AudioTrack, bytes: ByteArray, chunkSize: Int): Long {
        var offset = 0
        var totalWritten = 0L
        while (offset < bytes.size && !stopRequested && activeTrack === track) {
            val len = (bytes.size - offset).coerceAtMost(chunkSize)
            val written = runCatching { track.write(bytes, offset, len) }.getOrDefault(-1)
            if (written <= 0) break
            offset += written
            totalWritten += written
        }
        return totalWritten
    }

    private fun parseSampleRate(mimeType: String): Int? =
        Regex("rate=(\\d+)").find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?.takeIf { it in 8_000..48_000 }

    private suspend fun playContainerAudio(bytes: ByteArray, mimeType: String): Boolean {
        if (stopRequested) return true
        if (bytes.isEmpty()) return false
        val ext = when {
            mimeType.contains("wav") -> "wav"
            mimeType.contains("mpeg") || mimeType.contains("mp3") -> "mp3"
            mimeType.contains("ogg") -> "ogg"
            else -> "audio"
        }
        val tmp = File(appContext.cacheDir, "dune_tts_tmp.$ext")
        runCatching { FileOutputStream(tmp).use { it.write(bytes) } }.onFailure { return false }
        val latch = CompletableDeferred<Unit>()
        val player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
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
            return false
        }
        synchronized(audioLock) {
            if (stopRequested) {
                runCatching { player.release() }
                runCatching { tmp.delete() }
                return true
            }
            activeMediaPlayer = player
            activeMediaLatch = latch
        }
        try {
            runCatching { player.start() }.onFailure { return false }
            latch.await()
            return true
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
        activeSessionId++
        streamQueueChannel?.let { ch ->
            while (true) {
                val seg = ch.tryReceive().getOrNull() ?: break
                seg.cancel()
            }
            ch.close()
        }
        streamQueueChannel = null
        activeJob?.cancel()
        activeJob = null
        activeProducerJobs.toList().forEach { it.cancel() }
        activeProducerJobs.clear()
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
