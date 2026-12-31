package com.example.memory

import com.example.model.ChatMessage
import com.example.model.ChatRole
import com.example.model.ChatSession
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiMemoryAndSearchTest {

    private lateinit var tempDir: File
    private lateinit var store: AiMemoryStore

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("dune-memory-test").toFile()
        store = AiMemoryStore(tempDir)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun enforcesCompactLimitsDeduplicationAndAccountIsolation() {
        val uidA = "user_alpha"
        val uidB = "user_beta"

        val (_, first) = store.upsertMemory(uidA, "Project: Dune Android AI app", MemoryCategory.PROJECT, importance = 3)
        assertNotNull(first)

        // Duplicate entry merges rather than duplicating.
        val (afterDup, _) = store.upsertMemory(uidA, "Project: Dune Android AI app", MemoryCategory.PROJECT, importance = 3)
        assertEquals(1, afterDup.items.size)

        // Account B cannot see Account A's memories.
        assertTrue(store.load(uidB).items.isEmpty())

        // Insert past MAX_ITEMS with lower importance; critical items survive eviction.
        for (i in 1..(AiMemoryLimits.MAX_ITEMS + 15)) {
            store.upsertMemory(
                uid = uidA,
                rawText = "Minor detail item number $i for testing compact storage bounds",
                category = MemoryCategory.FACT,
                importance = 1
            )
        }
        val compacted = store.load(uidA)
        assertTrue(compacted.items.size <= AiMemoryLimits.MAX_ITEMS)
        assertTrue(compacted.totalBytes <= AiMemoryLimits.MAX_TOTAL_BYTES)
        assertTrue(compacted.items.any { it.text.contains("Dune Android AI app") })
    }

    @Test
    fun blocksSecretsAndExtractsExplicitImportantFacts() {
        val (_, blocked) = store.upsertMemory("u1", "api_key=sk-1234567890abcdefghijklmnop", MemoryCategory.FACT)
        assertNull(blocked)

        val (_, blockedPat) = store.upsertMemory("u1", "token ghp_abcdefghijklmnopqrstuvwxyz1234", MemoryCategory.FACT)
        assertNull(blockedPat)

        val nameExtracted = AiMemoryStore.extractImportantMemories("My name is Abdalla and I build apps")
        assertTrue(nameExtracted.any { it.first.contains("Abdalla") && it.second == MemoryCategory.NAME })

        val projExtracted = AiMemoryStore.extractImportantMemories("I'm building Dune weather dashboard")
        assertTrue(projExtracted.any { it.first.contains("Dune weather dashboard") && it.second == MemoryCategory.PROJECT })

        val arExtracted = AiMemoryStore.extractImportantMemories("اسمي محمد وأحب البرمجة")
        assertTrue(arExtracted.any { it.first.contains("محمد") && it.second == MemoryCategory.NAME })
    }

    @Test
    fun searchesSimilarPastConversationsInEnglishAndArabicAndSkipsGhostChats() {
        val sessions = listOf(
            ChatSession(
                id = "s_kotlin",
                title = "Kotlin Offline Sync Architecture",
                updatedAtMillis = System.currentTimeMillis() - 3_600_000L,
                messages = listOf(
                    ChatMessage(id = "m1", role = ChatRole.USER, text = "How should we design offline sync for my Kotlin inventory app?"),
                    ChatMessage(id = "m2", role = ChatRole.ASSISTANT, text = "Use Room with a pending mutations queue and WorkManager retry.")
                )
            ),
            ChatSession(
                id = "s_recipe",
                title = "Pasta Dinner",
                updatedAtMillis = System.currentTimeMillis() - 7_200_000L,
                messages = listOf(
                    ChatMessage(id = "m3", role = ChatRole.USER, text = "Give me a quick tomato pasta recipe."),
                    ChatMessage(id = "m4", role = ChatRole.ASSISTANT, text = "Saute garlic, add crushed tomatoes, simmer 15 minutes.")
                )
            ),
            ChatSession(
                id = "s_ghost",
                title = "Kotlin Offline Secret Ghost",
                isGhost = true,
                updatedAtMillis = System.currentTimeMillis(),
                messages = listOf(
                    ChatMessage(id = "m5", role = ChatRole.USER, text = "Kotlin offline sync secret")
                )
            ),
            ChatSession(
                id = "s_ar",
                title = "خطة متجر العطور الإلكتروني",
                updatedAtMillis = System.currentTimeMillis() - 10_000_000L,
                messages = listOf(
                    ChatMessage(id = "m6", role = ChatRole.USER, text = "أريد خطة تسويق لمتجر العطور"),
                    ChatMessage(id = "m7", role = ChatRole.ASSISTANT, text = "ابدأ بحملات فيديو قصيرة مع عينات تجريبية للعملاء الجدد.")
                )
            )
        )

        val enMatches = ConversationHistorySearch.search("did we talk about offline sync for kotlin?", sessions)
        assertEquals(1, enMatches.size)
        assertEquals("s_kotlin", enMatches.first().sessionId)
        assertTrue(enMatches.first().summary.contains("Room"))
        assertTrue(enMatches.first().continuationExcerpt.contains("WorkManager"))

        val arMatches = ConversationHistorySearch.search("هل تكلمنا عن متجر العطور", sessions)
        assertEquals(1, arMatches.size)
        assertEquals("s_ar", arMatches.first().sessionId)
        assertFalse(arMatches.any { it.sessionId == "s_ghost" })
    }

    @Test
    fun toolProviderSavesMemoryAndReturnsFencedConversationSearch() = runTest {
        var memState = store.load("u1")
        val sessions = listOf(
            ChatSession(
                id = "old_1",
                title = "Dune Solar Dashboard",
                updatedAtMillis = System.currentTimeMillis() - 50_000L,
                messages = listOf(
                    ChatMessage(id = "u", role = ChatRole.USER, text = "Let's plan a solar battery tracker dashboard."),
                    ChatMessage(id = "a", role = ChatRole.ASSISTANT, text = "We agreed to start with live kW input charts and daily alerts.")
                )
            )
        )
        val provider = MemoryAndHistoryToolProvider(
            memoryStateProvider = { memState },
            saveMemoryFn = { text, cat, imp ->
                val (updated, saved) = store.upsertMemory("u1", text, cat, imp)
                memState = updated
                saved
            },
            sessionsProvider = { sessions },
            activeSessionIdProvider = { "current_session" }
        )

        val saveRes = provider.execute(
            MemoryAndHistoryToolProvider.TOOL_SAVE_MEMORY,
            JSONObject().put("text", "Working on Solar Dashboard").put("category", "PROJECT").put("importance", 3)
        )
        assertTrue(saveRes.contains("SAVED_MEMORY"))
        assertEquals(1, memState.items.size)

        val searchRes = provider.execute(
            MemoryAndHistoryToolProvider.TOOL_SEARCH_CONVERSATIONS,
            JSONObject().put("query", "solar battery tracker")
        )
        assertTrue(searchRes.contains("<past_conversation_data"))
        assertTrue(searchRes.contains("old_1"))
        assertTrue(searchRes.contains("live kW input charts"))

        val threadRes = provider.execute(
            MemoryAndHistoryToolProvider.TOOL_GET_CONVERSATION,
            JSONObject().put("session_id", "old_1")
        )
        assertTrue(threadRes.contains("Dune Solar Dashboard"))
        assertTrue(threadRes.contains("daily alerts"))

        // When memory is disabled, save_memory refuses to persist.
        memState = store.setEnabled("u1", false)
        val disabledRes = provider.execute(
            MemoryAndHistoryToolProvider.TOOL_SAVE_MEMORY,
            JSONObject().put("text", "Should not save").put("category", "FACT")
        )
        assertTrue(disabledRes.contains("MEMORY_DISABLED"))
        assertEquals(1, memState.items.size)
    }
}
