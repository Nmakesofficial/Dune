package com.example.data

import com.example.model.ReplyMode
import kotlinx.coroutines.runBlocking
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReplyRouterTest {

    private class Classifier(answer: Pair<String, Boolean>?) {
        var calls = 0
        val classify: suspend (String) -> Pair<String, Boolean>? = {
            calls++
            answer
        }
    }

    private fun route(text: String, classifier: Classifier) =
        runBlocking { ReplyRouter.route(text, classifier.classify) }

    @Test
    fun slashCommandUsesKeywordRulesWithoutCallingAi() {
        val ai = Classifier("CHAT" to false)
        assertEquals(ReplyMode.MARKET to false, route("/stock AAPL", ai))
        assertEquals(0, ai.calls)
    }

    @Test
    fun webCommandSetsWebFlagWithoutCallingAi() {
        val ai = Classifier("MARKET" to false)
        val (_, web) = route("/web latest bitcoin news", ai)
        assertEquals(true, web)
        assertEquals(0, ai.calls)
    }

    @Test
    fun shortMessageSkipsAi() {
        val ai = Classifier("MARKET" to true)
        assertEquals(ReplyMode.CHAT to false, route("hello", ai))
        assertEquals(0, ai.calls)
    }

    @Test
    fun aiModeIsUsedCaseInsensitivelyAndTrimmed() {
        val ai = Classifier(" market " to false)
        assertEquals(ReplyMode.MARKET to false, route("Tell me why the sky looks blue at noon", ai))
        assertEquals(1, ai.calls)
    }

    @Test
    fun aiWebFlagIsPropagated() {
        val ai = Classifier("CHAT" to true)
        assertEquals(ReplyMode.CHAT to true, route("Tell me why the sky looks blue at noon", ai))
    }

    @Test
    fun freeFormNewsQueryDefersWebDecisionToModelTools() {
        val ai = Classifier("CHAT" to false)
        assertEquals(ReplyMode.CHAT to false, route("latest news about the election results today", ai))
    }

    @Test
    fun unknownAiModeFallsBackToKeywordMode() {
        val ai = Classifier("BANANA" to false)
        assertEquals(ReplyMode.MARKET to false, route("what is the share price of nvda right now", ai))
    }

    @Test
    fun unavailableAiFallsBackToKeywordRules() {
        val ai = Classifier(null)
        assertEquals(ReplyMode.PAPER to false, route("write a short story about a dragon and a knight", ai))
        assertEquals(1, ai.calls)
    }

    @Test
    fun parsedAiJsonDrivesTheRoute() {
        val mode = runBlocking {
            ReplyRouter.route("Please make something nice for my friend") {
                ReplyRouter.parseRouteJson("""{"mode":"image_gen","web":false}""")
            }
        }
        assertEquals(ReplyMode.IMAGE_GEN to false, mode)
    }

    @Test
    fun parseRouteJsonReadsModeAndWeb() {
        assertEquals("MARKET" to true, ReplyRouter.parseRouteJson("""{"mode":"MARKET","web":true}"""))
        assertEquals("CHAT" to false, ReplyRouter.parseRouteJson("""{"mode":"CHAT"}"""))
    }

    @Test
    fun parseRouteJsonRejectsMissingOrBlankMode() {
        assertNull(ReplyRouter.parseRouteJson("{}"))
        assertNull(ReplyRouter.parseRouteJson("""{"mode":"  ","web":true}"""))
    }

    @Test
    fun parseRouteJsonThrowsOnMalformedJson() {
        assertThrows(JSONException::class.java) { ReplyRouter.parseRouteJson("not json") }
    }

    @Test
    fun keywordDetectionCoversCommandsAndArabic() {
        assertEquals(ReplyMode.CHAT, ReplyRouter.detectKeywordMode(""))
        assertEquals(ReplyMode.IMAGE_GEN, ReplyRouter.detectKeywordMode("/image a cat"))
        assertEquals(ReplyMode.IMAGE_GEN, ReplyRouter.detectKeywordMode("ارسم قطة"))
        assertEquals(ReplyMode.CHAT, ReplyRouter.detectKeywordMode("Tell me why the sky looks blue at noon"))
        // Questions mentioning cities, hotels, restaurants, or people must stay in CHAT, not hijack into KNOWLEDGE cards.
        assertEquals(ReplyMode.CHAT, ReplyRouter.detectKeywordMode("What is the weather in Dubai today?"))
        assertEquals(ReplyMode.CHAT, ReplyRouter.detectKeywordMode("Is Four Seasons Riyadh good for conferences?"))
        assertEquals(ReplyMode.CHAT, ReplyRouter.detectKeywordMode("Compare flights to Paris and London"))
        assertEquals(ReplyMode.CHAT, ReplyRouter.detectKeywordMode("كم سعر فندق برج العرب الليلة؟"))
        assertEquals(ReplyMode.CHAT, ReplyRouter.detectKeywordMode("Who is leading the league after Ronaldo scored?"))
        assertEquals(ReplyMode.CHAT, ReplyRouter.detectKeywordMode("أفضل مطعم في القاهرة قريب من النيل"))
        // Explicit slash commands still open the knowledge panel.
        assertEquals(ReplyMode.KNOWLEDGE, ReplyRouter.detectKeywordMode("/wiki Cairo"))
        assertEquals(ReplyMode.KNOWLEDGE, ReplyRouter.detectKeywordMode("/hotel Four Seasons"))
        assertEquals(ReplyMode.CHAT, ReplyRouter.detectKeywordMode("Tell me about Dubai")
            .takeIf { !KnowledgeSearchService.isKnowledgeQuery("Tell me about Dubai") })
    }
}
