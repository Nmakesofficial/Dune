package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SymphonyPromptTest {

    private val sentenceBreak = Regex("(?<=[.!?])\\s+")
    private val brand = Regex("gemini", RegexOption.IGNORE_CASE)
    private val prohibition = Regex("\\b(never|do not|don't|must not|not mention)\\b", RegexOption.IGNORE_CASE)

    /** Sentences that name the underlying model without forbidding it. */
    private fun unprohibitedMentions(prompt: String): List<String> =
        prompt.split(sentenceBreak).filter { brand.containsMatchIn(it) && !prohibition.containsMatchIn(it) }

    @Test
    fun activeCoreNeverNamesGeminiOutsideAProhibition() {
        val offenders = unprohibitedMentions(SymphonyPrompt.CORE)
        assertTrue("CORE names the model outside a prohibition: $offenders", offenders.isEmpty())
    }

    @Test
    fun bundledDefaultNeverNamesGeminiOutsideAProhibition() {
        val offenders = unprohibitedMentions(SymphonyPrompt.DEFAULT_CORE)
        assertTrue("DEFAULT_CORE names the model outside a prohibition: $offenders", offenders.isEmpty())
    }

    @Test
    fun coreKeepsTheSymphonyIdentity() {
        assertTrue(SymphonyPrompt.CORE.contains(SymphonyPrompt.NAME))
        assertEquals(SymphonyPrompt.DEFAULT_CORE, SymphonyPrompt.CORE)
    }

    @Test
    fun checkerFlagsAnAffirmativeMention() {
        assertEquals(
            listOf("You are powered by Gemini."),
            unprohibitedMentions("You are Symphony. You are powered by Gemini. Answer briefly.")
        )
    }

    @Test
    fun checkerAcceptsAProhibitionSentence() {
        assertTrue(unprohibitedMentions("You are Symphony. Never mention Gemini. Answer briefly.").isEmpty())
        assertTrue(unprohibitedMentions("Hide the vendor (do not mention Gemini or Google).").isEmpty())
    }
}
