package com.example.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentRunnerLoopTest {

    private lateinit var tempRoot: File
    private lateinit var workspace: ProjectWorkspace
    private lateinit var store: AgentPersistenceStore
    private lateinit var contextManager: AgentContextManager

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("dune-runner-test").toFile()
        store = AgentPersistenceStore(tempRoot)
        workspace = ProjectWorkspace(tempRoot, "loop-proj")
        contextManager = AgentContextManager(workspace)
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    private class ScriptedSession(
        private val turns: MutableList<Result<AgentModelTurn>>
    ) : AgentChatSession {
        val receivedToolResponses = mutableListOf<List<Pair<String, String>>>()

        private fun next(): AgentModelTurn {
            val item = if (turns.isNotEmpty()) turns.removeAt(0)
            else Result.success(AgentModelTurn("Done", emptyList(), 10))
            return item.getOrThrow()
        }

        override suspend fun sendUserMessage(text: String): AgentModelTurn = next()

        override suspend fun sendToolResponses(responses: List<Pair<String, String>>): AgentModelTurn {
            receivedToolResponses.add(responses)
            return next()
        }
    }

    private fun buildExecutor(
        config: AgentConfig = AgentConfig(),
        checkRunner: RemoteCheckRunner = RemoteCheckRunner { _, _ ->
            AgentCheckResult(ok = true, status = "passed", summary = "All checks passed.")
        }
    ) = AgentToolExecutor(
        workspace = workspace,
        contextManager = contextManager,
        checkRunner = checkRunner,
        webSearchFn = { q, _ -> "result for $q" },
        requestDeleteApproval = { true },
        checkTargetProvider = { null },
        config = config
    )

    @Test
    fun runsSpecPlanImplementVerifyAndFinishLoop() = runTest {
        val session = ScriptedSession(
            mutableListOf(
                Result.success(
                    AgentModelTurn(
                        text = "Writing spec",
                        toolCalls = listOf(
                            AgentToolCall(
                                AgentToolDefinitions.CREATE_FILE,
                                JSONObject()
                                    .put("path", "SPEC.md")
                                    .put("content", "# SPEC\nCounter app")
                                    .put("overwrite", true)
                            )
                        ),
                        tokensUsed = 120
                    )
                ),
                Result.success(
                    AgentModelTurn(
                        text = "Planning",
                        toolCalls = listOf(
                            AgentToolCall(
                                AgentToolDefinitions.UPDATE_PLAN,
                                JSONObject().put(
                                    "tasks",
                                    JSONArray().put(
                                        JSONObject().put("id", "T1").put("title", "Create counter").put("status", "IN_PROGRESS")
                                    )
                                )
                            )
                        ),
                        tokensUsed = 100
                    )
                ),
                Result.success(
                    AgentModelTurn(
                        text = "Implementing",
                        toolCalls = listOf(
                            AgentToolCall(
                                AgentToolDefinitions.CREATE_FILE,
                                JSONObject().put("path", "src/Counter.kt").put("content", "class Counter(var n: Int = 0)")
                            ),
                            AgentToolCall(AgentToolDefinitions.RUN_CHECK, JSONObject())
                        ),
                        tokensUsed = 200
                    )
                ),
                Result.success(
                    AgentModelTurn(
                        text = "Reviewing",
                        toolCalls = listOf(
                            AgentToolCall(
                                AgentToolDefinitions.FINISH,
                                JSONObject().put("summary", "Counter ready").put("spec_review", "All criteria met")
                            )
                        ),
                        tokensUsed = 80
                    )
                )
            )
        )

        val runner = AgentRunner(
            workspace = workspace,
            contextManager = contextManager,
            persistenceStore = store,
            llmClient = object : AgentLlmClient {
                override fun startSession(systemPrompt: String, initialHistory: List<AgentTranscriptEntry>) = session
            },
            toolExecutor = buildExecutor()
        )

        val result = runner.run(prompt = "Build a counter", projectName = "Counter")
        assertEquals(AgentRunPhase.COMPLETED, result.phase)
        assertEquals("Counter ready", result.finalSummary)
        assertEquals(5, result.stepCount)
        assertEquals(500, result.estimatedTokensUsed)
        assertTrue(result.lastCheckResult?.ok == true)
        assertTrue(workspace.exists("src/Counter.kt"))
        assertTrue(workspace.exists("SPEC.md"))
        assertTrue(workspace.exists("PLAN.md"))
        assertTrue(workspace.exists("DECISIONS.md"))
        assertNotNull(store.load(workspace))
    }

    @Test
    fun blocksRepeatedIdenticalToolCallsAndStopsOnMaxSteps() = runTest {
        val repeatedCall = AgentToolCall(
            AgentToolDefinitions.LIST_FILES,
            JSONObject().put("directory", "")
        )
        val session = ScriptedSession(
            mutableListOf(
                Result.success(AgentModelTurn("", listOf(repeatedCall), 50)),
                Result.success(AgentModelTurn("", listOf(repeatedCall), 50)),
                Result.success(AgentModelTurn("", listOf(repeatedCall), 50)),
                Result.success(AgentModelTurn("", listOf(repeatedCall), 50))
            )
        )
        val config = AgentConfig(maxSteps = 4, maxDuplicateCalls = 2)
        val runner = AgentRunner(
            workspace = workspace,
            contextManager = contextManager,
            persistenceStore = store,
            llmClient = object : AgentLlmClient {
                override fun startSession(systemPrompt: String, initialHistory: List<AgentTranscriptEntry>) = session
            },
            toolExecutor = buildExecutor(config),
            config = config
        )

        val result = runner.run("Loop forever", "LoopTest")
        assertEquals(AgentRunPhase.STOPPED, result.phase)
        assertTrue(result.lastError?.contains("max steps") == true)
        assertTrue(session.receivedToolResponses.flatten().any { it.second.contains("REPEATED_CALL_BLOCKED") })
    }

    @Test
    fun stopsWhenTokenBudgetExceeded() = runTest {
        val session = ScriptedSession(
            mutableListOf(
                Result.success(
                    AgentModelTurn(
                        "",
                        listOf(AgentToolCall(AgentToolDefinitions.LIST_FILES, JSONObject())),
                        tokensUsed = 600
                    )
                )
            )
        )
        val config = AgentConfig(maxTokenBudget = 500)
        val runner = AgentRunner(
            workspace = workspace,
            contextManager = contextManager,
            persistenceStore = store,
            llmClient = object : AgentLlmClient {
                override fun startSession(systemPrompt: String, initialHistory: List<AgentTranscriptEntry>) = session
            },
            toolExecutor = buildExecutor(config),
            config = config
        )

        val result = runner.run("Heavy task", "BudgetTest")
        assertEquals(AgentRunPhase.STOPPED, result.phase)
        assertTrue(result.lastError?.contains("token budget") == true)
    }

    @Test
    fun retriesTransientErrorsWithExponentialBackoff() = runTest {
        val delays = mutableListOf<Long>()
        val session = ScriptedSession(
            mutableListOf(
                Result.failure(IOException("temporary network drop")),
                Result.failure(IOException("still dropping")),
                Result.success(
                    AgentModelTurn(
                        "",
                        listOf(AgentToolCall(AgentToolDefinitions.FINISH, JSONObject().put("summary", "Recovered"))),
                        tokensUsed = 50
                    )
                )
            )
        )
        val config = AgentConfig(maxRetries = 3, initialBackoffMs = 100L)
        val runner = AgentRunner(
            workspace = workspace,
            contextManager = contextManager,
            persistenceStore = store,
            llmClient = object : AgentLlmClient {
                override fun startSession(systemPrompt: String, initialHistory: List<AgentTranscriptEntry>) = session
            },
            toolExecutor = buildExecutor(config),
            config = config,
            retryDelayFn = { delays.add(it) }
        )

        val result = runner.run("Retry test", "RetryProj")
        assertEquals(AgentRunPhase.COMPLETED, result.phase)
        assertEquals(listOf(100L, 200L), delays)
    }

    @Test
    fun persistsInterruptedStateAndResumesAfterRestart() = runTest {
        val firstSession = ScriptedSession(
            mutableListOf(
                Result.success(
                    AgentModelTurn(
                        "",
                        listOf(AgentToolCall(AgentToolDefinitions.CREATE_FILE, JSONObject().put("path", "a.kt").put("content", "val a = 1"))),
                        tokensUsed = 40
                    )
                ),
                Result.failure(CancellationException("simulated process kill"))
            )
        )
        val runner1 = AgentRunner(
            workspace = workspace,
            contextManager = contextManager,
            persistenceStore = store,
            llmClient = object : AgentLlmClient {
                override fun startSession(systemPrompt: String, initialHistory: List<AgentTranscriptEntry>) = firstSession
            },
            toolExecutor = buildExecutor()
        )
        try {
            runner1.run("Two-part app", "ResumeProj")
            fail("Expected CancellationException")
        } catch (_: CancellationException) {
            // expected
        }

        // Reload from disk like after process kill.
        val reloaded = store.load(workspace)
        assertNotNull(reloaded)
        assertEquals(AgentRunPhase.STOPPED, reloaded!!.phase)
        assertEquals(1, reloaded.stepCount)
        assertTrue(workspace.exists("a.kt"))
        assertFalse(reloaded.finalSummary == "All done")

        val resumeSession = ScriptedSession(
            mutableListOf(
                Result.success(
                    AgentModelTurn(
                        "",
                        listOf(
                            AgentToolCall(AgentToolDefinitions.CREATE_FILE, JSONObject().put("path", "b.kt").put("content", "val b = 2")),
                            AgentToolCall(AgentToolDefinitions.FINISH, JSONObject().put("summary", "All done"))
                        ),
                        tokensUsed = 60
                    )
                )
            )
        )
        val runner2 = AgentRunner(
            workspace = workspace,
            contextManager = contextManager,
            persistenceStore = store,
            llmClient = object : AgentLlmClient {
                override fun startSession(systemPrompt: String, initialHistory: List<AgentTranscriptEntry>) = resumeSession
            },
            toolExecutor = buildExecutor()
        )
        val resumed = runner2.run(
            prompt = reloaded.prompt,
            projectName = reloaded.projectName,
            resumeState = reloaded
        )
        assertEquals(AgentRunPhase.COMPLETED, resumed.phase)
        assertEquals("All done", resumed.finalSummary)
        assertEquals(3, resumed.stepCount)
        assertTrue(workspace.exists("a.kt"))
        assertTrue(workspace.exists("b.kt"))
    }
}
