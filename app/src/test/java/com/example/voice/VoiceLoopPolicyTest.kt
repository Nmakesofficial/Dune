package com.example.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLoopPolicyTest {

    @Test
    fun multiTurnConversation_resumesAcrossManyTurnsAndDeduplicatesRapidFinals() {
        val policy = VoiceLoopPolicy()
        var now = 10_000L

        // Simulate 10 consecutive voice turns with TTS completion + auto-resume
        for (turn in 1..10) {
            val transcript = "Turn $turn question"
            val tag = "voice_turn_$turn"

            // Accepts fresh utterance
            assertTrue(
                policy.shouldAcceptFinal(
                    transcript = transcript,
                    activeTurnTag = null,
                    lastAcceptedTranscript = if (turn > 1) "Turn ${turn - 1} question" else null,
                    lastAcceptedAtMs = now - 3_000L,
                    nowMs = now
                )
            )
            // Duplicate identical final right after dispatch is blocked
            assertFalse(
                policy.shouldAcceptFinal(
                    transcript = transcript,
                    activeTurnTag = tag,
                    lastAcceptedTranscript = transcript,
                    lastAcceptedAtMs = now,
                    nowMs = now + 200L
                )
            )
            // Stale partial while turn is processing/speaking is ignored
            assertFalse(policy.shouldAcceptPartial(hasActiveTurn = true, isVoiceModeOpen = true))

            // When user says something DIFFERENT (barge-in), it is accepted immediately
            assertTrue(
                policy.shouldAcceptFinal(
                    transcript = "Interrupting turn $turn",
                    activeTurnTag = tag,
                    lastAcceptedTranscript = transcript,
                    lastAcceptedAtMs = now,
                    nowMs = now + 400L
                )
            )

            // When TTS completes for active turn, auto-resume listening for next turn
            assertTrue(
                policy.shouldAutoResumeAfterTts(
                    finishedId = tag,
                    activeTurnTag = tag,
                    isVoiceModeOpen = true,
                    isSpeakingState = true,
                    canListen = true
                )
            )

            // Once idle/listening again, partial transcripts are accepted
            assertTrue(policy.shouldAcceptPartial(hasActiveTurn = false, isVoiceModeOpen = true))
            now += 5_000L
        }
    }

    @Test
    fun silenceAndErrorRetries_keepLoopAliveThenTerminateCleanly() {
        val policy = VoiceLoopPolicy(maxSilenceRetries = 3, maxErrorRetries = 3)

        assertTrue(policy.onSilenceTimeout(300L) is VoiceLoopPolicy.Decision.ResumeListening)
        assertTrue(policy.onSilenceTimeout(300L) is VoiceLoopPolicy.Decision.ResumeListening)
        assertTrue(policy.onSilenceTimeout(300L) is VoiceLoopPolicy.Decision.ResumeListening)
        assertEquals(VoiceLoopPolicy.Decision.PauseToIdle, policy.onSilenceTimeout(300L))

        policy.reset()
        assertEquals(0, policy.consecutiveSilenceCount)

        val e1 = policy.onTransientRecognizerError() as VoiceLoopPolicy.Decision.ResumeListening
        val e2 = policy.onTransientRecognizerError() as VoiceLoopPolicy.Decision.ResumeListening
        val e3 = policy.onTransientRecognizerError() as VoiceLoopPolicy.Decision.ResumeListening
        assertTrue(e1.delayMs < e2.delayMs && e2.delayMs < e3.delayMs)
        assertEquals(VoiceLoopPolicy.Decision.StopWithError, policy.onTransientRecognizerError())
    }

    @Test
    fun ttsAutoResume_handlesNullStopWhileSpeakingAndRespectsClosedOverlay() {
        val policy = VoiceLoopPolicy()
        assertTrue(
            policy.shouldAutoResumeAfterTts(
                finishedId = null,
                activeTurnTag = null,
                isVoiceModeOpen = true,
                isSpeakingState = true,
                canListen = true
            )
        )
        assertFalse(
            policy.shouldAutoResumeAfterTts(
                finishedId = "voice_turn_1",
                activeTurnTag = "voice_turn_1",
                isVoiceModeOpen = false,
                isSpeakingState = true,
                canListen = true
            )
        )
        assertFalse(
            policy.shouldAutoResumeAfterTts(
                finishedId = "old_turn",
                activeTurnTag = "new_turn",
                isVoiceModeOpen = true,
                isSpeakingState = false,
                canListen = true
            )
        )
    }

    @Test
    fun voiceSentenceStreamer_handlesMultipleSequentialTurnsWithoutCrossTurnLeak() {
        val streamer = VoiceSentenceStreamer()

        val turn1 = streamer.flush("Hello! How can I help you today?")
        assertEquals(listOf("Hello! How can I help you today?"), turn1)

        streamer.reset()
        val turn2Part1 = streamer.push("مرحباً بك في المحادثة المستمرة. ")
        val turn2Tail = streamer.flush("مرحباً بك في المحادثة المستمرة. هل تريد البحث في عدة مواقع؟")
        assertTrue(turn2Part1.isNotEmpty())
        assertTrue(turn2Tail.any { it.contains("مواقع") })

        streamer.reset()
        val turn3 = streamer.flush("Third turn works cleanly.")
        assertEquals(listOf("Third turn works cleanly."), turn3)
    }
}
