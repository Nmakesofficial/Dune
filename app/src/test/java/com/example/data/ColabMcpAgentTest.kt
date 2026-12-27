package com.example.data

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ColabMcpAgentTest {

    @Test
    fun intentHelperDetectsColabConnectAndExecuteInEnglishAndArabic() {
        assertTrue(ColabMcpIntentHelper.requestsColabConnection("Connect to Google Colab MCP"))
        assertTrue(ColabMcpIntentHelper.requestsColabExecution("Run this Python code in Colab: print(2+2)"))
        assertTrue(ColabMcpIntentHelper.requestsColabAction("Test my numpy script on colab"))
        assertTrue(ColabMcpIntentHelper.requestsColabConnection("اربط كولاب"))
        assertTrue(ColabMcpIntentHelper.requestsColabExecution("شغل كود بايثون في كولاب"))
        assertFalse(ColabMcpIntentHelper.requestsColabAction("Write a poem about the desert"))
        assertFalse(ColabMcpIntentHelper.requestsColabExecution("Explain what a list is"))
    }

    @Test
    fun agentExposesSafeToolDeclarationsWithoutDeleteRuntime() {
        val agent = ColabMcpAgentContext(
            client = ColabMcpClient(),
            preferredAccelerator = "CPU",
            tokenProvider = { null }
        )
        val names = agent.declaredToolNames
        assertEquals(agent.declarations.size, names.size)
        assertTrue(ColabMcpAgentContext.TOOL_CONNECT_AND_LIST in names)
        assertTrue(ColabMcpAgentContext.TOOL_LIST_TOOLS in names)
        assertTrue(ColabMcpAgentContext.TOOL_CREATE_RUNTIME in names)
        assertTrue(ColabMcpAgentContext.TOOL_EXECUTE_PYTHON in names)
        assertFalse(names.any { it.contains("delete", ignoreCase = true) })
    }

    @Test
    fun agentReportsMissingAuthAndValidatesBlankCode() = runBlocking {
        val unauthAgent = ColabMcpAgentContext(
            client = ColabMcpClient(),
            tokenProvider = { null }
        )
        val authMsg = unauthAgent.execute(ColabMcpAgentContext.TOOL_CONNECT_AND_LIST, JSONObject())
        assertTrue(authMsg.contains("not authorized", ignoreCase = true))

        val authedAgent = ColabMcpAgentContext(
            client = ColabMcpClient(),
            tokenProvider = { "dummy-token" }
        )
        val blankErr = authedAgent.execute(
            ColabMcpAgentContext.TOOL_EXECUTE_PYTHON,
            JSONObject().put("code", "   ")
        )
        assertTrue(blankErr.contains("cannot be empty", ignoreCase = true))
    }

    @Test
    fun agentSystemPromptMentionsLiveToolsAndProtectsAgainstFabrication() {
        val agent = ColabMcpAgentContext(
            client = ColabMcpClient(),
            preferredAccelerator = "T4",
            tokenProvider = { null }
        )
        val prompt = agent.systemPromptAddendum(isArabic = false)
        assertTrue(prompt.contains(ColabMcpAgentContext.TOOL_EXECUTE_PYTHON))
        assertTrue(prompt.contains("Preferred accelerator: T4"))
        assertTrue(prompt.contains("NEVER fabricate"))
        assertEquals(4, agent.declarations.size)
    }
}
