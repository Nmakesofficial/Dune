package com.example.data

import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ToolRegistryTest {

    private fun decl(name: String): FunctionDeclaration =
        FunctionDeclaration(
            name = name,
            description = "Test tool $name",
            parameters = mapOf("query" to Schema.string("query")),
            optionalParameters = emptyList()
        )

    @Test
    fun registryDispatchesAcrossMultipleProvidersAndDeduplicatesNames() = runTest {
        val calls = mutableListOf<String>()
        val p1 = ToolRegistry.fromLambda(
            id = "alpha",
            declarations = listOf(decl("shared_tool"), decl("alpha_only")),
            toolNames = linkedSetOf("shared_tool", "alpha_only"),
            systemPromptAddendum = "ALPHA_RULE"
        ) { name, args ->
            calls.add("alpha:$name:${args.optString("query")}")
            "ok-alpha"
        }
        val p2 = ToolRegistry.fromLambda(
            id = "beta",
            declarations = listOf(decl("shared_tool"), decl("beta_only")),
            toolNames = linkedSetOf("shared_tool", "beta_only"),
            systemPromptAddendum = "BETA_RULE"
        ) { name, args ->
            calls.add("beta:$name:${args.optString("query")}")
            "ok-beta"
        }

        val registry = ToolRegistry(listOf(p1, p2))
        assertEquals(3, registry.declarations.size)
        assertEquals("alpha", registry.providerIdFor("shared_tool"))
        assertEquals("beta", registry.providerIdFor("beta_only"))

        assertEquals("ok-alpha", registry.execute("shared_tool", JSONObject().put("query", "1"), round = 1))
        assertEquals("ok-beta", registry.execute("beta_only", JSONObject().put("query", "2"), round = 1))
        assertTrue(registry.execute("missing_tool", JSONObject(), round = 1).startsWith("ERROR:"))
        assertEquals(listOf("alpha:shared_tool:1", "beta:beta_only:2"), calls)
        assertTrue(registry.systemPromptAddendum(isArabic = false).contains("ALPHA_RULE"))
        assertTrue(registry.systemPromptAddendum(isArabic = false).contains("BETA_RULE"))
        assertEquals(3, registry.steps.size)
        assertFalse(registry.steps.last().success)
    }

    @Test
    fun registryIsolatesProviderExceptions() = runTest {
        val boom = ToolRegistry.fromLambda(
            id = "boom",
            declarations = listOf(decl("explode")),
            toolNames = linkedSetOf("explode")
        ) { _, _ -> throw IllegalStateException("network down") }

        val registry = ToolRegistry(listOf(boom))
        val out = registry.execute("explode", JSONObject(), round = 1)
        assertTrue(out.startsWith("ERROR:"))
        assertTrue(out.contains("network down"))
        assertEquals(1, registry.steps.size)
        assertFalse(registry.steps[0].success)
    }

    @Test
    fun loopGuardBlocksDuplicateCallsWithReorderedJsonKeys() {
        val guard = ToolLoopGuard(maxTotalCalls = 10, maxDuplicateCalls = 2)
        val a = JSONObject().put("b", 2).put("a", "hi")
        val b = JSONObject().put("a", "hi").put("b", 2)
        val c = JSONObject().put("a", "different").put("b", 2)

        assertTrue(guard.checkAndRecord("search", a) is ToolCallDecision.Allow)
        assertTrue(guard.checkAndRecord("search", b) is ToolCallDecision.Allow)
        val blocked = guard.checkAndRecord("search", a)
        assertTrue(blocked is ToolCallDecision.Block)
        assertFalse((blocked as ToolCallDecision.Block).isLimit)

        // Different arguments still allowed.
        assertTrue(guard.checkAndRecord("search", c) is ToolCallDecision.Allow)
        assertEquals(3, guard.totalCalls)
    }

    @Test
    fun loopGuardEnforcesTotalStepBudget() {
        val guard = ToolLoopGuard(maxTotalCalls = 2, maxDuplicateCalls = 5)
        assertTrue(guard.checkAndRecord("t1", JSONObject().put("i", 1)) is ToolCallDecision.Allow)
        assertTrue(guard.checkAndRecord("t1", JSONObject().put("i", 2)) is ToolCallDecision.Allow)
        val blocked = guard.checkAndRecord("t1", JSONObject().put("i", 3))
        assertTrue(blocked is ToolCallDecision.Block)
        assertTrue((blocked as ToolCallDecision.Block).isLimit)
    }

    @Test
    fun currentDateTimeContextIncludesDateTimeTimezoneAndOffset() {
        // 2026-12-29T12:00:00Z
        val ctx = ToolRegistry.currentDateTimeContext(
            nowMillis = 1798545600000L,
            timeZone = TimeZone.getTimeZone("UTC")
        )
        assertTrue(ctx.contains("2026-12-29"))
        assertTrue(ctx.contains("12:00:00"))
        assertTrue(ctx.contains("UTC"))
        assertTrue(ctx.contains("UTC+00:00"))

        val wrapped = ToolRegistry.withDateTimeContext("Base rules.", 1798545600000L, TimeZone.getTimeZone("UTC"))
        val wrappedTwice = ToolRegistry.withDateTimeContext(wrapped, 1798545600000L, TimeZone.getTimeZone("UTC"))
        assertEquals(wrapped, wrappedTwice)
    }
}
