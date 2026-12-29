package com.example.voice

/**
 * Pure retry, cooldown, and turn-lifecycle policy for hands-free continuous voice conversations.
 *
 * Keeps multi-turn conversations alive across natural quiet pauses and transient Android
 * SpeechRecognizer busy/audio errors, while still terminating cleanly on permanent failures
 * (missing permission, unavailable service) or repeated unrecoverable errors.
 */
class VoiceLoopPolicy(
    val maxSilenceRetries: Int = DEFAULT_MAX_SILENCE_RETRIES,
    val maxErrorRetries: Int = DEFAULT_MAX_ERROR_RETRIES,
    private val errorBackoffMs: List<Long> = DEFAULT_ERROR_BACKOFF_MS
) {
    sealed interface Decision {
        data class ResumeListening(val delayMs: Long) : Decision
        data object PauseToIdle : Decision
        data object StopWithError : Decision
    }

    var consecutiveSilenceCount: Int = 0
        private set

    var consecutiveErrorCount: Int = 0
        private set

    fun reset() {
        consecutiveSilenceCount = 0
        consecutiveErrorCount = 0
    }

    fun onSilenceTimeout(baseDelayMs: Long = DEFAULT_SILENCE_RESUME_DELAY_MS): Decision {
        consecutiveSilenceCount++
        return if (consecutiveSilenceCount > maxSilenceRetries) {
            Decision.PauseToIdle
        } else {
            Decision.ResumeListening(baseDelayMs.coerceAtLeast(150L))
        }
    }

    fun onTransientRecognizerError(): Decision {
        consecutiveErrorCount++
        if (consecutiveErrorCount > maxErrorRetries) {
            return Decision.StopWithError
        }
        val idx = (consecutiveErrorCount - 1).coerceIn(0, errorBackoffMs.lastIndex)
        return Decision.ResumeListening(errorBackoffMs[idx])
    }

    fun shouldAcceptPartial(hasActiveTurn: Boolean, isVoiceModeOpen: Boolean): Boolean =
        isVoiceModeOpen && !hasActiveTurn

    fun shouldAcceptFinal(
        transcript: String,
        activeTurnTag: String?,
        lastAcceptedTranscript: String?,
        lastAcceptedAtMs: Long,
        nowMs: Long
    ): Boolean {
        val clean = transcript.trim()
        if (clean.isEmpty()) return false
        // Guard against duplicate onFinalResult fired right after manual partial send
        // or back-to-back identical callbacks from Android Speech Services.
        if (
            activeTurnTag != null &&
            lastAcceptedTranscript != null &&
            clean.equals(lastAcceptedTranscript, ignoreCase = true) &&
            (nowMs - lastAcceptedAtMs) in 0L..DUPLICATE_FINAL_WINDOW_MS
        ) {
            return false
        }
        return true
    }

    fun shouldAutoResumeAfterTts(
        finishedId: String?,
        activeTurnTag: String?,
        isVoiceModeOpen: Boolean,
        isSpeakingState: Boolean,
        canListen: Boolean
    ): Boolean {
        if (!isVoiceModeOpen || !canListen) return false
        val completedActiveTurn = finishedId != null && activeTurnTag != null && finishedId == activeTurnTag
        val clearedSpeaking = finishedId == null && isSpeakingState
        return completedActiveTurn || clearedSpeaking
    }

    companion object {
        const val DEFAULT_MAX_SILENCE_RETRIES = 20
        const val DEFAULT_MAX_ERROR_RETRIES = 5
        const val DEFAULT_POST_TTS_RESUME_DELAY_MS = 320L
        const val DEFAULT_SILENCE_RESUME_DELAY_MS = 300L
        const val DUPLICATE_FINAL_WINDOW_MS = 1_500L
        val DEFAULT_ERROR_BACKOFF_MS = listOf(350L, 650L, 1_050L, 1_500L, 2_200L)
    }
}
